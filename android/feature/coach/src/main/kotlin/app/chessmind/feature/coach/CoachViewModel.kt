package app.chessmind.feature.coach

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.chessmind.data.GameRecord
import app.chessmind.chess.Side
import app.chessmind.chess.opening.Lessons
import app.chessmind.data.GameRepository
import app.chessmind.data.LessonProgress
import app.chessmind.data.LessonStore
import app.chessmind.review.DrillStore
import app.chessmind.review.ReviewService
import app.chessmind.review.SavedPosition
import app.chessmind.review.Skill
import app.chessmind.review.SkillMap
import app.chessmind.review.SkillMoment
import app.chessmind.review.SkillScore
import app.chessmind.review.Skills
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
data class SkillRoute(val skill: String)

@Serializable
data object ProgressRoute

/** An opening on the Coach tab, with how much of it the player has been through. */
data class LessonUi(val id: String, val name: String, val white: Boolean, val blurb: String, val done: Int, val total: Int) {
    companion object {
        private val totals by lazy { Lessons.all.associate { it.id to it.lines().size } }

        fun of(progress: Map<String, LessonProgress>): List<LessonUi> = Lessons.all.map { l ->
            LessonUi(l.id, l.name, l.side == Side.WHITE, l.blurb, progress[l.id]?.finished?.size ?: 0, totals.getValue(l.id))
        }
    }
}

data class CoachUiState(
    val loading: Boolean = true,
    /** Finished games long enough to review. */
    val finished: Int = 0,
    val reviewed: Int = 0,
    val analysing: Int = 0,
    val map: SkillMap? = null,
    val drills: List<SavedPosition> = emptyList(),
    /** Blunders per game in groups of games, oldest first. */
    val blunders: List<Double> = emptyList(),
    val lessons: List<LessonUi> = LessonUi.of(emptyMap()),
) {
    /** The coach speaks once it has [Skills.MIN_GAMES] reviewed games. */
    val ready: Boolean get() = map != null && reviewed >= Skills.MIN_GAMES
    val openDrills: Int get() = System.currentTimeMillis().let { now -> drills.count { it.isDue(now) } }
}

