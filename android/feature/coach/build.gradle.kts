plugins {
    alias(libs.plugins.chessmind.android.feature)
}

android { namespace = "app.chessmind.feature.coach" }

dependencies {
    implementation(project(":core:review"))
    implementation(project(":core:board"))
    implementation(project(":core:board3d"))
    implementation(project(":core:datastore"))
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(project(":core:testing"))
}
