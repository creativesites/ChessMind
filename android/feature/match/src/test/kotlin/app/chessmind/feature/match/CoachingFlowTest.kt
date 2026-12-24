package app.chessmind.feature.match

import androidx.lifecycle.SavedStateHandle
import app.chessmind.chess.Position
import app.chessmind.chess.San
import app.chessmind.chess.Squares
import app.chessmind.chess.bot.Candidate
import app.chessmind.chess.coach.HoldReason
import app.chessmind.chess.uci.UciScore
import app.chessmind.data.GameRecord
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

/** Think Before You Move in a match: held moves (G2/G3) and "Think it through" at critical moments. */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class CoachingFlowTest {
    @get:Rule val main = MainDispatcherRule(StandardTestDispatcher())

    private val engine = FakeEngineGateway()
    private val games = FakeGameRepository()
    private val prefs = FakeUserPreferencesRepository(UserPreferences(onboardingComplete = true, seedRating = 1180))
    private var ai = app.chessmind.testing.FakeAiCoach()

    /** Engine answers by position; anything not listed gets the fake's default (level, first legal moves). */
    private val table = mutableMapOf<String, List<Candidate>>()
    private val threats = mutableMapOf<String, List<Candidate>>()

    init {
        val default = engine.respond
        engine.respond = { g -> table[g.position.toFen()] ?: default(g) }
        val defaultPosition = engine.respondPosition
        engine.respondPosition = { p -> threats[p.toFen()] ?: defaultPosition(p) }
    }

    private fun line(p: Position, vararg moves: Pair<String, Int>) {
        table[p.toFen()] = moves.mapIndexed { i, (san, cp) -> Candidate(San.parse(p, san), UciScore.Cp(cp), i + 1) }
    }

    /** Resumes a game that starts from [fen] with the player as White. */
    private suspend fun TestScope.vm(fen: String, level: String): MatchViewModel {
        games.save(GameRecord(id = "g", opponentId = "marco", playerSide = "w", startedAt = 1, updatedAt = 2, startFen = fen, coachLevel = level))
        val env = object : MatchEnvironment {
            override fun elapsedMs() = testScheduler.currentTime
            override fun wallMs() = 1_700_000_000_000 + testScheduler.currentTime
            override fun random() = Random(7)
            override fun newId() = "version"
        }
        val args = mapOf<String, Any?>("opponentId" to "marco", "baseMinutes" to 0, "incrementSeconds" to 0, "side" to "WHITE", "resumeId" to "g")
        return MatchViewModel(SavedStateHandle(args), engine, games, prefs, FakeAuthRepository(), env, ai).also { runCurrent() }
    }

    private val MatchUiState.panel: CoachPanel get() = coach!!

    private fun TestScope.play(vm: MatchViewModel, san: String) {
        vm.onPlayerMove(San.parse(vm.state.value.game.position, san))
        runCurrent()
    }

    // Italian: Nd4?? walks into ...exd4 (attacked by c5, e5 and c6; defended only by c3).
    private val italianFen = "r1bq1rk1/ppp2ppp/2np1n2/2b1p3/2B1P3/2PP1N2/PP3PPP/RNBQ1RK1 w - - 0 7"
    private val italian = Position.fromFen(italianFen)

    private fun italianLines() {
        line(italian, "Re1" to 30, "Nbd2" to 10, "h3" to 5)
        line(italian.play(San.parse(italian, "Nd4")), "exd4" to 260)
    }

    @Test
    fun `Guided holds a hanging move, asks first, and shows attackers and defenders on request`() = runTest(main.dispatcher) {
        italianLines()
        val vm = vm(italianFen, "GUIDED")
        play(vm, "Nd4")

        val s = vm.state.value
        assertEquals(0, s.game.plyCount) // not played
        assertEquals("d4", Squares.name(s.pendingMove!!.to)) // hovering
        assertTrue(!s.isPlayersTurn && !s.boardMovable)
        assertTrue(s.panel.text, s.panel.text.contains("how many [c]Black pieces attack d4[/c]"))
        assertEquals(listOf(CoachAct.RECONSIDER, CoachAct.SHOW_ME, CoachAct.PLAY_ANYWAY), s.panel.actions.map { it.act })
        assertTrue(s.overlay.arrows.isEmpty())
        assertEquals(1, s.heldMoves)

        vm.onCoach(CoachAct.SHOW_ME)
        val shown = vm.state.value
        assertTrue(shown.panel.text, shown.panel.text.startsWith("[c]3 attackers[/c] (pawn e5, knight c6 and bishop c5) and [g]1 defender[/g]."))
        assertTrue(shown.panel.text.endsWith("Your knight would be lost."))
        assertEquals(listOf("3 attack", "1 defends"), shown.overlay.callout!!.parts.map { it.first })
        assertEquals(4, shown.overlay.arrows.size)

        // Dismissing doesn't make a held move go away; only a decision does.
        vm.onCoach(CoachAct.DISMISS)
        assertNotNull(vm.state.value.held)
        vm.takeBack()
        assertEquals("Decide on the held move first.", vm.state.value.message!!.text)

        vm.onCoach(CoachAct.RECONSIDER)
        val after = vm.state.value
        assertNull(after.held)
        assertEquals(1, after.reconsidered)
        assertEquals("Good call", after.panel.kicker)
        assertTrue(after.panel.text, after.panel.text.contains("knight on b1 and bishop on c1 are still at home"))
        assertTrue(after.isPlayersTurn)

        play(vm, "Re1")
        assertEquals(1, vm.state.value.game.plyCount)
        // Still being read: moving on doesn't wipe it.
        assertEquals("Good call", vm.state.value.panel.kicker)
        advanceTimeBy(15_000)
        runCurrent()
        assertTrue(vm.state.value.coach?.kicker != "Good call")
        assertTrue(vm.state.value.lesson.startsWith("You reconsidered 1 held move."))
        assertEquals(1, games.saved.value["g"]!!.reconsidered)
    }

    @Test
    fun `playing through a held move, then the bot cashes in, offers a takeback`() = runTest(main.dispatcher) {
        italianLines()
        val vm = vm(italianFen, "GUIDED")
        play(vm, "Nd4")
        vm.onCoach(CoachAct.PLAY_ANYWAY)
        assertEquals(1, vm.state.value.game.plyCount)
        assertEquals(1, vm.state.value.playedAnyway)
        advanceTimeBy(8_000)
        runCurrent()

        val s = vm.state.value
        assertEquals("exd4", s.sans.last())
        assertEquals("That cost you", s.panel.kicker)
        assertTrue(s.panel.text, s.panel.text.startsWith("Marco took your knight."))
        assertEquals(CoachAct.TAKE_BACK, s.panel.actions.first().act)

        vm.onCoach(CoachAct.TAKE_BACK)
        assertEquals(italian, vm.state.value.game.position)
        assertEquals(1, vm.state.value.takebacks)
        assertTrue(vm.state.value.lesson.startsWith("You played through a held move."))
    }

    @Test
    fun `Direct explains at once and names the stronger move, Subtle lets a smaller slip through`() = runTest(main.dispatcher) {
        italianLines()
        val direct = vm(italianFen, "DIRECT")
        play(direct, "Nd4")
        val s = direct.state.value
        assertTrue(s.held!!.shown)
        assertTrue(s.panel.text, s.panel.text.startsWith("**Nd4** loses your knight: [c]pawn e5, knight c6 and bishop c5[/c] attack d4"))
        assertTrue(s.panel.text.endsWith("Stronger is **Re1**."))
        assertEquals(listOf(CoachAct.RECONSIDER, CoachAct.PLAY_ANYWAY, CoachAct.EXPLAIN), s.panel.actions.map { it.act })
        assertNotNull(s.overlay.callout)

        val subtle = vm(italianFen, "SUBTLE")
        play(subtle, "Nd4") // 290 cp: under Subtle's 300
        assertNull(subtle.state.value.held)
        assertEquals(1, subtle.state.value.game.plyCount)
    }

    @Test
    fun `allowing mate is held with the mating reply`() = runTest(main.dispatcher) {
        // Fool's mate: 1.f3 e5 2.g4?? Qh4#.
        val fen = "rnbqkbnr/pppp1ppp/8/4p3/8/5P2/PPPPP1PP/RNBQKBNR w KQkq - 0 2"
        val p = Position.fromFen(fen)
        line(p, "Nc3" to -40, "d4" to -60)
        val g4 = p.play(San.parse(p, "g4"))
        table[g4.toFen()] = listOf(Candidate(San.parse(g4, "Qh4#"), UciScore.Mate(1), 1))
        val vm = vm(fen, "GUIDED")
        play(vm, "g4")
        assertTrue(vm.state.value.held!!.hold.reason is HoldReason.AllowsMate)
        vm.onCoach(CoachAct.SHOW_ME)
        assertEquals("After **…Qh4#**, Black has mate in 1.", vm.state.value.coach!!.text)
        assertEquals(1, vm.state.value.overlay.arrows.size)
    }

    @Test
    fun `if the engine can't check the move it is simply played`() = runTest(main.dispatcher) {
        italianLines()
        val vm = vm(italianFen, "GUIDED")
        engine.failure = EngineUnavailableException("gone")
        play(vm, "Nd4")
        assertNull(vm.state.value.held)
        assertEquals(1, vm.state.value.game.plyCount)
    }

    // Knight on g5 is attacked by h6: the critical moment is to save it.
    private val g5Fen = "r1bqkb1r/pppp1pp1/2n2n1p/4p1N1/2B1P3/8/PPPP1PPP/RNBQK2R w KQkq - 0 5"
    private val g5 = Position.fromFen(g5Fen)

    private fun g5Lines() {
        line(g5, "Nf3" to 20, "d3" to -200, "Nxf7" to -250)
        val nm = "r1bqkb1r/pppp1pp1/2n2n1p/4p1N1/2B1P3/8/PPPP1PPP/RNBQK2R b KQkq - 0 5"
        threats[nm] = listOf(Candidate(San.parse(Position.fromFen(nm), "hxg5"), UciScore.Cp(280), 1))
        val nf3 = g5.play(San.parse(g5, "Nf3"))
        line(nf3, "d6" to -20)
        val d3 = g5.play(San.parse(g5, "d3"))
        line(d3, "hxg5" to 260)
    }

    @Test
    fun `Think it through runs scan, candidates, check and commit`() = runTest(main.dispatcher) {
        g5Lines()
        val vm = vm(g5Fen, "GUIDED")
        assertEquals("Think it through", vm.state.value.coach!!.kicker)
        assertEquals(CoachAct.THINK, vm.state.value.coach!!.actions.first().act)

        vm.onCoach(CoachAct.THINK)
        runCurrent()
        var s = vm.state.value
        assertEquals(ThinkStep.SCAN, s.think!!.step)
        assertTrue(s.scanTappable && !s.boardMovable)

        vm.onSquareTap(Squares.parse("e4"))
        assertEquals("Your pawn on e4 is attacked, but that’s not the biggest danger. Look again.", vm.state.value.message!!.text)
        vm.onSquareTap(Squares.parse("g5"))
        s = vm.state.value
        assertTrue(s.panel.text, s.panel.text.startsWith("Yes. Your knight on g5 is [c]attacked[/c] and nothing defends it."))
        assertEquals(Squares.parse("g5"), s.overlay.marks.single().square)

        vm.onCoach(CoachAct.NEXT)
        assertEquals(ThinkStep.CANDIDATES, vm.state.value.think!!.step)
        assertTrue(vm.state.value.boardMovable)
        play(vm, "d3") // recorded, not played
        play(vm, "Nf3")
        s = vm.state.value
        assertEquals(0, s.game.plyCount)
        assertEquals(2, s.think!!.picks.size)
        assertTrue(!s.boardMovable)
        assertEquals("Check both", s.panel.actions.first().label)

        vm.onCoach(CoachAct.CHECK)
        runCurrent()
        s = vm.state.value
        assertEquals(ThinkStep.CHECK, s.think!!.step)
        assertEquals(listOf("d3" to "After …hxg5 you lose the knight", "Nf3" to "Holds up"), s.panel.rows.map { it.san to it.verdict })
        assertEquals("Play Nf3", s.panel.actions.first().label)

        vm.onCoach(CoachAct.PLAY_PICK)
        s = vm.state.value
        assertEquals(listOf("Nf3"), s.sans)
        assertNull(s.think)
        assertTrue(s.panel.habit)
        assertEquals(1, s.thinkThroughs)
        advanceTimeBy(8_000)
        runCurrent()
        // The habit check stays up through the bot's reply.
        assertEquals(2, vm.state.value.game.plyCount)
        assertTrue(vm.state.value.coach!!.habit)
        assertTrue(vm.state.value.lesson.startsWith("You thought it through at 1 important moment"))
    }

    @Test
    fun `no Think it through offers at Subtle, and Not now just closes it`() = runTest(main.dispatcher) {
        g5Lines()
        assertNull(vm(g5Fen, "SUBTLE").state.value.coach)
        val vm = vm(g5Fen, "GUIDED")
        vm.onCoach(CoachAct.NOT_NOW)
        assertNull(vm.state.value.coach)
        assertTrue(vm.state.value.boardMovable)
    }

    @Test
    fun `Explain more asks the AI coach with engine facts only, after Show me`() = runTest(main.dispatcher) {
        italianLines()
        ai.answer = { "**Nd4** walks into **exd4**." }
        val vm = vm(italianFen, "GUIDED")
        play(vm, "Nd4")
        assertTrue("no explanation before the player has looked", !vm.state.value.panel.canExplain)
        vm.onCoach(CoachAct.SHOW_ME)
        assertTrue(vm.state.value.panel.canExplain)
        vm.onCoach(CoachAct.EXPLAIN)
        assertTrue(vm.state.value.panel.aiBusy)
        runCurrent()
        assertEquals("**Nd4** walks into **exd4**.", vm.state.value.panel.aiText)
        assertTrue(!vm.state.value.panel.canExplain)
        val r = ai.explained.single()
        assertEquals(italianFen, r.fen)
        assertEquals(setOf("Nd4", "exd4", "Re1"), r.moves)
        assertEquals("After Nd4, Black's best reply is exd4 and White loses the knight on d4.", r.facts[0])
        assertEquals("d4 is attacked by Black's pawn on e5, knight on c6, bishop on c5.", r.facts[1])
        assertEquals("A stronger move is Re1.", r.facts.last())
        assertNotNull(vm.state.value.held) // still waiting for the player's decision
    }

    @Test
    fun `when the AI coach fails the panel comes back with the offer, and no AI means no offer`() = runTest(main.dispatcher) {
        italianLines()
        ai.answer = { null }
        val vm = vm(italianFen, "DIRECT")
        play(vm, "Nd4")
        vm.onCoach(CoachAct.EXPLAIN)
        runCurrent()
        assertTrue(vm.state.value.panel.canExplain)
        assertNull(vm.state.value.panel.aiText)
        assertEquals("The coach couldn’t explain more right now.", vm.state.value.message!!.text)

        ai = app.chessmind.testing.FakeAiCoach(available = false)
        val plain = vm(italianFen, "DIRECT")
        play(plain, "Nd4")
        assertTrue(!plain.state.value.panel.canExplain)
    }

    @Test
    fun `the game-over reflection is written from what the coach saw`() = runTest(main.dispatcher) {
        italianLines()
        ai.answer = { "You stopped to check Nd4. Keep counting attackers." }
        val vm = vm(italianFen, "GUIDED")
        play(vm, "Nd4")
        vm.onCoach(CoachAct.RECONSIDER)
        play(vm, "Re1")
        repeat(5) {
            advanceTimeBy(8_000)
            runCurrent()
            if (vm.state.value.isPlayersTurn) play(vm, San.of(vm.state.value.game.position, vm.state.value.game.position.legalMoves().first()).let { s -> s })
        }
        vm.resign()
        runCurrent()
        val r = ai.reflected.single()
        assertTrue(r.events.first(), r.events.first().startsWith("Move 7: the coach held Nd4: After Nd4, Black's best reply is exd4"))
        assertTrue(r.events.first().endsWith("The player reconsidered and chose another move."))
        assertTrue(r.result.startsWith("the player lost by resignation"))
        assertEquals(setOf("Nd4"), r.moves)
        assertEquals("You stopped to check Nd4. Keep counting attackers.", vm.state.value.reflection)
        assertTrue(!vm.state.value.reflecting)
    }

    @Test
    fun `a remark is never cut off, and the next one waits for it`() = runTest(main.dispatcher) {
        italianLines()
        val vm = vm(italianFen, "GUIDED")
        play(vm, "Nd4")
        vm.onCoach(CoachAct.RECONSIDER)
        val first = vm.state.value.panel
        assertTrue(first.readingMs >= 5_000)

        play(vm, "Re1")
        advanceTimeBy(first.readingMs - 1_500)
        runCurrent()
        assertEquals(first.kicker, vm.state.value.panel.kicker)

        // The player can always close it sooner.
        vm.onCoach(CoachAct.DISMISS)
        assertTrue(vm.state.value.coach?.kicker != first.kicker)
    }


    @Test
    fun `playing differently saves a new version and keeps the original`() = runTest(main.dispatcher) {
        italianLines()
        val vm = vm(italianFen, "GUIDED")
        play(vm, "Re1")
        advanceTimeBy(8_000)
        runCurrent()
        val original = games.saved.value.getValue("g")
        assertEquals(2, original.moves.size)

        vm.playFrom(0)
        advanceTimeBy(100)
        runCurrent()

        val s = vm.state.value
        assertEquals("version", s.gameId)
        assertEquals(0, s.game.plyCount)
        assertTrue(s.isPlayersTurn)
        assertEquals(listOf("g", "version"), s.versions.map { it.id })
        assertEquals(original.moves, games.saved.value.getValue("g").moves)
        assertEquals("g", games.saved.value.getValue("version").parentId)

        // Its own moves are saved under it, and it keeps its place among the versions.
        play(vm, "h3")
        advanceTimeBy(8_000)
        runCurrent()
        assertEquals("g", games.saved.value.getValue("version").rootId)

        vm.openVersion("g")
        advanceTimeBy(100)
        runCurrent()
        assertEquals("g", vm.state.value.gameId)
        assertEquals(2, vm.state.value.game.plyCount)
    }

}
