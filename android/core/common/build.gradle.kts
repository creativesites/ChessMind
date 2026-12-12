plugins {
    alias(libs.plugins.chessmind.android.library)
    alias(libs.plugins.chessmind.android.hilt)
}

android { namespace = "app.chessmind.core.common" }

dependencies {
    api(libs.kotlinx.coroutines.android)
}
