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
import app.chessmind.chess.review.Importance
import app.chessmind.chess.review.Moment
import app.chessmind.chess.review.MomentKind
import app.chessmind.chess.review.Review
import app.chessmind.common.AppResult
import app.chessmind.data.GameRecord
import app.chessmind.data.GameRepository
import app.chessmind.data.branchPoint
import app.chessmind.data.canBranchAt
import java.util.UUID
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
)

/** "Explain more": closed, waiting for the coach, or showing words (from the AI coach or the built-in tip). */
data class Explanation(val open: Boolean = false, val loading: Boolean = false, val text: String? = null)

data class ReviewUiState(
    val record: GameRecord? = null,
    val opponent: Opponent = Opponents.marco,
    val status: ReviewStatus = ReviewStatus.NotStarted,
    val prefs: UserPreferences = UserPreferences(),
    val moment: Int = 0,
    val showBetter: Boolean = true,
    val explanation: Explanation = Explanation(),
    val concept: Concept? = null,
    val savedPlies: Set<Int> = emptySet(),
    val message: String? = null,
    val missing: Boolean = false,
    /** Every-move analysis: the index of the move shown, or null in the moments view. */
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
    /** A new version just saved from this game, to open and play. */
    val branched: GameRecord? = null,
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
    val moments: List<Moment> get() = review?.moments.orEmpty()
    val current: Moment? get() = moments.getOrNull(moment)
    val copy: MomentCopy? get() = current?.let { ReviewCopy.copy(it, opponent.firstName) }
    /** The better move is shown when there is one and the player chose to see it. */
    val showingBetter: Boolean get() = showBetter && current?.better != null
}

