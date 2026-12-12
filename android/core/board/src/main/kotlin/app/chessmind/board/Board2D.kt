package app.chessmind.board

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import app.chessmind.chess.Move
import app.chessmind.chess.PieceType
import app.chessmind.chess.Position
import app.chessmind.chess.Side
import app.chessmind.chess.Squares
import app.chessmind.designsystem.CmColors
import app.chessmind.designsystem.CmImages
import app.chessmind.designsystem.CmType
import app.chessmind.model.BoardTheme
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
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

/** A small label floating above a square (prototype `.lab`): "3 attack · 1 defends". Each part is coloured by its kind. */
@Immutable
data class BoardCallout(val square: Int, val parts: List<Pair<String, MarkKind>>)

/**
 * The 2D board (docs/UI_REFERENCE.md §4). Static by default; pass [onMove] and [movableSide] to let the player move
 * pieces by tapping or dragging. Only legal moves are ever reported. Promotions ask which piece first.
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
    lastMove: Move? = null,
    /** The side the player may move, or null when the board is read-only (opponent thinking, game over). */
    movableSide: Side? = null,
    showLegalMoves: Boolean = true,
    onMove: ((Move) -> Unit)? = null,
    /** Square taps when the board is not taking moves (e.g. "tap the piece that's in danger"). */
    onTapSquare: ((Int) -> Unit)? = null,
    callout: BoardCallout? = null,
) {
    val light = Color(theme.light)
    val dark = Color(theme.dark)
    val haptics = LocalHapticFeedback.current
    val interactive = onMove != null && movableSide != null && movableSide == position.sideToMove
    val legal = remember(position, interactive) { if (interactive) position.legalMoves() else emptyList() }

    var selected by remember(position) { mutableStateOf<Int?>(null) }
    var dragFrom by remember(position) { mutableStateOf<Int?>(null) }
    var dragPoint by remember { mutableStateOf(Offset.Zero) }
    var promotion by remember(position) { mutableStateOf<Pair<Int, Int>?>(null) }
    var droppedMove by remember { mutableStateOf<Move?>(null) }

    val currentOnMove by rememberUpdatedState(onMove)
    fun commit(from: Int, to: Int, viaDrag: Boolean) {
        val options = legal.filter { it.from == from && it.to == to }
        when {
            options.isEmpty() -> Unit
            options.size > 1 -> promotion = from to to
            else -> {
                if (viaDrag) droppedMove = options.first()
                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                currentOnMove?.invoke(options.first())
            }
        }
        selected = null
    }

    fun tap(square: Int) {
        if (!interactive || promotion != null) return
        val piece = position.pieceAt(square)
        val sel = selected
        when {
            sel != null && legal.any { it.from == sel && it.to == square } -> commit(sel, square, viaDrag = false)
            piece?.side == movableSide && sel != square -> {
                selected = square
                haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
            }
            else -> selected = null
        }
    }

    // Slide the last move's piece into place. A dropped piece is already there and doesn't slide.
    val slide = remember { Animatable(1f) }
    LaunchedEffect(lastMove) {
        if (lastMove != null && lastMove != droppedMove) {
            slide.snapTo(0f)
            slide.animateTo(1f, tween(190, easing = FastOutSlowInEasing))
        } else {
            slide.snapTo(1f)
        }
        droppedMove = null
    }
    val slides: Map<Int, Int> = remember(lastMove, position) { slidingPieces(position, lastMove) }

    val checkSquare = remember(position) { if (position.isInCheck()) position.kingSquare(position.sideToMove) else null }
    val targets = remember(selected, dragFrom, legal) {
        val from = dragFrom ?: selected
        if (from == null) emptySet() else legal.filter { it.from == from }.map { it.to }.toSet()
    }

    BoxWithConstraints(
        modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(10.dp))
            .border(1.dp, CmColors.Line, RoundedCornerShape(10.dp))
            .semantics { contentDescription = BoardDescriber.describe(position, marks, ghost) },
    ) {
        val cell = maxWidth / 8
        val cellPx = with(LocalDensity.current) { cell.toPx() }
        fun squareAt(p: Offset): Int? {
            val col = (p.x / cellPx).toInt()
            val row = (p.y / cellPx).toInt()
            if (col !in 0..7 || row !in 0..7 || p.x < 0 || p.y < 0) return null
            return if (orientation == Side.WHITE) Squares.of(col, 7 - row) else Squares.of(7 - col, row)
        }

        val currentOnTapSquare by rememberUpdatedState(onTapSquare)
        val input = if (!interactive && onTapSquare == null) Modifier else if (!interactive) Modifier
            .pointerInput(position, orientation, cellPx) { detectTapGestures { p -> squareAt(p)?.let { currentOnTapSquare?.invoke(it) } } }
        else Modifier
            .pointerInput(position, orientation, cellPx) { detectTapGestures { squareAt(it)?.let(::tap) } }
            .pointerInput(position, orientation, cellPx) {
                detectDragGestures(
                    onDragStart = { start ->
                        val sq = squareAt(start)
                        if (sq != null && promotion == null && position.pieceAt(sq)?.side == movableSide) {
                            dragFrom = sq
                            selected = sq
                            dragPoint = start
                        }
                    },
                    onDrag = { change, amount ->
                        if (dragFrom != null) {
                            change.consume()
                            dragPoint += amount
                        }
                    },
                    onDragEnd = {
                        val from = dragFrom
                        dragFrom = null
                        val to = squareAt(dragPoint)
                        if (from != null && to != null && to != from) commit(from, to, viaDrag = true)
                    },
                    onDragCancel = { dragFrom = null },
                )
            }

        Canvas(Modifier.fillMaxSize().then(input)) {
            val s = size.width / 8
            for (sq in 0 until 64) {
                val (x, y) = cellOrigin(sq, orientation)
                drawRect(if (Squares.isDark(sq)) dark else light, Offset(x * s, y * s), Size(s, s))
            }
            lastMove?.let { m ->
                listOf(m.from, m.to).forEach { sq ->
                    val (x, y) = cellOrigin(sq, orientation)
                    drawRect(CmColors.Gold.copy(alpha = 0.30f), Offset(x * s, y * s), Size(s, s))
                }
            }
            checkSquare?.let { sq ->
                val (x, y) = cellOrigin(sq, orientation)
                val c = Offset((x + 0.5f) * s, (y + 0.5f) * s)
                drawRect(
                    Brush.radialGradient(listOf(CmColors.Coral.copy(alpha = 0.85f), CmColors.Coral.copy(alpha = 0f)), c, s * 0.72f),
                    Offset(x * s, y * s), Size(s, s),
                )
            }
            (selected ?: dragFrom)?.let { sq ->
                val (x, y) = cellOrigin(sq, orientation)
                drawRect(CmColors.Gold.copy(alpha = 0.42f), Offset(x * s, y * s), Size(s, s))
            }
            marks.forEach { m -> drawMark(m, s, orientation) }
            if (showLegalMoves) {
                targets.forEach { sq ->
                    val (x, y) = cellOrigin(sq, orientation)
                    val c = Offset((x + 0.5f) * s, (y + 0.5f) * s)
                    val ink = Color(0xFF0B0C10)
                    if (position.pieceAt(sq) != null || legal.any { it.to == sq && position.isEnPassant(it) }) {
                        drawCircle(ink.copy(alpha = 0.38f), s * 0.46f, c, style = Stroke(s * 0.08f))
                    } else {
                        drawCircle(ink.copy(alpha = 0.34f), s * 0.15f, c)
                    }
                }
            }
        }

        for (sq in 0 until 64) {
            val piece = position.pieceAt(sq) ?: continue
            val dragging = dragFrom == sq
            val lifted = ghost?.from == sq
            val origin = slides[sq]
            val (x, y) = cellOrigin(sq, orientation)
            val pieceModifier = if (dragging) {
                Modifier
                    .zIndex(3f)
                    .offset { IntOffset((dragPoint.x - cellPx / 2).roundToInt(), (dragPoint.y - cellPx * 0.75f).roundToInt()) }
                    .size(cell)
                    .scale(1.18f)
            } else if (origin != null && slide.value < 1f) {
                val (ox, oy) = cellOrigin(origin, orientation)
                val t = slide.value
                Modifier
                    .zIndex(2f)
                    .offset { IntOffset(((ox + (x - ox) * t) * cellPx).roundToInt(), ((oy + (y - oy) * t) * cellPx).roundToInt()) }
                    .size(cell)
            } else {
                Modifier.offset(cell * x, cell * y).size(cell).alpha(if (lifted) 0.3f else 1f)
            }
            Image(
                painterResource(CmImages.piece(pieceKey(piece.side, piece.fenChar))),
                contentDescription = null,
                modifier = pieceModifier,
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
        if (showCoordinates) Coordinates(cell, orientation, light, dark)
        if (interactive) {
            SquareSemantics(cell, orientation, position, selected, targets, ::tap)
        } else if (onTapSquare != null) {
            SquareSemantics(cell, orientation, position, null, emptySet()) { sq -> currentOnTapSquare?.invoke(sq) }
        }
        callout?.let { Callout(it, cellPx, orientation) }
        promotion?.let { (from, to) ->
            PromotionPicker(
                cell = cell,
                file = cellOrigin(to, orientation).first,
                side = position.sideToMove,
                fromTop = cellOrigin(to, orientation).second == 0,
                onPick = { type ->
                    promotion = null
                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    currentOnMove?.invoke(Move(from, to, type))
                },
                onDismiss = { promotion = null },
            )
        }
    }
}

/** Squares whose piece should slide in: the mover, plus the rook when castling. Value = square it came from. */
private fun slidingPieces(position: Position, lastMove: Move?): Map<Int, Int> {
    lastMove ?: return emptyMap()
    val moved = position.pieceAt(lastMove.to) ?: return emptyMap()
    val result = mutableMapOf(lastMove.to to lastMove.from)
    val files = Squares.file(lastMove.to) - Squares.file(lastMove.from)
    if (moved.type == PieceType.KING && kotlin.math.abs(files) == 2) {
        val rank = Squares.rank(lastMove.to)
        if (files > 0) result[Squares.of(5, rank)] = Squares.of(7, rank) else result[Squares.of(3, rank)] = Squares.of(0, rank)
    }
    return result
}

@Composable
private fun Coordinates(cell: Dp, orientation: Side, light: Color, dark: Color) {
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

@Composable
private fun Callout(c: BoardCallout, cellPx: Float, orientation: Side) {
    val (x, y) = cellOrigin(c.square, orientation)
    val gap = with(LocalDensity.current) { 6.dp.toPx() }
    val text = androidx.compose.ui.text.buildAnnotatedString {
        c.parts.forEachIndexed { i, (t, kind) ->
            if (i > 0) append(" · ")
            pushStyle(androidx.compose.ui.text.SpanStyle(color = if (kind == MarkKind.Threat) CmColors.CoralText else kind.color()))
            append(t)
            pop()
        }
    }
    Text(
        text,
        style = CmType.Strong.copy(fontSize = 12.5.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold),
        maxLines = 1,
        modifier = Modifier
            .zIndex(7f)
            .layout { measurable, constraints ->
                val p = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                val left = ((x + 0.5f) * cellPx - p.width / 2f).roundToInt().coerceIn(0, (constraints.maxWidth - p.width).coerceAtLeast(0))
                val top = (y * cellPx - gap - p.height).roundToInt().coerceAtLeast(0)
                layout(constraints.maxWidth, constraints.maxHeight) { p.place(left, top) }
            }
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xD10A0C10))
            .border(1.dp, CmColors.Coral.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
    )
}

/** One accessibility node per square, so TalkBack users can select and move pieces square by square. */
@Composable
private fun SquareSemantics(
    cell: Dp,
    orientation: Side,
    position: Position,
    selected: Int?,
    targets: Set<Int>,
    onTap: (Int) -> Unit,
) {
    for (sq in 0 until 64) {
        val (x, y) = cellOrigin(sq, orientation)
        val piece = position.pieceAt(sq)
        val label = buildString {
            append(Squares.name(sq))
            if (piece != null) append(", ").append(if (piece.side == Side.WHITE) "white " else "black ").append(piece.type.name.lowercase())
            if (sq in targets) append(", legal move")
        }
        Box(
            Modifier
                .offset(cell * x, cell * y)
                .size(cell)
                .semantics {
                    contentDescription = label
                    this.selected = selected == sq
                    onClick(label = null) { onTap(sq); true }
                },
        )
    }
}

@Composable
private fun PromotionPicker(
    cell: Dp,
    file: Int,
    side: Side,
    fromTop: Boolean,
    onPick: (PieceType) -> Unit,
    onDismiss: () -> Unit,
) {
    Box(
        Modifier
            .fillMaxSize()
            .zIndex(5f)
            .background(Color(0x99050608))
            .pointerInput(Unit) { detectTapGestures { onDismiss() } },
    )
    Move.PROMOTION_TYPES.forEachIndexed { i, type ->
        val row = if (fromTop) i else 7 - i
        val fen = if (side == Side.WHITE) type.letter.uppercaseChar() else type.letter
        Box(
            Modifier
                .zIndex(6f)
                .offset(cell * file, cell * row)
                .size(cell)
                .padding(2.dp)
                .clip(CircleShape)
                .background(Color(0xFFF1E6CF))
                .semantics { contentDescription = "Promote to ${type.name.lowercase()}" }
                .pointerInput(type) { detectTapGestures { onPick(type) } },
        ) {
            Image(
                painterResource(CmImages.piece(pieceKey(side, fen))),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
            )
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

private fun DrawScope.drawMark(m: SquareMark, s: Float, orientation: Side) {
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
