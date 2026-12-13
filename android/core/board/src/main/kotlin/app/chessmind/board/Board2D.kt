package app.chessmind.board

import androidx.annotation.VisibleForTesting
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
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
import kotlin.math.hypot
import kotlin.math.roundToInt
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

/** Test hook: how many times the board's body has been composed. Moving pieces must not recompose it per frame. */
@VisibleForTesting
object Board2DStats {
    @Volatile
    var compositions: Int = 0
}

/**
 * The 2D board (docs/UI_REFERENCE.md §4, prototype `.b2`): the 8×8 grid inside a dark frame with a gold inlay and the
 * coordinates in the frame. Static by default; pass [onMove] and [movableSide] to let the player move pieces by
 * tapping or dragging. Only legal moves are ever reported. Promotions ask which piece first.
 *
 * Rendering: squares and highlights, pieces and beams are three canvas layers. Piece motion (drag, glide, slide-in,
 * the held move's float) is read only while drawing, so a moving piece redraws one layer and never recomposes or
 * re-lays out the board.
 *
 * [framed] false draws the bare grid (thumbnails such as the Settings preview).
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
    framed: Boolean = true,
) {
    BoxWithConstraints(
        modifier
            .aspectRatio(1f)
            .semantics { contentDescription = BoardDescriber.describe(position, marks, ghost) },
    ) {
        val size = maxWidth
        if (framed) {
            val margin = size * FRAME
            Canvas(Modifier.fillMaxSize()) { drawFrame(size.toPx() * FRAME) }
            if (showCoordinates) FrameCoordinates(size, margin, orientation)
            Box(Modifier.offset(margin, margin).size(size - margin * 2)) {
                BoardGrid(
                    position, theme, orientation, marks, arrows, ghost, lastMove, movableSide, showLegalMoves, onMove,
                    onTapSquare, callout, corner = 3.dp, coordinatesInside = false,
                )
            }
        } else {
            Box(
                Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(8.dp))
                    .border(1.dp, FRAME_GOLD.copy(alpha = 0.5f), RoundedCornerShape(8.dp)),
            ) {
                BoardGrid(
                    position, theme, orientation, marks, arrows, ghost, lastMove, movableSide, showLegalMoves, onMove,
                    onTapSquare, callout, corner = 8.dp, coordinatesInside = showCoordinates,
                )
            }
        }
    }
}

@Composable
private fun BoardGrid(
    position: Position,
    theme: BoardTheme,
    orientation: Side,
    marks: List<SquareMark>,
    arrows: List<BoardArrow>,
    ghost: GhostMove?,
    lastMove: Move?,
    movableSide: Side?,
    showLegalMoves: Boolean,
    onMove: ((Move) -> Unit)?,
    onTapSquare: ((Int) -> Unit)?,
    callout: BoardCallout?,
    corner: Dp,
    coordinatesInside: Boolean,
) {
    val light = Color(theme.light)
    val dark = Color(theme.dark)
    val haptic = LocalHapticFeedback.current
    val settings = LocalBoardSettings.current
    val motion = settings.motion
    val haptics = remember(haptic, settings.haptics) { BoardHaptics(haptic, settings.haptics) }
    fun timed(base: Int) = BoardMotion.ms(base, motion)
    val sounds = LocalBoardSounds.current
    val resources = LocalContext.current.resources
    val scope = rememberCoroutineScope()
    val interactive = onMove != null && movableSide != null && movableSide == position.sideToMove
    val legal = remember(position, interactive) { if (interactive) position.legalMoves() else emptyList() }

    var selected by remember(position) { mutableStateOf<Int?>(null) }
    var promotion by remember(position) { mutableStateOf<Pair<Int, Int>?>(null) }
    val currentOnMove by rememberUpdatedState(onMove)
    val currentLastMove by rememberUpdatedState(lastMove)
    val currentGhost by rememberUpdatedState(ghost)
    val currentPosition by rememberUpdatedState(position)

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
    /** The last move whose landing was heard, so a move sounds once however it arrived. */
    var sounded by remember { mutableStateOf<Move?>(null) }
    var dragging by remember { mutableStateOf(false) }
    var dragMoved by remember { mutableStateOf(false) }
    // Finger and grab are read only while drawing: dragging redraws the piece layer, nothing else.
    val finger = remember { mutableStateOf(Offset.Zero) }
    var grab by remember { mutableStateOf(Offset.Zero) }
    val flight = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    val raise = remember { Animatable(0f) } // lift above the board, in cells
    val grow = remember { Animatable(1f) }
    val handApplied = hand?.move != null && hand?.move == lastMove

    // Opponent moves (and anything the board didn't carry itself) slide in; a captured piece fades as it's taken.
    val slide = remember { Animatable(1f) }
    // Which move [slide] is animating. Until its effect starts, a new move is drawn at its start (no one-frame flash).
    var sliding by remember { mutableStateOf<Move?>(null) }
    LaunchedEffect(playedMove) {
        val m = playedMove
        if (m != null) {
            slide.snapTo(0f)
            sliding = m
            // A move the board carried is already on its square; only a castling rook still slides.
            slide.animateTo(1f, tween(BoardMotion.travelMs(SLIDE_MS, motion, m.from, m.to), easing = SlideEasing))
            if (m != carried && sounded != m) {
                sounded = m
                before?.let { b ->
                    val sound = BoardSounds.soundOf(b, m)
                    sounds.play(sound)
                    // The opponent's captures and checks are felt as well as heard; quiet moves aren't.
                    if (sound == BoardSound.Capture || sound == BoardSound.Check) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                }
            }
        } else {
            sliding = m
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
    // Legal-move dots fade in when a piece is picked (motion spec §3).
    val dotsIn = remember { Animatable(1f) }
    LaunchedEffect(selected) {
        if (selected != null) { dotsIn.snapTo(0f); dotsIn.animateTo(1f, tween(timed(DOTS_MS), easing = EaseOut)) }
    }
    // A drop on a square the piece can't reach flashes that square briefly as the piece goes home.
    val reject = remember { Animatable(0f) }
    var rejectSquare by remember { mutableStateOf<Int?>(null) }
    val captureTargets = remember(targets, position) {
        targets.filter { sq -> position.pieceAt(sq) != null || legal.any { it.to == sq && position.isEnPassant(it) } }.toSet()
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        SideEffect { Board2DStats.compositions++ }
        val cell = maxWidth / 8
        val cellPx = with(LocalDensity.current) { cell.toPx() }
        val cornerPx = with(LocalDensity.current) { corner.toPx() }
        val sprites = remember(cellPx.roundToInt(), resources) { PieceSprites.forCell(resources, cellPx.roundToInt()) }
        fun squareAt(p: Offset): Int? {
            if (p.x < 0 || p.y < 0) return null
            val col = (p.x / cellPx).toInt()
            val row = (p.y / cellPx).toInt()
            if (col !in 0..7 || row !in 0..7) return null
            return if (orientation == Side.WHITE) Squares.of(col, 7 - row) else Squares.of(7 - col, row)
        }
        fun topLeft(sq: Int): Offset = cellOrigin(sq, orientation).let { (x, y) -> Offset(x * cellPx, y * cellPx) }
        fun handPoint(): Offset = if (dragging) finger.value - grab else flight.value

        fun lift(to: Float, scale: Float, ms: Int) {
            scope.launch { raise.animateTo(to, tween(ms, easing = EaseOut)) }
            scope.launch { grow.animateTo(scale, tween(ms, easing = EaseOut)) }
        }

        /** The move [m] has touched down: one sound, the first time. */
        fun landed(m: Move, from: Position) {
            if (sounded == m) return
            sounded = m
            sounds.play(BoardSounds.soundOf(from, m))
        }

        /** Glides the piece in hand back to its square, then lets go of it. */
        fun returnHome(base: Int = RETURN_MS) {
            val h = hand ?: return
            val from = handPoint()
            val ms = timed(base)
            dragging = false
            dragMoved = false
            lift(0f, 1f, ms)
            scope.launch {
                flight.snapTo(from)
                flight.animateTo(topLeft(h.from), tween(ms, easing = EaseOut))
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
                    val wasHeld = h.ghost
                    if (wasHeld) hand = h.copy(ghost = false)
                    lift(0f, 1f, if (wasHeld) timed(SETTLE_MS) else 0)
                    scope.launch {
                        if (wasHeld) delay(timed(SETTLE_MS).toLong())
                        h.before?.let { landed(h.move, it) }
                        if (hand?.move == h.move) hand = null
                    }
                }
                g != null && g.from == h.move.from && g.to == h.move.to -> if (!h.ghost) {
                    hand = h.copy(ghost = true)
                    lift(HOVER, PieceSprites.LIFT_SCALE, timed(HOLD_MS))
                }
                else -> returnHome()
            }
        }

        /** Carries the piece in hand from [start] to [to] for [move] (null while a promotion is chosen). */
        fun land(h: Hand, move: Move?, to: Int, ms: Int, start: Offset = handPoint()) {
            val landedHand = h.copy(move = move, to = to, before = currentPosition)
            hand = landedHand
            dragging = false
            dragMoved = false
            lift(0f, 1f, ms)
            scope.launch {
                flight.snapTo(start)
                flight.animateTo(topLeft(to), tween(ms, easing = EaseOut))
                if (move == null) return@launch // promotion: wait for the choice
                resolve()
                // A parent that neither played nor held the move (e.g. recording a candidate) gets the piece back.
                delay(UNCLAIMED_MS)
                if (hand === landedHand && currentLastMove != move && currentGhost?.let { it.from == move.from && it.to == move.to } != true) returnHome()
            }
        }

        fun play(h: Hand, move: Move, ms: Int, start: Offset = handPoint()) {
            carried = move
            land(h, move, move.to, ms, start)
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
                    land(Hand(sel, piece), null, square, BoardMotion.travelMs(TAP_MOVE_MS, motion, sel, square), topLeft(sel))
                    promotion = sel to square
                }
                sel != null && options.size == 1 -> {
                    val piece = position.pieceAt(sel) ?: return
                    play(Hand(sel, piece), options.first(), BoardMotion.travelMs(TAP_MOVE_MS, motion, sel, square), topLeft(sel))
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
                    if (to != null && to != from) {
                        selected = null
                        rejectSquare = to
                        haptics.performHapticFeedback(HapticFeedbackType.Reject)
                        scope.launch { reject.snapTo(1f); reject.animateTo(0f, tween(maxOf(MIN_REJECT_MS, timed(REJECT_MS)))) }
                    }
                }
                options.size > 1 -> {
                    land(h, null, to!!, timed(DROP_MS))
                    promotion = from to to
                }
                else -> {
                    selected = null
                    play(h, options.first(), timed(DROP_MS))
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
                    // Own piece: it's in hand from the first touch and follows the finger with no dead zone. It lifts
                    // only once it's really dragged, so a tap to select doesn't bob.
                    val wasSelected = selected == sq
                    selected = sq
                    grab = down.position - topLeft(sq)
                    finger.value = down.position
                    hand = Hand(sq, piece)
                    dragging = true
                    dragMoved = false
                    scope.launch { raise.snapTo(0f); grow.snapTo(1f) }
                    if (!wasSelected) haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                        if (change == null) {
                            returnHome()
                            return@awaitEachGesture
                        }
                        if (!change.pressed) {
                            change.consume()
                            if (!dragMoved) {
                                returnHome(SNAP_MS)
                                if (wasSelected) selected = null
                            } else {
                                drop(sq, squareAt(change.position))
                            }
                            return@awaitEachGesture
                        }
                        if (!dragMoved && (change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                            dragMoved = true
                            lift(DRAG_LIFT, PieceSprites.LIFT_SCALE, timed(PICK_MS))
                        }
                        finger.value = change.position
                        change.consume()
                    }
                }
            }
            onTapSquare != null -> Modifier.pointerInput(position, orientation, cellPx) {
                detectTapGestures { p -> squareAt(p)?.let { currentOnTapSquare?.invoke(it) } }
            }
            else -> Modifier
        }

        // ---- Layer 1: squares, highlights, marks, legal moves ----
        val pulse = if (marks.any { it.kind == MarkKind.Threat }) pulseState() else null
        Canvas(Modifier.fillMaxSize().then(input)) {
            val s = size.width / 8
            val grid = RoundRect(0f, 0f, size.width, size.height, CornerRadius(cornerPx))
            clipPath(Path().apply { addRoundRect(grid) }) {
                drawRect(light)
                for (sq in 0 until 64) {
                    if (!Squares.isDark(sq)) continue
                    val (x, y) = cellOrigin(sq, orientation)
                    drawRect(dark, Offset(x * s, y * s), Size(s, s))
                }
                lastMove?.let { m -> listOf(m.from, m.to).forEach { fillSquare(it, s, orientation, LAST_MOVE) } }
                checkSquare?.let { sq ->
                    val (x, y) = cellOrigin(sq, orientation)
                    val c = Offset((x + 0.5f) * s, (y + 0.5f) * s)
                    drawRect(
                        Brush.radialGradient(listOf(CmColors.Coral.copy(alpha = 0.85f), CmColors.Coral.copy(alpha = 0f)), c, s * 0.72f),
                        Offset(x * s, y * s), Size(s, s),
                    )
                }
                selected?.let { fillSquare(it, s, orientation, SELECTED) }
                rejectSquare?.let { sq -> if (reject.value > 0f) fillSquare(sq, s, orientation, CmColors.Coral.copy(alpha = 0.5f * reject.value)) }
                marks.forEach { m -> drawMark(m, s, orientation, pulse?.value ?: 1f) }
                if (showLegalMoves) {
                    targets.forEach { sq ->
                        val (x, y) = cellOrigin(sq, orientation)
                        val c = Offset((x + 0.5f) * s, (y + 0.5f) * s)
                        if (sq in captureTargets) {
                            drawCircle(DOT_INK.copy(alpha = 0.35f * dotsIn.value), s * (0.36f + 0.0475f * dotsIn.value), c, style = Stroke(s * 0.105f))
                        } else {
                            drawCircle(DOT_INK.copy(alpha = 0.38f * dotsIn.value), s * (0.08f + 0.05f * dotsIn.value), c)
                        }
                    }
                }
            }
        }
        if (coordinatesInside) InnerCoordinates(cell, orientation, light, dark)

        // ---- Layer 2: pieces. Everything that moves is read here, in the draw phase. ----
        val h = hand
        // A ghost the board didn't carry itself (e.g. restored state) is drawn still, hovering over its square.
        val staticGhost = ghost?.takeIf { g -> h?.move?.let { it.from == g.from && it.to == g.to } != true }
        val resting = remember(position, h, handApplied, staticGhost, slides) {
            buildList {
                for (sq in 0 until 64) {
                    val piece = position.pieceAt(sq) ?: continue
                    var alpha = if (staticGhost?.from == sq) GHOST_ORIGIN else 1f
                    if (h != null) {
                        val to = h.to
                        if (handApplied && sq == to) continue
                        if (!handApplied) {
                            if (sq == h.from) {
                                if (h.ghost) alpha = GHOST_ORIGIN else continue
                            }
                            if (!h.ghost && to != null && sq == to) continue
                        }
                    }
                    add(Resting(sq, piece, alpha, slides[sq]))
                }
            }
        }
        val floating = if (h?.ghost == true || staticGhost != null) floatState() else null
        val shown = h?.let { (if (handApplied) it.to?.let(position::pieceAt) else null) ?: it.piece }
        val ghostPiece = staticGhost?.let { position.pieceAt(it.from) }
        Canvas(Modifier.fillMaxSize().graphicsLayer()) {
            val s = cellPx
            fun center(sq: Int) = cellOrigin(sq, orientation).let { (x, y) -> Offset((x + 0.5f) * s, (y + 0.5f) * s) }
            // Where a dragged piece would land.
            if (dragging && dragMoved && h != null) {
                squareAt(finger.value)?.takeIf { it != h.from }?.let { sq ->
                    val (x, y) = cellOrigin(sq, orientation)
                    drawRect(HOVER_RING, Offset(x * s + s * 0.03f, y * s + s * 0.03f), Size(s * 0.94f, s * 0.94f), style = Stroke(s * 0.06f))
                }
            }
            val t = if (playedMove != null && sliding != playedMove) 0f else slide.value
            taken?.takeIf { t < 1f }?.let { (sq, piece) ->
                drawSprite(sprites.rest(piece), center(sq), alpha = (1f - (t - 0.5f).coerceAtLeast(0f) * 2f).coerceIn(0f, 1f))
            }
            var movers: MutableList<Resting>? = null
            for (r in resting) {
                if (r.from != null && t < 1f) {
                    (movers ?: mutableListOf<Resting>().also { movers = it }).add(r)
                    continue
                }
                drawSprite(sprites.rest(r.piece), center(r.square), alpha = r.alpha)
            }
            movers?.forEach { r ->
                val a = center(r.from!!)
                val b = center(r.square)
                drawSprite(sprites.rest(r.piece), a + (b - a) * t)
            }
            if (staticGhost != null && ghostPiece != null) {
                val lift = (HOVER + (floating?.value ?: 0f)) * s
                drawSprite(sprites.held(ghostPiece), center(staticGhost.to) - Offset(0f, lift), PieceSprites.LIFT_SCALE, PieceSprites.LIFT_SCALE)
            }
            if (h != null && shown != null) {
                val p = (if (dragging) finger.value - grab else flight.value) + Offset(s / 2, s / 2)
                val bob = if (h.ghost) floating?.value ?: 0f else 0f
                val c = Offset(p.x, p.y - (raise.value + bob) * s)
                val scale = grow.value
                if (h.ghost) {
                    drawSprite(sprites.held(shown), c, scale, PieceSprites.LIFT_SCALE)
                } else {
                    // Cross-fade the resting and lifted shadows as the piece rises or settles.
                    val k = (raise.value / DRAG_LIFT).coerceIn(0f, 1f)
                    drawSprite(sprites.rest(shown), c, scale, alpha = 1f - k)
                    drawSprite(sprites.lifted(shown), c, scale, PieceSprites.LIFT_SCALE, alpha = k)
                }
            }
        }

        // ---- Layer 3: the coach's beams, drawn in ----
        if (arrows.isNotEmpty()) {
            val drawIn = remember(arrows) { Animatable(0f) }
            LaunchedEffect(arrows) { drawIn.animateTo(1f, tween(timed(BEAM_MS), easing = SlideEasing)) }
            Canvas(Modifier.fillMaxSize().graphicsLayer()) {
                arrows.forEach { drawBeam(it, cellPx, orientation, drawIn.value) }
            }
        }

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
                    landed(move, position)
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

