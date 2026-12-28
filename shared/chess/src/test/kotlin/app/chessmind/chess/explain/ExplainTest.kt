package app.chessmind.chess.explain

import app.chessmind.chess.Game
import app.chessmind.chess.Move
import app.chessmind.chess.Piece
import app.chessmind.chess.PieceType
import app.chessmind.chess.Position
import app.chessmind.chess.San
import app.chessmind.chess.Side
import app.chessmind.chess.Squares
import app.chessmind.chess.bot.Candidate
import app.chessmind.chess.uci.UciScore
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ExplainTest {
    private fun after(vararg sans: String): Position = Game.fromSanMoves(sans.toList()).position

    /** An engine line from SAN moves. */
    private fun line(p: Position, cp: Int, vararg sans: String): Candidate {
        var q = p
        val pv = sans.map { s -> San.parse(q, s).also { q = q.play(it) } }
        return Candidate(pv.first(), UciScore.Cp(cp), 1, pv)
    }

    private fun good(p: Position, san: String, side: Side = p.sideToMove, l: Candidate? = null, prev: Pair<Position, Move>? = null) =
        Reasons.good(p, San.parse(p, san), Voice(side), l, prev).map { it.text }

    @Test
    fun `an even trade is a trade, not a win`() {
        val p = after("e4", "e5", "Nf3", "Nc6", "Bb5", "a6")
        val r = good(p, "Bxc6", l = line(p, 10, "Bxc6", "dxc6", "O-O"))
        assertTrue("trades the bishop for the knight" in r, "$r")
        assertFalse(r.any { "wins" in it })
        assertEquals(0, Exchange.gain(p, San.parse(p, "Bxc6")))
    }

    @Test
    fun `an exchange the line stops in is finished before anything is said`() {
        // Rxd4 takes a pawn, Nxd4 takes the rook, and White takes the knight: a rook for a knight, not a rook for nothing.
        val p = Position.fromFen("2r2rk1/4qppp/ppn5/4P3/P2pB2b/2P2PBP/2K1N2Q/3R3b w - - 14 30")
        val r = Exchange.follow(p, listOf(Move.fromUci("d1d4"), Move.fromUci("c6d4")), Side.WHITE)
        assertEquals(-1, r.net)
        assertEquals(listOf(PieceType.PAWN, PieceType.KNIGHT), r.won.map { it.piece.type })
        val loss = Reasons.bad(p, Move.fromUci("d1d4"), emptyList(), listOf(Candidate(Move.fromUci("c6d4"), UciScore.Cp(718), 1, listOf(Move.fromUci("c6d4")))), Voice(Side.WHITE)).map { it.text }
        assertTrue(loss.any { it.startsWith("loses your rook on d4 for a knight") }, "$loss")
    }

    @Test
    fun `when equal pieces cancel out, the first one is the one that counts`() {
        fun taken(type: PieceType, side: Side, square: String, ply: Int) = Taken(Piece(side, type), Squares.parse(square), ply)
        val r = LineResult(3, listOf(taken(PieceType.BISHOP, Side.BLACK, "e7", 0), taken(PieceType.BISHOP, Side.BLACK, "c8", 2)), listOf(taken(PieceType.BISHOP, Side.WHITE, "e7", 1)))
        assertEquals("e7", Squares.name(r.wonNet.single().square))
    }

    @Test
    fun `a free piece is won`() {
        val p = after("e4", "e5", "Nf3", "Qg5")
        assertEquals("wins the queen on g5", good(p, "Nxg5", l = line(p, 900, "Nxg5", "d6")).first())
    }

    @Test
    fun `a defended piece attacked by an equal one is not hanging`() {
        val p = after("e4", "e5", "Nf3", "Nc6", "Bb5")
        assertTrue(Exchange.hanging(p, Side.BLACK).isEmpty())
        // e5 with its defender taken away can simply be taken.
        val q = after("e4", "e5", "Nf3", "h6")
        assertEquals(setOf(Squares.parse("e5")), Exchange.hanging(q, Side.BLACK).keys)
    }

    @Test
    fun `opening moves are explained by what they do`() {
        assertEquals(listOf("takes space in the centre"), good(Position.START, "e4").take(1))
        val nf3 = good(after("e4", "e5"), "Nf3")
        assertTrue("threatens the pawn on e5" in nf3, "$nf3")
        assertTrue(nf3.any { it.startsWith("develops your knight") }, "$nf3")
        val nc6 = good(after("e4", "e5", "Nf3"), "Nc6")
        assertTrue("protects your pawn on e5" in nc6, "$nc6")
        val castle = good(after("e4", "e5", "Nf3", "Nc6", "Bc4", "Bc5"), "O-O")
        assertTrue(castle.any { "king safe" in it }, "$castle")
    }

    @Test
    fun `the player's pieces are yours and the opponent's are not`() {
        val r = good(after("e4", "e5", "Nf3"), "Nc6", side = Side.WHITE)
        assertTrue("protects the pawn on e5" in r, "$r")
    }

    @Test
    fun `the Fried Liver is explained as what it is`() {
        val before = after("e4", "e5", "Nf3", "Nc6", "Bc4", "Nf6", "Ng5", "d5", "exd5")
        val played = San.parse(before, "Nxd5")
        val then = before.play(played)
        val reply = line(then, 250, "Nxf7", "Kxf7", "Qf3+", "Ke6", "Nc3")
        val best = line(before, -30, "Na5", "Bb5+", "c6", "dxc6", "bxc6")
        val r = Reasons.bad(before, played, listOf(best), listOf(reply), Voice(Side.BLACK))
        val main = r.first { it.kind == ReasonKind.ALLOWS }
        assertTrue(main.text.startsWith("allows Nxf7, which"), main.text)
        assertTrue("queen" in main.text && "rook" in main.text, main.text)
        assertEquals(setOf("Nxf7"), main.moves)
        assertFalse(r.any { "wins the pawn" in it.text }, "$r")
    }

    @Test
    fun `losing the guard names what was guarded`() {
        // The knight on c6 guards e5; ...Na5 lets Nxe5.
        val p = after("e4", "e5", "Nf3", "Nc6", "Bc4", "h6", "O-O")
        val played = San.parse(p, "Na5")
        val reply = line(p.play(played), 120, "Nxe5", "Nxc4", "Nxc4")
        val r = Reasons.bad(p, played, listOf(line(p, -20, "Nf6", "d3")), listOf(reply), Voice(Side.BLACK))
        assertEquals("loses your pawn on e5 to Nxe5, because the knight was guarding it", r.first().text)
    }

    @Test
    fun `a recapture is only a recapture`() {
        val p = after("e4", "d5")
        val take = San.parse(p, "exd5")
        val q = p.play(take)
        assertEquals("takes back on d5", good(q, "Qxd5", prev = p to take).first())
    }

    @Test
    fun `pins and checks are seen`() {
        val p = after("e4", "e6", "d4", "d5", "Nc3")
        assertTrue("pins the knight to the king" in good(p, "Bb4"), "${good(p, "Bb4")}")
    }

    @Test
    fun `board readings`() {
        val p = Position.fromFen("6k1/pp4p1/8/3P4/8/8/P4PPP/4R1K1 w - - 0 1")
        assertTrue(Board.isPassed(p, Squares.parse("d5")))
        assertFalse(Board.isPassed(p, Squares.parse("a2")))
        assertEquals(FileState.OPEN, Board.file(p, 4, Side.WHITE))
        assertEquals(FileState.HALF_OPEN, Board.file(p, 1, Side.WHITE))
        assertTrue(Squares.parse("d5") in Board.isolated(p, Side.WHITE))
    }

    @Test
    fun `nothing is claimed when nothing is found`() {
        val p = Position.fromFen("4k3/8/8/8/8/8/P7/K7 w - - 0 1")
        assertEquals(emptyList(), good(p, "Kb1").filterNot { "king into the game" in it })
    }
}
