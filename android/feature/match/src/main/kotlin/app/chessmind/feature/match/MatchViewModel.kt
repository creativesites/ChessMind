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
import app.chessmind.chess.San
import app.chessmind.chess.Side
import app.chessmind.chess.Squares
import app.chessmind.chess.bot.BotBook
import app.chessmind.chess.bot.BotConfig
import app.chessmind.chess.bot.Candidate
import app.chessmind.chess.coach.CriticalMoment
import app.chessmind.chess.coach.HeldMoveDetector
import app.chessmind.chess.coach.Hold
import app.chessmind.chess.coach.HoldReason
import app.chessmind.chess.coach.Threats
import app.chessmind.chess.explain.GameStory
import app.chessmind.chess.explain.Plan
import app.chessmind.chess.explain.Plans
import app.chessmind.chess.explain.Reasons
import app.chessmind.chess.explain.Turn
import app.chessmind.chess.explain.Voice
import app.chessmind.chess.opening.LessonStep
import app.chessmind.chess.opening.Lessons
import app.chessmind.chess.opening.OpeningLesson
import app.chessmind.chess.opening.Openings
import app.chessmind.chess.bot.BotPolicy
import app.chessmind.chess.bot.SearchLimits
import app.chessmind.data.GameRecord
import app.chessmind.data.GameRecord.Outcome
import app.chessmind.data.CoachMemory
import app.chessmind.data.GameFocus
import app.chessmind.data.GameRepository
import app.chessmind.data.LessonProgress
import app.chessmind.data.LessonStore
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
import kotlinx.coroutines.Dispatchers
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
enum class CoachAct {
    EXPLAIN, REVEAL, DISMISS, RECONSIDER, SHOW_ME, PLAY_ANYWAY, TAKE_BACK, PLAY_ON, THINK, NOT_NOW, NEXT, CHECK, PLAY_PICK, START_OVER,
    /** Opening lessons. */
    TEACH_ME, JUST_PLAY, LESSON_HELP, LESSON_RETRY, LESSON_LEAVE, LESSON_WATCH,
    /** Game plan. */
    PLAN_SHOW,
}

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
    /** Stays up through the opponent's reply (e.g. "That cost you" arrives after it). */
    val sticky: Boolean = false,
    /** The AI coach's longer explanation, once asked for ("Explain more"). */
    val aiText: String? = null,
    val aiBusy: Boolean = false,
) {
    val canExplain: Boolean get() = actions.any { it.act == CoachAct.EXPLAIN }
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
    /** The opening lesson being played. */
    val opening: LessonRun? = null,
    /** The plan the coach is asking about or has shown. */
    val plan: Plan? = null,
    /** What the player is working on, from earlier games. */
    val focus: GameFocus? = null,
    /** The one thing to take from this game, once its review is ready. */
    val finding: String? = null,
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
    val message: Message? = null,
    val prefs: UserPreferences = UserPreferences(),
) {
    val isPlayersTurn: Boolean get() = phase == MatchPhase.PLAYING && game.sideToMove == playerSide && !thinking && outcome == null &&
        checking == null && held == null && opening?.tried == null
    /** The board takes moves: real ones, or candidates in the Think it through Candidates step. */
    val boardMovable: Boolean get() = isPlayersTurn && (think == null || (think.step == ThinkStep.CANDIDATES && think.picks.size < 2))
    /** "Tap the piece that's in danger" (Scan step). */
    val scanTappable: Boolean get() = think?.step == ThinkStep.SCAN && think.threat != null && !think.scanSolved
    /** The piece hovering over its target while a move is checked or held. */
    val pendingMove: Move? get() = held?.hold?.move ?: checking ?: opening?.tried ?: confirming
    val coachBusy: Boolean get() = held != null || think != null || checking != null || opening?.tried != null
    val canTakeBack: Boolean get() = phase == MatchPhase.PLAYING && outcome == null && game.moves.any() && !coachBusy &&
        (thinking || game.plyCount >= 2 || (playerSide == Side.WHITE && game.plyCount >= 1))
    /** "One thing from this game". */
    val lesson: String get() = finding ?: CoachCopy.lesson(reconsidered, playedAnyway, thinkThroughs)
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
    private val lessons: LessonStore,
    private val memory: CoachMemory,
) : ViewModel() {

    private val route = MatchRoute(
        opponentId = savedState.get<String>("opponentId") ?: Opponents.marco.id,
        coachLevel = savedState.get<String>("coachLevel") ?: CoachLevel.GUIDED.name,
        baseMinutes = savedState.get<Int>("baseMinutes") ?: TimeControl.DEFAULT.baseMinutes,
        incrementSeconds = savedState.get<Int>("incrementSeconds") ?: TimeControl.DEFAULT.incrementSeconds,
        side = savedState.get<String>("side") ?: SideChoice.WHITE.name,
        resumeId = savedState.get<String>("resumeId"),
        lessonId = savedState.get<String>("lessonId"),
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
    /** The panel "Explain more" belongs to, and what the AI coach is told about it. */
    private var explainable: Pair<CoachPanel, ExplainRequest>? = null
    private var aiJob: Job? = null
    /** What the coach saw this game, in plain facts, for the post-game reflection. */
    private val coachLog = mutableListOf<String>()
    private val coachLogMoves = mutableSetOf<String>()
    private var clockJob: Job? = null
    private var findingJob: Job? = null
    /** Each game offers a lesson at most once. */
    private var lessonOffered = false
    private var offeredLesson: OpeningLesson? = null
    /** The lesson that has just ended (and how many moves needed help), to be summed up on the player's next turn. */
    private var handover: Pair<OpeningLesson, Int>? = null
    /** The lesson summed up last ("What do I watch for?"). */
    private var taught: OpeningLesson? = null
    /** Until when the player is still reading what their lesson move did. */
    private var readUntil = 0L
    private var lastStory: GameStory? = null
    /** A change in the game the coach hasn't spoken about yet, and when it happened. */
    private var pendingTurn: Pair<Turn, Int>? = null
    private var lastPlanPly = -100
    private var lastTick = 0L
    private var lastDrawOfferPly = -100
    private var messageId = 0L

    init {
        viewModelScope.launch { start(resume = route.resumeId, lessonId = route.lessonId) }
        // The opening tables load once; doing it now keeps the first moves smooth.
        viewModelScope.launch(Dispatchers.Default) { Openings.isBook(Position.START) }
    }

    // ---- Lifecycle --------------------------------------------------------------------------------------------------

    private suspend fun start(resume: String?, lessonId: String? = null) {
        val prefs = preferences.preferences.first()
        val user = auth.currentUser.value
        val saved = resume?.let { games.get(it) }?.takeIf { !it.isFinished }
        val tc = if (saved != null) TimeControl(saved.baseMinutes, saved.incrementSeconds) else TimeControl(route.baseMinutes, route.incrementSeconds)
        val lesson = Lessons.byId(if (saved != null) saved.lesson else lessonId)
        val side = when {
            saved != null -> saved.side
            lesson != null -> lesson.side
            route.side == SideChoice.BLACK.name -> Side.BLACK
            route.side == SideChoice.RANDOM.name -> if (random.nextBoolean()) Side.WHITE else Side.BLACK
            else -> Side.WHITE
        }
        val game = saved?.let { runCatching { it.toGame() }.getOrNull() } ?: Game()
        gameId = saved?.id ?: env.newId()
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
            opening = lesson?.let { LessonRun(it, emptySet()) },
        )
        lesson?.let { l -> lessons.progress.first()[l.id]?.let { p -> _state.update { it.copy(opening = LessonRun(l, p.finished)) } } }
        lastStory = GameStory.of(game, side)
        viewModelScope.launch { memory.focus()?.let { f -> _state.update { it.copy(focus = f) } } }
        if (saved == null) delay(VERSUS_MS)
        runCatching { engine.newGame() }
        _state.update { it.copy(phase = MatchPhase.PLAYING) }
        persist()
        startClock()
        if (_state.value.game.sideToMove != side) requestBotMove() else onPlayersTurn()
    }

    fun rematch() {
        stopJobs()
        lastDrawOfferPly = -100
        prefetch = null
        prefetchDone = null
        lastHoldPly = null
        riskyHold = null
        thinkOffers = 0
        lastThinkOfferPly = -100
        explainable = null
        coachLog.clear()
        coachLogMoves.clear()
        findingJob?.cancel()
        lessonOffered = false
        offeredLesson = null
        handover = null
        readUntil = 0
        lastStory = null
        pendingTurn = null
        lastPlanPly = -100
        viewModelScope.launch { start(resume = null) }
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
        findingJob?.cancel()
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
        s.opening?.let { run ->
            val step = run.lesson.step(game.position)
            if (step != null) {
                if (move == step.move) lessonMove(run, step) else lessonDetour(run, step, move)
                return
            }
        }
        val before = prefetched(game)
        // Most moves are fine and go straight through; only a move the engine hasn't already cleared is checked.
        if (before != null && quickClear(before, move, holdAt(s))) {
            commit(move)
            return
        }
        _state.update { it.copy(checking = move, coach = null, overlay = CoachOverlay(), hintFrom = null, hintMove = null) }
        coachJob = viewModelScope.launch {
            val hold = try {
                val candidates = (before ?: prefetchFor(game).await()?.candidates).orEmpty().filter { it.move in game.position.legalMoves() }
                if (candidates.isEmpty() || quickClear(candidates, move, holdAt(s))) {
                    null
                } else {
                    val after = engine.analyse(game.play(move), CHECK).best
                    HeldMoveDetector.assess(game.position, move, candidates, after, holdAt(s), null)
                }
            } catch (_: EngineUnavailableException) {
                null // The coach can't check without the engine; the move simply goes through.
            }
            if (_state.value.game !== game || _state.value.checking != move) return@launch
            _state.update { it.copy(checking = null) }
            // Pausing on every slip would nag: soon after the last pause, only a blunder stops the game. Others get a note.
            val soon = lastHoldPly?.let { game.plyCount - it < HeldMoveDetector.COOLDOWN_PLIES } == true
            when {
                hold == null -> commit(move)
                soon && hold.lossCp < HeldMoveDetector.ALWAYS_HOLD_CP && hold.reason !is HoldReason.AllowsMate -> {
                    commit(move)
                    if (s.coachLevel != CoachLevel.SUBTLE) CoachCopy.passing(San.of(game.position, move), hold)?.let(::say)
                }
                else -> holdMove(game, hold)
            }
        }
    }

    /** The move is the engine's choice, or one of its candidates within the level's threshold. */
    private fun quickClear(candidates: List<Candidate>, move: Move, thresholdCp: Int): Boolean {
        val best = candidates.maxByOrNull { it.score } ?: return true
        if (best.move == move) return true
        val known = candidates.firstOrNull { it.move == move } ?: return false
        return best.score.centipawns - known.score.centipawns < thresholdCp
    }

    /** The loss that holds a move. When the player is working on not giving things away, smaller slips count too. */
    private fun holdAt(s: MatchUiState): Int = threshold(s.coachLevel) * (if (s.focus?.watchful == true) 3 else 4) / 4

    /** Plays the player's move and hands over to the bot. */
    private fun commit(move: Move) {
        applyMove(move)
        if (_state.value.outcome == null) requestBotMove()
    }

    // ---- Think Before You Move: held moves (G2/G3) ------------------------------------------------------------------------

    private fun holdMove(game: Game, hold: Hold) {
        lastHoldPly = game.plyCount
        val level = _state.value.coachLevel
        // Direct coaching shows the attackers and defenders straight away; Guided waits for "Show me".
        val shown = level == CoachLevel.DIRECT
        val san = San.of(game.position, hold.move)
        log(game, "the coach held $san: ${AiFacts.held(game.position, hold, level).facts.first()}", hold.move)
        _state.update {
            it.copy(
                held = HeldMove(hold, san, shown),
                heldMoves = it.heldMoves + 1,
                coach = CoachCopy.heldPanel(game.position, hold, level, shown).let { p ->
                    if (shown) explainable(p, AiFacts.held(game.position, hold, level, story = lastStory)) else p
                },
                overlay = if (shown) CoachCopy.heldOverlay(game.position, hold) else CoachOverlay(),
            )
        }
        persist()
    }

    fun showMe() {
        val s = _state.value
        val h = s.held ?: return
        if (h.shown) return
        _state.update {
            it.copy(
                held = h.copy(shown = true),
                coach = explainable(
                    CoachCopy.heldPanel(s.game.position, h.hold, s.coachLevel, shown = true),
                    AiFacts.held(s.game.position, h.hold, s.coachLevel, story = lastStory),
                ),
                overlay = CoachCopy.heldOverlay(s.game.position, h.hold),
            )
        }
    }

    fun reconsider() {
        val s = _state.value
        val h = s.held ?: return
        lastTick = env.elapsedMs()
        logMore("The player reconsidered and chose another move.")
        _state.update {
            it.copy(
                held = null,
                reconsidered = it.reconsidered + 1,
                overlay = CoachOverlay(),
                coach = CoachCopy.goodCall(s.game.position, h.hold, s.game.plyCount, lastStory?.recall),
            )
        }
        persist()
    }

    fun playAnyway() {
        val h = _state.value.held ?: return
        lastTick = env.elapsedMs()
        riskyHold = h.hold
        logMore("The player played it anyway.")
        _state.update { it.copy(held = null, overlay = CoachOverlay(), coach = null, playedAnyway = it.playedAnyway + 1) }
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
        if (onLessonTurn(s)) return
        coachJob = viewModelScope.launch {
            val analysis = pending.await() ?: return@launch
            if (_state.value.game !== game) return@launch
            val story = GameStory.of(game, s.playerSide)
            GameStory.turn(lastStory, story)?.let { pendingTurn = it to game.plyCount }
            lastStory = story
            val now = _state.value
            if (!now.isPlayersTurn || now.coach != null || now.think != null || now.coachLevel == CoachLevel.SUBTLE) return@launch
            val candidates = analysis.candidates.filter { it.move in game.position.legalMoves() }
            if (thinkOffers < MAX_THINK_OFFERS && game.plyCount - lastThinkOfferPly >= THINK_SPACING_PLIES && CriticalMoment.isCritical(game.position, candidates)) {
                thinkOffers++
                lastThinkOfferPly = game.plyCount
                _state.update { it.copy(coach = CoachCopy.offer) }
                return@launch
            }
            speakOfPlan(game, story, candidates)
        }
    }

    // ---- Opening lessons ------------------------------------------------------------------------------------------------

    /** Lesson business at the start of the player's turn; true when the lesson has the floor. */
    private fun onLessonTurn(s: MatchUiState): Boolean {
        val run = s.opening
        val step = run?.lesson?.step(s.game.position)
        if (run != null && step != null) {
            askLesson(run.copy(tried = null, help = if (run.knows(s.game)) LessonHelp.MEMORY else LessonHelp.QUESTION))
            return true
        }
        if (run != null) _state.update { it.copy(opening = null) }
        handover?.let { (lesson, slips) ->
            handover = null
            taught = lesson
            lastStory = GameStory.of(s.game, s.playerSide)
            lastPlanPly = s.game.plyCount // the handover is the plan for now
            _state.update { it.copy(coach = LessonCopy.handover(lesson, slips, castled = lastStory?.castled != null), overlay = CoachOverlay()) }
            return true
        }
        if (lessonOffered || s.game.startPosition != Position.START) return false
        val lesson = Lessons.recognise(s.game, s.playerSide) ?: return false
        lessonOffered = true
        coachJob = viewModelScope.launch {
            val progress = lessons.progress.first()[lesson.id] ?: LessonProgress()
            if (progress.declined >= MAX_DECLINED || _state.value.game !== s.game || _state.value.coach != null) return@launch
            offeredLesson = lesson
            _state.update { it.copy(coach = LessonCopy.offer(lesson, opponent.firstName, progress.runs)) }
        }
        return true
    }

    private fun askLesson(run: LessonRun) {
        val game = _state.value.game
        val step = run.lesson.step(game.position) ?: return
        _state.update { it.copy(opening = run, coach = LessonCopy.question(run, game, step), overlay = LessonCopy.overlay(run.help, step)) }
    }

    private fun teachMe() {
        val lesson = offeredLesson ?: return
        offeredLesson = null
        viewModelScope.launch {
            runCatching { lessons.update(lesson.id) { it.copy(declined = 0) } }
            val finished = lessons.progress.first()[lesson.id]?.finished.orEmpty()
            val s = _state.value
            if (!s.isPlayersTurn || lesson.step(s.game.position) == null) return@launch
            askLesson(LessonRun(lesson, finished).let { if (it.knows(s.game)) it.copy(help = LessonHelp.MEMORY) else it })
            persist()
        }
    }

    /** "Just play": turns an offer down, or ends the lesson here. The game goes on with the usual coaching. */
    private fun justPlay() {
        val offered = offeredLesson
        offeredLesson = null
        lastTick = env.elapsedMs()
        _state.update { it.copy(opening = null, coach = null, overlay = CoachOverlay()) }
        if (offered != null) viewModelScope.launch { runCatching { lessons.update(offered.id) { it.copy(declined = it.declined + 1) } } } else persist()
    }

    /** One more step of help: the question, the piece, then the move. */
    private fun lessonHelp() {
        val run = _state.value.opening ?: return
        if (run.tried != null || run.help == LessonHelp.MOVE) return
        val next = LessonHelp.entries[run.help.ordinal + 1]
        askLesson(run.copy(help = next, slips = run.slips + if (next == LessonHelp.PIECE) 1 else 0))
    }

    private fun lessonMove(run: LessonRun, step: LessonStep) {
        applyMove(step.move)
        val game = _state.value.game
        val done = run.lesson.replies(game.position).isEmpty()
        if (done) {
            handover = run.lesson to run.slips
            val path = OpeningLesson.path(game)
            viewModelScope.launch { runCatching { lessons.update(run.lesson.id) { it.copy(finished = it.finished + path, runs = it.runs + 1) } } }
        }
        val panel = LessonCopy.played(run, step)
        readUntil = env.elapsedMs() + READ_BASE_MS + panel.text.length * READ_CHAR_MS
        _state.update { it.copy(opening = if (done) null else run, coach = panel) }
        persist()
        if (_state.value.outcome == null) requestBotMove()
    }

    /** Another move than the lesson's: say what's different about it, and let the player choose. */
    private fun lessonDetour(run: LessonRun, step: LessonStep, move: Move) {
        val game = _state.value.game
        _state.update { it.copy(checking = move, coach = null, overlay = CoachOverlay()) }
        coachJob = viewModelScope.launch {
            var checked = false
            val hold = try {
                if (run.lesson.detour(game.position, move) != null) null else {
                    val before = prefetchFor(game).await()?.candidates.orEmpty().filter { it.move in game.position.legalMoves() }
                    checked = before.isNotEmpty()
                    if (before.isEmpty() || quickClear(before, move, LESSON_HOLD_CP)) null
                    else HeldMoveDetector.assess(game.position, move, before, engine.analyse(game.play(move), CHECK).best, LESSON_HOLD_CP, null)
                }
            } catch (_: EngineUnavailableException) {
                checked = false
                null
            }
            if (_state.value.game !== game || _state.value.checking != move) return@launch
            _state.update {
                it.copy(checking = null, opening = run.copy(tried = move, slips = run.slips + 1), coach = LessonCopy.detour(run, game.position, move, step, hold, checked))
            }
        }
    }

    private fun watchFor() {
        val lesson = taught ?: return
        _state.update { it.copy(coach = LessonCopy.watchFor(lesson)) }
    }

    private fun lessonRetry() {
        val run = _state.value.opening ?: return
        askLesson(run.copy(tried = null, help = maxOf(run.help, LessonHelp.QUESTION)))
    }

    private fun lessonLeave() {
        val move = _state.value.opening?.tried ?: return
        lastTick = env.elapsedMs()
        _state.update { it.copy(opening = null, coach = null, overlay = CoachOverlay()) }
        commit(move)
        say("We’ve left the lesson. I’ll coach you as usual from here.")
    }

    // ---- Game plan --------------------------------------------------------------------------------------------------------

    /** When the game has changed, the coach says what it means and asks for a plan; about once in ten moves of the game. */
    private fun speakOfPlan(game: Game, story: GameStory, candidates: List<Candidate>) {
        val (turn, since) = pendingTurn ?: return
        if (game.plyCount - since > TURN_STALE_PLIES) {
            pendingTurn = null
            return
        }
        if (game.plyCount - lastPlanPly < PLAN_SPACING_PLIES) return
        val plan = Plans.of(game.position, candidates).firstOrNull()
        // Without a plan the engine agrees with, only the start of an ending is worth a word.
        if (plan == null && turn != Turn.ENDGAME) return
        pendingTurn = null
        lastPlanPly = game.plyCount
        if (plan == null) _state.update { it.copy(coach = PlanCopy.general(story, turn)) }
        else tellPlan(plan, story, turn, shown = _state.value.coachLevel == CoachLevel.DIRECT)
    }

    private fun tellPlan(plan: Plan, story: GameStory, turn: Turn?, shown: Boolean) {
        val s = _state.value
        val panel = PlanCopy.panel(plan, story, turn, shown)
        val withMore = if (shown) explainable(panel, PlanCopy.facts(plan, story, s.game.position, s.coachLevel)) else panel
        _state.update { it.copy(plan = plan, coach = withMore, overlay = if (shown) PlanCopy.overlay(plan) else CoachOverlay(), hintFrom = null, hintMove = null, hintRevealed = false) }
    }

    /** "What's my plan?": always there to ask, whatever the coaching level. */
    fun plan() {
        val s = _state.value
        if (s.coachBusy) {
            say(if (s.held != null) "Decide on the held move first." else "One thing at a time: finish this first.")
            return
        }
        if (!s.isPlayersTurn) {
            say("Ask me when it’s your move.")
            return
        }
        s.opening?.let {
            say("Right now the plan is the opening. I’ll sum it up when we’re through.")
            return
        }
        coachJob?.cancel()
        coachJob = viewModelScope.launch {
            val candidates = prefetchFor(s.game).await()?.candidates?.filter { it.move in s.game.position.legalMoves() }
            if (_state.value.game !== s.game || _state.value.coachBusy) return@launch
            if (candidates == null) {
                say("Plans need the engine, which isn’t available right now.")
                return@launch
            }
            val story = GameStory.of(s.game, s.playerSide)
            lastPlanPly = s.game.plyCount
            val plan = Plans.of(s.game.position, candidates).firstOrNull()
            if (plan == null) _state.update { it.copy(coach = PlanCopy.general(story, null), overlay = CoachOverlay()) }
            else tellPlan(plan, story, null, shown = s.coachLevel == CoachLevel.DIRECT)
        }
    }

    private fun showPlan() {
        val plan = _state.value.plan ?: return
        tellPlan(plan, lastStory ?: GameStory.of(_state.value.game, _state.value.playerSide), null, shown = true)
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
            _state.update {
                it.copy(
                    think = ThinkThrough(ThinkStep.SCAN, best, threat),
                    coach = CoachCopy.scan(game.position, threat),
                    overlay = CoachOverlay(), hintFrom = null, hintMove = null,
                )
            }
        }
    }

    /** Scan step: the player taps the piece they think is in danger. */
    fun onSquareTap(square: Int) {
        val s = _state.value
        val t = s.think ?: return
        val threat = t.threat ?: return
        if (t.step != ThinkStep.SCAN || t.scanSolved) return
        if (square == threat.target) {
            _state.update {
                it.copy(
                    think = t.copy(scanSolved = true),
                    coach = CoachCopy.scanSolved(s.game.position, threat),
                    overlay = CoachCopy.scanOverlay(threat),
                )
            }
        } else {
            say(CoachCopy.scanMiss(s.game.position, square))
        }
    }

    private fun toCandidates(t: ThinkThrough) {
        val pos = _state.value.game.position
        _state.update {
            it.copy(
                think = t.copy(step = ThinkStep.CANDIDATES, picks = emptyList(), okPick = null),
                coach = CoachCopy.candidates(pos, emptyList()),
                overlay = CoachOverlay(),
            )
        }
    }

    private fun pickCandidate(move: Move) {
        val s = _state.value
        val t = s.think ?: return
        if (t.step != ThinkStep.CANDIDATES || move in t.picks || t.picks.size >= 2) return
        val picks = t.picks + move
        _state.update {
            it.copy(
                think = t.copy(picks = picks),
                coach = CoachCopy.candidates(s.game.position, picks),
                overlay = CoachCopy.candidateOverlay(picks),
            )
        }
    }

    private fun checkCandidates(t: ThinkThrough) {
        val game = _state.value.game
        val pos = game.position
        if (t.picks.isEmpty()) return
        _state.update { it.copy(think = t.copy(step = ThinkStep.CHECK), coach = CoachCopy.checking()) }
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
                    _state.update { it.copy(think = null, coach = null, overlay = CoachOverlay()) }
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
            _state.update {
                it.copy(
                    think = t.copy(step = ThinkStep.CHECK, okPick = pick),
                    coach = explainable(CoachCopy.checked(pos, rows, pick), AiFacts.checked(pos, rows, threatFact, it.coachLevel)),
                    overlay = CoachCopy.checkOverlay(results.map { r -> r.first to r.third.ok }),
                )
            }
        }
    }

    private fun playPick(t: ThinkThrough) {
        val pick = t.okPick ?: return
        lastTick = env.elapsedMs()
        val g = _state.value.game
        val pickSan = San.of(g.position, pick)
        val scanned = t.threat?.let { "spotted the threat to the ${CoachCopy.name(it.piece)} on ${Squares.name(it.target)}" } ?: "scanned for threats"
        log(g, "at a critical moment the player used Think it through: $scanned, compared ${t.picks.size} candidate moves, and played $pickSan, which held up.", pick)
        _state.update { it.copy(think = null, overlay = CoachOverlay(), coach = null, thinkThroughs = it.thinkThroughs + 1) }
        applyMove(pick)
        _state.update { it.copy(coach = CoachCopy.habit(threatFound = t.threat != null)) }
        if (_state.value.outcome == null) requestBotMove()
    }

    private fun stopThinking() {
        coachJob?.cancel()
        lastTick = env.elapsedMs()
        _state.update { it.copy(think = null, coach = null, overlay = CoachOverlay()) }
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
            CoachAct.TEACH_ME -> teachMe()
            CoachAct.JUST_PLAY -> justPlay()
            CoachAct.LESSON_HELP -> lessonHelp()
            CoachAct.LESSON_RETRY -> lessonRetry()
            CoachAct.LESSON_LEAVE -> lessonLeave()
            CoachAct.LESSON_WATCH -> watchFor()
            CoachAct.PLAN_SHOW -> showPlan()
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
                coach = s.coach?.takeIf { it.sticky && mover != s.playerSide },
                overlay = CoachOverlay(),
                hintFrom = null,
                hintMove = null,
                hintRevealed = false,
            )
        }
        checkBoardEnd()
        persist()
    }

    private fun requestBotMove() {
        botJob?.cancel()
        _state.update { it.copy(thinking = true) }
        botJob = viewModelScope.launch {
            val before = _state.value.game
            val started = env.elapsedMs()
            val fromMemory = bookMove(before)
            if (fromMemory != null) {
                val think = BotPolicy.thinkTimeMs(before.position, emptyList(), before.lastMove, random, _state.value.clock?.of(before.sideToMove))
                delay((maxOf(started + think, readUntil) - env.elapsedMs()).coerceAtLeast(0))
                if (_state.value.outcome != null || _state.value.game !== before) return@launch
                _state.update { it.copy(thinking = false) }
                applyMove(fromMemory)
                if (_state.value.outcome == null) onPlayersTurn()
                return@launch
            }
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
            delay((maxOf(started + think, readUntil) - env.elapsedMs()).coerceAtLeast(0))
            if (_state.value.outcome != null || _state.value.game !== before) return@launch
            _state.update { it.copy(thinking = false) }
            applyMove(choice.move)
            riskyHold?.let { risky ->
                riskyHold = null
                val cost = CoachCopy.thatCostYou(opponent.firstName, position, choice.move, risky, _state.value.playerSide)
                if (cost != null) logMore("${opponent.firstName} punished it with ${San.of(position, choice.move)}.", San.of(position, choice.move))
                if (cost != null && _state.value.outcome == null) {
                    val heldFrom = before.undo(1).position
                    val explained = explainable(cost, AiFacts.held(heldFrom, risky, _state.value.coachLevel, playedAnyway = choice.move))
                    _state.update { it.copy(coach = explained) }
                }
            }
            if (_state.value.outcome == null) onPlayersTurn()
        }
    }

    /** The opponent's move without thinking: the lesson's line while one is played, else its own openings. */
    private fun bookMove(game: Game): Move? {
        _state.value.opening?.let { run -> return run.lesson.nextReply(game, run.finished)?.move }
        return if (game.startPosition == Position.START) BotBook.choose(game.position, opponent.id, random) else null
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
        // Coach time is free: the clock stops while a move is held, the player thinks it through or learns an opening.
        val running = if (s.game.plyCount >= 2 && !s.coachBusy && s.opening == null) s.game.sideToMove else null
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
        val forPlayer = when (result) {
            GameResult.DRAW -> Outcome.DRAW
            GameResult.winner(_state.value.playerSide) -> Outcome.WIN
            else -> Outcome.LOSS
        }
        _state.update {
            it.copy(
                outcome = MatchOutcome(result, termination, forPlayer),
                thinking = false, coach = null, hintFrom = null, hintMove = null,
                checking = null, held = null, think = null, overlay = CoachOverlay(),
                clock = it.clock?.copy(running = null),
            )
        }
        persist()
        reflect(result, termination, forPlayer)
        findingJob?.cancel()
        findingJob = viewModelScope.launch { memory.finding(gameId).collect { f -> _state.update { it.copy(finding = f) } } }
        viewModelScope.launch {
            delay(OVER_DELAY_MS)
            _state.update { it.copy(phase = MatchPhase.OVER) }
        }
    }

    // ---- The AI coach -------------------------------------------------------------------------------------------------

    /** Adds "Explain more" to [panel] when this build has an AI coach. */
    private fun explainable(panel: CoachPanel, request: ExplainRequest): CoachPanel {
        if (!ai.available) return panel
        val p = panel.copy(actions = panel.actions + CoachButton(CoachAct.EXPLAIN, "Explain more", quiet = true))
        explainable = p to request
        return p
    }

    private fun explainMore() {
        val (panel, request) = explainable ?: return
        if (_state.value.coach != panel) return
        val busy = panel.copy(aiBusy = true, actions = panel.actions.filter { it.act != CoachAct.EXPLAIN })
        _state.update { it.copy(coach = busy) }
        aiJob?.cancel()
        aiJob = viewModelScope.launch {
            val answer = ai.explain(request)
            if (_state.value.coach != busy) return@launch
            when (answer) {
                is AppResult.Ok -> _state.update { it.copy(coach = busy.copy(aiBusy = false, aiText = answer.value)) }
                is AppResult.Err -> {
                    _state.update { it.copy(coach = panel) } // offer it again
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
        val plies = when {
            s.thinking -> 1
            s.game.sideToMove == s.playerSide -> 2
            else -> 1
        }.coerceAtMost(s.game.plyCount)
        val ended = handover
        handover = null
        readUntil = 0
        _state.update {
            it.copy(
                game = it.game.undo(plies),
                // Taking back the lesson's last move takes the lesson back up.
                opening = it.opening ?: ended?.let { (lesson, slips) -> LessonRun(lesson, emptySet(), slips = slips) },
                sans = it.sans.dropLast(plies),
                thinking = false,
                coach = null, overlay = CoachOverlay(), hintFrom = null, hintMove = null, hintRevealed = false,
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
        if (s.opening != null && s.isPlayersTurn) {
            lessonHelp()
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
            _state.update {
                it.copy(
                    coach = CoachPanel(
                        "Hint", text,
                        listOf(CoachButton(CoachAct.REVEAL, "Show the move", primary = true), CoachButton(CoachAct.DISMISS, "I’ll find it", quiet = true)),
                    ),
                    overlay = CoachOverlay(),
                    hintFrom = best.move.from,
                    hintMove = best.move,
                    hints = it.hints + 1,
                )
            }
            persist()
        }
    }

    fun revealHint() {
        val s = _state.value
        val m = s.hintMove ?: return
        val pos = s.game.position
        val line = prefetched(s.game)?.firstOrNull { it.move == m }
        val why = Reasons.good(pos, m, Voice(s.playerSide), line)
        val san = San.of(pos, m)
        val text = when (why.size) {
            0 -> "**$san** is the engine’s choice. There’s no single reason to point at: it keeps everything in order."
            1 -> "**$san** ${why[0].text}."
            else -> "**$san** ${why[0].text}. It also ${why[1].text}."
        }
        val panel = explainable(CoachPanel("Hint", text), AiFacts.hint(pos, m, s.coachLevel, why.take(3)))
        _state.update { it.copy(coach = panel, hintRevealed = true) }
    }

    fun dismissCoach() {
        val s = _state.value
        if (s.held != null) return // a held move needs a decision, not a dismissal
        if (s.think != null) {
            stopThinking()
            return
        }
        _state.update { it.copy(coach = null, overlay = CoachOverlay(), hintFrom = null, hintMove = null, hintRevealed = false) }
    }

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
        val record = GameRecord(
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
            lesson = s.opening?.lesson?.id,
        )
        viewModelScope.launch { runCatching { games.save(record) } }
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

        /** After turning a lesson down this often it's only offered in the pre-game sheet and the Coach tab. */
        const val MAX_DECLINED = 2
        /** In a lesson, a move losing this much is called a mistake rather than another road. */
        const val LESSON_HOLD_CP = 100
        /** Time to read what a lesson move did before the opponent answers. */
        const val READ_BASE_MS = 1_500L
        const val READ_CHAR_MS = 28L

        /** Between two plans the coach brings up by itself. */
        const val PLAN_SPACING_PLIES = 10
        /** A change this old is no longer news. */
        const val TURN_STALE_PLIES = 12
    }
}
