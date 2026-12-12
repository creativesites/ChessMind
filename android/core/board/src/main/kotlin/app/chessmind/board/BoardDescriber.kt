package app.chessmind.board

import app.chessmind.chess.PieceType
import app.chessmind.chess.Position
import app.chessmind.chess.Side
import app.chessmind.chess.Squares

/** Screen-reader text for a board (docs/UI_REFERENCE.md §6: the board must be readable without sight). */
object BoardDescriber {
    private val ORDER = listOf(PieceType.KING, PieceType.QUEEN, PieceType.ROOK, PieceType.BISHOP, PieceType.KNIGHT, PieceType.PAWN)

    fun describe(position: Position, marks: List<SquareMark> = emptyList(), ghost: GhostMove? = null): String = buildString {
        append("Chess board. ")
        append(if (position.sideToMove == Side.WHITE) "White" else "Black").append(" to move. ")
        for (side in Side.entries) {
            append(if (side == Side.WHITE) "White: " else "Black: ")
            val parts = ORDER.mapNotNull { type ->
                val squares = (0 until 64).filter { position.pieceAt(it)?.let { p -> p.side == side && p.type == type } == true }
                if (squares.isEmpty()) null else pieceName(type, squares.size) + " " + squares.joinToString(", ") { Squares.name(it) }
            }
            append(parts.joinToString("; ")).append(". ")
        }
        ghost?.let {
            val p = position.pieceAt(it.from)
            if (p != null) append("Considering ${pieceName(p.type, 1)} from ${Squares.name(it.from)} to ${Squares.name(it.to)}. ")
        }
        val threats = marks.filter { it.kind == MarkKind.Threat }.map { Squares.name(it.square) }
        val support = marks.filter { it.kind == MarkKind.Support }.map { Squares.name(it.square) }
        if (threats.isNotEmpty()) append("Attackers on ${threats.joinToString(", ")}. ")
        if (support.isNotEmpty()) append("Defenders on ${support.joinToString(", ")}. ")
    }.trim()

    private fun pieceName(type: PieceType, count: Int): String {
        val base = type.name.lowercase()
        return if (count > 1) base + "s" else base
    }
}
