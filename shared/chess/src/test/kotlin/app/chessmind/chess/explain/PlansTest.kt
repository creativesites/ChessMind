package app.chessmind.chess.explain

import app.chessmind.chess.Game
import app.chessmind.chess.PieceType
import app.chessmind.chess.Position
import app.chessmind.chess.San
import app.chessmind.chess.Side
import app.chessmind.chess.bot.Candidate
import app.chessmind.chess.review.Phase
import app.chessmind.chess.uci.UciScore
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlansTest {
    private fun line(p: Position, cp: Int, vararg sans: String): Candidate {
        var q = p
        val pv = sans.map { s -> San.parse(q, s).also { q = q.play(it) } }
        return Candidate(pv.first(), UciScore.Cp(cp), 1, pv)
    }

    @Test
    fun `an open file is a plan only when the engine uses it`() {
        val p = Position.fromFen("r4rk1/pp3ppp/2n5/2p1p3/2P1P3/2N5/PP3PPP/R4RK1 w - - 0 15")
        val plan = Plans.of(p, listOf(line(p, 20, "Rad1", "Rad8", "Rd5"))).first { it.kind == PlanKind.OPEN_FILE }
        assertTrue("d-file" in plan.text)
        assertEquals("Rad1", plan.first)
        assertTrue(Plans.of(p, listOf(line(p, 20, "g3", "g6"))).none { it.kind == PlanKind.OPEN_FILE })
    }

    @Test
    fun `the king comes out in the endgame`() {
        val p = Position.fromFen("6k1/pp3ppp/8/8/8/8/PP3PPP/6K1 w - - 0 30")
        assertEquals(Ending.PAWN, Plans.ending(p))
        assertTrue(Plans.of(p, listOf(line(p, 0, "Kf1", "Kf8", "Ke2"))).any { it.kind == PlanKind.ACTIVATE_KING })
        assertNull(Plans.ending(Position.START))
    }

    @Test
    fun `undeveloped pieces come first`() {
        val g = Game.fromSanMoves("e4 e5 Nf3 Nc6 Bc4 Bc5".split(" "))
        val plan = Plans.of(g.position, listOf(line(g.position, 20, "c3", "Nf6", "d3", "d6", "O-O"))).first()
        assertEquals(PlanKind.FINISH_DEVELOPMENT, plan.kind)
        assertTrue("knight on b1" in plan.text && "Then castle" in plan.text, plan.text)
    }

    @Test
    fun `the story remembers what happened and when`() {
        // White gives up the light-squared bishop for a knight on move 4, then castles.
        val g = Game.fromSanMoves("e4 e5 Nf3 Nc6 Bb5 a6 Bxc6 dxc6 O-O Bg4".split(" "))
        val s = GameStory.of(g, Side.WHITE)
        assertEquals(5, s.castled)
        assertEquals(4 to false, s.bishopGone)
        assertEquals(0, s.material)
        assertNull(s.setback)
        assertEquals(Phase.OPENING, s.phase)
        assertTrue(s.copy(phase = Phase.MIDDLEGAME).recall!!.contains("light-squared bishop on move 4"))
    }

    @Test
    fun `winning a queen is remembered and turns the game`() {
        val before = Game.fromSanMoves("e4 e5 Nf3 Qg5".split(" "))
        val after = before.play("Nxg5").play("d6")
        val s = GameStory.of(after, Side.WHITE)
        assertEquals(3 to PieceType.QUEEN, s.gain)
        assertEquals(Turn.AHEAD, GameStory.turn(GameStory.of(Game.fromSanMoves("e4 e5".split(" ")), Side.WHITE), s))
        assertNotNull(s.recall)
        assertNull(GameStory.turn(s, s))
    }
}
