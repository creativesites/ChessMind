package app.chessmind.board3d

import android.content.Context
import android.view.TextureView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import app.chessmind.board.Board2D
import app.chessmind.board.BoardArrow
import app.chessmind.board.BoardCallout
import app.chessmind.board.BoardDescriber
import app.chessmind.board.BoardSounds
import app.chessmind.board.BoardHaptics
import app.chessmind.board.BoardMotion
import app.chessmind.board.BoardSound
import app.chessmind.board.LocalBoardSettings
import app.chessmind.board.LocalBoardSounds
import app.chessmind.board.CalloutChip
import app.chessmind.board.GhostMove
import app.chessmind.board.MarkKind
import app.chessmind.board.SquareMark
import app.chessmind.board.color
import app.chessmind.board.pieceKey
import app.chessmind.board.slidingPieces
import app.chessmind.board3d.mesh.ChessSet
import app.chessmind.board3d.mesh.SetAssets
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
import app.chessmind.model.CameraView
import app.chessmind.model.PieceSet
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Creates the renderer for a [Board3D]. Returns null if it can't start (the board then shows in 2D). */
fun interface StageFactory {
    fun create(context: Context, view: TextureView, onFirstFrame: () -> Unit): Stage?

    /** Whether to try at all; checked before anything is shown, so an unsupported device goes straight to 2D. */
    fun supported(context: Context): Boolean = true
}

/** Filament, guarded: a renderer that can't be created leaves the board in 2D. */
object FilamentStageFactory : StageFactory {
    override fun supported(context: Context): Boolean = Board3DSupport.available(context)

    override fun create(context: Context, view: TextureView, onFirstFrame: () -> Unit): Stage? {
        if (!Board3DSupport.available(context)) return null
        Board3DSupport.starting(context)
        return runCatching {
            FilamentStage(context, view) {
                Board3DSupport.started(context)
                onFirstFrame()
            }
        }.onFailure { Board3DSupport.started(context) }.getOrNull()
    }
}

/**
 * The 3D stage (docs/UI_REFERENCE.md §4, prototype-v3 `Board3D`): the same board as [Board2D] — same parameters, same
 * tap-and-drag rules, same coaching overlays — drawn as sculpted pieces on a lit board. It fills [modifier]'s bounds
 * and frames the board inside them. Pieces hop from square to square (520 ms, ease-in-out cubic, knights higher).
 *
 * If the device can't render 3D, it shows [Board2D] instead, so callers never need a fallback of their own.
 */
