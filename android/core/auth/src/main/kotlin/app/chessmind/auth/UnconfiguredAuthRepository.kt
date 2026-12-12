package app.chessmind.auth

import app.chessmind.common.AppError
import app.chessmind.common.AppResult
import app.chessmind.model.AuthUser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Release build without Firebase configuration: every account action explains that the build isn't connected. */
class UnconfiguredAuthRepository : AuthRepository {
    override val currentUser: StateFlow<AuthUser?> = MutableStateFlow(null)
    override val backend = AuthBackend.UNCONFIGURED
    private val err = AppResult.Err(AppError.NotConfigured)

    override suspend fun signIn(email: String, password: String) = err
    override suspend fun createAccount(email: String, password: String) = err
    override suspend fun signInWithGoogle(idToken: String) = err
    override suspend fun sendPasswordReset(email: String) = err
    override suspend fun sendEmailVerification() = err
    override suspend fun reload(): AppResult<AuthUser?> = AppResult.Ok(null)
    override suspend fun signOut() = Unit
    override suspend fun deleteAccount() = err
}
