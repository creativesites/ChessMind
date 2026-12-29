package app.chessmind.designsystem

import androidx.annotation.DrawableRes
import app.chessmind.core.designsystem.R

/**
 * Pre-rendered art exported from the approved prototype (docs/UI_REFERENCE.md §5).
 * Opponent portraits are renders of their 3D sculptures; the player's portrait is the ivory king.
 */
object CmImages {
    @DrawableRes
    fun portrait(opponentId: String): Int = when (opponentId) {
        "pip" -> R.drawable.portrait_pip
        "bea" -> R.drawable.portrait_bea
        "ada" -> R.drawable.portrait_ada
        "elena" -> R.drawable.portrait_elena
        "tomasz" -> R.drawable.portrait_tomasz
        "marco" -> R.drawable.portrait_marco
        "iris" -> R.drawable.portrait_iris
        else -> R.drawable.portrait_dana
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
