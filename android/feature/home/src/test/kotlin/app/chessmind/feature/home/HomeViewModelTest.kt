package app.chessmind.feature.home

import app.chessmind.model.Opponents
import app.chessmind.model.UserPreferences
import app.chessmind.data.GameRecord
import app.chessmind.testing.FakeAuthRepository
import app.chessmind.testing.FakeGameRepository
import app.chessmind.testing.FakeUserPreferencesRepository
import app.chessmind.testing.MainDispatcherRule
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class HomeViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    @Test
    fun nextOpponentFollowsTheSeedRating() = runTest(main.dispatcher) {
        val auth = FakeAuthRepository()
        auth.setUser(auth.userFor("dana@example.com", verified = true))
        val vm = HomeViewModel(auth, FakeUserPreferencesRepository(UserPreferences(seedRating = 1240)), FakeGameRepository())
        backgroundScope.launch { vm.state.collect {} }
        val s = vm.state.first { it.user != null }
        assertEquals(Opponents.marco, s.next)
        assertEquals(1240, s.rating)
        assertFalse(s.needsVerification)
    }

    @Test
    fun unverifiedEmailAccountIsAskedToConfirm() = runTest(main.dispatcher) {
        val auth = FakeAuthRepository()
        auth.setUser(auth.userFor("dana@example.com", verified = false))
        val vm = HomeViewModel(auth, FakeUserPreferencesRepository(), FakeGameRepository())
        backgroundScope.launch { vm.state.collect {} }
        assertTrue(vm.state.first { it.user != null }.needsVerification)

        vm.checkVerification()
        assertEquals("Not verified yet. Tap the link in the email first.", vm.state.value.verifyNote)

        auth.setUser(auth.userFor("dana@example.com", verified = true))
        vm.checkVerification()
        assertNull(vm.state.value.verifyNote)
        assertFalse(vm.state.value.needsVerification)
    }

    @Test
    fun googleAccountsAreAlreadyVerified() = runTest(main.dispatcher) {
        val auth = FakeAuthRepository()
        auth.setUser(auth.userFor("g@example.com", verified = false, google = true))
        val vm = HomeViewModel(auth, FakeUserPreferencesRepository(), FakeGameRepository())
        backgroundScope.launch { vm.state.collect {} }
        assertFalse(vm.state.first { it.user != null }.needsVerification)
    }

    @Test
    fun anUnfinishedGameIsOfferedToResume() = runTest(main.dispatcher) {
        val auth = FakeAuthRepository()
        auth.setUser(auth.userFor("dana@example.com", verified = true))
        val games = FakeGameRepository()
        games.save(GameRecord("old", "ada", "w", 1, 1, moves = listOf("e2e4"), result = "1-0"))
        games.save(GameRecord("live", "elena", "w", 2, 2, moves = listOf("e2e4", "e7e5")))
        val vm = HomeViewModel(auth, FakeUserPreferencesRepository(UserPreferences(seedRating = 1240)), games)
        backgroundScope.launch { vm.state.collect {} }
        val s = vm.state.first { it.live != null }
        assertEquals("live", s.live?.gameId)
        assertEquals(Opponents.elena, s.next)
        assertTrue(s.live!!.yourMove)

        games.save(GameRecord("live", "elena", "w", 2, 3, moves = listOf("e2e4", "e7e5", "g1f3")))
        assertFalse(vm.state.first { it.live?.yourMove == false }.live!!.yourMove)

        games.save(GameRecord("live", "elena", "w", 2, 4, moves = listOf("e2e4", "e7e5", "g1f3"), result = "0-1"))
        assertNull(vm.state.first { it.live == null }.live)
    }
}
