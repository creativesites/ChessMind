package app.chessmind.feature.review

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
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
import app.chessmind.chess.review.MoveQuality
import app.chessmind.chess.review.Review
import app.chessmind.designsystem.CmColors
import app.chessmind.designsystem.CmIcons
import app.chessmind.designsystem.CmType
import app.chessmind.designsystem.GlassCard
import app.chessmind.designsystem.GlassIconButton
import app.chessmind.designsystem.GoldButton
import app.chessmind.designsystem.LineButton
import app.chessmind.designsystem.SpotBackground
import app.chessmind.model.BoardStyle
import app.chessmind.review.LearningReports
import app.chessmind.review.ReviewStatus
import app.chessmind.review.ReviewedGame
import kotlin.math.max
import kotlin.math.tanh
import kotlinx.coroutines.delay

@Composable
fun ReviewScreen(onBack: () -> Unit, viewModel: ReviewViewModel = hiltViewModel()) {
    val s by viewModel.state.collectAsStateWithLifecycle()
    ReviewContent(
        s,
        ReviewActions(
            onBack = onBack,
            onStart = viewModel::start,
            onNext = viewModel::next,
            onPrevious = viewModel::previous,
            onMode = viewModel::mode,
            onToStart = viewModel::toStart,
            onStep = viewModel::step,
            onJump = viewModel::jump,
            onAutoplay = viewModel::toggleAutoplay,
            onSpeed = viewModel::cycleSpeed,
            onShowBetter = viewModel::showBetter,
            onExplain = viewModel::explainMore,
            onSave = viewModel::save,
            onAnalyse = viewModel::retry,
            onConcept = viewModel::openConcept,
            onView = viewModel::toggleBoardStyle,
            onSay = viewModel::say,
            onMessageShown = viewModel::messageShown,
            onLine = viewModel::showLine,
            onLineStep = viewModel::lineStep,
            onCloseLine = viewModel::closeLine,
            onStartRetry = viewModel::startRetry,
            onHint = viewModel::hint,
            onTryMove = viewModel::tryMove,
            onRetryAgain = viewModel::retryAgain,
            onCloseRetry = viewModel::closeRetry,
            onAnswer = viewModel::answer,
            onReport = viewModel::openReport,
            onCloseReport = viewModel::closeReport,
            onGameTake = viewModel::gameTake,
            onDeepen = viewModel::deepen,
        ),
    )
}

/** Everything the review screen can ask for. */
class ReviewActions(
    val onBack: () -> Unit = {},
    val onStart: (ReviewMode) -> Unit = {},
    val onNext: () -> Unit = {},
    val onPrevious: () -> Unit = {},
    val onMode: (ReviewMode) -> Unit = {},
    val onToStart: () -> Unit = {},
    val onStep: (Int) -> Unit = {},
    val onJump: (Int) -> Unit = {},
    val onAutoplay: () -> Unit = {},
    val onSpeed: () -> Unit = {},
    val onShowBetter: (Boolean) -> Unit = {},
    val onExplain: () -> Unit = {},
    val onSave: () -> Unit = {},
    val onAnalyse: () -> Unit = {},
    val onConcept: (Concept?) -> Unit = {},
    val onView: () -> Unit = {},
    val onSay: (String) -> Unit = {},
    val onMessageShown: () -> Unit = {},
    val onLine: (Int) -> Unit = {},
    val onLineStep: (Int) -> Unit = {},
    val onCloseLine: () -> Unit = {},
    val onStartRetry: () -> Unit = {},
    val onHint: () -> Unit = {},
    val onTryMove: (Move) -> Unit = {},
    val onRetryAgain: () -> Unit = {},
    val onCloseRetry: () -> Unit = {},
    val onAnswer: () -> Unit = {},
    val onReport: () -> Unit = {},
    val onCloseReport: () -> Unit = {},
    val onGameTake: () -> Unit = {},
    val onDeepen: () -> Unit = {},
)

/**
 * The game review: a start screen with the story of the game, a guided walk through its key moments (or every move),
 * and an end with one thing to take away.
 */
