// Modules that talk to the GPU or the window system (render, client, app).
// Headless modules must never apply this (ADR 0003); checkModuleBoundaries fails if one does.
import strata.build.NativeTarget

plugins {
    id("strata.java-conventions")
}

val libs = the<VersionCatalogsExtension>().named("libs")

// Natives for the host by default; -Pstrata.natives=<id> builds for another platform (NativeTarget).
val nativeTarget = NativeTarget.resolve(
    providers.gradleProperty(NativeTarget.PROPERTY).orNull,
    providers.systemProperty("os.name").get(),
    providers.systemProperty("os.arch").get(),
)

dependencies {
    implementation(platform(libs.findLibrary("lwjgl-bom").get()))
    implementation(libs.findLibrary("lwjgl-core").get())
    implementation(libs.findLibrary("lwjgl-glfw").get())
    implementation(libs.findLibrary("lwjgl-vulkan").get())
    implementation(libs.findLibrary("joml").get())

    runtimeOnly(variantOf(libs.findLibrary("lwjgl-core").get()) { classifier(nativeTarget.classifier) })
    runtimeOnly(variantOf(libs.findLibrary("lwjgl-glfw").get()) { classifier(nativeTarget.classifier) })
}

tasks.withType<Test>().configureEach {
    // LWJGL calls native code through the FFM API and still uses sun.misc.Unsafe;
    // Java 25 warns about both unless they're allowed.
    jvmArgs("--enable-native-access=ALL-UNNAMED", "--sun-misc-unsafe-memory-access=allow")
}
