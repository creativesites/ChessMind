package app.chessmind.feature.match

import androidx.lifecycle.SavedStateHandle
import app.chessmind.chess.Game
import app.chessmind.chess.San
import app.chessmind.chess.Side
import app.chessmind.chess.Squares
import app.chessmind.chess.bot.Candidate
import app.chessmind.chess.opening.Lessons
import app.chessmind.chess.opening.OpeningLesson
import app.chessmind.chess.uci.UciScore
import app.chessmind.data.GameFocus
import app.chessmind.data.GameRecord
import app.chessmind.data.LessonProgress
import app.chessmind.model.UserPreferences
import app.chessmind.testing.FakeAiCoach
import app.chessmind.testing.FakeAuthRepository
import app.chessmind.testing.FakeCoachMemory
import app.chessmind.testing.FakeEngineGateway
import app.chessmind.testing.FakeGameRepository
import app.chessmind.testing.FakeLessonStore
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

/** The coach as a teacher: opening lessons, the handover and the game plan. */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class TeachingFlowTest {
    private val italian = Lessons.byId("italian")!!
    @get:Rule val main = MainDispatcherRule(StandardTestDispatcher())

    private val engine = FakeEngineGateway()
    private val games = FakeGameRepository()
    private val lessons = FakeLessonStore()
    private val memory = FakeCoachMemory()
    private val prefs = FakeUserPreferencesRepository(UserPreferences(onboardingComplete = true, seedRating = 1180))

    private fun TestScope.vm(vararg args: Pair<String, Any?>): MatchViewModel {
        val env = object : MatchEnvironment {
            override fun elapsedMs() = testScheduler.currentTime
            override fun wallMs() = 1_700_000_000_000 + testScheduler.currentTime
            override fun random() = Random(7)
            override fun newId() = "game"
        }
        val all = mapOf<String, Any?>("opponentId" to "marco", "baseMinutes" to 0, "incrementSeconds" to 0, "side" to "WHITE", "coachLevel" to "GUIDED") + args
        return MatchViewModel(SavedStateHandle(all), engine, games, prefs, FakeAuthRepository(), env, FakeAiCoach(false), lessons, memory).also {
            advanceTimeBy(MatchViewModel.VERSUS_MS + 1)
            runCurrent()
        }
    }

    /** Resumes a game after [moves]. */
    private suspend fun TestScope.after(moves: String, side: String = "w", level: String = "GUIDED"): MatchViewModel {
        val game = Game.fromSanMoves(moves.split(' '))
        games.save(GameRecord(id = "g", opponentId = "marco", playerSide = side, startedAt = 1, updatedAt = 2, moves = game.moves.map { it.uci() }, coachLevel = level))
        return vm("resumeId" to "g")
    }

    private fun TestScope.play(vm: MatchViewModel, san: String) {
        vm.onPlayerMove(San.parse(vm.state.value.game.position, san))
        runCurrent()
    }

    private fun TestScope.wait(ms: Long = 12_000) {
        advanceTimeBy(ms)
        runCurrent()
    }

    private val MatchViewModel.s get() = state.value
    private val MatchViewModel.text get() = state.value.coach?.text.orEmpty()
    private val MatchViewModel.acts get() = state.value.coach?.actions.orEmpty().map { it.act }

    @Test
    fun `an opening is offered once, and declining leaves a normal game`() = runTest(main.dispatcher) {
        val vm = after("e4 e5 Nf3 Nc6")
        assertTrue(vm.text, vm.text.contains("Italian Game") && vm.text.contains("Marco"))
        assertEquals(listOf(CoachAct.TEACH_ME, CoachAct.JUST_PLAY), vm.acts)
        vm.onCoach(CoachAct.JUST_PLAY)
        runCurrent()
        assertNull(vm.s.coach)
        assertNull(vm.s.opening)
        assertEquals(1, lessons.progress.value["italian"]!!.declined)
        play(vm, "Bc4")
        wait()
        assertEquals(6, vm.s.game.plyCount)
        assertTrue(vm.acts.toString(), CoachAct.TEACH_ME !in vm.acts)
    }

    @Test
    fun `an opening turned down twice is not offered again`() = runTest(main.dispatcher) {
        lessons.progress.value = mapOf("italian" to LessonProgress(declined = 2))
        assertNull(after("e4 e5 Nf3 Nc6").s.coach)
    }

    @Test
    fun `saying yes teaches the opening to the end and hands over to the plan`() = runTest(main.dispatcher) {
        val vm = after("e4 e5 Nf3 Nc6")
        vm.onCoach(CoachAct.TEACH_ME)
        runCurrent()
        assertEquals("italian", vm.s.opening!!.lesson.id)
        assertTrue(vm.text, vm.text.contains("f7") && !vm.text.contains("Bc4"))
        assertEquals("italian", games.saved.value["g"]!!.lesson)

        // Every question is answered with the lesson's move; the opponent stays in the lesson throughout.
        var guard = 0
        while (vm.s.opening != null && guard++ < 15) {
            val step = italian.step(vm.s.game.position)!!
            play(vm, step.san)
            assertTrue(vm.text, vm.text.startsWith("[g]${step.san}.[/g]"))
            assertTrue(vm.s.thinking)
            wait()
        }
        assertTrue("Marco left the lesson", Game.fromUciMoves(vm.s.game.moves.dropLast(1).map { it.uci() }).let { OpeningLesson.path(it) } in lessons.progress.value["italian"]!!.finished)
        assertEquals(1, lessons.progress.value["italian"]!!.runs)
        assertEquals("Italian Game · done", vm.s.coach!!.kicker)
        assertTrue(vm.text, vm.text.contains(italian.plan))
        vm.onCoach(CoachAct.LESSON_WATCH)
        assertEquals(italian.watchFor, vm.text)
        assertEquals(null, games.saved.value["g"]!!.lesson)
    }

    @Test
    fun `help comes in steps, first the piece and then the move`() = runTest(main.dispatcher) {
        val vm = vm("lessonId" to "italian")
        assertTrue(vm.text, vm.text.contains("Let’s play the **Italian Game**"))
        vm.onCoach(CoachAct.LESSON_HELP)
        assertEquals(Squares.parse("e2"), vm.s.overlay.marks.single().square)
        assertTrue(vm.s.overlay.arrows.isEmpty())
        vm.hint() // the Hint button does the same
        assertEquals(Squares.parse("e4"), vm.s.overlay.arrows.single().to)
        assertTrue(vm.text, vm.text.startsWith("**e4.**"))
        assertEquals(1, vm.s.opening!!.slips)
        play(vm, "e4")
        assertEquals(1, vm.s.game.plyCount)
    }

    @Test
    fun `another move is explained before it is played`() = runTest(main.dispatcher) {
        val vm = vm("lessonId" to "italian")
        play(vm, "e4"); wait()
        assertEquals("e5", vm.s.sans.last())
        play(vm, "Nf3"); wait()
        play(vm, "Bb5")
        assertEquals(4, vm.s.game.plyCount)
        assertTrue(vm.text, vm.text.contains("Ruy Lopez"))
        assertEquals("b5", Squares.name(vm.s.pendingMove!!.to))
        vm.takeBack() // nothing to take back while a move waits
        assertEquals(4, vm.s.game.plyCount)
        vm.onCoach(CoachAct.LESSON_RETRY)
        assertNull(vm.s.pendingMove)
        assertTrue(vm.text, vm.text.contains("f7"))

        play(vm, "d3")
        assertTrue(vm.text, vm.text.contains("only not yet"))
        vm.onCoach(CoachAct.LESSON_LEAVE)
        runCurrent()
        assertEquals("d3", vm.s.sans.last())
        assertNull(vm.s.opening)
        wait()
        assertEquals(6, vm.s.game.plyCount)
    }

    @Test
    fun `a mistake in a lesson is called one, with the reason`() = runTest(main.dispatcher) {
        engine.respond = { g ->
            val p = g.position
            // Ba6 gives the bishop to the b-pawn.
            if (g.lastMove?.uci() == "f1a6") listOf(Candidate(San.parse(p, "bxa6"), UciScore.Cp(300), 1))
            else p.legalMoves().filter { it.uci() != "f1a6" }.take(3).mapIndexed { i, m -> Candidate(m, UciScore.Cp(20), i + 1) }
        }
        val vm = after("e4 e5 Nf3 Nc6")
        vm.onCoach(CoachAct.TEACH_ME)
        runCurrent()
        play(vm, "Ba6")
        assertEquals("Not this one", vm.s.coach!!.kicker)
        assertTrue(vm.text, vm.text.startsWith("**Ba6** loses your bishop"))
    }

    @Test
    fun `just play ends a lesson at any move and taking back the last move resumes it`() = runTest(main.dispatcher) {
        val vm = vm("lessonId" to "caro-kann")
        assertEquals(Side.BLACK, vm.s.playerSide) // the lesson decides the side
        wait()
        assertEquals("e4", vm.s.sans.last())
        play(vm, "c6"); wait()
        vm.takeBack()
        runCurrent()
        assertEquals(1, vm.s.game.plyCount)
        assertNotNull(vm.s.opening)
        vm.onCoach(CoachAct.JUST_PLAY)
        assertNull(vm.s.opening)
        assertTrue(vm.s.isPlayersTurn)
        assertEquals(null, lessons.progress.value["caro-kann"]) // stopping isn't declining
    }

    @Test
    fun `moves met before are asked from memory and the opponent tries another line`() = runTest(main.dispatcher) {
        val line = italian.nextReplyLine()
        lessons.progress.value = mapOf("italian" to LessonProgress(finished = setOf(line), runs = 1))
        val vm = vm("lessonId" to "italian")
        assertTrue(vm.text, vm.text.contains("You’ve been here before"))
        play(vm, "e4"); wait()
        play(vm, "Nf3"); wait()
        play(vm, "Bc4"); wait()
        assertTrue(vm.s.sans.toString(), vm.s.sans.last() != "Bc5")
        assertTrue(vm.text, !vm.text.contains("before"))
    }

    private fun OpeningLesson.nextReplyLine(): String {
        var g = Game()
        while (true) {
            val m = step(g.position)?.move ?: nextReply(g, emptyList())?.move ?: return OpeningLesson.path(g)
            g = g.play(m)
        }
    }

    // ---- Game plan ----------------------------------------------------------------------------------------------------

    /** White is a rook up. */
    private val rookUp = "4k3/pp3ppp/8/8/8/8/PPP2PPP/3RK2R w K - 0 20"

    @Test
    fun `asking for the plan puts a question first and then shows it`() = runTest(main.dispatcher) {
        engine.respond = { g -> listOf(Candidate(g.position.legalMoves().first { it.uci() == "e1e2" || g.position.sideToMove == Side.BLACK }, UciScore.Cp(700), 1)) }
        games.save(GameRecord(id = "g", opponentId = "marco", playerSide = "w", startedAt = 1, updatedAt = 2, startFen = rookUp, coachLevel = "GUIDED"))
        val vm = vm("resumeId" to "g")
        vm.plan()
        runCurrent()
        assertEquals("Game plan", vm.s.coach!!.kicker)
        assertTrue(vm.text, vm.text.contains("pieces or pawns?"))
        vm.onCoach(CoachAct.PLAN_SHOW)
        assertTrue(vm.text, vm.text.contains("trade pieces, not pawns"))
    }

    @Test
    fun `the coach brings up the plan when the game changes, but only once`() = runTest(main.dispatcher) {
        // Rooks are level until Rxd8 wins one for nothing.
        engine.respond = { g ->
            val moves = g.position.legalMoves()
            val pick = listOf("d1d8", "d8c8", "h7g8").firstNotNullOfOrNull { u -> moves.firstOrNull { it.uci() == u } } ?: moves.first()
            listOf(Candidate(pick, UciScore.Cp(if (g.position.sideToMove == Side.WHITE) 500 else -500), 1))
        }
        for (level in listOf("DIRECT", "GUIDED", "SUBTLE")) {
            games.save(
                GameRecord(id = "g", opponentId = "marco", playerSide = "w", startedAt = 1, updatedAt = 2, startFen = "3r4/pp3ppk/7p/8/8/8/PPP2PPP/3RK3 w - - 0 20", coachLevel = level),
            )
            val vm = vm("resumeId" to "g")
            assertNull(vm.s.coach)
            play(vm, "Rxd8")
            wait()
            when (level) {
                "DIRECT" -> assertTrue(vm.text, vm.text.startsWith("You’re ahead in material, so make the game simpler"))
                "GUIDED" -> assertEquals(listOf(CoachAct.PLAN_SHOW, CoachAct.DISMISS), vm.acts)
                else -> assertNull(vm.s.coach) // Subtle answers when asked
            }
            vm.dismissCoach()
            play(vm, "Rc8")
            wait()
            assertNull(level, vm.s.coach)
        }
    }

    // ---- Learning loop --------------------------------------------------------------------------------------------------

    @Test
    fun `working on piece safety makes the coach pause on smaller slips`() = runTest(main.dispatcher) {
        fun lines() {
            engine.respond = { g ->
                val p = g.position
                if (g.lastMove?.uci() == "h2h4") listOf(Candidate(p.legalMoves().first(), UciScore.Cp(120), 1))
                else listOf(Candidate(p.legalMoves().first { p.sideToMove == Side.BLACK || it.uci() == "d2d3" }, UciScore.Cp(30), 1))
            }
        }
        lines()
        lessons.progress.value = mapOf("italian" to LessonProgress(declined = 9))
        val moves = "e4 e5 Nf3 Nc6 Bc4 Bc5"
        val normal = after(moves)
        play(normal, "h4") // loses 150: under Guided's 180
        assertNull(normal.s.held)
        memory.focus = GameFocus("Piece safety", "Count attackers and defenders.", watchful = true)
        val focused = after(moves)
        play(focused, "h4")
        assertNotNull(focused.s.held)
    }

    @Test
    fun `the lesson of the game comes from its review once that is ready`() = runTest(main.dispatcher) {
        val vm = after("e4 e5 Nf3 Nc6")
        vm.resign()
        runCurrent()
        assertTrue(vm.s.lesson, vm.s.lesson.startsWith("No held moves"))
        memory.findings.value = mapOf("g" to "Move 2 decided it.")
        runCurrent()
        assertEquals("Move 2 decided it.", vm.s.lesson)
    }
}
