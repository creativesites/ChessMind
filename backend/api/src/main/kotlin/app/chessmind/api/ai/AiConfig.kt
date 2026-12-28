package app.chessmind.api.ai

/**
 * The AI gateway's settings (docs/AI_PROVIDER_ARCHITECTURE.md §4, §8). Model IDs are configuration, never code, so a
 * model can be swapped without a release of the service or the app.
 */
data class AiConfig(
    val project: String,
    val location: String,
    /** In order of preference. The next one is asked only when the one before could not take the request. */
    val explainModels: List<String>,
    val reflectModels: List<String>,
    val dailyPerUser: Int = 40,
    val dailyTotal: Int = 2_000,
) {
    companion object {
        /** Null when `AI_PROJECT` is unset: the gateway is off. Half a configuration fails at startup. */
        fun fromEnv(env: Map<String, String>): AiConfig? {
            val project = env["AI_PROJECT"]?.takeIf { it.isNotBlank() } ?: return null
            fun models(key: String) = env[key].orEmpty().split(',').map(String::trim).filter(String::isNotEmpty)
                .also { require(it.isNotEmpty()) { "$key must list at least one model when AI_PROJECT is set" } }
            fun limit(key: String, default: Int) = env[key]?.let { v -> requireNotNull(v.toIntOrNull()?.takeIf { it >= 0 }) { "$key must be a whole number" } } ?: default
            return AiConfig(
                project = project,
                location = env["AI_LOCATION"]?.takeIf { it.isNotBlank() } ?: "global",
                explainModels = models("AI_EXPLAIN_MODELS"),
                reflectModels = models("AI_REFLECT_MODELS"),
                dailyPerUser = limit("AI_DAILY_PER_USER", 40),
                dailyTotal = limit("AI_DAILY_TOTAL", 2_000),
            )
        }
    }
}
