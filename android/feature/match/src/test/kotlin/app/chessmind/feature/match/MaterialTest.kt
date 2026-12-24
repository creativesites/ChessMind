package app.chessmind.feature.match

import app.chessmind.chess.Game
import app.chessmind.chess.PieceType
import app.chessmind.chess.Position
import app.chessmind.chess.San
import app.chessmind.chess.Side
import org.junit.Assert.assertEquals
import org.junit.Test

class MaterialTest {

    private fun play(vararg sans: String, fen: String? = null): Game =
        sans.fold(Game(fen?.let(Position::fromFen) ?: Position.START)) { game, san -> game.play(San.parse(game.position, san)) }

    @Test
    fun `an untouched board has nothing taken and no lead`() {
        assertEquals(Material(), Material.of(play("e4", "e5")))
    }

    @Test
    fun `captures are listed by who took them, and only the side ahead shows a score`() {
        val material = Material.of(play("e4", "d5", "exd5", "Qxd5", "Nc3", "Qxg2", "Bxg2"))
        assertEquals(listOf(PieceType.PAWN, PieceType.QUEEN), material.takenBy(Side.WHITE))
        assertEquals(listOf(PieceType.PAWN, PieceType.PAWN), material.takenBy(Side.BLACK))
        assertEquals(8, material.lead(Side.WHITE))
        assertEquals(0, material.lead(Side.BLACK))
    }

    @Test
    fun `a promotion counts towards the score`() {
        val material = Material.of(play("a8=Q", fen = "7k/P7/8/8/8/8/8/K7 w - - 0 1"))
        assertEquals(9, material.lead(Side.WHITE))
    }
}
