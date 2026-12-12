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
import app.chessmind.feature.coach.CoachScreen
import app.chessmind.feature.history.GamesScreen
import app.chessmind.feature.history.GamesViewModel
import app.chessmind.feature.history.ReplayScreen
import app.chessmind.feature.history.ReplayViewModel
import app.chessmind.feature.match.ClockUi
import app.chessmind.feature.match.CoachPanel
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

    private fun render(name: String, content: @Composable () -> Unit) {
        compose.setContent { ChessMindTheme(content) }
        compose.mainClock.advanceTimeBy(1_000)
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

    @Test fun home() = render("home") { HomeScreen({}, {}, {}, {}, viewModel = HomeViewModel(auth, prefs)) }
    @Test fun play() = render("play") { PlayScreen(onStartMatch = {}, initialOpponentId = "marco", viewModel = PlayViewModel(prefs)) }
    @Test fun p4PreGame() = render("p4_pregame") {
        PlayScreen(onStartMatch = {}, initialOpponentId = "tomasz", openSetup = true, viewModel = PlayViewModel(prefs))
    }
    @Test fun coach() = render("coach") { CoachScreen(onPlayCoached = {}, onOpenSettings = {}) }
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
        render("games") { GamesScreen({}, {}, {}, viewModel = GamesViewModel(repo)) }
    }
    @Test fun replay() {
        val repo = FakeGameRepository()
        kotlinx.coroutines.runBlocking { repo.save(record("g1", "tomasz", System.currentTimeMillis(), "0-1", Termination.CHECKMATE, 12)) }
        render("replay") {
            ReplayScreen({}, viewModel = ReplayViewModel(SavedStateHandle(mapOf("gameId" to "g1")), repo, prefs))
        }
    }
    @Test fun settings() = render("settings") { SettingsScreen({}, "0.1.0", viewModel = SettingsViewModel(auth, prefs, FakeGameRepository())) }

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

    private fun match(name: String, s: MatchUiState) = render(name) {
        MatchContent(s, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {})
    }

    @Test fun g1Match() = match("g1_match", matchState())
    @Test fun g1Thinking() = match("g1_thinking", matchState(italian.play("Re1")).copy(thinking = true))
    @Test fun g4Hint() = match(
        "g4_hint",
        matchState().copy(
            coach = CoachPanel("Hint", "Your knight could do more. Where would it be happiest?", canReveal = true),
            hintFrom = app.chessmind.chess.Squares.parse("b1"),
        ),
    )
    @Test fun g4HintRevealed() {
        val m = app.chessmind.chess.San.parse(italian.position, "Nbd2")
        match("g4_hint_revealed", matchState().copy(coach = CoachPanel("Hint", "Nbd2. It improves your position.", false), hintFrom = m.from, hintMove = m))
    }
    @Test fun g0Versus() = match("g0_versus", matchState(Game(), MatchPhase.VERSUS))
    @Test fun g7GameOver() {
        val mate = Game.fromSanMoves("e4 e5 Bc4 Nc6 Qh5 Nf6 Qxf7#".split(" "))
        match(
            "g7_game_over",
            matchState(mate, MatchPhase.OVER).copy(
                outcome = MatchOutcome(GameResult.WHITE_WINS, Termination.CHECKMATE, GameRecord.Outcome.WIN),
                hints = 1, takebacks = 2,
            ),
        )
    }

    private fun record(id: String, opp: String, at: Long, result: String?, t: Termination?, plies: Int): GameRecord {
        val moves = Game.fromSanMoves("e4 e5 Nf3 Nc6 Bc4 Bc5 c3 Nf6 d3 d6 O-O O-O".split(" ")).moves.map { it.uci() }
        return GameRecord(
            id = id, opponentId = opp, playerSide = "w", startedAt = at, updatedAt = at,
            moves = moves.take(plies),
            result = result, termination = t,
        )
    }
}
