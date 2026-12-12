package app.chessmind.chess

import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource
import kotlin.test.assertEquals

/**
 * Perft: count leaf nodes of the legal move tree. Reference numbers are the standard
 * published values (Chess Programming Wiki "Perft Results").
 */
class PerftTest {

    data class Case(val name: String, val fen: String, val counts: List<Long>, val deepFrom: Int) {
        override fun toString() = name
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("cases")
    fun perft(case: Case) {
        val position = Position.fromFen(case.fen)
        case.counts.forEachIndexed { i, expected ->
            val depth = i + 1
            if (depth >= case.deepFrom) assumeTrue(System.getProperty("perft.deep") == "true", "deep perft skipped")
            assertEquals(expected, perft(position, depth), "${case.name} depth $depth")
        }
    }

    private fun perft(position: Position, depth: Int): Long {
        val moves = position.legalMoves()
        if (depth == 1) return moves.size.toLong()
        return moves.sumOf { perft(position.play(it), depth - 1) }
    }

    companion object {
        @JvmStatic
        fun cases() = listOf(
            Case("start", Position.START_FEN, listOf(20, 400, 8_902, 197_281, 4_865_609), deepFrom = 5),
            Case("kiwipete", "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1", listOf(48, 2_039, 97_862, 4_085_603), deepFrom = 4),
            Case("position3", "8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - - 0 1", listOf(14, 191, 2_812, 43_238, 674_624), deepFrom = 6),
            Case("position4", "r3k2r/Pppp1ppp/1b3nbN/nP6/BBP1P3/q4N2/Pp1P2PP/R2Q1RK1 w kq - 0 1", listOf(6, 264, 9_467, 422_333), deepFrom = 4),
            Case("position4-mirrored", "r2q1rk1/pP1p2pp/Q4n2/bbp1p3/Np6/1B3NBn/pPPP1PPP/R3K2R b KQ - 0 1", listOf(6, 264, 9_467, 422_333), deepFrom = 4),
            Case("position5", "rnbq1k1r/pp1Pbppp/2p5/8/2B5/8/PPP1NnPP/RNBQK2R w KQ - 1 8", listOf(44, 1_486, 62_379, 2_103_487), deepFrom = 4),
            Case("position6", "r4rk1/1pp1qppp/p1np1n2/2b1p1B1/2B1P1b1/P1NP1N2/1PP1QPPP/R4RK1 w - - 0 10", listOf(46, 2_079, 89_890, 3_894_594), deepFrom = 4),
        )
    }
}
