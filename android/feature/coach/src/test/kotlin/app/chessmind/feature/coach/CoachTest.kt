package app.chessmind.feature.coach

import androidx.lifecycle.SavedStateHandle
import app.chessmind.chess.Move
import app.chessmind.chess.Position
import app.chessmind.chess.Side
import app.chessmind.chess.Squares
import app.chessmind.chess.bot.Candidate
import app.chessmind.chess.uci.UciScore
import app.chessmind.data.GameRecord
import app.chessmind.review.DrillStore
import app.chessmind.review.ReviewService
import app.chessmind.review.ReviewStore
import app.chessmind.review.SavedPosition
import app.chessmind.review.Skill
import app.chessmind.review.StoredReview
import app.chessmind.testing.FakeEngineGateway
import app.chessmind.testing.FakeGameRepository
import app.chessmind.testing.FakeUserPreferencesRepository
import app.chessmind.testing.MainDispatcherRule
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class MemoryReviewStore : ReviewStore {
    val map = MutableStateFlow<Map<String, StoredReview>>(emptyMap())
    override val all = map
    override suspend fun get(gameId: String) = map.value[gameId]
    override suspend fun save(review: StoredReview) { map.value = map.value + (review.gameId to review) }
    override suspend fun clear() { map.value = emptyMap() }
}

class MemoryDrillStore(initial: List<SavedPosition> = emptyList()) : DrillStore {
    val list = MutableStateFlow(initial)
    override val saved = list.map { it }
    override suspend fun save(position: SavedPosition) { if (list.value.none { it.gameId == position.gameId && it.ply == position.ply }) list.value = listOf(position) + list.value }
    override suspend fun update(position: SavedPosition) { list.value = list.value.map { if (it.id == position.id) position else it } }
    override suspend fun clear() { list.value = emptyList() }
}

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class CoachTest {
    @get:Rule val main = MainDispatcherRule()

    private fun sq(n: String) = Squares.parse(n)

    /** The prototype's drill: Black's queen on b6 eyes the bishop on b3, which nothing defends. */
    private val fen = "r4rk1/pp3ppp/1q1p4/4p3/2P1P1Q1/PB6/1P3PPP/R4RK1 w - - 0 1"

    @Test
    fun `a loose piece is attacked and undefended`() {
        val loose = ThinkQueue.loose(Position.fromFen(fen), Side.WHITE)
        assertTrue(sq("b3") in loose)
        assertFalse(sq("g4") in loose)
    }

    @Test
    fun `opponent scores put the hardest match-up first`() {
        fun g(id: String, opp: String, result: String) = GameRecord(id = id, opponentId = opp, playerSide = "w", startedAt = 0, updatedAt = 0, result = result)
        val scores = CoachTabCopy.opponentScores(listOf(g("1", "marco", "0-1"), g("2", "marco", "1/2-1/2"), g("3", "ada", "1-0")))
        assertEquals(listOf("marco", "ada"), scores.map { it.opponentId })
        assertEquals(0.25f, scores[0].score, 0.001f)
        assertEquals("Goal: no loose pieces in 3 of your next 5 games. Two done.", CoachTabCopy.goal(Skill.PIECE_SAFETY, 2, 3, 5))
    }

    @Test
    fun `think it through walks scan, candidates, check and commit`() = runTest(main.dispatcher) {
        val drill = SavedPosition("d1", "g1", 46, fen, "w", "tomasz", "g4g5", "b3c2", Skill.PIECE_SAFETY.name, 0)
        val drills = MemoryDrillStore(listOf(drill))
        val engine = FakeEngineGateway().apply {
            respondPosition = { p ->
                when {
                    p.toFen() == Position.fromFen(fen).toFen() -> listOf(Candidate(Move.fromUci("b3c2"), UciScore.Cp(40), 1))
                    p.pieceAt(sq("b3")) == null -> listOf(Candidate(Move.fromUci("b6f2"), UciScore.Cp(-30), 1)) // after Bc2
                    else -> listOf(Candidate(Move.fromUci("b6b3"), UciScore.Cp(300), 1)) // after Qg5: Qxb3
                }
            }
        }
        val service = ReviewService(MemoryReviewStore(), FakeGameRepository(), engine, TestScope(main.dispatcher))
        val vm = ThinkViewModel(SavedStateHandle(mapOf("skill" to Skill.PIECE_SAFETY.name)), drills, service, engine, FakeUserPreferencesRepository())
        advanceUntilIdle()

        assertEquals(DrillStep.SCAN, vm.state.value.step)
        assertFalse(vm.state.value.scanDone)
        vm.tap(sq("b3"))
        assertTrue(vm.state.value.scanDone)
        assertNotNull(vm.state.value.callout)

        vm.toCandidates()
        vm.candidate(Move.fromUci("g4g5"))
        vm.candidate(Move.fromUci("b3c2"))
        vm.check()
        advanceUntilIdle()
        val checks = vm.state.value.checks
        assertEquals(listOf(false, true), checks.map { it.ok })
        assertEquals("Qxb3", checks[0].replySan)
        assertEquals(Move.fromUci("b3c2"), vm.state.value.pick)

        vm.commit()
        advanceUntilIdle()
        assertEquals(DrillStep.COMMIT, vm.state.value.step)
        val saved = drills.list.value.single()
        assertEquals(1, saved.attempts)
        assertNotNull(saved.solvedAt)
        assertEquals(1, saved.streak)
    }

    @Test
    fun `solved positions come back after 1, 3, 7 and 21 days, and first`() {
        val day = 86_400_000L
        var p = SavedPosition("d1", "g1", 46, fen, "w", "tomasz", "g4g5", "b3c2", Skill.PIECE_SAFETY.name, 0)
        var now = 0L
        for (days in listOf(1, 3, 7, 21)) {
            p = p.attempted(true, now)
            assertFalse(p.isDue(now + days * day - 1))
            now += days * day
            assertTrue(p.isDue(now))
        }
        p = p.attempted(true, now)
        assertFalse(p.isDue(now + 1000 * day)) // learned
        val failed = p.attempted(false, now)
        assertTrue(failed.isDue(now) && failed.streak == 0)

        val fresh = p.copy(id = "new", solvedAt = null, dueAt = null, streak = 0)
        val back = p.copy(id = "back", solvedAt = 0, dueAt = day, streak = 1)
        val later = p.copy(id = "later", solvedAt = 0, dueAt = 9 * day, streak = 1)
        assertEquals(listOf("back", "new"), ThinkQueue.build(null, listOf(fresh, back, later), emptyList(), now = 2 * day).map { it.id })
    }
}
