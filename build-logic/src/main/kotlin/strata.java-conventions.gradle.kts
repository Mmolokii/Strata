// Every Strata module: Java 25, formatting, static analysis, JUnit Platform, coverage tiers, module
// boundaries, repeatable world generation, and versions from the catalog.
import net.ltgt.gradle.errorprone.CheckSeverity
import net.ltgt.gradle.errorprone.errorprone
import strata.build.CheckCoverageTier
import strata.build.CheckDeterminism
import strata.build.CheckModuleBoundaries
import strata.build.CoverageTiers
import strata.build.DeterminismRules

plugins {
    java
    jacoco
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

jacoco {
    toolVersion = libs.findVersion("jacoco").get().requiredVersion
}

tasks.jacocoTestReport {
    dependsOn(tasks.test)
    reports {
        xml.required = true // read by checkCoverageTier
        html.required = true // for people: build/reports/jacoco/test/html/index.html
    }
}

// Each module must reach its tier with its own tests; tiers and exemptions are in coverage-tiers.json.
val checkCoverageTier = tasks.register<CheckCoverageTier>("checkCoverageTier") {
    group = "verification"
    description = "Fails when this module's coverage is below its tier in ${CoverageTiers.FILE}."
    val report = tasks.jacocoTestReport
    dependsOn(report)
    module = project.name
    allModules = rootProject.subprojects.map { it.name }
    tiersFile = rootProject.layout.projectDirectory.file(CoverageTiers.FILE)
    executionData.from(report.map { it.executionData })
    xmlReport.from(report.map { it.reports.xml.outputLocation.get() })
}

// Headless modules stay free of LWJGL, and client modules free of server-side code (ADR 0003).
val checkModuleBoundaries = tasks.register<CheckModuleBoundaries>("checkModuleBoundaries") {
    group = "verification"
    description = "Fails when this module depends on something its rule in ModuleBoundaries.kt forbids."
    module = project.name
    compileClasspath = configurations.compileClasspath.flatMap { it.incoming.resolutionResult.rootComponent }
    runtimeClasspath = configurations.runtimeClasspath.flatMap { it.incoming.resolutionResult.rootComponent }
}

tasks.check {
    dependsOn(checkCoverageTier, checkModuleBoundaries)
}

// World generation must not use the clock, unseeded randomness or inexact maths (ADR 0005).
if (DeterminismRules.appliesTo(project.name)) {
    val checkDeterminism = tasks.register<CheckDeterminism>("checkDeterminism") {
        group = "verification"
        description = "Fails when generation code calls something that can differ between runs or machines."
        module = project.name
        classes.from(sourceSets.main.map { it.output.classesDirs })
    }
    tasks.check {
        dependsOn(checkDeterminism)
    }
}
