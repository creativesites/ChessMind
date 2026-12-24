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

/**
 * Board colour themes (docs/UI_REFERENCE.md §1). Colours are ARGB. The 3D stage has its own, deeper square colours:
 * its lighting brightens the squares a lot, and ivory pieces disappeared on the flat theme's light squares.
 */
enum class BoardTheme(val label: String, val light: Long, val dark: Long, val light3d: Long, val dark3d: Long) {
    SAGE("Sage", 0xFFE9EBDF, 0xFF7C9171, 0xFF7C7F6B, 0xFF384733),
    GRAPHITE("Graphite", 0xFFE6E6E9, 0xFF8B8E96, 0xFF65676E, 0xFF2B2D33),
    WALNUT("Walnut", 0xFFEEE0CA, 0xFFAB8865, 0xFF946843, 0xFF4E2E19),
    OCEAN("Ocean", 0xFFE1E8EE, 0xFF7E97AD, 0xFF5C6E80, 0xFF26384A),
    ;

    companion object {
        /** The theme that replaced one an earlier version saved under [name], if it did. */
        fun renamed(name: String?): BoardTheme? = when (name) {
            "FOREST" -> SAGE
            "SLATE", "MARBLE" -> GRAPHITE
            "MIDNIGHT" -> OCEAN
            else -> null
        }
    }
}

/** The 3D set's materials. Colours are RGB. */
enum class PieceSet(val label: String, val white: Int, val black: Int) {
    CLASSIC("Ivory & obsidian", 0xEFE6D3, 0x121317),
    WOOD("Boxwood & rosewood", 0xE9C891, 0x3B1E14),
}

/**
 * How pieces move (motion spec §5). [scale] multiplies every board timing; [OFF] places pieces without travel.
 * The system's "Remove animations" setting is honoured on top of this.
 */
enum class MotionProfile(val label: String, val summary: String, val scale: Float) {
    NATURAL("Natural", "Smooth and balanced", 1f),
    RELAXED("Relaxed", "Slower and more deliberate", 1.3f),
    FAST("Fast", "Quick, for fast games", 0.45f),
    OFF("Off", "Pieces go straight to their squares", 0f),
}

/**
 * The player's own view of the 3D board, set with two fingers: [tilt] is the camera's angle above the board
 * (radians), [turn] the rotation around it, [zoom] how close it is (1 = the whole board fits).
 */
data class CameraView(val tilt: Float = DEFAULT_TILT, val turn: Float = 0f, val zoom: Float = 1f) {
    val isDefault: Boolean get() = this == CameraView()

    fun clamped(): CameraView = CameraView(
        tilt.coerceIn(MIN_TILT, MAX_TILT),
        // Wrapped only when it has gone past half a turn, so an untouched view stays exactly the default.
        if (turn in -PI_F..PI_F) turn else ((turn + PI_F) % (2 * PI_F) + 2 * PI_F) % (2 * PI_F) - PI_F,
        zoom.coerceIn(MIN_ZOOM, MAX_ZOOM),
    )

    companion object {
        const val DEFAULT_TILT = 0.84f
        const val MIN_TILT = 0.5f
        const val MAX_TILT = 1.45f
        const val MIN_ZOOM = 0.8f
        const val MAX_ZOOM = 1.7f
        private const val PI_F = 3.1415927f
    }
}

/** Light or dark. [AUTO] follows the phone. */
enum class Appearance(val label: String) { AUTO("Auto"), LIGHT("Light"), DARK("Dark") }

/** The coach's personality: how things are said, never what the engine found. */
enum class CoachPersona(val label: String, val summary: String) {
    SAGE("Sage", "Calm and patient"),
    VEX("Vex", "Dry and sarcastic"),
    PIP("Pip", "Cheerful and funny"),
    OTTO("Otto", "Strict and to the point"),
}

data class UserPreferences(
    val onboardingComplete: Boolean = false,
    val experience: Experience? = null,
    val seedRating: Int? = null,
    val coachLevel: CoachLevel = CoachLevel.GUIDED,
    val boardStyle: BoardStyle = BoardStyle.THREE_D,
    val boardTheme: BoardTheme = BoardTheme.SAGE,
    val showCoordinates: Boolean = true,
    val showLegalMoves: Boolean = true,
    val confirmMoves: Boolean = false,
    /** Move, capture and check sounds on the board. */
    val moveSounds: Boolean = true,
    /** Taps on pick-up, landing, capture and check, independent of sound. */
    val haptics: Boolean = true,
    val motion: MotionProfile = MotionProfile.NATURAL,
    val pieceSet: PieceSet = PieceSet.CLASSIC,
    val camera: CameraView = CameraView(),
    /** Q-P7: richer explanations via cloud AI, on by default with disclosure. */
    val cloudExplanations: Boolean = true,
    val appearance: Appearance = Appearance.AUTO,
    val persona: CoachPersona = CoachPersona.SAGE,
)
