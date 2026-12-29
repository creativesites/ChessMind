plugins {
    alias(libs.plugins.chessmind.android.feature)
}

android {
    namespace = "app.chessmind.feature.world"
    // The world's page is shared with the browser prototype (../../../world/README.md) and packaged as is.
    sourceSets["main"].assets.directories += rootDir.resolve("../world").path
    androidResources.ignoreAssetsPattern = "!*.md:!.*"
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:data"))
    implementation(project(":core:datastore"))
    implementation(project(":core:engine"))
    implementation(project(":core:review"))
    implementation(project(":core:ai"))
    implementation(libs.chessmind.chess)
    implementation(libs.androidx.webkit)
    implementation(libs.androidx.activity.compose)
    testImplementation(libs.kotlinx.coroutines.test)
}
