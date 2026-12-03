plugins {
    id("strata.lwjgl-conventions")
}

dependencies {
    implementation(project(":core"))
}

// Spike #11: `./gradlew :render:runVulkanSpike --args=--script`.
// Uses the system Vulkan loader so validation layers and driver selection (VK_DRIVER_FILES) work.
// -Pvulkan.loader=<path> overrides the loader; on macOS it defaults to Homebrew's.
tasks.register<JavaExec>("runVulkanSpike") {
    group = "spike"
    description = "Opens a Vulkan window that clears every frame (#11)."
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass = "io.github.mmolokii.strata.render.spike.VulkanClearSpike"
    jvmArgs("--enable-native-access=ALL-UNNAMED")
    val macOs = System.getProperty("os.name").lowercase().contains("mac")
    if (macOs) jvmArgs("-XstartOnFirstThread")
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
    // LWJGL 3.4 still uses sun.misc.Unsafe; Java 25 warns on first use unless allowed.
    jvmArgs("--sun-misc-unsafe-memory-access=allow")
}
