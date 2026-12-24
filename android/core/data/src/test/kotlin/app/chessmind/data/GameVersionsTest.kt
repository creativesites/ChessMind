package app.chessmind.data

import app.chessmind.chess.Side
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameVersionsTest {

    private val mate = GameRecord(
        id = "g", opponentId = "marco", playerSide = "w", startedAt = 1, updatedAt = 2,
        moves = listOf("e2e4", "e7e5", "f1c4", "b8c6", "d1h5", "g8f6", "h5f7"),
        result = "1-0", termination = Termination.CHECKMATE, baseMinutes = 10, whiteClockMs = 1_000, hints = 2,
    )

    @Test
    fun `a version shares the earlier moves, starts clean, and remembers where it came from`() {
        val version = mate.branch("v", 4, 9)
        assertEquals(mate.moves.take(4), version.moves)
        assertNull(version.result)
        assertNull(version.whiteClockMs)
        assertEquals(0, version.baseMinutes)
        assertEquals(0, version.hints)
        assertTrue(version.isBranch)
        assertFalse(mate.isBranch)
        assertEquals("Version from move 3", version.versionLabel)

        // A version of a version stays in the same family.
        val again = version.copy(moves = mate.moves.take(6)).branch("w", 5, 10)
        assertEquals("v", again.parentId)
        assertEquals("g", again.familyId)
    }

    @Test
    fun `play can start from any earlier move, but not from a finished position`() {
        val game = mate.toGame()
        assertTrue(game.canBranchAt(0, finished = true))
        assertTrue(game.canBranchAt(6, finished = true))
        assertFalse(game.canBranchAt(7, finished = true)) // checkmate: nothing left to play
        val open = mate.copy(moves = mate.moves.take(4), result = null).toGame()
        assertTrue(open.canBranchAt(2, finished = false))
        assertFalse(open.canBranchAt(4, finished = false)) // that's just the game as it is
    }

    @Test
    fun `it picks up before your move and after theirs`() {
        val game = mate.toGame()
        assertEquals(4, game.branchPoint(4, Side.WHITE))
        assertEquals(6, game.branchPoint(5, Side.WHITE))
    }
}
