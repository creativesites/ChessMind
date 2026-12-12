plugins {
    alias(libs.plugins.chessmind.android.library)
    alias(libs.plugins.chessmind.android.compose)
}

android { namespace = "app.chessmind.core.board" }

dependencies {
    api(libs.chessmind.chess)
    implementation(project(":core:designsystem"))
}