/** The threat marks' pulse (prototype `@keyframes pulse`: opacity 1 → .55 → 1 over 1.2 s). */
@Composable
private fun pulseState(): State<Float> =
    rememberInfiniteTransition(label = "pulse").animateFloat(
        1f, 0.55f, infiniteRepeatable(tween(600, easing = EaseInOut), RepeatMode.Reverse), label = "pulse",
    )

/** The held piece's float (prototype `@keyframes float`: up a further 8% of a square and back over 1.8 s). */
@Composable
private fun floatState(): State<Float> =
    rememberInfiniteTransition(label = "float").animateFloat(
        0f, 0.08f, infiniteRepeatable(tween(900, easing = EaseInOut), RepeatMode.Reverse), label = "float",
    )

/** The piece the board is carrying. [to] is where it was put down; [move] once the move is final. */
@Immutable
private data class Hand(
    val from: Int,
    val piece: Piece,
    val move: Move? = null,
    val to: Int? = null,
    val ghost: Boolean = false,
    /** The position the move was made in (for its sound). */
    val before: Position? = null,
)

/** A piece drawn on its square; [from] is where it slides in from, if it's the move that just happened. */
@Immutable
private data class Resting(val square: Int, val piece: Piece, val alpha: Float, val from: Int?)

// Motion. Moves the player makes pick up speed gently and take a long, soft landing; moves that arrive (the
// opponent's) ease in and out so the eye can follow them. Timings are unhurried on purpose: smooth over snappy.
private val EaseOut = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f)
private val SlideEasing = CubicBezierEasing(0.45f, 0.05f, 0.2f, 1f)
private val EaseInOut = CubicBezierEasing(0.45f, 0f, 0.55f, 1f)
private const val SLIDE_MS = 320
private const val TAP_MOVE_MS = 250
private const val DROP_MS = 110
private const val RETURN_MS = 240
private const val SNAP_MS = 120
private const val SETTLE_MS = 190
private const val HOLD_MS = 300
private const val PICK_MS = 150
private const val BEAM_MS = 480
private const val UNCLAIMED_MS = 700L
private const val DOTS_MS = 130
private const val REJECT_MS = 360
/** The illegal-drop flash is feedback, not motion: it stays visible with animations off. */
private const val MIN_REJECT_MS = 200

