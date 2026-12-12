package app.chessmind.chess

import app.chessmind.chess.uci.Uci
import app.chessmind.chess.uci.UciScore
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UciTest {

    @Test
    fun `parses a multipv info line`() {
        val info = Uci.parseInfo(
            "info depth 12 seldepth 18 multipv 3 score cp -34 nodes 123456 nps 900000 hashfull 12 tbhits 0 time 140 pv e7e5 g1f3 b8c6",
        )!!
        assertEquals(12, info.depth)
        assertEquals(3, info.multiPv)
        assertEquals(UciScore.Cp(-34), info.score)
        assertEquals(listOf("e7e5", "g1f3", "b8c6"), info.pv.map { it.uci() })
        assertEquals(123456L, info.nodes)
        assertEquals(false, info.isBound)
    }

    @Test
    fun `parses mate scores and bounds`() {
        val info = Uci.parseInfo("info depth 5 score mate -2 lowerbound pv h2h3 d8h4")!!
        assertEquals(UciScore.Mate(-2), info.score)
        assertTrue(info.isBound)
    }

    @Test
    fun `ignores lines without a score or pv`() {
        assertNull(Uci.parseInfo("info depth 1 currmove e2e4 currmovenumber 1"))
        assertNull(Uci.parseInfo("info string NNUE evaluation using nn-1a298aa575a0.nnue"))
        assertNull(Uci.parseInfo("readyok"))
    }

    @Test
    fun `parses bestmove`() {
        val b = Uci.parseBestMove("bestmove e7e8q ponder a2a1")!!
        assertEquals("e7e8q", b.move!!.uci())
        assertEquals("a2a1", b.ponder!!.uci())
        assertNull(Uci.parseBestMove("bestmove (none)")!!.move)
    }

    @Test
    fun `mate scores order beyond any centipawn score`() {
        val ordered = listOf(UciScore.Mate(2), UciScore.Mate(5), UciScore.Cp(2500), UciScore.Cp(0), UciScore.Mate(-5), UciScore.Mate(-2))
        assertEquals(ordered, ordered.shuffled(kotlin.random.Random(1)).sortedDescending())
        assertEquals(UciScore.Mate(-3), -UciScore.Mate(3))
    }
}
