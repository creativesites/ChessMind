package app.chessmind.feature.match

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.chessmind.ai.AiCoach
import app.chessmind.ai.ExplainRequest
import app.chessmind.ai.ReflectRequest
import app.chessmind.auth.AuthRepository
import app.chessmind.common.AppResult
import app.chessmind.chess.Game
import app.chessmind.chess.GameResult
import app.chessmind.chess.GameStatus
import app.chessmind.chess.Move
import app.chessmind.chess.Position
import app.chessmind.chess.coach.HoldReason
import app.chessmind.chess.opening.Openings
import app.chessmind.chess.review.MoveQuality
import app.chessmind.chess.uci.UciScore
import app.chessmind.designsystem.CoachMood
import app.chessmind.chess.San
import app.chessmind.chess.Side
import app.chessmind.chess.Squares
import app.chessmind.chess.bot.BotConfig
import app.chessmind.chess.bot.Candidate
import app.chessmind.chess.coach.CriticalMoment
import app.chessmind.chess.coach.HeldMoveDetector
import app.chessmind.chess.coach.Hold
import app.chessmind.chess.coach.Threats
import app.chessmind.chess.bot.BotPolicy
import app.chessmind.chess.bot.SearchLimits
import app.chessmind.data.GameRecord
import app.chessmind.data.canBranchAt
import app.chessmind.data.GameRecord.Outcome
import app.chessmind.data.GameRepository
import app.chessmind.data.Termination
import app.chessmind.datastore.UserPreferencesRepository
import app.chessmind.engine.EngineAnalysis
import app.chessmind.engine.EngineGateway
import app.chessmind.engine.EngineUnavailableException
import app.chessmind.model.BoardStyle
import app.chessmind.model.CoachLevel
import app.chessmind.model.Opponent
import app.chessmind.model.Opponents
import app.chessmind.model.RatingSeed
import app.chessmind.model.SideChoice
import app.chessmind.model.TimeControl
import app.chessmind.model.UserPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import app.chessmind.board.BoardArrow
import app.chessmind.board.BoardCallout
import app.chessmind.board.SquareMark
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class MatchPhase { LOADING, VERSUS, PLAYING, OVER }

data class ClockUi(val whiteMs: Long, val blackMs: Long, val running: Side?) {
    fun of(side: Side): Long = if (side == Side.WHITE) whiteMs else blackMs
}

/** What a coach panel button does. */
enum class CoachAct { EXPLAIN, REVEAL, DISMISS, RECONSIDER, SHOW_ME, PLAY_ANYWAY, TAKE_BACK, PLAY_ON, THINK, NOT_NOW, NEXT, CHECK, PLAY_PICK, START_OVER }

data class CoachButton(val act: CoachAct, val label: String, val primary: Boolean = false, val quiet: Boolean = false)

/** "Think it through" steps (prototype step pills). */
enum class ThinkStep(val label: String) { SCAN("Scan"), CANDIDATES("Candidates"), CHECK("Check"), COMMIT("Commit") }

/** One candidate in the Check step. */
data class CandidateRow(val san: String, val ok: Boolean, val verdict: String)

/**
 * The coach panel (prototype `.coach`): a staged hint, never the answer first. [text] uses a small markup:
 * `**bold**`, `[c]coral[/c]` for threats and `[g]emerald[/g]` for support.
 */
data class CoachPanel(
    val kicker: String,
    val text: String,
    val actions: List<CoachButton> = listOf(CoachButton(CoachAct.DISMISS, "Got it")),
    val step: ThinkStep? = null,
    val rows: List<CandidateRow> = emptyList(),
    /** Shows "✓ Scan · ✓ Candidates · ✓ Check". */
    val habit: Boolean = false,
    /**
     * A remark the coach volunteers, as opposed to a question or an answer the player is acting on. It is never cut off
     * before there has been time to read it, and it can be closed.
     */
    val passive: Boolean = false,
    /** Which of two waiting remarks to keep: the higher. */
    val priority: Int = 0,
    val mood: CoachMood = CoachMood.CALM,
    /** The verdict on the move this is about, when it is worth naming. */
    val quality: MoveQuality? = null,
    /** Drawings shown with the remark. */
    val drawings: CoachOverlay = CoachOverlay(),
    /** What "Explain more" would ask the AI coach about this. */
    val ask: ExplainRequest? = null,
    /** The AI coach's longer explanation, once asked for ("Explain more"). */
    val aiText: String? = null,
    val aiBusy: Boolean = false,
) {
    val canExplain: Boolean get() = actions.any { it.act == CoachAct.EXPLAIN }

    /** How long it takes to read, so it isn't replaced or cleared before then. */
    val readingMs: Long
        get() = (2_500L + 380L * "$text ${aiText.orEmpty()}".split(' ').count { it.isNotBlank() }).coerceIn(5_000L, 14_000L)
}

/** Coach drawings on the board: beams, square marks and the attack/defend label. */
data class CoachOverlay(
    val marks: List<SquareMark> = emptyList(),
    val arrows: List<BoardArrow> = emptyList(),
    val callout: BoardCallout? = null,
)

/** A move the coach paused on (G2): the piece hovers over its target until the player decides. */
data class HeldMove(val hold: Hold, val san: String, val shown: Boolean)

/** A "Think it through" run at a critical moment. */
data class ThinkThrough(
    val step: ThinkStep,
    val best: Candidate,
    val threat: Threats.Threat?,
    val scanSolved: Boolean = false,
    val picks: List<Move> = emptyList(),
    val okPick: Move? = null,
)

data class MatchOutcome(val result: GameResult, val termination: Termination, val forPlayer: Outcome)