private const val DRAG_LIFT = 0.30f
private const val HOVER = 0.16f
private const val GHOST_ORIGIN = 0.28f

private const val FRAME = 0.05f
private val FRAME_GOLD = Color(0xFFD6B26C)
private val DOT_INK = Color(0xFF0A0C10)
private val LAST_MOVE = Color(0x7AE6C27A) // rgba(230,194,122,.48)
private val SELECTED = Color(0x47F4EFE6) // rgba(244,239,230,.28)
private val HOVER_RING = Color(0x99F4EFE6)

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

/** The frame (prototype `.b2f` and `.b2in`): a dark gradient slab and a gold inlay around the grid. */
private fun DrawScope.drawFrame(margin: Float) {
    val r = size.width * 0.045f
    drawRoundRect(
        Brush.linearGradient(listOf(Color(0xFF17181E), Color(0xFF0A0B0F)), Offset(size.width * 0.33f, 0f), Offset(size.width * 0.67f, size.height)),
        cornerRadius = CornerRadius(r),
    )
    drawRoundRect(Color(0x0FFFFFFF), cornerRadius = CornerRadius(r), style = Stroke(1.dp.toPx()))
    drawLine(Color(0x12FFFFFF), Offset(r, 0.5f), Offset(size.width - r, 0.5f), 1.dp.toPx())
    val inner = size.width - margin * 2
    val corner = 3.dp.toPx()
    drawRoundRect(Color(0x59000000), Offset(margin - 5.dp.toPx(), margin - 5.dp.toPx()), Size(inner + 10.dp.toPx(), inner + 10.dp.toPx()), CornerRadius(corner + 5.dp.toPx()))
    val gold = 1.5.dp.toPx()
    drawRoundRect(FRAME_GOLD.copy(alpha = 0.75f), Offset(margin - gold / 2, margin - gold / 2), Size(inner + gold, inner + gold), CornerRadius(corner + gold / 2), style = Stroke(gold))
}

