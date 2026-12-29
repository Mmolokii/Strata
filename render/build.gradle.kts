import javax.inject.Inject

plugins {
    id("strata.lwjgl-conventions")
}

dependencies {
    implementation(project(":core"))
}

// Golden-image tests need a Vulkan driver, so they live apart from the unit tests that `check` runs (ADR 0015).
val renderTestSources = sourceSets.create("renderTest") {
    compileClasspath += sourceSets.main.get().output
    runtimeClasspath += sourceSets.main.get().output
}
configurations {
    named("renderTestImplementation") { extendsFrom(testImplementation.get()) }
    named("renderTestCompileOnly") { extendsFrom(testCompileOnly.get()) }
    named("renderTestRuntimeOnly") { extendsFrom(testRuntimeOnly.get()) }
}

// GLSL in src/<source set>/shaders is compiled to SPIR-V by glslc (shaderc), under /shaders on the classpath.
// -Pglslc=<path> overrides the compiler; by default it is found on PATH.
abstract class CompileShaders : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sources: ConfigurableFileTree

    @get:Input
    abstract val glslc: Property<String>

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @get:Inject
    abstract val exec: ExecOperations

    @get:Inject
    abstract val fs: FileSystemOperations

    @TaskAction
    fun compile() {
        fs.delete { delete(outputDir) }
        val root = sources.dir
        sources.files.sorted().forEach { source ->
            val relative = source.relativeTo(root).invariantSeparatorsPath
            val target = outputDir.file("shaders/$relative.spv").get().asFile
            target.parentFile.mkdirs()
            // --target-env vulkan1.3 matches ADR 0007's baseline; -Werror keeps shader warnings out of main.
            exec.exec {
                commandLine(glslc.get(), "--target-env=vulkan1.3", "-Werror", "-O", source.absolutePath, "-o", target.absolutePath)
            }
        }
    }
}

val compileRenderTestShaders = tasks.register<CompileShaders>("compileRenderTestShaders") {
    group = "build"
    description = "Compiles GLSL in src/renderTest/shaders to SPIR-V with glslc."
    sources.from(layout.projectDirectory.dir("src/renderTest/shaders"))
    sources.include("**/*.vert", "**/*.frag", "**/*.comp")
    glslc = providers.gradleProperty("glslc").orElse("glslc")
    outputDir = layout.buildDirectory.dir("generated/renderTestShaders")
}
renderTestSources.resources.srcDir(compileRenderTestShaders)

// Run against the system Vulkan loader, so validation layers and driver selection (VK_DRIVER_FILES) work.
// -Pvulkan.loader=<path> overrides the loader; on macOS it defaults to Homebrew's.
val macOs = System.getProperty("os.name").lowercase().contains("mac")

fun JavaForkOptions.useSystemVulkan() {
    val loader = providers.gradleProperty("vulkan.loader")
        .orElse(if (macOs) "/opt/homebrew/lib/libvulkan.1.dylib" else "")
        .get()
    if (loader.isNotEmpty()) {
        systemProperty("org.lwjgl.vulkan.libname", loader)
        // Layer manifests name their library without a path (libVkLayer_khronos_validation.dylib),
        // so the dynamic linker must be able to find the loader's lib directory.
        environment("DYLD_FALLBACK_LIBRARY_PATH", File(loader).parent)
    }
    // Driver choice and loader logging, declared as inputs so the configuration cache doesn't replay stale values.
    listOf("VK_DRIVER_FILES", "VK_ICD_FILENAMES", "VK_LOADER_DEBUG").forEach { name ->
        providers.environmentVariable(name).orNull?.let { environment(name, it) }
    }
}

// Spike #11: `./gradlew :render:runVulkanSpike --args=--script`.
tasks.register<JavaExec>("runVulkanSpike") {
    group = "spike"
    description = "Opens a Vulkan window that clears every frame (#11)."
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass = "io.github.mmolokii.strata.render.spike.VulkanClearSpike"
    // LWJGL calls native code and still uses sun.misc.Unsafe; Java 25 warns about both unless they're allowed.
    jvmArgs("--enable-native-access=ALL-UNNAMED", "--sun-misc-unsafe-memory-access=allow")
    useSystemVulkan()
    if (macOs) jvmArgs("-XstartOnFirstThread")
}

// Golden images are approved on lavapipe, so use it unless the caller picked a driver.
val lavapipeManifests = listOf(
    "/opt/homebrew/opt/mesa/share/vulkan/icd.d",
    "/usr/local/opt/mesa/share/vulkan/icd.d",
    "/usr/share/vulkan/icd.d",
)

// `./gradlew renderTest` compares every scene with testdata/golden/render.
// `-Pgolden.approve=<scene>[,<scene>]` replaces those scenes' golden images instead.
tasks.register<Test>("renderTest") {
    group = "verification"
    description = "Renders each scene offscreen and compares it with its golden image."
    testClassesDirs = renderTestSources.output.classesDirs
    classpath = renderTestSources.runtimeClasspath
    useSystemVulkan()
    if ("VK_DRIVER_FILES" !in environment && "VK_ICD_FILENAMES" !in environment) {
        lavapipeManifests.map { fileTree(it) { include("lvp_icd*.json") } }
            .flatMap { it.files.sorted() }
            .firstOrNull()
            ?.let { environment("VK_DRIVER_FILES", it.path) }
    }
    systemProperty("java.awt.headless", "true")
    systemProperty("strata.golden.dir", rootProject.file("testdata/golden/render").path)
    systemProperty("strata.golden.out", layout.buildDirectory.dir("render-test").get().asFile.path)
    systemProperty("strata.golden.approve", providers.gradleProperty("golden.approve").getOrElse(""))
    testLogging {
        events("passed", "skipped", "failed")
        showStandardStreams = true
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
    // JaCoCo adds a method to LWJGL's callback interfaces, which LWJGL then rejects. render has no coverage tier.
    extensions.configure<JacocoTaskExtension> { isEnabled = false }
    // Gradle can't see a driver update, so never reuse an old result.
    outputs.upToDateWhen { false }
}

// `check` has no Vulkan driver in CI, but it still compiles the tests so they can't rot.
tasks.check {
    dependsOn(renderTestSources.classesTaskName)
}
