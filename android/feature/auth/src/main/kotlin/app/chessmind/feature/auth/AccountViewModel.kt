package app.chessmind.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.chessmind.auth.AuthBackend
import app.chessmind.auth.AuthRepository
import app.chessmind.common.AppError
import app.chessmind.common.AppResult
import app.chessmind.common.AuthFailure
import app.chessmind.common.CredentialsValidator
import app.chessmind.common.message
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class AccountMode { CREATE, SIGN_IN }

/** How the person got in. `created` drives onboarding: new accounts meet their first opponent, returning ones go home. */
data class SignedIn(val created: Boolean, val verificationSent: Boolean)

data class ResetState(val email: String = "", val error: String? = null, val busy: Boolean = false, val sent: Boolean = false)

data class AccountUiState(
    val mode: AccountMode = AccountMode.CREATE,
    val email: String = "",
    val password: String = "",
    val emailError: String? = null,
    val passwordError: String? = null,
    /** Errors that don't belong to one field (offline, rate-limited, Google cancelled…). */
    val formError: String? = null,
    val busy: Boolean = false,
    val reset: ResetState? = null,
    val backend: AuthBackend = AuthBackend.FIREBASE,
    val done: SignedIn? = null,
)

@HiltViewModel
class AccountViewModel @Inject constructor(private val auth: AuthRepository) : ViewModel() {
    private val _state = MutableStateFlow(AccountUiState(backend = auth.backend))
    val state: StateFlow<AccountUiState> = _state.asStateFlow()

    init {
        // Already signed in (e.g. the automatic test player on builds that skip sign-in): nothing to ask for.
        if (auth.currentUser.value != null) _state.update { it.copy(done = SignedIn(created = true, verificationSent = false)) }
    }

    fun setMode(mode: AccountMode) = _state.update { it.copy(mode = mode, emailError = null, passwordError = null, formError = null) }
    fun toggleMode() = setMode(if (_state.value.mode == AccountMode.CREATE) AccountMode.SIGN_IN else AccountMode.CREATE)
    fun onEmail(v: String) = _state.update { it.copy(email = v, emailError = null, formError = null) }
    fun onPassword(v: String) = _state.update { it.copy(password = v, passwordError = null, formError = null) }

    fun submit() {
        val s = _state.value
        if (s.busy) return
        val emailError = CredentialsValidator.emailError(s.email)
        // Only new passwords get the length rule; an existing account's password is whatever it is.
        val passwordError = when {
            s.mode == AccountMode.CREATE -> CredentialsValidator.passwordError(s.password)
            s.password.isEmpty() -> "Enter your password"
            else -> null
        }
        if (emailError != null || passwordError != null) {
            _state.update { it.copy(emailError = emailError, passwordError = passwordError) }
            return
        }
        _state.update { it.copy(busy = true, formError = null) }
        viewModelScope.launch {
            val result = if (s.mode == AccountMode.CREATE) auth.createAccount(s.email, s.password) else auth.signIn(s.email, s.password)
            when (result) {
                is AppResult.Ok -> _state.update {
                    it.copy(busy = false, password = "", done = SignedIn(created = s.mode == AccountMode.CREATE, verificationSent = s.mode == AccountMode.CREATE))
                }
                is AppResult.Err -> showError(result.error)
            }
        }
    }

    /** Called with the outcome of the Credential Manager sheet (see [GoogleSignInButton]). */
    fun onGoogleToken(token: AppResult<String>) {
        when (token) {
            is AppResult.Err -> if (token.error != AppError.Auth(AuthFailure.CANCELLED)) showError(token.error)
            is AppResult.Ok -> {
                _state.update { it.copy(busy = true, formError = null) }
                viewModelScope.launch {
                    when (val r = auth.signInWithGoogle(token.value)) {
                        // Google can't tell us whether the account is new; first-time players still see onboarding
                        // because the app checks onboardingComplete on this device.
                        is AppResult.Ok -> _state.update { it.copy(busy = false, done = SignedIn(created = _state.value.mode == AccountMode.CREATE, verificationSent = false)) }
                        is AppResult.Err -> showError(r.error)
                    }
                }
            }
        }
    }

    fun onDoneHandled() = _state.update { it.copy(done = null) }

    // ---- password reset sheet

    fun openReset() = _state.update { it.copy(reset = ResetState(email = it.email)) }
    fun closeReset() = _state.update { it.copy(reset = null) }
    fun onResetEmail(v: String) = _state.update { it.copy(reset = it.reset?.copy(email = v, error = null)) }

    fun sendReset() {
        val r = _state.value.reset ?: return
        if (r.busy) return
        CredentialsValidator.emailError(r.email)?.let { e -> _state.update { it.copy(reset = r.copy(error = e)) }; return }
        _state.update { it.copy(reset = r.copy(busy = true)) }
        viewModelScope.launch {
            val result = auth.sendPasswordReset(r.email)
            _state.update {
                it.copy(
                    reset = when (result) {
                        is AppResult.Ok -> r.copy(busy = false, sent = true)
                        is AppResult.Err -> r.copy(busy = false, error = result.error.message())
                    },
                )
            }
        }
    }

    private fun showError(e: AppError) = _state.update {
        val base = it.copy(busy = false)
        when {
            e == AppError.Auth(AuthFailure.INVALID_EMAIL) -> base.copy(emailError = e.message())
            e == AppError.Auth(AuthFailure.EMAIL_IN_USE) -> base.copy(emailError = e.message())
            e == AppError.Auth(AuthFailure.WEAK_PASSWORD) -> base.copy(passwordError = e.message())
            e == AppError.Auth(AuthFailure.WRONG_CREDENTIALS) -> base.copy(passwordError = e.message())
            e is AppError.Validation -> base.copy(formError = e.message)
            else -> base.copy(formError = e.message())
        }
    }
}
