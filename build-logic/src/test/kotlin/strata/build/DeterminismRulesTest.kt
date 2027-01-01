package strata.build

import java.io.File
import java.util.spi.ToolProvider
import org.gradle.testkit.runner.GradleRunner
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource

class DeterminismRulesTest {

    @TempDir
    lateinit var dir: File

    /** Compiles a class with [body] starting on line 3, and returns the folder its package is in. */
    private fun compile(body: String, pkg: String = "io.github.mmolokii.strata.geology"): File {
        val source = dir.resolve("Sample.java")
        source.writeText("package $pkg; import java.util.*; import java.util.function.*;\nclass Sample {\n$body\n}")
        val classes = dir.resolve("classes")
        val exit = ToolProvider.findFirst("javac").get()
            .run(System.out, System.err, "-d", classes.path, source.path)
        assertEquals(0, exit, "javac failed")
        return classes
    }

    private fun violations(module: String, classes: File) = classes.walk().filter { it.extension == "class" }
        .flatMap { DeterminismRules.violations(module, it.readBytes()) }.toList()

    @ParameterizedTest
    @CsvSource(
        delimiter = '|',
        value = [
            "new Random(42)                                            | new Random",
            "new Random(42).nextInt()                                  | Random.nextInt",
            "new SplittableRandom(42)                                  | new SplittableRandom",
            "new java.security.SecureRandom()                          | new SecureRandom",
            "java.util.concurrent.ThreadLocalRandom.current()          | ThreadLocalRandom.current",
            "java.util.random.RandomGenerator.getDefault()             | RandomGenerator.getDefault",
            "Math.random()                                             | Math.random",
            "StrictMath.random()                                       | StrictMath.random",
            "UUID.randomUUID()                                         | UUID.randomUUID",
            "System.currentTimeMillis()                                | System.currentTimeMillis",
            "System.nanoTime()                                         | System.nanoTime",
            "System.identityHashCode(this)                             | System.identityHashCode",
            "java.time.Instant.now()                                   | Instant.now",
            "java.time.LocalDate.now()                                 | LocalDate.now",
            "java.time.Clock.systemUTC()                               | Clock.systemUTC",
            "new Date()                                                | new Date",
            "Math.sin(1)                                               | Math.sin",
            "Math.pow(2, 0.5)                                          | Math.pow",
            "Math.exp(1)                                               | Math.exp",
            "Math.atan2(1, 2)                                          | Math.atan2",
            "(DoubleUnaryOperator) Math::cos                           | Math.cos",
            "(Supplier<Random>) Random::new                            | new Random",
            "(DoubleSupplier) () -> Math.log(2)                        | Math.log",
        ],
    )
    fun `forbidden calls are found`(expression: String, call: String) {
        val found = violations("geology", compile("Object o = $expression;"))
        assertTrue(found.any { it.call == call }, found.toString())
        assertTrue(found.all { it.line == 3 }, found.toString())
    }

    @Test
    fun `shuffling without a source of randomness is found`() {
        val found = violations("geology", compile("static { Collections.shuffle(new ArrayList<>()); }"))
        assertEquals(listOf("Collections.shuffle"), found.map { it.call })
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "StrictMath.sin(1)", "Math.sqrt(2)", "Math.floor(1.5)", "Math.max(1, 2)", "Math.abs(-1)",
            "java.time.Duration.ofSeconds(1)", "new Date(0)", "System.getProperty(\"a\")", "new UUID(1, 2)",
        ],
    )
    fun `repeatable calls are allowed`(expression: String) {
        assertEquals(emptyList<Any>(), violations("geology", compile("Object o = $expression;")))
    }

    @Test
    fun `a violation names the file, the line and what to use instead`() {
        val found = violations("geology", compile("\n\ndouble a = Math.sin(1);\nObject b = new Random();"))
        assertEquals(
            listOf(
                "src/main/java/io/github/mmolokii/strata/geology/Sample.java:5: Math.sin. " +
                    "Use StrictMath.sin, which is the same everywhere",
                "src/main/java/io/github/mmolokii/strata/geology/Sample.java:6: new Random. " +
                    "Use Rng.of(seed, \"stage.name\", coordinates...) instead",
            ),
            found.map { it.toString() },
        )
    }

    @ParameterizedTest
    @CsvSource(
        "core, core.noise, true", "geology, geology.plates, true", "world, world.gen, true",
        "world, world.gen.caves, true", "world, world, false", "world, world.general, false",
        "server, server, false",
    )
    fun `only generation code is checked`(module: String, pkg: String, checked: Boolean) {
        val classes = compile("long t = System.nanoTime();", "io.github.mmolokii.strata.$pkg")
        assertEquals(checked, violations(module, classes).isNotEmpty())
    }

    /** The real plugin, with classes compiled here so the build needs no downloads. */
    @Test
    fun `a violation fails check`() {
        val catalog = File("../gradle/libs.versions.toml").canonicalFile.invariantSeparatorsPath
        val build = dir.resolve("build-under-test")
        fun write(path: String, text: String) = build.resolve(path).apply { parentFile.mkdirs() }.writeText(text)
        write(
            "settings.gradle",
            "dependencyResolutionManagement { versionCatalogs { libs { from(files('$catalog')) } } }\n" +
                "include('geology', 'server')",
        )
        val classes = compile("double a = Math.sin(1);").invariantSeparatorsPath
        write(
            "geology/build.gradle",
            "plugins { id 'strata.java-conventions' }\n" +
                "tasks.named('checkDeterminism') { classes.setFrom(files('$classes')) }",
        )
        write("server/build.gradle", "plugins { id 'strata.java-conventions' }")
        val runner = GradleRunner.create().withProjectDir(build).withPluginClasspath()

        val output = runner.withArguments(":geology:checkDeterminism", "--configuration-cache").buildAndFail().output
        assertTrue(output.contains("World generation must give the same result every time (ADR 0005)"), output)
        assertTrue(output.contains("geology/src/main/java/io/github/mmolokii/strata/geology/Sample.java:3: Math.sin"), output)

        val dryRun = runner.withArguments("check", "--dry-run").build().output
        assertTrue(dryRun.contains(":geology:checkDeterminism SKIPPED"), dryRun)
        assertFalse(dryRun.contains(":server:checkDeterminism"), dryRun)
    }
}
