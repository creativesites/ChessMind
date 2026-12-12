package app.chessmind.common

/** Errors the UI knows how to describe (docs/ARCHITECTURE.md §3.1). */
sealed interface AppError {
    data object Network : AppError
    data object NotConfigured : AppError
    data object RateLimited : AppError
    data class Validation(val field: String, val message: String) : AppError
    data class Auth(val reason: AuthFailure) : AppError
    data class Unknown(val message: String?) : AppError
}

enum class AuthFailure {
    INVALID_EMAIL, WEAK_PASSWORD, EMAIL_IN_USE, WRONG_CREDENTIALS, USER_DISABLED, RECENT_LOGIN_REQUIRED, CANCELLED,
}

sealed interface AppResult<out T> {
    data class Ok<T>(val value: T) : AppResult<T>
    data class Err(val error: AppError) : AppResult<Nothing>

    val isOk: Boolean get() = this is Ok
}

inline fun <T, R> AppResult<T>.map(f: (T) -> R): AppResult<R> = when (this) {
    is AppResult.Ok -> AppResult.Ok(f(value))
    is AppResult.Err -> this
}

/** Plain-language message for an error, following the copy rules in UI_REFERENCE.md §7. */
fun AppError.message(): String = when (this) {
    AppError.Network -> "You’re offline. Check your connection and try again."
    AppError.NotConfigured -> "This build isn’t connected to an account server yet."
    AppError.RateLimited -> "Too many attempts. Wait a minute and try again."
    is AppError.Validation -> message
    is AppError.Unknown -> "Something went wrong. Try again."
    is AppError.Auth -> when (reason) {
        AuthFailure.INVALID_EMAIL -> "Enter a valid email address"
        AuthFailure.WEAK_PASSWORD -> "Use at least 8 characters"
        AuthFailure.EMAIL_IN_USE -> "That email already has an account. Sign in instead."
        AuthFailure.WRONG_CREDENTIALS -> "That email and password don’t match"
        AuthFailure.USER_DISABLED -> "This account has been disabled"
        AuthFailure.RECENT_LOGIN_REQUIRED -> "For your security, sign in again first"
        AuthFailure.CANCELLED -> "Sign-in was cancelled"
    }
}
