plugins {
    alias(libs.plugins.chessmind.android.feature)
}

android { namespace = "app.chessmind.feature.home" }

dependencies {
    implementation(project(":core:auth"))
    implementation(project(":core:datastore"))
    implementation(project(":core:data"))
}
