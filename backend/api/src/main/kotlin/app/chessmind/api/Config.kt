package app.chessmind.api

/**
 * Runtime configuration from environment variables (set on the Cloud Run service; docs/FIREBASE_GCP_ARCHITECTURE.md §3).
 * Nothing here is secret: project IDs and numbers are public identifiers. Provider keys never pass through env vars;
 * they come from Secret Manager when the AI gateway lands (M7).
 */
data class Config(
    val port: Int,
    val firebaseProjectId: String,
    val firebaseProjectNumber: String,
    val appCheck: AppCheckMode,
) {
    companion object {
        fun fromEnv(env: Map<String, String> = System.getenv()): Config = Config(
            port = env["PORT"]?.toIntOrNull() ?: 8080,
            firebaseProjectId = env.required("FIREBASE_PROJECT_ID"),
            firebaseProjectNumber = env.required("FIREBASE_PROJECT_NUMBER"),
            // Start in MONITOR to measure how many genuine clients would fail, then switch to ENFORCE (SECURITY §3).
            appCheck = AppCheckMode.valueOf(env["APP_CHECK_MODE"]?.uppercase() ?: "ENFORCE"),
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
