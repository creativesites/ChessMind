package app.chessmind.feature.coach

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.chessmind.board.BoardCallout
import app.chessmind.board.MarkKind
import app.chessmind.chess.Move
import app.chessmind.chess.PieceType
import app.chessmind.chess.Position
import app.chessmind.chess.San
import app.chessmind.chess.Side
import app.chessmind.chess.Squares
import app.chessmind.chess.bot.SearchLimits
import app.chessmind.datastore.UserPreferencesRepository
import app.chessmind.engine.EngineGateway
import app.chessmind.model.BoardStyle
import app.chessmind.model.Opponents
import app.chessmind.model.UserPreferences
import app.chessmind.review.DrillStore
import app.chessmind.review.ReviewService
import app.chessmind.review.SavedPosition
import app.chessmind.review.Skill
import app.chessmind.review.Skills
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

/** "Think it through" on positions from the player's games; [skill] narrows them to one skill. */
@Serializable
data class ThinkRoute(val skill: String? = null)

enum class DrillStep(val label: String) { SCAN("Scan"), CANDIDATES("Candidates"), CHECK("Check"), COMMIT("Commit") }

/** A candidate after the engine looked at it: [ok] if it keeps the position, else the reply that hurts. */
data class CandidateCheck(val move: Move, val san: String, val ok: Boolean, val replySan: String?, val reply: Move?, val loses: PieceType?)

data class ThinkUiState(
    val loading: Boolean = true,
    val queue: List<SavedPosition> = emptyList(),
    val index: Int = 0,
    val step: DrillStep = DrillStep.SCAN,
    val position: Position? = null,
    /** Own pieces that are loose right now: the Scan step asks the player to find them. */
    val loose: Set<Int> = emptySet(),
    val found: Set<Int> = emptySet(),
    val wrongTaps: Int = 0,
    val callout: BoardCallout? = null,
    val text: String = "",
    val candidates: List<Move> = emptyList(),
    val checking: Boolean = false,
    val checks: List<CandidateCheck> = emptyList(),
    val best: Move? = null,
    val bestSan: String? = null,
    /** The move played in Commit. */
    val committed: Move? = null,
    val prefs: UserPreferences = UserPreferences(),
    val message: String? = null,
) {
    val current: SavedPosition? get() = queue.getOrNull(index)
    val player: Side get() = if (current?.playerSide == "b") Side.BLACK else Side.WHITE
    val scanDone: Boolean get() = loose.isEmpty() || found.containsAll(loose)
    val pick: Move? get() = checks.firstOrNull { it.ok }?.move ?: best
    val context: String get() {
        val c = current ?: return ""
        val name = Opponents.byId(c.opponentId)?.firstName ?: "your opponent"
        return "From your game vs $name · move ${c.ply / 2 + 1} · ${if (player == Side.WHITE) "White" else "Black"} to play"
    }
}

