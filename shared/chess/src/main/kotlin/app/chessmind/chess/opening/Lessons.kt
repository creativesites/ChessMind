package app.chessmind.chess.opening

import app.chessmind.chess.Game
import app.chessmind.chess.Side

/** The openings ChessMind teaches. Lines are checked with Stockfish in `LessonsTest`; the words haven't had a strong player's review yet. */
object Lessons {
    val all: List<OpeningLesson> by lazy { listOf(italian, london, queensGambit, openGame, caroKann, queensGambitDeclined) }

    fun byId(id: String?): OpeningLesson? = all.firstOrNull { it.id == id }

    /** The lesson [game] has turned into, if it is [player]'s turn in one. */
    fun recognise(game: Game, player: Side): OpeningLesson? =
        if (game.sideToMove != player || game.plyCount == 0) null else all.firstOrNull { it.side == player && it.fits(game) }
}
