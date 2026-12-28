package app.chessmind.review

import app.chessmind.chess.Position
import app.chessmind.chess.San
import app.chessmind.chess.explain.Reasons
import app.chessmind.chess.explain.Voice
import app.chessmind.data.CoachMemory
import app.chessmind.data.GameFocus
import app.chessmind.data.GameRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** What the reviews say to the coach at the board. */
class ReviewMemory(private val service: ReviewService, private val games: GameRepository) : CoachMemory {

    override suspend fun focus(): GameFocus? {
        val skill = Skills.map(service.reviewed.first()).focus?.skill ?: return null
        return GameFocus(
            label = skill.label,
            reminder = LearningReports.focus(skill).removePrefix("Next game: ").replaceFirstChar { it.uppercase() },
            watchful = skill == Skill.PIECE_SAFETY || skill == Skill.TACTICS || skill == Skill.CALCULATION,
        )
    }

    override fun finding(gameId: String): Flow<String?> = service.status(gameId).map { s ->
        val ready = s as? ReviewStatus.Ready ?: return@map null
        val record = games.get(gameId) ?: return@map null
        finding(ReviewedGame(record, ready.review))
    }

    companion object {
        /** The costliest move, why it was one, and what to do differently next game. */
        fun finding(game: ReviewedGame): String {
            val review = game.review
            val report = LearningReports.of(game, emptyList())
            val worst = review.errors.maxByOrNull { it.lossCp }
                ?: return listOfNotNull(report.didWell.firstOrNull(), report.nextGameFocus).joinToString(" ")
            val note = review.notes[worst.ply]
            val position = Position.fromFen(worst.fen)
            val why = Reasons.bad(position, note.played, note.lines, note.replies, Voice(game.record.side)).firstOrNull()
            val move = "Move ${worst.ply / 2 + 1}, ${San.of(position, note.played)}, decided the most: "
            val what = why?.let { "it ${it.text}." } ?: "it gave away more than any other move."
            val skill = Skills.of(worst)
            return "$move$what ${LearningReports.focus(skill)}"
        }
    }
}