@Composable
fun ReviewContent(s: ReviewUiState, on: ReviewActions) {
    val record = s.record
    val player = s.player
    val context = LocalContext.current
    val can3d = remember { FilamentStageFactory.supported(context) }
    val walking = s.stage != ReviewStage.START
    BackHandler(enabled = s.concept != null) { on.onConcept(null) }
    BackHandler(enabled = s.concept == null && s.retry != null, onBack = on.onCloseRetry)
    BackHandler(enabled = s.concept == null && s.retry == null && s.line != null, onBack = on.onCloseLine)
    BackHandler(enabled = s.concept == null && s.retry == null && s.line == null && walking, onBack = on.onToStart)

    SpotBackground(spot = CmColors.Gold.copy(alpha = 0.08f)) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 10.dp)) {
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                GlassIconButton(CmIcons.Back, if (walking) "Back to the start of the review" else "Back", if (walking) on.onToStart else on.onBack)
                val note = s.note
                Text(
                    if (s.stage == ReviewStage.WALK && note != null) ReviewCopy.indicator(note.ply, s.notes.size, note.mover) else "Review",
                    style = CmType.Strong, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                if (s.review != null) {
                    GlassIconButton(CmIcons.Report, "Game report", on.onReport)
                    Spacer(Modifier.size(8.dp))
                }
                GlassIconButton(
                    CmIcons.Layers,
                    if (s.prefs.boardStyle == BoardStyle.THREE_D) "Switch to the 2D board" else "Switch to the 3D board",
                    { if (can3d) on.onView() else on.onSay("The 3D stage can’t run on this device, so you’re on the 2D board.") },
                )
            }

            if (s.missing && record == null) {
                Spacer(Modifier.height(40.dp))
                Text("This game isn’t on your phone any more.", style = CmType.display(30), modifier = Modifier.padding(horizontal = 12.dp))
                return@Column
            }

            if (!walking) {
                Column(Modifier.padding(horizontal = 12.dp).padding(top = 10.dp)) {
                    Text(record?.let { ReviewCopy.title(it.result, player, s.opponent.firstName) } ?: "", style = CmType.display(40))
                    Text(
                        record?.let { ReviewCopy.subtitle(it.moves.size, it.coached, s.review) } ?: "",
                        style = CmType.Lead.copy(fontSize = 13.5.sp),
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
            Spacer(Modifier.height(if (walking) 6.dp else 12.dp))
            Ribbon(
                review = s.review,
                player = player,
                opponentFirstName = s.opponent.firstName,
                browse = s.browse,
                onScrub = on.onJump,
                height = if (walking) 64.dp else 100.dp,
                modifier = Modifier.padding(horizontal = 6.dp),
            )

            val note = s.note
            val game = s.game
            val words = remember(note, s.review) { s.moveCopy() }
            Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                ReviewBoard(s, words, player, in3d = can3d && s.prefs.boardStyle == BoardStyle.THREE_D, onTryMove = on.onTryMove)
            }

            val status = s.status
            if (s.stage == ReviewStage.WALK && game != null && s.retry == null) {
                if (s.line == null) {
                    NotationStrip(s, game, onJump = on.onJump, modifier = Modifier.padding(horizontal = 4.dp))
                    Spacer(Modifier.height(4.dp))
                }
                Transport(s, on, Modifier.padding(horizontal = 6.dp))
                Spacer(Modifier.height(8.dp))
            }
            GlassCard(Modifier.fillMaxWidth().heightIn(min = 150.dp), radius = 26.dp, padding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 14.dp)) {
                when {
                    status is ReviewStatus.Failed -> {
                        Kicker("Review", CmColors.Coral, null)
                        Text(status.message, style = BodyText)
                        Spacer(Modifier.height(10.dp))
                        Row { GoldButton("Try again", on.onAnalyse, Modifier.weight(1f)) }
                    }
                    status !is ReviewStatus.Ready -> {
                        val a = status as? ReviewStatus.Analysing
                        Kicker("Analysing on your phone", CmColors.Emerald, null)
                        Text(
                            buildAnnotatedString {
                                append("Finding the moments that decided the game… ")
                                if (a != null && a.total > 0) withStyle(SpanStyle(fontFamily = CmType.Number.fontFamily)) { append("${a.done}/${a.total} positions") }
                            },
                            style = BodyText,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        )
                    }
                    s.stage == ReviewStage.START -> StartCard(s, on)
                    s.stage == ReviewStage.FINISH -> FinishCard(s, on)
                    s.retry != null && game != null && note != null -> RetryCard(s, s.retry, note, game, on)
                    s.line != null && game != null -> LineCard(s, s.line, game, on)
                    words != null -> MoveCard(s, words, on)
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        ReviewToast(s.message, on.onMessageShown, Modifier.align(Alignment.TopCenter).padding(top = 90.dp))
    }

    s.concept?.let { ConceptSheet(it) { on.onConcept(null) } }
    val review = s.review
    val game = s.game
    if (s.reportOpen && review != null && record != null && game != null) {
        ReportSheet(s, review, record, game, on)
    }
}

internal val BodyText = CmType.Body.copy(fontSize = 14.5.sp, lineHeight = 21.5.sp)

// ---- the advantage ribbon ---------------------------------------------------------------------------------------------

private const val AXIS = 0.54f
private const val PAWN_PX = 8f

/** Player-side advantage in "pawns", squashed so a won position doesn't flatten the rest of the game. */
private fun advantage(whiteCp: Int, player: Side): Float {
    val cp = if (player == Side.WHITE) whiteCp else -whiteCp
    return (5.5 * tanh(cp / 450.0)).toFloat()
}

/** The prototype's `.rib`: the advantage line (gold above, coral below), with the key moments as dots coloured by importance. */
@Composable
private fun Ribbon(
    review: Review?,
    player: Side,
    opponentFirstName: String,
    browse: Int?,
    onScrub: (Int) -> Unit,
    height: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
) {
    // The line draws in once, left to right, when the review arrives.
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(review != null) {
        if (review != null) reveal.animateTo(1f, tween(1_200, easing = FastOutSlowInEasing))
    }
    BoxWithConstraints(modifier.fillMaxWidth().height(height)) {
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
            val unit = PAWN_PX * (h / 100.dp.toPx()) * density
            fun x(i: Int) = i.toFloat() / last * (w - 8.dp.toPx()) + 4.dp.toPx()
            fun y(v: Float) = (cy - v * unit).coerceIn(2f, h - 2f)
            drawLine(
                Color.White.copy(alpha = 0.12f), Offset(0f, cy), Offset(w, cy), 1.dp.toPx(),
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
                        0f to CmColors.Gold.copy(alpha = 0.45f), AXIS to CmColors.Gold.copy(alpha = 0f),
                        AXIS to CmColors.Coral.copy(alpha = 0f), 1f to CmColors.Coral.copy(alpha = 0.45f),
                    ),
                )
                val stroke = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                val glow = Stroke(5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                clipRect(bottom = cy) {
                    drawPath(line, CmColors.Gold.copy(alpha = 0.22f), style = glow)
                    drawPath(line, Color(0xFFF7E7C4), style = stroke)
                }
                clipRect(top = cy) {
                    drawPath(line, CmColors.Coral.copy(alpha = 0.22f), style = glow)
                    drawPath(line, CmColors.CoralText, style = stroke)
                }
            }
            browse?.let { p ->
                val sx = x((p + 1).coerceAtMost(evals.size - 1))
                drawLine(Color.White.copy(alpha = 0.5f * reveal.value), Offset(sx, 0f), Offset(sx, h), 1.dp.toPx())
            }
            // The key moments of both sides, once the line has been drawn.
            if (reveal.value >= 1f) {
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
            }
            browse?.let { b -> drawCircle(Color.White, 4.dp.toPx(), Offset(x(b + 1), y(advantage(evals[(b + 1).coerceAtMost(evals.size - 1)], player)))) }
        }
        if (height >= 90.dp) Text("You better", style = AxisLabel, modifier = Modifier.offset(y = 24.dp))
        if (height >= 90.dp) Text("$opponentFirstName better", style = AxisLabel, modifier = Modifier.align(Alignment.BottomStart).padding(bottom = 2.dp))
    }
}

