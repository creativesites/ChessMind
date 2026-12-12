package app.chessmind.board

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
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
import app.chessmind.chess.Piece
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
    val scope = rememberCoroutineScope()
    val interactive = onMove != null && movableSide != null && movableSide == position.sideToMove
    val legal = remember(position, interactive) { if (interactive) position.legalMoves() else emptyList() }

    var selected by remember(position) { mutableStateOf<Int?>(null) }
    var promotion by remember(position) { mutableStateOf<Pair<Int, Int>?>(null) }
    val currentOnMove by rememberUpdatedState(onMove)
    val currentLastMove by rememberUpdatedState(lastMove)
    val currentGhost by rememberUpdatedState(ghost)

    // The previous position, so a move that just happened can be animated (and a takeback isn't replayed as a move).
    val previous = remember { mutableStateOf<Position?>(null) }
    val before = remember(position) { previous.value }
    SideEffect { previous.value = position }
    val playedMove = remember(position, lastMove) {
        lastMove?.takeIf { m -> before != null && runCatching { before.play(m) == position }.getOrDefault(false) }
    }

    // ---- The piece in hand: dragged, flying to or from a square, or hovering as the coach's held move ----
    var hand by remember { mutableStateOf<Hand?>(null) }
    /** The last move the board carried to its square itself; it doesn't slide in again when the position catches up. */
    var carried by remember { mutableStateOf<Move?>(null) }
    var dragging by remember { mutableStateOf(false) }
    var finger by remember { mutableStateOf(Offset.Zero) }
    var grab by remember { mutableStateOf(Offset.Zero) }
    val flight = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    val raise = remember { Animatable(0f) } // lift above the board, in cells
    val grow = remember { Animatable(1f) }
    val handApplied = hand?.move != null && hand?.move == lastMove

    // Opponent moves (and anything the board didn't carry itself) slide in; a captured piece fades as it's taken.
    val slide = remember { Animatable(1f) }
    LaunchedEffect(playedMove) {
        if (playedMove != null) {
            slide.snapTo(0f)
            slide.animateTo(1f, tween(SLIDE_MS, easing = EaseInOutCubic))
        } else {
            slide.snapTo(1f)
        }
    }
    val slides: Map<Int, Int> = remember(playedMove, position, carried) {
        val all = slidingPieces(position, playedMove)
        if (playedMove != null && playedMove == carried) all - playedMove.to else all // only a castling rook still slides
    }
    val taken = remember(playedMove, carried) {
        val m = playedMove?.takeIf { it != carried } ?: return@remember null
        val b = before ?: return@remember null
        val piece = b.capturedPiece(m) ?: return@remember null
        val square = if (b.isEnPassant(m)) Squares.of(Squares.file(m.to), Squares.rank(m.from)) else m.to
        square to piece
    }

    val checkSquare = remember(position) { if (position.isInCheck()) position.kingSquare(position.sideToMove) else null }
    val targets = remember(selected, legal) {
        val from = selected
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
            if (p.x < 0 || p.y < 0) return null
            val col = (p.x / cellPx).toInt()
            val row = (p.y / cellPx).toInt()
            if (col !in 0..7 || row !in 0..7) return null
            return if (orientation == Side.WHITE) Squares.of(col, 7 - row) else Squares.of(7 - col, row)
        }
        fun topLeft(sq: Int): Offset = cellOrigin(sq, orientation).let { (x, y) -> Offset(x * cellPx, y * cellPx) }
        fun handPoint(): Offset = if (dragging) finger - grab else flight.value

        fun lift(to: Float, scale: Float, ms: Int) {
            scope.launch { raise.animateTo(to, tween(ms, easing = FastOutSlowInEasing)) }
            scope.launch { grow.animateTo(scale, tween(ms, easing = FastOutSlowInEasing)) }
        }

        /** Glides the piece in hand back to its square, then lets go of it. */
        fun returnHome(ms: Int = RETURN_MS) {
            val h = hand ?: return
            val from = handPoint()
            dragging = false
            lift(0f, 1f, ms)
            scope.launch {
                flight.snapTo(from)
                flight.animateTo(topLeft(h.from), tween(ms, easing = EaseInOutCubic))
                if (hand === h) hand = null
            }
        }

        /** The parent took the move (position changed) or holds it (ghost); otherwise the piece goes home. */
        fun resolve() {
            val h = hand ?: return
            if (dragging || h.move == null) return
            val g = currentGhost
            when {
                currentLastMove == h.move -> if (!flight.isRunning) {
                    lift(0f, 1f, SETTLE_MS)
                    scope.launch {
                        delay(SETTLE_MS.toLong())
                        if (hand === h) hand = null
                    }
                }
                g != null && g.from == h.move.from && g.to == h.move.to -> if (!h.ghost) {
                    hand = h.copy(ghost = true)
                    lift(HOVER, 1.04f, SETTLE_MS)
                }
                else -> returnHome()
            }
        }

        /** Carries the piece in hand to [move]'s square (from the finger, or from its own square for a tap). */
        fun land(h: Hand, move: Move?, to: Int, ms: Int) {
            val from = handPoint()
            val landed = h.copy(move = move, to = to)
            hand = landed
            dragging = false
            lift(0f, 1f, ms)
            scope.launch {
                flight.snapTo(from)
                flight.animateTo(topLeft(to), tween(ms, easing = if (ms > DROP_MS) EaseInOutCubic else FastOutSlowInEasing))
                if (move == null) return@launch // promotion: wait for the choice
                resolve()
                // A parent that neither played nor held the move (e.g. recording a candidate) gets the piece back.
                delay(UNCLAIMED_MS)
                if (hand === landed && currentLastMove != move && currentGhost?.let { it.from == move.from && it.to == move.to } != true) returnHome()
            }
        }

        fun play(h: Hand, move: Move, ms: Int) {
            carried = move
            land(h, move, move.to, ms)
            haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
            currentOnMove?.invoke(move)
        }

        fun tap(square: Int) {
            if (!interactive || promotion != null) return
            val sel = selected
            val options = if (sel == null) emptyList() else legal.filter { it.from == sel && it.to == square }
            when {
                sel != null && options.size > 1 -> {
                    val piece = position.pieceAt(sel) ?: return
                    land(Hand(sel, piece), null, square, TAP_MOVE_MS)
                    promotion = sel to square
                }
                sel != null && options.size == 1 -> {
                    val piece = position.pieceAt(sel) ?: return
                    play(Hand(sel, piece), options.first(), TAP_MOVE_MS)
                }
                position.pieceAt(square)?.side == movableSide && sel != square -> {
                    selected = square
                    haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                }
                else -> selected = null
            }
            if (promotion == null) selected = selected.takeIf { it == square && position.pieceAt(square)?.side == movableSide }
        }

        fun drop(from: Int, to: Int?) {
            val h = hand ?: return
            val options = if (to == null) emptyList() else legal.filter { it.from == from && it.to == to }
            when {
                options.isEmpty() -> {
                    returnHome()
                    if (to != from) selected = null
                }
                options.size > 1 -> {
                    land(h, null, to!!, DROP_MS)
                    promotion = from to to
                }
                else -> {
                    selected = null
                    play(h, options.first(), DROP_MS)
                }
            }
        }

        // The parent answered a move the board carried: played, held or ignored.
        LaunchedEffect(position, ghost, arrows, movableSide) { resolve() }

        val currentOnTapSquare by rememberUpdatedState(onTapSquare)
        val input = when {
            interactive -> Modifier.pointerInput(position, orientation, cellPx) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val sq = squareAt(down.position)
                    if (sq == null || promotion != null) return@awaitEachGesture
                    val piece = position.pieceAt(sq)
                    if (piece == null || piece.side != movableSide) {
                        if (waitForUpOrCancellation() != null) tap(sq)
                        return@awaitEachGesture
                    }
                    // Own piece: it's in hand from the first touch and follows the finger with no dead zone.
                    val wasSelected = selected == sq
                    selected = sq
                    hand = Hand(sq, piece)
                    grab = down.position - topLeft(sq)
                    finger = down.position
                    dragging = true
                    lift(PICK, 1.06f, PICK_MS)
                    if (!wasSelected) haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                    var moved = false
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                        if (change == null) {
                            returnHome()
                            return@awaitEachGesture
                        }
                        if (!change.pressed) {
                            change.consume()
                            if (!moved) {
                                returnHome(SETTLE_MS)
                                if (wasSelected) selected = null
                            } else {
                                drop(sq, squareAt(change.position))
                            }
                            return@awaitEachGesture
                        }
                        if (!moved && (change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                            moved = true
                            lift(DRAG_LIFT, 1.14f, PICK_MS)
                        }
                        finger = change.position
                        change.consume()
                    }
                }
            }
            onTapSquare != null -> Modifier.pointerInput(position, orientation, cellPx) {
                detectTapGestures { p -> squareAt(p)?.let { currentOnTapSquare?.invoke(it) } }
            }
            else -> Modifier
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
            selected?.let { sq ->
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

        val h = hand
        // A ghost the board didn't carry itself (e.g. restored state) is drawn still, without the hover animation.
        val staticGhost = ghost?.takeIf { g -> h?.move?.let { it.from == g.from && it.to == g.to } != true }
        for (sq in 0 until 64) {
            val piece = position.pieceAt(sq) ?: continue
            var alpha = if (staticGhost?.from == sq) 0.3f else 1f
            if (h != null) {
                val to = h.to
                if (handApplied && sq == to) continue
                if (!handApplied) {
                    if (sq == h.from) {
                        if (h.ghost) alpha = 0.3f else continue
                    }
                    if (!h.ghost && to != null && sq == to) continue
                }
            }
            val (x, y) = cellOrigin(sq, orientation)
            val origin = slides[sq]
            val pieceModifier = if (origin != null && slide.value < 1f) {
                val (ox, oy) = cellOrigin(origin, orientation)
                Modifier
                    .zIndex(2f)
                    .offset {
                        val t = slide.value
                        IntOffset(((ox + (x - ox) * t) * cellPx).roundToInt(), ((oy + (y - oy) * t) * cellPx).roundToInt())
                    }
                    .size(cell)
            } else {
                Modifier.offset(cell * x, cell * y).size(cell).alpha(alpha)
            }
            Image(painterResource(CmImages.piece(pieceKey(piece.side, piece.fenChar))), contentDescription = null, modifier = pieceModifier)
        }
        // The captured piece fades out as the mover arrives.
        taken?.takeIf { slide.value < 1f }?.let { (sq, piece) ->
            val (x, y) = cellOrigin(sq, orientation)
            Image(
                painterResource(CmImages.piece(pieceKey(piece.side, piece.fenChar))),
                contentDescription = null,
                modifier = Modifier.zIndex(1f).offset(cell * x, cell * y).size(cell).graphicsLayer { this.alpha = (1f - slide.value * 1.4f).coerceIn(0f, 1f) },
            )
        }
        staticGhost?.let { g ->
            val piece = position.pieceAt(g.from) ?: return@let
            val (x, y) = cellOrigin(g.to, orientation)
            Image(
                painterResource(CmImages.piece(pieceKey(piece.side, piece.fenChar))),
                contentDescription = null,
                modifier = Modifier.zIndex(3f).offset(cell * x, cell * y - cell * HOVER).size(cell).alpha(0.85f),
            )
        }
        h?.let {
            val shown = (if (handApplied) it.to?.let(position::pieceAt) else null) ?: it.piece
            Image(
                painterResource(CmImages.piece(pieceKey(shown.side, shown.fenChar))),
                contentDescription = null,
                modifier = Modifier
                    .zIndex(4f)
                    .offset {
                        val p = handPoint()
                        IntOffset(p.x.roundToInt(), (p.y - raise.value * cellPx).roundToInt())
                    }
                    .size(cell)
                    .graphicsLayer {
                        scaleX = grow.value
                        scaleY = grow.value
                        alpha = if (it.ghost) 0.88f else 1f
                    },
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
                    val move = Move(from, to, type)
                    hand?.let { held -> hand = held.copy(move = move) }
                    carried = move
                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    currentOnMove?.invoke(move)
                },
                onDismiss = {
                    promotion = null
                    hand?.let { held -> hand = held.copy(move = null, to = null) }
                    returnHome()
                },
            )
        }
    }
}

