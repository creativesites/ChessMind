package app.chessmind.chess

/** The side to move or the owner of a piece. */
enum class Side {
    WHITE, BLACK;

    val opposite: Side get() = if (this == WHITE) BLACK else WHITE
}

enum class PieceType(val letter: Char, val value: Int) {
    PAWN('p', 1), KNIGHT('n', 3), BISHOP('b', 3), ROOK('r', 5), QUEEN('q', 9), KING('k', 0);

    /** SAN letter; empty for pawns. */
    val sanLetter: String get() = if (this == PAWN) "" else letter.uppercaseChar().toString()

    companion object {
        fun fromLetter(c: Char): PieceType? = entries.firstOrNull { it.letter == c.lowercaseChar() }
    }
}

data class Piece(val side: Side, val type: PieceType) {
    val fenChar: Char get() = if (side == Side.WHITE) type.letter.uppercaseChar() else type.letter

    override fun toString(): String = fenChar.toString()

    companion object {
        private val ALL = Side.entries.flatMap { s -> PieceType.entries.map { Piece(s, it) } }

        fun of(side: Side, type: PieceType): Piece = ALL[side.ordinal * 6 + type.ordinal]

        fun fromFenChar(c: Char): Piece? {
            val type = PieceType.fromLetter(c) ?: return null
            return of(if (c.isUpperCase()) Side.WHITE else Side.BLACK, type)
        }
    }
}

/**
 * Squares are integers 0..63: a1 = 0, b1 = 1, … h1 = 7, a2 = 8, … h8 = 63.
 */
object Squares {
    const val NONE = -1

    fun of(file: Int, rank: Int): Int = rank * 8 + file
    fun file(square: Int): Int = square and 7
    fun rank(square: Int): Int = square shr 3
    fun isValid(file: Int, rank: Int): Boolean = file in 0..7 && rank in 0..7

    fun name(square: Int): String {
        require(square in 0..63) { "Invalid square $square" }
        return "${'a' + file(square)}${'1' + rank(square)}"
    }

    fun parse(name: String): Int {
        require(name.length == 2) { "Invalid square '$name'" }
        val f = name[0] - 'a'
        val r = name[1] - '1'
        require(isValid(f, r)) { "Invalid square '$name'" }
        return of(f, r)
    }

    /** True for dark squares (a1 is dark). */
    fun isDark(square: Int): Boolean = (file(square) + rank(square)) % 2 == 0
}

/** A move in coordinate form. Castling is encoded as the king's two-square move (e1g1). */
data class Move(val from: Int, val to: Int, val promotion: PieceType? = null) {
    init {
        require(from in 0..63 && to in 0..63 && from != to) { "Invalid move squares" }
        require(promotion == null || promotion in PROMOTION_TYPES) { "Invalid promotion $promotion" }
    }

    fun uci(): String = Squares.name(from) + Squares.name(to) + (promotion?.letter?.toString() ?: "")

    override fun toString(): String = uci()

    companion object {
        val PROMOTION_TYPES = listOf(PieceType.QUEEN, PieceType.ROOK, PieceType.BISHOP, PieceType.KNIGHT)

        fun fromUci(uci: String): Move {
            require(uci.length == 4 || uci.length == 5) { "Invalid UCI move '$uci'" }
            val promo = if (uci.length == 5) {
                PieceType.fromLetter(uci[4]) ?: throw IllegalArgumentException("Invalid promotion in '$uci'")
            } else {
                null
            }
            return Move(Squares.parse(uci.substring(0, 2)), Squares.parse(uci.substring(2, 4)), promo)
        }
    }
}

class FenException(message: String) : IllegalArgumentException(message)

class IllegalMoveException(message: String) : IllegalArgumentException(message)
