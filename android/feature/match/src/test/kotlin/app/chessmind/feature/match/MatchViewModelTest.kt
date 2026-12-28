package app.chessmind.feature.match

import androidx.lifecycle.SavedStateHandle
import app.chessmind.chess.Game
import app.chessmind.chess.GameResult
import app.chessmind.chess.Move
import app.chessmind.chess.San
import app.chessmind.chess.Side
import app.chessmind.data.GameRecord
import app.chessmind.data.GameRecord.Outcome
import app.chessmind.data.Termination
import app.chessmind.engine.EngineUnavailableException
import app.chessmind.model.UserPreferences
import app.chessmind.testing.FakeAuthRepository
import app.chessmind.testing.FakeEngineGateway
import app.chessmind.testing.FakeGameRepository
import app.chessmind.testing.FakeUserPreferencesRepository
import app.chessmind.testing.MainDispatcherRule
import kotlin.random.Random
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

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class MatchViewModelTest {
    @get:Rule val main = MainDispatcherRule(StandardTestDispatcher())

    private val engine = FakeEngineGateway()
    private val games = FakeGameRepository()
    private val lessons = app.chessmind.testing.FakeLessonStore()
    private val memory = app.chessmind.testing.FakeCoachMemory()
    private val prefs = FakeUserPreferencesRepository(UserPreferences(onboardingComplete = true, seedRating = 1180))
    private val auth = FakeAuthRepository()
    private val ai = app.chessmind.testing.FakeAiCoach()

    private fun TestScope.vm(vararg args: Pair<String, Any?>): MatchViewModel {
        val env = object : MatchEnvironment {
            override fun elapsedMs() = testScheduler.currentTime
            override fun wallMs() = 1_700_000_000_000 + testScheduler.currentTime
            override fun random() = Random(7)
            override fun newId() = "game-1"
        }
        val defaults = mapOf<String, Any?>("opponentId" to "marco", "baseMinutes" to 0, "incrementSeconds" to 0, "side" to "WHITE")
        return MatchViewModel(SavedStateHandle(defaults + args), engine, games, prefs, auth, env, ai, lessons, memory)
    }

    private fun TestScope.startPlaying(vm: MatchViewModel) {
        runCurrent()
        assertEquals(MatchPhase.VERSUS, vm.state.value.phase)
        advanceTimeBy(MatchViewModel.VERSUS_MS + 1)
        runCurrent()
    }

    /** Plays a move and lets the coach's check run (moves the engine hasn't cleared are checked before they're played). */
    private fun TestScope.play(vm: MatchViewModel, san: String) {
        vm.onPlayerMove(San.parse(vm.state.value.game.position, san))
        runCurrent()
    }

    @Test
    fun `player moves, the bot answers and the game is saved`() = runTest(main.dispatcher) {
        val vm = vm()
        startPlaying(vm)
        assertEquals(MatchPhase.PLAYING, vm.state.value.phase)
        assertTrue(vm.state.value.isPlayersTurn)

        play(vm, "e4")
        assertTrue(vm.state.value.thinking)
        assertEquals(listOf("e4"), vm.state.value.sans)
        advanceTimeBy(8_000)
        runCurrent()

        val s = vm.state.value
        assertEquals(2, s.game.plyCount)
        assertEquals(false, s.thinking)
        assertTrue(s.isPlayersTurn)
        val saved = games.saved.value["game-1"]!!
        assertEquals(2, saved.moves.size)
        assertNull(saved.result)
        assertEquals("marco", saved.opponentId)
    }

    @Test
    fun `with confirm moves on, a move waits until it is confirmed`() = runTest(main.dispatcher) {
        prefs.state.value = prefs.state.value.copy(confirmMoves = true)
        val vm = vm()
        startPlaying(vm)
        play(vm, "e4")
        assertEquals(0, vm.state.value.game.plyCount)
        assertEquals(Move.fromUci("e2e4"), vm.state.value.pendingMove)
        play(vm, "d4") // changing your mind replaces it
        assertEquals(Move.fromUci("d2d4"), vm.state.value.confirming)
        vm.cancelConfirm()
        assertEquals(null, vm.state.value.confirming)
        play(vm, "e4")
        vm.confirmMove()
        runCurrent()
        assertEquals(listOf("e4"), vm.state.value.sans)
        assertEquals(null, vm.state.value.confirming)
    }

    @Test
    fun `ignores moves out of turn and illegal moves`() = runTest(main.dispatcher) {
        val vm = vm()
        startPlaying(vm)
        vm.onPlayerMove(Move.fromUci("e2e5"))
        assertEquals(0, vm.state.value.game.plyCount)
        play(vm, "d4")
        vm.onPlayerMove(Move.fromUci("e2e4")) // bot is thinking
        assertEquals(1, vm.state.value.game.plyCount)
    }

    @Test
    fun `as Black the bot opens`() = runTest(main.dispatcher) {
        val vm = vm("side" to "BLACK")
        startPlaying(vm)
        assertEquals(Side.BLACK, vm.state.value.playerSide)
        assertEquals(Side.BLACK, vm.state.value.orientation)
        advanceTimeBy(8_000)
        runCurrent()
        assertEquals(1, vm.state.value.game.plyCount)
        assertTrue(vm.state.value.isPlayersTurn)
    }

    @Test
    fun `takeback after the bot replied restores the player's position`() = runTest(main.dispatcher) {
        val vm = vm()
        startPlaying(vm)
        play(vm, "e4")
        advanceTimeBy(8_000)
        runCurrent()
        vm.takeBack()
        runCurrent()
        assertEquals(0, vm.state.value.game.plyCount)
        assertEquals(1, vm.state.value.takebacks)
        assertTrue(vm.state.value.isPlayersTurn)
    }

    @Test
    fun `takeback while the bot thinks cancels its move`() = runTest(main.dispatcher) {
        val vm = vm()
        startPlaying(vm)
        play(vm, "e4")
        vm.takeBack()
        advanceTimeBy(8_000)
        runCurrent()
        assertEquals(0, vm.state.value.game.plyCount)
        assertTrue(vm.state.value.isPlayersTurn)
    }

    @Test
    fun `resigning ends the game as a loss and shows game over`() = runTest(main.dispatcher) {
        val vm = vm()
        startPlaying(vm)
        play(vm, "e4")
        advanceTimeBy(8_000)
        runCurrent()
        vm.resign()
        assertEquals(MatchOutcome(GameResult.BLACK_WINS, Termination.RESIGNATION, Outcome.LOSS), vm.state.value.outcome)
        advanceTimeBy(MatchViewModel.OVER_DELAY_MS + 1)
        runCurrent()
        assertEquals(MatchPhase.OVER, vm.state.value.phase)
        assertEquals("0-1", games.saved.value["game-1"]!!.result)
    }

    @Test
    fun `resumes a saved game and recognises checkmate`() = runTest(main.dispatcher) {
        val game = Game.fromSanMoves("e4 e5 Bc4 Nc6 Qh5 Nf6".split(" "))
        games.save(
            GameRecord(
                id = "saved", opponentId = "tomasz", playerSide = "w", startedAt = 1, updatedAt = 2,
                moves = game.moves.map { it.uci() }, hints = 1,
            ),
        )
        val vm = vm("resumeId" to "saved", "opponentId" to "tomasz")
        runCurrent()
        assertEquals(MatchPhase.PLAYING, vm.state.value.phase)
        assertEquals(6, vm.state.value.game.plyCount)
        assertEquals(1, vm.state.value.hints)
        play(vm, "Qxf7#")
        assertEquals(Termination.CHECKMATE, vm.state.value.outcome!!.termination)
        assertEquals(Outcome.WIN, vm.state.value.outcome!!.forPlayer)
        runCurrent()
        assertEquals("1-0", games.saved.value["saved"]!!.result)
    }

    @Test
    fun `the clock flags a player who runs out of time`() = runTest(main.dispatcher) {
        val vm = vm("baseMinutes" to 1, "incrementSeconds" to 0)
        startPlaying(vm)
        assertEquals(60_000L, vm.state.value.clock!!.whiteMs)
        play(vm, "e4")
        advanceTimeBy(8_000)
        runCurrent()
        play(vm, "d4")
        advanceTimeBy(8_000)
        runCurrent()
        // Both first moves are free; from here White's clock runs.
        assertEquals(Side.WHITE, vm.state.value.game.sideToMove)
        advanceTimeBy(61_000)
        runCurrent()
        val o = vm.state.value.outcome!!
        assertEquals(Termination.TIMEOUT, o.termination)
        assertEquals(Outcome.LOSS, o.forPlayer)
        assertEquals(0L, vm.state.value.clock!!.whiteMs)
    }

    @Test
    fun `a hint nudges first and shows the move only when asked`() = runTest(main.dispatcher) {
        engine.respond = { g ->
            listOf(app.chessmind.chess.bot.Candidate(San.parse(g.position, "Nf3"), app.chessmind.chess.uci.UciScore.Cp(30), 1))
        }
        val vm = vm()
        startPlaying(vm)
        vm.hint()
        runCurrent()
        val nudge = vm.state.value.coach!!
        assertTrue(nudge.actions.any { it.act == CoachAct.REVEAL })
        assertTrue(nudge.text, nudge.text.contains("knight"))
        assertEquals(app.chessmind.chess.Squares.parse("g1"), vm.state.value.hintFrom)
        vm.revealHint()
        val shown = vm.state.value.coach!!.text
        assertTrue(shown, shown.startsWith("**Nf3** develops your knight"))
        assertEquals(1, vm.state.value.hints)
        vm.dismissCoach()
        assertNull(vm.state.value.coach)
    }

    @Test
    fun `an engine that cannot run is reported, not hidden`() = runTest(main.dispatcher) {
        engine.failure = EngineUnavailableException("no binary")
        val vm = vm()
        startPlaying(vm)
        play(vm, "a4") // no opponent has an answer to this from memory
        runCurrent()
        assertNotNull(vm.state.value.engineProblem)
        assertEquals(false, vm.state.value.thinking)
    }

    @Test
    fun `clock format switches to tenths under ten seconds`() {
        assertEquals("15:00", formatClock(900_000))
        assertEquals("0:59", formatClock(58_100))
        assertEquals("0:09.4", formatClock(9_450))
    }
}
