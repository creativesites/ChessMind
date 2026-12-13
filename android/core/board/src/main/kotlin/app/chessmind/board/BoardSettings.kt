package app.chessmind.board

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import app.chessmind.chess.Squares
import app.chessmind.model.CameraView
import app.chessmind.model.MotionProfile
import app.chessmind.model.PieceSet
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * The player's board preferences that apply on every screen with a board, provided once at the app root so screens
 * don't each pass them through. Rules and game state never read this: it only shapes presentation.
 */
@Immutable
data class BoardSettings(
    val motion: MotionProfile = MotionProfile.NATURAL,
    val haptics: Boolean = true,
    val pieceSet: PieceSet = PieceSet.CLASSIC,
    val camera: CameraView = CameraView(),
    /** Saves the 3D view once a two-finger gesture ends; null where the view can't be changed (e.g. previews). */
    val onCameraChange: ((CameraView) -> Unit)? = null,
)

val LocalBoardSettings = compositionLocalOf { BoardSettings() }

/**
 * Board timings in one place, for both boards (motion spec §5 and §9). Durations are the Natural profile's and are
 * scaled by the player's [MotionProfile]; travel also grows gently with distance, so a long diagonal doesn't
 * look rushed next to a one-square step, and a short hop doesn't drag.
 */
object BoardMotion {
    /** Milliseconds for a fixed animation (lifts, settles, fades) under [profile]. */
    fun ms(base: Int, profile: MotionProfile): Int = (base * profile.scale).roundToInt()

    /** Milliseconds for a piece travelling [from] → [to] under [profile]: 1 square = [base], 7 squares ≈ 1.33 × [base]. */
    fun travelMs(base: Int, profile: MotionProfile, from: Int, to: Int): Int {
        val d = distance(from, to)
        return (base * profile.scale * (0.8 + 0.2 * sqrt(d.coerceIn(1.0, 8.0)))).roundToInt()
    }

    fun distance(from: Int, to: Int): Double =
        hypot(abs(Squares.file(from) - Squares.file(to)).toDouble(), abs(Squares.rank(from) - Squares.rank(to)).toDouble())
}

/** Haptics that honour the player's setting (independent of sound, motion spec §6). */
class BoardHaptics(private val haptic: HapticFeedback, private val enabled: Boolean) {
    fun performHapticFeedback(type: HapticFeedbackType) {
        if (enabled) haptic.performHapticFeedback(type)
    }
}
