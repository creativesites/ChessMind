package app.chessmind.chess

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PositionTest {

    @Test
    fun `FEN round-trips`() {
        listOf(
            Position.START_FEN,
            "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1",
            "rnbqkbnr/ppp1pppp/8/3pP3/8/8/PPPP1PPP/RNBQKBNR w KQkq d6 0 3",
            "8/8/8/8/8/k7/8/K7 b - - 12 60",
        ).forEach { assertEquals(it, Position.fromFen(it).toFen()) }
    }

    @Test
    fun `short FEN gets default counters`() {
        assertEquals("8/8/8/8/8/k7/8/K7 w - - 0 1", Position.fromFen("8/8/8/8/8/k7/8/K7 w - -").toFen())
    }

    @Test
    fun `invalid FEN is rejected`() {
        listOf(
            "",
            "8/8/8/8/8/8/8/8 w - - 0 1",                          // no kings
            "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR x KQkq - 0 1", // bad side
            "rnbqkbnr/pppppppp/9/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1", // bad digit
            "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBN w KQkq - 0 1",  // short rank
            "4k3/8/8/8/8/8/8/P3K3 w - - 0 1".replace("P3K3", "4K2P").replace("8/8/8/8/8/8/8/", "P7/8/8/8/8/8/8/"), // pawn on 8th
            "4k3/8/8/8/8/8/8/4K2r b - - 0 1",                       // side not to move in check
            "4k3/8/8/8/8/8/8/4K3 w - e3 0 1",                     // ep on wrong rank
        ).forEach { fen -> assertThrows<FenException>(fen) { Position.fromFen(fen) } }
    }

    @Test
    fun `castling rights contradicted by placement are dropped`() {
        val p = Position.fromFen("4k3/8/8/8/8/8/8/4K3 w KQkq - 0 1")
        assertEquals(0, p.castlingRights)
    }

    @Test
    fun `castling moves the rook and clears rights`() {
        val p = Position.fromFen("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1").play("e1g1")
        assertEquals(Piece.of(Side.WHITE, PieceType.ROOK), p.pieceAt("f1"))
        assertNull(p.pieceAt("h1"))
        assertEquals("r3k2r/8/8/8/8/8/8/R4RK1 b kq - 1 1", p.toFen())
        val q = p.play("e8c8")
        assertEquals("2kr3r/8/8/8/8/8/8/R4RK1 w - - 2 2", q.toFen())
    }

    @Test
    fun `cannot castle through or out of check`() {
        val through = Position.fromFen("4k3/8/8/8/8/8/5r2/R3K2R w KQ - 0 1")
        assertFalse(through.isLegal(Move.fromUci("e1g1")))
        assertTrue(through.isLegal(Move.fromUci("e1c1")))
        val inCheck = Position.fromFen("4k3/8/8/8/8/8/4r3/R3K2R w KQ - 0 1")
        assertFalse(inCheck.isLegal(Move.fromUci("e1g1")))
        assertFalse(inCheck.isLegal(Move.fromUci("e1c1")))
    }

    @Test
    fun `en passant capture removes the pawn`() {
        val p = Position.fromFen("rnbqkbnr/ppp1pppp/8/3pP3/8/8/PPPP1PPP/RNBQKBNR w KQkq d6 0 3")
        val m = Move.fromUci("e5d6")
        assertTrue(p.isEnPassant(m))
        assertEquals(Piece.of(Side.BLACK, PieceType.PAWN), p.capturedPiece(m))
        val after = p.play(m)
        assertNull(after.pieceAt("d5"))
        assertEquals(Piece.of(Side.WHITE, PieceType.PAWN), after.pieceAt("d6"))
    }

    @Test
    fun `en passant that exposes the king is illegal`() {
        // Capturing exd6 would open the rank between the white king and the black rook.
        val p = Position.fromFen("8/8/8/r2pP2K/8/8/8/4k3 w - d6 0 1")
        assertFalse(p.isLegal(Move.fromUci("e5d6")))
    }

    @Test
    fun `promotion offers four pieces`() {
        val p = Position.fromFen("4k3/1P6/8/8/8/8/8/4K3 w - - 0 1")
        val promos = p.legalMoves().filter { it.from == Squares.parse("b7") }
        assertEquals(setOf(PieceType.QUEEN, PieceType.ROOK, PieceType.BISHOP, PieceType.KNIGHT), promos.mapNotNull { it.promotion }.toSet())
        assertEquals(Piece.of(Side.WHITE, PieceType.KNIGHT), p.play("b7b8n").pieceAt("b8"))
    }

    @Test
    fun `checkmate and stalemate`() {
        val mate = Game.fromSanMoves(listOf("f3", "e5", "g4", "Qh4#"))
        assertTrue(mate.position.isCheckmate)
        assertEquals(GameStatus.Checkmate(Side.BLACK), mate.status)
        val stale = Position.fromFen("7k/5Q2/6K1/8/8/8/8/8 b - - 0 1")
        assertTrue(stale.isStalemate)
    }

    @Test
    fun `illegal moves are rejected`() {
        assertThrows<IllegalMoveException> { Position.START.play("e2e5") }
        assertThrows<IllegalMoveException> { Position.START.play("e7e5") }
    }

    @Test
    fun `square helpers`() {
        assertEquals(0, Squares.parse("a1"))
        assertEquals(63, Squares.parse("h8"))
        assertEquals("e4", Squares.name(28))
        assertTrue(Squares.isDark(Squares.parse("a1")))
        assertFalse(Squares.isDark(Squares.parse("h1")))
    }
}
