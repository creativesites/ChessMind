plugins {
    alias(libs.plugins.chessmind.android.library)
    alias(libs.plugins.chessmind.android.hilt)
}

android { namespace = "app.chessmind.core.datastore" }

dependencies {
    api(project(":core:model"))
    implementation(project(":core:common"))
    implementation(libs.androidx.datastore.preferences)
}
