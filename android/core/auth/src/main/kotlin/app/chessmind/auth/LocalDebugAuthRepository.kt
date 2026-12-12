package app.chessmind.auth

import android.content.SharedPreferences
import app.chessmind.common.AppError
import app.chessmind.common.AppResult
import app.chessmind.common.AuthFailure
import app.chessmind.common.CredentialsValidator
import app.chessmind.model.AuthUser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.SecureRandom
import java.util.Base64
import java.util.UUID
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Stand-in for Firebase Auth on **debuggable builds that have no `google-services.json`**, so the app can be
 * developed and tested before the Firebase project exists. Accounts live only on this device. It is never selected in
 * a release build (see [AuthModule]); Settings labels it "Local test account".
 */
class LocalDebugAuthRepository(
    private val prefs: SharedPreferences,
    /**
     * Test builds that skip sign-in (`SKIP_SIGN_IN`, debug only): a local "Test player" is signed in automatically
     * whenever the app starts signed out, so testers go straight past the account step.
     */
    autoSignIn: Boolean = false,
) : AuthRepository {
    private val user = MutableStateFlow(
        load(prefs.getString(KEY_CURRENT, null) ?: if (autoSignIn) createTester() else null),
    )
    override val currentUser: StateFlow<AuthUser?> = user.asStateFlow()
    override val backend = AuthBackend.LOCAL_DEBUG

    override suspend fun signIn(email: String, password: String): AppResult<AuthUser> {
        val key = email.trim().lowercase()
        validate(key, password)?.let { return it }
        val stored = prefs.getString("acct.$key", null) ?: return AppResult.Err(AppError.Auth(AuthFailure.WRONG_CREDENTIALS))
        val (uid, salt, hash) = stored.split(':')
        if (hash(password, salt) != hash) return AppResult.Err(AppError.Auth(AuthFailure.WRONG_CREDENTIALS))
        return AppResult.Ok(setCurrent(uid))
    }

    override suspend fun createAccount(email: String, password: String): AppResult<AuthUser> {
        val key = email.trim().lowercase()
        validate(key, password)?.let { return it }
        if (prefs.contains("acct.$key")) return AppResult.Err(AppError.Auth(AuthFailure.EMAIL_IN_USE))
        val uid = "local-" + UUID.randomUUID().toString().take(12)
        val salt = Base64.getEncoder().encodeToString(ByteArray(16).also { SecureRandom().nextBytes(it) })
        prefs.edit()
            .putString("acct.$key", "$uid:$salt:${hash(password, salt)}")
            .putString("user.$uid.email", key)
            .putBoolean("user.$uid.verified", false)
            .apply()
        return AppResult.Ok(setCurrent(uid))
    }

    override suspend fun signInWithGoogle(idToken: String): AppResult<AuthUser> = AppResult.Err(AppError.NotConfigured)

    override suspend fun sendPasswordReset(email: String): AppResult<Unit> =
        CredentialsValidator.emailError(email)?.let { AppResult.Err(AppError.Validation("email", it)) } ?: AppResult.Ok(Unit)

    /** Simulates the email round trip: the next [reload] marks the address verified. */
    override suspend fun sendEmailVerification(): AppResult<Unit> {
        val uid = user.value?.uid ?: return AppResult.Err(AppError.Unknown("not signed in"))
        prefs.edit().putBoolean("user.$uid.pending", true).apply()
        return AppResult.Ok(Unit)
    }

    override suspend fun reload(): AppResult<AuthUser?> {
        val uid = user.value?.uid ?: return AppResult.Ok(null)
        if (prefs.getBoolean("user.$uid.pending", false)) prefs.edit().putBoolean("user.$uid.verified", true).apply()
        return AppResult.Ok(setCurrent(uid))
    }

    override suspend fun signOut() {
        prefs.edit().remove(KEY_CURRENT).apply()
        user.value = null
    }

    override suspend fun deleteAccount(): AppResult<Unit> {
        val current = user.value ?: return AppResult.Err(AppError.Unknown("not signed in"))
        val edit = prefs.edit().remove(KEY_CURRENT)
        prefs.all.keys.filter { it.startsWith("user.${current.uid}.") }.forEach(edit::remove)
        current.email?.let { edit.remove("acct.$it") }
        edit.apply()
        user.value = null
        return AppResult.Ok(Unit)
    }

    private fun validate(email: String, password: String): AppResult.Err? {
        CredentialsValidator.emailError(email)?.let { return AppResult.Err(AppError.Auth(AuthFailure.INVALID_EMAIL)) }
        CredentialsValidator.passwordError(password)?.let { return AppResult.Err(AppError.Auth(AuthFailure.WEAK_PASSWORD)) }
        return null
    }

    private fun setCurrent(uid: String): AuthUser {
        prefs.edit().putString(KEY_CURRENT, uid).apply()
        return load(uid)!!.also { user.value = it }
    }

    private fun load(uid: String?): AuthUser? {
        if (uid == null) return null
        val email = prefs.getString("user.$uid.email", null) ?: return null
        return AuthUser(uid, email, prefs.getString("user.$uid.name", null), prefs.getBoolean("user.$uid.verified", false), signedInWithGoogle = false)
    }

    /** The automatic test account. It has no password, so it can't be signed into from the form. */
    private fun createTester(): String {
        prefs.edit()
            .putString("user.$TESTER_UID.email", TESTER_EMAIL)
            .putString("user.$TESTER_UID.name", "Test player")
            .putBoolean("user.$TESTER_UID.verified", true)
            .putString(KEY_CURRENT, TESTER_UID)
            .apply()
        return TESTER_UID
    }

    private fun hash(password: String, salt: String): String {
        val spec = PBEKeySpec(password.toCharArray(), Base64.getDecoder().decode(salt), 10_000, 256)
        val bytes = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return Base64.getEncoder().encodeToString(bytes)
    }

    private companion object {
        const val KEY_CURRENT = "current_uid"
        const val TESTER_UID = "local-tester"
        const val TESTER_EMAIL = "tester@chessmind.test"
    }
}
