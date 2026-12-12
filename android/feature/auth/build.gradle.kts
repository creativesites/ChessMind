plugins {
    alias(libs.plugins.chessmind.android.feature)
}

android { namespace = "app.chessmind.feature.auth" }

dependencies {
    implementation(project(":core:auth"))
}
