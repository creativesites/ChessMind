plugins {
    alias(libs.plugins.chessmind.android.feature)
}

android { namespace = "app.chessmind.feature.settings" }

dependencies {
    implementation(project(":core:data"))
    implementation(project(":core:review"))
    implementation(project(":core:auth"))
    implementation(project(":core:board"))
    implementation(project(":core:datastore"))
}
