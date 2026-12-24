package app.chessmind.feature.review

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import app.chessmind.board.MarkKind
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.chessmind.board.Board2D
import app.chessmind.board.BoardArrow
import app.chessmind.board.SquareMark
import app.chessmind.board3d.Board3D
import app.chessmind.board3d.FilamentStageFactory
import app.chessmind.chess.Move
import app.chessmind.chess.Position
import app.chessmind.chess.Side
import app.chessmind.chess.review.MomentKind
import app.chessmind.chess.review.Review
import app.chessmind.designsystem.CmColors
import app.chessmind.designsystem.CmIcons
import app.chessmind.designsystem.CmType
import app.chessmind.designsystem.GlassCard
import app.chessmind.designsystem.GlassIconButton
import app.chessmind.designsystem.PrimaryButton
import app.chessmind.designsystem.LineButton
import app.chessmind.designsystem.PageBackground
import app.chessmind.model.BoardStyle
import app.chessmind.review.ReviewStatus
import app.chessmind.data.branchPoint
import app.chessmind.data.canBranchAt
import kotlin.math.max
import kotlin.math.tanh
import kotlinx.coroutines.delay
import app.chessmind.chess.review.MoveQuality
import app.chessmind.designsystem.CoachMood
import app.chessmind.designsystem.CoachFigure
import app.chessmind.designsystem.TextAction

@Composable
fun ReviewScreen(
    onBack: () -> Unit,
    /** Opens a saved version to play: opponent id, game id. */
    onPlayFrom: (String, String) -> Unit = { _, _ -> },
    viewModel: ReviewViewModel = hiltViewModel(),
) {
    val s by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(s.branched?.id) {
        s.branched?.let {
            viewModel.branchOpened()
            onPlayFrom(it.opponentId, it.id)
        }
    }
    ReviewContent(
        s = s,
        onBack = onBack,
        onSelect = viewModel::select,
        onNext = viewModel::next,
        onShowBetter = viewModel::showBetter,
        onExplain = viewModel::explainMore,
        onSave = viewModel::save,
        onRetry = viewModel::retry,
        onConcept = viewModel::openConcept,
        onView = viewModel::toggleBoardStyle,
        onSay = viewModel::say,
        onMessageShown = viewModel::messageShown,
        onBrowse = viewModel::browse,
        onStep = viewModel::step,
        onExitBrowse = viewModel::exitBrowse,
        more = ReviewMore(
            onJump = viewModel::jump,
            onFirst = viewModel::first,
            onLast = viewModel::last,
            onKey = viewModel::key,
            onAutoplay = viewModel::toggleAutoplay,
            onSpeed = viewModel::cycleSpeed,
            onLine = viewModel::showLine,
            onLineStep = viewModel::lineStep,
            onCloseLine = viewModel::closeLine,
            onStartRetry = viewModel::startRetry,
            onHint = viewModel::hint,
            onTryMove = viewModel::tryMove,
            onRetryAgain = viewModel::retryAgain,
            onCloseRetry = viewModel::closeRetry,
            onReport = viewModel::openReport,
            onCloseReport = viewModel::closeReport,
            onGameTake = viewModel::gameTake,
            onDeepen = viewModel::deepen,
            onPlayFrom = viewModel::playFrom,
        ),
    )
}

/** The review's navigation, lines, retry and report actions (spec §§D, 6, 7, 8). */
class ReviewMore(
    val onJump: (Int) -> Unit = {},
    val onFirst: () -> Unit = {},
    val onLast: () -> Unit = {},
    val onKey: (Boolean) -> Unit = {},
    val onAutoplay: () -> Unit = {},
    val onSpeed: () -> Unit = {},
    val onLine: (Int) -> Unit = {},
    val onLineStep: (Int) -> Unit = {},
    val onCloseLine: () -> Unit = {},
    val onStartRetry: () -> Unit = {},
    val onHint: () -> Unit = {},
    val onTryMove: (Move) -> Unit = {},
    val onRetryAgain: () -> Unit = {},
    val onCloseRetry: () -> Unit = {},
    val onReport: () -> Unit = {},
    val onCloseReport: () -> Unit = {},
    val onGameTake: () -> Unit = {},
    val onDeepen: () -> Unit = {},
    val onPlayFrom: (Int) -> Unit = {},
)

