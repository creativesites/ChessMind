package app.chessmind

import app.chessmind.model.UserPreferences
import app.chessmind.testing.FakeAuthRepository
import app.chessmind.testing.FakeUserPreferencesRepository
import app.chessmind.testing.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class AppViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    @Test
    fun signedOutAlwaysOnboards() {
        val vm = AppViewModel(FakeAuthRepository(), FakeUserPreferencesRepository(UserPreferences(onboardingComplete = true)))
        assertEquals(AppState.Onboarding, vm.state.value)
    }

    @Test
    fun signedInButNotOnboardedStaysInOnboarding() {
        val auth = FakeAuthRepository().apply { setUser(userFor("dana@example.com")) }
        val prefs = FakeUserPreferencesRepository()
        val vm = AppViewModel(auth, prefs)
        assertEquals(AppState.Onboarding, vm.state.value)
        prefs.state.value = UserPreferences(onboardingComplete = true)
        assertEquals(AppState.Main, vm.state.value)
    }

    @Test
    fun signingOutReturnsToOnboarding() {
        val auth = FakeAuthRepository().apply { setUser(userFor("dana@example.com")) }
        val vm = AppViewModel(auth, FakeUserPreferencesRepository(UserPreferences(onboardingComplete = true)))
        assertEquals(AppState.Main, vm.state.value)
        auth.setUser(null)
        assertEquals(AppState.Onboarding, vm.state.value)
    }
}
