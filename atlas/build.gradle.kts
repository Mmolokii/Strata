plugins {
    id("strata.application-conventions")
}

dependencies {
    implementation(project(":core"))
    implementation(project(":geology"))
    implementation(project(":world"))
    implementation("org.apache.logging.log4j:log4j-core:2.14.1")
}

application {
    mainClass = "io.github.mmolokii.strata.atlas.AtlasMain"
}
