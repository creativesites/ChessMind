package app.chessmind.review

import app.chessmind.chess.Position
import app.chessmind.chess.review.Fact
import app.chessmind.chess.review.GameReviewer
import app.chessmind.chess.review.Moment
import app.chessmind.chess.review.MomentKind
import app.chessmind.chess.review.Phase
import app.chessmind.data.GameRecord
import app.chessmind.data.Termination
import kotlin.math.exp
import kotlin.math.roundToInt

/** The eight skills of the skill map (DATA_MODEL.md §1.4 `axes`). */
enum class Skill(val label: String, val description: String, val unit: String, val goal: String) {
    TACTICS("Tactics", "Spotting forks, checks and free pieces, for you and against you.", "missed tactics per game", "no missed tactics"),
    PIECE_SAFETY("Piece safety", "Keeping every piece protected or out of reach. The most common way games are lost between 1000 and 1300.", "loose pieces per game", "no loose pieces"),
    OPENING("Opening", "Developing pieces, fighting for the centre, castling on time.", "opening slips per game", "a clean opening"),
    KING_SAFETY("King safety", "Castling in time and keeping the pawns in front of your king.", "king scares per game", "no king scares"),
    CALCULATION("Calculation", "Seeing two or three moves ahead before you commit.", "miscalculations per game", "no big miscalculations"),
    POSITIONAL("Positional", "Good squares, open files and pawn structure.", "positional slips per game", "no positional slips"),
    ENDGAME("Endgame", "Converting advantages and holding worse positions with few pieces left.", "endgame errors per game", "a clean endgame"),
    TIME_USE("Time use", "Spending time where the position needs it.", "games lost on time", "no games lost on time"),
}

data class SkillScore(
    val skill: Skill,
    /** 0–100, higher is better. */
    val score: Int,
    /** Errors of this kind in each of the last games, oldest first (at most [Skills.TREND]). */
    val trend: List<Int>,
    val games: Int,
)

/** The coach's week: one skill, and a goal of clean games (prototype "This week's focus"). */
data class Focus(val skill: Skill, val goalGames: Int, val windowGames: Int, val clean: Int, val played: Int)

/** Something the coach noticed, with the evidence counted from the player's own games. */
data class Insight(val skill: Skill, val kicker: String, val text: String, val good: Boolean, val fromGames: Int)

data class SkillMap(
    val scores: List<SkillScore>,
    val focus: Focus?,
    val insights: List<Insight>,
    val games: Int,
)

/** A position from the player's games that shows a skill, for the skill page and drills. */
data class SkillMoment(val game: ReviewedGame, val moment: Moment)

/**
 * Skills from reviewed games. Every number is a count of engine-confirmed errors (Review.errors) classified by the
 * board facts behind them; nothing is estimated from ratings.
 */
object Skills {
    /** Games needed before the coach shows a skill map ("Play 3 games and I'll start to see patterns"). */
    const val MIN_GAMES = 3
    const val TREND = 12
    /** A loss this big is a blunder in the "Am I blundering less?" chart. */
    const val BLUNDER_CP = 300

    /** The skill a costly (or good) moment belongs to. Checked in order: the most specific fact wins. */
    fun of(m: Moment): Skill {
        val position = Position.fromFen(m.fen)
        return when {
            m.kind == MomentKind.GOOD_HABIT -> Skill.OPENING
            m.playedFacts.any { it is Fact.AllowsMate } -> Skill.KING_SAFETY
            m.betterFacts.any { it is Fact.Fork || it is Fact.Mates || it is Fact.Check || it is Fact.Captures } -> Skill.TACTICS
            m.playedFacts.any { it is Fact.LosesPiece } -> Skill.PIECE_SAFETY
            GameReviewer.phase(position, m.ply) == Phase.OPENING -> Skill.OPENING
            GameReviewer.phase(position, m.ply) == Phase.ENDGAME -> Skill.ENDGAME
            m.lossCp >= BLUNDER_CP -> Skill.CALCULATION
            else -> Skill.POSITIONAL
        }
    }

    /** Errors per skill in one game. */
    fun errorsIn(g: ReviewedGame): Map<Skill, Int> {
        val counts = g.review.errors.groupingBy(::of).eachCount().toMutableMap()
        if (g.record.termination == Termination.TIMEOUT && g.record.outcome == GameRecord.Outcome.LOSS) counts[Skill.TIME_USE] = 1
        return counts
    }

    /** [games] newest first, as [ReviewService.reviewed] gives them. */
    fun map(games: List<ReviewedGame>): SkillMap {
        val recent = games.take(TREND).reversed() // oldest first
        val perGame = recent.map(::errorsIn)
        val scores = Skill.entries.map { skill ->
            val trend = perGame.map { it[skill] ?: 0 }
            val avg = if (trend.isEmpty()) 0.0 else trend.average()
            SkillScore(skill, score(avg), trend, trend.size)
        }
        return SkillMap(scores, focus(scores, perGame), insights(recent), games.size)
    }