private val AxisLabel = CmType.Small.copy(fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = CmColors.Dim)

// ---- the board ---------------------------------------------------------------------------------------------------------

/**
 * The position after the move shown, with what matters marked on it: the opponent's strongest answer to a mistake, or
 * the squares a good move works on. The better move is shown on its own board, from the position it belongs to.
 */
@Composable
private fun ReviewBoard(s: ReviewUiState, words: MoveCopy?, player: Side, in3d: Boolean, onTryMove: (Move) -> Unit = {}) {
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
        val best = note.best
        if (s.showBetter && best != null) {
            val marks = words?.betterMarks.orEmpty().filter { it != best.to }.map { SquareMark(it, MarkKind.Threat) } + SquareMark(best.to, MarkKind.Support)
            BoardView(game.positionAt(note.ply).play(best), best, emptyList(), marks, s, player, in3d)
            return
        }
        val error = note.quality.isError
        // While moves are played through quickly there is nothing to read, so nothing is marked.
        val reply = note.reply?.takeIf { note.quality >= MoveQuality.MISTAKE && !s.gliding }
        val arrows = reply?.let { listOf(BoardArrow(it.from, it.to, MarkKind.Threat)) }.orEmpty()
        val marks = if (s.gliding) emptyList() else words?.marks.orEmpty().filter { game.positionAt(note.ply + 1).pieceAt(it) != null }.map { SquareMark(it, if (error) MarkKind.Threat else MarkKind.Support) }
        BoardView(game.positionAt(note.ply + 1), note.played, arrows, marks, s, player, in3d)
        return
    }
    val last = s.game
    BoardView(last?.position ?: Position.START, last?.moves?.lastOrNull(), emptyList(), emptyList(), s, player, in3d)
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

