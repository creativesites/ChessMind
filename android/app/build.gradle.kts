plugins {
    alias(libs.plugins.chessmind.android.application)
    alias(libs.plugins.chessmind.android.compose)
    alias(libs.plugins.chessmind.android.hilt)
    alias(libs.plugins.kotlin.serialization)
}

// Firebase config is per-environment and never committed (docs/SECURITY_AND_PRIVACY.md §4). Without it the app runs
// with local test accounts on debug builds; see core/auth AuthModule.
if (file("google-services.json").exists()) {
    apply(plugin = libs.plugins.google.services.get().pluginId)
}

android {
    namespace = "app.chessmind"
    defaultConfig {
        applicationId = "app.chessmind"
        versionCode = 11
        versionName = "0.10.0"
    }
    buildFeatures.buildConfig = true
    // Stockfish is an executable packaged as libstockfish.so. It must be extracted to nativeLibraryDir to be run, and
    // the NNUE net is stored uncompressed so it copies out quickly (core/engine).
    packaging.jniLibs.useLegacyPackaging = true
    androidResources.noCompress += "nnue"
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        // TEST BUILDS ONLY: the release build's speed (R8, not debuggable, baseline profile) with the test-build
        // features of the libraries' debug variants (the Gemini test key, skipped sign-in). Signed with the debug key and
        // never published; judge animation smoothness on this build, not on debug.
        create("internal") {
            initWith(getByName("release"))
            isDebuggable = false
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("debug")
            versionNameSuffix = "-internal"
            proguardFile("proguard-internal.pro")
        }
    }
}

dependencies {
    implementation(project(":core:designsystem"))
    implementation(project(":core:common"))
    implementation(project(":core:auth"))
    implementation(project(":core:datastore"))
    implementation(project(":core:engine"))
    implementation(project(":core:data"))
    implementation(project(":feature:onboarding"))
    implementation(project(":feature:auth"))
    implementation(project(":feature:home"))
    implementation(project(":feature:play"))
    implementation(project(":feature:match"))
    implementation(project(":feature:coach"))
    implementation(project(":feature:history"))
    implementation(project(":feature:settings"))
    implementation(project(":feature:review"))
    implementation(project(":feature:world"))
    implementation(project(":core:review"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.profileinstaller)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.kotlinx.serialization.json)

    implementation(project(":core:board"))
    testImplementation(project(":core:board3d"))
    testImplementation(project(":core:testing"))
}
