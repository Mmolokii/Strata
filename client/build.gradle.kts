plugins {
    id("strata.lwjgl-conventions")
}

dependencies {
    implementation(project(":core"))
    implementation(project(":protocol"))
    implementation(project(":render"))
}
