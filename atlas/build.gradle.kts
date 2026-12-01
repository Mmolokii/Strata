plugins {
    id("strata.application-conventions")
}

dependencies {
    implementation(project(":core"))
    implementation(project(":geology"))
    implementation(project(":world"))
}

application {
    mainClass = "io.github.mmolokii.strata.atlas.AtlasMain"
}
