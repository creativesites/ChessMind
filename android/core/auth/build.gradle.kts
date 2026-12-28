plugins {
    alias(libs.plugins.chessmind.android.library)
    alias(libs.plugins.chessmind.android.hilt)
}

android {
    namespace = "app.chessmind.core.auth"
    buildFeatures.buildConfig = true
    buildTypes {
        // Test builds (debug, and the app's optimised "internal" build, which uses this library's debug variant) use
        // device-local accounts and skip sign-in with a local test player (LocalDebugAuthRepository). Never in release.
        val skipSignIn = providers.gradleProperty("chessmind.skipSignIn").orElse("true").get().toBoolean()
        debug {
            buildConfigField("boolean", "LOCAL_AUTH", "true")
            buildConfigField("boolean", "SKIP_SIGN_IN", skipSignIn.toString())
        }
        release {
            buildConfigField("boolean", "LOCAL_AUTH", "false")
            buildConfigField("boolean", "SKIP_SIGN_IN", "false")
        }
    }
}

dependencies {
    api(project(":core:model"))
    api(project(":core:common"))
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.appcheck)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services)
    implementation(libs.googleid)

    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.ext.junit)
}
