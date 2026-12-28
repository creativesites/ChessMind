package app.chessmind.review

import app.chessmind.chess.Side
import app.chessmind.chess.review.MoveQuality
import app.chessmind.chess.review.MoveTag
import app.chessmind.chess.review.Phase

/**
 * What one game teaches (spec §F): every line is counted from this game's notes and the player's earlier reviews.
 * The skill behind the weakness is the same one the skill map counts, so the report and the coaching profile agree.
 */
data class LearningReport(
    /** Up to two things the player did well, each with its evidence. */
    val didWell: List<String>,
    /** The skill behind most of this game's costly moves, if there were any. */
    val weakness: Skill?,
    val weaknessCount: Int,
    /** The first move (ply) where the weakness showed. */
    val weaknessPly: Int?,
    /** The thinking habit behind the weakness. */
    val thinkingError: String?,
    /** The weakness in earlier games too ("Piece safety cost you in 3 of your last 5 games"). */
    val pattern: String?,
    val practise: String,
    val nextGameFocus: String,
)

object LearningReports {
    private const val PATTERN_WINDOW = 5

    /** [history]: the player's other reviewed games, newest first (this game left out). */
    fun of(game: ReviewedGame, history: List<ReviewedGame>): LearningReport {
        val review = game.review
        val me = game.record.side
        val mine = review.notes.filter { it.mover == me }
        val didWell = buildList {
            val great = mine.filter { it.quality == MoveQuality.GREAT }
            if (great.isNotEmpty()) {
                add(if (great.size == 1) "You found the only good move on move ${great[0].ply / 2 + 1}." else "You found ${great.size} only moves, the first on move ${great[0].ply / 2 + 1}.")
            }
            val punished = mine.count { MoveTag.PUNISHED in it.tags }
            if (punished > 0) add(if (punished == 1) "When your opponent slipped, you made them pay." else "You punished $punished of your opponent's mistakes.")
            val book = mine.count { it.quality == MoveQuality.BOOK }
            val name = review.opening.opening?.family
            if (book >= 3 && name != null) add("You played $book moves of $name theory.")
            Phase.entries.mapNotNull { p -> review.accuracy(me, p)?.let { p to it } }
                .filter { (p, a) -> a >= 80 && mine.count { it.phase == p } >= 4 }
                .maxByOrNull { it.second }
                ?.let { (p, a) -> add("Your ${p.name.lowercase()} was accurate: $a%.") }
            if (mine.size >= 10 && mine.none { it.quality >= MoveQuality.MISTAKE }) add("No mistakes or blunders in ${mine.size} moves.")
        }.take(2)

        val errors = review.errors
        val bySkill = errors.groupBy(Skills::of)
        // Most costly moves; on a tie, the skill first in map order.
        val weakest = bySkill.entries.maxWithOrNull(compareBy({ it.value.size }, { -it.key.ordinal }))
        val weakness = weakest?.key
        val pattern = weakness?.let { skill ->
            val recent = history.take(PATTERN_WINDOW)
            val hits = recent.count { g -> g.review.errors.any { Skills.of(it) == skill } }
            if (recent.size >= 2 && hits >= 2) "${skill.label} cost you in $hits of your last ${recent.size} games as well." else null
        }
        return LearningReport(
            didWell = didWell.ifEmpty { listOfNotNull(review.accuracy(me)?.let { "You kept $it% accuracy over ${mine.size} moves." }) },
            weakness = weakness,
            weaknessCount = weakest?.value?.size ?: 0,
            weaknessPly = weakest?.value?.minOfOrNull { it.ply },
            thinkingError = weakness?.let(::thinkingError),
            pattern = pattern,
            practise = weakness?.let { "Retry the move where it went wrong, then the ${it.label.lowercase()} positions in Think it through." }
                ?: "Go through the game's key moments and retry the critical ones.",
            nextGameFocus = focus(weakness),
        )
    }

    fun thinkingError(skill: Skill): String = when (skill) {
        Skill.TACTICS -> "Playing before looking at the forcing moves, yours and your opponent's: checks, captures and threats."
        Skill.PIECE_SAFETY -> "Moving a piece without asking what it was guarding, or what the opponent can take afterwards."
        Skill.OPENING -> "Spending opening moves on something other than development, the centre and castling."
        Skill.KING_SAFETY -> "Not asking what your opponent threatens against your king before you play."
        Skill.CALCULATION -> "Committing to a move before seeing your opponent's best reply."
        Skill.POSITIONAL -> "Drifting without a plan: pieces on poor squares, pawn moves that leave weaknesses."
        Skill.ENDGAME -> "Playing the endgame on autopilot: the king stays passive and pawns aren't counted."
        Skill.TIME_USE -> "Spending too long early, then rushing the moves that mattered."
    }

    internal fun focus(skill: Skill?): String = when (skill) {
        null -> "Keep the same routine: before each move, look at your opponent's threats, then your forcing moves."
        Skill.TACTICS -> "Next game: before every quiet move, list your checks and captures first."
        Skill.PIECE_SAFETY -> "Next game: before you let go of a piece, count who attacks and who defends its new square."
        Skill.OPENING -> "Next game: get both knights and a bishop out and castle before move 10."
        Skill.KING_SAFETY -> "Next game: castle early and ask \"what does my opponent threaten?\" every move."
        Skill.CALCULATION -> "Next game: for every capture or check, find your opponent's best answer before you play it."
        Skill.POSITIONAL -> "Next game: find your worst-placed piece and improve it when nothing is happening."
        Skill.ENDGAME -> "Next game: in the endgame, bring your king to the centre first."
        Skill.TIME_USE -> "Next game: move quickly in the opening and save your time for the critical moments."
    }

    /** Whose move [ply] was, for "Move 18 of 42 · Black's move". */
    fun sideName(side: Side) = if (side == Side.WHITE) "White" else "Black"
}
