package app.chessmind.feature.settings

import app.chessmind.common.AppError
import app.chessmind.common.AuthFailure
import app.chessmind.model.BoardTheme
import app.chessmind.model.UserPreferences
import app.chessmind.testing.FakeAuthRepository
import app.chessmind.testing.FakeUserPreferencesRepository
import app.chessmind.testing.MainDispatcherRule
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import app.chessmind.testing.FakeGameRepository
import org.junit.Rule
import org.junit.Test

class SettingsViewModelTest {
    @get:Rule val main = MainDispatcherRule()
    private val auth = FakeAuthRepository().apply { setUser(userFor("dana@example.com", verified = true)) }
    private val prefs = FakeUserPreferencesRepository(UserPreferences(onboardingComplete = true, seedRating = 1180))
    private val games = FakeGameRepository()
    private var learningCleared = 0
    private val vm by lazy { SettingsViewModel(auth, prefs, games) { learningCleared++ } }

    @Test
    fun updatesPreferences() = runTest(main.dispatcher) {
        backgroundScope.launch { vm.state.collect {} }
        vm.update { it.copy(boardTheme = BoardTheme.WALNUT) }
        assertEquals(BoardTheme.WALNUT, vm.state.value.prefs.boardTheme)
    }

    @Test
    fun signOutClearsDevicePreferences() = runTest(main.dispatcher) {
        vm.signOut()
        assertNull(auth.currentUser.value)
        assertEquals(UserPreferences(), prefs.state.value)
        assertEquals(1, games.cleared)
        assertEquals(1, learningCleared)
    }

    @Test
    fun deleteNeedsConfirmationAndClearsData() = runTest(main.dispatcher) {
        backgroundScope.launch { vm.state.collect {} }
        vm.askDelete()
        assertTrue(auth.calls.isEmpty())
        vm.confirmDelete()
        assertEquals(listOf("delete"), auth.calls)
        assertNull(auth.currentUser.value)
        assertEquals(UserPreferences(), prefs.state.value)
        assertNull(vm.state.value.delete)
    }

    @Test
    fun deleteRequiringRecentLoginKeepsDataAndExplains() = runTest(main.dispatcher) {
        backgroundScope.launch { vm.state.collect {} }
        auth.deleteError = AppError.Auth(AuthFailure.RECENT_LOGIN_REQUIRED)
        vm.askDelete()
        vm.confirmDelete()
        assertTrue(vm.state.value.delete!!.needsReauth)
        assertTrue(prefs.state.value.onboardingComplete)
    }
}
