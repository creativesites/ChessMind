package app.chessmind.feature.review

import androidx.lifecycle.SavedStateHandle
import app.chessmind.chess.Side
import app.chessmind.chess.review.Importance
import app.chessmind.data.GameRecord
import app.chessmind.data.Termination
import app.chessmind.review.DrillStore
import app.chessmind.review.ReviewService
import app.chessmind.review.ReviewStore
import app.chessmind.review.SavedPosition
import app.chessmind.review.StoredLine
import app.chessmind.review.StoredReview
import app.chessmind.testing.FakeAiCoach
import app.chessmind.testing.FakeEngineGateway
import app.chessmind.testing.FakeGameRepository
import app.chessmind.testing.FakeUserPreferencesRepository
import app.chessmind.testing.MainDispatcherRule
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The guided review: key moments or every move, asking first at the player's own mistakes. */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class GuidedReviewTest {
    @get:Rule val main = MainDispatcherRule(StandardTestDispatcher())

    private class Reviews(vararg r: StoredReview) : ReviewStore {
        override val all = MutableStateFlow(r.associateBy { it.gameId })
        override suspend fun get(gameId: String) = all.value[gameId]
        override suspend fun save(review: StoredReview) { all.value += review.gameId to review }
        override suspend fun clear() { all.value = emptyMap() }
    }

    private class Drills : DrillStore {
        override val saved = MutableStateFlow<List<SavedPosition>>(emptyList())
        override suspend fun save(position: SavedPosition) { saved.value += position }
        override suspend fun update(position: SavedPosition) = Unit
        override suspend fun clear() = Unit
    }

    private val drills = Drills()

    // The Fried Liver: Black's 5...Nxd5 (ply 9) loses the thread to 6.Nxf7.
    private val uci = listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1c4", "g8f6", "f3g5", "d7d5", "e4d5", "f6d5", "g5f7")
    private val cps = listOf(20, -20, 25, -25, 30, -30, 30, -30, 30, -30, 250, -250)
    private val best = listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1c4", "g8f6", "f3g5", "d7d5", "e4d5", "c6a5", "g5f7", "e8f7")

    private suspend fun TestScope.vm(): ReviewViewModel {
        val lines = cps.indices.map { i ->
            buildList {
                add(StoredLine(best[i], cp = cps[i], pv = if (i == 10) listOf("g5f7", "e8f7", "d1f3") else listOf(best[i])))
                if (i == 9) add(StoredLine("f6d5", cp = -250, pv = listOf("f6d5", "g5f7", "e8f7", "d1f3")))
            }
        }
        val games = FakeGameRepository()
        games.save(GameRecord(id = "g", opponentId = "marco", playerSide = "b", startedAt = 0, updatedAt = 0, moves = uci, result = "1-0", termination = Termination.RESIGNATION))
        val engine = FakeEngineGateway()
        val service = ReviewService(Reviews(StoredReview("g", lines, "Stockfish 19", 14, 150, 1)), games, engine, this)
        val vm = ReviewViewModel(SavedStateHandle(mapOf("gameId" to "g")), games, service, drills, FakeUserPreferencesRepository(), FakeAiCoach(false), engine)
        backgroundScope.launch { vm.state.collect {} }
        runCurrent()
        return vm
    }

    private fun TestScope.settle() {
        advanceTimeBy(5_000)
        runCurrent()
    }

    @Test
    fun `Next goes from one key moment to the next, asks at the player's mistake and ends with a lesson`() = runTest(main.dispatcher) {
        val vm = vm()
        val s = vm.state.value
        assertEquals(Side.BLACK, s.player)
        assertEquals(ReviewStage.START, s.stage)
        assertTrue(s.stops.any { it.ply == 9 && it.key != null })

        vm.start()
        settle()
        val seen = mutableListOf(vm.state.value.browse)
        while (vm.state.value.stage != ReviewStage.FINISH && seen.size < 12) {
            if (vm.state.value.browse == 9) {
                val retry = vm.state.value.retry!!
                assertTrue(retry.asked)
                vm.answer()
                runCurrent()
                assertNull(vm.state.value.retry)
            }
            vm.next()
            settle()
            if (vm.state.value.stage != ReviewStage.FINISH) seen += vm.state.value.browse
        }
        assertEquals(s.stops.map { it.ply }, seen)
        assertEquals(ReviewStage.FINISH, vm.state.value.stage)
        // The position behind the lesson is kept for practice.
        assertEquals(9, drills.saved.value.single().ply)
    }

    @Test
    fun `every move steps one by one and keeps the place when switching`() = runTest(main.dispatcher) {
        val vm = vm()
        vm.start(ReviewMode.EVERY)
        settle()
        assertEquals(0, vm.state.value.browse)
        vm.next(); settle()
        vm.next(); settle()
        assertEquals(2, vm.state.value.browse)
        vm.previous(); settle()
        assertEquals(1, vm.state.value.browse)
        vm.mode(ReviewMode.KEY)
        runCurrent()
        assertEquals(1, vm.state.value.browse)
        vm.next(); settle()
        assertEquals(vm.state.value.stops.first { it.ply > 1 }.ply, vm.state.value.browse)
        vm.jump(0); settle()
        vm.previous(); settle()
        assertEquals(ReviewStage.START, vm.state.value.stage)
    }

    @Test
    fun `every move has words, and the mistake says why`() = runTest(main.dispatcher) {
        val vm = vm()
        for (ply in uci.indices) {
            vm.jump(ply)
            settle()
            val copy = assertNotNullAndGet(vm.state.value.moveCopy())
            assertTrue(copy.text.isNotBlank())
        }
        vm.jump(9)
        settle()
        val mistake = vm.state.value.moveCopy()!!
        assertTrue(mistake.text, mistake.mine && mistake.hasReason && mistake.text.contains("Nxf7"))
        assertTrue(mistake.betterLabel, mistake.betterLabel!!.contains("Na5"))
    }

    @Test
    fun `stops are the big moments of both sides and the start of each chapter`() = runTest(main.dispatcher) {
        val s = vm().state.value
        val keys = s.review!!.keyMoments.filter { it.importance != Importance.INFO }.map { it.ply }
        assertTrue(s.stops.map { it.ply }.containsAll(keys))
        assertEquals(s.stops.map { it.ply }.sorted().distinct(), s.stops.map { it.ply })
        assertTrue(s.stops.any { it.chapter != null })
    }

    private fun <T : Any> assertNotNullAndGet(v: T?): T {
        assertNotNull(v)
        return v!!
    }
}