/** The Coach tab (prototype `#coachtab`): this week's focus, the skill map, what the coach noticed, progress. */
@HiltViewModel
class CoachViewModel @Inject constructor(
    games: GameRepository,
    private val service: ReviewService,
    drills: DrillStore,
    lessons: LessonStore,
) : ViewModel() {

    val state: StateFlow<CoachUiState> = combine(games.games, service.reviewed, service.analysing, drills.saved, lessons.progress) { all, reviewed, busy, saved, learned ->
        CoachUiState(
            loading = false,
            finished = all.count { it.isFinished && it.moves.size >= ReviewService.MIN_PLIES },
            reviewed = reviewed.size,
            analysing = busy,
            map = if (reviewed.size >= Skills.MIN_GAMES) Skills.map(reviewed) else null,
            drills = saved,
            blunders = app.chessmind.review.ProgressFacts.blundersPerGame(reviewed),
            lessons = LessonUi.of(learned),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CoachUiState())

    init {
        // Older games (from before reviews existed) are reviewed too, newest first, enough to fill the skill map.
        viewModelScope.launch { service.backfill(Skills.TREND) }
    }
}

data class SkillUiState(
    val skill: Skill,
    val score: SkillScore? = null,
    val pattern: String? = null,
    val moments: List<SkillMoment> = emptyList(),
    val drills: Int = 0,
    val games: Int = 0,
)

@HiltViewModel
class SkillViewModel @Inject constructor(savedState: SavedStateHandle, service: ReviewService, drills: DrillStore) : ViewModel() {
    private val skill = Skill.valueOf(checkNotNull(savedState.get<String>("skill")))

    val state: StateFlow<SkillUiState> = combine(service.reviewed, drills.saved) { reviewed, saved ->
        val map = Skills.map(reviewed)
        val score = map.scores.first { it.skill == skill }
        val moments = Skills.moments(reviewed, skill, limit = 6)
        SkillUiState(
            skill = skill,
            score = score,
            pattern = CoachTabCopy.pattern(skill, score, map),
            moments = moments,
            drills = CoachTabCopy.drillCount(skill, saved, moments),
            games = reviewed.size,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SkillUiState(skill))
}

data class OpponentScore(val opponentId: String, val wins: Int, val draws: Int, val losses: Int) {
    val games: Int get() = wins + draws + losses
    /** Points scored, 0–1 (a draw is half). */
    val score: Float get() = if (games == 0) 0f else (wins + draws / 2f) / games
}

data class ProgressUiState(
    val loading: Boolean = true,
    val finished: Int = 0,
    val opponents: List<OpponentScore> = emptyList(),
    val reviewed: Int = 0,
    /** Blunders per game in groups of games, oldest first. */
    val blunders: List<Double> = emptyList(),
    val phases: List<app.chessmind.review.PhaseShare> = emptyList(),
)

@HiltViewModel
class ProgressViewModel @Inject constructor(games: GameRepository, service: ReviewService) : ViewModel() {
    val state: StateFlow<ProgressUiState> = combine(games.games, service.reviewed) { all, reviewed ->
        val finished = all.filter { it.isFinished }
        ProgressUiState(
            loading = false,
            finished = finished.size,
            opponents = CoachTabCopy.opponentScores(finished),
            reviewed = reviewed.size,
            blunders = app.chessmind.review.ProgressFacts.blundersPerGame(reviewed),
            phases = app.chessmind.review.ProgressFacts.phases(reviewed),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProgressUiState())
}

/** Words and numbers for the coach screens, counted from the player's own games. */
object CoachTabCopy {

    /** "Your pattern": the coach's insight for this skill if there is one, else what the counts say. */
    fun pattern(skill: Skill, score: SkillScore, map: SkillMap): String {
        map.insights.firstOrNull { it.skill == skill }?.let { return it.text }
        val n = score.trend.size
        if (n == 0) return "Not enough reviewed games yet. Play a few more and I'll describe what I see."
        val total = score.trend.sum()
        val avg = Skills.fmt(total.toDouble() / n)
        return when {
            total == 0 -> "A strength: no costly ${skill.label.lowercase()} mistakes in your last $n games."
            score.score >= 60 -> "A strength: $avg ${skill.unit} over your last $n games. Keep doing what you're doing."
            else -> "$avg ${skill.unit} over your last $n games. ${skill.goal.replaceFirstChar { it.uppercase() }} is the goal: slow down at the moments shown below."
        }
    }

    /** Positions to think through for [skill]: saved ones not yet solved, or else the skill's moments. */
    fun drillCount(skill: Skill, saved: List<SavedPosition>, moments: List<SkillMoment>, now: Long = System.currentTimeMillis()): Int {
        val open = saved.count { it.skill == skill.name && it.isDue(now) }
        return if (open > 0) open else moments.size
    }

    /** Score against each opponent the player has finished a game with, weakest first. */
    fun opponentScores(finished: List<GameRecord>): List<OpponentScore> =
        finished.groupBy { it.opponentId }.map { (id, gs) ->
            OpponentScore(
                id,
                wins = gs.count { it.outcome == GameRecord.Outcome.WIN },
                draws = gs.count { it.outcome == GameRecord.Outcome.DRAW },
                losses = gs.count { it.outcome == GameRecord.Outcome.LOSS },
            )
        }.sortedWith(compareBy<OpponentScore> { it.score }.thenByDescending { it.games })

    /** "Goal: no loose pieces in 3 of your next 5 games. Two done." */
    fun goal(skill: Skill, clean: Int, goalGames: Int, windowGames: Int): String {
        val done = when {
            clean >= goalGames -> " Done: keep it going."
            clean == 0 -> ""
            else -> " ${words(clean).replaceFirstChar { it.uppercase() }} done."
        }
        return "Goal: ${skill.goal} in $goalGames of your next $windowGames games.$done"
    }

    fun words(n: Int): String = listOf("zero", "one", "two", "three", "four", "five").getOrElse(n) { "$n" }

    /** The reviewed game a moment came from: "vs Marco · move 24". */
    fun caption(m: SkillMoment): String {
        val name = app.chessmind.model.Opponents.byId(m.game.record.opponentId)?.firstName ?: "your opponent"
        return "vs $name · move ${m.moment.ply / 2 + 1}"
    }
}
