package app.chessmind.api.ai

import app.chessmind.api.ApiException
import app.chessmind.api.FirebaseUser
import app.chessmind.chess.Position
import app.chessmind.chess.explain.AnswerValidator
import io.ktor.http.HttpStatusCode
import io.ktor.server.auth.principal
import io.ktor.server.request.receiveChannel
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.RoutingContext
import io.ktor.server.routing.post
import io.ktor.utils.io.readBuffer
import java.security.MessageDigest
import java.time.Clock
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.io.readByteArray
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory

/** One moment to put into words. Facts come from Stockfish and the board on the phone; the model only words them. */
@Serializable
data class ExplainBody(val fen: String, val playerSide: String, val level: String, val question: String, val facts: List<String>, val moves: List<String>)

@Serializable
data class ReflectBody(val playerSide: String, val level: String, val result: String, val events: List<String>, val moves: List<String>)

@Serializable
data class CoachText(val text: String)

/**
 * The coach's AI gateway (docs/AI_PROVIDER_ARCHITECTURE.md). Order of work: check the request, look in the cache, count
 * it against the budgets, ask one model at a time, check the answer. Whenever there is no checked answer the endpoint
 * says so and the app shows its own explanation.
 *
 * Cache and counters are in memory, so they are per instance: run one instance, or move them to Firestore first.
 */
class CoachGateway(private val models: ModelClient, private val config: AiConfig, private val clock: Clock = Clock.systemUTC()) {
    private val log = LoggerFactory.getLogger("app.chessmind.api.ai")
    private val budget = DailyBudget(config.dailyPerUser, config.dailyTotal, clock)
    private val cache = object : LinkedHashMap<String, String>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>) = size > CACHE_SIZE
    }

    suspend fun explain(uid: String, b: ExplainBody): String {
        check(b.playerSide, b.level, b.question, b.facts, b.moves)
        if (b.fen.length > 100 || runCatching { Position.fromFen(b.fen) }.isFailure) invalid("fen")
        val prompt = buildString {
            appendLine("Position (FEN): ${b.fen}")
            appendLine("The player is ${b.playerSide}. Coaching level: ${b.level}.")
            appendLine("Facts:")
            b.facts.forEach { appendLine("- $it") }
            appendLine(allowed(b.moves))
            append(b.question)
        }
        return answer(uid, Task.EXPLAIN, config.explainModels, prompt, b.moves.toSet())
    }

    suspend fun reflect(uid: String, b: ReflectBody): String {
        check(b.playerSide, b.level, b.result, b.events, b.moves)
        val prompt = buildString {
            appendLine("The player had ${b.playerSide}. Coaching level: ${b.level}. Result: ${b.result}.")
            appendLine("Coaching moments in this game:")
            if (b.events.isEmpty()) appendLine("- None: the coach did not need to step in.") else b.events.forEach { appendLine("- $it") }
            appendLine(allowed(b.moves))
            append("Write the reflection.")
        }
        return answer(uid, Task.REFLECT, config.reflectModels, prompt, b.moves.toSet())
    }

    private suspend fun answer(uid: String, task: Task, ids: List<String>, prompt: String, moves: Set<String>): String {
        val key = sha256("${task.name}|${task.version}|$prompt")
        synchronized(cache) { cache[key] }?.let { return it }
        when (budget.take(uid)) {
            DailyBudget.Verdict.OK -> Unit
            DailyBudget.Verdict.USER -> throw ApiException(HttpStatusCode.TooManyRequests, "ai_quota", "That’s all the coach’s extra explanations for today")
            DailyBudget.Verdict.TOTAL -> {
                log.warn("AI daily budget used up")
                throw unavailable()
            }
        }
        val started = clock.instant()
        for (id in ids) {
            val left = task.deadline - Duration.between(started, clock.instant())
            if (left < MIN_CALL) break
            val before = clock.instant()
            val result = models.generate(id, ModelRequest(task.system, prompt, task.maxTokens), left)
            val ms = Duration.between(before, clock.instant()).toMillis()
            // Metadata only: never the prompt, the answer or who asked.
            when (result) {
                is ModelResult.Failure -> {
                    log.warn("ai task={} model={} ms={} failure={}", task.name, id, ms, result.kind)
                    if (!result.kind.triesNext) break
                }
                is ModelResult.Success -> {
                    val verdict = AnswerValidator.check(result.text, moves, task.maxChars)
                    log.info("ai task={} model={} ms={} tokens={} accepted={}", task.name, id, ms, result.tokens, verdict is AnswerValidator.Verdict.Ok)
                    if (verdict !is AnswerValidator.Verdict.Ok) break
                    synchronized(cache) { cache[key] = verdict.text }
                    return verdict.text
                }
            }
        }
        throw unavailable()
    }

    /** The app sends short sentences it built itself. Anything else is refused, so this can't serve as a free chatbot. */
    private fun check(side: String, level: String, line: String, facts: List<String>, moves: List<String>) {
        if (side !in SIDES) invalid("playerSide")
        if (level.lowercase() !in LEVELS) invalid("level")
        if (!sentence(line)) invalid("text")
        if (facts.size > MAX_FACTS || !facts.all(::sentence)) invalid("facts")
        if (moves.size > MAX_MOVES || !moves.all { SAN.matches(it) }) invalid("moves")
    }

    private fun sentence(s: String) = s.isNotBlank() && s.length <= MAX_LINE && s.none { it.isISOControl() }
    private fun allowed(moves: List<String>) = "Allowed moves to mention: ${moves.joinToString(", ").ifEmpty { "none" }}."
    private fun invalid(field: String): Nothing = throw ApiException(HttpStatusCode.BadRequest, "invalid", "Invalid $field")
    private fun unavailable() = ApiException(HttpStatusCode.ServiceUnavailable, "ai_unavailable", "The coach has no extra explanation right now")
    private fun sha256(s: String) = MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    private enum class Task(val version: String, val deadline: Duration, val maxTokens: Int, val maxChars: Int) {
        EXPLAIN("v2", Duration.ofSeconds(12), 2_048, 480),
        REFLECT("v2", Duration.ofSeconds(45), 4_096, 900);

        val system: String by lazy {
            val path = "/prompts/${name.lowercase()}/$version.md"
            checkNotNull(CoachGateway::class.java.getResource(path)) { "Missing prompt $path" }.readText().trim()
        }
    }

    private companion object {
        val SIDES = setOf("White", "Black")
        val LEVELS = setOf("subtle", "guided", "direct")
        val SAN = Regex("""(O-O(-O)?|[KQRBN]?[a-h]?[1-8]?x?[a-h][1-8](=[QRBN])?)[+#]?""")
        val MIN_CALL: Duration = Duration.ofSeconds(2)
        const val MAX_FACTS = 40
        const val MAX_MOVES = 80
        const val MAX_LINE = 400
        const val CACHE_SIZE = 5_000
    }
}

