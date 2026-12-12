package app.chessmind.data

import app.chessmind.chess.Side
import java.nio.file.Files
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FileGameRepositoryTest {

    private val dir = Files.createTempDirectory("games").toFile()

    private fun record(id: String, updated: Long, result: String? = null) = GameRecord(
        id = id, opponentId = "marco", playerSide = "w", startedAt = 1, updatedAt = updated,
        moves = listOf("e2e4", "e7e5"), result = result, termination = if (result != null) Termination.RESIGNATION else null,
    )

    @Test
    fun `saves, lists newest first and survives a reload`() = runTest {
        val io = StandardTestDispatcher(testScheduler)
        val repo = FileGameRepository(dir, io)
        repo.save(record("a", 10))
        repo.save(record("b", 20, result = "0-1"))
        assertEquals(listOf("b", "a"), repo.games.first().map { it.id })

        val reloaded = FileGameRepository(dir, io)
        val b = reloaded.get("b")!!
        assertEquals(Termination.RESIGNATION, b.termination)
        assertEquals(GameRecord.Outcome.LOSS, b.outcome)
        assertEquals(listOf("e2e4", "e7e5"), b.toGame().moves.map { it.uci() })
        assertEquals(Side.WHITE, b.toGame().sideToMove)
    }

    @Test
    fun `overwrites a game in place and clears everything`() = runTest {
        val repo = FileGameRepository(dir, StandardTestDispatcher(testScheduler))
        repo.save(record("a", 10))
        repo.save(record("a", 30, result = "1/2-1/2"))
        assertEquals(1, repo.games.first().size)
        assertEquals(GameRecord.Outcome.DRAW, repo.get("a")!!.outcome)
        repo.delete("a")
        assertNull(repo.get("a"))
        repo.save(record("c", 40))
        repo.clear()
        assertTrue(repo.games.first().isEmpty())
        assertTrue(dir.listFiles().isNullOrEmpty())
    }

    @Test
    fun `skips a corrupt file instead of failing`() = runTest {
        dir.resolve("bad.json").writeText("{not json")
        val repo = FileGameRepository(dir, StandardTestDispatcher(testScheduler))
        repo.save(record("ok", 1))
        assertEquals(listOf("ok"), repo.games.first().map { it.id })
    }
}
