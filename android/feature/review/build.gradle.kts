plugins {
    alias(libs.plugins.chessmind.android.feature)
}

android { namespace = "app.chessmind.feature.review" }

dependencies {
    implementation(project(":core:review"))
    implementation(project(":core:engine"))
    implementation(project(":core:board"))
    implementation(project(":core:board3d"))
    implementation(project(":core:datastore"))
    implementation(project(":core:ai"))
    testImplementation(libs.kotlinx.coroutines.test)
}