/** Coordinates in the frame, in gold (prototype `.b2c`). */
@Composable
private fun FrameCoordinates(size: Dp, margin: Dp, orientation: Side) {
    val cell = (size - margin * 2) / 8
    val style = CmType.Label.copy(fontSize = (size.value * 0.028f).coerceIn(8f, 12f).sp, fontWeight = FontWeight.Bold, color = FRAME_GOLD.copy(alpha = 0.9f))
    for (i in 0 until 8) {
        val file = if (orientation == Side.WHITE) i else 7 - i
        val rank = if (orientation == Side.WHITE) 8 - i else i + 1
        CentredLabel(('a' + file).toString(), style, margin + cell * i + cell / 2, size - margin / 2)
        CentredLabel(rank.toString(), style, margin / 2, margin + cell * i + cell / 2)
    }
}

@Composable
private fun CentredLabel(text: String, style: androidx.compose.ui.text.TextStyle, x: Dp, y: Dp) {
    Text(
        text,
        style = style,
        maxLines = 1,
        modifier = Modifier.layout { measurable, constraints ->
            val p = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
            layout(constraints.maxWidth, constraints.maxHeight) {
                p.place((x.toPx() - p.width / 2f).roundToInt(), (y.toPx() - p.height / 2f).roundToInt())
            }
        },
    )
}