data class MatchUiState(
    val phase: MatchPhase = MatchPhase.LOADING,
    val opponent: Opponent = Opponents.marco,
    val playerName: String = "You",
    val playerRating: Int = RatingSeed.DEFAULT_ONLINE,
    val playerSide: Side = Side.WHITE,
    val orientation: Side = Side.WHITE,
    val game: Game = Game(),
    val sans: List<String> = emptyList(),
    val coachLevel: CoachLevel = CoachLevel.GUIDED,
    val timeControl: TimeControl = TimeControl.DEFAULT,
    val clock: ClockUi? = null,
    val thinking: Boolean = false,
    val outcome: MatchOutcome? = null,
    val coach: CoachPanel? = null,
    val overlay: CoachOverlay = CoachOverlay(),
    val hintFrom: Int? = null,
    val hintMove: Move? = null,
    val hintRevealed: Boolean = false,
    /** The player's move while the coach checks it (a fraction of a second). */
    val checking: Move? = null,
    val held: HeldMove? = null,
    /** With "Confirm moves" on: the move waiting for the player to confirm it. */
    val confirming: Move? = null,
    val think: ThinkThrough? = null,
    val hints: Int = 0,
    val takebacks: Int = 0,
    val heldMoves: Int = 0,
    val reconsidered: Int = 0,
    val playedAnyway: Int = 0,
    val thinkThroughs: Int = 0,
    /** The AI coach's post-game reflection ("Coach's take"), when this build has AI. */
    val reflection: String? = null,
    val reflecting: Boolean = false,
    val engineProblem: String? = null,
    /** The opening the game is in, once it has a name. */
    val opening: String? = null,
    /** The saved id of the game on the board, and every version of it (oldest first). */
    val gameId: String = "",
    val versions: List<GameRecord> = emptyList(),
    val message: Message? = null,
    val prefs: UserPreferences = UserPreferences(),
) {
    val isPlayersTurn: Boolean get() = phase == MatchPhase.PLAYING && game.sideToMove == playerSide && !thinking && outcome == null &&
        checking == null && held == null
    /** The board takes moves: real ones, or candidates in the Think it through Candidates step. */
    val boardMovable: Boolean get() = isPlayersTurn && (think == null || (think.step == ThinkStep.CANDIDATES && think.picks.size < 2))
    /** "Tap the piece that's in danger" (Scan step). */
    val scanTappable: Boolean get() = think?.step == ThinkStep.SCAN && think.threat != null && !think.scanSolved
    /** The piece hovering over its target while a move is checked or held. */
    val pendingMove: Move? get() = held?.hold?.move ?: checking ?: confirming
    val coachBusy: Boolean get() = held != null || think != null || checking != null
    val canTakeBack: Boolean get() = phase == MatchPhase.PLAYING && outcome == null && game.moves.any() && !coachBusy &&
        (thinking || game.plyCount >= 2 || (playerSide == Side.WHITE && game.plyCount >= 1))
    /** "One thing from this game". */
    val lesson: String get() = CoachCopy.lesson(reconsidered, playedAnyway, thinkThroughs)
    val canClaimDraw: Boolean get() = isPlayersTurn && (game.canClaimThreefold || game.canClaimFiftyMoves)

    data class Message(val id: Long, val text: String)
}