/** Requests that may reach a paid model today (UTC): per player, and for the whole service. */
class DailyBudget(private val perUser: Int, private val total: Int, private val clock: Clock) {
    enum class Verdict { OK, USER, TOTAL }

    private var day = LocalDate.MIN
    private var used = 0
    private val byUser = HashMap<String, Int>()

    @Synchronized
    fun take(uid: String): Verdict {
        val today = LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC)
        if (today != day) {
            day = today
            used = 0
            byUser.clear()
        }
        val mine = byUser[uid] ?: 0
        if (mine >= perUser) return Verdict.USER
        if (used >= total) return Verdict.TOTAL
        used++
        byUser[uid] = mine + 1
        return Verdict.OK
    }
}

/** `POST /v1/coach/explain` and `/v1/coach/reflect`. Without a gateway they answer 503. */
fun Route.coachRoutes(gateway: CoachGateway?) {
    post("/coach/explain") { respondWith<ExplainBody>(gateway) { uid, body -> explain(uid, body) } }
    post("/coach/reflect") { respondWith<ReflectBody>(gateway) { uid, body -> reflect(uid, body) } }
}

private val strict = Json { ignoreUnknownKeys = false }
private const val MAX_BODY = 24_000L

private suspend inline fun <reified T> RoutingContext.respondWith(gateway: CoachGateway?, work: CoachGateway.(String, T) -> String) {
    if (gateway == null) throw ApiException(HttpStatusCode.ServiceUnavailable, "ai_off", "The coach’s extra explanations aren’t switched on")
    val bytes = call.receiveChannel().readBuffer(MAX_BODY + 1).readByteArray()
    if (bytes.size > MAX_BODY) throw ApiException(HttpStatusCode.PayloadTooLarge, "too_large", "Request too large")
    val body = try {
        strict.decodeFromString<T>(bytes.decodeToString())
    } catch (_: SerializationException) {
        throw ApiException(HttpStatusCode.BadRequest, "invalid", "Invalid request")
    }
    call.respond(CoachText(gateway.work(call.principal<FirebaseUser>()!!.uid, body)))
}
