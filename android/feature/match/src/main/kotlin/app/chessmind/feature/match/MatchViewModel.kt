package app.chessmind.feature.match

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.chessmind.auth.AuthRepository
import app.chessmind.chess.Game
import app.chessmind.chess.GameResult
import app.chessmind.chess.GameStatus
import app.chessmind.chess.Move
import app.chessmind.chess.San
import app.chessmind.chess.Side
import app.chessmind.chess.Squares
import app.chessmind.chess.bot.BotConfig
import app.chessmind.chess.bot.BotPolicy
import app.chessmind.chess.bot.SearchLimits
import app.chessmind.data.GameRecord
import app.chessmind.data.GameRecord.Outcome
import app.chessmind.data.GameRepository
import app.chessmind.data.Termination
import app.chessmind.datastore.UserPreferencesRepository
import app.chessmind.engine.EngineAnalysis
import app.chessmind.engine.EngineGateway
import app.chessmind.engine.EngineUnavailableException
import app.chessmind.model.CoachLevel
import app.chessmind.model.Opponent
import app.chessmind.model.Opponents
import app.chessmind.model.RatingSeed
import app.chessmind.model.SideChoice
import app.chessmind.model.TimeControl
import app.chessmind.model.UserPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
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

/** The coach panel (prototype `.coach`): a staged hint, never the answer first. */
data class CoachPanel(val kicker: String, val text: String, val canReveal: Boolean)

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
    val hintFrom: Int? = null,
    val hintMove: Move? = null,
    val hints: Int = 0,
    val takebacks: Int = 0,
    val engineProblem: String? = null,
    val message: Message? = null,
    val prefs: UserPreferences = UserPreferences(),
) {
    val isPlayersTurn: Boolean get() = phase == MatchPhase.PLAYING && game.sideToMove == playerSide && !thinking && outcome == null
    val canTakeBack: Boolean get() = phase == MatchPhase.PLAYING && outcome == null && game.moves.any() &&
        (thinking || game.plyCount >= 2 || (playerSide == Side.WHITE && game.plyCount >= 1))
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
    private var clockJob: Job? = null
    private var lastTick = 0L
    private var lastDrawOfferPly = -100
    private var messageId = 0L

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
            prefs = prefs,
        )
        if (saved == null) delay(VERSUS_MS)
        runCatching { engine.newGame() }
        _state.update { it.copy(phase = MatchPhase.PLAYING) }
        persist()
        startClock()
        if (_state.value.game.sideToMove != side) requestBotMove()
    }

    fun rematch() {
        stopJobs()
        lastDrawOfferPly = -100
        viewModelScope.launch { start(resume = null) }
    }

    override fun onCleared() {
        stopJobs()
    }

    private fun stopJobs() {
        botJob?.cancel()
        hintJob?.cancel()
        clockJob?.cancel()
    }

    // ---- Moves ------------------------------------------------------------------------------------------------------

    fun onPlayerMove(move: Move) {
        val s = _state.value
        if (!s.isPlayersTurn || move !in s.game.position.legalMoves()) return
        hintJob?.cancel()
        applyMove(move)
        if (_state.value.outcome == null) requestBotMove()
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
                coach = null,
                hintFrom = null,
                hintMove = null,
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
            applyMove(choice.move)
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
        val running = if (s.game.plyCount >= 2) s.game.sideToMove else null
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
                clock = it.clock?.copy(running = null),
            )
        }
        persist()
        viewModelScope.launch {
            delay(OVER_DELAY_MS)
            _state.update { it.copy(phase = MatchPhase.OVER) }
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

    fun takeBack() {
        val s = _state.value
        if (!s.canTakeBack) {
            say(if (s.game.moves.isEmpty()) "Nothing to take back yet." else "Wait for your opponent.")
            return
        }
        botJob?.cancel()
        hintJob?.cancel()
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
                coach = null, hintFrom = null, hintMove = null,
                takebacks = it.takebacks + 1,
            )
        }
        lastTick = env.elapsedMs()
        persist()
        say("Position restored.")
        if (_state.value.game.sideToMove != s.playerSide) requestBotMove()
    }

    /** First a nudge toward the piece; the move itself only if the player asks (prototype `hint()`). */
    fun hint() {
        val s = _state.value
        if (!s.isPlayersTurn || s.hintFrom != null) return
        hintJob = viewModelScope.launch {
            val analysis: EngineAnalysis = try {
                engine.analyse(s.game, QUICK)
            } catch (_: EngineUnavailableException) {
                say("Hints need the engine, which isn’t available right now.")
                return@launch
            }
            val best = analysis.best ?: return@launch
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
                    coach = CoachPanel("Hint", text, canReveal = true),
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
        val after = pos.play(m)
        val captured = pos.capturedPiece(m)
        val why = when {
            after.legalMoves().isEmpty() && after.isInCheck() -> "It’s checkmate."
            captured != null -> "It takes the ${captured.type.name.lowercase()}."
            after.isInCheck() -> "It gives check."
            m.promotion != null -> "It promotes."
            else -> "It improves your position."
        }
        _state.update { it.copy(coach = CoachPanel("Hint", "${San.of(pos, m)}. $why", canReveal = false)) }
    }

    fun dismissCoach() {
        _state.update { it.copy(coach = null, hintFrom = null, hintMove = null) }
    }

    fun flip() = _state.update { it.copy(orientation = it.orientation.opposite) }

    fun consumeMessage(id: Long) = _state.update { if (it.message?.id == id) it.copy(message = null) else it }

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
            botVersion = bot.version,
        )
        viewModelScope.launch { runCatching { games.save(record) } }
    }

    internal companion object {
        const val VERSUS_MS = 1_900L
        const val TICK_MS = 100L
        const val OVER_DELAY_MS = 900L
        val QUICK = SearchLimits(multiPv = 1, depth = 12, movetimeMs = 400)
    }
}
