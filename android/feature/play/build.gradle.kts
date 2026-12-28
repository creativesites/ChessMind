plugins {
    alias(libs.plugins.chessmind.android.feature)
}

android { namespace = "app.chessmind.feature.play" }

dependencies {
    implementation(project(":core:datastore"))
    implementation(libs.chessmind.chess)
}
