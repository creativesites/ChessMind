package app.chessmind.ai

import app.chessmind.common.AppResult

/**
 * The coach's voice (docs/AI_PROVIDER_ARCHITECTURE.md). Stockfish and the board supply every fact; the model only turns
 * those facts into words for the player. Requests carry chess content only: a position, moves, engine facts and the
 * coaching level. No names, emails or account data.
 */
interface AiCoach {
    /** False when this build has no AI route (release builds until the gateway is deployed). */
    val available: Boolean

    /** A short in-game explanation ("Explain more"). Fast models, a few seconds at most. */
    suspend fun explain(request: ExplainRequest): AppResult<String>

    /** A post-game reflection on the habits the coach saw. A thinking model; it may take longer. */
    suspend fun reflect(request: ReflectRequest): AppResult<String>
}

/** What the coach knows about one moment. [facts] are plain sentences built from Stockfish lines and board facts. */
data class ExplainRequest(
    val fen: String,
    val playerSide: String,
    val level: String,
    val question: String,
    val facts: List<String>,
    /** The only moves (SAN) the answer may mention. */
    val moves: Set<String>,
)

/** What happened in a finished game, as far as the coach saw it. */
data class ReflectRequest(
    val playerSide: String,
    val level: String,
    val result: String,
    val events: List<String>,
    val moves: Set<String>,
)

/** Used when the build has no AI route. */
class UnavailableAiCoach : AiCoach {
    override val available = false
    override suspend fun explain(request: ExplainRequest): AppResult<String> = AppResult.Err(app.chessmind.common.AppError.NotConfigured)
    override suspend fun reflect(request: ReflectRequest): AppResult<String> = AppResult.Err(app.chessmind.common.AppError.NotConfigured)
}
