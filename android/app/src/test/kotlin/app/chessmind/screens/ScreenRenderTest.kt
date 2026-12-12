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
    @Test fun play() = render("play") { PlayScreen(onChallenge = {}, initialOpponentId = "marco") }
    @Test fun coach() = render("coach") { CoachScreen(onPlayCoached = {}, onOpenSettings = {}) }
    @Test fun games() = render("games") { GamesScreen(onPlayFirst = {}) }
    @Test fun settings() = render("settings") { SettingsScreen({}, "0.1.0", viewModel = SettingsViewModel(auth, prefs)) }
}
