// Modules that talk to the GPU or the window system (render, client, app).
// Headless modules must never apply this (ADR 0003); #7 makes that a build failure.
plugins {
    id("strata.java-conventions")
}

val libs = the<VersionCatalogsExtension>().named("libs")

// Pinned to Apple silicon for now, as in the July 2026 skeleton.
// #4 replaces this with natives chosen per host OS and architecture.
val lwjglNatives = "natives-macos-arm64"

dependencies {
    implementation(platform(libs.findLibrary("lwjgl-bom").get()))
    implementation(libs.findLibrary("lwjgl-core").get())
    implementation(libs.findLibrary("lwjgl-glfw").get())
    implementation(libs.findLibrary("lwjgl-vulkan").get())
    implementation(libs.findLibrary("joml").get())

    runtimeOnly(variantOf(libs.findLibrary("lwjgl-core").get()) { classifier(lwjglNatives) })
    runtimeOnly(variantOf(libs.findLibrary("lwjgl-glfw").get()) { classifier(lwjglNatives) })
}
