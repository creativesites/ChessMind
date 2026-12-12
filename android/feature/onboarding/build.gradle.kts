plugins {
    alias(libs.plugins.chessmind.android.feature)
}

android { namespace = "app.chessmind.feature.onboarding" }

dependencies {
    implementation(project(":core:board"))
    implementation(project(":core:datastore"))
}