@Composable
fun Board3D(
    position: Position,
    modifier: Modifier = Modifier,
    theme: BoardTheme = BoardTheme.FOREST,
    orientation: Side = Side.WHITE,
    marks: List<SquareMark> = emptyList(),
    arrows: List<BoardArrow> = emptyList(),
    ghost: GhostMove? = null,
    showCoordinates: Boolean = true,
    lastMove: Move? = null,
    movableSide: Side? = null,
    showLegalMoves: Boolean = true,
    onMove: ((Move) -> Unit)? = null,
    onTapSquare: ((Int) -> Unit)? = null,
    callout: BoardCallout? = null,
    stageFactory: StageFactory = FilamentStageFactory,
) {
    val context = LocalContext.current
    val inspection = LocalInspectionMode.current
    var failed by remember { mutableStateOf(inspection || !stageFactory.supported(context)) }
    if (failed) {
        Box(modifier, contentAlignment = Alignment.Center) {
            Board2D(
                position, Modifier.widthIn(max = 560.dp), theme, orientation, marks, arrows, ghost, showCoordinates, lastMove,
                movableSide, showLegalMoves, onMove, onTapSquare, callout,
            )
        }
        return
    }

    val settings = LocalBoardSettings.current
    val motion = settings.motion
    val haptic = LocalHapticFeedback.current
    val haptics = remember(haptic, settings.haptics) { BoardHaptics(haptic, settings.haptics) }
    fun timed(base: Int) = BoardMotion.ms(base, motion)
    val scope = rememberCoroutineScope()
    val interactive = onMove != null && movableSide != null && movableSide == position.sideToMove
    val legal = remember(position, interactive) { if (interactive) position.legalMoves() else emptyList() }

    var selected by remember(position) { mutableStateOf<Int?>(null) }
    var promotion by remember(position) { mutableStateOf<Pair<Int, Int>?>(null) }
    val currentOnMove by rememberUpdatedState(onMove)
    val currentLastMove by rememberUpdatedState(lastMove)
    val currentGhost by rememberUpdatedState(ghost)
    val currentPosition by rememberUpdatedState(position)
    val sounds = LocalBoardSounds.current
    /** The last move whose landing was heard, so a move sounds once however it arrived. */
    var sounded by remember { mutableStateOf<Move?>(null) }

    // The previous position, so a move that just happened can be animated (and a takeback isn't replayed as a move).
    val previous = remember { mutableStateOf<Position?>(null) }
    val before = remember(position) { previous.value }
    SideEffect { previous.value = position }
    val playedMove = remember(position, lastMove) {
        lastMove?.takeIf { m -> before != null && runCatching { before.play(m) == position }.getOrDefault(false) }
    }

    // ---- The piece in hand: dragged, flying to or from a square, or hovering as the coach's held move ----
    var hand by remember { mutableStateOf<Hand?>(null) }
    var carried by remember { mutableStateOf<Move?>(null) }
    var dragging by remember { mutableStateOf(false) }
    var finger by remember { mutableStateOf(Offset.Zero) } // board-plane point under the finger (x, z)
    var grab by remember { mutableStateOf(Offset.Zero) }
    val flight = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    val raise = remember { Animatable(0f) }
    val grow = remember { Animatable(1f) }
    val arc = remember { Animatable(1f) }
    var arcHeight by remember { mutableStateOf(0f) }

    // Opponent moves (and anything the board didn't carry itself) hop across; the captured piece sinks away.
    val slide = remember { Animatable(1f) }
    val settle = remember { Animatable(1f) }
    LaunchedEffect(playedMove) {
        if (playedMove != null) {
            slide.snapTo(0f)
            slide.animateTo(1f, tween(BoardMotion.travelMs(HOP_MS, motion, playedMove.from, playedMove.to), easing = EaseInOutCubic))
            if (playedMove != carried) {
                if (sounded != playedMove) {
                    sounded = playedMove
                    before?.let { b ->
                        val sound = BoardSounds.soundOf(b, playedMove)
                        sounds.play(sound)
                        if (sound == BoardSound.Capture || sound == BoardSound.Check) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    }
                }
                settle.snapTo(0f)
                settle.animateTo(1f, tween(timed(SETTLE_SQUASH_MS)))
            }
        } else {
            slide.snapTo(1f)
        }
    }
    val slides: Map<Int, Int> = remember(playedMove, position, carried) {
        val all = slidingPieces(position, playedMove)
        if (playedMove != null && playedMove == carried) all - playedMove.to else all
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

    BoxWithConstraints(modifier.semantics { contentDescription = BoardDescriber.describe(position, marks, ghost) }) {
        val density = LocalDensity.current
        val w = constraints.maxWidth
        val h = constraints.maxHeight
        val margin = with(density) { 6.dp.toPx() }
        // The player's view: follows the saved one, and two fingers change it live (saved when they lift).
        var view by remember { mutableStateOf(settings.camera) }
        var orbiting by remember { mutableStateOf(false) }
        LaunchedEffect(settings.camera) { if (!orbiting) view = settings.camera }
        val camera = remember(w, h, orientation, view) {
            StageCamera(
                w, h, orientation, elevation = view.tilt.toDouble(), topPx = margin, bottomPx = margin,
                turn = view.turn.toDouble(), zoom = view.zoom.toDouble(),
            )
        }
        val currentCamera = rememberUpdatedState(camera)
        val currentOnCameraChange by rememberUpdatedState(settings.onCameraChange)

        fun centre(sq: Int): Offset = ChessSet.squareCentre(Squares.file(sq), Squares.rank(sq)).let { (x, z) -> Offset(x, z) }
        fun planeAt(p: Offset): Offset? = camera.onPlane(p.x, p.y)?.let { (x, z) -> Offset(x.toFloat(), z.toFloat()) }
        fun handPoint(): Offset = if (dragging) finger - grab else flight.value

        fun lift(to: Float, scale: Float, ms: Int) {
            scope.launch { raise.animateTo(to, tween(ms, easing = FastOutSlowInEasing)) }
            scope.launch { grow.animateTo(scale, tween(ms, easing = FastOutSlowInEasing)) }
        }

        fun returnHome(base: Int = RETURN_MS) {
            val held = hand ?: return
            val from = handPoint()
            val ms = timed(base)
            dragging = false
            lift(0f, 1f, ms)
            scope.launch {
                flight.snapTo(from)
                flight.animateTo(centre(held.from), tween(ms, easing = EaseInOutCubic))
                if (hand === held) hand = null
            }
        }

        fun resolve() {
            val held = hand ?: return
            if (dragging || held.move == null) return
            val g = currentGhost
            when {
                currentLastMove == held.move -> if (!flight.isRunning) {
                    lift(0f, 1f, timed(SETTLE_MS))
                    scope.launch {
                        delay(timed(SETTLE_MS).toLong())
                        val m = held.move
                        if (sounded != m) {
                            sounded = m
                            held.before?.let { sounds.play(BoardSounds.soundOf(it, m)) }
                        }
                        if (hand === held) hand = null
                    }
                }
                g != null && g.from == held.move.from && g.to == held.move.to -> if (!held.ghost) {
                    hand = held.copy(ghost = true)
                    lift(HOVER, 1f, timed(HOVER_MS))
                }
                else -> returnHome()
            }
        }

        /** Carries the piece in hand to [to]: a hop from its square for a tap, a short glide down from the finger. */
        fun land(held: Hand, move: Move?, to: Int, ms: Int, from: Offset = handPoint()) {
            val landed = held.copy(move = move, to = to, before = currentPosition)
            val tapped = !dragging
            hand = landed
            dragging = false
            lift(0f, 1f, ms)
            scope.launch {
                if (tapped) {
                    arcHeight = hopHeight(held.piece.type)
                    launch { arc.snapTo(0f); arc.animateTo(1f, tween(ms, easing = EaseInOutCubic)) }
                }
                flight.snapTo(from)
                flight.animateTo(centre(to), tween(ms, easing = if (tapped) EaseInOutCubic else FastOutSlowInEasing))
                if (move == null) return@launch
                resolve()
                delay(UNCLAIMED_MS)
                if (hand === landed && currentLastMove != move && currentGhost?.let { it.from == move.from && it.to == move.to } != true) returnHome()
            }
        }

        fun play(held: Hand, move: Move, ms: Int, from: Offset = handPoint()) {
            carried = move
            land(held, move, move.to, ms, from)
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
                    land(Hand(sel, piece), null, square, BoardMotion.travelMs(TAP_MOVE_MS, motion, sel, square), centre(sel))
                    promotion = sel to square
                }
                sel != null && options.size == 1 -> {
                    val piece = position.pieceAt(sel) ?: return
                    play(Hand(sel, piece), options.first(), BoardMotion.travelMs(TAP_MOVE_MS, motion, sel, square), centre(sel))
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
            val held = hand ?: return
            val options = if (to == null) emptyList() else legal.filter { it.from == from && it.to == to }
            when {
                options.isEmpty() -> {
                    returnHome()
                    if (to != null && to != from) {
                        selected = null
                        haptics.performHapticFeedback(HapticFeedbackType.Reject)
                    }
                }
                options.size > 1 -> {
                    land(held, null, to!!, timed(DROP_MS))
                    promotion = from to to
                }
                else -> {
                    selected = null
                    play(held, options.first(), timed(DROP_MS))
                }
            }
        }

        LaunchedEffect(position, ghost, arrows, movableSide) { resolve() }

        // ---- The renderer, fed a frame whenever anything it shows changes ----
        val inputs = rememberUpdatedState(
            Inputs(
                position, theme, marks, ghost, lastMove, selected, targets, checkSquare, slides, taken, playedMove, carried, hand,
                showLegalMoves, legal, dragging, settings.pieceSet,
            ),
        )
        var stage by remember { mutableStateOf<Stage?>(null) }
        AndroidView(
            factory = { ctx ->
                TextureView(ctx).also { tv ->
                    val s = stageFactory.create(ctx, tv) {}
                    if (s == null) failed = true else stage = s
                }
            },
            modifier = Modifier.fillMaxSize(),
        )
        DisposableEffect(Unit) { onDispose { stage?.destroy(); stage = null } }
        LaunchedEffect(stage) {
            val s = stage ?: return@LaunchedEffect
            val first = inputs.value
            withContext(Dispatchers.Default) { SetAssets.warm(first.theme.light3d.toInt(), first.theme.dark3d.toInt(), first.pieceSet) }
            snapshotFlow {
                frameOf(
                    inputs.value, currentCamera.value, slide.value, settle.value, handPoint(), raise.value, grow.value, arc.value, arcHeight,
                )
            }.collect { s.draw(it) }
        }

        // ---- Input: the piece under the finger (tall pieces win over the square behind them) ----
        val currentOnTapSquare by rememberUpdatedState(onTapSquare)
        val heights = remember(position) { (0 until 64).mapNotNull { sq -> position.pieceAt(sq)?.let { sq to it.type } }.toMap() }
        val input = when {
            interactive -> Modifier.pointerInput(position, camera) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val sq = camera.squareAt(down.position.x, down.position.y, heights)
                    if (sq == null || promotion != null) return@awaitEachGesture
                    val piece = position.pieceAt(sq)
                    if (piece == null || piece.side != movableSide) {
                        if (waitForUpOrCancellation() != null) tap(sq)
                        return@awaitEachGesture
                    }
                    val wasSelected = selected == sq
                    selected = sq
                    hand = Hand(sq, piece)
                    val touch = planeAt(down.position) ?: centre(sq)
                    grab = touch - centre(sq)
                    finger = touch
                    dragging = true
                    lift(PICK, 1.04f, timed(PICK_MS))
                    if (!wasSelected) haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                    var moved = false
                    while (true) {
                        val event = awaitPointerEvent()
                        // A second finger means the player is turning the board, not moving this piece.
                        if (event.changes.count { it.pressed } > 1) {
                            returnHome(SETTLE_MS)
                            if (!wasSelected) selected = null
                            return@awaitEachGesture
                        }
                        val change = event.changes.firstOrNull { it.id == down.id }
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
                                val p = handPoint()
                                drop(sq, StageCamera.squareAtPoint(p.x.toDouble(), p.y.toDouble()))
                            }
                            return@awaitEachGesture
                        }
                        if (!moved && (change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                            moved = true
                            lift(DRAG_LIFT, 1.06f, timed(PICK_MS))
                        }
                        planeAt(change.position)?.let { finger = it }
                        change.consume()
                    }
                }
            }
            onTapSquare != null -> Modifier.pointerInput(camera, heights) {
                detectTapGestures { p -> camera.squareAt(p.x, p.y, heights)?.let { currentOnTapSquare?.invoke(it) } }
            }
            else -> Modifier
        }
        // Two fingers turn (sideways), tilt (up and down) and zoom (pinch) the view. One finger stays with the pieces.
        val orbit = Modifier.pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                var turning = false
                while (true) {
                    val event = awaitPointerEvent()
                    val pressed = event.changes.count { it.pressed }
                    if (pressed == 0) break
                    if (pressed < 2) continue
                    if (!turning) { turning = true; orbiting = true }
                    val pan = event.calculatePan()
                    val pinch = event.calculateZoom()
                    view = CameraView(
                        view.tilt + pan.y / size.height * TILT_PER_HEIGHT,
                        view.turn - pan.x / size.width * TURN_PER_WIDTH,
                        view.zoom * pinch,
                    ).clamped()
                    event.changes.forEach { it.consume() }
                }
                if (turning) {
                    orbiting = false
                    currentOnCameraChange?.invoke(view)
                }
            }
        }
        Box(Modifier.fillMaxSize().then(orbit).then(input))

        // ---- Overlays drawn flat over the scene ----
        if (arrows.isNotEmpty()) {
            Canvas(Modifier.fillMaxSize()) { arrows.forEach { drawArrow(it, camera) } }
        }
        if (showCoordinates) Coordinates(camera, orientation)
        if (!view.isDefault && settings.onCameraChange != null) {
            ResetView(Modifier.align(Alignment.TopEnd).padding(8.dp)) {
                view = CameraView()
                currentOnCameraChange?.invoke(view)
            }
        }
        if (interactive) {
            SquareSemantics(camera, position, selected, targets, ::tap)
        } else if (onTapSquare != null) {
            SquareSemantics(camera, position, null, emptySet()) { sq -> currentOnTapSquare?.invoke(sq) }
        }
        callout?.let { c ->
            val anchor = camera.project(centre(c.square).x.toDouble(), ChessSet.TOP + CALLOUT_HEIGHT, centre(c.square).y.toDouble())
            if (anchor != null) {
                val gap = with(density) { 6.dp.toPx() }
                CalloutChip(
                    c,
                    Modifier.zIndex(7f).layout { measurable, cons ->
                        val p = measurable.measure(cons.copy(minWidth = 0, minHeight = 0))
                        val left = (anchor.first - p.width / 2f).roundToInt().coerceIn(0, (cons.maxWidth - p.width).coerceAtLeast(0))
                        val top = (anchor.second - gap - p.height).roundToInt().coerceAtLeast(0)
                        layout(cons.maxWidth, cons.maxHeight) { p.place(left, top) }
                    },
                )
            }
        }
        promotion?.let { (from, to) ->
            PromotionPicker(
                camera = camera,
                square = to,
                side = position.sideToMove,
                onPick = { type ->
                    promotion = null
                    val move = Move(from, to, type)
                    hand?.let { held -> hand = held.copy(move = move) }
                    carried = move
                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    sounded = move
                    sounds.play(BoardSounds.soundOf(position, move))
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
internal data class Hand(
    val from: Int,
    val piece: Piece,
    val move: Move? = null,
    val to: Int? = null,
    val ghost: Boolean = false,
    /** The position the move was made in (for its sound). */
    val before: Position? = null,
)

/** Everything a frame depends on besides the animation clocks. */
@Immutable
internal data class Inputs(
    val position: Position,
    val theme: BoardTheme,
    val marks: List<SquareMark>,
    val ghost: GhostMove?,
    val lastMove: Move?,
    val selected: Int?,
    val targets: Set<Int>,
    val checkSquare: Int?,
    val slides: Map<Int, Int>,
    val taken: Pair<Int, Piece>?,
    val playedMove: Move?,
    val carried: Move?,
    val hand: Hand?,
    val showLegalMoves: Boolean,
    val legal: List<Move>,
    val dragging: Boolean,
    val pieceSet: PieceSet = PieceSet.CLASSIC,
)

/** Builds the scene for one instant. Pure: the same inputs and clocks always give the same frame. */
internal fun frameOf(
    s: Inputs,
    camera: StageCamera,
    slide: Float,
    settle: Float,
    handAt: Offset,
    raise: Float,
    grow: Float,
    arc: Float,
    arcHeight: Float,
): StageFrame {
    val position = s.position
    val h = s.hand
    val handApplied = h?.move != null && h.move == s.lastMove
    val staticGhost = s.ghost?.takeIf { g -> h?.move?.let { it.from == g.from && it.to == g.to } != true }
    val pieces = ArrayList<PieceDraw>(34)
    fun centre(sq: Int) = ChessSet.squareCentre(Squares.file(sq), Squares.rank(sq))
    for (sq in 0 until 64) {
        val piece = position.pieceAt(sq) ?: continue
        if (staticGhost?.from == sq) continue
        if (h != null) {
            val to = h.to
            if (handApplied && sq == to) continue
            if (!handApplied) {
                if (sq == h.from) continue
                if (!h.ghost && to != null && sq == to) continue
            }
        }
        var (x, z) = centre(sq)
        var y = ChessSet.TOP
        var squash = 1f
        val origin = s.slides[sq]
        if (origin != null && slide < 1f) {
            val (ox, oz) = centre(origin)
            x = ox + (x - ox) * slide
            z = oz + (z - oz) * slide
            y += sin(PI.toFloat() * slide) * hopHeight(piece.type)
        } else if (origin != null && settle < 1f && sq == s.playedMove?.to) {
            squash = 0.93f + 0.07f * settle
        }
        pieces += PieceDraw(piece.type, piece.side, x, y, z, squash = squash)
    }
    s.taken?.takeIf { slide < 1f }?.let { (sq, piece) ->
        val (x, z) = centre(sq)
        val k = if (slide > 0.6f) (1f - (slide - 0.6f) / 0.4f).coerceAtLeast(0.01f) else 1f
        pieces += PieceDraw(piece.type, piece.side, x, ChessSet.TOP - (1f - k) * 0.3f, z, scale = k)
    }
    staticGhost?.let { g ->
        val piece = position.pieceAt(g.from) ?: return@let
        val (x, z) = centre(g.to)
        pieces += PieceDraw(piece.type, piece.side, x, ChessSet.TOP + HOVER, z)
    }
    if (h != null) {
        val shown = (if (handApplied) h.to?.let(position::pieceAt) else null) ?: h.piece
        val y = ChessSet.TOP + raise + sin(PI.toFloat() * arc) * arcHeight
        pieces += PieceDraw(shown.type, shown.side, handAt.x, y, handAt.y, scale = grow)
    }

    val marks = ArrayList<MarkDraw>()
    fun square(sq: Int, color: Color, fill: Float, line: Float = fill, width: Float = 0f) {
        val (x, z) = centre(sq)
        marks += MarkDraw(x, z, argb(color, fill), MarkShape.Square, line = line, width = width)
    }
    s.lastMove?.let { m -> square(m.from, CmColors.Primary, 0.30f); square(m.to, CmColors.Primary, 0.30f) }
    s.checkSquare?.let { sq ->
        val (x, z) = centre(sq)
        marks += MarkDraw(x, z, argb(CmColors.Warn, 0.9f), MarkShape.Glow, size = 1.4f, radius = 1f)
    }
    (s.selected ?: h?.takeIf { !it.ghost && it.move == null }?.from)?.let { square(it, CmColors.Primary, 0.42f) }
    staticGhost?.let { square(it.from, CmColors.Primary, 0.22f) }
    for (m in s.marks) {
        val (x, z) = centre(m.square)
        val c = m.kind.color()
        marks += when (m.kind) {
            MarkKind.Target -> MarkDraw(x, z, argb(c, 0.55f), MarkShape.Disc, radius = 0.32f)
            else -> MarkDraw(x, z, argb(c, 0.28f), MarkShape.Square, line = 0.9f, width = 0.1f)
        }
    }
    // The held move hovers over a warm glow on its square (prototype `hoverOver`).
    val hovering = h?.takeIf { it.ghost }?.to ?: staticGhost?.to
    hovering?.let { sq ->
        val (x, z) = centre(sq)
        marks += MarkDraw(x, z, argb(CmColors.Warn, 0.75f), MarkShape.Glow, size = 1.3f, radius = 1f)
    }
    if (s.dragging && h != null) {
        StageCamera.squareAtPoint(handAt.x.toDouble(), handAt.y.toDouble())?.takeIf { it in s.targets }?.let { square(it, CmColors.Primary, 0.18f, 0.85f, 0.08f) }
    }
    if (s.showLegalMoves) {
        val ink = Color(0xFF0B0C10)
        for (sq in s.targets) {
            val (x, z) = centre(sq)
            val capture = position.pieceAt(sq) != null || s.legal.any { it.to == sq && position.isEnPassant(it) }
            marks += if (capture) {
                MarkDraw(x, z, argb(ink, 0f), MarkShape.Ring, line = 0.42f, radius = 0.94f, width = 0.16f)
            } else {
                MarkDraw(x, z, argb(ink, 0.38f), MarkShape.Disc, radius = 0.3f)
            }
        }
    }
    return StageFrame(camera, pieces, marks, s.theme.light3d.toInt(), s.theme.dark3d.toInt(), s.pieceSet)
}

private fun argb(c: Color, alpha: Float): Long = (c.toArgb().toLong() and 0xFFFFFFL) or ((alpha.coerceIn(0f, 1f) * 255).roundToInt().toLong() shl 24)

internal fun hopHeight(type: PieceType): Float = if (type == PieceType.KNIGHT) 1.1f else 0.45f

private fun DrawScope.drawArrow(a: BoardArrow, camera: StageCamera) {
    val start = camera.projectSquare(a.from)?.let { Offset(it.first, it.second) } ?: return
    val end = camera.projectSquare(a.to)?.let { Offset(it.first, it.second) } ?: return
    val s = (camera.cellPx(a.from) + camera.cellPx(a.to)) / 2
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

/** File letters and rank numbers on the frame, nearest edge and left edge as the player sees it (prototype `coordTex`). */
@Composable
private fun Coordinates(camera: StageCamera, orientation: Side) {
    val white = orientation == Side.WHITE
    val size = (camera.cellPx(Squares.parse("d1")) * 0.2f).let { with(LocalDensity.current) { it.toDp().value } }.coerceIn(8f, 12f)
    val style = CmType.Label.copy(fontSize = size.sp, fontWeight = FontWeight.SemiBold, color = Color(0xE6D6B26C))
    val near = if (white) 4.33 else -4.33
    for (i in 0 until 8) {
        val (fx, _) = ChessSet.squareCentre(i, 0)
        Label(('a' + i).toString(), camera.project(fx.toDouble(), ChessSet.TOP.toDouble(), near), style)
        val (_, rz) = ChessSet.squareCentre(0, i)
        Label(('1' + i).toString(), camera.project(-near, ChessSet.TOP.toDouble(), rz.toDouble()), style)
    }
}

@Composable
private fun Label(text: String, at: Pair<Float, Float>?, style: androidx.compose.ui.text.TextStyle) {
    at ?: return
    Text(
        text,
        style = style,
        modifier = Modifier.layout { m, c ->
            val p = m.measure(c.copy(minWidth = 0, minHeight = 0))
            layout(c.maxWidth, c.maxHeight) { p.place((at.first - p.width / 2f).roundToInt(), (at.second - p.height / 2f).roundToInt()) }
        },
    )
}

/** One accessibility node per square, centred where the square appears. */
@Composable
private fun SquareSemantics(camera: StageCamera, position: Position, selected: Int?, targets: Set<Int>, onTap: (Int) -> Unit) {
    val density = LocalDensity.current
    for (sq in 0 until 64) {
        val (x, y) = camera.projectSquare(sq) ?: continue
        val cell = with(density) { (camera.cellPx(sq) * 0.8f).toDp() }
        val piece = position.pieceAt(sq)
        val label = buildString {
            append(Squares.name(sq))
            if (piece != null) append(", ").append(if (piece.side == Side.WHITE) "white " else "black ").append(piece.type.name.lowercase())
            if (sq in targets) append(", legal move")
        }
        val half = with(density) { cell.toPx() / 2 }
        Box(
            Modifier
                .layout { m, c ->
                    val p = m.measure(c.copy(minWidth = 0, minHeight = 0))
                    layout(c.maxWidth, c.maxHeight) { p.place(IntOffset((x - half).roundToInt(), (y - half).roundToInt())) }
                }
                .size(cell)
                .semantics {
                    contentDescription = label
                    this.selected = selected == sq
                    onClick(label = null) { onTap(sq); true }
                },
        )
    }
}

/** Choose the promotion piece: four choices in a row above the square. */
@Composable
private fun PromotionPicker(camera: StageCamera, square: Int, side: Side, onPick: (PieceType) -> Unit, onDismiss: () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .zIndex(5f)
            .background(Color(0x99050608))
            .pointerInput(Unit) { detectTapGestures { onDismiss() } },
    )
    val at = camera.project(
        ChessSet.squareCentre(Squares.file(square), Squares.rank(square)).first.toDouble(),
        ChessSet.TOP + 1.3,
        ChessSet.squareCentre(Squares.file(square), Squares.rank(square)).second.toDouble(),
    ) ?: return
    Row(
        Modifier
            .zIndex(6f)
            .layout { m, c ->
                val p = m.measure(c.copy(minWidth = 0, minHeight = 0))
                val left = (at.first - p.width / 2f).roundToInt().coerceIn(0, (c.maxWidth - p.width).coerceAtLeast(0))
                val top = (at.second - p.height).roundToInt().coerceIn(0, (c.maxHeight - p.height).coerceAtLeast(0))
                layout(c.maxWidth, c.maxHeight) { p.place(left, top) }
            }
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xE60F1116))
            .border(1.dp, CmColors.Primary.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
            .padding(6.dp),
    ) {
        Move.PROMOTION_TYPES.forEach { type ->
            val fen = if (side == Side.WHITE) type.letter.uppercaseChar() else type.letter
            Box(
                Modifier
                    .size(52.dp)
                    .padding(3.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFF1E6CF))
                    .semantics { contentDescription = "Promote to ${type.name.lowercase()}" }
                    .pointerInput(type) { detectTapGestures { onPick(type) } },
            ) {
                Image(painterResource(CmImages.piece(pieceKey(side, fen))), contentDescription = null, modifier = Modifier.fillMaxSize())
            }
        }
    }
}

private val EaseInOutCubic = CubicBezierEasing(0.65f, 0f, 0.35f, 1f)
/** UI_REFERENCE §4: 3D piece moves take 520 ms, ease-in-out cubic. */
internal const val HOP_MS = 640
private const val TAP_MOVE_MS = 520
private const val DROP_MS = 180
private const val RETURN_MS = 300
private const val SETTLE_MS = 200
private const val SETTLE_SQUASH_MS = 260
private const val PICK_MS = 140
private const val HOVER_MS = 420
private const val UNCLAIMED_MS = 900L
/** Radians of tilt for two fingers dragged the board's full height, and of turn for its full width. */
private const val TILT_PER_HEIGHT = 1.4f
private const val TURN_PER_WIDTH = 3.1f
/** Heights above the board, in squares. */
private const val PICK = 0.12f
private const val DRAG_LIFT = 0.55f
internal const val HOVER = 0.75f
private const val CALLOUT_HEIGHT = 1.25

/** Back to the standard view, shown only once the player has turned, tilted or zoomed the board. */
@Composable
private fun ResetView(modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .clip(RoundedCornerShape(999.dp))
            .background(CmColors.Surface)
            .border(1.dp, CmColors.Line, RoundedCornerShape(999.dp))
            .clickable(role = Role.Button, onClickLabel = "Reset the board view", onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
    ) { Text("Reset view", style = CmType.Small.copy(color = CmColors.Text)) }
}
