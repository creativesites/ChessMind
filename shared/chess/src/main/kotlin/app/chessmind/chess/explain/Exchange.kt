package app.chessmind.chess.explain

import app.chessmind.chess.Move
import app.chessmind.chess.Piece
import app.chessmind.chess.PieceType
import app.chessmind.chess.Position
import app.chessmind.chess.Side

/** A piece that came off the board: [square] is where it stood, [ply] how far into the line it was taken. */
data class Taken(val piece: Piece, val square: Int, val ply: Int)

/** What a line does to the material, for one side. */
data class LineResult(
    /** Material won minus material lost, in pawns, once the captures have settled. */
    val net: Int,
    /** Enemy pieces taken, in order. */
    val won: List<Taken>,
    /** Own pieces lost, in order. */
    val lost: List<Taken>,
) {
    /** What is left of [lost] and [won] once equal pieces are set against each other: what the line really cost or won. */
    val wonNet: List<Taken> get() = unmatched(won, lost)
    val lostNet: List<Taken> get() = unmatched(lost, won)

    private fun unmatched(these: List<Taken>, those: List<Taken>): List<Taken> {
        val left = those.map { it.piece.type.value }.toMutableList()
        // From the end, so what stays is the piece the line won or lost first, not the one that evened it out.
        return these.asReversed().filterNot { left.remove(it.piece.type.value) }.asReversed()
    }
}

/**
 * Counting material properly. A capture on its own says nothing: "takes the knight" wins a piece only if nothing is
 * taken back. Every "wins", "trades" and "loses" the coach says comes from here.
 */
object Exchange {
    /** Engine lines are followed this far at most; further on the gain has little to do with the first move. */
    private const val MAX_PLIES = 10

    /**
     * Follows [line] from [start] until the captures settle: [patience] moves in a row without a capture, check or
     * promotion. If the line stops in the middle of an exchange, the exchange is finished on that square. A gain or a
     * loss that is gone again by the end of the line isn't one: the result is then 0.
     */
    fun follow(start: Position, line: List<Move>, side: Side, patience: Int = 2): LineResult {
        val settled = walk(start, line, side, patience)
        val end = walk(start, line, side, MAX_PLIES)
        return if (settled.net > 0 && end.net > 0 || settled.net < 0 && end.net < 0) settled else settled.copy(net = 0)
    }

    private fun walk(start: Position, line: List<Move>, side: Side, patience: Int): LineResult {
        var p = start
        var quiet = 0
        var promoted = 0
        var last: Move? = null
        val won = mutableListOf<Taken>()
        val lost = mutableListOf<Taken>()
        for ((i, m) in line.take(MAX_PLIES).withIndex()) {
            if (m !in p.legalMoves()) break
            val mine = p.sideToMove == side
            val taken = p.capturedPiece(m)
            if (taken != null) (if (mine) won else lost) += Taken(taken, m.to, i)
            m.promotion?.let { promoted += (it.value - 1) * if (mine) 1 else -1 }
            p = p.play(m)
            last = m.takeIf { taken != null }
            quiet = if (taken != null || m.promotion != null || p.isInCheck()) 0 else quiet + 1
            if (quiet >= patience) break
        }
        // Finish the exchange, piece by piece, so [won] and [lost] name everything the total counts.
        var ply = line.size
        while (true) {
            val m = last?.let { cheapestCapture(p, it.to) }?.takeIf { gain(p, it) > 0 } ?: break
            val mine = p.sideToMove == side
            (if (mine) won else lost) += Taken(p.capturedPiece(m)!!, m.to, ply++)
            m.promotion?.let { promoted += (it.value - 1) * if (mine) 1 else -1 }
            p = p.play(m)
        }
        return LineResult(won.sumOf { it.piece.type.value } - lost.sumOf { it.piece.type.value } + promoted, won, lost)
    }

    /** What the side to move nets by [capture], with both sides capturing on that square only while it pays. */
    fun gain(position: Position, capture: Move): Int {
        val taken = position.capturedPiece(capture)?.type?.value ?: 0
        val promotion = capture.promotion?.let { it.value - 1 } ?: 0
        return taken + promotion - bestCapture(position.play(capture), capture.to)
    }

    /** The most the side to move can net by capturing on [square]; 0 if it's better left alone. */
    fun bestCapture(position: Position, square: Int): Int = cheapestCapture(position, square)?.let { maxOf(0, gain(position, it)) } ?: 0

    private fun cheapestCapture(position: Position, square: Int): Move? {
        val piece = position.pieceAt(square) ?: return null
        if (piece.side == position.sideToMove) return null
        return position.legalMoves()
            .filter { it.to == square && (it.promotion == null || it.promotion == PieceType.QUEEN) }
            .minByOrNull { m -> position.pieceAt(m.from)!!.type.let { if (it == PieceType.KING) 100 else it.value } }
    }

    /** [side]'s pieces the other side could win right now by simply taking them, with what each would cost. */
    fun hanging(position: Position, side: Side): Map<Int, Int> {
        val p = if (position.sideToMove == side) app.chessmind.chess.coach.Threats.nullMove(position) ?: return emptyMap() else position
        return p.pieces().filter { (sq, piece) -> piece.side == side && piece.type != PieceType.KING && p.isAttacked(sq, side.opposite) }
            .keys.associateWith { bestCapture(p, it) }.filterValues { it > 0 }
    }
}
