package app.chessmind.board3d

import app.chessmind.model.PieceSet

import androidx.compose.runtime.Immutable
import app.chessmind.chess.PieceType
import app.chessmind.chess.Side

/**
 * One frame of the 3D board, as plain data: where every piece stands and which overlays lie on the squares.
 * The composable computes frames (all motion lives there); a [Stage] only draws them.
 */
@Immutable
data class StageFrame(
    val camera: StageCamera,
    val pieces: List<PieceDraw>,
    val marks: List<MarkDraw>,
    val light: Int,
    val dark: Int,
    val pieceSet: PieceSet = PieceSet.CLASSIC,
)

/** A piece at world position ([x], [y], [z]) — y is the base, the board's surface is [ChessSet.TOP]. */
@Immutable
data class PieceDraw(
    val type: PieceType,
    val side: Side,
    val x: Float,
    val y: Float,
    val z: Float,
    /** Uniform scale (pick-up growth, captured pieces shrinking away). */
    val scale: Float = 1f,
    /** Extra vertical squash on landing (< 1 squashes, the width grows to match). */
    val squash: Float = 1f,
)

enum class MarkShape { Square, Disc, Ring, Glow }

/**
 * An overlay lying on the board centred on ([x], [z]), [size] squares across. [color] is sRGB ARGB with the fill
 * opacity in its alpha; [line] is the opacity of a square's border or a ring; [radius] and [width] are in units of
 * half the overlay's size.
 */
@Immutable
data class MarkDraw(
    val x: Float,
    val z: Float,
    val color: Long,
    val shape: MarkShape,
    val size: Float = 1f,
    val line: Float = 0f,
    val radius: Float = 1f,
    val width: Float = 0f,
)

/** Draws [StageFrame]s. The Filament implementation is [FilamentStage]; tests use a recording fake. */
interface Stage {
    fun draw(frame: StageFrame)
    fun destroy()
}
