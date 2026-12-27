plugins {
    `kotlin-dsl`
}

dependencies {
    implementation(libs.spotless.plugin)
    implementation(libs.errorprone.plugin)

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.test {
    useJUnitPlatform()
}
