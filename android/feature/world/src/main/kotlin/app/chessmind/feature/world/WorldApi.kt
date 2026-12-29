package app.chessmind.feature.world

import app.chessmind.ai.AiCoach
import app.chessmind.ai.ExplainRequest
import app.chessmind.ai.ReflectRequest
import app.chessmind.chess.Game
import app.chessmind.chess.Position
import app.chessmind.chess.bot.BotConfig
import app.chessmind.chess.bot.BotPolicy
import app.chessmind.chess.bot.SearchLimits
import app.chessmind.common.AppError
import app.chessmind.common.AppResult
import app.chessmind.data.GameRecord
import app.chessmind.data.GameRepository
import app.chessmind.data.Termination
import app.chessmind.data.WorldStore
import app.chessmind.datastore.UserPreferencesRepository
import app.chessmind.engine.EngineGateway
import app.chessmind.engine.EngineUnavailableException
import app.chessmind.model.CoachLevel
import app.chessmind.model.Experience
import app.chessmind.model.RatingSeed
import app.chessmind.model.UserPreferences
import app.chessmind.review.ReviewService
import app.chessmind.review.ReviewStatus
import app.chessmind.review.ReviewStore
import app.chessmind.review.Skills
import app.chessmind.review.StoredLine
import app.chessmind.review.StoredReview
import java.util.UUID
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlin.random.Random
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transformWhile
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/** A game as the world's page writes it down (`Match.record` in match.js). */
@Serializable
data class WorldGame(
    val id: String,
    val opponent: String,
    val side: String,
    val at: Long,
    val moves: List<String>,
    val result: String? = null,
    val end: Termination? = null,
    val coached: Boolean = true,
    val level: String = CoachLevel.GUIDED.name,
    val hints: Int = 0,
    val takebacks: Int = 0,
    val held: Int = 0,
    val rethought: Int = 0,
    val anyway: Int = 0,
    val lesson: String? = null,
)

/** Something the page asked for that can't be done. The message is shown to the player, or starts with "engine". */
class WorldRefusal(message: String) : Exception(message)

/**
 * What the world's page can ask the app for (js/app.js, js/engine.js): Stockfish, the opponents, saved games, reviews, the
 * skill map, settings and the AI coach. The page draws and teaches; everything it knows for certain comes from here.
 */
