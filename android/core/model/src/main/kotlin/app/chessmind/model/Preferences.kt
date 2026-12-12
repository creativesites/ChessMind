package app.chessmind.model

enum class CoachLevel(val label: String, val summary: String) {
    SUBTLE("Subtle", "A nudge, only for blunders"),
    GUIDED("Guided", "Questions that make you look"),
    DIRECT("Direct", "Clear explanations and better moves"),
}

enum class BoardStyle(val label: String, val summary: String) {
    THREE_D("3D stage", "Sculpted pieces, light and depth"),
    TWO_D("2D classic", "Flat, fast, maximum clarity"),
}

/** Board colour themes (docs/UI_REFERENCE.md §1). Colours are ARGB. */
enum class BoardTheme(val label: String, val light: Long, val dark: Long) {
    FOREST("Forest", 0xFFD9CBB0, 0xFF2C5446),
    WALNUT("Walnut", 0xFFE6CFA8, 0xFF7B5536),
    SLATE("Slate", 0xFFCFD5DD, 0xFF3F4C5E),
}

data class UserPreferences(
    val onboardingComplete: Boolean = false,
    val experience: Experience? = null,
    val seedRating: Int? = null,
    val coachLevel: CoachLevel = CoachLevel.GUIDED,
    val boardStyle: BoardStyle = BoardStyle.THREE_D,
    val boardTheme: BoardTheme = BoardTheme.FOREST,
    val showCoordinates: Boolean = true,
    val showLegalMoves: Boolean = true,
    val confirmMoves: Boolean = false,
    /** Move, capture and check sounds on the board. */
    val moveSounds: Boolean = true,
    /** Q-P7: richer explanations via cloud AI, on by default with disclosure. */
    val cloudExplanations: Boolean = true,
)
