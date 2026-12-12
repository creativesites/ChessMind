package app.chessmind.common

/** Client-side input checks for fast feedback only. The server and Firebase Auth remain authoritative. */
object CredentialsValidator {
    const val MIN_PASSWORD = 8
    private val EMAIL = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")

    fun emailError(email: String): String? =
        if (EMAIL.matches(email.trim())) null else "Enter a valid email address"

    fun passwordError(password: String): String? =
        if (password.length >= MIN_PASSWORD) null else "Use at least $MIN_PASSWORD characters"
}
