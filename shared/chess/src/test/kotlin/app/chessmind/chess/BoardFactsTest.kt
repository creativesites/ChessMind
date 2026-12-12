package app.chessmind.chess

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Positions taken from the approved prototype (docs/design/prototype-v3). */
class BoardFactsTest {

    private fun sq(vararg names: String) = names.map(Squares::parse).sorted()

    @Test
    fun `held move Nd4 in the prototype match - 3 attack, 1 defends`() {
        val start = Position.fromFen("r1bq1rk1/ppp2ppp/2np1n2/2b1p3/2B1P3/2PP1N2/PP3PPP/RNBQ1RK1 w - - 0 7")
        val after = start.play("f3d4")
        val facts = BoardFacts.of(after, Squares.parse("d4"))
        assertEquals(sq("c5", "c6", "e5"), facts.attackers.sorted())
        assertEquals(sq("c3"), facts.defenders.sorted())
        assertFalse(facts.isLoose)
    }

    @Test
    fun `think-it-through position - the b3 bishop is the only loose piece, f2 is attacked but defended`() {
        val p = Position.fromFen("r4rk1/pp3ppp/1q1p4/4p3/2P1P1Q1/PB6/1P3PPP/R4RK1 w - - 0 1")
        assertEquals(sq("b3"), BoardFacts.loosePieces(p, Side.WHITE).map { it.square })
        val f2 = BoardFacts.of(p, Squares.parse("f2"))
        assertEquals(sq("b6"), f2.attackers)
        assertEquals(sq("f1", "g1"), f2.defenders.sorted())
    }

    @Test
    fun `review moment 2 - Ne7+ forks king and queen`() {
        val p = Position.fromFen("r4rk1/pp3ppp/2qpb3/3Np3/4P3/1B6/PPP2PPP/R2Q1RK1 w - - 0 18")
        val move = San.parse(p, "Ne7+")
        val after = p.play(move)
        assertTrue(after.isInCheck())
        assertTrue(Squares.parse("e7") in after.attackers(Squares.parse("c6"), Side.WHITE))
    }

    @Test
    fun `material balance`() {
        assertEquals(0, BoardFacts.materialBalance(Position.START))
        assertEquals(9, BoardFacts.materialBalance(Position.fromFen("4k3/8/8/8/8/8/8/3QK3 w - - 0 1")))
    }
}
