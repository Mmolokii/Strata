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

application {
    mainClass = "io.github.mmolokii.strata.app.StrataMain"
    applicationDefaultJvmArgs = buildList {
        // GLFW must own the process's main thread on macOS.
        if (System.getProperty("os.name").lowercase().contains("mac")) add("-XstartOnFirstThread")
        add("--enable-native-access=ALL-UNNAMED")
        add("--sun-misc-unsafe-memory-access=allow") // LWJGL 3.4 still uses sun.misc.Unsafe
    }
}
