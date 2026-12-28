package app.chessmind.review

import app.chessmind.chess.Move
import app.chessmind.chess.bot.Candidate
import app.chessmind.chess.uci.UciScore
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * One engine line: a move and its score for the side to move (exactly one of [cp] and [mate] is set), and the line the
 * engine expects after it ([pv], UCI, starting with [move]; empty in reviews saved before lines were kept).
 */
@Serializable
data class StoredLine(val move: String, val cp: Int? = null, val mate: Int? = null, val pv: List<String> = emptyList()) {
    fun toCandidate(rank: Int) = Candidate(
        Move.fromUci(move),
        if (mate != null) UciScore.Mate(mate) else UciScore.Cp(cp ?: 0),
        rank,
        pv.mapNotNull { runCatching { Move.fromUci(it) }.getOrNull() },
    )

    companion object {
        /** Lines are kept to [PV_PLIES] moves: enough to show and play out an idea, short enough to stay trustworthy. */
        const val PV_PLIES = 10

        fun of(c: Candidate): StoredLine {
            val pv = c.pv.take(PV_PLIES).map { it.uci() }
            return when (val s = c.score) {
                is UciScore.Cp -> StoredLine(c.move.uci(), cp = s.value, pv = pv)
                is UciScore.Mate -> StoredLine(c.move.uci(), mate = s.moves, pv = pv)
            }
        }
    }
}

/** How hard the engine looks (Standard on every game; Deep when the player asks for it). */
enum class AnalysisLevel(val label: String, val limits: app.chessmind.chess.bot.SearchLimits) {
    STANDARD("Standard", app.chessmind.chess.bot.SearchLimits(multiPv = 3, depth = 14, movetimeMs = 150)),
    DEEP("Deep", app.chessmind.chess.bot.SearchLimits(multiPv = 3, depth = 20, movetimeMs = 700)),
}

/**
 * The engine's analysis of a finished game: the best lines in every position (DATA_MODEL.md review `evals`, kept raw).
 * Moments and the ribbon are recomputed from these on load, so better moment selection applies to old games too.
 */
@Serializable
data class StoredReview(
    val gameId: String,
    /** One entry per position: before each move, then the final position. */
    val lines: List<List<StoredLine>>,
    val engine: String,
    val depth: Int,
    val movetimeMs: Long,
    val createdAt: Long,
    val version: Int = VERSION,
    /** [AnalysisLevel] name; reviews from before levels were Standard. */
    val level: String = AnalysisLevel.STANDARD.name,
) {
    val analysisLevel: AnalysisLevel get() = AnalysisLevel.entries.firstOrNull { it.name == level } ?: AnalysisLevel.STANDARD

    /** True when the engine's lines were kept (version 2 on), so best lines can be played out. */
    val hasLines: Boolean get() = version >= 2

    companion object {
        /** 2: lines ([StoredLine.pv]) and the analysis level. Version 1 reviews still load, without lines. */
        const val VERSION = 2
        const val OLDEST = 1
    }
}

/** Reviews on this device, one small JSON file per game (like games, until the review pipeline runs on the server). */
interface ReviewStore {
    val all: Flow<Map<String, StoredReview>>
    suspend fun get(gameId: String): StoredReview?
    suspend fun save(review: StoredReview)
    suspend fun clear()
}

class FileReviewStore(private val dir: File, private val io: CoroutineDispatcher) : ReviewStore {
    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()
    private val cache = MutableStateFlow<Map<String, StoredReview>?>(null)

    override val all: Flow<Map<String, StoredReview>> = flow {
        if (cache.value == null) mutex.withLock { loaded() }
        emitAll(cache.filterNotNull())
    }

    private suspend fun loaded(): Map<String, StoredReview> {
        cache.value?.let { return it }
        val map = withContext(io) {
            dir.mkdirs()
            dir.listFiles { f -> f.extension == "json" }.orEmpty().mapNotNull { f ->
                runCatching { json.decodeFromString(StoredReview.serializer(), f.readText()) }.getOrNull()
            }.filter { it.version in StoredReview.OLDEST..StoredReview.VERSION }.associateBy { it.gameId }
        }
        cache.value = map
        return map
    }

    override suspend fun get(gameId: String): StoredReview? = mutex.withLock { loaded()[gameId] }

