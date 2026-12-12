package app.chessmind.chess

/** Standard Algebraic Notation for moves in a [Position]. */
object San {

    /** SAN for a legal [move], including "+" or "#". */
    fun of(position: Position, move: Move): String {
        val legal = position.legalMoves()
        if (move !in legal) throw IllegalMoveException("Illegal move ${move.uci()} in ${position.toFen()}")
        return withoutSuffix(position, move, legal) + suffix(position.play(move))
    }

    /** Parses SAN ("Nf3", "exd5", "O-O", "e8=Q+", "Qh4xe1#"). Also accepts UCI. Throws [IllegalMoveException]. */
    fun parse(position: Position, san: String): Move {
        val clean = san.trim()
            .removeSuffix("e.p.").trim()
            .trimEnd('+', '#', '!', '?')
            .replace('0', 'O')
        val legal = position.legalMoves()
        legal.firstOrNull { withoutSuffix(position, it, legal) == clean }?.let { return it }
        // Tolerate a missing "=" in promotions (e8Q) and UCI input (e2e4).
        legal.firstOrNull { withoutSuffix(position, it, legal).replace("=", "") == clean }?.let { return it }
        legal.firstOrNull { it.uci() == san.trim().lowercase() }?.let { return it }
        throw IllegalMoveException("'$san' is not a legal move in ${position.toFen()}")
    }

    private fun suffix(after: Position): String = when {
        !after.isInCheck() -> ""
        after.legalMoves().isEmpty() -> "#"
        else -> "+"
    }

    private fun withoutSuffix(position: Position, move: Move, legal: List<Move>): String {
        val piece = position.pieceAt(move.from)!!
        if (position.isCastling(move)) return if (move.to > move.from) "O-O" else "O-O-O"
        val capture = position.isCapture(move)
        val dest = Squares.name(move.to)
        if (piece.type == PieceType.PAWN) {
            val base = if (capture) "${'a' + Squares.file(move.from)}x$dest" else dest
            return base + (move.promotion?.let { "=" + it.sanLetter } ?: "")
        }
        val rivals = legal.filter {
            it.to == move.to && it.from != move.from && position.pieceAt(it.from) == piece
        }
        val disambiguation = when {
            rivals.isEmpty() -> ""
            rivals.none { Squares.file(it.from) == Squares.file(move.from) } -> "${'a' + Squares.file(move.from)}"
            rivals.none { Squares.rank(it.from) == Squares.rank(move.from) } -> "${'1' + Squares.rank(move.from)}"
            else -> Squares.name(move.from)
        }
        return piece.type.sanLetter + disambiguation + (if (capture) "x" else "") + dest
    }
}