/** The game review (prototype `#review`): title, the advantage ribbon with its moments, the board and the moment card. */
@Composable
fun ReviewContent(
    s: ReviewUiState,
    onBack: () -> Unit,
    onSelect: (Int) -> Unit,
    onNext: () -> Unit,
    onShowBetter: (Boolean) -> Unit,
    onExplain: () -> Unit,
    onSave: () -> Unit,
    onRetry: () -> Unit,
    onConcept: (Concept?) -> Unit,
    onView: () -> Unit,
    onSay: (String) -> Unit,
    onMessageShown: () -> Unit,
    onBrowse: (Int) -> Unit = {},
    onStep: (Int) -> Unit = {},
    onExitBrowse: () -> Unit = {},
    more: ReviewMore = ReviewMore(),
) {
    val record = s.record
    val player = record?.side ?: Side.WHITE
    val context = LocalContext.current
    val can3d = remember { FilamentStageFactory.supported(context) }
    BackHandler(enabled = s.concept != null) { onConcept(null) }
    BackHandler(enabled = s.concept == null && s.retry != null, onBack = more.onCloseRetry)
    BackHandler(enabled = s.concept == null && s.retry == null && s.line != null, onBack = more.onCloseLine)
    BackHandler(enabled = s.concept == null && s.retry == null && s.line == null && s.browse != null && s.moments.isNotEmpty(), onBack = onExitBrowse)

    PageBackground {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 10.dp)) {
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                GlassIconButton(CmIcons.Back, "Back", onBack)
                Text("Replay", style = CmType.Strong, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                if (s.review != null) {
                    GlassIconButton(CmIcons.Report, "Game report", more.onReport)
                    Spacer(Modifier.size(8.dp))
                }
                GlassIconButton(
                    CmIcons.Layers,
                    if (s.prefs.boardStyle == BoardStyle.THREE_D) "Switch to the 2D board" else "Switch to the 3D board",
                    { if (can3d) onView() else onSay("The 3D stage can’t run on this device, so you’re on the 2D board.") },
                )
            }

            if (s.missing && record == null) {
                Spacer(Modifier.height(40.dp))
                Text("This game isn’t on your phone any more.", style = CmType.display(30), modifier = Modifier.padding(horizontal = 12.dp))
                return@Column
            }

            // Going through the moves, the room is better spent on the board and the coach than on the result again.
            if (s.browse == null) {
                Column(Modifier.padding(horizontal = 12.dp).padding(top = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            record?.let { ReviewCopy.title(it.result, player, s.opponent.firstName) } ?: "",
                            style = CmType.display(40),
                            modifier = Modifier.weight(1f),
                        )
                        val accuracy = s.review?.accuracy(player)
                        if (s.notes.isNotEmpty() && s.browse == null) {
                            EveryMovePill(accuracy) { onStep(if (s.current != null) 0 else 1) }
                        }
                    }
                    Text(
                        record?.let { ReviewCopy.subtitle(it.moves.size, it.coached, s.review) } ?: "",
                        style = CmType.Lead.copy(fontSize = 13.5.sp),
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Ribbon(
                review = s.review,
                player = player,
                opponentFirstName = s.opponent.firstName,
                selected = s.moment,
                onSelect = onSelect,
                browse = s.browse,
                onScrub = more.onJump,
                modifier = Modifier.padding(horizontal = 6.dp),
            )

            Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                ReviewBoard(s, player, in3d = can3d && s.prefs.boardStyle == BoardStyle.THREE_D, onTryMove = more.onTryMove)
            }

            val note = s.note
            val game = s.game
            val moveCopy = if (note != null && game != null && s.review != null) {
                remember(note, game, s.review) { ReviewCopy.moveCopy(note, game.positionAt(note.ply), s.review!!.evals, player, s.opponent.firstName, s.review) }
            } else {
                null
            }
            val copy = s.copy.takeIf { moveCopy == null }
            val status = s.status
            if (moveCopy != null && game != null && s.retry == null) {
                if (s.line == null) {
                    NotationStrip(s, game, onJump = more.onJump, modifier = Modifier.padding(horizontal = 4.dp))
                    Spacer(Modifier.height(6.dp))
                }
                Transport(s, onStep = onStep, more = more, modifier = Modifier.padding(horizontal = 10.dp))
                Spacer(Modifier.height(10.dp))
            } else if (copy != null) {
                MomentSwitch(
                    played = copy.playedLabel,
                    better = copy.betterLabel,
                    showingBetter = s.showingBetter,
                    onShowBetter = onShowBetter,
                    modifier = Modifier.padding(horizontal = 10.dp),
                )
                Spacer(Modifier.height(10.dp))
            }
            GlassCard(Modifier.fillMaxWidth().heightIn(min = 150.dp), radius = 26.dp, padding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 14.dp)) {
                when {
                    s.retry != null && game != null && note != null -> RetryCard(s, s.retry, note, game, more)
                    s.line != null && game != null -> LineCard(s, s.line, game, more)
                    moveCopy != null -> MoveCard(s, moveCopy, player, onSave, onStep, onExitBrowse, more)
                    copy != null -> MomentCard(s, copy, onExplain, onSave, onNext, onConcept)
                    status is ReviewStatus.Failed -> {
                        Kicker("Review", CmColors.Warn, null)
                        Text(status.message, style = BodyText)
                        Spacer(Modifier.weight(1f, fill = false))
                        Row { PrimaryButton("Try again", onRetry, Modifier.weight(1f)) }
                    }
                    status is ReviewStatus.Ready -> {
                        Kicker("Review", CmColors.Primary, null)
                        Text(
                            "No single moment decided this game. Go through it move by move to see how each one rated.",
                            style = BodyText,
                        )
                        if (s.notes.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            Row { PrimaryButton("Go through every move", { onBrowse(0) }, Modifier.weight(1f)) }
                        }
                    }
                    else -> {
                        val a = status as? ReviewStatus.Analysing
                        Kicker("Analysing on your phone", CmColors.Good, null)
                        Text(
                            buildAnnotatedString {
                                append("Finding the moments that decided the game… ")
                                if (a != null && a.total > 0) withStyle(SpanStyle(fontFamily = CmType.Number.fontFamily)) { append("${a.done}/${a.total} positions") }
                            },
                            style = BodyText,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        ReviewToast(s.message, onMessageShown, Modifier.align(Alignment.TopCenter).padding(top = 90.dp))
    }

    s.concept?.let { ConceptSheet(it) { onConcept(null) } }
    val review = s.review
    val game = s.game
    if (s.reportOpen && review != null && record != null && game != null) {
        ReportSheet(s, review, record, game, more)
    }
}

internal val BodyText get() = CmType.Body.copy(fontSize = 14.5.sp, lineHeight = 21.5.sp)

// ---- the advantage ribbon ---------------------------------------------------------------------------------------------

private val RibbonHeight = 100.dp
private val SlimRibbonHeight = 48.dp
private const val AXIS = 0.54f
private const val PAWN_PX = 8f

/** Player-side advantage in "pawns", squashed so a won position doesn't flatten the rest of the game. */
private fun advantage(whiteCp: Int, player: Side): Float {
    val cp = if (player == Side.WHITE) whiteCp else -whiteCp
    return (5.5 * tanh(cp / 450.0)).toFloat()
}

private fun toneColor(kind: MomentKind) = when (kind) {
    MomentKind.GOOD_MOVE, MomentKind.GOOD_HABIT -> CmColors.Good
    MomentKind.MISSED_CHANCE -> CmColors.Primary
    MomentKind.TURNING_POINT -> CmColors.Warn
}

/** The prototype's `.rib`: the advantage line (gold above, coral below), with numbered pins on the moments. */
@Composable
private fun Ribbon(
    review: Review?,
    player: Side,
    opponentFirstName: String,
    selected: Int,
    onSelect: (Int) -> Unit,
    browse: Int? = null,
    onScrub: (Int) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    // The line draws in once, left to right, when the review arrives.
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(review != null) {
        if (review != null) reveal.animateTo(1f, tween(1_200, easing = FastOutSlowInEasing))
    }
    // Move by move, the graph is a slim scrubber so the board gets the room.
    BoxWithConstraints(modifier.fillMaxWidth().height(if (browse != null) SlimRibbonHeight else RibbonHeight)) {
        val widthPx = constraints.maxWidth.toFloat()
        val evals = review?.evals.orEmpty()
        val last = max(1, evals.size - 1)
        val dp = androidx.compose.ui.platform.LocalDensity.current
        // Tap or drag along the ribbon to go through the game move by move (the scrub line marks where you are).
        fun plyAt(x: Float): Int {
            val inset = with(dp) { 4.dp.toPx() }
            val f = ((x - inset) / (widthPx - inset * 2)).coerceIn(0f, 1f)
            return (kotlin.math.round(f * last).toInt() - 1).coerceAtLeast(0)
        }
        val scrub = Modifier
            .pointerInput(last, review != null) {
                if (review != null) detectTapGestures { o -> onScrub(plyAt(o.x)) }
            }
            .pointerInput(last, review != null) {
                if (review != null) {
                    detectHorizontalDragGestures(
                        onDragStart = { o -> onScrub(plyAt(o.x)) },
                        onHorizontalDrag = { change, _ -> onScrub(plyAt(change.position.x)) },
                    )
                }
            }
            .semantics { contentDescription = "Advantage through the game. Tap or drag to go through the moves." }
        Canvas(Modifier.fillMaxSize().then(scrub)) {
            val w = size.width
            val h = size.height
            val cy = h * AXIS
            val unit = PAWN_PX * (h / RibbonHeight.toPx()) * density
            fun x(i: Int) = i.toFloat() / last * (w - 8.dp.toPx()) + 4.dp.toPx()
            fun y(v: Float) = (cy - v * unit).coerceIn(2f, h - 2f)
            drawLine(
                CmColors.wash(0.12f), Offset(0f, cy), Offset(w, cy), 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 4.dp.toPx())),
            )
            if (evals.size < 2) return@Canvas
            val line = Path()
            evals.forEachIndexed { i, cp ->
                val px = x(i)
                val py = y(advantage(cp, player))
                if (i == 0) line.moveTo(px, py) else line.lineTo(px, py)
            }
            val area = Path().apply {
                addPath(line)
                lineTo(x(evals.size - 1), cy)
                lineTo(x(0), cy)
                close()
            }
            clipRect(right = w * reveal.value) {
                drawPath(
                    area,
                    Brush.verticalGradient(
                        0f to CmColors.Primary.copy(alpha = 0.45f), AXIS to CmColors.Primary.copy(alpha = 0f),
                        AXIS to CmColors.Warn.copy(alpha = 0f), 1f to CmColors.Warn.copy(alpha = 0.45f),
                    ),
                )
                val stroke = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                val glow = Stroke(5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                clipRect(bottom = cy) {
                    drawPath(line, CmColors.Primary.copy(alpha = 0.22f), style = glow)
                    drawPath(line, CmColors.Text, style = stroke)
                }
                clipRect(top = cy) {
                    drawPath(line, CmColors.Warn.copy(alpha = 0.22f), style = glow)
                    drawPath(line, CmColors.Warn, style = stroke)
                }
            }
            val scrubPly = browse ?: review?.moments?.getOrNull(selected)?.ply
            scrubPly?.let { p ->
                val sx = x((p + 1).coerceAtMost(evals.size - 1))
                drawLine(CmColors.wash(0.5f * reveal.value), Offset(sx, 0f), Offset(sx, h), 1.dp.toPx())
            }
            // In the move-by-move view, the key moments (both sides) are dots on the line, coloured by importance.
            if (browse != null) {
                review?.keyMoments?.forEach { k ->
                    val c = importanceColor(k.importance)
                    val p = Offset(x(k.ply + 1), y(advantage(evals[(k.ply + 1).coerceAtMost(evals.size - 1)], player)))
                    if (k.importance == app.chessmind.chess.review.Importance.INFO) {
                        drawCircle(c, 2.5.dp.toPx(), p)
                    } else {
                        drawCircle(c.copy(alpha = 0.3f), 6.dp.toPx(), p)
                        drawCircle(c, 3.dp.toPx(), p)
                    }
                }
                val p = Offset(x(browse + 1), y(advantage(evals[(browse + 1).coerceAtMost(evals.size - 1)], player)))
                drawCircle(CmColors.Text, 4.dp.toPx(), p)
            }
        }
        if (browse == null) {
            Text("You better", style = AxisLabel, modifier = Modifier.offset(y = 24.dp))
            Text("$opponentFirstName better", style = AxisLabel, modifier = Modifier.align(Alignment.BottomStart).padding(bottom = 2.dp))
        }

        if (browse == null) review?.moments?.forEachIndexed { i, m ->
            val ply = (m.ply + 1).coerceAtMost(evals.size - 1)
            val xPx = ply.toFloat() / last * (widthPx - with(dp) { 8.dp.toPx() }) + with(dp) { 4.dp.toPx() }
            val yDp = RibbonHeight * AXIS - (advantage(evals.getOrElse(ply) { 0 }, player) * PAWN_PX).dp
            val top = max(0f, (yDp - 40.dp).value).dp
            Pin(
                number = i + 1,
                color = toneColor(m.kind),
                on = i == selected,
                visible = reveal.value >= xPx / widthPx,
                label = "Moment ${i + 1}, move ${ReviewCopy.moveNumber(m.ply)}",
                onClick = { onSelect(i) },
                modifier = Modifier.offset(x = with(dp) { xPx.toDp() } - 14.dp, y = top),
            )
        }
    }
}

private val AxisLabel get() = CmType.Small.copy(fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = CmColors.Dim)

@Composable
private fun Pin(number: Int, color: Color, on: Boolean, visible: Boolean, label: String, onClick: () -> Unit, modifier: Modifier) {
    val scale by animateFloatAsState(if (on) 1.2f else 1f, tween(250), label = "pin")
    val alpha by animateFloatAsState(if (visible) 1f else 0f, tween(400), label = "pinIn")
    Box(
        modifier
            .size(28.dp)
            .scale(scale)
            .zIndex(if (on) 2f else 1f)
            .then(if (on) Modifier.border(2.dp, color.copy(alpha = alpha), CircleShape).padding(3.dp) else Modifier)
            .clip(CircleShape)
            .background(color.copy(alpha = alpha))
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label; selected = on },
        contentAlignment = Alignment.Center,
    ) {
        Text("$number", style = CmType.Number.copy(fontSize = if (on) 10.sp else 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0B0B0B).copy(alpha = alpha)))
    }
}

