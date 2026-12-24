package app.chessmind.screens

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import app.chessmind.designsystem.ChessMindTheme
import app.chessmind.feature.auth.AccountMode
import app.chessmind.feature.auth.AccountStep
import app.chessmind.feature.auth.AccountViewModel
import app.chessmind.feature.coach.CoachContent
import app.chessmind.feature.coach.CoachTabCopy
import app.chessmind.feature.coach.CoachUiState
import app.chessmind.feature.coach.ProgressContent
import app.chessmind.feature.coach.ProgressUiState
import app.chessmind.feature.coach.SkillContent
import app.chessmind.feature.coach.SkillUiState
import app.chessmind.feature.coach.ThinkActions
import app.chessmind.feature.coach.ThinkContent
import app.chessmind.feature.coach.ThinkQueue
import app.chessmind.feature.coach.DrillStep
import app.chessmind.feature.coach.ThinkUiState
import app.chessmind.review.ProgressFacts
import app.chessmind.review.ReviewedGame
import app.chessmind.review.SavedPosition
import app.chessmind.review.Skill
import app.chessmind.review.Skills
import app.chessmind.feature.history.GamesScreen
import app.chessmind.feature.history.GamesViewModel
import app.chessmind.feature.history.ReplayScreen
import app.chessmind.feature.history.ReplayViewModel
import app.chessmind.feature.match.ClockUi
import app.chessmind.feature.match.CoachAct
import app.chessmind.feature.match.CoachButton
import app.chessmind.feature.match.CoachCopy
import app.chessmind.feature.match.CandidateRow
import app.chessmind.feature.match.CoachPanel
import app.chessmind.feature.match.HeldMove
import app.chessmind.feature.match.ThinkStep
import app.chessmind.feature.match.ThinkThrough
import app.chessmind.feature.match.MatchContent
import app.chessmind.feature.match.MatchOutcome
import app.chessmind.feature.match.MatchPhase
import app.chessmind.feature.match.MatchUiState
import app.chessmind.feature.play.PlayViewModel
import app.chessmind.data.GameRecord
import app.chessmind.data.Termination
import app.chessmind.chess.Game
import app.chessmind.chess.GameResult
import app.chessmind.chess.Side
import app.chessmind.model.Opponents
import app.chessmind.testing.FakeGameRepository
import androidx.lifecycle.SavedStateHandle
import app.chessmind.feature.home.HomeScreen
import app.chessmind.feature.home.HomeViewModel
import app.chessmind.feature.onboarding.OnboardingScreen
import app.chessmind.feature.onboarding.OnboardingViewModel
import app.chessmind.feature.play.PlayScreen
import app.chessmind.feature.settings.SettingsScreen
import app.chessmind.feature.settings.SettingsViewModel
import app.chessmind.model.CoachLevel
import app.chessmind.model.CoachPersona
import app.chessmind.chess.review.MoveQuality
import app.chessmind.designsystem.CoachMood
import app.chessmind.feature.match.CoachVoice
import app.chessmind.model.Experience
import app.chessmind.model.UserPreferences
import app.chessmind.testing.FakeAuthRepository
import app.chessmind.testing.FakeUserPreferencesRepository
import app.chessmind.testing.MainDispatcherRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import app.chessmind.chess.Move
import app.chessmind.chess.bot.Candidate
import app.chessmind.chess.review.GameReviewer
import app.chessmind.chess.uci.UciScore
import app.chessmind.feature.review.ReviewContent
import app.chessmind.feature.review.ReviewUiState
import app.chessmind.review.ReviewStatus

