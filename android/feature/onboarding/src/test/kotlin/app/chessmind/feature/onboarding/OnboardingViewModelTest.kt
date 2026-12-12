package app.chessmind.feature.onboarding

import app.chessmind.chess.Squares
import app.chessmind.model.BoardStyle
import app.chessmind.model.CoachLevel
import app.chessmind.model.Experience
import app.chessmind.testing.FakeUserPreferencesRepository
import app.chessmind.testing.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class OnboardingViewModelTest {
    @get:Rule val main = MainDispatcherRule()
    private val prefs = FakeUserPreferencesRepository()
    private val vm by lazy { OnboardingViewModel(prefs) }

    @Test
    fun experienceIsRequiredBeforeContinuing() {
        vm.next()
        assertEquals(OnboardingStep.EXPERIENCE, vm.state.value.step)
        vm.next()
        assertEquals("no choice yet", OnboardingStep.EXPERIENCE, vm.state.value.step)
        vm.chooseExperience(Experience.CASUAL)
        vm.next()
        assertEquals(OnboardingStep.COACH_VOICE, vm.state.value.step)
        assertEquals(900, prefs.state.value.seedRating)
    }

    @Test
    fun onlineRatingIsDiscountedAndSanitised() {
        vm.chooseExperience(Experience.ONLINE)
        assertEquals(1150, vm.state.value.seedEstimate)
        vm.onOnlineRating("1,3a00x9")
        assertEquals("1300", vm.state.value.onlineRating)
        assertEquals(1240, vm.state.value.seedEstimate)
    }

    @Test
    fun newAccountMeetsAdaThenFinishes() {
        vm.next(); vm.chooseExperience(Experience.LEARNING); vm.next()
        vm.chooseCoachLevel(CoachLevel.DIRECT); vm.next()
        vm.chooseBoard(BoardStyle.TWO_D); vm.next()
        assertEquals(OnboardingStep.ACCOUNT, vm.state.value.step)

        var finished = false
        vm.onSignedIn(created = true, verificationSent = true) { finished = true }
        assertEquals(OnboardingStep.FIRST_OPPONENT, vm.state.value.step)
        assertTrue(vm.state.value.verificationSent)
        assertFalse(finished)

        vm.finish { finished = true }
        assertTrue(finished)
        with(prefs.state.value) {
            assertTrue(onboardingComplete)
            assertEquals(650, seedRating)
            assertEquals(CoachLevel.DIRECT, coachLevel)
            assertEquals(BoardStyle.TWO_D, boardStyle)
        }
    }

    @Test
    fun returningPlayerSkipsStraightIn() {
        vm.alreadyHaveAccount()
        assertEquals(OnboardingStep.ACCOUNT, vm.state.value.step)
        var finished = false
        vm.onSignedIn(created = false, verificationSent = false) { finished = true }
        assertTrue(finished)
        assertTrue(prefs.state.value.onboardingComplete)
    }

    @Test
    fun backFromSignInOnlyReturnsToWelcome() {
        vm.alreadyHaveAccount()
        vm.back()
        assertEquals(OnboardingStep.WELCOME, vm.state.value.step)
        assertFalse(vm.state.value.signInOnly)
    }

    @Test
    fun coachDemoEvidenceComesFromTheRulesLibrary() {
        assertEquals(listOf("c5", "e5", "c6"), CoachDemo.attackers.map(Squares::name))
        assertEquals(listOf("c3"), CoachDemo.defenders.map(Squares::name))
        assertEquals(
            "Nd4 loses the knight: three pieces attack d4 and only the c3 pawn defends it.",
            CoachDemo.line(CoachLevel.DIRECT),
        )
        assertEquals(1, CoachDemo.marks(CoachLevel.SUBTLE).size)
        assertEquals(3, CoachDemo.arrows(CoachLevel.DIRECT).size)
    }
}