// ---- the board ---------------------------------------------------------------------------------------------------------

/**
 * Plays the moment on the board as the prototype does: the position before the move, a beam for the move (350 ms),
 * the piece moving (650 ms later), then the arrows and marks that explain it.
 */
@Composable
private fun ReviewBoard(s: ReviewUiState, player: Side, in3d: Boolean, onTryMove: (Move) -> Unit = {}) {
    val note = s.note
    val game = s.game
    val retry = s.retry
    if (retry != null && game != null && note != null) {
        // Retry: the position before the player's move, theirs to move; hints mark the piece, then the square.
        val before = game.positionAt(retry.ply)
        val best = note.lines.firstOrNull()?.move
        val tried = retry.tried
        if (tried == null) {
            val marks = if (best != null && retry.hints >= 1) listOf(SquareMark(best.from, MarkKind.Support)) else emptyList()
            val arrows = if (best != null && retry.hints >= 2) listOf(BoardArrow(best.from, best.to, MarkKind.Support)) else emptyList()
            BoardView(before, if (retry.ply > 0) game.moves[retry.ply - 1] else null, arrows, marks, s, player, in3d, movable = player, onMove = onTryMove)
        } else {
            val good = retry.verdict == RetryVerdict.FOUND || retry.verdict == RetryVerdict.ALSO_GOOD
            val arrows = retry.refutation?.let { listOf(BoardArrow(it.from, it.to, MarkKind.Threat)) }.orEmpty()
            val marks = listOf(SquareMark(tried.to, if (good) MarkKind.Support else if (retry.verdict == null) MarkKind.Selected else MarkKind.Threat))
            BoardView(before.play(tried), tried, arrows, marks, s, player, in3d)
        }
        return
    }
    val line = s.line
    val linePosition = s.linePosition()
    if (line != null && linePosition != null) {
        // A line from the engine, played on top of the game position; the main line is untouched.
        val last = line.moves.getOrNull(line.shown - 1)
        val next = line.moves.getOrNull(line.shown)
        val arrows = next?.let { listOf(BoardArrow(it.from, it.to, MarkKind.Support)) }.orEmpty()
        BoardView(linePosition, last, arrows, emptyList(), s, player, in3d)
        return
    }
    if (note != null && game != null) {
        // Move by move: the position after the move, the engine's choice as an emerald beam when it differed.
        // Stepping forward one move slides the piece; jumps cut straight to the position.
        val arrows = note.best?.let { listOf(BoardArrow(it.from, it.to, MarkKind.Support)) }.orEmpty()
        val marks = if (note.quality >= app.chessmind.chess.review.MoveQuality.MISTAKE) listOf(SquareMark(note.played.to, MarkKind.Threat)) else emptyList()
        BoardView(game.positionAt(note.ply + 1), note.played, arrows, marks, s, player, in3d)
        return
    }
    val moment = s.current
    val scene = remember(moment, s.showingBetter) { moment?.let { ReviewCopy.scene(it, s.showingBetter) } }
    val start = scene?.position ?: s.record?.let { r -> runCatching { r.toGame().position }.getOrNull() } ?: Position.START
    var position by remember(scene) { mutableStateOf(start) }
    var lastMove by remember(scene) { mutableStateOf<Move?>(null) }
    var arrows by remember(scene) { mutableStateOf(emptyList<BoardArrow>()) }
    var marks by remember(scene) { mutableStateOf(emptyList<SquareMark>()) }
    LaunchedEffect(scene) {
        val sc = scene ?: return@LaunchedEffect
        delay(350)
        arrows = listOf(BoardArrow(sc.move.from, sc.move.to, sc.beam))
        delay(650)
        arrows = emptyList()
        position = sc.position.play(sc.move)
        lastMove = sc.move
        delay(380)
        arrows = sc.arrows
        marks = sc.marks
    }
    BoardView(position, lastMove, arrows, marks, s, player, in3d)
}

