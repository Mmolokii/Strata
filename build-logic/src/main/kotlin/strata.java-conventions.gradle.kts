// Every Strata module: Java 25, formatting, static analysis, JUnit Platform, and versions from the catalog.
import net.ltgt.gradle.errorprone.CheckSeverity
import net.ltgt.gradle.errorprone.errorprone

plugins {
    java
    id("com.diffplug.spotless")
    id("net.ltgt.errorprone")
}

val libs = the<VersionCatalogsExtension>().named("libs")
val javaVersion = libs.findVersion("java").get().requiredVersion.toInt()

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(javaVersion)
    }
}

spotless {
    java {
        target("src/*/java/**/*.java")
        // AOSP is google-java-format with 4-space indents, matching .editorconfig.
        googleJavaFormat(libs.findVersion("google-java-format").get().requiredVersion).aosp()
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.release = javaVersion
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-Xlint:all", "-Werror"))
    // -Werror turns every Error Prone warning into a build failure too.
    options.errorprone {
        disableWarningsInGeneratedCode = true
        // Null safety: every package must be @NullMarked (JSpecify), and NullAway checks what's marked.
        check("NullAway", CheckSeverity.ERROR)
        check("RequireExplicitNullMarking", CheckSeverity.ERROR)
        option("NullAway:OnlyNullMarked", "true")
        option("NullAway:JSpecifyMode", "true")
        // Lets assertNotNull(x) in a test prove x isn't null.
        option("NullAway:HandleTestAssertionLibraries", "true")
    }
}

dependencies {
    "errorprone"(libs.findLibrary("errorprone-core").get())
    "errorprone"(libs.findLibrary("nullaway").get())
    // Annotations only: nothing reads them at run time, so they never ship.
    compileOnly(libs.findLibrary("jspecify").get())
    testCompileOnly(libs.findLibrary("jspecify").get())

    testImplementation(platform(libs.findLibrary("junit-bom").get()))
    testImplementation(libs.findLibrary("junit-jupiter").get())
    testRuntimeOnly(libs.findLibrary("junit-platform-launcher").get())
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}
