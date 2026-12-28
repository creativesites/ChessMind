package app.chessmind.api

import app.chessmind.api.ai.AiConfig

/**
 * Runtime configuration from environment variables (set on the Cloud Run service; docs/FIREBASE_GCP_ARCHITECTURE.md §3).
 * Nothing here is secret: project IDs and numbers are public identifiers. Gemini is reached through Vertex AI with the
 * service's own identity, so there is no provider key.
 */
data class Config(
    val port: Int,
    val firebaseProjectId: String,
    val firebaseProjectNumber: String,
    val appCheck: AppCheckMode,
    /** Null until the AI gateway is configured; the coach endpoints then answer 503 and the app uses its own words. */
    val ai: AiConfig? = null,
) {
    companion object {
        fun fromEnv(env: Map<String, String> = System.getenv()): Config = Config(
            port = env["PORT"]?.toIntOrNull() ?: 8080,
            firebaseProjectId = env.required("FIREBASE_PROJECT_ID"),
            firebaseProjectNumber = env.required("FIREBASE_PROJECT_NUMBER"),
            // Start in MONITOR to measure how many genuine clients would fail, then switch to ENFORCE (SECURITY §3).
            appCheck = AppCheckMode.valueOf(env["APP_CHECK_MODE"]?.uppercase() ?: "ENFORCE"),
            ai = AiConfig.fromEnv(env),
        )

        private fun Map<String, String>.required(key: String) =
            this[key]?.takeIf { it.isNotBlank() } ?: error("Missing required environment variable $key")
    }
}

enum class AppCheckMode {
    /** Reject requests without a valid App Check token. */
    ENFORCE,

    /** Accept, but log (without the token) so rollout can be measured. */
    MONITOR,
}
