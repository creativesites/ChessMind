package app.chessmind.feature.match

import app.chessmind.chess.BoardFacts
import app.chessmind.chess.Game
import app.chessmind.chess.PieceType
import app.chessmind.chess.Side

/** What each side has taken, and who is ahead on material. */
data class Material(
    val takenByWhite: List<PieceType> = emptyList(),
    val takenByBlack: List<PieceType> = emptyList(),
    /** On the board now, from White's side, in pawns (P1 N3 B3 R5 Q9), so promotions count. */
    val balance: Int = 0,
) {
    fun takenBy(side: Side): List<PieceType> = if (side == Side.WHITE) takenByWhite else takenByBlack

    /** How far [side] is ahead, or 0. */
    fun lead(side: Side): Int = (if (side == Side.WHITE) balance else -balance).coerceAtLeast(0)

    companion object {
        fun of(game: Game): Material {
            var position = game.startPosition
            val byWhite = mutableListOf<PieceType>()
            val byBlack = mutableListOf<PieceType>()
            for (move in game.moves) {
                position.capturedPiece(move)?.let { if (position.sideToMove == Side.WHITE) byWhite += it.type else byBlack += it.type }
                position = position.play(move)
            }
            return Material(byWhite.sorted(), byBlack.sorted(), BoardFacts.materialBalance(position))
        }
    }
}
