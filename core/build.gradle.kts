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
