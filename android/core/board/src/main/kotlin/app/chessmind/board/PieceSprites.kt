package app.chessmind.board

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import app.chessmind.chess.Piece
import app.chessmind.chess.PieceType
import app.chessmind.chess.Side
import app.chessmind.designsystem.CmImages
import kotlin.math.roundToInt

/**
 * The 2D pieces, pre-scaled to the board's cell size with their drop shadows baked in (prototype `.pc img` filters), so
 * a frame of the board is a few dozen bitmap copies and nothing else.
 *
 * - [rest]: on the board (`drop-shadow(0 2px 2px rgba(0,0,0,.35))`).
 * - [lifted]: in the hand, drawn [LIFT_SCALE] larger with a long soft shadow (`.pc.lift`).
 * - [held]: the coach's held move, lifted with a coral glow (`.pc.held`).
 */
internal class PieceSprites private constructor(
    private val rest: Array<ImageBitmap>,
    private val lifted: Array<ImageBitmap>,
    private val held: Array<ImageBitmap>,
) {
    fun rest(p: Piece) = rest[index(p)]
    fun lifted(p: Piece) = lifted[index(p)]
    fun held(p: Piece) = held[index(p)]

    companion object {
        const val LIFT_SCALE = 1.14f
        private val cache = LinkedHashMap<Int, PieceSprites>()

        /** Sprites for a cell of [cell] px. A few sizes are kept, since several screens show boards. */
        fun forCell(resources: Resources, cell: Int): PieceSprites = synchronized(cache) {
            cache.remove(cell)?.let { cache[cell] = it; return it }
            val made = build(resources, cell.coerceAtLeast(8))
            cache[cell] = made
            while (cache.size > 3) cache.remove(cache.keys.first())
            made
        }

        private fun index(p: Piece) = p.side.ordinal * 6 + p.type.ordinal

        private fun build(resources: Resources, cell: Int): PieceSprites {
            val pieces = Side.entries.flatMap { side -> PieceType.entries.map { Piece.of(side, it) } }.sortedBy(::index)
            // The artwork is vector: draw it once, large, and scale down to each sprite's size.
            val sources = pieces.map { p -> rasterise(resources, CmImages.piece(pieceKey(p.side, p.fenChar)), (cell * LIFT_SCALE).roundToInt()) }
            val c = cell.toFloat()
            val rest = sources.map { bake(it, cell, 1f, Shadow(c * 0.05f, c * 0.05f, 0.35f), null) }
            val lifted = sources.map { bake(it, cell, LIFT_SCALE, Shadow(c * 0.22f, c * 0.15f, 0.45f), null) }
            val held = sources.map { bake(it, cell, LIFT_SCALE, Shadow(c * 0.28f, c * 0.18f, 0.5f), Glow(0xF2FF7D5C.toInt(), c * 0.2f)) }
            sources.forEach(Bitmap::recycle)
            return PieceSprites(rest.toTypedArray(), lifted.toTypedArray(), held.toTypedArray())
        }

        private fun rasterise(resources: Resources, id: Int, size: Int): Bitmap {
            val drawable = checkNotNull(resources.getDrawable(id, null)) { "Missing piece artwork" }
            val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            drawable.setBounds(0, 0, size, size)
            drawable.draw(Canvas(bitmap))
            return bitmap
        }

        private class Shadow(val dy: Float, val blur: Float, val alpha: Float)
        private class Glow(val color: Int, val blur: Float)

        private fun bake(src: Bitmap, cell: Int, scale: Float, shadow: Shadow, glow: Glow?): ImageBitmap {
            val size = (cell * scale).roundToInt().coerceAtLeast(1)
            val piece = Bitmap.createScaledBitmap(src, size, size, true)
            val pad = (shadow.dy + shadow.blur * 1.6f).roundToInt().coerceAtLeast((glow?.blur ?: 0f).times(1.6f).roundToInt())
            val out = Bitmap.createBitmap(size + 2 * pad, size + 2 * pad, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            val silhouette = piece.extractAlpha()
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            glow?.let {
                paint.color = it.color
                paint.maskFilter = BlurMaskFilter(it.blur, BlurMaskFilter.Blur.NORMAL)
                canvas.drawBitmap(silhouette, pad.toFloat(), pad.toFloat(), paint)
            }
            paint.color = android.graphics.Color.argb((shadow.alpha * 255).roundToInt(), 0, 0, 0)
            paint.maskFilter = BlurMaskFilter(shadow.blur.coerceAtLeast(0.5f), BlurMaskFilter.Blur.NORMAL)
            canvas.drawBitmap(silhouette, pad.toFloat(), pad + shadow.dy, paint)
            canvas.drawBitmap(piece, pad.toFloat(), pad.toFloat(), Paint(Paint.FILTER_BITMAP_FLAG))
            silhouette.recycle()
            if (piece !== src) piece.recycle()
            return out.asImageBitmap()
        }
    }
}

/**
 * Draws a sprite centred on [center]. [scale] is the piece's size relative to a cell; sprites baked larger than a cell
 * ([PieceSprites.LIFT_SCALE]) pass their bake scale as [baked].
 */
internal fun DrawScope.drawSprite(img: ImageBitmap, center: Offset, scale: Float = 1f, baked: Float = 1f, alpha: Float = 1f) {
    if (alpha <= 0.001f) return
    val topLeft = Offset(center.x - img.width / 2f, center.y - img.height / 2f)
    val s = scale / baked
    if (s == 1f) {
        // Whole pixels at rest, so pieces on their squares stay crisp.
        drawImage(img, Offset(topLeft.x.roundToInt().toFloat(), topLeft.y.roundToInt().toFloat()), alpha = alpha)
    } else {
        scale(s, s, center) { drawImage(img, topLeft, alpha = alpha) }
    }
}