// ---- the cards ----------------------------------------------------------------------------------------------------------

/** "Played" and "better", each on its own board. */
@Composable
private fun MoveSwitch(played: String, better: String, showingBetter: Boolean, onShowBetter: (Boolean) -> Unit, modifier: Modifier) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier.fillMaxWidth().height(40.dp).clip(shape).background(CmColors.Glass).border(1.dp, CmColors.Line, shape).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        SwitchOption(played, on = !showingBetter, better = false, enabled = true, Modifier.weight(1f)) { onShowBetter(false) }
        SwitchOption(better, on = showingBetter, better = true, enabled = true, Modifier.weight(1f)) { onShowBetter(true) }
    }
}

@Composable
private fun SwitchOption(text: String, on: Boolean, better: Boolean, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val bg by animateColorAsState(
        when {
            !on -> Color.Transparent
            better -> CmColors.Emerald.copy(alpha = 0.14f)
            else -> Color.White.copy(alpha = 0.10f)
        },
        label = "seg",
    )
    val fg = when {
        on && better -> Color(0xFFCFF7EA)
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

/** How the game went, in a few sentences, and the way in. */
@Composable
private fun StartCard(s: ReviewUiState, on: ReviewActions) {
    val review = s.review ?: return
    val game = s.game ?: return
    val name = s.opponent.firstName
    val keys = s.stops.count { it.key != null }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.Bottom) {
            Accuracy("You", review.accuracy(s.player), CmColors.Gold)
            Accuracy(name, review.accuracy(s.player.opposite), CmColors.Muted)
            Text(
                when (keys) { 0 -> "A quiet game"; 1 -> "1 key moment"; else -> "$keys key moments" },
                style = CmType.Small.copy(color = CmColors.Muted), textAlign = androidx.compose.ui.text.style.TextAlign.End, modifier = Modifier.weight(1f),
            )
        }
        Text(remember(review) { ReviewCopy.story(review, game, s.record?.result, s.player, name) }, style = BodyText)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            LineButton("Every move", { on.onStart(ReviewMode.EVERY) })
            GoldButton("Start review", { on.onStart(ReviewMode.KEY) }, Modifier.weight(1f))
        }
    }
}

@Composable
private fun Accuracy(who: String, value: Int?, color: Color) {
    Column(Modifier.semantics(mergeDescendants = true) {}) {
        Text(value?.let { "$it%" } ?: "–", style = CmType.Number.copy(fontSize = 22.sp, color = color))
        Text("$who · accuracy", style = CmType.Small.copy(fontSize = 11.5.sp))
    }
}

