package strata.build

import java.io.File
import org.gradle.testkit.runner.BuildResult
import org.gradle.testkit.runner.GradleRunner
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

/** Runs the real convention plugin on small throwaway builds that break the rules, and on one that doesn't. */
class CheckModuleBoundariesTest {

    @TempDir
    lateinit var dir: File

    /** A build with [modules] (name to dependency lines) and stand-in libraries, so nothing is downloaded. */
    private fun build(vararg modules: Pair<String, String>): GradleRunner {
        val catalog = File("../gradle/libs.versions.toml").canonicalFile
        // The convention plugin adds JSpecify to every module's compile classpath.
        val jspecify = Regex("""(?m)^jspecify = "(.+)"$""").find(catalog.readText())!!.groupValues[1]
        library("org.jspecify", "jspecify", jspecify)
        library("org.lwjgl", "lwjgl", "1")
        write(
            "settings.gradle",
            """
            dependencyResolutionManagement {
                repositories { maven { url = uri('repo') } }
                versionCatalogs { libs { from(files('${catalog.invariantSeparatorsPath}')) } }
            }
            include(${modules.joinToString { "'${it.first}'" }})
            """,
        )
        modules.forEach { (name, dependencies) ->
            write("$name/build.gradle", "plugins { id 'strata.java-conventions' }\ndependencies { $dependencies }")
        }
        return GradleRunner.create().withProjectDir(dir).withPluginClasspath()
    }

    private fun library(group: String, name: String, version: String) = write(
        "repo/${group.replace('.', '/')}/$name/$version/$name-$version.pom",
        "<project><modelVersion>4.0.0</modelVersion><groupId>$group</groupId>" +
            "<artifactId>$name</artifactId><version>$version</version></project>",
    )

    private fun write(path: String, text: String) =
        dir.resolve(path).apply { parentFile.mkdirs() }.writeText(text.trimIndent())

    private fun GradleRunner.boundaries() =
        withArguments("checkModuleBoundaries", "--continue", "--configuration-cache")

    private fun BuildResult.assertSays(text: String) = assertTrue(output.contains(text), output)

    @Test
    fun `LWJGL in a headless module fails on either classpath`() {
        val result = build(
            "core" to "compileOnly 'org.lwjgl:lwjgl:1'",
            "atlas" to "runtimeOnly 'org.lwjgl:lwjgl:1'",
        ).boundaries().buildAndFail()

        result.assertSays("Module 'core' has dependencies it must not have (ADR 0003, DESIGN.md §2)")
        result.assertSays(
            "compile classpath: core -> org.lwjgl:lwjgl (headless modules must run with no GPU or window)",
        )
        assertFalse(result.output.contains("runtime classpath: core"), result.output)
        result.assertSays("runtime classpath: atlas -> org.lwjgl:lwjgl")
        assertFalse(result.output.contains("compile classpath: atlas"), result.output)
    }

    @Test
    fun `server-side code in a client module fails, even through another module`() {
        val result = build(
            "world" to "",
            "bench" to "implementation project(':world')",
            "render" to "implementation project(':world')",
            "client" to "implementation project(':bench')",
        ).boundaries().buildAndFail()

        result.assertSays("Module 'render' has dependencies it must not have (ADR 0003, DESIGN.md §2)")
        result.assertSays(
            "compile classpath: render -> world (client modules see the world only through protocol messages)",
        )
        result.assertSays("runtime classpath: client -> bench -> world")
    }

    @Test
    fun `allowed dependencies pass, and check runs the rule`() {
        val runner = build(
            "core" to "",
            "world" to "implementation project(':core')",
            "render" to "implementation project(':core'); implementation 'org.lwjgl:lwjgl:1'",
            "app" to "implementation project(':render'); implementation project(':world')",
        )
        runner.boundaries().build()
        runner.withArguments("check", "--dry-run").build().assertSays(":core:checkModuleBoundaries SKIPPED")
    }

    @Test
    fun `a module with no rule fails`() {
        build("core" to "", "fluids" to "implementation project(':core')").boundaries().buildAndFail()
            .assertSays("Module 'fluids' has no dependency rule. Add one to ModuleBoundaries.kt")
    }
}
