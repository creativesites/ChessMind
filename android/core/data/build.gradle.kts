plugins {
    alias(libs.plugins.chessmind.android.library)
    alias(libs.plugins.chessmind.android.hilt)
    alias(libs.plugins.kotlin.serialization)
}

android { namespace = "app.chessmind.core.data" }

dependencies {
    api(project(":core:model"))
    api(libs.chessmind.chess)
    implementation(project(":core:common"))
    implementation(libs.kotlinx.serialization.json)
}
