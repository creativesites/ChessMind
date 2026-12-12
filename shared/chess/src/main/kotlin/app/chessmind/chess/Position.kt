package app.chessmind.chess

/**
 * An immutable chess position with complete rules: castling, en passant, promotion,
 * check, checkmate and stalemate. Repetition and move-count rules live in [Game].
 *
 * Internally the board is an [IntArray] of piece codes: 0 = empty, otherwise
 * `side.ordinal * 8 + type.ordinal + 1`.
 */
class Position private constructor(
    private val board: IntArray,
    val sideToMove: Side,
    /** Bit set of [CASTLE_WK], [CASTLE_WQ], [CASTLE_BK], [CASTLE_BQ]. */
    val castlingRights: Int,
    /** Square a pawn may capture en passant onto, or [Squares.NONE]. Set after every double push. */
    val enPassantSquare: Int,
    val halfmoveClock: Int,
    val fullmoveNumber: Int,
) {
    // ---------------------------------------------------------------- queries

    fun pieceAt(square: Int): Piece? = decode(board[square])

    fun pieceAt(square: String): Piece? = pieceAt(Squares.parse(square))

    /** All pieces keyed by square. */
    fun pieces(): Map<Int, Piece> = buildMap {
        for (sq in 0..63) decode(board[sq])?.let { put(sq, it) }
    }

    fun kingSquare(side: Side): Int {
        val code = encode(side, PieceType.KING)
        for (sq in 0..63) if (board[sq] == code) return sq
        throw IllegalStateException("No ${side.name.lowercase()} king")
    }

    fun isInCheck(side: Side = sideToMove): Boolean = isAttacked(kingSquare(side), side.opposite)

    /** True if any piece of [by] attacks [square] (pins are ignored, as in chess "attacks"). */
    fun isAttacked(square: Int, by: Side): Boolean = attackersOf(square, by, stopAtFirst = true).isNotEmpty()

    /**
     * Squares of [by]'s pieces that attack [square], whatever stands on it.
     * Used for "3 attack · 1 defends": defenders of a piece are the attackers of its square by its own side.
     */
    fun attackers(square: Int, by: Side): List<Int> = attackersOf(square, by, stopAtFirst = false)

    // ------------------------------------------------------------------ moves

    /** All legal moves for the side to move. */
    fun legalMoves(): List<Move> {
        val pseudo = ArrayList<Move>(48)
        generatePseudoLegal(pseudo)
        val mover = sideToMove
        return pseudo.filter { m -> !applyUnchecked(m).isInCheck(mover) }
    }

    fun isLegal(move: Move): Boolean = move in legalMoves()

    val isCheckmate: Boolean get() = isInCheck() && legalMoves().isEmpty()
    val isStalemate: Boolean get() = !isInCheck() && legalMoves().isEmpty()

    /** Plays a legal move and returns the new position. Throws [IllegalMoveException] otherwise. */
    fun play(move: Move): Position {
        if (!isLegal(move)) throw IllegalMoveException("Illegal move ${move.uci()} in ${toFen()}")
        return applyUnchecked(move)
    }

    fun play(uci: String): Position = play(Move.fromUci(uci))

    fun isCapture(move: Move): Boolean = board[move.to] != 0 || isEnPassant(move)

    fun isEnPassant(move: Move): Boolean =
        enPassantSquare != Squares.NONE && move.to == enPassantSquare &&
            typeOf(board[move.from]) == PieceType.PAWN && Squares.file(move.from) != Squares.file(move.to)

    fun isCastling(move: Move): Boolean =
        typeOf(board[move.from]) == PieceType.KING && kotlin.math.abs(Squares.file(move.to) - Squares.file(move.from)) == 2

    /** The piece captured by [move], if any (including en passant). */
    fun capturedPiece(move: Move): Piece? =
        if (isEnPassant(move)) Piece.of(sideToMove.opposite, PieceType.PAWN) else pieceAt(move.to)

    /** True if both sides lack mating material (K v K, K+minor v K, K+B v K+B with same-coloured bishops). */
    fun isInsufficientMaterial(): Boolean {
        val minors = ArrayList<Pair<PieceType, Int>>()
        for (sq in 0..63) {
            val code = board[sq]
            if (code == 0) continue
            when (val t = typeOf(code)) {
                PieceType.KING -> Unit
                PieceType.KNIGHT, PieceType.BISHOP -> minors += t to sq
                else -> return false
            }
        }
        if (minors.size <= 1) return true
        return minors.all { it.first == PieceType.BISHOP } &&
            minors.map { Squares.isDark(it.second) }.distinct().size == 1
    }

    /** Insufficient material for [side] alone to ever mate (used for timeout vs insufficient material). */
    fun hasInsufficientMatingMaterial(side: Side): Boolean {
        var minors = 0
        var bishopsOnly = true
        val bishopColours = HashSet<Boolean>()
        for (sq in 0..63) {
            val code = board[sq]
            if (code == 0 || sideOf(code) != side) continue
            when (typeOf(code)) {
                PieceType.KING -> Unit
                PieceType.KNIGHT -> { minors++; bishopsOnly = false }
                PieceType.BISHOP -> { minors++; bishopColours += Squares.isDark(sq) }
                else -> return false
            }
        }
        return minors <= 1 || (bishopsOnly && bishopColours.size == 1)
    }

    /**
     * Key for repetition detection: placement, side, castling rights and an en passant square
     * only when an en passant capture is actually legal (FIDE 9.2).
     */
    fun repetitionKey(): String {
        val ep = if (enPassantSquare != Squares.NONE && legalMoves().any { isEnPassant(it) }) {
            Squares.name(enPassantSquare)
        } else {
            "-"
        }
        return "${placementFen()} ${if (sideToMove == Side.WHITE) 'w' else 'b'} ${castlingFen()} $ep"
    }

    // ------------------------------------------------------------------- FEN

    fun toFen(): String {
        val ep = if (enPassantSquare == Squares.NONE) "-" else Squares.name(enPassantSquare)
        return "${placementFen()} ${if (sideToMove == Side.WHITE) 'w' else 'b'} ${castlingFen()} $ep $halfmoveClock $fullmoveNumber"
    }

    override fun toString(): String = toFen()

    override fun equals(other: Any?): Boolean = other is Position && other.toFen() == toFen()

    override fun hashCode(): Int = toFen().hashCode()

    private fun placementFen(): String = buildString {
        for (rank in 7 downTo 0) {
            var empty = 0
            for (file in 0..7) {
                val p = decode(board[Squares.of(file, rank)])
                if (p == null) {
                    empty++
                } else {
                    if (empty > 0) append(empty).also { empty = 0 }
                    append(p.fenChar)
                }
            }
            if (empty > 0) append(empty)
            if (rank > 0) append('/')
        }
    }

    private fun castlingFen(): String {
        val s = buildString {
            if ((castlingRights and CASTLE_WK) != 0) append('K')
            if ((castlingRights and CASTLE_WQ) != 0) append('Q')
            if ((castlingRights and CASTLE_BK) != 0) append('k')
            if ((castlingRights and CASTLE_BQ) != 0) append('q')
        }
        return s.ifEmpty { "-" }
    }

    // ------------------------------------------------------------- internals

    private fun generatePseudoLegal(out: MutableList<Move>) {
        val us = sideToMove
        for (from in 0..63) {
            val code = board[from]
            if (code == 0 || sideOf(code) != us) continue
            when (typeOf(code)) {
                PieceType.PAWN -> pawnMoves(from, us, out)
                PieceType.KNIGHT -> stepMoves(from, us, KNIGHT_TARGETS[from], out)
                PieceType.BISHOP -> slideMoves(from, us, BISHOP_DIRS, out)
                PieceType.ROOK -> slideMoves(from, us, ROOK_DIRS, out)
                PieceType.QUEEN -> { slideMoves(from, us, BISHOP_DIRS, out); slideMoves(from, us, ROOK_DIRS, out) }
                PieceType.KING -> { stepMoves(from, us, KING_TARGETS[from], out); castlingMoves(from, us, out) }
            }
        }
    }

    private fun pawnMoves(from: Int, us: Side, out: MutableList<Move>) {
        val dir = if (us == Side.WHITE) 1 else -1
        val file = Squares.file(from)
        val rank = Squares.rank(from)
        val promoRank = if (us == Side.WHITE) 7 else 0
        val startRank = if (us == Side.WHITE) 1 else 6

        fun add(to: Int) {
            if (Squares.rank(to) == promoRank) {
                for (p in Move.PROMOTION_TYPES) out += Move(from, to, p)
            } else {
                out += Move(from, to)
            }
        }

        val oneRank = rank + dir
        if (oneRank in 0..7) {
            val one = Squares.of(file, oneRank)
            if (board[one] == 0) {
                add(one)
                if (rank == startRank) {
                    val two = Squares.of(file, rank + 2 * dir)
                    if (board[two] == 0) out += Move(from, two)
                }
            }
            for (df in intArrayOf(-1, 1)) {
                val f = file + df
                if (f !in 0..7) continue
                val to = Squares.of(f, oneRank)
                val target = board[to]
                if ((target != 0 && sideOf(target) != us) || to == enPassantSquare) add(to)
            }
        }
    }

    private fun stepMoves(from: Int, us: Side, targets: IntArray, out: MutableList<Move>) {
        for (to in targets) {
            val target = board[to]
            if (target == 0 || sideOf(target) != us) out += Move(from, to)
        }
    }

    private fun slideMoves(from: Int, us: Side, dirs: Array<IntArray>, out: MutableList<Move>) {
        val f0 = Squares.file(from)
        val r0 = Squares.rank(from)
        for (d in dirs) {
            var f = f0 + d[0]
            var r = r0 + d[1]
            while (Squares.isValid(f, r)) {
                val to = Squares.of(f, r)
                val target = board[to]
                if (target == 0) {
                    out += Move(from, to)
                } else {
                    if (sideOf(target) != us) out += Move(from, to)
                    break
                }
                f += d[0]; r += d[1]
            }
        }
    }

    private fun castlingMoves(from: Int, us: Side, out: MutableList<Move>) {
        val home = if (us == Side.WHITE) 4 else 60
        if (from != home) return
        val them = us.opposite
        val kingSide = if (us == Side.WHITE) CASTLE_WK else CASTLE_BK
        val queenSide = if (us == Side.WHITE) CASTLE_WQ else CASTLE_BQ
        val rook = encode(us, PieceType.ROOK)
        if ((castlingRights and (kingSide or queenSide)) == 0 || isAttacked(home, them)) return
        if ((castlingRights and kingSide) != 0 && board[home + 3] == rook &&
            board[home + 1] == 0 && board[home + 2] == 0 &&
            !isAttacked(home + 1, them) && !isAttacked(home + 2, them)
        ) {
            out += Move(home, home + 2)
        }
        if ((castlingRights and queenSide) != 0 && board[home - 4] == rook &&
            board[home - 1] == 0 && board[home - 2] == 0 && board[home - 3] == 0 &&
            !isAttacked(home - 1, them) && !isAttacked(home - 2, them)
        ) {
            out += Move(home, home - 2)
        }
    }

    private fun attackersOf(square: Int, by: Side, stopAtFirst: Boolean): List<Int> {
        val result = ArrayList<Int>(4)
        val f0 = Squares.file(square)
        val r0 = Squares.rank(square)

        // Pawns: a white pawn attacks upwards, so it sits one rank below the square.
        val pawnRank = if (by == Side.WHITE) r0 - 1 else r0 + 1
        if (pawnRank in 0..7) {
            val pawn = encode(by, PieceType.PAWN)
            for (df in intArrayOf(-1, 1)) {
                val f = f0 + df
                if (f in 0..7 && board[Squares.of(f, pawnRank)] == pawn) {
                    result += Squares.of(f, pawnRank)
                    if (stopAtFirst) return result
                }
            }
        }
        val knight = encode(by, PieceType.KNIGHT)
        for (sq in KNIGHT_TARGETS[square]) if (board[sq] == knight) { result += sq; if (stopAtFirst) return result }
        val king = encode(by, PieceType.KING)
        for (sq in KING_TARGETS[square]) if (board[sq] == king) { result += sq; if (stopAtFirst) return result }

        val queen = encode(by, PieceType.QUEEN)
        fun rays(dirs: Array<IntArray>, slider: Int): Boolean {
            for (d in dirs) {
                var f = f0 + d[0]
                var r = r0 + d[1]
                while (Squares.isValid(f, r)) {
                    val sq = Squares.of(f, r)
                    val code = board[sq]
                    if (code != 0) {
                        if (code == slider || code == queen) {
                            result += sq
                            if (stopAtFirst) return true
                        }
                        break
                    }
                    f += d[0]; r += d[1]
                }
            }
            return false
        }
        if (rays(BISHOP_DIRS, encode(by, PieceType.BISHOP))) return result
        rays(ROOK_DIRS, encode(by, PieceType.ROOK))
        return result
    }

    /** Applies a pseudo-legal move without checking legality. */
    private fun applyUnchecked(move: Move): Position {
        val b = board.copyOf()
        val code = b[move.from]
        val us = sideOf(code)
        val type = typeOf(code)
        val captured = b[move.to]
        var rights = castlingRights
        var ep = Squares.NONE

        b[move.from] = 0
        b[move.to] = if (move.promotion != null) encode(us, move.promotion) else code

        if (type == PieceType.PAWN) {
            if (move.to == enPassantSquare && captured == 0 && Squares.file(move.from) != Squares.file(move.to)) {
                b[Squares.of(Squares.file(move.to), Squares.rank(move.from))] = 0
            }
            if (kotlin.math.abs(move.to - move.from) == 16) ep = (move.from + move.to) / 2
        }
        if (type == PieceType.KING) {
            rights = rights and if (us == Side.WHITE) (CASTLE_WK or CASTLE_WQ).inv() else (CASTLE_BK or CASTLE_BQ).inv()
            if (move.to - move.from == 2) { b[move.from + 1] = b[move.from + 3]; b[move.from + 3] = 0 }
            if (move.from - move.to == 2) { b[move.from - 1] = b[move.from - 4]; b[move.from - 4] = 0 }
        }
        rights = rights and RIGHTS_MASK[move.from] and RIGHTS_MASK[move.to]

        val resetClock = type == PieceType.PAWN || captured != 0
        return Position(
            board = b,
            sideToMove = us.opposite,
            castlingRights = rights,
            enPassantSquare = ep,
            halfmoveClock = if (resetClock) 0 else halfmoveClock + 1,
            fullmoveNumber = if (us == Side.BLACK) fullmoveNumber + 1 else fullmoveNumber,
        )
    }

    companion object {
        const val CASTLE_WK = 1
        const val CASTLE_WQ = 2
        const val CASTLE_BK = 4
        const val CASTLE_BQ = 8

        const val START_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"

        val START: Position by lazy { fromFen(START_FEN) }

        /** Parses FEN. The halfmove and fullmove fields are optional. Throws [FenException]. */
        fun fromFen(fen: String): Position {
            val parts = fen.trim().split(Regex("\\s+"))
            if (parts.size !in 4..6) throw FenException("FEN needs 4 to 6 fields: '$fen'")
            val rows = parts[0].split('/')
            if (rows.size != 8) throw FenException("FEN placement needs 8 ranks")
            val board = IntArray(64)
            rows.forEachIndexed { i, row ->
                val rank = 7 - i
                var file = 0
                for (c in row) {
                    if (c.isDigit()) {
                        val n = c - '0'
                        if (n !in 1..8) throw FenException("Bad digit '$c'")
                        file += n
                    } else {
                        val p = Piece.fromFenChar(c) ?: throw FenException("Bad piece '$c'")
                        if (file > 7) throw FenException("Rank ${rank + 1} is too long")
                        if (p.type == PieceType.PAWN && (rank == 0 || rank == 7)) throw FenException("Pawn on back rank")
                        board[Squares.of(file, rank)] = encode(p.side, p.type)
                        file++
                    }
                    if (file > 8) throw FenException("Rank ${rank + 1} is too long")
                }
                if (file != 8) throw FenException("Rank ${rank + 1} has $file files")
            }
            val side = when (parts[1]) {
                "w" -> Side.WHITE
                "b" -> Side.BLACK
                else -> throw FenException("Bad side '${parts[1]}'")
            }
            var rights = 0
            if (parts[2] != "-") {
                for (c in parts[2]) {
                    rights = rights or when (c) {
                        'K' -> CASTLE_WK
                        'Q' -> CASTLE_WQ
                        'k' -> CASTLE_BK
                        'q' -> CASTLE_BQ
                        else -> throw FenException("Bad castling '$c'")
                    }
                }
            }
            // Drop castling rights that the placement contradicts.
            val wk = encode(Side.WHITE, PieceType.KING)
            val bk = encode(Side.BLACK, PieceType.KING)
            val wr = encode(Side.WHITE, PieceType.ROOK)
            val br = encode(Side.BLACK, PieceType.ROOK)
            if (board[4] != wk || board[7] != wr) rights = rights and CASTLE_WK.inv()
            if (board[4] != wk || board[0] != wr) rights = rights and CASTLE_WQ.inv()
            if (board[60] != bk || board[63] != br) rights = rights and CASTLE_BK.inv()
            if (board[60] != bk || board[56] != br) rights = rights and CASTLE_BQ.inv()

            val ep = if (parts[3] == "-") {
                Squares.NONE
            } else {
                runCatching { Squares.parse(parts[3]) }.getOrElse { throw FenException("Bad en passant '${parts[3]}'") }
            }
            if (ep != Squares.NONE && Squares.rank(ep) != if (side == Side.WHITE) 5 else 2) {
                throw FenException("En passant square on wrong rank")
            }
            val half = parts.getOrNull(4)?.toIntOrNull() ?: if (parts.size > 4) throw FenException("Bad halfmove") else 0
            val full = parts.getOrNull(5)?.toIntOrNull() ?: if (parts.size > 5) throw FenException("Bad fullmove") else 1
            if (half < 0 || full < 1) throw FenException("Bad move counters")

            if (board.count { it == wk } != 1 || board.count { it == bk } != 1) throw FenException("Each side needs one king")
            val pos = Position(board, side, rights, ep, half, full)
            if (pos.isInCheck(side.opposite)) throw FenException("Side not to move is in check")
            return pos
        }

        private fun encode(side: Side, type: PieceType): Int = side.ordinal * 8 + type.ordinal + 1
        private fun sideOf(code: Int): Side = if (code >= 8) Side.BLACK else Side.WHITE
        private fun typeOf(code: Int): PieceType = PieceType.entries[(code and 7) - 1]
        private fun decode(code: Int): Piece? = if (code == 0) null else Piece.of(sideOf(code), typeOf(code))

        private val BISHOP_DIRS = arrayOf(intArrayOf(1, 1), intArrayOf(1, -1), intArrayOf(-1, 1), intArrayOf(-1, -1))
        private val ROOK_DIRS = arrayOf(intArrayOf(1, 0), intArrayOf(-1, 0), intArrayOf(0, 1), intArrayOf(0, -1))

        private fun targets(deltas: List<Pair<Int, Int>>): Array<IntArray> = Array(64) { sq ->
            deltas.mapNotNull { (df, dr) ->
                val f = Squares.file(sq) + df
                val r = Squares.rank(sq) + dr
                if (Squares.isValid(f, r)) Squares.of(f, r) else null
            }.toIntArray()
        }

        private val KNIGHT_TARGETS = targets(
            listOf(1 to 2, 2 to 1, 2 to -1, 1 to -2, -1 to -2, -2 to -1, -2 to 1, -1 to 2),
        )
        private val KING_TARGETS = targets(
            listOf(1 to 0, 1 to 1, 0 to 1, -1 to 1, -1 to 0, -1 to -1, 0 to -1, 1 to -1),
        )

        /** Castling rights that survive a move touching each square. */
        private val RIGHTS_MASK = IntArray(64) { 15 }.also {
            it[0] = 15 and CASTLE_WQ.inv()
            it[7] = 15 and CASTLE_WK.inv()
            it[56] = 15 and CASTLE_BQ.inv()
            it[63] = 15 and CASTLE_BK.inv()
        }
    }
}
