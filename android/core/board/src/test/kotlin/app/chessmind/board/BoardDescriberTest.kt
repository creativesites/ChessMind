package app.chessmind.board

import app.chessmind.chess.Position
import app.chessmind.chess.Side
import app.chessmind.chess.Squares
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BoardDescriberTest {
    @Test
    fun describesStartPosition() {
        val text = BoardDescriber.describe(Position.START)
        assertTrue(text, text.startsWith("Chess board. White to move. White: king e1; queen d1; rooks a1, h1"))
        assertTrue(text, text.contains("Black: king e8"))
        assertTrue(text, text.contains("pawns a7, b7, c7, d7, e7, f7, g7, h7"))
    }

    @Test
    fun mentionsHeldMoveAndThreats() {
        val text = BoardDescriber.describe(
            Position.START,
            marks = listOf(SquareMark(Squares.parse("c6"), MarkKind.Threat), SquareMark(Squares.parse("c3"), MarkKind.Support)),
            ghost = GhostMove(Squares.parse("g1"), Squares.parse("f3")),
        )
        assertTrue(text, text.contains("Considering knight from g1 to f3."))
        assertTrue(text, text.contains("Attackers on c6."))
        assertTrue(text, text.contains("Defenders on c3."))
    }

    @Test
    fun blackOrientationFlipsCells() {
        assertEquals(0 to 7, cellOrigin(Squares.parse("a1"), Side.WHITE))
        assertEquals(7 to 0, cellOrigin(Squares.parse("a1"), Side.BLACK))
        assertEquals(7 to 0, cellOrigin(Squares.parse("h8"), Side.WHITE))
    }
}