/** The end: what went well, the one thing to work on, and what happens with it next. */
@Composable
private fun FinishCard(s: ReviewUiState, on: ReviewActions) {
    val review = s.review ?: return
    val record = s.record ?: return
    val learning = remember(review, s.history) { LearningReports.of(ReviewedGame(record, review), s.history) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Kicker("One thing to take away", CmColors.Emerald, learning.weakness?.label)
        Column(Modifier.heightIn(max = 190.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(learning.didWell.firstOrNull().orEmpty(), style = BodyText.copy(color = CmColors.Muted))
            Text(learning.thinkingError?.let { "What cost you most: ${it.replaceFirstChar(Char::lowercase)}" } ?: "Nothing cost you much in this game.", style = BodyText)
            learning.pattern?.let { Text(it, style = BodyText.copy(color = CmColors.Muted)) }
            Text(learning.nextGameFocus, style = BodyText.copy(color = CmColors.Gold))
            if (s.savedPlies.isNotEmpty()) {
                val move = ReviewCopy.moveNumber(s.savedPlies.max())
                Text(
                    if (s.savedPlies.size == 1) "The position from move $move is saved. You’ll see it again in Think it through." else "${s.savedPlies.size} positions from this game are saved for Think it through.",
                    style = BodyText.copy(color = CmColors.Muted, fontSize = 13.5.sp),
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            LineButton("Go again", on.onToStart)
            LineButton("Report", on.onReport)
            GoldButton("Done", on.onBack, Modifier.weight(1f))
        }
    }
}

@Composable
private fun MoveCard(s: ReviewUiState, copy: MoveCopy, on: ReviewActions) {
    val note = s.note ?: return
    val game = s.game ?: return
    val chapter = s.stop?.chapter
    val swipe = with(androidx.compose.ui.platform.LocalDensity.current) { 56.dp.toPx() }
    Column(
        // Swipe the card to go through the game.
        Modifier.pointerInput(note.ply) {
            var dx = 0f
            detectHorizontalDragGestures(
                onDragStart = { dx = 0f },
                onDragEnd = { if (dx <= -swipe) on.onStep(1) else if (dx >= swipe) on.onStep(-1) },
                onHorizontalDrag = { change, d -> dx += d; change.consume() },
            )
        },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (copy.better != null && copy.betterLabel != null) {
            MoveSwitch("Played · ${copy.label.substringAfter(' ')}", copy.betterLabel, s.showingBetter, on.onShowBetter, Modifier)
        }
        Kicker(if (s.showingBetter) copy.betterLabel ?: copy.kicker else copy.kicker, if (s.showingBetter) CmColors.Emerald else qualityColor(copy.quality), copy.change)
        // Every move starts at the top of its card.
        val scroll = remember(note.ply, s.showingBetter) { androidx.compose.foundation.ScrollState(0) }
        Column(Modifier.heightIn(max = 168.dp).verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (chapter != null && !s.gliding && !s.showingBetter) {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.05f)).padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(chapter.title, style = CmType.display(20))
                    Text(chapter.text, style = BodyText.copy(fontSize = 13.5.sp, lineHeight = 19.5.sp, color = Color(0xFFD3D0C8)))
                }
            }
            if (copy.tags.isNotEmpty() && !s.showingBetter) {
                Text(copy.tags.joinToString(" · "), style = CmType.Small.copy(color = qualityColor(copy.quality), fontWeight = FontWeight.Bold))
            }
            Text(if (s.showingBetter) copy.better ?: copy.text else copy.text, style = BodyText, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            if (!s.showingBetter) copy.takeaway?.let { Text(it, style = BodyText.copy(color = CmColors.Gold)) }
            copy.concept?.let { c ->
                Text(
                    "What is this? ${c.title}",
                    style = CmType.Label.copy(fontSize = 13.sp, color = CmColors.Emerald),
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) { on.onConcept(c) }.padding(vertical = 6.dp),
                )
            }
            AnimatedVisibility(s.explanation.open, enter = fadeIn(), exit = fadeOut()) {
                Text(
                    if (s.explanation.loading) "The coach is thinking…" else s.explanation.text.orEmpty(),
                    style = BodyText.copy(color = CmColors.Muted),
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            if (s.ready?.hasLines == true && !s.gliding) EngineLines(note, game, s.player, on.onLine)
        }
        val saved = note.ply in s.savedPlies
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            LineButton(if (s.explanation.open) "Less" else "Explain", on.onExplain)
            if (note.mover == s.player && note.quality.isError) LineButton("Retry", on.onStartRetry, tone = CmColors.Gold)
            if (s.browseError != null) LineButton(if (saved) "Saved" else "Save", { if (!saved) on.onSave() }, tone = if (saved) CmColors.Muted else CmColors.Emerald)
            GoldButton(nextLabel(s), on.onNext, Modifier.weight(1f))
        }
    }
}

/** Where Next goes: the next stop's move number, the next move, or the end of the review. */
private fun nextLabel(s: ReviewUiState): String = when (s.mode) {
    ReviewMode.EVERY -> if ((s.browse ?: 0) >= s.notes.size - 1) "Finish" else "Next move"
    ReviewMode.KEY -> s.nextStop?.let { "Next · ${ReviewCopy.moveNumber(it.ply)}" } ?: "Finish"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConceptSheet(concept: Concept, onClose: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onClose, containerColor = CmColors.InkRaised) {
        Column(Modifier.padding(horizontal = 22.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(concept.title, style = CmType.display(40))
            Text(concept.body, style = BodyText.copy(color = Color(0xFFD3D0C8)))
            Text("THE HABIT", style = CmType.Kicker.copy(color = CmColors.Emerald))
            Text(concept.habit, style = BodyText)
            Spacer(Modifier.height(4.dp))
            GoldButton("Got it", onClose, Modifier.fillMaxWidth())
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
                .background(Color(0xE611131B))
                .border(1.dp, CmColors.Line, RoundedCornerShape(999.dp))
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

