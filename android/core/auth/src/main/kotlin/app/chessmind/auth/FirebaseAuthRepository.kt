package app.chessmind.auth

import app.chessmind.common.AppError
import app.chessmind.common.AppResult
import app.chessmind.common.AuthFailure
import app.chessmind.common.CredentialsValidator
import app.chessmind.model.AuthUser
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await

class FirebaseAuthRepository(private val auth: FirebaseAuth) : AuthRepository {
    private val user = MutableStateFlow(auth.currentUser?.toModel())
    override val currentUser: StateFlow<AuthUser?> = user.asStateFlow()
    override val backend = AuthBackend.FIREBASE

    init {
        auth.addAuthStateListener { user.value = it.currentUser?.toModel() }
    }

    override suspend fun signIn(email: String, password: String) = guard {
        auth.signInWithEmailAndPassword(email.trim(), password).await().user!!.toModel()
    }

    override suspend fun createAccount(email: String, password: String) = guard {
        val created = auth.createUserWithEmailAndPassword(email.trim(), password).await().user!!
        // Best effort: a failed verification email must not fail account creation; Home offers "resend".
        runCatching { created.sendEmailVerification().await() }
        created.toModel()
    }

    override suspend fun signInWithGoogle(idToken: String) = guard {
        auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await().user!!.toModel()
    }

    override suspend fun sendPasswordReset(email: String): AppResult<Unit> {
        CredentialsValidator.emailError(email)?.let { return AppResult.Err(AppError.Validation("email", it)) }
        return when (val r = guard { auth.sendPasswordResetEmail(email.trim()).await(); Unit }) {
            // Don't reveal whether the address has an account.
            is AppResult.Err -> if (r.error is AppError.Auth) AppResult.Ok(Unit) else r
            is AppResult.Ok -> r
        }
    }

    override suspend fun sendEmailVerification() = guard {
        (auth.currentUser ?: throw IllegalStateException("Not signed in")).sendEmailVerification().await()
        Unit
    }

    override suspend fun reload() = guard {
        auth.currentUser?.reload()?.await()
        auth.currentUser?.toModel().also { user.value = it }
    }

    override suspend fun signOut() = auth.signOut()

    override suspend fun deleteAccount() = guard {
        (auth.currentUser ?: throw IllegalStateException("Not signed in")).delete().await()
        Unit
    }

    private inline fun <T> guard(block: () -> T): AppResult<T> = try {
        AppResult.Ok(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        AppResult.Err(FirebaseErrors.map(e))
    }
}

internal fun FirebaseUser.toModel() = AuthUser(
    uid = uid,
    email = email,
    displayName = displayName,
    isEmailVerified = isEmailVerified,
    signedInWithGoogle = providerData.any { it.providerId == GoogleAuthProvider.PROVIDER_ID },
)

/** Maps Firebase exceptions to app errors. Order matters: the weak-password exception is a credentials exception. */
object FirebaseErrors {
    fun map(e: Throwable): AppError = when (e) {
        is FirebaseNetworkException -> AppError.Network
        is FirebaseTooManyRequestsException -> AppError.RateLimited
        is FirebaseAuthWeakPasswordException -> AppError.Auth(AuthFailure.WEAK_PASSWORD)
        is FirebaseAuthUserCollisionException -> AppError.Auth(AuthFailure.EMAIL_IN_USE)
        is FirebaseAuthRecentLoginRequiredException -> AppError.Auth(AuthFailure.RECENT_LOGIN_REQUIRED)
        is FirebaseAuthInvalidUserException ->
            if (e.errorCode == "ERROR_USER_DISABLED") AppError.Auth(AuthFailure.USER_DISABLED) else AppError.Auth(AuthFailure.WRONG_CREDENTIALS)
        is FirebaseAuthInvalidCredentialsException ->
            if (e.errorCode == "ERROR_INVALID_EMAIL") AppError.Auth(AuthFailure.INVALID_EMAIL) else AppError.Auth(AuthFailure.WRONG_CREDENTIALS)
        is FirebaseAuthException -> AppError.Unknown(e.errorCode)
        else -> AppError.Unknown(e::class.simpleName)
    }
}
