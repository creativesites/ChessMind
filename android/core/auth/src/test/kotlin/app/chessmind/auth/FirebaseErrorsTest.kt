package app.chessmind.auth

import app.chessmind.common.AppError
import app.chessmind.common.AuthFailure
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Firebase exception constructors touch Android classes, so this runs on Robolectric. */
@RunWith(RobolectricTestRunner::class)
class FirebaseErrorsTest {
    @Test fun network() = assertEquals(AppError.Network, FirebaseErrors.map(FirebaseNetworkException("offline")))

    @Test fun weakPasswordBeatsInvalidCredentials() = assertEquals(
        AppError.Auth(AuthFailure.WEAK_PASSWORD),
        FirebaseErrors.map(FirebaseAuthWeakPasswordException("ERROR_WEAK_PASSWORD", "weak", "short")),
    )

    @Test fun invalidEmail() = assertEquals(
        AppError.Auth(AuthFailure.INVALID_EMAIL),
        FirebaseErrors.map(FirebaseAuthInvalidCredentialsException("ERROR_INVALID_EMAIL", "bad")),
    )

    @Test fun wrongPasswordAndUnknownUserLookTheSame() {
        val wrong = AppError.Auth(AuthFailure.WRONG_CREDENTIALS)
        assertEquals(wrong, FirebaseErrors.map(FirebaseAuthInvalidCredentialsException("ERROR_WRONG_PASSWORD", "x")))
        assertEquals(wrong, FirebaseErrors.map(FirebaseAuthInvalidUserException("ERROR_USER_NOT_FOUND", "x")))
        assertEquals(AppError.Auth(AuthFailure.USER_DISABLED), FirebaseErrors.map(FirebaseAuthInvalidUserException("ERROR_USER_DISABLED", "x")))
    }

    @Test fun collision() = assertEquals(
        AppError.Auth(AuthFailure.EMAIL_IN_USE),
        FirebaseErrors.map(FirebaseAuthUserCollisionException("ERROR_EMAIL_ALREADY_IN_USE", "x")),
    )

    @Test fun anythingElseIsUnknownWithoutLeakingTheMessage() {
        val e = FirebaseErrors.map(IllegalStateException("user@example.com did something"))
        assertEquals(AppError.Unknown("IllegalStateException"), e)
    }
}
