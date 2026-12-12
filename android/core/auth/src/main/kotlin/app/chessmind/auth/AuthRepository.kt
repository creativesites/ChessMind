package app.chessmind.auth

import app.chessmind.common.AppResult
import app.chessmind.model.AuthUser
import kotlinx.coroutines.flow.StateFlow

/**
 * Account access (docs/SECURITY_AND_PRIVACY.md §2). Firebase Auth is the identity provider; the client never decides
 * anything security-sensitive on its own — the backend verifies ID tokens on every call (M2).
 */
interface AuthRepository {
    /** `null` while signed out. Emits the current value immediately. */
    val currentUser: StateFlow<AuthUser?>

    /** Which implementation is active. Shown in Settings so a local debug build is never mistaken for a real account. */
    val backend: AuthBackend

    suspend fun signIn(email: String, password: String): AppResult<AuthUser>
    suspend fun createAccount(email: String, password: String): AppResult<AuthUser>
    suspend fun signInWithGoogle(idToken: String): AppResult<AuthUser>

    /** Always reports success for a well-formed email, so the screen can't be used to discover who has an account. */
    suspend fun sendPasswordReset(email: String): AppResult<Unit>
    suspend fun sendEmailVerification(): AppResult<Unit>

    /** Refreshes the signed-in user (e.g. after they tap the verification link). */
    suspend fun reload(): AppResult<AuthUser?>

    suspend fun signOut()

    /**
     * Deletes the identity. May fail with RECENT_LOGIN_REQUIRED, in which case the UI asks the person to sign in again.
     * Server-side data removal is orchestrated by the backend from M2 (DATA_MODEL.md §7).
     */
    suspend fun deleteAccount(): AppResult<Unit>
}

enum class AuthBackend { FIREBASE, LOCAL_DEBUG, UNCONFIGURED }
