package app.chessmind.feature.review

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.chessmind.ai.AiCoach
import app.chessmind.ai.ExplainRequest
import app.chessmind.chess.Move
import app.chessmind.chess.Position
import app.chessmind.chess.Side
import app.chessmind.chess.review.GameReviewer
import app.chessmind.chess.review.Moment
import app.chessmind.chess.review.MoveQuality
import app.chessmind.chess.review.Review
import app.chessmind.common.AppResult
import app.chessmind.data.GameRecord
import app.chessmind.data.GameRepository
import app.chessmind.datastore.UserPreferencesRepository
import app.chessmind.model.BoardStyle
import app.chessmind.model.Opponent
import app.chessmind.model.Opponents
import app.chessmind.model.UserPreferences
import app.chessmind.engine.EngineGateway
import app.chessmind.review.AnalysisLevel
import app.chessmind.review.DrillStore
import app.chessmind.review.ReviewService
import app.chessmind.review.ReviewedGame
import app.chessmind.review.ReviewStatus
import app.chessmind.review.SavedPosition
import app.chessmind.review.Skills
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
data class ReviewRoute(val gameId: String)

/**
 * An engine line being played out on the board (spec §D), kept apart from the game: the position at [from] (an index
 * into the game's positions) and the first [shown] of [moves] on top of it.
 */
data class LineView(val from: Int, val moves: List<Move>, val shown: Int, val title: String)

enum class RetryVerdict { FOUND, ALSO_GOOD, SAME_MOVE, NOT_IT }

/** "Retry the move": the player tries again from the position before their move [ply]. */
data class Retry(
    val ply: Int,
    val hints: Int = 0,
    val tried: Move? = null,
    val verdict: RetryVerdict? = null,
    val checking: Boolean = false,
    /** The opponent's answer to a move that doesn't work. */
    val refutation: Move? = null,
    /** The review asked ("find something better") rather than the player tapping Retry: it can be skipped. */
    val asked: Boolean = false,
)

/** "Explain more": closed, waiting for the coach, or showing words (from the AI coach or the built-in tip). */
data class Explanation(val open: Boolean = false, val loading: Boolean = false, val text: String? = null)

data class ReviewUiState(
    val record: GameRecord? = null,
    val opponent: Opponent = Opponents.marco,
    val status: ReviewStatus = ReviewStatus.NotStarted,
    val prefs: UserPreferences = UserPreferences(),
    val stage: ReviewStage = ReviewStage.START,
    val mode: ReviewMode = ReviewMode.KEY,
    /** The better move is on the board instead of the one played. */
    val showBetter: Boolean = false,
    /** The player's mistakes already put to them as a question (they aren't asked twice). */
    val asked: Set<Int> = emptySet(),
    /** Moves between two stops are being played through quickly. */
    val gliding: Boolean = false,
    val explanation: Explanation = Explanation(),
    val concept: Concept? = null,
    val savedPlies: Set<Int> = emptySet(),
    val message: String? = null,
    val missing: Boolean = false,
    /** The index of the move shown; null on the start screen. */
    val browse: Int? = null,
    /** The game, replayed once (positions for every move). */
    val game: app.chessmind.chess.Game? = null,
    val line: LineView? = null,
    val retry: Retry? = null,
    val autoplay: Boolean = false,
    /** Index into [ReviewViewModel.SPEEDS]. */
    val speed: Int = 1,
    val reportOpen: Boolean = false,
    /** The coach's words on the whole game (AI when allowed, else the built-in summary). */
    val gameTake: Explanation = Explanation(),
    /** A deeper analysis running, or how it failed, while the current review stays on screen. */
    val work: ReviewStatus? = null,
    /** The player's other reviewed games, newest first (for patterns in the learning report). */
    val history: List<ReviewedGame> = emptyList(),
    /** Where the guided review stops. */
    val stops: List<Stop> = emptyList(),
) {
    val ready: ReviewStatus.Ready? get() = status as? ReviewStatus.Ready
    val player: Side get() = record?.side ?: Side.WHITE
    /** The board position of a line being played out. */
    fun linePosition(): Position? {
        val l = line ?: return null
        val g = game ?: return null
        var p = g.positionAt(l.from)
        l.moves.take(l.shown).forEach { p = p.play(it) }
        return p
    }

    val notes: List<app.chessmind.chess.review.MoveNote> get() = review?.notes.orEmpty()
    val note: app.chessmind.chess.review.MoveNote? get() = browse?.let { notes.getOrNull(it) }
    /** The player's own costly move at [browse], if there is one (it can be saved for Think it through). */
    val browseError: Moment? get() = browse?.let { b -> review?.errors?.firstOrNull { it.ply == b } }
    val review: Review? get() = (status as? ReviewStatus.Ready)?.review
    val stop: Stop? get() = browse?.let { b -> stops.firstOrNull { it.ply == b } }
    val nextStop: Stop? get() = stops.firstOrNull { it.ply > (browse ?: -1) }
    /** The words for the move shown. Worked out from the board each time: keep the result while the move stays. */
    fun moveCopy(): MoveCopy? {
        val n = note
        val g = game
        val r = review
        if (n == null || g == null || r == null) return null
        val previous = if (n.ply > 0) g.positionAt(n.ply - 1) to g.moves[n.ply - 1] else null
        return ReviewCopy.moveCopy(n, g.positionAt(n.ply), r.evals, player, opponent.firstName, r, previous)
    }
    val showingBetter: Boolean get() = showBetter && note?.best != null
}