/** The piece the board is carrying. [to] is where it was put down; [move] once the move is final. */
@Immutable
private data class Hand(val from: Int, val piece: Piece, val move: Move? = null, val to: Int? = null, val ghost: Boolean = false)

private val EaseInOutCubic = CubicBezierEasing(0.65f, 0f, 0.35f, 1f)
private const val SLIDE_MS = 260
private const val TAP_MOVE_MS = 240
private const val DROP_MS = 110
private const val RETURN_MS = 200
private const val SETTLE_MS = 140
private const val PICK_MS = 90
private const val UNCLAIMED_MS = 700L
private const val PICK = 0.08f
private const val DRAG_LIFT = 0.30f
private const val HOVER = 0.12f

/** Squares whose piece should slide in: the mover, plus the rook when castling. Value = square it came from. */
fun slidingPieces(position: Position, lastMove: Move?): Map<Int, Int> {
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
    CalloutChip(
        c,
        Modifier
            .zIndex(7f)
            .layout { measurable, constraints ->
                val p = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                val left = ((x + 0.5f) * cellPx - p.width / 2f).roundToInt().coerceIn(0, (constraints.maxWidth - p.width).coerceAtLeast(0))
                val top = (y * cellPx - gap - p.height).roundToInt().coerceAtLeast(0)
                layout(constraints.maxWidth, constraints.maxHeight) { p.place(left, top) }
            },
    )
}

/** The label of a [BoardCallout]: "3 attack · 1 defends", each part in its mark's colour. Callers position it. */
@Composable
fun CalloutChip(c: BoardCallout, modifier: Modifier = Modifier) {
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
        modifier = modifier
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

/** Key of a piece's 2D artwork in [CmImages.piece]: "wK", "bN"… */
fun pieceKey(side: Side, fen: Char): String = (if (side == Side.WHITE) "w" else "b") + fen.uppercaseChar()

/** Column/row of a square on screen, row 0 at the top. */
internal fun cellOrigin(square: Int, orientation: Side): Pair<Int, Int> {
    val f = Squares.file(square)
    val r = Squares.rank(square)
    return if (orientation == Side.WHITE) f to 7 - r else 7 - f to r
}

/** The colour of a mark or arrow of this kind (shared by the 2D and 3D boards). */
fun MarkKind.color(): Color = when (this) {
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
