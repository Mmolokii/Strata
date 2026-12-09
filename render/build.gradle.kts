import javax.inject.Inject

plugins {
    id("strata.lwjgl-conventions")
}

dependencies {
    implementation(project(":core"))
}

// GLSL in src/main/shaders is compiled to SPIR-V by glslc (shaderc) and packaged under /shaders on the classpath.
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

val compileShaders = tasks.register<CompileShaders>("compileShaders") {
    group = "build"
    description = "Compiles GLSL in src/main/shaders to SPIR-V with glslc."
    sources.from(layout.projectDirectory.dir("src/main/shaders"))
    sources.include("**/*.vert", "**/*.frag", "**/*.comp")
    glslc = providers.gradleProperty("glslc").orElse("glslc")
    outputDir = layout.buildDirectory.dir("generated/shaders")
}
sourceSets.main { resources.srcDir(compileShaders) }

// Spikes run against the system Vulkan loader so validation layers and driver selection (VK_DRIVER_FILES) work.
// -Pvulkan.loader=<path> overrides the loader; on macOS it defaults to Homebrew's.
val macOs = System.getProperty("os.name").lowercase().contains("mac")

fun JavaExec.useSystemVulkan() {
    classpath = sourceSets.main.get().runtimeClasspath
    jvmArgs("--enable-native-access=ALL-UNNAMED")
    // LWJGL 3.4 still uses sun.misc.Unsafe; Java 25 warns on first use unless allowed.
    jvmArgs("--sun-misc-unsafe-memory-access=allow")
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
    mainClass = "io.github.mmolokii.strata.render.spike.VulkanClearSpike"
    useSystemVulkan()
    if (macOs) jvmArgs("-XstartOnFirstThread")
}

// Spike #12: renders offscreen and compares with testdata/golden/spike/triangle.png. `--args=--update` re-approves.
tasks.register<JavaExec>("runOffscreenSpike") {
    group = "spike"
    description = "Renders a triangle with no window, reads it back and compares it with the golden image (#12)."
    mainClass = "io.github.mmolokii.strata.render.spike.OffscreenTriangleSpike"
    useSystemVulkan()
    jvmArgs("-Djava.awt.headless=true")
    // An argument provider, not args(), so `--args=--update` adds to these instead of replacing them.
    val out = layout.buildDirectory.dir("spike-render").get().asFile.absolutePath
    val golden = rootProject.layout.projectDirectory.file("testdata/golden/spike/triangle.png").asFile.absolutePath
    argumentProviders.add(CommandLineArgumentProvider { listOf("--out", out, "--golden", golden) })
}