class WorldApi @Inject constructor(
    private val engine: EngineGateway,
    private val games: GameRepository,
    private val reviews: ReviewService,
    private val reviewStore: ReviewStore,
    private val prefs: UserPreferencesRepository,
    private val world: WorldStore,
    private val ai: AiCoach,
) {
    internal var random: Random = Random.Default
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false; encodeDefaults = true }

    /** Answers one request. [news] tells the page how it is going while it waits. */
    suspend fun handle(op: String, d: JsonObject, news: (String, JsonElement) -> Unit): JsonElement = try {
        when (op) {
            "boot" -> boot()
            "save" -> JsonNull.also { world.save(d.str("state")) }
            "prefs" -> JsonNull.also { savePrefs(d) }
            "onboard" -> onboard(d)
            "search" -> search(d)
            "pick" -> pick(d)
            "game" -> JsonNull.also { save(json.decodeFromJsonElement<WorldGame>(d.getValue("game"))) }
            "games" -> finished()
            "review" -> review(d.str("game"), news)
            "ai" -> askAi(d)
            else -> throw WorldRefusal("Unknown request")
        }
    } catch (e: EngineUnavailableException) {
        throw WorldRefusal("engine: ${e.message}")
    }

    /** The skill map, again after every new review. */
    val skills: Flow<JsonElement> = reviews.reviewed.map { skillsOf(Skills.map(it), it.size) }.distinctUntilChanged()

    /** Settings the classic screens can change while the world waits behind them. */
    val settings: Flow<JsonElement> = prefs.preferences.map(::prefsOf).distinctUntilChanged()

    private suspend fun boot(): JsonElement {
        val p = prefs.preferences.first()
        val all = games.games.first()
        val shown = prefsOf(p)
        return buildJsonObject {
            shown.forEach { (k, v) -> put(k, v) }
            put("save", world.load())
            put("rating", p.seedRating ?: RatingSeed.DEFAULT_ONLINE)
            put("onboarded", p.onboardingComplete)
            put("ai", ai.available && p.cloudExplanations)
            put("open", buildJsonArray { all.filter { !it.isFinished && playable(it) }.forEach { add(json.encodeToJsonElement(worldGame(it))) } })
            val reviewed = reviews.reviewed.first()
            put("skills", skillsOf(Skills.map(reviewed), reviewed.size))
        }
    }

    private fun prefsOf(p: UserPreferences): JsonObject = buildJsonObject {
        put("voice", p.coachLevel.ordinal)
        put("sound", p.moveSounds)
        put("haptics", p.haptics)
    }

    private suspend fun savePrefs(d: JsonObject) = prefs.update { p ->
        p.copy(
            coachLevel = d["voice"]?.jsonPrimitive?.intOrNull?.let(CoachLevel.entries::getOrNull) ?: p.coachLevel,
            moveSounds = d["sound"]?.jsonPrimitive?.booleanOrNull ?: p.moveSounds,
            haptics = d["haptics"]?.jsonPrimitive?.booleanOrNull ?: p.haptics,
        )
    }

    private suspend fun onboard(d: JsonObject): JsonElement {
        val e = Experience.entries.firstOrNull { it.name == d.str("experience") } ?: throw WorldRefusal("Unknown experience")
        val seed = RatingSeed.estimate(e)
        prefs.update { it.copy(experience = e, seedRating = seed, onboardingComplete = true) }
        return JsonPrimitive(seed)
    }

    // ---- engine ----

    private suspend fun search(d: JsonObject): JsonElement {
        val position = runCatching { Position.fromFen(d.str("fen")) }.getOrElse { throw WorldRefusal("Bad position") }
        val limits = SearchLimits(
            multiPv = d.int("n", 1).coerceIn(1, 5),
            depth = d.int("depth", 14).coerceIn(1, 20),
            movetimeMs = (d["ms"]?.jsonPrimitive?.longOrNull ?: 300).coerceIn(20, 2_000),
        )
        if (position.legalMoves().isEmpty()) return buildJsonArray { }
        return linesOf(engine.analyse(position, limits).candidates.map(StoredLine::of))
    }

    /** The opponent's move: the same bot, book and character as everywhere else in the app. */
    private suspend fun pick(d: JsonObject): JsonElement {
        val bot = BotConfig.byId(d.str("style")) ?: throw WorldRefusal("Unknown opponent")
        val game = runCatching {
            Game.fromUciMoves(d.getValue("moves").jsonArray.map { it.jsonPrimitive.content }, Position.fromFen(d.str("start")))
        }.getOrElse { throw WorldRefusal("Bad game") }
        val candidates = engine.analyse(game, bot.search).candidates
        if (candidates.isEmpty()) throw WorldRefusal("engine: no move found")
        return JsonPrimitive(BotPolicy.choose(game.position, candidates, bot, random).move.uci())
    }

    private fun linesOf(l: List<StoredLine>): JsonElement = json.encodeToJsonElement(l)

    // ---- games ----

    private suspend fun save(g: WorldGame) {
        if (runCatching { UUID.fromString(g.id) }.isFailure) throw WorldRefusal("Bad game id") // it names a file
        val record = GameRecord(
            id = g.id,
            opponentId = BotConfig.byId(g.opponent)?.id ?: throw WorldRefusal("Unknown opponent"),
            playerSide = if (g.side == "b") "b" else "w",
            startedAt = g.at,
            updatedAt = System.currentTimeMillis(),
            moves = g.moves,
            result = g.result,
            termination = g.end,
            coached = g.coached,
            coachLevel = g.level,
            hints = g.hints,
            takebacks = g.takebacks,
            heldMoves = g.held,
            reconsidered = g.rethought,
            playedAnyway = g.anyway,
            botVersion = BotConfig.byId(g.opponent)!!.version,
            lesson = g.lesson,
        )
        // Replays every move, so a record that doesn't follow the rules is never stored.
        runCatching { record.toGame() }.onFailure { throw WorldRefusal("Bad game") }
        games.save(record)
    }

    /** A game the world can go on with: from the usual start, without a clock. */
    private fun playable(r: GameRecord) = r.startFen == Position.START_FEN && r.baseMinutes == 0 && r.moves.isNotEmpty()

    private fun worldGame(r: GameRecord) = WorldGame(
        r.id, r.opponentId, r.playerSide, r.startedAt, r.moves, r.result, r.termination, r.coached, r.coachLevel,
        r.hints, r.takebacks, r.heldMoves, r.reconsidered, r.playedAnyway, r.lesson,
    )

    private suspend fun finished(): JsonElement = buildJsonArray {
        games.games.first().filter { it.isFinished && it.startFen == Position.START_FEN && it.moves.size >= ReviewService.MIN_PLIES }.take(MAX_GAMES).forEach { r ->
            add(buildJsonObject {
                put("id", r.id)
                put("opponent", r.opponentId)
                put("side", r.playerSide)
                put("at", r.updatedAt)
                put("coached", r.coached)
                put("moves", json.encodeToJsonElement(r.moves))
                put("r", when (r.outcome) { GameRecord.Outcome.WIN -> 1; GameRecord.Outcome.LOSS -> -1; else -> 0 })
            })
        }
    }

    /** The engine's lines for every position of a finished game. Reviews it first if nobody has yet. */
    private suspend fun review(id: String, news: (String, JsonElement) -> Unit): JsonElement {
        val stored = reviewStore.get(id)?.takeIf(StoredReview::hasLines) ?: run {
            reviews.request(id)
            var done: StoredReview? = null
            var failed: String? = null
            reviews.status(id).transformWhile { s ->
                emit(s)
                s !is ReviewStatus.Ready && s !is ReviewStatus.Failed
            }.collect { s ->
                when (s) {
                    is ReviewStatus.Analysing -> news("review", buildJsonObject { put("game", id); put("done", s.done); put("total", s.total) })
                    is ReviewStatus.Ready -> done = reviewStore.get(id)
                    is ReviewStatus.Failed -> failed = s.message
                    ReviewStatus.NotStarted -> Unit
                }
            }
            done ?: throw WorldRefusal("engine: ${failed ?: "no review"}")
        }
        return json.encodeToJsonElement(stored.lines.map { it.take(1) })
    }

    // ---- skills ----

    private fun skillsOf(map: app.chessmind.review.SkillMap, games: Int): JsonElement = buildJsonObject {
        put("games", games)
        put("ready", games >= Skills.MIN_GAMES)
        put("scores", buildJsonArray { map.scores.forEach { s -> add(buildJsonObject { put("score", s.score); put("trend", json.encodeToJsonElement(s.trend)) }) } })
    }

    // ---- AI ----

    /** The page only sends chess: a position, facts from the engine and the board, and the question. */
    private suspend fun askAi(d: JsonObject): JsonElement {
        if (!ai.available || !prefs.preferences.first().cloudExplanations) throw WorldRefusal("The AI coach isn’t available here.")
        val facts = d.getValue("facts").jsonArray.map { it.jsonPrimitive.content }
        val moves = d.getValue("moves").jsonArray.map { it.jsonPrimitive.content }.toSet()
        val answer = if (d.str("kind") == "reflect") {
            ai.reflect(ReflectRequest(d.str("side"), d.str("level"), facts.firstOrNull { it.startsWith("Result: ") }?.removePrefix("Result: ")?.trimEnd('.') ?: "finished", facts.filter { !it.startsWith("Result: ") }, moves))
        } else {
            ai.explain(ExplainRequest(d.str("fen"), d.str("side"), d.str("level"), d.str("q").take(MAX_QUESTION), facts, moves))
        }
        return when (answer) {
            is AppResult.Ok -> JsonPrimitive(answer.value)
            is AppResult.Err -> throw WorldRefusal(
                when (answer.error) {
                    AppError.RateLimited -> "Too many questions at once. Try again in a minute."
                    AppError.NotConfigured -> "Sign in to use the AI coach: open the Workshop, then Account."
                    AppError.Network -> "You’re offline. The built-in notes still work."
                    else -> "I couldn’t reach the AI coach. The note above still holds."
                },
            )
        }
    }

    private fun JsonObject.str(key: String): String = this[key]?.jsonPrimitive?.content ?: throw WorldRefusal("Missing $key")
    private fun JsonObject.int(key: String, default: Int): Int = this[key]?.jsonPrimitive?.intOrNull ?: default

    internal companion object {
        const val MAX_GAMES = 40
        const val MAX_QUESTION = 400
    }
}

/** One message from the page: `{id, op, …}`. Answered with `{id, r}`, or `{id, e}` when it can't be done; id 0 wants no answer. */
internal suspend fun WorldApi.answer(message: JsonObject, news: (String, JsonElement) -> Unit): JsonObject? {
    val id = message["id"]?.jsonPrimitive?.intOrNull ?: 0
    val op = message["op"]?.jsonPrimitive?.content.orEmpty()
    return try {
        val r = handle(op, message, news)
        if (id == 0) null else buildJsonObject { put("id", id); put("r", r) }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        // Refusals are written for the page; anything else stays in the app.
        if (id == 0) null else buildJsonObject { put("id", id); put("e", (e as? WorldRefusal)?.message ?: "Something went wrong.") }
    }
}

internal fun event(name: String, data: JsonElement): JsonObject = buildJsonObject { put("ev", name); put("d", data) }
