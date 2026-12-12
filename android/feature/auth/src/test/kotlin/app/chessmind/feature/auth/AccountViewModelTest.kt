package app.chessmind.feature.auth

import app.chessmind.common.AppError
import app.chessmind.common.AppResult
import app.chessmind.common.AuthFailure
import app.chessmind.testing.FakeAuthRepository
import app.chessmind.testing.MainDispatcherRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class AccountViewModelTest {
    @get:Rule val main = MainDispatcherRule()
    private val auth = FakeAuthRepository()
    // Lazy: view models must be created after MainDispatcherRule has installed the test Main dispatcher.
    private val vm by lazy { AccountViewModel(auth) }

    @Test
    fun clientSideValidationStopsBadInputWithoutCallingFirebase() {
        vm.onEmail("not-an-email")
        vm.onPassword("short")
        vm.submit()
        assertEquals("Enter a valid email address", vm.state.value.emailError)
        assertEquals("Use at least 8 characters", vm.state.value.passwordError)
        assertTrue(auth.calls.isEmpty())
    }

    @Test
    fun createAccountCompletesAsNewAccount() {
        vm.onEmail("dana@example.com")
        vm.onPassword("knightsafe")
        vm.submit()
        assertEquals(SignedIn(created = true, verificationSent = true), vm.state.value.done)
        assertEquals("", vm.state.value.password)
        vm.onDoneHandled()
        assertNull(vm.state.value.done)
    }

    @Test
    fun signInDoesNotApplyNewPasswordRules() {
        auth.accounts["old@example.com"] = "short1"
        vm.setMode(AccountMode.SIGN_IN)
        vm.onEmail("old@example.com")
        vm.onPassword("short1")
        vm.submit()
        assertEquals(SignedIn(created = false, verificationSent = false), vm.state.value.done)
    }

    @Test
    fun wrongPasswordShowsUnderPasswordField() {
        vm.setMode(AccountMode.SIGN_IN)
        vm.onEmail("who@example.com")
        vm.onPassword("whatever1")
        vm.submit()
        assertEquals("That email and password don’t match", vm.state.value.passwordError)
        assertFalse(vm.state.value.busy)
        vm.onPassword("again")
        assertNull("typing clears the error", vm.state.value.passwordError)
    }

    @Test
    fun existingEmailOnCreateShowsUnderEmail() {
        auth.accounts["dana@example.com"] = "x"
        vm.onEmail("dana@example.com")
        vm.onPassword("knightsafe")
        vm.submit()
        assertEquals("That email already has an account. Sign in instead.", vm.state.value.emailError)
    }

    @Test
    fun networkErrorIsAFormError() {
        auth.nextError = AppError.Network
        vm.onEmail("dana@example.com")
        vm.onPassword("knightsafe")
        vm.submit()
        assertEquals("You’re offline. Check your connection and try again.", vm.state.value.formError)
    }

    @Test
    fun cancelledGoogleSheetIsSilent() {
        vm.onGoogleToken(AppResult.Err(AppError.Auth(AuthFailure.CANCELLED)))
        assertNull(vm.state.value.formError)
        assertTrue(auth.calls.isEmpty())
    }

    @Test
    fun googleTokenSignsIn() {
        vm.onGoogleToken(AppResult.Ok("token"))
        assertEquals(listOf("google"), auth.calls)
        assertNotNull(vm.state.value.done)
    }

    @Test
    fun resetSheetValidatesThenSends() {
        vm.onEmail("dana@example.com")
        vm.openReset()
        assertEquals("dana@example.com", vm.state.value.reset?.email)
        vm.onResetEmail("nope")
        vm.sendReset()
        assertEquals("Enter a valid email address", vm.state.value.reset?.error)
        vm.onResetEmail("dana@example.com")
        vm.sendReset()
        assertTrue(vm.state.value.reset!!.sent)
        assertEquals(listOf("reset:dana@example.com"), auth.calls)
        vm.closeReset()
        assertNull(vm.state.value.reset)
    }
}
