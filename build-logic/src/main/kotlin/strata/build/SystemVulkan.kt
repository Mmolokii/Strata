package strata.build

import java.io.File
import org.gradle.api.provider.ProviderFactory
import org.gradle.process.JavaForkOptions

private const val HOMEBREW_LOADER = "/opt/homebrew/lib/libvulkan.1.dylib"

/** Whether the build is running on macOS. */
fun onMacOs(): Boolean = System.getProperty("os.name").lowercase().contains("mac")

/**
 * Runs a JVM against the system Vulkan loader, so validation layers and driver selection (VK_DRIVER_FILES) work.
 * `-Pvulkan.loader=<path>` overrides the loader; on macOS it defaults to Homebrew's.
 */
fun JavaForkOptions.useSystemVulkan(providers: ProviderFactory) {
    val loader = providers.gradleProperty("vulkan.loader").getOrElse(if (onMacOs()) HOMEBREW_LOADER else "")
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

/** Uses the first driver manifest in [manifests] that exists, unless the caller picked a driver. */
fun JavaForkOptions.defaultVulkanDriver(manifests: List<File>) {
    if ("VK_DRIVER_FILES" in environment || "VK_ICD_FILENAMES" in environment) return
    manifests.firstOrNull { it.isFile }?.let { environment("VK_DRIVER_FILES", it.path) }
}
