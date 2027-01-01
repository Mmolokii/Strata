plugins {
    id("strata.java-conventions")
}

// Puts the build's version on the classpath so StrataVersion can report it.
val generatedVersionDir = layout.buildDirectory.dir("generated/version")
val generateVersionResource = tasks.register<WriteProperties>("generateVersionResource") {
    destinationFile = generatedVersionDir.map {
        it.file("io/github/mmolokii/strata/core/strata-version.properties")
    }
    property("version", project.version.toString())
}

sourceSets.main {
    resources.srcDir(generatedVersionDir)
}

tasks.processResources {
    dependsOn(generateVersionResource)
}

// MaterialsTest checks that the documented materials match the code.
tasks.test {
    val page = rootProject.layout.projectDirectory.file("docs/materials.md")
    inputs.file(page).withPathSensitivity(PathSensitivity.NONE).withPropertyName("materialsPage")
    systemProperty("strata.materials.page", page.asFile.path)
}
