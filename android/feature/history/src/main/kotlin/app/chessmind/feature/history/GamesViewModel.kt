package app.chessmind.feature.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.chessmind.data.GameRecord
import app.chessmind.data.GameRecord.Outcome
import app.chessmind.data.GameRepository
import app.chessmind.review.ReviewService
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

enum class GamesFilter(val label: String) {
    ALL("All"), WINS("Wins"), LOSSES("Losses"), DRAWS("Draws"), UNFINISHED("Unfinished");

    fun matches(g: GameRecord): Boolean = when (this) {
        ALL -> true
        WINS -> g.outcome == Outcome.WIN
        LOSSES -> g.outcome == Outcome.LOSS
        DRAWS -> g.outcome == Outcome.DRAW
        UNFINISHED -> !g.isFinished
    }
}

data class GamesUiState(
    val loaded: Boolean = false,
    val all: List<GameRecord> = emptyList(),
    val filter: GamesFilter = GamesFilter.ALL,
    /** The player's accuracy in each reviewed game, by game id: rows with one open a full review. */
    val accuracy: Map<String, Int> = emptyMap(),
) {
    val shown: List<GameRecord> get() = all.filter(filter::matches)
    /** Versions replayed from an earlier move don't count as results. */
    val finished: List<GameRecord> get() = all.filter { it.isFinished && !it.isBranch }
    val wins: Int get() = finished.count { it.outcome == Outcome.WIN }
    val draws: Int get() = finished.count { it.outcome == Outcome.DRAW }
    val losses: Int get() = finished.count { it.outcome == Outcome.LOSS }

    /** Score as a percentage (a draw counts half), as on the prototype's ring. */
    val scorePercent: Int get() = if (finished.isEmpty()) 0 else ((wins + draws * 0.5) * 100 / finished.size).toInt()
}

@HiltViewModel
class GamesViewModel(
    repository: GameRepository,
    accuracy: Flow<Map<String, Int>> = flowOf(emptyMap()),
) : ViewModel() {
    @Inject constructor(repository: GameRepository, reviews: ReviewService) : this(
        repository,
        reviews.reviewed.map { list -> list.mapNotNull { r -> r.review.accuracy(r.record.side)?.let { r.record.id to it } }.toMap() },
    )

    private val filter = MutableStateFlow(GamesFilter.ALL)

    val state: StateFlow<GamesUiState> = combine(repository.games, filter, accuracy) { games, f, acc -> GamesUiState(true, games, f, acc) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GamesUiState())

    fun select(f: GamesFilter) {
        filter.value = f
    }
}
