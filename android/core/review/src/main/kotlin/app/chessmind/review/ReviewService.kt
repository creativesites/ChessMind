package app.chessmind.review

import android.content.Context
import app.chessmind.chess.Game
import app.chessmind.chess.Move
import app.chessmind.chess.Position
import app.chessmind.chess.bot.SearchLimits
import app.chessmind.chess.review.GameReviewer
import app.chessmind.chess.review.Review
import app.chessmind.common.ApplicationScope
import app.chessmind.common.IoDispatcher
import app.chessmind.data.GameRecord
import app.chessmind.data.CoachMemory
import app.chessmind.data.GameRepository
import app.chessmind.data.LessonStore
import app.chessmind.data.WorldStore
import app.chessmind.engine.EngineGateway
import app.chessmind.engine.EngineUnavailableException
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

sealed interface ReviewStatus {
    data object NotStarted : ReviewStatus
    data class Analysing(val done: Int, val total: Int) : ReviewStatus
    /** [level]: how hard the engine looked; [hasLines]: whether its lines were kept (reviews from before 0.7 have none). */
    data class Ready(val review: Review, val level: AnalysisLevel = AnalysisLevel.STANDARD, val hasLines: Boolean = true) : ReviewStatus
    data class Failed(val message: String) : ReviewStatus
}

/** A finished game and its review. */
data class ReviewedGame(val record: GameRecord, val review: Review)

/**
 * Reviews finished games with the on-device engine (CHESS_ENGINE_ARCHITECTURE.md §1: the server reviews games once the
 * backend runs; the device is the fallback, and for now the only reviewer). One game is analysed at a time, in the app
 * scope, so a review keeps going when the player leaves the screen.
 */
