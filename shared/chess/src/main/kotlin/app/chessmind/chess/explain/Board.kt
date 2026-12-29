package app.chessmind.chess.explain

import app.chessmind.chess.Piece
import app.chessmind.chess.PieceType
import app.chessmind.chess.Position
import app.chessmind.chess.Side
import app.chessmind.chess.Squares
import kotlin.math.abs
import kotlin.math.max

enum class FileState { OPEN, HALF_OPEN, CLOSED }

/** Simple readings of the board that a player could check by looking: pawns, files, king cover, scope. */
object Board {
    /** Ranks counted from [side]'s own first rank: 0 is home, 7 the promotion rank. */
    fun relRank(square: Int, side: Side): Int = Squares.rank(square).let { if (side == Side.WHITE) it else 7 - it }

    fun fileName(file: Int): String = "${'a' + file}-file"

    fun squares(position: Position, side: Side, type: PieceType): List<Int> {
        val piece = Piece.of(side, type)
        return (0..63).filter { position.pieceAt(it) == piece }
    }

    fun distance(a: Int, b: Int): Int = max(abs(Squares.file(a) - Squares.file(b)), abs(Squares.rank(a) - Squares.rank(b)))

    fun material(position: Position, side: Side): Int =
        position.pieces().values.sumOf { if (it.side == side) it.type.value else -it.type.value }

    /** No enemy pawn in front of it on its own file or the two beside it. */
    fun isPassed(position: Position, square: Int): Boolean {
        val pawn = position.pieceAt(square)?.takeIf { it.type == PieceType.PAWN } ?: return false
        return squares(position, pawn.side.opposite, PieceType.PAWN).none {
            abs(Squares.file(it) - Squares.file(square)) <= 1 && relRank(it, pawn.side) > relRank(square, pawn.side)
        }
    }

    fun passed(position: Position, side: Side): List<Int> = squares(position, side, PieceType.PAWN).filter { isPassed(position, it) }

    /** No pawn of the same colour on the files beside it. */
    fun isolated(position: Position, side: Side): List<Int> {
        val pawns = squares(position, side, PieceType.PAWN)
        return pawns.filter { p -> pawns.none { abs(Squares.file(it) - Squares.file(p)) == 1 } }
    }

    fun doubledFiles(position: Position, side: Side): Set<Int> =
        squares(position, side, PieceType.PAWN).groupBy(Squares::file).filterValues { it.size > 1 }.keys

    /** [HALF_OPEN][FileState.HALF_OPEN]: no pawn of [side]'s, but an enemy pawn to aim at. */
    fun file(position: Position, file: Int, side: Side): FileState {
        val pawns = (0..7).mapNotNull { position.pieceAt(Squares.of(file, it)) }.filter { it.type == PieceType.PAWN }
        return when {
            pawns.isEmpty() -> FileState.OPEN
            pawns.none { it.side == side } -> FileState.HALF_OPEN
            else -> FileState.CLOSED
        }
    }

    private val HOMES = listOf(1 to PieceType.KNIGHT, 6 to PieceType.KNIGHT, 2 to PieceType.BISHOP, 5 to PieceType.BISHOP)

    /** Knights and bishops that haven't moved from their starting squares. */
    fun minorsAtHome(position: Position, side: Side): List<Int> {
        val rank = if (side == Side.WHITE) 0 else 7
        return HOMES.map { (f, t) -> Squares.of(f, rank) to t }.filter { (sq, t) -> position.pieceAt(sq) == Piece.of(side, t) }.map { it.first }
    }

    /** The king is still on its starting file, neither castled nor walked away. */
    fun kingInCentre(position: Position, side: Side): Boolean =
        position.kingSquare(side).let { relRank(it, side) <= 1 && Squares.file(it) in 3..4 }

    /** Own pawns directly covering the king: up to three. */
    fun shield(position: Position, side: Side): Int {
        val k = position.kingSquare(side)
        return squares(position, side, PieceType.PAWN).count {
            abs(Squares.file(it) - Squares.file(k)) <= 1 && relRank(it, side) - relRank(k, side) in 1..2
        }
    }

    fun has(position: Position, side: Side, type: PieceType): Boolean = squares(position, side, type).isNotEmpty()

    /** How many squares the piece on [square] can move to or capture on, ignoring checks. */
    fun scope(position: Position, square: Int): Int {
        val side = position.pieceAt(square)?.side ?: return 0
        return (0..63).count { it != square && position.pieceAt(it)?.side != side && square in position.attackers(it, side) }
    }

    /** The squares a bishop, rook or queen on [from] looks along, one list per direction, nearest first. */
    fun rays(from: Int, type: PieceType): List<List<Int>> {
        val straight = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)
        val diagonal = listOf(1 to 1, 1 to -1, -1 to 1, -1 to -1)
        val dirs = when (type) {
            PieceType.ROOK -> straight
            PieceType.BISHOP -> diagonal
            PieceType.QUEEN -> straight + diagonal
            else -> emptyList()
        }
        return dirs.map { (df, dr) ->
            generateSequence(1) { it + 1 }.map { Squares.file(from) + df * it to Squares.rank(from) + dr * it }
                .takeWhile { (f, r) -> Squares.isValid(f, r) }.map { (f, r) -> Squares.of(f, r) }.toList()
        }
    }

    /** The enemy piece pinned by the piece on [from] and the more valuable one behind it. */
    fun pin(position: Position, from: Int): Pair<Int, Int>? {
        val piece = position.pieceAt(from) ?: return null
        return rays(from, piece.type).firstNotNullOfOrNull { ray ->
            val (front, back) = ray.filter { position.pieceAt(it) != null }.take(2).takeIf { it.size == 2 } ?: return@firstNotNullOfOrNull null
            val a = position.pieceAt(front)!!
            val b = position.pieceAt(back)!!
            val worth = b.type == PieceType.KING || (b.type.value > a.type.value && b.type.value > piece.type.value)
            if (a.side != piece.side && b.side != piece.side && a.type != PieceType.PAWN && a.type != PieceType.KING && worth) front to back else null
        }
    }

    /** No enemy pawn can ever attack [square]. */
    fun isOutpost(position: Position, square: Int, side: Side): Boolean = relRank(square, side) in 3..5 &&
        squares(position, side.opposite, PieceType.PAWN).none {
            abs(Squares.file(it) - Squares.file(square)) == 1 && relRank(it, side) > relRank(square, side)
        }
}