@HiltViewModel
class ReviewViewModel @Inject constructor(
    savedState: SavedStateHandle,
    games: GameRepository,
    private val service: ReviewService,
    private val drills: DrillStore,
    private val prefs: UserPreferencesRepository,
    private val ai: AiCoach,
    private val engine: EngineGateway,
) : ViewModel() {
    private val gameId = checkNotNull(savedState.get<String>("gameId"))
    private val local = MutableStateFlow(ReviewUiState())
    private var explainJob: Job? = null
    private var playJob: Job? = null
    private var lineJob: Job? = null
    private var retryJob: Job? = null
    private var takeJob: Job? = null
    private var replayed: Pair<GameRecord, app.chessmind.chess.Game?>? = null

    private fun replay(record: GameRecord): app.chessmind.chess.Game? {
        replayed?.let { (r, g) -> if (r == record) return g }
        return runCatching { record.toGame() }.getOrNull().also { replayed = record to it }
    }

    private var guided: Pair<Review, List<Stop>>? = null

    /** The stops are worked out once per review. */
    private fun guide(record: GameRecord?, review: Review?): List<Stop> {
        if (record == null || review == null) return emptyList()
        guided?.let { (r, stops) -> if (r === review) return stops }
        val stops = replay(record)?.let { ReviewGuide.stops(review, it, record.side) }.orEmpty()
        guided = review to stops
        return stops
    }

    private val background = combine(service.work(gameId), service.reviewed.map { all -> all.filter { it.record.id != gameId } }) { w, h -> w to h }

    val state: StateFlow<ReviewUiState> = combine(
        games.games.map { all -> all.firstOrNull { it.id == gameId } },
        service.status(gameId),
        combine(this.prefs.preferences, background) { p, b -> p to b },
        drills.saved.map { s -> s.filter { it.gameId == gameId }.map { it.ply }.toSet() },
        local,
    ) { record, status, (p, b), saved, l ->
        l.copy(
            work = b.first.takeIf { status is ReviewStatus.Ready },
            history = b.second,
            record = record,
            game = record?.let(::replay),
            opponent = record?.let { Opponents.byId(it.opponentId) } ?: l.opponent,
            status = status,
            prefs = p,
            savedPlies = saved,
            missing = record == null,
            stops = guide(record, (status as? ReviewStatus.Ready)?.review),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReviewUiState())

    init {
        viewModelScope.launch {
            service.status(gameId).collect { s ->
                if (s is ReviewStatus.NotStarted) service.request(gameId)
            }
        }
    }

    /** Leaves the start screen for the first stop (or the first move). */
    fun start(mode: ReviewMode = state.value.mode) {
        local.update { it.copy(stage = ReviewStage.WALK, mode = mode, browse = null) }
        if (mode == ReviewMode.EVERY) arrive(0) else next()
    }

    /** Key moments or every move. The place in the game stays. */
    fun mode(mode: ReviewMode) {
        stopMoving()
        local.update { it.copy(mode = mode) }
    }

    /**
     * On to the next stop (key moments) or the next move. Moves in between are played through quickly, so the game
     * stays one story. After the last one comes the end of the review.
     */
    fun next() {
        val s = state.value
        val l = local.value
        val count = s.notes.size
        if (count == 0) return
        stopMoving()
        val here = l.browse ?: -1
        if (l.mode == ReviewMode.EVERY) {
            if (here + 1 >= count) finish() else arrive(here + 1)
            return
        }
        val target = s.stops.firstOrNull { it.ply > here }?.ply
        if (target == null) {
            finish()
            return
        }
        val from = maxOf(here + 1, target - GLIDE_MAX)
        if (from >= target) {
            arrive(target)
            return
        }
        playJob = viewModelScope.launch {
            local.update { it.copy(gliding = true) }
            val pause = (GLIDE_TOTAL_MS / (target - from)).coerceIn(GLIDE_MIN_MS, GLIDE_STEP_MS)
            for (ply in from until target) {
                browse(ply)
                delay(pause)
            }
            local.update { it.copy(gliding = false) }
            arrive(target)
        }
    }

    /** Back one stop, or one move. Before the first one is the start screen. */
    fun previous() {
        val s = state.value
        stopMoving()
        val here = local.value.browse ?: return
        val target = if (local.value.mode == ReviewMode.EVERY) here - 1 else s.stops.lastOrNull { it.ply < here }?.ply ?: -1
        if (target < 0) toStart() else browse(target)
    }

    /**
     * Shows a move the player came to with Next. At their own mistake the review asks first: the position before the
     * move, theirs to try again. It asks once, and every question can be skipped.
     */
    private fun arrive(ply: Int) {
        browse(ply)
        val s = state.value
        val note = s.notes.getOrNull(ply) ?: return
        if (note.mover == s.player && note.quality >= MoveQuality.MISTAKE && note.best != null && ply !in local.value.asked) {
            local.update { it.copy(retry = Retry(ply, asked = true), asked = it.asked + ply) }
        }
    }

    /** The end of the review: one lesson, and the position behind it saved for practice. */
    private fun finish() {
        local.update { it.copy(stage = ReviewStage.FINISH, retry = null, line = null, explanation = Explanation()) }
        val s = state.value
        val worst = s.review?.errors?.maxByOrNull { it.lossCp } ?: return
        save(worst, quiet = true)
    }

    fun toStart() {
        stopMoving()
        explainJob?.cancel()
        lineJob?.cancel()
        local.update { it.copy(stage = ReviewStage.START, browse = null, line = null, retry = null, explanation = Explanation()) }
    }

    private fun stopMoving() {
        playJob?.cancel()
        local.update { it.copy(autoplay = false, gliding = false) }
    }

    /** Shows move [ply] (leaving any line or retry). */
    fun browse(ply: Int) {
        val count = state.value.notes.size
        if (count == 0) return
        explainJob?.cancel()
        lineJob?.cancel()
        retryJob?.cancel()
        local.update { it.copy(stage = ReviewStage.WALK, browse = ply.coerceIn(0, count - 1), showBetter = false, explanation = Explanation(), line = null, retry = null) }
    }

    /** A move chosen by hand stops autoplay. */
    fun jump(ply: Int) {
        stopMoving()
        browse(ply)
    }

    fun toggleAutoplay() {
        if (local.value.autoplay) {
            stopMoving()
            return
        }
        val s = state.value
        if (s.notes.isEmpty()) return
        val at = s.browse
        if (at == null || at >= s.notes.size - 1) browse(0)
        local.update { it.copy(autoplay = true) }
        playJob = viewModelScope.launch {
            while (true) {
                delay((AUTOPLAY_MS / SPEEDS[local.value.speed]).toLong())
                val now = state.value
                val b = now.browse ?: break
                if (b >= now.notes.size - 1) break
                browse(b + 1)
            }
            local.update { it.copy(autoplay = false) }
        }
    }

    fun cycleSpeed() = local.update { it.copy(speed = (it.speed + 1) % SPEEDS.size) }

    /**
     * Plays an engine line out on the board: [which] 0..2 are the engine's lines before the move, -1 is the opponent's
     * strongest reply after the move played. Only moves that are legal from the position are kept.
     */
    fun showLine(which: Int) {
        val s = state.value
        val note = s.note ?: return
        val game = s.game ?: return
        stopMoving()
        val (from, candidate) = if (which < 0) note.ply + 1 to note.replies.firstOrNull() else note.ply to note.lines.getOrNull(which)
        candidate ?: return
        val raw = candidate.pv.ifEmpty { listOf(candidate.move) }
        val moves = ArrayList<Move>()
        var p = game.positionAt(from)
        for (m in raw) {
            if (m !in p.legalMoves()) break
            moves += m
            p = p.play(m)
        }
        if (moves.isEmpty()) return
        val title = when {
            which < 0 -> "After ${if (note.mover == s.player) "your move" else "their move"}"
            which == 0 -> "Engine's best line"
            else -> "Engine line ${which + 1}"
        }
        lineJob?.cancel()
        local.update { it.copy(line = LineView(from, moves, 0, title), retry = null) }
        lineJob = viewModelScope.launch {
            for (i in 1..moves.size) {
                delay(if (i == 1) 350 else LINE_MS)
                local.update { l -> l.line?.let { l.copy(line = it.copy(shown = i)) } ?: l }
            }
        }
    }

    fun lineStep(delta: Int) {
        lineJob?.cancel()
        local.update { l -> l.line?.let { l.copy(line = it.copy(shown = (it.shown + delta).coerceIn(0, it.moves.size))) } ?: l }
    }

    fun closeLine() {
        lineJob?.cancel()
        local.update { it.copy(line = null) }
    }

    /** "Retry the move": back to the position before the player's own error, to find a better move. */
    fun startRetry() {
        val s = state.value
        val note = s.note ?: return
        if (note.mover != s.player || !note.quality.isError) return
        stopMoving()
        lineJob?.cancel()
        local.update { it.copy(retry = Retry(note.ply), line = null) }
    }

    /** First hint marks the piece to move; the second shows where it goes. */
    fun hint() = local.update { l -> l.retry?.let { l.copy(retry = it.copy(hints = (it.hints + 1).coerceAtMost(2))) } ?: l }

    fun closeRetry() {
        retryJob?.cancel()
        local.update { it.copy(retry = null) }
    }

    /** Judges a retried move: from the engine lines already found, or a quick engine check for a move they didn't cover. */
    fun tryMove(move: Move) {
        val s = state.value
        val r = s.retry ?: return
        val note = s.notes.getOrNull(r.ply) ?: return
        val game = s.game ?: return
        val position = game.positionAt(r.ply)
        if (r.checking) return
        val best = note.lines.firstOrNull() ?: return
        val bestCp = best.score.centipawns
        fun verdict(cp: Int) = if (GameReviewer.winChance(bestCp) - GameReviewer.winChance(cp) < GameReviewer.INACCURACY_WL) RetryVerdict.ALSO_GOOD else RetryVerdict.NOT_IT
        when {
            move == best.move -> local.update { it.copy(retry = r.copy(tried = move, verdict = RetryVerdict.FOUND, refutation = null)) }
            move == note.played -> local.update { it.copy(retry = r.copy(tried = move, verdict = RetryVerdict.SAME_MOVE, refutation = note.reply)) }
            else -> {
                val known = note.lines.firstOrNull { it.move == move }
                if (known != null) {
                    val v = verdict(known.score.centipawns)
                    local.update { it.copy(retry = r.copy(tried = move, verdict = v, refutation = known.pv.getOrNull(1).takeIf { v == RetryVerdict.NOT_IT })) }
                    return
                }
                local.update { it.copy(retry = r.copy(tried = move, verdict = null, checking = true, refutation = null)) }
                retryJob = viewModelScope.launch {
                    val after = position.play(move)
                    val result = runCatching {
                        if (after.legalMoves().isEmpty()) {
                            (if (after.isInCheck()) RetryVerdict.FOUND else verdict(0)) to null
                        } else {
                            val reply = engine.analyse(after, CHECK).candidates.firstOrNull()
                            verdict(-(reply?.score?.centipawns ?: 0)) to reply?.move
                        }
                    }.getOrNull()
                    local.update { l ->
                        val cur = l.retry ?: return@update l
                        if (result == null) {
                            l.copy(retry = cur.copy(checking = false, tried = null), message = "The engine couldn’t check that just now.")
                        } else {
                            l.copy(retry = cur.copy(checking = false, verdict = result.first, refutation = result.second.takeIf { result.first == RetryVerdict.NOT_IT }))
                        }
                    }
                }
            }
        }
    }

    /** Clears a tried move so the player can try again. */
    fun retryAgain() = local.update { l -> l.retry?.let { l.copy(retry = it.copy(tried = null, verdict = null, refutation = null)) } ?: l }

    fun openReport() {
        stopMoving()
        local.update { it.copy(reportOpen = true) }
    }

    fun closeReport() = local.update { it.copy(reportOpen = false) }

    /** A deeper engine pass over the whole game; the current review stays until it's done. */
    fun deepen() {
        service.request(gameId, AnalysisLevel.DEEP)
        say("Deep analysis started. Your review stays here while it runs.")
    }

    /**
     * The coach's take on the whole game. The AI coach gets only the facts counted here (results, accuracy, the key
     * moves with the engine's verdicts) and may name only those moves; without it, the built-in summary stands.
     */
    fun gameTake() {
        val s = state.value
        if (s.gameTake.open) {
            takeJob?.cancel()
            local.update { it.copy(gameTake = Explanation()) }
            return
        }
        val record = s.record ?: return
        val review = s.review ?: return
        val game = s.game ?: return
        val summary = ReviewCopy.summary(review, game, record.result, s.player, s.opponent.firstName)
        if (!ai.available || !s.prefs.cloudExplanations) {
            local.update { it.copy(gameTake = Explanation(open = true, text = summary)) }
            return
        }
        local.update { it.copy(gameTake = Explanation(open = true, loading = true)) }
        takeJob = viewModelScope.launch {
            val evidence = ReviewCopy.gameEvidence(review, game, record.result, s.player, s.opponent.firstName)
            val request = ExplainRequest(
                fen = game.position.toFen(),
                playerSide = if (s.player == Side.BLACK) "Black" else "White",
                level = record.coachLevel.lowercase(),
                question = "Summarise this finished game for the player in four or five sentences: how it went, the moment " +
                    "that decided it, and the one habit to work on next. Use only the facts given.",
                facts = evidence.facts,
                moves = evidence.moves,
            )
            val text = when (val r = ai.explain(request)) {
                is AppResult.Ok -> r.value
                is AppResult.Err -> summary
            }
            local.update { it.copy(gameTake = Explanation(open = true, text = text)) }
        }
    }

    /** One move forward or back, whatever the mode (swiping the card). */
    fun step(delta: Int) {
        val from = local.value.browse ?: return
        jump(from + delta)
    }

    fun showBetter(better: Boolean) = local.update { it.copy(showBetter = better) }

    /** "See the answer": closes the question and shows the better move on the board. */
    fun answer() {
        retryJob?.cancel()
        local.update { it.copy(retry = null, showBetter = true) }
    }

    fun retry() = service.request(gameId)

    companion object {
        val SPEEDS = floatArrayOf(0.5f, 1f, 2f)
        const val AUTOPLAY_MS = 1_600
        /** Moves between two stops: quick, never longer than [GLIDE_TOTAL_MS] and never more than [GLIDE_MAX] of them. */
        const val GLIDE_STEP_MS = 420L
        const val GLIDE_MIN_MS = 160L
        const val GLIDE_TOTAL_MS = 2_600L
        const val GLIDE_MAX = 16
        const val LINE_MS = 900L
        val CHECK = app.chessmind.chess.bot.SearchLimits(multiPv = 1, depth = 14, movetimeMs = 300)
    }

    fun openConcept(c: Concept?) = local.update { it.copy(concept = c) }

    fun toggleBoardStyle() {
        val next = if (state.value.prefs.boardStyle == BoardStyle.THREE_D) BoardStyle.TWO_D else BoardStyle.THREE_D
        viewModelScope.launch { prefs.update { it.copy(boardStyle = next) } }
    }

    fun say(text: String) = local.update { it.copy(message = text) }

    fun messageShown() = local.update { it.copy(message = null) }

    /** Opens the coach's longer explanation: from the AI coach when allowed, else the built-in tip. Tapping again closes it. */
    fun explainMore() {
        val s = state.value
        if (s.explanation.open) {
            explainJob?.cancel()
            local.update { it.copy(explanation = Explanation()) }
            return
        }
        val note = s.note ?: return
        val copy = s.moveCopy() ?: return
        val game = s.game ?: return
        val record = s.record ?: return
        val built = listOfNotNull(copy.takeaway, copy.concept?.body).joinToString(" ").ifEmpty { "Ask two things of every move: what does it do, and what does it leave behind?" }
        if (!ai.available || !s.prefs.cloudExplanations) {
            local.update { it.copy(explanation = Explanation(open = true, text = built)) }
            return
        }
        local.update { it.copy(explanation = Explanation(open = true, loading = true)) }
        explainJob = viewModelScope.launch {
            val request = ExplainRequest(
                fen = game.positionAt(note.ply).toFen(),
                playerSide = if (record.playerSide == "b") "Black" else "White",
                level = record.coachLevel.lowercase(),
                question = "Explain this move from the player's game in a review: the idea behind it, and what to look for next time.",
                facts = copy.facts,
                moves = copy.moves,
            )
            val text = when (val r = ai.explain(request)) {
                is AppResult.Ok -> r.value
                is AppResult.Err -> built
            }
            local.update { it.copy(explanation = Explanation(open = true, text = text)) }
        }
    }

    /** Saves the position of the player's mistake for "Think it through". */
    fun save() {
        save(state.value.browseError ?: return, quiet = false)
    }

    private fun save(m: Moment, quiet: Boolean) {
        val s = state.value
        val record = s.record ?: return
        viewModelScope.launch {
            drills.save(
                SavedPosition(
                    id = "${record.id}-${m.ply}",
                    gameId = record.id,
                    ply = m.ply,
                    fen = m.fen,
                    playerSide = record.playerSide,
                    opponentId = record.opponentId,
                    played = m.played.uci(),
                    better = m.better?.uci(),
                    skill = Skills.of(m).name,
                    createdAt = System.currentTimeMillis(),
                ),
            )
            if (!quiet) local.update { it.copy(message = "Saved to Think it through") }
        }
    }
}