@HiltViewModel
class ReviewViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val games: GameRepository,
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
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReviewUiState())

    init {
        viewModelScope.launch {
            service.status(gameId).collect { s ->
                if (s is ReviewStatus.NotStarted) service.request(gameId)
                if (s is ReviewStatus.Ready) {
                    // Open on the turning point, or else the first moment (the prototype opens on the decisive one).
                    local.update { l ->
                        if (l.moment != 0 || l.explanation.open) l
                        else l.copy(moment = s.review.moments.indexOfFirst { it.kind == MomentKind.TURNING_POINT }.coerceAtLeast(0))
                    }
                }
            }
        }
    }

    fun select(index: Int) {
        val count = state.value.moments.size
        if (count == 0) return
        val i = ((index % count) + count) % count
        explainJob?.cancel()
        stopAutoplay()
        lineJob?.cancel()
        local.update { it.copy(moment = i, showBetter = true, explanation = Explanation(), browse = null, line = null, retry = null) }
    }

    /** Shows move [ply] in the every-move analysis (leaving any line or retry). */
    fun browse(ply: Int) {
        val count = state.value.notes.size
        if (count == 0) return
        explainJob?.cancel()
        lineJob?.cancel()
        retryJob?.cancel()
        local.update { it.copy(browse = ply.coerceIn(0, count - 1), explanation = Explanation(), line = null, retry = null) }
    }

    /** A move chosen by hand stops autoplay. */
    fun jump(ply: Int) {
        stopAutoplay()
        browse(ply)
    }

    fun first() = jump(0)

    fun last() = jump(state.value.notes.size - 1)

    /** The next (or previous) key moment from where the player is, without losing their place in the game. */
    fun key(forward: Boolean) {
        val s = state.value
        val keys = s.review?.keyMoments.orEmpty().filter { it.importance != Importance.INFO }.map { it.ply }
        val here = s.browse ?: s.current?.ply ?: -1
        val target = if (forward) keys.firstOrNull { it > here } else keys.lastOrNull { it < here }
        if (target == null) {
            say(if (keys.isEmpty()) "No key moments in this game: it was decided by small things." else if (forward) "That was the last key moment." else "That was the first key moment.")
            return
        }
        jump(target)
    }

    fun toggleAutoplay() {
        if (local.value.autoplay) {
            stopAutoplay()
            return
        }
        val s = state.value
        if (s.notes.isEmpty()) return
        val at = s.browse
        if (at == null || at >= s.notes.size - 1) browse(0)
        local.update { it.copy(autoplay = true) }
        playJob = viewModelScope.launch {
            while (true) {
                delay((readingMs(state.value) / SPEEDS[local.value.speed]).toLong())
                val now = state.value
                val b = now.browse ?: break
                if (b >= now.notes.size - 1) break
                browse(b + 1)
            }
            local.update { it.copy(autoplay = false) }
        }
    }

    /** Long enough to read what is said about the move on screen. */
    private fun readingMs(s: ReviewUiState): Long {
        val note = s.note ?: return AUTOPLAY_MS
        val game = s.game ?: return AUTOPLAY_MS
        val review = s.review ?: return AUTOPLAY_MS
        val copy = ReviewCopy.moveCopy(note, game.positionAt(note.ply), review.evals, s.player, s.opponent.firstName, review)
        val words = "${copy.text} ${copy.takeaway.orEmpty()}".split(' ').count { it.isNotBlank() }
        return (1_500L + 330L * words).coerceIn(AUTOPLAY_MS, MAX_AUTOPLAY_MS)
    }

    /** Starts a new version from the move at [index] (before your move, after theirs). This game is kept. */
    fun playFrom(index: Int) {
        val s = state.value
        val record = s.record ?: return
        val game = s.game ?: return
        val ply = game.branchPoint(index, record.side)
        if (!game.canBranchAt(ply, record.isFinished)) return
        stopAutoplay()
        viewModelScope.launch {
            val branch = record.branch(UUID.randomUUID().toString(), ply, System.currentTimeMillis())
            games.save(branch)
            local.update { it.copy(branched = branch) }
        }
    }

    fun branchOpened() = local.update { it.copy(branched = null) }

    private fun stopAutoplay() {
        playJob?.cancel()
        local.update { it.copy(autoplay = false) }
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
        stopAutoplay()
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
        stopAutoplay()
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
        stopAutoplay()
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

    /** One move forward or back; from the moments view it starts at the current moment. */
    fun step(delta: Int) {
        val s = state.value
        val from = s.browse ?: s.current?.ply ?: (if (delta > 0) -1 else s.notes.size)
        jump(from + delta)
    }

    fun exitBrowse() {
        stopAutoplay()
        lineJob?.cancel()
        local.update { it.copy(browse = null, line = null, retry = null) }
    }

    fun next() = select(state.value.moment + 1)

    fun showBetter(better: Boolean) = local.update { it.copy(showBetter = better, explanation = it.explanation.copy(open = false)) }

    fun retry() = service.request(gameId)

    companion object {
        val SPEEDS = floatArrayOf(0.5f, 1f, 2f)
        /** The shortest and longest time autoplay stays on a move. */
        const val AUTOPLAY_MS = 2_500L
        const val MAX_AUTOPLAY_MS = 12_000L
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
        val m = s.current ?: return
        val copy = s.copy ?: return
        val record = s.record ?: return
        if (!ai.available || !s.prefs.cloudExplanations) {
            local.update { it.copy(explanation = Explanation(open = true, text = copy.tip)) }
            return
        }
        local.update { it.copy(explanation = Explanation(open = true, loading = true)) }
        explainJob = viewModelScope.launch {
            val request = ExplainRequest(
                fen = m.fen,
                playerSide = if (record.playerSide == "b") "Black" else "White",
                level = record.coachLevel.lowercase(),
                question = "Explain this moment from the player's game in a review: what happened, and the habit that " +
                    "would have found ${copy.betterLabel?.substringAfter("· ") ?: "this move"}.",
                facts = copy.facts,
                moves = copy.moves,
            )
            val text = when (val r = ai.explain(request)) {
                is AppResult.Ok -> r.value
                is AppResult.Err -> copy.tip
            }
            local.update { it.copy(explanation = Explanation(open = true, text = text)) }
        }
    }

    /** Saves the moment's position for "Think it through". */
    fun save() {
        val s = state.value
        val m = (if (s.browse != null) s.browseError else s.current) ?: return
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
            local.update { it.copy(message = "Saved to Think it through") }
        }
    }
}
