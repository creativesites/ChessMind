pluginManagement {
    repositories {
        // Route each group to the repository that hosts it, so Gradle doesn't probe the others.
        exclusiveContent {
            forRepository { gradlePluginPortal() }
            filter { includeGroupByRegex("org\\.gradle.*") }
        }
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        maven("https://repo1.maven.org/maven2") { name = "MavenCentral" }
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        // Route each group to the repository that hosts it, so Gradle doesn't probe the others.
        exclusiveContent {
            forRepository { gradlePluginPortal() }
            filter { includeGroupByRegex("org\\.gradle.*") }
        }
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        maven("https://repo1.maven.org/maven2") { name = "MavenCentral" }
        gradlePluginPortal()
    }
    versionCatalogs {
        create("libs") { from(files("../gradle/libs.versions.toml")) }
    }
}

rootProject.name = "build-logic"
include(":convention")
