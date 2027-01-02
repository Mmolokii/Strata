import net.ltgt.gradle.errorprone.errorprone

plugins {
    id("strata.java-conventions")
}

dependencies {
    implementation(project(":core"))
    implementation(project(":geology"))
    implementation(project(":world"))
    implementation(project(":server"))
    implementation(project(":protocol"))

    implementation(libs.jmh.core)
    annotationProcessor(libs.jmh.generator)
}

tasks.compileJava {
    // JMH's annotation processor ignores @NullMarked, and javac warns about annotations that no
    // processor claims. Nothing is wrong, so only that warning is off, and only here.
    options.compilerArgs.add("-Xlint:-processing")
    // Check our code, not the code JMH generates.
    options.errorprone.excludedPaths = ".*/build/generated/.*"
}

// Pass JMH options with --args, such as --args="ChunkBenchmark.get -f 1".
tasks.register<JavaExec>("jmh") {
    group = "benchmark"
    description = "Runs the JMH benchmarks."
    mainClass = "org.openjdk.jmh.Main"
    // Added to any --args. Without it, JMH exits with 0 even when a benchmark throws.
    argumentProviders.add { listOf("-foe", "true") }
    classpath = sourceSets.main.get().runtimeClasspath
}

tasks.register<JavaExec>("chunkMemory") {
    group = "benchmark"
    description = "Measures the heap one chunk uses."
    mainClass = "io.github.mmolokii.strata.bench.ChunkMemory"
    // Exact sizes: this collector packs objects with no gaps. By default it may also leave some
    // garbage behind, which would skew the result, so make it compact fully every time.
    jvmArgs("-XX:+UseSerialGC", "-XX:MarkSweepAlwaysCompactCount=1")
    classpath = sourceSets.main.get().runtimeClasspath
}
