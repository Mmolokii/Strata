// Shared configuration lives in build-logic convention plugins (ADR 0006).
// Module build files only declare which convention they use and their dependencies.
plugins {
    base
}

// build-logic has its own tests (e.g. NativeTarget); run them with the rest of the build.
tasks.check {
    dependsOn(gradle.includedBuild("build-logic").task(":check"))
}
