plugins {
    id("strata.java-conventions")
}

dependencies {
    implementation(project(":core"))
    implementation(project(":geology"))
}

// Apart from the unit tests, so CI shows it as its own step and it doesn't count towards coverage.
val determinismTestSources = sourceSets.create("determinismTest") {
    compileClasspath += sourceSets.main.get().output
    runtimeClasspath += sourceSets.main.get().output
}
configurations {
    named("determinismTestImplementation") { extendsFrom(testImplementation.get()) }
    named("determinismTestCompileOnly") { extendsFrom(testCompileOnly.get()) }
    named("determinismTestRuntimeOnly") { extendsFrom(testRuntimeOnly.get()) }
}

// `./gradlew :world:determinismTest` compares worlds with the hashes in testdata/worlds (ADR 0005).
// `-Pworlds.approve` saves the hashes of a new generator version instead.
val determinismTest = tasks.register<Test>("determinismTest") {
    group = "verification"
    description = "Checks that seeds still give the approved worlds, on one thread and on many."
    testClassesDirs = determinismTestSources.output.classesDirs
    classpath = determinismTestSources.runtimeClasspath
    val approved = rootProject.file("testdata/worlds")
    inputs.dir(approved).withPropertyName("approvedWorlds").withPathSensitivity(PathSensitivity.RELATIVE)
    systemProperty("strata.worlds.dir", approved.path)
    systemProperty("strata.worlds.approve", providers.gradleProperty("worlds.approve").isPresent)
    testLogging {
        showStandardStreams = true
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
    extensions.configure<JacocoTaskExtension> { isEnabled = false }
}

tasks.check {
    dependsOn(determinismTest)
}
