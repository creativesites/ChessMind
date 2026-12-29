pluginManagement {
    includeBuild("build-logic")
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
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        maven("https://repo1.maven.org/maven2") { name = "MavenCentral" }
    }
}

rootProject.name = "ChessMind"

// Shared pure-Kotlin rules, also used by the backend (docs/ARCHITECTURE.md AD-1).
includeBuild("../shared/chess")

include(":app")
include(":core:model")
include(":core:common")
include(":core:designsystem")
include(":core:board")
include(":core:board3d")
include(":core:datastore")
include(":core:auth")
include(":core:testing")
include(":core:engine")
include(":core:data")
include(":core:ai")
include(":core:review")
include(":feature:onboarding")
include(":feature:auth")
include(":feature:home")
include(":feature:play")
include(":feature:match")
include(":feature:coach")
include(":feature:history")
include(":feature:review")
include(":feature:settings")
include(":feature:world")
