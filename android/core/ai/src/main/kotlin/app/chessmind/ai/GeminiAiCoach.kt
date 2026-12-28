package app.chessmind.ai

import app.chessmind.common.AppError
import app.chessmind.chess.explain.AnswerValidator
import app.chessmind.common.AppResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Model routing for the coach. Fast work (in-game explanations) goes to Gemini 4 Hydrogen, with Gemini 3.5 Flash-Lite
 * started alongside if Hydrogen is busy or slow (a hedged request). Thinking work (the post-game reflection) goes to Gemini 4 Neon,
 * falling back to Hydrogen and then Flash-Lite. Every answer passes [AnswerValidator]; a rejected answer counts as a failure and the next
 * model is tried.
 */
class GeminiAiCoach(
    private val client: GeminiClient,
    private val io: CoroutineDispatcher,
    private val fast: List<GeminiModel> = FAST,
    private val deep: List<GeminiModel> = DEEP,
) : AiCoach {
    override val available = true

    override suspend fun explain(request: ExplainRequest): AppResult<String> =
        run(fast, FAST_HEDGE_MS, CoachPrompts.explainSystem, CoachPrompts.explain(request), request.moves, maxChars = 480, budgetMs = 15_000)

    override suspend fun reflect(request: ReflectRequest): AppResult<String> =
        run(deep, DEEP_HEDGE_MS, CoachPrompts.reflectSystem, CoachPrompts.reflect(request), request.moves, maxChars = 900, budgetMs = 90_000)

    /**
     * Tries [models] in order of preference. Model i starts once the i models before it have failed, or [hedgeMs] × i
     * after the start, whichever comes first; the first valid answer wins and the others are cancelled.
     */
    private suspend fun run(
        models: List<GeminiModel>,
        hedgeMs: Long,
        system: String,
        prompt: String,
        allowed: Set<String>,
        maxChars: Int,
        budgetMs: Long,
    ): AppResult<String> {
        var lastError: AppError = AppError.Network
        // Attempts run in their own scope: a blocking HTTP read can't be interrupted, so the caller must not wait for
        // a slow loser to finish. Losers end at their own read timeout.
        val attemptsScope = CoroutineScope(io + SupervisorJob())
        val winner = CompletableDeferred<String?>()
        val failed = MutableStateFlow(0)
        val attempts = models.mapIndexed { i, model ->
            attemptsScope.launch {
                if (i > 0) withTimeoutOrNull(hedgeMs * i) { failed.first { it >= i } }
                if (winner.isCompleted) return@launch
                try {
                    val raw = client.generate(model, system, prompt)
                    when (val v = AnswerValidator.check(raw, allowed, maxChars)) {
                        is AnswerValidator.Verdict.Ok -> winner.complete(v.text)
                        is AnswerValidator.Verdict.Rejected -> lastError = AppError.Unknown("answer rejected: ${v.reason}")
                    }
                } catch (e: GeminiException) {
                    lastError = if (e.retryable) AppError.RateLimited else AppError.Unknown(e.message)
                    if (!e.retryable) winner.complete(null) // a bad key or request fails the same way everywhere
                } catch (_: java.io.IOException) {
                    lastError = AppError.Network
                }
                failed.update { it + 1 }
            }
        }
        attemptsScope.launch {
            attempts.joinAll()
            winner.complete(null)
        }
        val answer = try {
            withTimeoutOrNull(budgetMs) { winner.await() }
        } finally {
            attemptsScope.cancel()
        }
        return if (answer != null) AppResult.Ok(answer) else AppResult.Err(lastError)
    }

    companion object {
        val FAST = listOf(
            GeminiModel("gemini-4-hydrogen", thinkingLevel = "low", maxOutputTokens = 2048, timeoutMs = 12_000),
            GeminiModel("gemini-3.5-flash-lite", thinkingLevel = null, maxOutputTokens = 512, timeoutMs = 9_000),
        )
        val DEEP = listOf(
            GeminiModel("gemini-4-neon", thinkingLevel = "medium", maxOutputTokens = 4096, timeoutMs = 60_000),
            GeminiModel("gemini-4-hydrogen", thinkingLevel = "low", maxOutputTokens = 2048, timeoutMs = 40_000),
            GeminiModel("gemini-3.5-flash-lite", thinkingLevel = null, maxOutputTokens = 768, timeoutMs = 15_000),
        )

        /** In game: if Hydrogen hasn't answered in this long, Flash-Lite starts too. */
        const val FAST_HEDGE_MS = 2_500L
        /** After the game: models run one after another unless one is very slow. */
        const val DEEP_HEDGE_MS = 30_000L
    }
}