@Singleton
class ReviewService @Inject constructor(
    private val store: ReviewStore,
    private val games: GameRepository,
    private val engine: EngineGateway,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val progress = MutableStateFlow<Map<String, ReviewStatus>>(emptyMap())
    private val queue = Mutex()
    private val built = HashMap<Pair<String, Long>, Review>()

    fun status(gameId: String): Flow<ReviewStatus> = combine(progress, store.all, games.games) { p, stored, all ->
        val record = all.firstOrNull { it.id == gameId }
        val s = stored[gameId]
        when {
            record != null && s != null -> build(record, s)?.let { ReviewStatus.Ready(it, s.analysisLevel, s.hasLines) } ?: ReviewStatus.Failed(BROKEN)
            else -> p[gameId] ?: ReviewStatus.NotStarted
        }
    }

    /** Every finished game that has a review, newest first. */
    val reviewed: Flow<List<ReviewedGame>> = combine(games.games, store.all) { all, stored ->
        all.filter { it.isFinished }.mapNotNull { g -> stored[g.id]?.let { s -> build(g, s)?.let { ReviewedGame(g, it) } } }
    }

    /** How many games are being analysed or waiting for the engine. */
    val analysing: Flow<Int> = progress.map { p -> p.values.count { it is ReviewStatus.Analysing } }

    /**
     * Work on [gameId] that runs while a review is already shown: a deeper analysis in progress (Analysing), or how it
     * failed (Failed). Null when nothing is running.
     */
    fun work(gameId: String): Flow<ReviewStatus?> = progress.map { it[gameId] }.distinctUntilChanged()

    /**
     * Starts reviewing [gameId] at [level] unless it's already reviewed at that level or deeper, or in progress. A deeper
     * review replaces the stored one when it finishes; until then the current one stays on screen.
     */
    fun request(gameId: String, level: AnalysisLevel = AnalysisLevel.STANDARD) {
        val current = progress.value[gameId]
        if (current is ReviewStatus.Analysing) return
        progress.update { it + (gameId to ReviewStatus.Analysing(0, 0)) }
        scope.launch { queue.withLock { analyse(gameId, level) } }
    }

    /** Queues reviews for up to [limit] of the newest finished games that have none (and haven't failed). */
    suspend fun backfill(limit: Int) {
        val stored = store.all.first()
        val failed = progress.value.filterValues { it is ReviewStatus.Failed }.keys
        games.games.first()
            .filter { it.isFinished && it.id !in stored && it.id !in failed && it.moves.size >= MIN_PLIES }
            .take(limit)
            .forEach { request(it.id) }
    }

    private var started = false

    /** Reviews each game as it finishes, so the review is usually ready by the time the player opens it. */
    fun start() {
        if (started) return
        started = true
        scope.launch {
            games.games.map { all -> all.filter { it.isFinished }.map { it.id }.toSet() }
                .distinctUntilChanged()
                .collect { backfill(AUTO_LIMIT) }
        }
    }

    /** Forgets every review (sign-out, account deletion). */
    suspend fun clear() {
        progress.value = emptyMap()
        store.clear()
    }

    private suspend fun analyse(gameId: String, level: AnalysisLevel) {
        val limits = level.limits
        try {
            store.get(gameId)?.let { if (it.analysisLevel >= level && it.hasLines) { progress.update { p -> p - gameId }; return } }
            val record = games.get(gameId) ?: throw IllegalStateException("No game $gameId")
            val start = Position.fromFen(record.startFen)
            var game = Game.fromUciMoves(emptyList(), start)
            val moves = record.moves.map(Move::fromUci)
            val total = moves.size + 1
            val lines = ArrayList<List<StoredLine>>(total)
            var depth = Int.MAX_VALUE
            for (i in 0..moves.size) {
                if (i > 0) game = game.play(moves[i - 1])
                val found = if (game.position.legalMoves().isEmpty()) {
                    emptyList()
                } else {
                    val a = engine.analyse(game, limits)
                    depth = minOf(depth, a.depth)
                    a.candidates.map(StoredLine::of)
                }
                lines += found
                progress.update { it + (gameId to ReviewStatus.Analysing(i + 1, total)) }
            }
            store.save(
                StoredReview(
                    gameId = gameId,
                    lines = lines,
                    engine = ENGINE,
                    depth = if (depth == Int.MAX_VALUE) 0 else depth,
                    movetimeMs = limits.movetimeMs,
                    createdAt = System.currentTimeMillis(),
                    level = level.name,
                ),
            )
            progress.update { it - gameId }
        } catch (e: CancellationException) {
            progress.update { it - gameId }
            throw e
        } catch (e: EngineUnavailableException) {
            progress.update { it + (gameId to ReviewStatus.Failed("The engine can't run on this device, so this game can't be reviewed here.")) }
        } catch (e: Exception) {
            progress.update { it + (gameId to ReviewStatus.Failed("The review stopped part way. Try again.")) }
        }
    }

    private fun build(record: GameRecord, stored: StoredReview): Review? = synchronized(built) {
        built.getOrPut(record.id to stored.createdAt) {
            reviewOf(record, stored) ?: return null
        }
    }

    companion object {
        /** Standard: about 12 s for a 40-move game on a mid-range phone; enough to rank the moves a 600–1600 player meets. */
        val LIMITS: SearchLimits = AnalysisLevel.STANDARD.limits
        const val ENGINE = "Stockfish 19"
        const val MIN_PLIES = 6
        const val AUTO_LIMIT = 3
        private const val BROKEN = "This review couldn't be read."

        /** Rebuilds the review from the stored engine lines; null if they don't match the game. */
        fun reviewOf(record: GameRecord, stored: StoredReview): Review? = runCatching {
            val game = record.toGame()
            val positions = (0..game.moves.size).map(game::positionAt)
            val analyses = stored.lines.map { l -> l.mapIndexed { i, line -> line.toCandidate(i + 1) } }
            GameReviewer.review(positions, game.moves, analyses, record.side)
        }.getOrNull()
    }
}

@Module
@InstallIn(SingletonComponent::class)
internal object ReviewModule {
    @Provides
    @Singleton
    fun reviewStore(@ApplicationContext context: Context, @IoDispatcher io: CoroutineDispatcher): ReviewStore =
        FileReviewStore(File(context.filesDir, "reviews"), io)

    @Provides
    @Singleton
    fun drillStore(@ApplicationContext context: Context, @IoDispatcher io: CoroutineDispatcher): DrillStore =
        FileDrillStore(File(context.filesDir, "drills/saved.json"), io)

    @Provides
    fun coachMemory(service: ReviewService, games: GameRepository): CoachMemory = ReviewMemory(service, games)

    @Provides
    fun learningData(service: ReviewService, drills: DrillStore, lessons: LessonStore, world: WorldStore): LearningData = LearningData {
        service.clear()
        drills.clear()
        lessons.clear()
        world.clear()
    }
}

/** The learning data kept on the phone (reviews, saved positions). It belongs to the signed-in account and goes with it. */
fun interface LearningData {
    suspend fun clear()
}
