plugins {
    alias(libs.plugins.chessmind.android.feature)
}

android { namespace = "app.chessmind.feature.match" }

dependencies {
    implementation(project(":core:auth"))
    implementation(project(":core:datastore"))
    implementation(project(":core:board"))
    implementation(project(":core:board3d"))
    implementation(project(":core:engine"))
    implementation(project(":core:data"))
    implementation(project(":core:ai"))
}
