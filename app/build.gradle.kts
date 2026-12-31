import strata.build.NativeTarget
import strata.build.defaultVulkanDriver
import strata.build.onMacOs
import strata.build.useSystemVulkan

plugins {
    id("strata.lwjgl-conventions")
    id("strata.application-conventions")
}

dependencies {
    implementation(project(":core"))
    implementation(project(":client"))
    implementation(project(":server"))
    implementation(project(":protocol"))
}

// The platform being built for, which -Pstrata.natives can make different from this machine.
val nativeTarget = NativeTarget.resolve(
    providers.gradleProperty(NativeTarget.PROPERTY).orNull,
    providers.systemProperty("os.name").get(),
    providers.systemProperty("os.arch").get(),
)

application {
    mainClass = "io.github.mmolokii.strata.app.StrataMain"
    applicationDefaultJvmArgs = buildList {
        // GLFW must own the process's main thread on macOS. Java on other systems rejects this option.
        if (nativeTarget.isMacOs) add("-XstartOnFirstThread")
        add("--enable-native-access=ALL-UNNAMED")
        add("--sun-misc-unsafe-memory-access=allow") // LWJGL 3.4 still uses sun.misc.Unsafe
    }
}

// Development runs check every Vulkan call with the validation layer; a released app doesn't.
tasks.named<JavaExec>("run") {
    useSystemVulkan(providers)
    // Homebrew's mesa adds a second macOS driver, which the loader would otherwise pick (ADR 0007).
    if (onMacOs()) defaultVulkanDriver(listOf(file("/opt/homebrew/etc/vulkan/icd.d/MoltenVK_icd.json")))
    systemProperty("strata.vulkan.validation", "true")
}