@HiltViewModel
class ThinkViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val drills: DrillStore,
    private val reviews: ReviewService,
    private val engine: EngineGateway,
    private val prefsRepo: UserPreferencesRepository,
) : ViewModel() {
    private val skill = savedState.get<String>("skill")?.let { runCatching { Skill.valueOf(it) }.getOrNull() }
    private val local = MutableStateFlow(ThinkUiState())
    val state: StateFlow<ThinkUiState> = local.asStateFlow()
    private var checkJob: Job? = null

    init {
        viewModelScope.launch {
            val saved = drills.saved.first()
            val reviewed = reviews.reviewed.first()
            val queue = ThinkQueue.build(skill, saved, reviewed)
            local.update { it.copy(loading = false, queue = queue, prefs = prefsRepo.preferences.first()) }
            open(0)
        }
        viewModelScope.launch { prefsRepo.preferences.collect { p -> local.update { it.copy(prefs = p) } } }
    }

    private fun open(index: Int) {
        val s = local.value
        val drill = s.queue.getOrNull(index) ?: return
        val position = Position.fromFen(drill.fen)
        val loose = ThinkQueue.loose(position, position.sideToMove)
        val opp = Opponents.byId(drill.opponentId)?.firstName ?: "Your opponent"
        val text = if (loose.isNotEmpty()) {
            "Before you choose a move: is one of your pieces loose, attacked and not defended? Tap it."
        } else {
            "Nothing of yours is hanging. Tap any piece to count who attacks and defends it, then look at $opp’s checks, captures and threats."
        }
        checkJob?.cancel()
        local.update {
            it.copy(
                index = index, step = DrillStep.SCAN, position = position, loose = loose, found = emptySet(), wrongTaps = 0,
                callout = null, text = text, candidates = emptyList(), checking = false, checks = emptyList(), best = null,
                bestSan = null, committed = null,
            )
        }
    }

    /** Scan: tapping a piece shows who attacks and defends it; finding the loose piece moves the scan on. */
    fun tap(square: Int) {
        val s = local.value
        if (s.step != DrillStep.SCAN) return
        val position = s.position ?: return
        val piece = position.pieceAt(square) ?: return
        val me = position.sideToMove
        val attackers = position.attackers(square, piece.side.opposite).size
        val defenders = position.attackers(square, piece.side).size
        val callout = BoardCallout(
            square,
            listOf("$attackers attack" to MarkKind.Threat, " · " to MarkKind.Selected, "$defenders defend${if (defenders == 1) "s" else ""}" to MarkKind.Support),
        )
        val name = piece.type.name.lowercase()
        when {
            piece.side == me && square in s.loose -> local.update {
                val found = it.found + square
                it.copy(
                    found = found, callout = callout,
                    text = "Yes. Your $name on ${Squares.name(square)} is attacked and nothing defends it enough. That’s a loose piece." +
                        if (found.containsAll(it.loose)) "" else " There’s another one.",
                )
            }
            piece.side == me -> local.update { it.copy(callout = callout, wrongTaps = it.wrongTaps + 1) }
            else -> local.update { it.copy(callout = callout) }
        }
    }

    /** "Show me" in the scan: marks the loose pieces. */
    fun reveal() = local.update { s ->
        val names = s.loose.mapNotNull { sq -> s.position?.pieceAt(sq)?.let { "${it.type.name.lowercase()} on ${Squares.name(sq)}" } }
        s.copy(found = s.loose, callout = null, text = "Your ${names.joinToString(" and ")} ${if (names.size == 1) "is" else "are"} loose: attacked and not defended enough.")
    }

    fun toCandidates() = local.update {
        it.copy(step = DrillStep.CANDIDATES, callout = null, text = "Now pick up to two moves you’re considering. Move a piece to choose; nothing is played yet.")
    }

    /** A move made on the board in the Candidates step is a candidate, not a move (at most two). */
    fun candidate(move: Move) {
        if (local.value.step != DrillStep.CANDIDATES) return
        local.update { s ->
            val list = (s.candidates - move).let { if (it.size >= 2) it.drop(1) else it } + move
            s.copy(candidates = list)
        }
    }

    fun removeCandidate(move: Move) = local.update { it.copy(candidates = it.candidates - move) }

    /** Check: the engine looks at each candidate and the best reply to it. */
    fun check() {
        val s = local.value
        val position = s.position ?: return
        if (s.candidates.isEmpty() || s.checking) return
        local.update { it.copy(step = DrillStep.CHECK, checking = true, text = "Checking what the opponent can answer…") }
        checkJob = viewModelScope.launch {
            try {
                val bestLine = engine.analyse(position, LIMITS).candidates.firstOrNull()
                val bestCp = bestLine?.score?.centipawns ?: 0
                val checks = s.candidates.map { c ->
                    val after = position.play(c)
                    val reply = if (after.legalMoves().isEmpty()) null else engine.analyse(after, LIMITS).candidates.firstOrNull()
                    val cp = reply?.score?.centipawns?.let { -it } ?: if (after.isInCheck() && after.legalMoves().isEmpty()) MATE else 0
                    val ok = bestCp - cp < OK_CP
                    val replyMove = reply?.move
                    CandidateCheck(
                        move = c,
                        san = San.of(position, c),
                        ok = ok,
                        reply = replyMove.takeIf { !ok },
                        replySan = replyMove?.takeIf { !ok }?.let { San.of(after, it) },
                        loses = replyMove?.takeIf { !ok }?.let { after.pieceAt(it.to)?.type },
                    )
                }
                val best = bestLine?.move
                val okRow = checks.firstOrNull { it.ok }
                val text = when {
                    okRow != null && checks.size > 1 && checks.any { !it.ok } -> "${okRow.san} holds up. The other candidate runs into a reply you can see on the board."
                    okRow != null && checks.size > 1 -> "Both hold up. Nothing is left loose."
                    okRow != null -> "${okRow.san} holds up. Nothing is left loose."
                    best != null -> "${if (checks.size > 1) "Both run" else "It runs"} into a reply. One move keeps everything safe: ${San.of(position, best)}."
                    else -> "Neither move changes much here."
                }
                local.update { it.copy(checking = false, checks = checks, best = best, bestSan = best?.let { b -> San.of(position, b) }, text = text) }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                local.update { it.copy(checking = false, step = DrillStep.CANDIDATES, text = "The engine couldn’t check that just now. Try again.") }
            }
        }
    }

    /** Commit: plays the move that holds up (or the safe one) and records the attempt. */
    fun commit() {
        val s = local.value
        val move = s.pick ?: return
        val drill = s.current ?: return
        local.update {
            it.copy(
                step = DrillStep.COMMIT, committed = move,
                text = "Habit check: you scanned for loose pieces, compared candidates and checked the reply before moving. That routine is what stops loose pieces.",
            )
        }
        viewModelScope.launch {
            val solved = s.checks.any { it.ok }
            val updated = drill.copy(attempts = drill.attempts + 1, solvedAt = if (solved) System.currentTimeMillis() else drill.solvedAt)
            if (drills.saved.first().any { it.id == drill.id }) drills.update(updated) else drills.save(updated)
        }
    }

    fun again() = open(local.value.index)

    fun next() {
        val s = local.value
        if (s.index + 1 < s.queue.size) open(s.index + 1)
    }

    fun toggleBoardStyle() {
        val next = if (local.value.prefs.boardStyle == BoardStyle.THREE_D) BoardStyle.TWO_D else BoardStyle.THREE_D
        viewModelScope.launch { prefsRepo.update { it.copy(boardStyle = next) } }
    }

    fun say(text: String) = local.update { it.copy(message = text) }
    fun messageShown() = local.update { it.copy(message = null) }

    companion object {
        val LIMITS = SearchLimits(multiPv = 1, depth = 14, movetimeMs = 250)
        /** A candidate within a pawn of the best move holds up. */
        const val OK_CP = 100
        private const val MATE = 100_000
    }
}

