plugins {
    alias(libs.plugins.chessmind.android.library)
}

android { namespace = "app.chessmind.core.testing" }

// Fakes shared by unit tests. Never a dependency of production code.
dependencies {
    api(project(":core:auth"))
    api(project(":core:datastore"))
    api(project(":core:data"))
    api(project(":core:engine"))
    api(project(":core:ai"))
    api(libs.junit)
    api(libs.kotlinx.coroutines.test)
}