    /** 0 errors a game → 85, 1 → 57, 2 → 38, 3 → 26. Leaves room above 85 for later, harder measures. */
    fun score(errorsPerGame: Double): Int = (85 * exp(-0.4 * errorsPerGame)).roundToInt().coerceIn(5, 95)

    /** The weakest skill (the first in map order on ties); progress is the clean games among the latest five. */
    private fun focus(scores: List<SkillScore>, perGame: List<Map<Skill, Int>>): Focus? {
        if (perGame.size < MIN_GAMES) return null
        val weakest = scores.filter { it.skill != Skill.TIME_USE }.minByOrNull { it.score } ?: return null
        val window = perGame.takeLast(5)
        return Focus(weakest.skill, goalGames = 3, windowGames = 5, clean = window.count { (it[weakest.skill] ?: 0) == 0 }, played = window.size)
    }

    private fun insights(recent: List<ReviewedGame>): List<Insight> {
        if (recent.size < MIN_GAMES) return emptyList()
        val n = recent.size
        val errors = recent.flatMap { g -> g.review.errors }
        return buildList {
            val forks = errors.count { e -> e.betterFacts.any { it is Fact.Fork } }
            if (forks >= 2) add(Insight(Skill.TACTICS, "Tactics · $forks missed forks", "You've missed $forks forks in your last $n games. Look for a piece that can attack two things at once, checks first.", false, n))
            val loose = errors.count { e -> e.playedFacts.any { it is Fact.LosesPiece } }
            val guard = errors.count { e -> e.playedFacts.any { it is Fact.LosesPiece && it.guardMoved } }
            if (guard >= 2) {
                add(Insight(Skill.PIECE_SAFETY, "Piece safety · $guard times", "In $guard moments you moved a piece that was guarding another, and the piece behind it was lost.", false, n))
            } else if (loose >= 2) {
                add(Insight(Skill.PIECE_SAFETY, "Piece safety · $loose loose pieces", "You left a piece unprotected $loose times in your last $n games.", false, n))
            }
            // Blunders: the older half against the newer half.
            if (n >= 4) {
                val per = recent.map { g -> g.review.errors.count { it.lossCp >= BLUNDER_CP } }
                val old = per.take(n / 2).average()
                val new = per.drop(n / 2).average()
                if (new < old - 0.2) add(Insight(Skill.CALCULATION, "Blunders · improving", "Good news: you blunder less. ${fmt(old)} per game before, ${fmt(new)} now.", true, n))
                else if (new > old + 0.2) add(Insight(Skill.CALCULATION, "Blunders · up lately", "Your recent games have more big mistakes: ${fmt(new)} per game, up from ${fmt(old)}.", false, n))
            }
            val opening = errors.count { of(it) == Skill.OPENING }
            if (opening >= 2) add(Insight(Skill.OPENING, "Opening · $opening slips", "$opening of your costly moves came in the first 10 moves. Develop knights and bishops before moving a piece twice.", false, n))
        }.take(3)
    }

    /** Positions from the player's games for [skill]: its errors, newest game first. */
    fun moments(games: List<ReviewedGame>, skill: Skill, limit: Int = 3): List<SkillMoment> =
        games.asSequence().flatMap { g -> g.review.errors.filter { of(it) == skill }.map { SkillMoment(g, it) } }.take(limit).toList()

    fun fmt(v: Double): String = if (v == 0.0) "0" else String.format(java.util.Locale.US, "%.1f", v)
}

/** "Where are my games decided?": how the player's costly moves split across the phases. */
data class PhaseShare(val phase: Phase, val errors: Int, val share: Float)

object ProgressFacts {
    fun phases(games: List<ReviewedGame>): List<PhaseShare> {
        val errors = games.flatMap { g -> g.review.errors.map { GameReviewer.phase(Position.fromFen(it.fen), it.ply) } }
        val total = errors.size.coerceAtLeast(1)
        return Phase.entries.map { p -> errors.count { it == p }.let { PhaseShare(p, it, it.toFloat() / total) } }
    }

    /** Blunders per game for each of the last [buckets] groups of games, oldest first. */
    fun blundersPerGame(games: List<ReviewedGame>, buckets: Int = 8): List<Double> {
        val chron = games.reversed().map { g -> g.review.errors.count { it.lossCp >= Skills.BLUNDER_CP } }
        if (chron.isEmpty()) return emptyList()
        val size = ((chron.size + buckets - 1) / buckets).coerceAtLeast(1)
        return chron.chunked(size).map { it.average() }
    }
}