/** Which positions to think through, and what counts as loose. */
object ThinkQueue {
    const val SIZE = 4

    fun build(skill: Skill?, saved: List<SavedPosition>, reviewed: List<app.chessmind.review.ReviewedGame>): List<SavedPosition> {
        val pool = if (skill == null) saved else saved.filter { it.skill == skill.name }
        val open = pool.filter { it.solvedAt == null }
        if (open.isNotEmpty()) return open.take(SIZE)
        val target = skill ?: if (reviewed.size >= Skills.MIN_GAMES) Skills.map(reviewed).focus?.skill else null
        val fromGames = target?.let { s ->
            Skills.moments(reviewed, s, SIZE).map { m ->
                SavedPosition(
                    id = "${m.game.record.id}-${m.moment.ply}",
                    gameId = m.game.record.id,
                    ply = m.moment.ply,
                    fen = m.moment.fen,
                    playerSide = m.game.record.playerSide,
                    opponentId = m.game.record.opponentId,
                    played = m.moment.played.uci(),
                    better = m.moment.better?.uci(),
                    skill = s.name,
                    createdAt = 0,
                )
            }
        }.orEmpty()
        return fromGames.ifEmpty { pool.take(SIZE) }
    }

    /** [side]'s pieces (not the king) that are attacked and either undefended or attacked by something cheaper. */
    fun loose(position: Position, side: Side): Set<Int> = position.pieces()
        .filter { (sq, p) -> p.side == side && p.type != PieceType.KING }
        .filter { (sq, p) ->
            val attackers = position.attackers(sq, side.opposite)
            if (attackers.isEmpty()) return@filter false
            val defenders = position.attackers(sq, side)
            val cheapest = attackers.mapNotNull { position.pieceAt(it)?.type?.value }.minOrNull() ?: return@filter false
            defenders.isEmpty() || cheapest < p.type.value
        }
        .keys
}
