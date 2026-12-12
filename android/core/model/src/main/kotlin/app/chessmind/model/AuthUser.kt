package app.chessmind.model

data class AuthUser(
    val uid: String,
    val email: String?,
    val displayName: String?,
    val isEmailVerified: Boolean,
    val signedInWithGoogle: Boolean,
) {
    /** Name shown in the app: display name, else the part of the email before "@". */
    val shownName: String
        get() = displayName?.takeIf { it.isNotBlank() }
            ?: email?.substringBefore('@')?.replaceFirstChar { it.uppercase() }
            ?: "Player"
}
