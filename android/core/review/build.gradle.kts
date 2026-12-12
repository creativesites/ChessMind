plugins {
    alias(libs.plugins.chessmind.android.library)
    alias(libs.plugins.chessmind.android.hilt)
    alias(libs.plugins.kotlin.serialization)
}

android { namespace = "app.chessmind.core.review" }

dependencies {
    api(project(":core:data"))
    api(project(":core:engine"))
    implementation(project(":core:common"))
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(project(":core:testing"))
}
