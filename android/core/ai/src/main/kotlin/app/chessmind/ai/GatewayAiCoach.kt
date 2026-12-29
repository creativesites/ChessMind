package app.chessmind.ai

import app.chessmind.auth.ApiCredentials
import app.chessmind.chess.explain.AnswerValidator
import app.chessmind.common.AppError
import app.chessmind.common.AppResult
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.runInterruptible
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/**
 * The coach through our own gateway (backend `POST /v1/coach/…`). The app names a task and sends facts; prompts, models
 * and budgets are the server's business. One attempt only: when it fails, the caller shows the coach's own words.
 */
class GatewayAiCoach(
    private val baseUrl: String,
    private val credentials: ApiCredentials,
    private val io: CoroutineDispatcher,
) : AiCoach {
    override val available = true

    override suspend fun explain(request: ExplainRequest): AppResult<String> = post("explain", request.moves, maxChars = 480, timeoutMs = 15_000) {
        put("fen", request.fen)
        put("playerSide", request.playerSide)
        put("level", request.level)
        put("question", line(request.question))
        lines("facts", request.facts)
    }

    override suspend fun reflect(request: ReflectRequest): AppResult<String> = post("reflect", request.moves, maxChars = 900, timeoutMs = 50_000) {
        put("playerSide", request.playerSide)
        put("level", request.level)
        put("result", line(request.result))
        lines("events", request.events)
    }

    private suspend fun post(task: String, moves: Set<String>, maxChars: Int, timeoutMs: Int, body: JsonObjectBuilder.() -> Unit): AppResult<String> {
        val idToken = credentials.idToken() ?: return AppResult.Err(AppError.NotConfigured)
        val appCheck = credentials.appCheckToken()
        val allowed = moves.map { it.trim().removePrefix("...").removePrefix("…") }.filter(SAN::matches).take(MAX_MOVES)
        val json = buildJsonObject {
            body()
            putJsonArray("moves") { allowed.forEach { add(it) } }
        }.toString()
        return runInterruptible(io) {
            val connection = (URL("$baseUrl/v1/coach/$task").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 5_000
                readTimeout = timeoutMs
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("Authorization", "Bearer $idToken")
                appCheck?.let { setRequestProperty("X-Firebase-AppCheck", it) }
                setRequestProperty("Idempotency-Key", UUID.randomUUID().toString())
            }
            try {
                connection.outputStream.use { it.write(json.toByteArray()) }
                when (val code = connection.responseCode) {
                    200 -> read(connection.inputStream.bufferedReader().use { it.readText() }, allowed.toSet(), maxChars)
                    429 -> AppResult.Err(AppError.RateLimited)
                    else -> AppResult.Err(AppError.Unknown("coach gateway HTTP $code"))
                }
            } catch (_: IOException) {
                AppResult.Err(AppError.Network)
            } finally {
                connection.disconnect()
            }
        }
    }

    /** The gateway has checked the answer already; checking again costs nothing and keeps a wrong move off the board. */
    private fun read(response: String, allowed: Set<String>, maxChars: Int): AppResult<String> {
        val text = runCatching { Json.parseToJsonElement(response).jsonObject["text"]?.jsonPrimitive?.contentOrNull }.getOrNull().orEmpty()
        return when (val v = AnswerValidator.check(text, allowed, maxChars)) {
            is AnswerValidator.Verdict.Ok -> AppResult.Ok(v.text)
            is AnswerValidator.Verdict.Rejected -> AppResult.Err(AppError.Unknown("answer rejected: ${v.reason}"))
        }
    }

    private fun JsonObjectBuilder.lines(key: String, values: List<String>) =
        putJsonArray(key) { values.map(::line).filter(String::isNotEmpty).take(MAX_FACTS).forEach { add(it) } }

    /** The gateway takes single short lines (its limits are in CoachGateway.kt). */
    private fun line(s: String) = s.replace(Regex("""\s+"""), " ").trim().take(MAX_LINE)

    private companion object {
        val SAN = Regex("""(O-O(-O)?|[KQRBN]?[a-h]?[1-8]?x?[a-h][1-8](=[QRBN])?)[+#]?""")
        const val MAX_FACTS = 40
        const val MAX_MOVES = 80
        const val MAX_LINE = 400
    }
}
