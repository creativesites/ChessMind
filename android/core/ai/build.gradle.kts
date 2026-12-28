plugins {
    alias(libs.plugins.chessmind.android.library)
    alias(libs.plugins.chessmind.android.hilt)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "app.chessmind.core.ai"
    buildFeatures.buildConfig = true
    // The address of the deployed AI gateway (backend/README.md), e.g. -Pchessmind.aiGatewayUrl=https://api.example.com.
    // Empty until it is deployed: the coach then uses its own explanations.
    defaultConfig {
        val gateway = providers.gradleProperty("chessmind.aiGatewayUrl").orElse("").get()
        require(gateway.isEmpty() || gateway.startsWith("https://")) { "chessmind.aiGatewayUrl must start with https://" }
        buildConfigField("String", "GATEWAY_URL", "\"" + gateway.trimEnd('/').replace("\"", "") + "\"")
    }
    buildTypes {
        // TEST BUILDS ONLY (owner's decision, see docs/AI_PROVIDER_ARCHITECTURE.md "Interim: direct test key"): a Gemini
        // key from the git-ignored local.properties (`chessmind.geminiKey`) is compiled into debug builds so the coach can
        // be tried before the AI gateway is deployed. Release builds never carry a key; they will use the gateway.
        val key = providers.gradleProperty("chessmind.geminiKey")
            .orElse(
                providers.fileContents(rootProject.layout.projectDirectory.file("local.properties")).asText.map { text ->
                    text.lineSequence().map(String::trim).firstOrNull { it.startsWith("chessmind.geminiKey=") }
                        ?.substringAfter("=")?.trim().orEmpty()
                },
            )
            .orElse("")
            .get()
        debug { buildConfigField("String", "GEMINI_TEST_KEY", "\"" + key.replace("\"", "") + "\"") }
        release { buildConfigField("String", "GEMINI_TEST_KEY", "\"\"") }
    }
}

dependencies {
    api(project(":core:model"))
    api(project(":core:common"))
    implementation(project(":core:auth"))
    implementation(libs.chessmind.chess)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    testImplementation(libs.kotlinx.coroutines.test)
}