@HiltViewModel
class MatchViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val engine: EngineGateway,
    private val games: GameRepository,
    private val preferences: UserPreferencesRepository,
    private val auth: AuthRepository,
    private val env: MatchEnvironment,
    private val ai: AiCoach,
) : ViewModel() {

    private val route = MatchRoute(
        opponentId = savedState.get<String>("opponentId") ?: Opponents.marco.id,
        coachLevel = savedState.get<String>("coachLevel") ?: CoachLevel.GUIDED.name,
        baseMinutes = savedState.get<Int>("baseMinutes") ?: TimeControl.DEFAULT.baseMinutes,
        incrementSeconds = savedState.get<Int>("incrementSeconds") ?: TimeControl.DEFAULT.incrementSeconds,
        side = savedState.get<String>("side") ?: SideChoice.WHITE.name,
        resumeId = savedState.get<String>("resumeId"),
    )

    private val _state = MutableStateFlow(MatchUiState())
    val state: StateFlow<MatchUiState> = _state.asStateFlow()

    private val opponent: Opponent = Opponents.byId(route.opponentId) ?: Opponents.marco
    private val bot: BotConfig = BotConfig.byId(opponent.id) ?: BotConfig.aggressor
    private val random = env.random()

    private var gameId = ""
    private var startedAt = 0L
    private var botJob: Job? = null
    private var hintJob: Job? = null
    private var coachJob: Job? = null
    /** The engine's view of the player's position, fetched as their turn starts (hints, holds, critical moments). */
    private var prefetch: Pair<Game, Deferred<EngineAnalysis?>>? = null
    private var prefetchDone: Pair<Game, EngineAnalysis?>? = null
    private var lastHoldPly: Int? = null
    private var riskyHold: Hold? = null
    private var thinkOffers = 0
    private var lastThinkOfferPly = -100
    private var aiJob: Job? = null
    /** What the coach saw this game, in plain facts, for the post-game reflection. */
    private val coachLog = mutableListOf<String>()
    private val coachLogMoves = mutableSetOf<String>()
    private var clockJob: Job? = null
    private var lastTick = 0L
    private var lastDrawOfferPly = -100
    private var messageId = 0L

    // ---- What the coach is saying ----
    /** A remark waiting for the one on screen to be read. */
    private var queued: CoachPanel? = null
    private var readJob: Job? = null
    private var readUntil = 0L
    /** The player has moved since the remark on screen appeared, so it goes once read. */
    private var movedOnWhileReading = false
    /** The last remark, to bring back when the coach is tapped. */
    private var lastRemark: CoachPanel? = null
    private var lastTalkPly = -100
    /** The opponent's last move, waiting for the engine's view of the reply position before it is judged. */
    private var botMove: BotMove? = null
    /** The side that made the last move, if that move was a mistake. */
    private var erred: Side? = null

    /** The saved game being continued, for its place among the versions. */
    private var origin: GameRecord? = null

    private class BotMove(val before: Game, val move: Move, val candidates: List<Candidate>)

    init {
        viewModelScope.launch { start(resume = route.resumeId) }
    }

    // ---- Lifecycle --------------------------------------------------------------------------------------------------

    private suspend fun start(resume: String?) {
        val prefs = preferences.preferences.first()
        val user = auth.currentUser.value
        val saved = resume?.let { games.get(it) }?.takeIf { !it.isFinished }
        val tc = if (saved != null) TimeControl(saved.baseMinutes, saved.incrementSeconds) else TimeControl(route.baseMinutes, route.incrementSeconds)
        val side = when {
            saved != null -> saved.side
            route.side == SideChoice.BLACK.name -> Side.BLACK
            route.side == SideChoice.RANDOM.name -> if (random.nextBoolean()) Side.WHITE else Side.BLACK
            else -> Side.WHITE
        }
        val game = saved?.let { runCatching { it.toGame() }.getOrNull() } ?: Game()
        gameId = saved?.id ?: env.newId()
        origin = saved
        startedAt = saved?.startedAt ?: env.wallMs()
        val baseMs = tc.baseMinutes * 60_000L
        _state.value = MatchUiState(
            phase = if (saved != null) MatchPhase.PLAYING else MatchPhase.VERSUS,
            opponent = opponent,
            playerName = user?.shownName ?: "You",
            playerRating = prefs.seedRating ?: RatingSeed.DEFAULT_ONLINE,
            playerSide = side,
            orientation = side,
            game = game,
            sans = game.sanMoves(),
            opening = openingOf(game),
            coachLevel = saved?.coachLevel?.let { runCatching { CoachLevel.valueOf(it) }.getOrNull() }
                ?: runCatching { CoachLevel.valueOf(route.coachLevel) }.getOrDefault(prefs.coachLevel),
            timeControl = tc,
            clock = if (tc.isUntimed) null else ClockUi(saved?.whiteClockMs ?: baseMs, saved?.blackClockMs ?: baseMs, null),
            hints = saved?.hints ?: 0,
            takebacks = saved?.takebacks ?: 0,
            heldMoves = saved?.heldMoves ?: 0,
            reconsidered = saved?.reconsidered ?: 0,
            playedAnyway = saved?.playedAnyway ?: 0,
            thinkThroughs = saved?.thinkThroughs ?: 0,
            prefs = prefs,
            gameId = gameId,
        )
        if (saved == null) delay(VERSUS_MS)
        runCatching { engine.newGame() }
        _state.update { it.copy(phase = MatchPhase.PLAYING) }
        persist()
        refreshVersions()
        startClock()
        if (_state.value.game.sideToMove != side) requestBotMove() else onPlayersTurn()
    }

    fun rematch() {
        reset()
        viewModelScope.launch { start(resume = null) }
    }

    // ---- Versions ---------------------------------------------------------------------------------------------------

    /** Starts a new version after [ply] moves and plays on from there. The game as it stands is kept. */
    fun playFrom(ply: Int) {
        val s = _state.value
        if (gameId.isEmpty() || !s.game.canBranchAt(ply, s.outcome != null)) return
        tick()
        val original = record()
        val branch = original.branch(env.newId(), ply, env.wallMs())
        reset()
        viewModelScope.launch {
            games.save(original)
            games.save(branch)
            start(resume = branch.id)
            say("New version from move ${ply / 2 + 1}. The other one is kept.")
        }
    }

    /** Goes back to another unfinished version. */
    fun openVersion(id: String) {
        val s = _state.value
        if (id == gameId || s.versions.none { it.id == id && !it.isFinished }) return
        tick()
        val current = record().takeIf { s.game.moves.isNotEmpty() }
        reset()
        viewModelScope.launch {
            current?.let { games.save(it) }
            start(resume = id)
        }
    }

    private fun refreshVersions() {
        viewModelScope.launch {
            val all = games.games.first()
            val family = all.firstOrNull { it.id == gameId }?.familyId ?: return@launch
            val versions = all.filter { it.familyId == family }.sortedBy { it.startedAt }
            _state.update { it.copy(versions = versions) }
        }
    }

    private fun reset() {
        stopJobs()
        lastDrawOfferPly = -100
        prefetch = null
        prefetchDone = null
        lastHoldPly = null
        riskyHold = null
        thinkOffers = 0
        lastThinkOfferPly = -100
        coachLog.clear()
        coachLogMoves.clear()
        clearCoach()
        lastRemark = null
        lastTalkPly = -100
        botMove = null
        erred = null
    }

    override fun onCleared() {
        stopJobs()
    }

    private fun stopJobs() {
        botJob?.cancel()
        hintJob?.cancel()
        coachJob?.cancel()
        aiJob?.cancel()
        clockJob?.cancel()
        readJob?.cancel()
    }

    // ---- Moves ------------------------------------------------------------------------------------------------------

    fun onPlayerMove(move: Move) {
        val s = _state.value
        if (!s.isPlayersTurn || move !in s.game.position.legalMoves()) return
        if (s.think != null) {
            pickCandidate(move)
            return
        }
        // "Confirm moves": the first time, the piece waits over its square; the same move again (or Play) plays it.
        if (s.prefs.confirmMoves && s.confirming != move) {
            _state.update { it.copy(confirming = move) }
            return
        }
        if (s.confirming != null) _state.update { it.copy(confirming = null) }
        hintJob?.cancel()
        coachJob?.cancel()
        val game = s.game
        val before = prefetched(game)
        // Most moves are fine and go straight through; only a move the engine hasn't already cleared is checked.
        if (before != null && quickClear(before, move, s.coachLevel)) {
            commit(move, judge(game, move, before, null))
            return
        }
        clearCoach()
        _state.update { it.copy(checking = move, hintFrom = null, hintMove = null) }
        coachJob = viewModelScope.launch {
            var judged: JudgedMove? = null
            val hold = try {
                val candidates = (before ?: prefetchFor(game).await()?.candidates).orEmpty().filter { it.move in game.position.legalMoves() }
                if (candidates.isEmpty() || quickClear(candidates, move, s.coachLevel)) {
                    judged = judge(game, move, candidates, null)
                    null
                } else {
                    val after = engine.analyse(game.play(move), CHECK).best
                    judged = judge(game, move, candidates, after)
                    HeldMoveDetector.assess(game.position, move, candidates, after, threshold(s.coachLevel), lastHoldPly?.let { game.plyCount - it })
                }
            } catch (_: EngineUnavailableException) {
                null // The coach can't check without the engine; the move simply goes through.
            }
            if (_state.value.game !== game || _state.value.checking != move) return@launch
            _state.update { it.copy(checking = null) }
            if (hold == null) commit(move, judged) else holdMove(game, hold)
        }
    }

    /** The move is the engine's choice, or one of its candidates within the level's threshold. */
    private fun quickClear(candidates: List<Candidate>, move: Move, level: CoachLevel): Boolean {
        val best = candidates.maxByOrNull { it.score } ?: return true
        if (best.move == move) return true
        val known = candidates.firstOrNull { it.move == move } ?: return false
        return best.score.centipawns - known.score.centipawns < threshold(level)
    }

    /** Plays the player's move and hands over to the bot. */
    private fun commit(move: Move, judged: JudgedMove? = null) {
        movedOn()
        applyMove(move)
        judged?.let(::remarkOnYours)
        if (_state.value.outcome == null) requestBotMove()
    }

    // ---- Remarks on moves ---------------------------------------------------------------------------------------------

    /**
     * The move as the engine saw it, if it scored it: from the candidates, or from [after], the best line in the
     * position the move leads to (scored for the other side).
     */
    private fun judge(game: Game, move: Move, candidates: List<Candidate>, after: Candidate?): JudgedMove? {
        val legal = candidates.filter { it.move in game.position.legalMoves() }.sortedByDescending { it.score }
        val best = legal.firstOrNull() ?: return null
        val known = legal.firstOrNull { it.move == move }
        val next = game.play(move)
        val mates = next.status is GameStatus.Checkmate
        val score = when {
            mates -> UciScore.Mate(1)
            known != null -> known.score
            after != null -> -after.score
            else -> return null
        }
        val previous = game.lastMove
        return JudgedMove(
            before = game.position,
            move = move,
            best = if (mates) move else best.move,
            bestScore = if (mates) score else best.score,
            score = score,
            secondScore = legal.getOrNull(1)?.score,
            reply = after?.move ?: known?.pv?.getOrNull(1),
            book = game.startPosition == Position.START && Openings.of((0..next.plyCount).map(next::positionAt)).bookPlies >= next.plyCount,
            opening = Openings.named(next.position)?.name,
            ply = next.plyCount,
            opponentErred = erred == game.sideToMove.opposite,
            retakes = previous != null && previous.to == move.to && game.positionAt(game.plyCount - 1).isCapture(previous),
            landed = game.moves.filterIndexed { i, _ -> i % 2 == game.plyCount % 2 }.map { it.to }.toSet(),
        )
    }

    private fun remarkOnYours(judged: JudgedMove) {
        val s = _state.value
        noteError(judged, s.playerSide)
        if (s.outcome != null) return
        MoveCommentary.yours(judged, s.coachLevel, opponent.firstName)?.let { speak(judged, it, mine = true) }
    }

    private fun remarkOnTheirs(game: Game, reply: Candidate?) {
        val pending = botMove ?: return
        botMove = null
        if (pending.before.plyCount + 1 != game.plyCount || game.lastMove != pending.move) return
        val judged = judge(pending.before, pending.move, pending.candidates, reply) ?: return
        // The same search depth for both halves: the position it left behind, as the player's own analysis sees it.
        val settled = reply?.let { judged.copy(score = -it.score, reply = it.move) } ?: judged
        val s = _state.value
        noteError(settled, s.playerSide.opposite)
        MoveCommentary.theirs(settled, s.coachLevel, opponent.firstName)?.let { speak(settled, it, mine = false) }
    }

    private fun noteError(judged: JudgedMove, side: Side) {
        val quality = MoveCommentary.quality(judged)
        erred = side.takeIf { quality == MoveQuality.MISTAKE || quality == MoveQuality.BLUNDER || quality == MoveQuality.MISSED_WIN }
    }

    /** Says a remark, unless it is too small for the moment: the coach would rather be quiet than chatty. */
    private fun speak(judged: JudgedMove, remark: Remark, mine: Boolean) {
        val s = _state.value
        if (remark.priority == 1 && judged.ply - lastTalkPly < QUIET_PLIES) return
        if (remark.priority < 2 && s.coachLevel == CoachLevel.SUBTLE) return
        lastTalkPly = judged.ply
        val number = judged.before.fullmoveNumber
        val dots = if (judged.before.sideToMove == Side.WHITE) "." else "…"
        val quality = remark.quality.takeIf { it.isError || it == MoveQuality.GREAT }
        var panel = CoachPanel(
            kicker = "$number$dots ${San.of(judged.before, judged.move)}",
            text = CoachVoice.line(s.prefs.persona, remark.key, remark.text, remark.vars, judged.ply),
            actions = if (mine && remark.quality.isError) listOf(CoachButton(CoachAct.TAKE_BACK, "Try again", primary = true)) else emptyList(),
            passive = true,
            priority = remark.priority,
            mood = remark.mood,
            quality = quality,
            drawings = remark.overlay,
        )
        if (remark.priority >= 2) panel = explainable(panel, remarkFacts(judged, remark, s.coachLevel))
        present(panel)
    }

    // ---- The coach's voice: one thing at a time, long enough to read -------------------------------------------------

    private val unread: Boolean get() = _state.value.coach != null && env.elapsedMs() < readUntil

    /** A remark, or an offer: it waits while something is still being read or acted on. */
    private fun present(panel: CoachPanel) {
        val current = _state.value.coach
        if (current != null && (!current.passive || unread)) {
            if (queued.let { it == null || panel.priority >= it.priority }) queued = panel
            return
        }
        show(panel)
    }

    /** Puts [panel] on screen now: for questions and answers the player is waiting for. */
    private fun show(panel: CoachPanel, overlay: CoachOverlay = panel.drawings) {
        readJob?.cancel()
        movedOnWhileReading = false
        readUntil = env.elapsedMs() + panel.readingMs
        if (panel.passive) lastRemark = panel
        _state.update { it.copy(coach = panel, overlay = overlay) }
        if (panel.passive) awaitReading(panel.readingMs)
    }

    private fun awaitReading(ms: Long) {
        readJob?.cancel()
        readJob = viewModelScope.launch {
            delay(ms)
            val waiting = queued
            queued = null
            if (waiting != null) show(waiting) else if (movedOnWhileReading) clearCoach()
        }
    }

    /** Nothing to say any more. */
    private fun clearCoach() {
        readJob?.cancel()
        queued = null
        _state.update { it.copy(coach = null, overlay = CoachOverlay()) }
    }

    /**
     * The player has moved. A remark already read makes way; one still being read stays until it has been; questions
     * about the old position are gone at once.
     */
    private fun movedOn() {
        queued = null
        val current = _state.value.coach ?: return
        if (current.passive && unread) {
            movedOnWhileReading = true
            _state.update { it.copy(overlay = CoachOverlay()) }
        } else {
            clearCoach()
        }
    }

    /** Tapping the coach: what it last said, or a hint if it had nothing. */
    fun askCoach() {
        val s = _state.value
        if (s.coach != null) return
        val last = lastRemark
        // Its drawings belonged to a position that may be gone.
        if (last != null) show(last.copy(drawings = CoachOverlay(), actions = emptyList())) else hint()
    }

    // ---- Think Before You Move: held moves (G2/G3) ------------------------------------------------------------------------

    private fun holdMove(game: Game, hold: Hold) {
        lastHoldPly = game.plyCount
        val level = _state.value.coachLevel
        // Direct coaching shows the attackers and defenders straight away; Guided waits for "Show me".
        val shown = level == CoachLevel.DIRECT
        val san = San.of(game.position, hold.move)
        log(game, "the coach held $san: ${AiFacts.held(game.position, hold, level).facts.first()}", hold.move)
        _state.update { it.copy(held = HeldMove(hold, san, shown), heldMoves = it.heldMoves + 1) }
        val panel = voiced(CoachCopy.heldPanel(game.position, hold, level, shown).copy(mood = CoachMood.CONCERNED), heldKey(hold, level, shown), game, hold)
        show(
            if (shown) explainable(panel, AiFacts.held(game.position, hold, level)) else panel,
            if (shown) CoachCopy.heldOverlay(game.position, hold) else CoachOverlay(),
        )
        persist()
    }

    fun showMe() {
        val s = _state.value
        val h = s.held ?: return
        if (h.shown) return
        _state.update { it.copy(held = h.copy(shown = true)) }
        val panel = CoachCopy.heldPanel(s.game.position, h.hold, s.coachLevel, shown = true).copy(mood = CoachMood.CONCERNED)
        val prefix = CoachVoice.line(s.prefs.persona, "showPrefix", "")
        show(
            explainable(panel.copy(text = prefix + panel.text), AiFacts.held(s.game.position, h.hold, s.coachLevel)),
            CoachCopy.heldOverlay(s.game.position, h.hold),
        )
    }

    /** Which personality line stands for a held-move question, if any: only the questions, never the facts. */
    private fun heldKey(hold: Hold, level: CoachLevel, shown: Boolean): String? = when {
        shown -> null
        level == CoachLevel.SUBTLE -> "heldSubtle"
        hold.reason is HoldReason.LosesPiece -> "held1"
        hold.reason is HoldReason.AllowsMate -> "heldMate"
        else -> "heldOther"
    }

    private fun voiced(panel: CoachPanel, key: String?, game: Game, hold: Hold): CoachPanel {
        if (key == null) return panel
        val vars = (hold.reason as? HoldReason.LosesPiece)?.let { mapOf("square" to Squares.name(it.victim)) }.orEmpty()
        return panel.copy(text = CoachVoice.line(_state.value.prefs.persona, key, panel.text, vars, game.plyCount))
    }

    fun reconsider() {
        val s = _state.value
        val h = s.held ?: return
        lastTick = env.elapsedMs()
        logMore("The player reconsidered and chose another move.")
        _state.update { it.copy(held = null, reconsidered = it.reconsidered + 1) }
        val panel = CoachCopy.goodCall(s.game.position, h.hold, s.game.plyCount)
        show(panel.copy(text = CoachVoice.line(s.prefs.persona, "goodCall", panel.text, seed = s.game.plyCount)))
        persist()
    }

    fun playAnyway() {
        val h = _state.value.held ?: return
        lastTick = env.elapsedMs()
        riskyHold = h.hold
        logMore("The player played it anyway.")
        clearCoach()
        _state.update { it.copy(held = null, playedAnyway = it.playedAnyway + 1) }
        commit(h.hold.move)
    }

    // ---- Think Before You Move: "Think it through" at critical moments ------------------------------------------------

    /** The player is to move: start the engine looking, and offer Think it through if this is a critical moment. */
    private fun onPlayersTurn() {
        val s = _state.value
        if (!s.isPlayersTurn) return
        val game = s.game
        val pending = prefetchFor(game)
        coachJob?.cancel()
        coachJob = viewModelScope.launch {
            val analysis = pending.await() ?: return@launch
            val now = _state.value
            if (now.game !== game || !now.isPlayersTurn || now.think != null) return@launch
            // "That cost you" is already about the move just played.
            if (now.coach?.passive == false) return@launch
            remarkOnTheirs(game, analysis.best)
            if (now.coachLevel == CoachLevel.SUBTLE || thinkOffers >= MAX_THINK_OFFERS) return@launch
            if (game.plyCount - lastThinkOfferPly < THINK_SPACING_PLIES) return@launch
            val candidates = analysis.candidates.filter { it.move in game.position.legalMoves() }
            if (!CriticalMoment.isCritical(game.position, candidates)) return@launch
            thinkOffers++
            lastThinkOfferPly = game.plyCount
            val offer = CoachCopy.offer
            present(offer.copy(text = CoachVoice.line(now.prefs.persona, "thinkOffer", offer.text), priority = OFFER_PRIORITY))
        }
    }

    fun thinkItThrough() {
        val s = _state.value
        if (!s.isPlayersTurn || s.think != null) return
        val game = s.game
        val best = prefetched(game)?.maxByOrNull { it.score } ?: return
        coachJob?.cancel()
        coachJob = viewModelScope.launch {
            // What would the opponent do if it were their move? That's the threat to scan for.
            val threat = Threats.nullMove(game.position)?.let { nm ->
                val reply = try {
                    engine.analyse(nm, CHECK).best
                } catch (_: EngineUnavailableException) {
                    null
                }
                reply?.let { Threats.threat(game.position, it.move, best.score, it.score) }
            }
            if (_state.value.game !== game || !_state.value.isPlayersTurn) return@launch
            queued = null
            _state.update { it.copy(think = ThinkThrough(ThinkStep.SCAN, best, threat), hintFrom = null, hintMove = null) }
            show(CoachCopy.scan(game.position, threat))
        }
    }

    /** Scan step: the player taps the piece they think is in danger. */
    fun onSquareTap(square: Int) {
        val s = _state.value
        val t = s.think ?: return
        val threat = t.threat ?: return
        if (t.step != ThinkStep.SCAN || t.scanSolved) return
        if (square == threat.target) {
            _state.update { it.copy(think = t.copy(scanSolved = true)) }
            show(CoachCopy.scanSolved(s.game.position, threat), CoachCopy.scanOverlay(threat))
        } else {
            say(CoachCopy.scanMiss(s.game.position, square))
        }
    }

    private fun toCandidates(t: ThinkThrough) {
        val pos = _state.value.game.position
        _state.update { it.copy(think = t.copy(step = ThinkStep.CANDIDATES, picks = emptyList(), okPick = null)) }
        show(CoachCopy.candidates(pos, emptyList()))
    }

    private fun pickCandidate(move: Move) {
        val s = _state.value
        val t = s.think ?: return
        if (t.step != ThinkStep.CANDIDATES || move in t.picks || t.picks.size >= 2) return
        val picks = t.picks + move
        _state.update { it.copy(think = t.copy(picks = picks)) }
        show(CoachCopy.candidates(s.game.position, picks), CoachCopy.candidateOverlay(picks))
    }

    private fun checkCandidates(t: ThinkThrough) {
        val game = _state.value.game
        val pos = game.position
        if (t.picks.isEmpty()) return
        _state.update { it.copy(think = t.copy(step = ThinkStep.CHECK)) }
        show(CoachCopy.checking())
        coachJob?.cancel()
        coachJob = viewModelScope.launch {
            val before = prefetched(game).orEmpty()
            val bestCp = t.best.score.centipawns
            val results = try {
                t.picks.map { m ->
                    val after = engine.analyse(game.play(m), CHECK).best
                    val loss = after?.let { bestCp - (-it.score).centipawns } ?: 0
                    val ok = loss <= THINK_OK_CP
                    val hold = if (ok) null else HeldMoveDetector.assess(pos, m, before, after, THINK_OK_CP + 1, null)
                    Triple(m, loss, CandidateRow(San.of(pos, m), ok, CoachCopy.verdict(pos, hold, ok)))
                }
            } catch (_: EngineUnavailableException) {
                if (_state.value.game === game) {
                    clearCoach()
                    _state.update { it.copy(think = null) }
                    say("Checking moves needs the engine, which isn’t available right now.")
                }
                return@launch
            }
            if (_state.value.game !== game || _state.value.think?.step != ThinkStep.CHECK) return@launch
            val pick = results.filter { it.third.ok }.minByOrNull { it.second }?.first
            val rows = results.map { it.third }
            val threatFact = t.threat?.let { th ->
                "The opponent threatened to win the ${CoachCopy.name(th.piece)} on ${Squares.name(th.target)}."
            }
            _state.update { it.copy(think = t.copy(step = ThinkStep.CHECK, okPick = pick)) }
            show(
                explainable(CoachCopy.checked(pos, rows, pick), AiFacts.checked(pos, rows, threatFact, _state.value.coachLevel)),
                CoachCopy.checkOverlay(results.map { r -> r.first to r.third.ok }),
            )
        }
    }

    private fun playPick(t: ThinkThrough) {
        val pick = t.okPick ?: return
        lastTick = env.elapsedMs()
        val g = _state.value.game
        val pickSan = San.of(g.position, pick)
        val scanned = t.threat?.let { "spotted the threat to the ${CoachCopy.name(it.piece)} on ${Squares.name(it.target)}" } ?: "scanned for threats"
        log(g, "at a critical moment the player used Think it through: $scanned, compared ${t.picks.size} candidate moves, and played $pickSan, which held up.", pick)
        clearCoach()
        _state.update { it.copy(think = null, thinkThroughs = it.thinkThroughs + 1) }
        applyMove(pick)
        val habit = CoachCopy.habit(threatFound = t.threat != null)
        show(habit.copy(text = CoachVoice.line(_state.value.prefs.persona, "habit", habit.text)))
        if (_state.value.outcome == null) requestBotMove()
    }

    private fun stopThinking() {
        coachJob?.cancel()
        lastTick = env.elapsedMs()
        clearCoach()
        _state.update { it.copy(think = null) }
    }

    /** Every coach panel button lands here. */
    fun onCoach(act: CoachAct) {
        val t = _state.value.think
        when (act) {
            CoachAct.EXPLAIN -> explainMore()
            CoachAct.REVEAL -> revealHint()
            CoachAct.DISMISS, CoachAct.PLAY_ON -> dismissCoach()
            CoachAct.RECONSIDER -> reconsider()
            CoachAct.SHOW_ME -> showMe()
            CoachAct.PLAY_ANYWAY -> playAnyway()
            CoachAct.TAKE_BACK -> takeBack()
            CoachAct.THINK -> thinkItThrough()
            CoachAct.NOT_NOW -> if (t != null) stopThinking() else dismissCoach()
            CoachAct.NEXT -> t?.let(::toCandidates)
            CoachAct.START_OVER -> t?.let(::toCandidates)
            CoachAct.CHECK -> t?.let(::checkCandidates)
            CoachAct.PLAY_PICK -> t?.let(::playPick)
        }
    }

    // ---- Engine prefetch ----------------------------------------------------------------------------------------------

    private fun prefetchFor(game: Game): Deferred<EngineAnalysis?> {
        prefetch?.let { (g, d) -> if (g === game) return d }
        val d = viewModelScope.async {
            val result = try {
                engine.analyse(game, PREFETCH)
            } catch (_: EngineUnavailableException) {
                null
            }
            prefetchDone = game to result
            result
        }
        prefetch = game to d
        return d
    }

    /** The prefetched candidates for [game], if they have arrived. */
    private fun prefetched(game: Game): List<Candidate>? {
        val (g, analysis) = prefetchDone ?: return null
        return if (g === game) analysis?.candidates else null
    }

    private fun applyMove(move: Move) {
        tick()
        _state.update { s ->
            val mover = s.game.sideToMove
            val clockWasRunning = s.game.plyCount >= 2
            val next = s.game.play(move)
            val clock = s.clock?.let { c ->
                val inc = if (clockWasRunning) s.timeControl.incrementSeconds * 1000L else 0L
                if (mover == Side.WHITE) c.copy(whiteMs = c.whiteMs + inc) else c.copy(blackMs = c.blackMs + inc)
            }
            s.copy(
                game = next,
                sans = s.sans + San.of(s.game.position, move),
                clock = clock,
                opening = openingOf(next) ?: s.opening,
                overlay = CoachOverlay(),
                hintFrom = null,
                hintMove = null,
                hintRevealed = false,
            )
        }
        // Their drawings belonged to the position before this move.
        queued = queued?.copy(drawings = CoachOverlay())
        checkBoardEnd()
        persist()
    }

    private fun requestBotMove() {
        botJob?.cancel()
        _state.update { it.copy(thinking = true) }
        botJob = viewModelScope.launch {
            val before = _state.value.game
            val started = env.elapsedMs()
            val analysis = try {
                engine.analyse(before, bot.search)
            } catch (e: EngineUnavailableException) {
                _state.update { it.copy(thinking = false, engineProblem = "${opponent.firstName} can’t think on this device right now. Your game is saved.") }
                return@launch
            }
            val position = before.position
            val candidates = analysis.candidates.filter { it.move in position.legalMoves() }
            if (candidates.isEmpty()) {
                _state.update { it.copy(thinking = false, engineProblem = "${opponent.firstName} lost the thread. Your game is saved.") }
                return@launch
            }
            // The bot claims a repetition or 50-move draw when it isn't better.
            if ((before.canClaimThreefold || before.canClaimFiftyMoves) && candidates.first().score.centipawns <= 0) {
                _state.update { it.copy(thinking = false) }
                finish(GameResult.DRAW, if (before.canClaimThreefold) Termination.THREEFOLD_REPETITION else Termination.FIFTY_MOVES)
                return@launch
            }
            val choice = BotPolicy.choose(position, candidates, bot, random)
            val remaining = _state.value.clock?.of(position.sideToMove)
            val think = BotPolicy.thinkTimeMs(position, candidates, before.lastMove, random, remaining)
            delay((think - (env.elapsedMs() - started)).coerceAtLeast(0))
            if (_state.value.outcome != null || _state.value.game !== before) return@launch
            _state.update { it.copy(thinking = false) }
            botMove = BotMove(before, choice.move, candidates)
            applyMove(choice.move)
            riskyHold?.let { risky ->
                riskyHold = null
                val cost = CoachCopy.thatCostYou(opponent.firstName, position, choice.move, risky, _state.value.playerSide)
                if (cost != null) logMore("${opponent.firstName} punished it with ${San.of(position, choice.move)}.", San.of(position, choice.move))
                if (cost != null && _state.value.outcome == null) {
                    val heldFrom = before.undo(1).position
                    val voice = cost.copy(
                        text = CoachVoice.line(_state.value.prefs.persona, "thatCost", cost.text, mapOf("what" to cost.text.substringBefore(" Takebacks"))),
                    )
                    queued = null
                    show(explainable(voice, AiFacts.held(heldFrom, risky, _state.value.coachLevel, playedAnyway = choice.move)))
                }
            }
            if (_state.value.outcome == null) onPlayersTurn()
        }
    }

    // ---- Clock ------------------------------------------------------------------------------------------------------

    private fun startClock() {
        clockJob?.cancel()
        if (_state.value.clock == null) return
        lastTick = env.elapsedMs()
        clockJob = viewModelScope.launch {
            while (isActive && _state.value.outcome == null) {
                delay(TICK_MS)
                tick()
            }
        }
    }

    /** Charges the time since the last tick to the side to move. Each side's first move is free. */
    private fun tick() {
        val now = env.elapsedMs()
        val elapsed = now - lastTick
        lastTick = now
        val s = _state.value
        val c = s.clock ?: return
        if (s.phase != MatchPhase.PLAYING || s.outcome != null) return
        // Coach time is free: the clock stops while a move is held or the player thinks it through.
        val running = if (s.game.plyCount >= 2 && !s.coachBusy) s.game.sideToMove else null
        if (running == null) {
            _state.update { it.copy(clock = c.copy(running = null)) }
            return
        }
        val next = if (running == Side.WHITE) c.copy(whiteMs = (c.whiteMs - elapsed).coerceAtLeast(0), running = running)
        else c.copy(blackMs = (c.blackMs - elapsed).coerceAtLeast(0), running = running)
        _state.update { it.copy(clock = next) }
        if (next.of(running) == 0L) {
            botJob?.cancel()
            val winner = running.opposite
            if (s.game.position.hasInsufficientMatingMaterial(winner)) finish(GameResult.DRAW, Termination.TIMEOUT_VS_INSUFFICIENT)
            else finish(GameResult.winner(winner), Termination.TIMEOUT)
        }
    }

    // ---- Endings ----------------------------------------------------------------------------------------------------

    private fun checkBoardEnd() {
        val g = _state.value.game
        when (val st = g.status) {
            GameStatus.Ongoing -> Unit
            is GameStatus.Checkmate -> finish(GameResult.winner(st.winner), Termination.CHECKMATE)
            GameStatus.Stalemate -> finish(GameResult.DRAW, Termination.STALEMATE)
            GameStatus.InsufficientMaterial -> finish(GameResult.DRAW, Termination.INSUFFICIENT_MATERIAL)
            GameStatus.FivefoldRepetition -> finish(GameResult.DRAW, Termination.FIVEFOLD_REPETITION)
            GameStatus.SeventyFiveMoveRule -> finish(GameResult.DRAW, Termination.SEVENTY_FIVE_MOVES)
        }
    }

    private fun finish(result: GameResult, termination: Termination) {
        if (_state.value.outcome != null) return
        botJob?.cancel()
        hintJob?.cancel()
        coachJob?.cancel()
        clockJob?.cancel()
        clearCoach()
        val forPlayer = when (result) {
            GameResult.DRAW -> Outcome.DRAW
            GameResult.winner(_state.value.playerSide) -> Outcome.WIN
            else -> Outcome.LOSS
        }
        _state.update {
            it.copy(
                outcome = MatchOutcome(result, termination, forPlayer),
                thinking = false, hintFrom = null, hintMove = null,
                checking = null, held = null, think = null,
                clock = it.clock?.copy(running = null),
            )
        }
        persist()
        reflect(result, termination, forPlayer)
        viewModelScope.launch {
            delay(OVER_DELAY_MS)
            _state.update { it.copy(phase = MatchPhase.OVER) }
        }
    }

    // ---- The AI coach -------------------------------------------------------------------------------------------------

    /** Adds "Explain more" to [panel] when this build has an AI coach. */
    private fun explainable(panel: CoachPanel, request: ExplainRequest): CoachPanel {
        if (!ai.available) return panel
        return panel.copy(actions = panel.actions + CoachButton(CoachAct.EXPLAIN, "Explain more", quiet = true), ask = request)
    }

    private fun explainMore() {
        val panel = _state.value.coach ?: return
        val request = panel.ask ?: return
        val busy = panel.copy(aiBusy = true, actions = panel.actions.filter { it.act != CoachAct.EXPLAIN })
        // Waiting for an answer counts as reading: nothing else may take its place.
        readJob?.cancel()
        readUntil = Long.MAX_VALUE
        _state.update { it.copy(coach = busy) }
        aiJob?.cancel()
        aiJob = viewModelScope.launch {
            val answer = ai.explain(request)
            if (_state.value.coach != busy) return@launch
            when (answer) {
                is AppResult.Ok -> show(busy.copy(aiBusy = false, aiText = answer.value), _state.value.overlay)
                is AppResult.Err -> {
                    show(panel, _state.value.overlay) // offer it again
                    say("The coach couldn’t explain more right now.")
                }
            }
        }
    }

    private fun log(game: Game, event: String, move: Move?) {
        coachLog += "Move ${game.position.fullmoveNumber}: $event"
        move?.let { coachLogMoves += San.of(game.position, it) }
    }

    private fun logMore(text: String, san: String? = null) {
        if (coachLog.isEmpty()) return
        coachLog[coachLog.lastIndex] = coachLog.last() + " " + text
        san?.let { coachLogMoves += it }
    }

    /** The post-game reflection: a thinking model writes it from the coaching log; the lesson card is the fallback. */
    private fun reflect(result: GameResult, termination: Termination, forPlayer: Outcome) {
        val s = _state.value
        if (!ai.available || s.game.plyCount < MIN_PLIES_TO_REFLECT) return
        val side = if (s.playerSide == Side.WHITE) "White" else "Black"
        val outcome = when (forPlayer) {
            Outcome.WIN -> "the player won by ${termination.phrase}"
            Outcome.LOSS -> "the player lost by ${termination.phrase}"
            Outcome.DRAW -> "a draw by ${termination.phrase}"
        } + " after ${(s.game.plyCount + 1) / 2} moves (${result.pgn})"
        val events = buildList {
            addAll(coachLog)
            if (s.hints > 0) add("The player asked for ${s.hints} hint${if (s.hints == 1) "" else "s"}.")
            if (s.takebacks > 0) add("The player took back ${s.takebacks} time${if (s.takebacks == 1) "" else "s"}.")
        }
        val request = ReflectRequest(side, s.coachLevel.label, outcome, events, coachLogMoves.toSet())
        _state.update { it.copy(reflecting = true) }
        aiJob?.cancel()
        aiJob = viewModelScope.launch {
            val answer = ai.reflect(request)
            _state.update { it.copy(reflecting = false, reflection = (answer as? AppResult.Ok)?.value) }
        }
    }

    fun resign() {
        val s = _state.value
        if (s.phase != MatchPhase.PLAYING || s.outcome != null) return
        finish(GameResult.winner(s.playerSide.opposite), Termination.RESIGNATION)
    }

    fun claimDraw() {
        val s = _state.value
        if (!s.canClaimDraw) return
        finish(GameResult.DRAW, if (s.game.canClaimThreefold) Termination.THREEFOLD_REPETITION else Termination.FIFTY_MOVES)
    }

    /** The bot accepts when it is clearly worse, or in a level position late in the game. */
    fun offerDraw() {
        val s = _state.value
        if (!s.isPlayersTurn) return
        if (s.game.plyCount - lastDrawOfferPly < 20) {
            say("${opponent.firstName} declined. Play on a little first.")
            return
        }
        lastDrawOfferPly = s.game.plyCount
        viewModelScope.launch {
            val analysis = runCatching { engine.analyse(s.game, QUICK) }.getOrNull()
            val forPlayer = analysis?.best?.score?.centipawns ?: 0
            val accept = analysis != null && (forPlayer >= 150 || (kotlin.math.abs(forPlayer) <= 25 && s.game.plyCount >= 60))
            if (_state.value.game !== s.game || _state.value.outcome != null) return@launch
            if (accept) finish(GameResult.DRAW, Termination.AGREEMENT) else say("${opponent.firstName} declined the draw.")
        }
    }

    // ---- Help (coached games) -----------------------------------------------------------------------------------------

    /** Plays the move waiting for confirmation. */
    fun confirmMove() {
        val m = _state.value.confirming ?: return
        onPlayerMove(m)
    }

    fun cancelConfirm() = _state.update { it.copy(confirming = null) }

    fun takeBack() {
        if (_state.value.confirming != null) _state.update { it.copy(confirming = null) }
        val s = _state.value
        if (!s.canTakeBack) {
            say(
                when {
                    s.held != null -> "Decide on the held move first."
                    s.think != null -> "Finish thinking it through first, or skip it."
                    s.game.moves.isEmpty() -> "Nothing to take back yet."
                    else -> "Wait for your opponent."
                },
            )
            return
        }
        botJob?.cancel()
        hintJob?.cancel()
        coachJob?.cancel()
        riskyHold = null
        botMove = null
        erred = null
        lastRemark = null
        clearCoach()
        val plies = when {
            s.thinking -> 1
            s.game.sideToMove == s.playerSide -> 2
            else -> 1
        }.coerceAtMost(s.game.plyCount)
        _state.update {
            it.copy(
                game = it.game.undo(plies),
                sans = it.sans.dropLast(plies),
                thinking = false,
                hintFrom = null, hintMove = null, hintRevealed = false,
                takebacks = it.takebacks + 1,
            )
        }
        lastTick = env.elapsedMs()
        persist()
        say("Position restored.")
        if (_state.value.game.sideToMove != s.playerSide) requestBotMove() else onPlayersTurn()
    }

    /** First a nudge toward the piece; the move itself only if the player asks (prototype `hint()`). */
    fun hint() {
        val s = _state.value
        if (s.coachBusy) {
            say(if (s.held != null) "Decide on the held move first." else "You’re already thinking it through.")
            return
        }
        if (!s.isPlayersTurn || s.hintFrom != null) return
        hintJob = viewModelScope.launch {
            val candidates = prefetched(s.game) ?: try {
                engine.analyse(s.game, QUICK).candidates
            } catch (_: EngineUnavailableException) {
                say("Hints need the engine, which isn’t available right now.")
                return@launch
            }
            val best = candidates.filter { it.move in s.game.position.legalMoves() }.maxByOrNull { it.score } ?: return@launch
            if (_state.value.game !== s.game) return@launch
            val piece = s.game.position.pieceAt(best.move.from) ?: return@launch
            val name = piece.type.name.lowercase()
            val text = if (s.coachLevel == CoachLevel.DIRECT) {
                "Look at your $name on ${Squares.name(best.move.from)}. It has a strong move."
            } else {
                "Your $name could do more. Where would it be happiest?"
            }
            _state.update { it.copy(hintFrom = best.move.from, hintMove = best.move, hints = it.hints + 1) }
            val key = if (s.coachLevel == CoachLevel.DIRECT) "hintDirect" else "hintAsk"
            show(
                CoachPanel(
                    "Hint",
                    CoachVoice.line(s.prefs.persona, key, text, mapOf("piece" to name, "square" to Squares.name(best.move.from))),
                    listOf(CoachButton(CoachAct.REVEAL, "Show the move", primary = true), CoachButton(CoachAct.DISMISS, "I’ll find it", quiet = true)),
                    mood = CoachMood.THINKING,
                ),
            )
            persist()
        }
    }

    fun revealHint() {
        val s = _state.value
        val m = s.hintMove ?: return
        val pos = s.game.position
        val after = pos.play(m)
        val captured = pos.capturedPiece(m)
        val why = when {
            after.legalMoves().isEmpty() && after.isInCheck() -> "It’s checkmate."
            captured != null -> "It takes the ${captured.type.name.lowercase()}."
            after.isInCheck() -> "It gives check."
            m.promotion != null -> "It promotes."
            else -> "It improves your position."
        }
        val panel = explainable(CoachPanel("Hint", "**${San.of(pos, m)}**. $why"), AiFacts.hint(pos, m, s.coachLevel))
        _state.update { it.copy(hintRevealed = true) }
        show(panel)
    }

    fun dismissCoach() {
        val s = _state.value
        if (s.held != null) return // a held move needs a decision, not a dismissal
        if (s.think != null) {
            stopThinking()
            return
        }
        _state.update { it.copy(hintFrom = null, hintMove = null, hintRevealed = false) }
        // Closing one remark brings up the next, if one is waiting.
        val waiting = queued
        clearCoach()
        waiting?.let(::show)
    }

    private fun openingOf(game: Game): String? =
        if (game.startPosition != Position.START) null else Openings.of((0..game.plyCount).map(game::positionAt)).opening?.name

    fun flip() = _state.update { it.copy(orientation = it.orientation.opposite) }

    /** The View action: 3D stage ⇄ 2D board, remembered for the next game too. */
    fun toggleBoardStyle() {
        val next = if (_state.value.prefs.boardStyle == BoardStyle.THREE_D) BoardStyle.TWO_D else BoardStyle.THREE_D
        _state.update { it.copy(prefs = it.prefs.copy(boardStyle = next)) }
        viewModelScope.launch { preferences.update { it.copy(boardStyle = next) } }
    }

    fun consumeMessage(id: Long) = _state.update { if (it.message?.id == id) it.copy(message = null) else it }

    /** The finished game's id, once it has enough moves to review. */
    fun gameId(): String? = gameId.takeIf { it.isNotEmpty() && _state.value.outcome != null && _state.value.game.moves.size >= REVIEW_MIN_PLIES }

    fun say(text: String) = _state.update { it.copy(message = MatchUiState.Message(++messageId, text)) }

    // ---- Saving -----------------------------------------------------------------------------------------------------

    private fun persist() {
        val s = _state.value
        // A game nobody has moved in yet isn't worth keeping.
        if (gameId.isEmpty() || (s.game.moves.isEmpty() && s.outcome == null)) return
        val record = record()
        viewModelScope.launch { runCatching { games.save(record) } }
    }

    private fun record(): GameRecord {
        val s = _state.value
        return GameRecord(
            id = gameId,
            opponentId = opponent.id,
            playerSide = if (s.playerSide == Side.WHITE) "w" else "b",
            startedAt = startedAt,
            updatedAt = env.wallMs(),
            startFen = s.game.startPosition.toFen(),
            moves = s.game.moves.map { it.uci() },
            result = s.outcome?.result?.pgn,
            termination = s.outcome?.termination,
            baseMinutes = s.timeControl.baseMinutes,
            incrementSeconds = s.timeControl.incrementSeconds,
            whiteClockMs = s.clock?.whiteMs,
            blackClockMs = s.clock?.blackMs,
            coached = true,
            coachLevel = s.coachLevel.name,
            hints = s.hints,
            takebacks = s.takebacks,
            heldMoves = s.heldMoves,
            reconsidered = s.reconsidered,
            playedAnyway = s.playedAnyway,
            thinkThroughs = s.thinkThroughs,
            botVersion = bot.version,
            rootId = origin?.rootId,
            parentId = origin?.parentId,
            branchPly = origin?.branchPly,
        )
    }

    internal companion object {
        /** Matches ReviewService.MIN_PLIES: shorter games have nothing to review. */
        const val REVIEW_MIN_PLIES = 6
        const val VERSUS_MS = 1_900L
        const val TICK_MS = 100L
        const val OVER_DELAY_MS = 900L
        val QUICK = SearchLimits(multiPv = 1, depth = 12, movetimeMs = 400)
        /** The player's position, as their turn starts: enough lines to judge holds and critical moments. */
        val PREFETCH = SearchLimits(multiPv = 3, depth = 12, movetimeMs = 450)
        /** One position after a move: the opponent's best reply. */
        val CHECK = SearchLimits(multiPv = 1, depth = 12, movetimeMs = 250)

        /** Loss (cp) that holds a move, by level (§6.2). */
        fun threshold(level: CoachLevel): Int = when (level) {
            CoachLevel.SUBTLE -> 300
            CoachLevel.GUIDED -> 180
            CoachLevel.DIRECT -> 140
        }

        /** In the Check step, a candidate holds up if it's this close to the best move. */
        const val THINK_OK_CP = 70
        const val MAX_THINK_OFFERS = 3
        const val THINK_SPACING_PLIES = 10
        const val MIN_PLIES_TO_REFLECT = 10
        /** The smallest remarks are spaced at least this many half-moves apart. */
        const val QUIET_PLIES = 3
        /** A waiting offer to think it through beats a waiting remark. */
        const val OFFER_PRIORITY = 4
    }
}