    override suspend fun save(review: StoredReview) = mutex.withLock {
        val map = loaded()
        withContext(io) {
            dir.mkdirs()
            val tmp = File(dir, "${review.gameId}.json.tmp")
            tmp.writeText(json.encodeToString(StoredReview.serializer(), review))
            if (!tmp.renameTo(File(dir, "${review.gameId}.json"))) throw IOException("Could not save review ${review.gameId}")
        }
        cache.value = map + (review.gameId to review)
    }

    override suspend fun clear() = mutex.withLock {
        withContext(io) { dir.listFiles()?.forEach { it.delete() } }
        cache.value = emptyMap()
    }
}

/**
 * A position saved for "Think it through" (DATA_MODEL.md `drills`): from a review moment ("Save"), with the move that
 * was played and the better one.
 */
@Serializable
data class SavedPosition(
    val id: String,
    val gameId: String,
    val ply: Int,
    val fen: String,
    /** "w" or "b": the side the player had (and moves in the drill). */
    val playerSide: String,
    val opponentId: String,
    val played: String,
    val better: String? = null,
    /** The skill this position trains (a [app.chessmind.review.Skill] name). */
    val skill: String,
    val createdAt: Long,
    val attempts: Int = 0,
    val solvedAt: Long? = null,
    /** Solved this many times in a row. */
    val streak: Int = 0,
    /** When a solved position comes back; null once it's learned (or never solved). */
    val dueAt: Long? = null,
) {
    /** Never solved, or solved long enough ago to be worth another look. */
    fun isDue(now: Long): Boolean = solvedAt == null || dueAt != null && now >= dueAt

    /** After an attempt: a solved position comes back after 1, 3, 7 and 21 days and is then learned; a failed one starts again. */
    fun attempted(solved: Boolean, now: Long): SavedPosition = if (solved) {
        copy(attempts = attempts + 1, solvedAt = now, streak = streak + 1, dueAt = REPEAT_DAYS.getOrNull(streak)?.let { now + it * DAY_MS })
    } else {
        copy(attempts = attempts + 1, solvedAt = null, streak = 0, dueAt = null)
    }

    companion object {
        private val REPEAT_DAYS = listOf(1, 3, 7, 21)
        private const val DAY_MS = 86_400_000L
    }
}

interface DrillStore {
    val saved: Flow<List<SavedPosition>>
    suspend fun save(position: SavedPosition)
    suspend fun update(position: SavedPosition)
    suspend fun clear()
}

class FileDrillStore(private val file: File, private val io: CoroutineDispatcher) : DrillStore {
    private val json = Json { ignoreUnknownKeys = true }
    private val mutex = Mutex()
    private val cache = MutableStateFlow<List<SavedPosition>?>(null)

    override val saved: Flow<List<SavedPosition>> = flow {
        if (cache.value == null) mutex.withLock { loaded() }
        emitAll(cache.filterNotNull())
    }

    private suspend fun loaded(): List<SavedPosition> {
        cache.value?.let { return it }
        val list = withContext(io) {
            if (!file.exists()) emptyList()
            else runCatching { json.decodeFromString(ListSerializer, file.readText()) }.getOrDefault(emptyList())
        }
        cache.value = list
        return list
    }

    private suspend fun write(list: List<SavedPosition>) {
        withContext(io) {
            file.parentFile?.mkdirs()
            val tmp = File(file.path + ".tmp")
            tmp.writeText(json.encodeToString(ListSerializer, list))
            if (!tmp.renameTo(file)) throw IOException("Could not save drills")
        }
        cache.value = list
    }

    /** Saving the same moment twice keeps one copy. */
    override suspend fun save(position: SavedPosition) = mutex.withLock {
        val list = loaded()
        if (list.any { it.gameId == position.gameId && it.ply == position.ply }) return@withLock
        write(listOf(position) + list)
    }

    override suspend fun update(position: SavedPosition) = mutex.withLock {
        write(loaded().map { if (it.id == position.id) position else it })
    }

    override suspend fun clear() = mutex.withLock {
        withContext(io) { file.delete() }
        cache.value = emptyList()
    }

    private companion object {
        val ListSerializer = kotlinx.serialization.builtins.ListSerializer(SavedPosition.serializer())
    }
}