/**
 * Renders the real screens with Robolectric's native graphics and writes PNGs to `app/build/screens/`, for comparison
 * with the approved prototype. Each render also proves the screen composes without crashing.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, qualifiers = "w400dp-h860dp-xxhdpi")
class ScreenRenderTest {
    @get:Rule(order = 0) val main = MainDispatcherRule()
    @get:Rule(order = 1) val compose = createComposeRule()

    private val prefs = FakeUserPreferencesRepository(UserPreferences(onboardingComplete = true, seedRating = 1180))
    private val auth = FakeAuthRepository().apply { setUser(userFor("dana@example.com", verified = false)) }

    private fun render(name: String, ms: Long = 1_000, dark: Boolean = true, content: @Composable () -> Unit) {
        compose.setContent { ChessMindTheme(dark, content) }
        compose.mainClock.advanceTimeBy(ms)
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        val dir = File("build/screens").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun onboarding(name: String, setup: OnboardingViewModel.() -> Unit) {
        val vm = OnboardingViewModel(FakeUserPreferencesRepository()).apply(setup)
        render(name) {
            OnboardingScreen(
                onFinished = {},
                accountStep = { signInOnly, _ ->
                    AccountStep(if (signInOnly) AccountMode.SIGN_IN else AccountMode.CREATE, {}, viewModel = AccountViewModel(FakeAuthRepository()))
                },
                viewModel = vm,
            )
        }
    }

    @Test fun o1Welcome() = onboarding("o1_welcome") {}
    @Test fun o2Experience() = onboarding("o2_experience") { next(); chooseExperience(Experience.ONLINE); onOnlineRating("1180") }
    @Test fun o3CoachDirect() = onboarding("o3_coach_direct") { next(); chooseExperience(Experience.CASUAL); next(); chooseCoachLevel(CoachLevel.DIRECT) }
    @Test fun o4Board() = onboarding("o4_board") { next(); chooseExperience(Experience.CASUAL); next(); next() }
    @Test fun o5Account() = onboarding("o5_account") { next(); chooseExperience(Experience.CASUAL); next(); next(); next() }
    @Test fun o6FirstOpponent() = onboarding("o6_first_opponent") { alreadyHaveAccount(); back(); next(); chooseExperience(Experience.LEARNING); next(); next(); next(); onSignedIn(true, true) {} }

    @Test fun home() = render("home") { HomeScreen({}, {}, {}, {}, {}, viewModel = HomeViewModel(auth, prefs, FakeGameRepository())) }
    @Test fun homeResume() {
        val repo = FakeGameRepository()
        kotlinx.coroutines.runBlocking { repo.save(record("g2", "marco", System.currentTimeMillis(), null, null, 7)) }
        render("home_resume") { HomeScreen({}, {}, {}, {}, {}, viewModel = HomeViewModel(auth, prefs, repo)) }
    }
    @Test fun play() = render("play") { PlayScreen(onStartMatch = {}, initialOpponentId = "marco", viewModel = PlayViewModel(prefs)) }
    @Test fun p4PreGame() = render("p4_pregame") {
        PlayScreen(onStartMatch = {}, initialOpponentId = "tomasz", openSetup = true, viewModel = PlayViewModel(prefs))
    }
    @Test fun coach() = render("coach") { CoachContent(CoachUiState(loading = false), {}, {}, {}, {}, {}) }
    @Test fun gamesEmpty() = render("games_empty") { GamesScreen({}, {}, {}, viewModel = GamesViewModel(FakeGameRepository())) }
    @Test fun games() {
        val repo = FakeGameRepository()
        val day = 86_400_000L
        val now = System.currentTimeMillis()
        kotlinx.coroutines.runBlocking {
            listOf(
                record("g1", "tomasz", now, "0-1", Termination.CHECKMATE, 12),
                record("g2", "marco", now - day, null, null, 7),
                record("g3", "elena", now - 2 * day, "1-0", Termination.RESIGNATION, 11),
                record("g4", "ada", now - 4 * day, "1/2-1/2", Termination.THREEFOLD_REPETITION, 10),
            ).forEach { repo.save(it) }
        }
        render("games") { GamesScreen({}, {}, {}, viewModel = GamesViewModel(repo, kotlinx.coroutines.flow.flowOf(mapOf("g1" to 71, "g3" to 84)))) }
    }
    @Test fun replay() {
        val repo = FakeGameRepository()
        kotlinx.coroutines.runBlocking { repo.save(record("g1", "tomasz", System.currentTimeMillis(), "0-1", Termination.CHECKMATE, 12)) }
        render("replay") {
            ReplayScreen({}, viewModel = ReplayViewModel(SavedStateHandle(mapOf("gameId" to "g1")), repo, prefs))
        }
    }
    @Test fun settings() = render("settings") { SettingsScreen({}, "0.1.0", viewModel = SettingsViewModel(auth, prefs, FakeGameRepository()) {}) }

    // ---- Match (stateless content with hand-made states) ----

    private val italian = Game.fromSanMoves("e4 e5 Nf3 Nc6 Bc4 Bc5 c3 Nf6 d3 d6 O-O O-O".split(" "))
    private fun matchState(game: Game = italian, phase: MatchPhase = MatchPhase.PLAYING) = MatchUiState(
        phase = phase,
        opponent = Opponents.marco,
        playerName = "Dana",
        playerRating = 1180,
        game = game,
        sans = game.sanMoves(),
        clock = ClockUi(832_000, 861_000, if (game.sideToMove == Side.WHITE) Side.WHITE else Side.BLACK),
        prefs = UserPreferences(onboardingComplete = true),
    )

    private fun match(name: String, s: MatchUiState, dark: Boolean = true) = render(name, dark = dark) {
        MatchContent(s, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {})
    }

    @Test fun g1Match() = match("g1_match", matchState())
    @Test fun g1Thinking() = match("g1_thinking", matchState(italian.play("Re1")).copy(thinking = true))
    @Test fun g4Hint() = match(
        "g4_hint",
        matchState().copy(
            coach = CoachPanel(
                "Hint", "Your knight could do more. Where would it be happiest?",
                listOf(CoachButton(CoachAct.REVEAL, "Show the move", primary = true), CoachButton(CoachAct.DISMISS, "I’ll find it", quiet = true)),
            ),
            hintFrom = app.chessmind.chess.Squares.parse("b1"),
        ),
    )
    @Test fun g4HintRevealed() {
        val m = app.chessmind.chess.San.parse(italian.position, "Nbd2")
        match("g4_hint_revealed", matchState().copy(coach = CoachPanel("Hint", "**Nbd2**. It improves your position."), hintFrom = m.from, hintMove = m, hintRevealed = true))
    }
    @Test fun g0Versus() = match("g0_versus", matchState(Game(), MatchPhase.VERSUS))
    @Test fun g7GameOver() {
        val mate = Game.fromSanMoves("e4 e5 Bc4 Nc6 Qh5 Nf6 Qxf7#".split(" "))
        match(
            "g7_game_over",
            matchState(mate, MatchPhase.OVER).copy(
                outcome = MatchOutcome(GameResult.WHITE_WINS, Termination.CHECKMATE, GameRecord.Outcome.WIN),
                hints = 1, takebacks = 2, heldMoves = 2, reconsidered = 1,
            ),
        )
    }

    /** Pieces off the board on both sides, and a remark about the move that lost the queen. */
    private fun remarkState(persona: CoachPersona): MatchUiState {
        val game = Game.fromSanMoves("e4 d5 exd5 Qxd5 Nc3 Qxg2 Bxg2".split(" "))
        val text = "**Qxg2** leaves your queen on g2 [c]loose[/c]: 1 attacker, 0 defenders."
        val vars = mapOf("san" to "Qxg2", "piece" to "queen", "square" to "g2", "attackers" to "1", "defenders" to "0")
        return matchState(game).copy(
            playerSide = Side.BLACK,
            orientation = Side.BLACK,
            opening = "Scandinavian Defence",
            prefs = UserPreferences(onboardingComplete = true, persona = persona),
            coach = CoachPanel(
                "3… Qxg2", CoachVoice.line(persona, "hangs", text, vars),
                listOf(CoachButton(CoachAct.TAKE_BACK, "Try again", primary = true), CoachButton(CoachAct.EXPLAIN, "Explain more", quiet = true)),
                passive = true, priority = 3, mood = CoachMood.CONCERNED, quality = MoveQuality.BLUNDER,
            ),
        )
    }

    @Test fun g9Remark() = match("g9_remark", remarkState(CoachPersona.VEX))
    @Test fun g9RemarkLight() = match("g9_remark_light", remarkState(CoachPersona.PIP), dark = false)
    @Test fun g1MatchLight() = match("g1_match_light", matchState(), dark = false)

    @Test fun g10MovesAndVersions() {
        val original = record("g", "marco", 1, null, null, 12)
        val s = matchState().copy(gameId = "g", versions = listOf(original, original.branch("v", 6, 2).copy(moves = original.moves.take(9))))
        compose.setContent { ChessMindTheme { MatchContent(s, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}) } }
        compose.onNodeWithContentDescription("Moves").performClick()
        compose.onNodeWithText("Bc4").performClick()
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithText("Play differently from 3. Bc4").assertExists()
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        File("build/screens").mkdirs()
        File("build/screens/g10_versions.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    // ---- Think Before You Move ----

    private fun cand(p: app.chessmind.chess.Position, san: String, cp: Int, rank: Int = 1) =
        app.chessmind.chess.bot.Candidate(app.chessmind.chess.San.parse(p, san), app.chessmind.chess.uci.UciScore.Cp(cp), rank)

    /** Nd4?? in the Italian, held: attacked by c5, e5 and c6, defended only by c3. */
    private fun heldState(level: CoachLevel, shown: Boolean): MatchUiState {
        val p = italian.position
        val nd4 = app.chessmind.chess.San.parse(p, "Nd4")
        val hold = app.chessmind.chess.coach.HeldMoveDetector.assess(
            p, nd4, listOf(cand(p, "Re1", 30)), cand(p.play(nd4), "exd4", 260), 180, null,
        )!!
        return matchState().copy(
            coachLevel = level,
            clock = ClockUi(832_000, 861_000, null),
            held = HeldMove(hold, "Nd4", shown),
            coach = CoachCopy.heldPanel(p, hold, level, shown),
            overlay = if (shown) CoachCopy.heldOverlay(p, hold) else app.chessmind.feature.match.CoachOverlay(),
        )
    }

    @Test fun g3Explained() {
        val s = heldState(CoachLevel.GUIDED, shown = true)
        match(
            "g3_explained",
            s.copy(
                coach = s.coach!!.copy(
                    actions = s.coach!!.actions,
                    aiText = "Moving **Nd4** drops your knight because d4 is attacked three times by Black’s pawn, knight and " +
                        "bishop, while you only defend it once. Next time, count how many times the destination square is " +
                        "attacked and defended before you move.",
                ),
            ),
        )
    }
    @Test fun g7CoachsTake() {
        val mate = Game.fromSanMoves("e4 e5 Bc4 Nc6 Qh5 Nf6 Qxf7#".split(" "))
        match(
            "g7_coachs_take",
            matchState(mate, MatchPhase.OVER).copy(
                outcome = MatchOutcome(GameResult.WHITE_WINS, Termination.CHECKMATE, GameRecord.Outcome.WIN),
                hints = 0, heldMoves = 1, reconsidered = 1,
                reflection = "You showed a great habit on move 7: when **Nd4** was held, you stopped and reconsidered. " +
                    "Next game, keep counting attackers and defenders before you let go of a piece.",
            ),
        )
    }
    @Test fun g2HeldGuided() = match("g2_held_guided", heldState(CoachLevel.GUIDED, shown = false))
    @Test fun g3ShowMe() = match("g3_show_me", heldState(CoachLevel.GUIDED, shown = true))
    @Test fun g2HeldDirect() = match("g2_held_direct", heldState(CoachLevel.DIRECT, shown = true))
    @Test fun g2GoodCall() {
        val s = heldState(CoachLevel.GUIDED, shown = true)
        match("g2_good_call", s.copy(held = null, overlay = app.chessmind.feature.match.CoachOverlay(), coach = CoachCopy.goodCall(italian.position, s.held!!.hold, 12)))
    }
    @Test fun g3ThatCostYou() {
        val s = heldState(CoachLevel.GUIDED, shown = true)
        val g = italian.play("Nd4").play("exd4")
        val cost = CoachCopy.thatCostYou("Marco", italian.play("Nd4").position, g.lastMove!!, s.held!!.hold, Side.WHITE)
        match("g3_that_cost_you", matchState(g).copy(coach = cost))
    }

    /** The knight on g5 is attacked by ...h6: a critical moment. */
    private val g5Game = Game.fromSanMoves("e4 e5 Nf3 Nc6 Bc4 Nf6 Ng5 h6".split(" "))

    private fun thinkState(step: ThinkStep): MatchUiState {
        val p = g5Game.position
        val nm = app.chessmind.chess.coach.Threats.nullMove(p)!!
        val threat = app.chessmind.chess.coach.Threats.threat(
            p, app.chessmind.chess.San.parse(nm, "hxg5"), app.chessmind.chess.uci.UciScore.Cp(20), app.chessmind.chess.uci.UciScore.Cp(280),
        )!!
        val picks = listOf("d3", "Nf3").map { app.chessmind.chess.San.parse(p, it) }
        val base = matchState(g5Game).copy(clock = ClockUi(790_000, 812_000, null))
        val think = ThinkThrough(step, cand(p, "Nf3", 20), threat, scanSolved = true, picks = picks, okPick = picks[1])
        return when (step) {
            ThinkStep.SCAN -> base.copy(think = think, coach = CoachCopy.scanSolved(p, threat), overlay = CoachCopy.scanOverlay(threat))
            ThinkStep.CANDIDATES -> base.copy(think = think, coach = CoachCopy.candidates(p, picks), overlay = CoachCopy.candidateOverlay(picks))
            ThinkStep.CHECK -> base.copy(
                think = think,
                coach = CoachCopy.checked(
                    p,
                    listOf(CandidateRow("d3", false, "After …hxg5 you lose the knight"), CandidateRow("Nf3", true, "Holds up")),
                    picks[1],
                ),
                overlay = CoachCopy.checkOverlay(listOf(picks[0] to false, picks[1] to true)),
            )
            ThinkStep.COMMIT -> matchState(g5Game.play("Nf3")).copy(coach = CoachCopy.habit(threatFound = true), thinkThroughs = 1)
        }
    }

    @Test fun g8ThinkOffer() = match("g8_think_offer", matchState(g5Game).copy(coach = CoachCopy.offer))
    @Test fun g8ThinkScan() = match("g8_think_scan", thinkState(ThinkStep.SCAN))
    @Test fun g8ThinkCandidates() = match("g8_think_candidates", thinkState(ThinkStep.CANDIDATES))
    @Test fun g8ThinkCheck() = match("g8_think_check", thinkState(ThinkStep.CHECK))
    @Test fun g8ThinkCommit() = match("g8_think_commit", thinkState(ThinkStep.COMMIT))

    private fun record(id: String, opp: String, at: Long, result: String?, t: Termination?, plies: Int): GameRecord {
        val moves = Game.fromSanMoves("e4 e5 Nf3 Nc6 Bc4 Bc5 c3 Nf6 d3 d6 O-O O-O".split(" ")).moves.map { it.uci() }
        return GameRecord(
            id = id, opponentId = opp, playerSide = "w", startedAt = at, updatedAt = at,
            moves = moves.take(plies),
            result = result, termination = t,
        )
    }

    // ---- review ----------------------------------------------------------------------------------------------------

    /** The Fried Liver line with Black, scores shaped like a real game (as in GameReviewTest). */
    private fun friedLiver(): Pair<GameRecord, app.chessmind.chess.review.Review> {
        val uci = listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1c4", "g8f6", "f3g5", "d7d5", "e4d5", "f6d5", "g5f7")
        val game = Game.fromUciMoves(uci)
        val positions = (0..uci.size).map(game::positionAt)
        val cps = listOf(
            listOf("e2e4" to 20, "d2d4" to 18), listOf("e7e5" to -20, "c7c5" to -25), listOf("g1f3" to 25, "b1c3" to 15),
            listOf("b8c6" to -25, "d7d6" to -40), listOf("f1c4" to 30, "f1b5" to 30), listOf("g8f6" to -30, "f8e7" to -170),
            listOf("f3g5" to 30, "d2d3" to 25), listOf("d7d5" to -30, "f8c5" to -120), listOf("e4d5" to 30, "c4d5" to -60),
            listOf("c6a5" to -30, "f6d5" to -250), listOf("g5f7" to 250, "d2d4" to 220), listOf("e8f7" to -250),
        )
        // Engine lines for the critical moves, as Stockfish gives them (the move, then the expected continuation).
        val pvs = mapOf(
            "c6a5" to "c6a5 c4b5 c7c6 d5c6 b7c6", "f6d5" to "f6d5 g5f7 e8f7 d1f3 f7e6", "g5f7" to "g5f7 e8f7 d1f3 f7e6",
            "e8f7" to "e8f7 d1f3 f7e6",
        )
        val analyses = cps.map { l -> l.mapIndexed { k, (m, cp) -> Candidate(Move.fromUci(m), UciScore.Cp(cp), k + 1, pvs[m]?.split(' ')?.map(Move::fromUci).orEmpty()) } }
        val review = GameReviewer.review(positions, uci.map(Move::fromUci), analyses, Side.BLACK)
        val record = GameRecord(
            id = "g1", opponentId = Opponents.marco.id, playerSide = "b", startedAt = 0, updatedAt = 0,
            moves = uci, result = "1-0", termination = Termination.RESIGNATION,
        )
        return record to review
    }

    private fun review(name: String, state: ReviewUiState, ms: Long = 1_000, dark: Boolean = true) = render(name, ms, dark) {
        ReviewContent(state, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {})
    }

    @Test fun r1ReviewMoment() {
        val (record, r) = friedLiver()
        review("r1_review", ReviewUiState(record = record, opponent = Opponents.marco, status = ReviewStatus.Ready(r), moment = 1), ms = 2_400)
    }

    @Test fun r2ReviewPlayed() {
        val (record, r) = friedLiver()
        review("r2_review_played", ReviewUiState(record = record, opponent = Opponents.marco, status = ReviewStatus.Ready(r), moment = 1, showBetter = false), ms = 2_400)
    }

    @Test fun r3ReviewEveryMove() {
        val (record, r) = friedLiver()
        review("r3_review_moves", ReviewUiState(record = record, opponent = Opponents.marco, status = ReviewStatus.Ready(r), browse = 9, game = record.toGame()), ms = 1_500)
    }

    @Test fun r3ReviewEveryMoveLight() {
        val (record, r) = friedLiver()
        review("r3_review_moves_light", ReviewUiState(record = record, opponent = Opponents.marco, status = ReviewStatus.Ready(r), browse = 9, game = record.toGame()), ms = 1_500, dark = false)
    }

    @Test fun r4ReviewReport() {
        val (record, r) = friedLiver()
        review("r4_review_report", ReviewUiState(record = record, opponent = Opponents.marco, status = ReviewStatus.Ready(r), game = record.toGame(), reportOpen = true), ms = 1_500)
    }

    @Test fun r5ReviewLine() {
        val (record, r) = friedLiver()
        val line = app.chessmind.feature.review.LineView(9, "c6a5 c4b5 c7c6 d5c6 b7c6".split(' ').map(Move::fromUci), 3, "Engine's best line")
        review("r5_review_line", ReviewUiState(record = record, opponent = Opponents.marco, status = ReviewStatus.Ready(r), browse = 9, game = record.toGame(), line = line), ms = 1_500)
    }

    @Test fun r6ReviewRetry() {
        val (record, r) = friedLiver()
        review("r6_review_retry", ReviewUiState(record = record, opponent = Opponents.marco, status = ReviewStatus.Ready(r), browse = 9, game = record.toGame(), retry = app.chessmind.feature.review.Retry(9, hints = 1)), ms = 1_500)
    }

    @Test fun r0ReviewAnalysing() {
        val (record, _) = friedLiver()
        review("r0_review_analysing", ReviewUiState(record = record, opponent = Opponents.marco, status = ReviewStatus.Analysing(5, 12)))
    }

    // ---- coach ------------------------------------------------------------------------------------------------------

    private fun reviewedGames(): List<ReviewedGame> {
        val (record, r) = friedLiver()
        val opps = listOf(Opponents.marco.id, Opponents.ada.id, Opponents.tomasz.id, Opponents.marco.id)
        return opps.mapIndexed { i, o -> ReviewedGame(record.copy(id = "g$i", opponentId = o, result = if (i == 1) "0-1" else "1-0"), r) }
    }

    @Test fun c1CoachTab() {
        val games = reviewedGames()
        render("c1_coach", ms = 600) {
            CoachContent(
                CoachUiState(loading = false, finished = games.size, reviewed = games.size, map = Skills.map(games), blunders = ProgressFacts.blundersPerGame(games)),
                {}, {}, {}, {}, {},
            )
        }
    }

    @Test fun c2Skill() {
        val games = reviewedGames()
        val map = Skills.map(games)
        val score = map.scores.first { it.skill == Skill.PIECE_SAFETY }
        val moments = Skills.moments(games, Skill.PIECE_SAFETY)
        render("c2_skill") {
            SkillContent(SkillUiState(Skill.PIECE_SAFETY, score, CoachTabCopy.pattern(Skill.PIECE_SAFETY, score, map), moments, moments.size, games.size), {}, {}, {})
        }
    }

    @Test fun c3Progress() {
        val games = reviewedGames()
        render("c3_progress") {
            ProgressContent(
                ProgressUiState(
                    loading = false, finished = games.size, opponents = CoachTabCopy.opponentScores(games.map { it.record }), reviewed = games.size,
                    blunders = listOf(2.0, 1.5, 1.0, 1.0), phases = ProgressFacts.phases(games),
                ),
                {},
            )
        }
    }

    @Test fun c4Think() {
        val (record, r) = friedLiver()
        val m = r.moments.last()
        val drill = SavedPosition("d", record.id, m.ply, m.fen, "b", record.opponentId, m.played.uci(), m.better?.uci(), Skill.PIECE_SAFETY.name, 0)
        val position = app.chessmind.chess.Position.fromFen(m.fen)
        render("c4_think") {
            ThinkContent(
                ThinkUiState(
                    loading = false, queue = listOf(drill, drill), position = position, step = DrillStep.CANDIDATES,
                    loose = ThinkQueue.loose(position, position.sideToMove), candidates = listOfNotNull(m.better, m.played),
                    text = "Now pick up to two moves you’re considering. Move a piece to choose; nothing is played yet.",
                ),
                {}, ThinkActions(),
            )
        }
    }
}
