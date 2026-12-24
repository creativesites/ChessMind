package app.chessmind.designsystem

import androidx.annotation.DrawableRes
import app.chessmind.core.designsystem.R
import app.chessmind.model.CoachPersona

/** What the coach's face is doing. */
enum class CoachMood { CALM, HAPPY, CONCERNED, THINKING, BLINK, TALK }

/**
 * Pre-rendered art exported from the approved prototype (docs/UI_REFERENCE.md §5).
 * Opponent portraits are renders of their 3D sculptures; the player's portrait is the ivory king.
 */
object CmImages {
    @DrawableRes
    fun portrait(opponentId: String): Int = when (opponentId) {
        "ada" -> R.drawable.portrait_ada
        "elena" -> R.drawable.portrait_elena
        "tomasz" -> R.drawable.portrait_tomasz
        "marco" -> R.drawable.portrait_marco
        "iris" -> R.drawable.portrait_iris
        else -> R.drawable.portrait_dana
    }

    /** The coach's head and shoulders: a render of the prototype's 3D owl. */
    @DrawableRes
    fun coachHead(persona: CoachPersona): Int = when (persona) {
        CoachPersona.SAGE -> R.drawable.coach_sage_head
        CoachPersona.VEX -> R.drawable.coach_vex_head
        CoachPersona.PIP -> R.drawable.coach_pip_head
        CoachPersona.OTTO -> R.drawable.coach_otto_head
    }

    /** The whole owl in one mood. These are pre-rendered frames; the app animates between them. */
    @DrawableRes
    fun coach(persona: CoachPersona, mood: CoachMood): Int = when (persona) {
        CoachPersona.SAGE -> when (mood) {
            CoachMood.CALM -> R.drawable.coach_sage_calm
            CoachMood.HAPPY -> R.drawable.coach_sage_happy
            CoachMood.CONCERNED -> R.drawable.coach_sage_concerned
            CoachMood.THINKING -> R.drawable.coach_sage_thinking
            CoachMood.BLINK -> R.drawable.coach_sage_blink
            CoachMood.TALK -> R.drawable.coach_sage_talk
        }
        CoachPersona.VEX -> when (mood) {
            CoachMood.CALM -> R.drawable.coach_vex_calm
            CoachMood.HAPPY -> R.drawable.coach_vex_happy
            CoachMood.CONCERNED -> R.drawable.coach_vex_concerned
            CoachMood.THINKING -> R.drawable.coach_vex_thinking
            CoachMood.BLINK -> R.drawable.coach_vex_blink
            CoachMood.TALK -> R.drawable.coach_vex_talk
        }
        CoachPersona.PIP -> when (mood) {
            CoachMood.CALM -> R.drawable.coach_pip_calm
            CoachMood.HAPPY -> R.drawable.coach_pip_happy
            CoachMood.CONCERNED -> R.drawable.coach_pip_concerned
            CoachMood.THINKING -> R.drawable.coach_pip_thinking
            CoachMood.BLINK -> R.drawable.coach_pip_blink
            CoachMood.TALK -> R.drawable.coach_pip_talk
        }
        CoachPersona.OTTO -> when (mood) {
            CoachMood.CALM -> R.drawable.coach_otto_calm
            CoachMood.HAPPY -> R.drawable.coach_otto_happy
            CoachMood.CONCERNED -> R.drawable.coach_otto_concerned
            CoachMood.THINKING -> R.drawable.coach_otto_thinking
            CoachMood.BLINK -> R.drawable.coach_otto_blink
            CoachMood.TALK -> R.drawable.coach_otto_talk
        }
    }

    val player = R.drawable.portrait_dana
    val boardPreview3d = R.drawable.board_preview_3d
    val experienceTiles = listOf(R.drawable.tile_pawn, R.drawable.tile_knight, R.drawable.tile_bishop, R.drawable.tile_rook)

    /** 2D piece images (cburnett set, GPLv2+; to be replaced before release, see TECHNICAL_RISKS R-12). Key: "wK", "bN" … */
    @DrawableRes
    fun piece(key: String): Int = when (key) {
        "wP" -> R.drawable.piece_wp; "wN" -> R.drawable.piece_wn; "wB" -> R.drawable.piece_wb
        "wR" -> R.drawable.piece_wr; "wQ" -> R.drawable.piece_wq; "wK" -> R.drawable.piece_wk
        "bP" -> R.drawable.piece_bp; "bN" -> R.drawable.piece_bn; "bB" -> R.drawable.piece_bb
        "bR" -> R.drawable.piece_br; "bQ" -> R.drawable.piece_bq; "bK" -> R.drawable.piece_bk
        else -> throw IllegalArgumentException("Unknown piece $key")
    }
}
