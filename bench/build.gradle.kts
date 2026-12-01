plugins {
    id("strata.java-conventions")
}

dependencies {
    implementation(project(":core"))
    implementation(project(":geology"))
    implementation(project(":world"))
    implementation(project(":server"))
    implementation(project(":protocol"))
}
