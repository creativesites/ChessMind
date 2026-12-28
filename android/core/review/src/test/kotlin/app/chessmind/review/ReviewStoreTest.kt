package app.chessmind.review

import app.chessmind.chess.Move
import app.chessmind.chess.bot.Candidate
import app.chessmind.chess.uci.UciScore
import app.chessmind.data.GameRecord
import app.chessmind.data.Termination
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReviewStoreTest {
    private val dir: File = Files.createTempDirectory("reviews").toFile()

    @Test
    fun aReviewSavedBeforeLinesWereKeptStillLoads() = runTest {
        File(dir, "old.json").writeText(
            """{"gameId":"old","lines":[[{"move":"e2e4","cp":20}],[]],"engine":"Stockfish 19","depth":14,"movetimeMs":140,"createdAt":1,"version":1}""",
        )
        val store = FileReviewStore(dir, Dispatchers.Unconfined)
        val old = assertNotNullAndGet(store.get("old"))
        assertFalse(old.hasLines)
        assertEquals(AnalysisLevel.STANDARD, old.analysisLevel)
        assertTrue(old.lines[0][0].toCandidate(1).pv.isEmpty())
    }

    @Test
    fun linesAndLevelRoundTrip() = runTest {
        val store = FileReviewStore(dir, Dispatchers.Unconfined)
        val pv = "e2e4 e7e5 g1f3 b8c6 f1b5 a7a6 b5a4 g8f6 e1g1 f8e7 f1e1 b7b5".split(' ').map(Move::fromUci)
        val line = StoredLine.of(Candidate(pv[0], UciScore.Cp(31), 1, pv))
        assertEquals(StoredLine.PV_PLIES, line.pv.size)
        store.save(StoredReview("g", listOf(listOf(line), emptyList()), "Stockfish 19", 20, 700, 2, level = AnalysisLevel.DEEP.name))
        val again = FileReviewStore(dir, Dispatchers.Unconfined).all.first().getValue("g")
        assertTrue(again.hasLines)
        assertEquals(AnalysisLevel.DEEP, again.analysisLevel)
        assertEquals(pv.take(StoredLine.PV_PLIES), again.lines[0][0].toCandidate(1).pv)
    }

    @Test
    fun aReviewBuiltFromStoredLinesHasTheOpeningAndKeyMoments() {
        // The Fried Liver with a losing 5...Nxd5 for Black: the review knows the opening and the turning point.
        val uci = listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1c4", "g8f6", "f3g5", "d7d5", "e4d5", "f6d5", "g5f7")
        val cps = listOf(20, -20, 25, -25, 30, -30, 30, -30, 30, -30, 250, -250)
        val best = listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1c4", "g8f6", "f3g5", "d7d5", "e4d5", "c6a5", "g5f7", "e8f7")
        val lines = cps.indices.map { i ->
            buildList {
                add(StoredLine(best[i], cp = cps[i], pv = if (i == 10) listOf("g5f7", "e8f7", "d1f3") else listOf(best[i])))
                if (i == 9) add(StoredLine("f6d5", cp = -250, pv = listOf("f6d5", "g5f7")))
            }
        }
        val record = GameRecord(id = "g", opponentId = "marco", playerSide = "b", startedAt = 0, updatedAt = 0, moves = uci, result = "1-0", termination = Termination.RESIGNATION)
        val review = assertNotNullAndGet(ReviewService.reviewOf(record, StoredReview("g", lines, "Stockfish 19", 14, 150, 1)))
        assertEquals("C57", review.opening.opening?.eco)
        assertEquals(9, review.biggestSwing?.ply)
        assertEquals(Move.fromUci("g5f7"), review.notes[9].reply)

        val report = LearningReports.of(ReviewedGame(record, review), emptyList())
        // Nothing hangs after 5...Nxd5; it walks into a fork.
        assertEquals(Skill.TACTICS, report.weakness)
        assertEquals(9, report.weaknessPly)
        assertNotNull(report.thinkingError)
        assertTrue(report.didWell.isNotEmpty())
    }

    private fun <T : Any> assertNotNullAndGet(v: T?): T {
        assertNotNull(v)
        return v!!
    }
}
