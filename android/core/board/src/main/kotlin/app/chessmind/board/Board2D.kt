package app.chessmind.board

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.chessmind.chess.Position
import app.chessmind.chess.Side
import app.chessmind.chess.Squares
import app.chessmind.designsystem.CmColors
import app.chessmind.designsystem.CmImages
import app.chessmind.designsystem.CmType
import app.chessmind.model.BoardTheme
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** What a square highlight means. Colours follow the semantic roles: coral = threat, emerald = coach/safety, gold = you. */
enum class MarkKind { Threat, Support, Selected, LastMove, Target }

@Immutable
data class SquareMark(val square: Int, val kind: MarkKind)

@Immutable
data class BoardArrow(val from: Int, val to: Int, val kind: MarkKind)

/**
 * A ghost piece drawn half-transparent: the held move in the "coach pause" (piece lifted from [from], hovering on [to]).
 */
@Immutable
data class GhostMove(val from: Int, val to: Int)

/**
 * Static 2D board (docs/UI_REFERENCE.md §3 "Board2D"). Interaction (tap-to-move, drag) is added in M3 on top of this.
 * Squares are drawn on a Canvas; pieces are images so they scale crisply.
 */
@Composable
fun Board2D(
    position: Position,
    modifier: Modifier = Modifier,
    theme: BoardTheme = BoardTheme.FOREST,
    orientation: Side = Side.WHITE,
    marks: List<SquareMark> = emptyList(),
    arrows: List<BoardArrow> = emptyList(),
    ghost: GhostMove? = null,
    showCoordinates: Boolean = true,
) {
    val light = Color(theme.light)
    val dark = Color(theme.dark)
    BoxWithConstraints(
        modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(10.dp))
            .border(1.dp, CmColors.Line, RoundedCornerShape(10.dp))
            .semantics { contentDescription = BoardDescriber.describe(position, marks, ghost) },
    ) {
        val cell = maxWidth / 8
        Canvas(Modifier.fillMaxSize()) {
            val s = size.width / 8
            for (sq in 0 until 64) {
                val (x, y) = cellOrigin(sq, orientation)
                drawRect(if (Squares.isDark(sq)) dark else light, Offset(x * s, y * s), Size(s, s))
            }
            marks.forEach { m ->
                val (x, y) = cellOrigin(m.square, orientation)
                val c = m.kind.color()
                when (m.kind) {
                    MarkKind.Target -> drawCircle(c.copy(alpha = 0.55f), s * 0.16f, Offset((x + 0.5f) * s, (y + 0.5f) * s))
                    else -> {
                        drawRect(c.copy(alpha = 0.28f), Offset(x * s, y * s), Size(s, s))
                        drawRect(c.copy(alpha = 0.9f), Offset(x * s + 1.5f, y * s + 1.5f), Size(s - 3f, s - 3f), style = Stroke(3f))
                    }
                }
            }
        }
        for (sq in 0 until 64) {
            val piece = position.pieceAt(sq) ?: continue
            val (x, y) = cellOrigin(sq, orientation)
            val lifted = ghost?.from == sq
            Image(
                painterResource(CmImages.piece(pieceKey(piece.side, piece.fenChar))),
                contentDescription = null,
                modifier = Modifier
                    .offset(cell * x, cell * y)
                    .size(cell)
                    .alpha(if (lifted) 0.3f else 1f),
            )
        }
        ghost?.let { g ->
            val piece = position.pieceAt(g.from) ?: return@let
            val (x, y) = cellOrigin(g.to, orientation)
            Image(
                painterResource(CmImages.piece(pieceKey(piece.side, piece.fenChar))),
                contentDescription = null,
                modifier = Modifier.offset(cell * x, cell * y - cell * 0.12f).size(cell).alpha(0.85f),
            )
        }
        if (arrows.isNotEmpty()) {
            Canvas(Modifier.fillMaxSize()) {
                val s = size.width / 8
                arrows.forEach { drawArrow(it, s, orientation) }
            }
        }
        if (showCoordinates) {
            val coordStyle = CmType.Label.copy(fontSize = (cell.value * 0.2f).coerceIn(8f, 11f).sp)
            for (i in 0 until 8) {
                val file = if (orientation == Side.WHITE) i else 7 - i
                val rank = if (orientation == Side.WHITE) 7 - i else i
                val fileSq = Squares.of(file, if (orientation == Side.WHITE) 0 else 7)
                val rankSq = Squares.of(if (orientation == Side.WHITE) 0 else 7, rank)
                Text(
                    ('a' + file).toString(),
                    style = coordStyle.copy(color = if (Squares.isDark(fileSq)) light else dark),
                    modifier = Modifier.offset(cell * i + cell * 0.78f, cell * 7 + cell * 0.66f),
                )
                Text(
                    ('1' + rank).toString(),
                    style = coordStyle.copy(color = if (Squares.isDark(rankSq)) light else dark),
                    modifier = Modifier.offset(cell * 0.06f, cell * i + cell * 0.02f),
                )
            }
        }
    }
}

private fun pieceKey(side: Side, fen: Char) = (if (side == Side.WHITE) "w" else "b") + fen.uppercaseChar()

/** Column/row of a square on screen, row 0 at the top. */
internal fun cellOrigin(square: Int, orientation: Side): Pair<Int, Int> {
    val f = Squares.file(square)
    val r = Squares.rank(square)
    return if (orientation == Side.WHITE) f to 7 - r else 7 - f to r
}

private fun MarkKind.color(): Color = when (this) {
    MarkKind.Threat -> CmColors.Coral
    MarkKind.Support -> CmColors.Emerald
    MarkKind.Selected, MarkKind.LastMove -> CmColors.Gold
    MarkKind.Target -> Color(0xFF15161A)
}

private fun DrawScope.drawArrow(a: BoardArrow, s: Float, orientation: Side) {
    val (fx, fy) = cellOrigin(a.from, orientation)
    val (tx, ty) = cellOrigin(a.to, orientation)
    val start = Offset((fx + 0.5f) * s, (fy + 0.5f) * s)
    val end = Offset((tx + 0.5f) * s, (ty + 0.5f) * s)
    val angle = atan2(end.y - start.y, end.x - start.x)
    val head = s * 0.32f
    val shaftEnd = Offset(end.x - cos(angle) * head * 0.8f, end.y - sin(angle) * head * 0.8f)
    val color = a.kind.color().copy(alpha = 0.85f)
    drawLine(color, start, shaftEnd, strokeWidth = s * 0.14f, cap = StrokeCap.Round)
    val path = Path().apply {
        moveTo(end.x, end.y)
        lineTo(end.x - cos(angle - 0.5f) * head, end.y - sin(angle - 0.5f) * head)
        lineTo(end.x - cos(angle + 0.5f) * head, end.y - sin(angle + 0.5f) * head)
        close()
    }
    drawPath(path, color)
}
