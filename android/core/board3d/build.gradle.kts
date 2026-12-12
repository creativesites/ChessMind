plugins {
    alias(libs.plugins.chessmind.android.library)
    alias(libs.plugins.chessmind.android.compose)
}

android { namespace = "app.chessmind.core.board3d" }

dependencies {
    api(project(":core:board"))
    implementation(project(":core:designsystem"))
    implementation(libs.filament.android)
    implementation(libs.filament.gltfio)
    implementation(libs.filament.utils)
    testImplementation(libs.junit)
}
