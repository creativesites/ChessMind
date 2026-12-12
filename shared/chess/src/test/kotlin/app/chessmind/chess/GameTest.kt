package app.chessmind.chess

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GameTest {

    private val knightDance = listOf("Nf3", "Nf6", "Ng1", "Ng8")

    @Test
    fun `threefold is claimable and fivefold ends the game`() {
        var g = Game()
        repeat(2) { g = knightDance.fold(g) { acc, m -> acc.play(m) } }
        assertEquals(3, g.repetitionCount())
        assertTrue(g.canClaimThreefold)
        assertEquals(GameStatus.Ongoing, g.status)
        repeat(2) { g = knightDance.fold(g) { acc, m -> acc.play(m) } }
        assertEquals(GameStatus.FivefoldRepetition, g.status)
        assertEquals(GameResult.DRAW, g.status.result)
    }

    @Test
    fun `fifty and seventy-five move rules`() {
        val fifty = Game(Position.fromFen("4k3/8/8/8/8/8/8/R3K3 w - - 100 80"))
        assertTrue(fifty.canClaimFiftyMoves)
        assertEquals(GameStatus.Ongoing, fifty.status)
        val seventyFive = Game(Position.fromFen("4k3/8/8/8/8/8/8/R3K3 w - - 150 100"))
        assertEquals(GameStatus.SeventyFiveMoveRule, seventyFive.status)
    }

    @Test
    fun `insufficient material`() {
        listOf("8/8/4k3/8/8/4K3/8/8 w - - 0 1", "8/8/4k3/8/8/4KN2/8/8 w - - 0 1", "8/8/2b1k3/8/8/4KB2/8/8 w - - 0 1")
            .forEach { assertEquals(GameStatus.InsufficientMaterial, Game(Position.fromFen(it)).status, it) }
        // Bishops on opposite colours can still mate.
        assertEquals(GameStatus.Ongoing, Game(Position.fromFen("8/8/1b2k3/8/8/4KB2/8/8 w - - 0 1")).status)
        assertFalse(Position.fromFen("8/8/4k3/8/8/4KR2/8/8 w - - 0 1").hasInsufficientMatingMaterial(Side.WHITE))
        assertTrue(Position.fromFen("8/8/4k3/8/8/4KR2/8/8 w - - 0 1").hasInsufficientMatingMaterial(Side.BLACK))
    }

    @Test
    fun `undo restores earlier positions`() {
        val g = Game().play("e4").play("e5").play("Nf3")
        val back = g.undo(2)
        assertEquals(1, back.plyCount)
        assertEquals(Game().play("e4").position, back.position)
    }

    @Test
    fun `PGN export`() {
        val pgn = Pgn.export(Game.fromSanMoves(listOf("f3", "e5", "g4", "Qh4#")), mapOf("White" to "Dana", "Black" to "Marco Reyes"))
        assertTrue(pgn.contains("[Result \"0-1\"]"))
        assertTrue(pgn.trimEnd().endsWith("1. f3 e5 2. g4 Qh4# 0-1"), pgn)
        val fromBlack = Pgn.export(Game(Position.fromFen("4k3/8/8/8/8/8/4p3/4K3 b - - 0 40")).play("Kd7"))
        assertTrue(fromBlack.contains("40... Kd7 *"), fromBlack)
        assertTrue(fromBlack.contains("[FEN \"4k3/8/8/8/8/8/4p3/4K3 b - - 0 40\"]"))
    }
}