@Composable
private fun BoardView(
    position: Position,
    lastMove: Move?,
    arrows: List<BoardArrow>,
    marks: List<SquareMark>,
    s: ReviewUiState,
    player: Side,
    in3d: Boolean,
    movable: Side? = null,
    onMove: ((Move) -> Unit)? = null,
) {
    val prefs = s.prefs
    if (in3d) {
        Board3D(
            position = position,
            theme = prefs.boardTheme,
            orientation = player,
            marks = marks,
            arrows = arrows,
            showCoordinates = prefs.showCoordinates,
            lastMove = lastMove,
            movableSide = movable,
            onMove = onMove,
            modifier = Modifier.fillMaxSize(),
        )
    } else {
        Board2D(
            position = position,
            theme = prefs.boardTheme,
            orientation = player,
            marks = marks,
            arrows = arrows,
            showCoordinates = prefs.showCoordinates,
            lastMove = lastMove,
            movableSide = movable,
            onMove = onMove,
            modifier = Modifier.widthIn(max = 560.dp),
        )
    }
}

// ---- played / better switch and the moment card ------------------------------------------------------------------------

@Composable
private fun MomentSwitch(played: String, better: String?, showingBetter: Boolean, onShowBetter: (Boolean) -> Unit, modifier: Modifier) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier.fillMaxWidth().height(44.dp).clip(shape).background(CmColors.Surface).border(1.dp, CmColors.Line, shape).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        SwitchOption(played, on = !showingBetter, better = false, enabled = true, Modifier.weight(1f)) { onShowBetter(false) }
        SwitchOption(better ?: "Engine agrees", on = showingBetter, better = true, enabled = better != null, Modifier.weight(1f)) { onShowBetter(true) }
    }
}