/** Coordinates inside the edge squares, for the frameless board. */
@Composable
private fun InnerCoordinates(cell: Dp, orientation: Side, light: Color, dark: Color) {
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
        style = CmType.Strong.copy(fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold),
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

private fun DrawScope.fillSquare(sq: Int, s: Float, orientation: Side, color: Color) {
    val (x, y) = cellOrigin(sq, orientation)
    drawRect(color, Offset(x * s, y * s), Size(s, s))
}

/** Square marks as the prototype draws them (`.mk[data-k=…]`): threats pulse in coral, support glows emerald. */
private fun DrawScope.drawMark(m: SquareMark, s: Float, orientation: Side, pulse: Float) {
    val (x, y) = cellOrigin(m.square, orientation)
    when (m.kind) {
        MarkKind.Target -> drawCircle(m.kind.color().copy(alpha = 0.55f), s * 0.16f, Offset((x + 0.5f) * s, (y + 0.5f) * s))
        MarkKind.Threat -> drawRect(CmColors.Coral.copy(alpha = 0.55f * pulse), Offset(x * s, y * s), Size(s, s))
        MarkKind.Support -> drawRect(CmColors.Emerald.copy(alpha = 0.42f), Offset(x * s, y * s), Size(s, s))
        MarkKind.Selected, MarkKind.LastMove -> drawRect(LAST_MOVE, Offset(x * s, y * s), Size(s, s))
    }
}

/**
 * A coach beam (prototype `beam()`): a gently curved line with a soft glow and an arrowhead, drawn from its start
 * over [progress] 0 → 1.
 */
private fun DrawScope.drawBeam(a: BoardArrow, s: Float, orientation: Side, progress: Float) {
    val (fx, fy) = cellOrigin(a.from, orientation)
    val (tx, ty) = cellOrigin(a.to, orientation)
    val x1 = (fx + 0.5f) * s
    val y1 = (fy + 0.5f) * s
    val x2 = (tx + 0.5f) * s
    val y2 = (ty + 0.5f) * s
    val dx = x2 - x1
    val dy = y2 - y1
    val len = hypot(dx, dy).coerceAtLeast(1f)
    val ex = x2 - dx / len * s * 0.24f
    val ey = y2 - dy / len * s * 0.24f
    val cx = (x1 + ex) / 2 - dy * 0.16f
    val cy = (y1 + ey) / 2 + dx * 0.16f
    val full = Path().apply {
        moveTo(x1, y1)
        quadraticTo(cx, cy, ex, ey)
    }
    val path = if (progress >= 1f) full else Path().also { out ->
        val measure = PathMeasure()
        measure.setPath(full, false)
        measure.getSegment(0f, measure.length * progress, out, true)
    }
    val color = a.kind.color()
    drawPath(path, color.copy(alpha = 0.12f), style = Stroke(s * 0.34f, cap = StrokeCap.Round))
    drawPath(path, color.copy(alpha = 0.2f), style = Stroke(s * 0.2f, cap = StrokeCap.Round))
    drawPath(path, color, style = Stroke(s * 0.1f, cap = StrokeCap.Round))
    val headAlpha = ((progress - 0.85f) / 0.15f).coerceIn(0f, 1f)
    if (headAlpha > 0f) {
        val tl = hypot(ex - cx, ey - cy).coerceAtLeast(1f)
        val ux = (ex - cx) / tl
        val uy = (ey - cy) / tl
        val hw = s * 0.2f
        val hl = s * 0.34f
        val head = Path().apply {
            moveTo(ex + ux * hl * 0.7f, ey + uy * hl * 0.7f)
            lineTo(ex - ux * hl * 0.3f - uy * hw, ey - uy * hl * 0.3f + ux * hw)
            lineTo(ex - ux * hl * 0.3f + uy * hw, ey - uy * hl * 0.3f - ux * hw)
            close()
        }
        drawPath(head, color.copy(alpha = headAlpha))
    }
}
