pluginManagement {
    includeBuild("build-logic")
}

dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        mavenCentral()
    }
}

rootProject.name = "strata"

// Module layout and dependency direction: BUILD_PROMPT §2 and DESIGN.md §2.
include(
    "core",
    "geology",
    "world",
    "server",
    "protocol",
    "render",
    "client",
    "atlas",
    "app",
    "bench",
)
