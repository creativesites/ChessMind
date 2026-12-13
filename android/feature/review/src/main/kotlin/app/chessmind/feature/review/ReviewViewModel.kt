package app.chessmind.feature.review

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.chessmind.ai.AiCoach
import app.chessmind.ai.ExplainRequest
import app.chessmind.chess.review.Moment
import app.chessmind.chess.review.MomentKind
import app.chessmind.chess.review.Review
import app.chessmind.common.AppResult
import app.chessmind.data.GameRecord
import app.chessmind.data.GameRepository
import app.chessmind.datastore.UserPreferencesRepository
import app.chessmind.model.BoardStyle
import app.chessmind.model.Opponent
import app.chessmind.model.Opponents
import app.chessmind.model.UserPreferences
import app.chessmind.review.DrillStore
import app.chessmind.review.ReviewService
import app.chessmind.review.ReviewStatus
import app.chessmind.review.SavedPosition
import app.chessmind.review.Skills
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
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
) {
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
    games: GameRepository,
    private val service: ReviewService,
    private val drills: DrillStore,
    private val prefs: UserPreferencesRepository,
    private val ai: AiCoach,
) : ViewModel() {
    private val gameId = checkNotNull(savedState.get<String>("gameId"))
    private val local = MutableStateFlow(ReviewUiState())
    private var explainJob: Job? = null
    private var replayed: Pair<GameRecord, app.chessmind.chess.Game?>? = null

    private fun replay(record: GameRecord): app.chessmind.chess.Game? {
        replayed?.let { (r, g) -> if (r == record) return g }
        return runCatching { record.toGame() }.getOrNull().also { replayed = record to it }
    }

    val state: StateFlow<ReviewUiState> = combine(
        games.games.map { all -> all.firstOrNull { it.id == gameId } },
        service.status(gameId),
        this.prefs.preferences,
        drills.saved.map { s -> s.filter { it.gameId == gameId }.map { it.ply }.toSet() },
        local,
    ) { record, status, p, saved, l ->
        l.copy(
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
        local.update { it.copy(moment = i, showBetter = true, explanation = Explanation(), browse = null) }
    }

    /** Shows move [ply] in the every-move analysis. */
    fun browse(ply: Int) {
        val count = state.value.notes.size
        if (count == 0) return
        explainJob?.cancel()
        local.update { it.copy(browse = ply.coerceIn(0, count - 1), explanation = Explanation()) }
    }

    /** One move forward or back; from the moments view it starts at the current moment. */
    fun step(delta: Int) {
        val s = state.value
        val from = s.browse ?: s.current?.ply ?: (if (delta > 0) -1 else s.notes.size)
        browse(from + delta)
    }

    fun exitBrowse() = local.update { it.copy(browse = null) }

    fun next() = select(state.value.moment + 1)

    fun showBetter(better: Boolean) = local.update { it.copy(showBetter = better, explanation = it.explanation.copy(open = false)) }

    fun retry() = service.request(gameId)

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