@Composable
private fun SwitchOption(text: String, on: Boolean, better: Boolean, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val bg by animateColorAsState(
        when {
            !on -> Color.Transparent
            better -> CmColors.Good.copy(alpha = 0.14f)
            else -> CmColors.wash(0.10f)
        },
        label = "seg",
    )
    val fg = when {
        on && better -> CmColors.Good
        on -> CmColors.Text
        else -> CmColors.Muted
    }
    Box(
        modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .clickable(enabled = enabled, role = Role.Tab, onClick = onClick)
            .semantics { selected = on },
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = CmType.Label.copy(fontSize = 13.sp, color = fg.copy(alpha = if (enabled) 1f else 0.45f)), maxLines = 1)
    }
}

@Composable
internal fun Kicker(text: String, color: Color, count: String?) {
    Row(Modifier.fillMaxWidth()) {
        Text(text, style = CmType.Kicker.copy(color = color), modifier = Modifier.weight(1f))
        count?.let { Text(it, style = CmType.Kicker.copy(color = CmColors.Dim)) }
    }
}

@Composable
private fun MomentCard(
    s: ReviewUiState,
    copy: MomentCopy,
    onExplain: () -> Unit,
    onSave: () -> Unit,
    onNext: () -> Unit,
    onConcept: (Concept?) -> Unit,
) {
    val color = when (copy.tone) {
        Tone.Good -> CmColors.Good
        Tone.Chance -> CmColors.Primary
        Tone.Turn -> CmColors.Warn
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Kicker(copy.kicker, color, "${s.moment + 1} of ${s.moments.size}")
        val spans = if (s.showingBetter) copy.better.orEmpty() else copy.played
        val mood = when (copy.tone) {
            Tone.Good -> CoachMood.HAPPY
            Tone.Chance -> CoachMood.THINKING
            Tone.Turn -> CoachMood.CONCERNED
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CoachFigure(mood, speech = copy.kicker, size = 92.dp)
            Column(Modifier.weight(1f).heightIn(max = 150.dp).verticalScroll(rememberScrollState())) {
                Text(spansText(spans, onConcept), style = BodyText)
                androidx.compose.animation.AnimatedVisibility(s.explanation.open, enter = fadeIn(), exit = fadeOut()) {
                    Text(
                        if (s.explanation.loading) "The coach is thinking…" else s.explanation.text.orEmpty(),
                        style = BodyText.copy(color = CmColors.Muted),
                        modifier = Modifier.padding(top = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
            }
        }
        val saved = s.current?.ply in s.savedPlies
        val next = s.moments.getOrNull(s.moment + 1)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            LineButton(if (s.explanation.open) "Less" else "Explain more", onExplain)
            LineButton(if (saved) "Saved" else "Save", { if (!saved) onSave() }, tone = if (saved) CmColors.Muted else CmColors.Good)
            PrimaryButton(
                if (next != null) "Next · move ${ReviewCopy.moveNumber(next.ply)}" else if (s.moments.size > 1) "Back to first" else "Replay",
                onNext,
                Modifier.weight(1f),
            )
        }
    }
}

/** The moment's words, with concept words as emerald chips that open their sheet. */
private fun spansText(spans: List<Span>, onConcept: (Concept?) -> Unit): AnnotatedString = buildAnnotatedString {
    spans.forEach { span ->
        val c = span.concept
        if (c == null) {
            append(span.text)
        } else {
            withLink(
                LinkAnnotation.Clickable(
                    tag = c.name,
                    styles = TextLinkStyles(
                        SpanStyle(color = CmColors.Good, fontWeight = FontWeight.Bold, background = CmColors.Good.copy(alpha = 0.09f)),
                    ),
                    linkInteractionListener = { onConcept(c) },
                ),
            ) { append(" ${span.text} ") }
        }
    }
}


/** The way into the move-by-move analysis, with the player's accuracy. */
@Composable
private fun EveryMovePill(accuracy: Int?, onClick: () -> Unit) {
    val shape = RoundedCornerShape(999.dp)
    Row(
        Modifier
            .heightIn(min = 40.dp)
            .clip(shape)
            .background(CmColors.Surface)
            .border(1.dp, CmColors.Primary.copy(alpha = 0.35f), shape)
            .clickable(role = Role.Button, onClickLabel = "Go through every move", onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("Every move", style = CmType.Label.copy(fontSize = 13.sp, color = CmColors.Text))
        accuracy?.let { Text("$it%", style = CmType.Number.copy(fontSize = 13.sp, color = CmColors.Primary)) }
    }
}

@Composable
private fun MoveCard(
    s: ReviewUiState,
    copy: MoveCopy,
    player: Side,
    onSave: () -> Unit,
    onStep: (Int) -> Unit,
    onExitBrowse: () -> Unit,
    more: ReviewMore,
) {
    val note = s.note ?: return
    val game = s.game ?: return
    val swipe = with(androidx.compose.ui.platform.LocalDensity.current) { 56.dp.toPx() }
    Column(
        // Swipe the card to go through the game.
        Modifier.pointerInput(note.ply) {
            var dx = 0f
            detectHorizontalDragGestures(
                onDragStart = { dx = 0f },
                onDragEnd = { if (dx <= -swipe) onStep(1) else if (dx >= swipe) onStep(-1) },
                onHorizontalDrag = { change, d -> dx += d; change.consume() },
            )
        },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Kicker(copy.kicker, qualityColor(copy.quality), ReviewCopy.indicator(note.ply, s.notes.size, note.mover))
        val mood = when {
            copy.quality.isError -> if (copy.mine) CoachMood.CONCERNED else CoachMood.THINKING
            copy.quality == MoveQuality.GREAT || (copy.mine && copy.quality == MoveQuality.BEST) -> CoachMood.HAPPY
            else -> CoachMood.CALM
        }
        Column(Modifier.heightIn(max = 172.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CoachFigure(mood, speech = copy.text, size = 92.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (copy.tags.isNotEmpty()) {
                        Text(copy.tags.joinToString(" · "), style = CmType.Small.copy(color = qualityColor(copy.quality), fontWeight = FontWeight.Bold))
                    }
                    Text(copy.text, style = BodyText, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                }
            }
            if (s.ready?.hasLines == true) EngineLines(note, game, player, more.onLine)
            copy.takeaway?.let { Text(it, style = BodyText.copy(color = CmColors.Muted)) }
        }
        val saved = note.ply in s.savedPlies
        val canRetry = note.mover == player && note.quality.isError
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (s.moments.isNotEmpty()) LineButton("Moments", onExitBrowse)
            if (canRetry) LineButton("Retry", more.onStartRetry, tone = CmColors.Primary)
            if (s.browseError != null) LineButton(if (saved) "Saved" else "Save", { if (!saved) onSave() }, tone = if (saved) CmColors.Muted else CmColors.Good)
            val atEnd = note.ply >= s.notes.size - 1
            PrimaryButton(if (atEnd) "Report" else "Next", { if (atEnd) more.onReport() else onStep(1) }, Modifier.weight(1f))
        }
        val point = game.branchPoint(note.ply, player)
        if (game.canBranchAt(point, s.record?.isFinished == true)) {
            TextAction(if (point == note.ply) "Play differently from here" else "Play on from here", { more.onPlayFrom(note.ply) }, Modifier.fillMaxWidth())
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConceptSheet(concept: Concept, onClose: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onClose, containerColor = CmColors.Surface) {
        Column(Modifier.padding(horizontal = 22.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(concept.title, style = CmType.display(40))
            Text(concept.body, style = BodyText.copy(color = CmColors.Muted))
            Text("THE HABIT", style = CmType.Kicker.copy(color = CmColors.Good))
            Text(concept.habit, style = BodyText)
            Spacer(Modifier.height(4.dp))
            PrimaryButton("Got it", onClose, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun ReviewToast(message: String?, onShown: () -> Unit, modifier: Modifier) {
    var shown by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(message) {
        if (message != null) {
            shown = message
            delay(2_200)
            shown = null
            onShown()
        }
    }
    AnimatedVisibility(shown != null, modifier.zIndex(12f), enter = fadeIn(), exit = fadeOut()) {
        Text(
            shown.orEmpty(),
            style = CmType.Strong.copy(fontSize = 13.5.sp),
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(CmColors.Raised)
                .border(1.dp, CmColors.Line, RoundedCornerShape(999.dp))
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

