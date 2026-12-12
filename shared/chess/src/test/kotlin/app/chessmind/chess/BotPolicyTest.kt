package app.chessmind.chess

import app.chessmind.chess.bot.BotConfig
import app.chessmind.chess.bot.BotPolicy
import app.chessmind.chess.bot.BotStyle
import app.chessmind.chess.bot.Candidate
import app.chessmind.chess.uci.UciScore
import kotlin.random.Random
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BotPolicyTest {

    private fun cands(position: Position, vararg scored: Pair<String, UciScore>) =
        scored.mapIndexed { i, (san, score) -> Candidate(San.parse(position, san), score, i + 1) }

    @Test
    fun `takes a mate in one almost always`() {
        // Scholar's mate pattern: Qxf7#.
        val p = Game.fromSanMoves("e4 e5 Bc4 Nc6 Qh5 Nf6".split(" ")).position
        val c = cands(p, "Qxf7#" to UciScore.Mate(1), "Qe2" to UciScore.Cp(40), "d3" to UciScore.Cp(30))
        val config = BotConfig.creative
        val found = (0 until 1000).count { BotPolicy.choose(p, c, config, Random(it)).move.uci() == "h5f7" }
        assertTrue(found > 900, "found mate $found/1000")
    }

    @Test
    fun `never plays a gross blunder outside a lapse`() {
        val p = Position.START
        val c = cands(p, "e4" to UciScore.Cp(30), "d4" to UciScore.Cp(25), "g4" to UciScore.Cp(-900))
        val config = BotConfig.aggressor.copy(blunderChance = 0.0)
        repeat(2000) { seed -> assertTrue(BotPolicy.choose(p, c, config, Random(seed)).move.uci() != "g2g4") }
    }

    @Test
    fun `lower-rated bots make more and bigger inaccuracies`() {
        val p = Game.fromSanMoves("e4 e5 Nf3 Nc6 Bc4 Bc5 c3 Nf6 d3 d6 O-O O-O".split(" ")).position
        val c = cands(
            p,
            "Re1" to UciScore.Cp(35), "Nbd2" to UciScore.Cp(28), "h3" to UciScore.Cp(10),
            "a4" to UciScore.Cp(-20), "Bg5" to UciScore.Cp(-60), "b4" to UciScore.Cp(-150),
        )
        fun meanLoss(config: BotConfig) = (0 until 3000).map { BotPolicy.choose(p, c, config, Random(it)).lossCp }.average()
        val neutral = BotStyle()
        val low = meanLoss(BotConfig.defender.copy(style = neutral))
        val high = meanLoss(BotConfig.creative.copy(style = neutral))
        assertTrue(low > high, "1100 loss $low should exceed 1300 loss $high")
    }

    @Test
    fun `style re-ranks only among close moves`() {
        // Italian, White to move: Bxf7+ is a check and a capture but loses material; Ng5 and d3 are close.
        val p = Game.fromSanMoves("e4 e5 Nf3 Nc6 Bc4 Nf6".split(" ")).position
        val c = cands(p, "d3" to UciScore.Cp(30), "Ng5" to UciScore.Cp(25), "Bxf7+" to UciScore.Cp(-180))
        fun share(config: BotConfig, uci: String) =
            (0 until 3000).count { BotPolicy.choose(p, c, config, Random(it)).move.uci() == uci } / 3000.0
        val calm = BotConfig.aggressor.copy(style = BotStyle(), blunderChance = 0.0)
        val aggressive = BotConfig.aggressor.copy(blunderChance = 0.0)
        assertTrue(share(aggressive, "f3g5") > share(calm, "f3g5"), "Aggressor should prefer Ng5 (toward the king)")
        assertTrue(share(aggressive, "c4f7") < 0.2, "Style must not make a 2-pawn loss a habit")
    }

    @Test
    fun `is deterministic for a seed`() {
        val p = Position.START
        val c = cands(p, "e4" to UciScore.Cp(30), "d4" to UciScore.Cp(28), "Nf3" to UciScore.Cp(25), "c4" to UciScore.Cp(20))
        val a = (0 until 50).map { BotPolicy.choose(p, c, BotConfig.tactician, Random(it)).move }
        val b = (0 until 50).map { BotPolicy.choose(p, c, BotConfig.tactician, Random(it)).move }
        assertEquals(a, b)
    }

    @Test
    fun `think time is quick when forced and bounded by the clock`() {
        val forced = Position.fromFen("7k/8/8/8/8/8/6q1/7K w - - 0 40")
        assertEquals(450L, BotPolicy.thinkTimeMs(forced, emptyList(), null, Random(1)))
        val p = Position.START
        val c = listOf(Candidate(Move.fromUci("e2e4"), UciScore.Cp(30), 1))
        assertTrue(BotPolicy.thinkTimeMs(p, c, null, Random(2), remainingClockMs = 5000) <= 250)
    }
}
