package app.chessmind.chess

/**
 * Board facts used by the coach ("3 attack · 1 defends") and by the review and drill screens.
 * These are deliberately simple and explainable. Static exchange evaluation arrives with core:coach (M4).
 */
object BoardFacts {

    data class SquareFacts(
        val square: Int,
        val piece: Piece?,
        val attackers: List<Int>,
        val defenders: List<Int>,
    ) {
        /** Attacked and not defended at all. */
        val isLoose: Boolean get() = piece != null && attackers.isNotEmpty() && defenders.isEmpty()
    }

    /** Attackers (enemy pieces) and defenders (own pieces) of the piece on [square]. */
    fun of(position: Position, square: Int): SquareFacts {
        val piece = position.pieceAt(square)
        val owner = piece?.side ?: position.sideToMove
        return SquareFacts(
            square = square,
            piece = piece,
            attackers = position.attackers(square, owner.opposite),
            defenders = position.attackers(square, owner),
        )
    }

    /** [side]'s pieces (kings excluded) that are attacked and have no defender. */
    fun loosePieces(position: Position, side: Side): List<SquareFacts> =
        position.pieces()
            .filter { (_, p) -> p.side == side && p.type != PieceType.KING }
            .map { (sq, _) -> of(position, sq) }
            .filter { it.isLoose }
            .sortedBy { it.square }

    /** Material from White's point of view, in pawns (P1 N3 B3 R5 Q9). */
    fun materialBalance(position: Position): Int =
        position.pieces().values.sumOf { if (it.side == Side.WHITE) it.type.value else -it.type.value }
}
