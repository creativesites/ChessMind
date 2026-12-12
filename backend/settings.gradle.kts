pluginManagement {
    repositories {
        exclusiveContent {
            forRepository { gradlePluginPortal() }
            filter { includeGroupByRegex("org\\.gradle.*") }
        }
        maven("https://repo1.maven.org/maven2") { name = "MavenCentral" }
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        maven("https://repo1.maven.org/maven2") { name = "MavenCentral" }
    }
}

rootProject.name = "chessmind-backend"

// Same rules library as the app (docs/ARCHITECTURE.md AD-1): the server validates every move with it from M3.
includeBuild("../shared/chess")

include(":api")
