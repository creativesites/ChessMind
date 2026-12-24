package app.chessmind.feature.match

import app.chessmind.chess.Position
import app.chessmind.chess.San
import app.chessmind.chess.Side
import app.chessmind.chess.Squares
import app.chessmind.chess.review.MoveQuality
import app.chessmind.chess.uci.UciScore
import app.chessmind.model.CoachLevel
import app.chessmind.model.CoachPersona
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MoveCommentaryTest {

    private fun judged(fen: String, san: String, best: String = san, cp: Int = 0, bestCp: Int = cp, ply: Int = 30, reply: String? = null): JudgedMove {
        val before = Position.fromFen(fen)
        val move = San.parse(before, san)
        return JudgedMove(
            before = before, move = move, best = San.parse(before, best), bestScore = UciScore.Cp(bestCp), score = UciScore.Cp(cp),
            reply = reply?.let { San.parse(before.play(move), it) }, ply = ply,
        )
    }

    private val italian = "r1bq1rk1/ppp2ppp/2np1n2/2b1p3/2B1P3/2PP1N2/PP3PPP/RNBQ1RK1 w - - 0 7"

    @Test
    fun `an ordinary move gets no comment`() {
        assertNull(MoveCommentary.yours(judged(italian, "h3", best = "Re1", cp = 20, bestCp = 30), CoachLevel.GUIDED, "Marco"))
    }

    @Test
    fun `leaving a piece loose is named, counted and drawn`() {
        val remark = MoveCommentary.yours(judged(italian, "Nd4", best = "Re1", cp = -260, bestCp = 30, reply = "exd4"), CoachLevel.GUIDED, "Marco")!!
        assertEquals("hangs", remark.key)
        assertEquals(MoveQuality.BLUNDER, remark.quality)
        assertEquals(3, remark.priority)
        assertEquals("**Nd4** leaves your knight on d4 [c]loose[/c]: 3 attackers, 1 defender.", remark.text)
        assertEquals(3, remark.overlay.arrows.size)
    }

    @Test
    fun `finding the only good move is praised`() {
        val move = judged(italian, "Re1", cp = 40).copy(secondScore = UciScore.Cp(-300))
        assertEquals(MoveQuality.GREAT, MoveCommentary.quality(move))
        // Taking straight back is obvious, however forced.
        assertEquals(MoveQuality.BEST, MoveCommentary.quality(move.copy(retakes = true)))
    }

    @Test
    fun `their threat is pointed out, without the squares on Subtle`() {
        // ...e4 attacks the knight on f3.
        val fen = "rnbqkbnr/pppp1ppp/8/4p3/8/5N2/PPPPPPPP/RNBQKB1R b KQkq - 0 2"
        val move = judged(fen, "e4", ply = 4)
        val guided = MoveCommentary.theirs(move, CoachLevel.GUIDED, "Marco")!!
        assertTrue(guided.text, guided.text.contains("threatens your knight[/c] on f3"))
        val subtle = MoveCommentary.theirs(move, CoachLevel.SUBTLE, "Marco")!!
        assertEquals("themThreatSubtle", subtle.key)
        assertTrue(subtle.overlay.arrows.isEmpty())
    }

    @Test
    fun `loose pieces are those the other side can win material from`() {
        val position = Position.fromFen(italian)
        val after = position.play(San.parse(position, "Nd4"))
        assertEquals(listOf("d4"), MoveCommentary.hanging(after, Side.WHITE).map { Squares.name(it.square) })
        assertTrue(MoveCommentary.hanging(position, Side.WHITE).isEmpty())
    }

    @Test
    fun `each personality says it in its own words and keeps the facts`() {
        val vars = mapOf("san" to "Nd4", "piece" to "knight", "square" to "d4", "attackers" to "3", "defenders" to "1")
        val plain = "plain"
        assertEquals(plain, CoachVoice.line(CoachPersona.SAGE, "hangs", plain, vars))
        for (persona in listOf(CoachPersona.VEX, CoachPersona.PIP, CoachPersona.OTTO)) {
            val line = CoachVoice.line(persona, "hangs", plain, vars)
            assertNotEquals(plain, line)
            assertTrue(line, line.contains("d4") && !line.contains("{"))
        }
        // A line it can't fill falls back to the plain one.
        assertEquals(plain, CoachVoice.line(CoachPersona.VEX, "hangs", plain))
    }
}
