package app.chessmind.feature.match

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.chessmind.board.Board2D
import app.chessmind.data.Termination
import app.chessmind.board.BoardSound
import app.chessmind.board.LocalBoardSounds
import app.chessmind.board.BoardArrow
import app.chessmind.board.GhostMove
import app.chessmind.board.MarkKind
import app.chessmind.board.SquareMark
import app.chessmind.board3d.Board3D
import app.chessmind.board3d.FilamentStageFactory
import app.chessmind.model.BoardStyle
import app.chessmind.chess.Side
import app.chessmind.data.GameRecord.Outcome
import app.chessmind.designsystem.CmColors
import app.chessmind.designsystem.CmFonts
import app.chessmind.designsystem.CmIcons
import app.chessmind.designsystem.CmImages
import app.chessmind.designsystem.CmType
import app.chessmind.designsystem.CoachOrb
import app.chessmind.designsystem.GlassCard
import app.chessmind.designsystem.GlassIconButton
import app.chessmind.designsystem.GoldButton
import app.chessmind.designsystem.LineButton
import app.chessmind.designsystem.SpotBackground
import app.chessmind.designsystem.TextAction
import kotlinx.coroutines.delay

/**
 * G0 versus · G1 match · G4 hint/takeback · G5 more menu · G7 game over (docs/UI_REFERENCE.md §2).
 * The board is the 3D stage or the 2D board, per the player's setting; the View action switches between them.
 */
@Composable
fun MatchScreen(
    onLeave: () -> Unit,
    onNewOpponent: () -> Unit,
    onHome: () -> Unit,
    onReview: (String) -> Unit = {},
    viewModel: MatchViewModel = hiltViewModel(),
) {
    val s by viewModel.state.collectAsStateWithLifecycle()
    MatchContent(
        s = s,
        onMove = viewModel::onPlayerMove,
        onLeave = onLeave,
        onTakeBack = viewModel::takeBack,
        onHint = viewModel::hint,
        onCoach = viewModel::onCoach,
        onSquareTap = viewModel::onSquareTap,
        onFlip = viewModel::flip,
        onResign = viewModel::resign,
        onOfferDraw = viewModel::offerDraw,
        onClaimDraw = viewModel::claimDraw,
        onRematch = viewModel::rematch,
        onNewOpponent = onNewOpponent,
        onHome = onHome,
        onReview = { viewModel.gameId()?.let(onReview) ?: viewModel.say("This game is too short to review.") },
        onSay = viewModel::say,
        onMessageShown = viewModel::consumeMessage,
        onView = viewModel::toggleBoardStyle,
        onConfirm = viewModel::confirmMove,
        onCancelConfirm = viewModel::cancelConfirm,
        onPlan = viewModel::plan,
    )
}

@Composable
fun MatchContent(
    s: MatchUiState,
    onMove: (app.chessmind.chess.Move) -> Unit,
    onLeave: () -> Unit,
    onTakeBack: () -> Unit,
    onHint: () -> Unit,
    onCoach: (CoachAct) -> Unit,
    onSquareTap: (Int) -> Unit,
    onFlip: () -> Unit,
    onResign: () -> Unit,
    onOfferDraw: () -> Unit,
    onClaimDraw: () -> Unit,
    onRematch: () -> Unit,
    onNewOpponent: () -> Unit,
    onHome: () -> Unit,
    onSay: (String) -> Unit,
    onMessageShown: (Long) -> Unit,
    onReview: () -> Unit = {},
    onView: () -> Unit = {},
    onConfirm: () -> Unit = {},
    onCancelConfirm: () -> Unit = {},
    onPlan: () -> Unit = {},
) {
    var menu by rememberSaveable { mutableStateOf(false) }
    var moves by rememberSaveable { mutableStateOf(false) }
    var confirmResign by rememberSaveable { mutableStateOf(false) }
    val accent = Color(s.opponent.accent)
    BackHandler(enabled = menu || moves) { menu = false; moves = false }
    // The coach panel replaces the player capsule and action bar; the board shrinks to keep clear of it.
    val density = LocalDensity.current
    var panelHeight by remember { mutableStateOf(0.dp) }
    val reserve by animateDpAsState(if (s.coach != null) panelHeight else 0.dp, label = "panel")
    // Checkmate and stalemate sound as the last piece lands; other endings (resignation, time, draws) sound here.
    val sounds = LocalBoardSounds.current
    val endedAtStart = remember { s.outcome != null }
    LaunchedEffect(s.outcome?.termination) {
        val t = s.outcome?.termination ?: return@LaunchedEffect
        if (!endedAtStart && t != Termination.CHECKMATE && t != Termination.STALEMATE) sounds.play(BoardSound.GameEnd)
    }

    SpotBackground(spot = CmColors.Gold.copy(alpha = 0.10f)) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 12.dp),
        ) {
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                GlassIconButton(CmIcons.ChevronDown, "Leave match (saved)", onLeave)
                Spacer(Modifier.weight(1f))
                LevelPill(s.opening?.let { "Learning · ${it.lesson.name}" } ?: "Coached · ${s.coachLevel.label}")
                Spacer(Modifier.weight(1f))
                GlassIconButton(CmIcons.More, "Game menu", { menu = true })
            }
            Spacer(Modifier.height(10.dp))
            val oppSide = s.playerSide.opposite
            PlayerCapsule(
                portrait = CmImages.portrait(s.opponent.id),
                name = s.opponent.name,
                sub = "${s.opponent.rating} · ${s.opponent.style}",
                clockMs = s.clock?.of(oppSide),
                clockOn = s.clock?.running == oppSide,
                thinking = s.thinking,
            )
            MoveStrip(s.sans, s.held?.san, Modifier.padding(vertical = 8.dp))
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                val marks = buildList {
                    s.hintFrom?.let { add(SquareMark(it, MarkKind.Support)) }
                    addAll(s.overlay.marks)
                }
                val arrows = buildList {
                    if (s.hintRevealed && s.hintMove != null) add(BoardArrow(s.hintMove.from, s.hintMove.to, MarkKind.Support))
                    addAll(s.overlay.arrows)
                }
                val context = LocalContext.current
                val stage3d = s.prefs.boardStyle == BoardStyle.THREE_D && remember { FilamentStageFactory.supported(context) }
                if (stage3d) {
                    Board3D(
                        position = s.game.position,
                        theme = s.prefs.boardTheme,
                        orientation = s.orientation,
                        marks = marks,
                        arrows = arrows,
                        ghost = s.pendingMove?.let { GhostMove(it.from, it.to) },
                        showCoordinates = s.prefs.showCoordinates,
                        lastMove = s.game.lastMove,
                        movableSide = if (s.boardMovable) s.playerSide else null,
                        showLegalMoves = s.prefs.showLegalMoves,
                        onMove = onMove,
                        onTapSquare = if (s.scanTappable) onSquareTap else null,
                        callout = s.overlay.callout,
                        // The stage runs edge to edge, past the screen's side padding, as in the prototype.
                        modifier = Modifier.fillMaxSize().layout { measurable, constraints ->
                            val bleed = 24.dp.roundToPx()
                            val w = constraints.maxWidth + bleed
                            val p = measurable.measure(constraints.copy(minWidth = w, maxWidth = w))
                            layout(constraints.maxWidth, p.height) { p.place(-bleed / 2, 0) }
                        },
                    )
                } else {
                    Board2D(
                        position = s.game.position,
                        theme = s.prefs.boardTheme,
                        orientation = s.orientation,
                        marks = marks,
                        arrows = arrows,
                        ghost = s.pendingMove?.let { GhostMove(it.from, it.to) },
                        showCoordinates = s.prefs.showCoordinates,
                        lastMove = s.game.lastMove,
                        movableSide = if (s.boardMovable) s.playerSide else null,
                        showLegalMoves = s.prefs.showLegalMoves,
                        onMove = onMove,
                        onTapSquare = if (s.scanTappable) onSquareTap else null,
                        callout = s.overlay.callout,
                        // No fillMaxWidth: the board stays square inside whatever height is left above the coach panel.
                        modifier = Modifier.widthIn(max = 560.dp),
                    )
                }
            }
            if (s.coach != null) {
                Spacer(Modifier.height(reserve))
            } else {
                Spacer(Modifier.height(8.dp))
                PlayerCapsule(
                    portrait = CmImages.player,
                    name = "You",
                    sub = "${s.playerRating} · ${if (s.playerSide == Side.WHITE) "White" else "Black"}",
                    clockMs = s.clock?.of(s.playerSide),
                    clockOn = s.clock?.running == s.playerSide,
                    thinking = false,
                )
                Spacer(Modifier.height(10.dp))
                val context = LocalContext.current
                val can3d = remember { FilamentStageFactory.supported(context) }
                val in3d = s.prefs.boardStyle == BoardStyle.THREE_D && can3d
                val confirming = s.confirming
                if (confirming != null) {
                    ConfirmBar(app.chessmind.chess.San.of(s.game.position, confirming), onConfirm, onCancelConfirm)
                } else ActionBar(
                    onTakeBack = onTakeBack,
                    onHint = onHint,
                    onPlan = onPlan,
                    viewLabel = if (in3d) "2D" else "3D",
                    onView = { if (can3d) onView() else onSay("The 3D stage can’t run on this device, so you’re on the 2D board.") },
                )
                Spacer(Modifier.height(6.dp))
            }
        }

        AnimatedVisibility(
            visible = s.coach != null,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter).zIndex(6f),
        ) {
            s.coach?.let { panel ->
                CoachPanelView(panel, onCoach, Modifier.onSizeChanged { panelHeight = with(density) { it.height.toDp() } })
            }
        }

        if (menu) {
            MoreMenu(
                canClaimDraw = s.canClaimDraw,
                onDraw = { menu = false; onOfferDraw() },
                onClaim = { menu = false; onClaimDraw() },
                onMoves = { menu = false; moves = true },
                onFlip = { menu = false; onFlip() },
                onResign = { menu = false; confirmResign = true },
                onClose = { menu = false },
            )
        }
        if (confirmResign) {
            ConfirmResign(s.opponent.firstName, onConfirm = { confirmResign = false; onResign() }, onCancel = { confirmResign = false })
        }
        if (moves) MovesPanel(s.sans, onClose = { moves = false })

        s.engineProblem?.let { EngineProblem(it, onLeave) }

        Toast(s.message, onMessageShown, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 64.dp))

        AnimatedVisibility(s.phase == MatchPhase.VERSUS || s.phase == MatchPhase.LOADING, enter = fadeIn(), exit = fadeOut(tween(400))) {
            Versus(s, accent)
        }
        AnimatedVisibility(s.phase == MatchPhase.OVER, enter = fadeIn(tween(500)), exit = fadeOut()) {
            GameOver(s, accent, onRematch, onNewOpponent, onHome, onReview = onReview)
        }
    }
}

// ---- Pieces of the match screen ---------------------------------------------------------------------------------------

@Composable
private fun LevelPill(text: String) {
    Row(
        Modifier
            .height(36.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(CmColors.Glass)
            .border(1.dp, CmColors.Line, RoundedCornerShape(999.dp))
            .padding(start = 10.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        CoachOrb(14.dp, animate = false)
        Text(text, style = CmType.Strong.copy(fontSize = 13.sp))
    }
}

@Composable
private fun PlayerCapsule(portrait: Int, name: String, sub: String, clockMs: Long?, clockOn: Boolean, thinking: Boolean) {
    val shape = RoundedCornerShape(20.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .height(58.dp)
            .clip(shape)
            .background(CmColors.Glass)
            .border(1.dp, CmColors.Line, shape)
            .padding(start = 8.dp, end = 10.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(42.dp), contentAlignment = Alignment.Center) {
            Image(
                painterResource(portrait), null, contentScale = ContentScale.Crop,
                modifier = Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(Color(0xFF121419)),
            )
            if (thinking) ThinkingRing()
        }
        Column(Modifier.weight(1f)) {
            Text(name, style = CmType.Strong.copy(fontSize = 14.5.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(if (thinking) "Thinking…" else sub, style = CmType.Small.copy(fontSize = 12.sp))
        }
        if (clockMs != null) Clock(clockMs, clockOn)
    }
}

@Composable
private fun ThinkingRing() {
    val t = rememberInfiniteTransition(label = "think")
    val angle by t.animateFloat(0f, 360f, infiniteRepeatable(tween(1000, easing = LinearEasing)), label = "spin")
    Canvas(Modifier.size(50.dp).rotate(angle)) {
        drawArc(
            Brush.sweepGradient(listOf(Color.Transparent, CmColors.Coral.copy(alpha = 0.4f), CmColors.Coral)),
            startAngle = 0f, sweepAngle = 180f, useCenter = false, style = Stroke(2.dp.toPx()),
        )
    }
}

@Composable
private fun Clock(ms: Long, on: Boolean) {
    val shape = RoundedCornerShape(12.dp)
    val bg = if (on) {
        Modifier.background(Brush.verticalGradient(listOf(CmColors.Gold.copy(alpha = 0.28f), CmColors.Gold.copy(alpha = 0.12f))), shape)
            .border(1.dp, CmColors.Gold.copy(alpha = 0.55f), shape)
    } else {
        Modifier.background(Color.White.copy(alpha = 0.04f), shape)
    }
    Text(
        formatClock(ms),
        style = CmType.Number.copy(fontSize = 19.sp, color = if (on) Color(0xFFFFF6E4) else CmColors.Dim),
        modifier = Modifier.then(bg).padding(horizontal = 11.dp, vertical = 5.dp),
    )
}

internal fun formatClock(ms: Long): String {
    if (ms < 10_000) return "0:%02d.%d".format(ms / 1000, (ms % 1000) / 100)
    val total = (ms + 999) / 1000
    return "%d:%02d".format(total / 60, total % 60)
}

@Composable
private fun MoveStrip(sans: List<String>, held: String?, modifier: Modifier = Modifier) {
    // A held move shows at the end in coral with a "?" until the player decides (prototype `.mv.held`).
    val all = if (held != null) sans + "$held?" else sans
    val shown = all.withIndex().toList().takeLast(8)
    Row(
        modifier.fillMaxWidth().height(26.dp).padding(horizontal = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        shown.forEachIndexed { i, (ply, san) ->
            val label = if (ply % 2 == 0) "${ply / 2 + 1}. $san" else san
            val last = i == shown.lastIndex
            val isHeld = held != null && last
            Text(
                label,
                style = TextStyle12Mono.copy(
                    color = when {
                        isHeld -> CmColors.CoralText
                        last -> CmColors.Text
                        else -> CmColors.Dim
                    },
                    fontWeight = if (isHeld) FontWeight.Bold else FontWeight.Medium,
                ),
                modifier = Modifier.alpha(0.35f + 0.65f * (i + 1) / shown.size),
                maxLines = 1,
            )
        }
    }
}

private val TextStyle12Mono = CmType.Number.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium)

@Composable
private fun ConfirmBar(san: String, onConfirm: () -> Unit, onCancel: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextAction("Cancel", onCancel)
        GoldButton("Play $san", onConfirm, Modifier.weight(1f))
    }
}

@Composable
private fun ActionBar(onTakeBack: () -> Unit, onHint: () -> Unit, onPlan: () -> Unit, viewLabel: String, onView: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Row(
        Modifier.fillMaxWidth().height(64.dp).clip(shape).background(CmColors.Glass).border(1.dp, CmColors.Line, shape),
    ) {
        ActionButton("Takeback", CmIcons.Takeback, onTakeBack)
        ActionButton("Hint", null, onHint) { CoachOrb(20.dp, animate = false) }
        ActionButton("Plan", CmIcons.Target, onPlan, description = "What’s my plan?")
        ActionButton(viewLabel, CmIcons.Layers, onView, description = "Switch to the $viewLabel board")
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.ActionButton(
    label: String,
    icon: ImageVector?,
    onClick: () -> Unit,
    description: String = label,
    art: (@Composable () -> Unit)? = null,
) {
    Column(
        Modifier
            .weight(1f)
            .fillMaxSize()
            .clickable(role = Role.Button, onClickLabel = description, onClick = onClick)
            .semantics { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (art != null) art() else if (icon != null) Icon(icon, null, tint = CmColors.Muted, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(4.dp))
        Text(label, style = CmType.Label.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold))
    }
}

@Composable
private fun CoachPanelView(panel: CoachPanel, onAct: (CoachAct) -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(28.dp)
    val alarm = panel.kicker == "Held move" || panel.kicker == "That cost you" || panel.kicker == "Not this one"
    Column(
        Modifier
            .navigationBarsPadding()
            .padding(10.dp)
            .then(modifier)
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xF60E221C), Color(0xFA0A1012))))
            .border(1.dp, (if (alarm) CmColors.Coral else CmColors.Emerald).copy(alpha = 0.22f), shape)
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 14.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CoachOrb(22.dp)
            Text("Coach", style = CmType.Strong.copy(fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = CmColors.EmeraldText))
            Spacer(Modifier.weight(1f))
            Text(
                panel.kicker,
                style = CmType.Label.copy(fontSize = 11.5.sp, color = if (alarm) CmColors.CoralText else CmColors.Dim),
            )
        }
        panel.step?.let { StepPills(it) }
        Text(coachText(panel.text), style = CmType.Body.copy(fontSize = 15.5.sp, lineHeight = 23.sp, color = Color(0xFFF2EEE6)))
        panel.rows.forEach { CandidateRowView(it) }
        when {
            panel.aiBusy -> AiThinking()
            panel.aiText != null -> Text(
                coachText(panel.aiText),
                style = CmType.Body.copy(fontSize = 14.5.sp, lineHeight = 21.sp, color = CmColors.EmeraldText),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(CmColors.Emerald.copy(alpha = 0.06f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            )
            panel.canExplain -> Text(
                "Explain more",
                style = CmType.Strong.copy(fontSize = 13.5.sp, color = CmColors.Emerald),
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(role = Role.Button) { onAct(CoachAct.EXPLAIN) }
                    .padding(vertical = 4.dp),
            )
        }
        if (panel.habit) {
            Text(
                "✓ Scan · ✓ Candidates · ✓ Check",
                style = CmType.Strong.copy(fontSize = 13.sp, color = CmColors.EmeraldText),
            )
        }
        val buttons = panel.actions.filter { it.act != CoachAct.EXPLAIN }
        if (buttons.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                buttons.forEach { b ->
                    val m = Modifier.weight(if (b.quiet) 0.85f else 1f)
                    when {
                        b.quiet -> TextAction(b.label, { onAct(b.act) }, m)
                        b.primary -> LineButton(b.label, { onAct(b.act) }, m)
                        else -> LineButton(b.label, { onAct(b.act) }, m, tone = CmColors.Text)
                    }
                }
            }
        } else if (panel.actions.isEmpty()) {
            Text("Checking…", style = CmType.Small.copy(color = CmColors.Dim))
        }
    }
}

@Composable
private fun AiThinking() {
    val t = rememberInfiniteTransition(label = "ai")
    val a by t.animateFloat(0.35f, 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "pulse")
    Text("The coach is putting it into words…", style = CmType.Small.copy(color = CmColors.EmeraldText), modifier = Modifier.alpha(a))
}

@Composable
private fun StepPills(current: ThinkStep) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        ThinkStep.entries.forEach { step ->
            val done = step.ordinal < current.ordinal || current == ThinkStep.COMMIT
            val on = step == current
            val tone = when {
                on -> CmColors.Gold
                done -> CmColors.Emerald
                else -> CmColors.Dim
            }
            val shape = RoundedCornerShape(999.dp)
            Text(
                (if (done && !on) "✓ " else "") + step.label,
                style = CmType.Label.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (on || done) tone else CmColors.Dim),
                modifier = Modifier
                    .clip(shape)
                    .background(tone.copy(alpha = if (on) 0.14f else 0.05f))
                    .border(1.dp, tone.copy(alpha = if (on) 0.5f else 0.18f), shape)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun CandidateRowView(row: CandidateRow) {
    val tone = if (row.ok) CmColors.Emerald else CmColors.Coral
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(tone.copy(alpha = 0.06f))
            .border(1.dp, tone.copy(alpha = 0.25f), shape)
            .padding(horizontal = 12.dp, vertical = 9.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(row.san, style = TextStyle12Mono.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold, color = CmColors.Text), modifier = Modifier.width(64.dp))
        Text(
            (if (row.ok) "✓ " else "✗ ") + row.verdict,
            style = CmType.Body.copy(fontSize = 14.sp, color = if (row.ok) CmColors.EmeraldText else CmColors.CoralText),
        )
    }
}

/** Renders the coach markup: `**bold**`, `[c]coral[/c]`, `[g]emerald[/g]`. */
internal fun coachText(markup: String): AnnotatedString = buildAnnotatedString {
    val token = Regex("""\*\*|\[c]|\[/c]|\[g]|\[/g]""")
    var i = 0
    var bold = false
    for (m in token.findAll(markup)) {
        append(markup.substring(i, m.range.first))
        i = m.range.last + 1
        when (m.value) {
            "**" -> {
                if (bold) pop() else pushStyle(SpanStyle(fontWeight = FontWeight.ExtraBold, color = Color.White))
                bold = !bold
            }
            "[c]" -> pushStyle(SpanStyle(color = CmColors.CoralText, fontWeight = FontWeight.Bold))
            "[g]" -> pushStyle(SpanStyle(color = CmColors.EmeraldText, fontWeight = FontWeight.Bold))
            else -> pop()
        }
    }
    append(markup.substring(i))
}

@Composable
private fun BoxScope.Scrim(onDismiss: () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .zIndex(8f)
            .background(Color(0x8C030406))
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
    )
}

@Composable
private fun BoxScope.MoreMenu(
    canClaimDraw: Boolean,
    onDraw: () -> Unit,
    onClaim: () -> Unit,
    onMoves: () -> Unit,
    onFlip: () -> Unit,
    onResign: () -> Unit,
    onClose: () -> Unit,
) {
    Scrim(onClose)
    GlassCard(
        Modifier.align(Alignment.BottomCenter).zIndex(9f).navigationBarsPadding().padding(10.dp).fillMaxWidth(),
        radius = 28.dp,
        padding = androidx.compose.foundation.layout.PaddingValues(10.dp),
    ) {
        MenuRow(CmIcons.Moves, "Moves so far", onMoves)
        if (canClaimDraw) MenuRow(CmIcons.Draw, "Claim a draw", onClaim)
        MenuRow(CmIcons.Draw, "Offer a draw", onDraw)
        MenuRow(CmIcons.Flip, "Flip board", onFlip)
        MenuRow(CmIcons.Resign, "Resign", onResign)
        MenuRow(CmIcons.Close, "Close", onClose)
    }
}

@Composable
private fun MenuRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(54.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, null, tint = CmColors.Muted, modifier = Modifier.size(20.dp))
        Text(label, style = CmType.Strong)
    }
}

@Composable
private fun BoxScope.ConfirmResign(name: String, onConfirm: () -> Unit, onCancel: () -> Unit) {
    Scrim(onCancel)
    GlassCard(
        Modifier.align(Alignment.BottomCenter).zIndex(9f).navigationBarsPadding().padding(10.dp).fillMaxWidth(),
        radius = 28.dp,
        padding = androidx.compose.foundation.layout.PaddingValues(20.dp),
    ) {
        Text("Resign this game?", style = CmType.display(28))
        Text("$name wins and the game is saved to your history.", style = CmType.Lead)
        Spacer(Modifier.height(4.dp))
        GoldButton("Resign", onConfirm)
        TextAction("Keep playing", onCancel, Modifier.fillMaxWidth())
    }
}

@Composable
private fun BoxScope.MovesPanel(sans: List<String>, onClose: () -> Unit) {
    Scrim(onClose)
    GlassCard(
        Modifier.align(Alignment.BottomCenter).zIndex(9f).navigationBarsPadding().padding(10.dp).fillMaxWidth(),
        radius = 28.dp,
        padding = androidx.compose.foundation.layout.PaddingValues(18.dp),
    ) {
        Text("Moves", style = CmType.display(28))
        if (sans.isEmpty()) {
            Text("No moves yet.", style = CmType.Lead)
        } else {
            Column(Modifier.height(260.dp).verticalScroll(rememberScrollState())) {
                sans.chunked(2).forEachIndexed { i, pair ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                        Text("${i + 1}.", style = TextStyle12Mono.copy(fontSize = 14.sp, color = CmColors.Dim), modifier = Modifier.width(44.dp))
                        Text(pair[0], style = TextStyle12Mono.copy(fontSize = 14.sp, color = CmColors.Text), modifier = Modifier.weight(1f))
                        Text(pair.getOrElse(1) { "" }, style = TextStyle12Mono.copy(fontSize = 14.sp, color = CmColors.Text), modifier = Modifier.weight(1f))
                    }
                }
            }
        }
        TextAction("Close", onClose, Modifier.fillMaxWidth())
    }
}

@Composable
private fun BoxScope.EngineProblem(text: String, onLeave: () -> Unit) {
    Scrim {}
    GlassCard(
        Modifier.align(Alignment.Center).zIndex(9f).padding(20.dp).fillMaxWidth(),
        radius = 28.dp,
        padding = androidx.compose.foundation.layout.PaddingValues(20.dp),
    ) {
        Text("Your opponent is stuck", style = CmType.display(28))
        Text(text, style = CmType.Lead)
        GoldButton("Leave the match", onLeave)
    }
}

@Composable
private fun Toast(message: MatchUiState.Message?, onShown: (Long) -> Unit, modifier: Modifier) {
    var shown by remember { mutableStateOf<MatchUiState.Message?>(null) }
    LaunchedEffect(message?.id) {
        if (message != null) {
            shown = message
            delay(2_400)
            shown = null
            onShown(message.id)
        }
    }
    AnimatedVisibility(shown != null, modifier.zIndex(12f), enter = fadeIn(), exit = fadeOut()) {
        Text(
            shown?.text.orEmpty(),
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

// ---- G0 versus ----------------------------------------------------------------------------------------------------------

@Composable
private fun Versus(s: MatchUiState, accent: Color) {
    val go = remember { Animatable(0f) }
    LaunchedEffect(Unit) { go.animateTo(1f, tween(800, easing = FastOutSlowInEasing)) }
    val x = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(450); x.animateTo(1f, tween(500)) }
    Box(
        Modifier
            .fillMaxSize()
            .zIndex(20f)
            .background(Color(0xFF05060A))
            .background(Brush.radialGradient(listOf(Color(0x2EFF6B57), Color.Transparent), radius = 900f))
            .clickable(remember { MutableInteractionSource() }, indication = null) {},
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
            VersusPlayer(CmImages.player, s.playerName, "${s.playerRating}", Modifier.offset(x = (-140 * (1 - go.value)).dp).alpha(go.value))
            Text(
                "versus",
                style = CmType.display(44).copy(fontStyle = FontStyle.Italic, color = CmColors.Gold),
                modifier = Modifier.alpha(x.value).scale(1.8f - 0.8f * x.value),
            )
            VersusPlayer(
                CmImages.portrait(s.opponent.id), s.opponent.name, "${s.opponent.rating} · ${s.opponent.style}",
                Modifier.offset(x = (140 * (1 - go.value)).dp).alpha(go.value),
                ring = accent,
            )
            val side = if (s.playerSide == Side.WHITE) "White" else "Black"
            Text(
                "Coached · ${s.coachLevel.label} · ${s.timeControl.label.replace("+", " + ")} · You play $side",
                style = CmType.Label.copy(fontSize = 12.5.sp),
                modifier = Modifier.alpha(x.value),
            )
            val aim = s.opening?.let { "Opening lesson: ${it.lesson.name}" } ?: s.focus?.let { "Your focus: ${it.label}. ${it.reminder}" }
            aim?.let {
                Text(
                    it, style = CmType.Small.copy(color = CmColors.EmeraldText), textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 40.dp).alpha(x.value),
                )
            }
        }
    }
}

@Composable
private fun VersusPlayer(portrait: Int, name: String, sub: String, modifier: Modifier, ring: Color = CmColors.Line) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Image(
            painterResource(portrait), null, contentScale = ContentScale.Crop,
            modifier = Modifier.size(132.dp).clip(RoundedCornerShape(38.dp)).background(Color(0xFF0D0F14))
                .border(1.dp, ring.copy(alpha = 0.5f), RoundedCornerShape(38.dp)),
        )
        Text(name, style = CmType.display(30))
        Text(sub, style = CmType.Small.copy(fontSize = 13.sp))
    }
}

// ---- G7 game over -------------------------------------------------------------------------------------------------------

@Composable
private fun GameOver(
    s: MatchUiState,
    accent: Color,
    onRematch: () -> Unit,
    onNewOpponent: () -> Unit,
    onHome: () -> Unit,
    onReview: () -> Unit,
) {
    val o = s.outcome ?: return
    val title = when (o.forPlayer) {
        Outcome.WIN -> "You won"
        Outcome.LOSS -> "${s.opponent.firstName} wins"
        Outcome.DRAW -> "Draw"
    }
    val moveNo = (s.game.plyCount + 1) / 2
    SpotBackground(spot = accent.copy(alpha = 0.24f), modifier = Modifier.zIndex(15f)) {
        Column(
            Modifier
                .fillMaxSize()
                .clickable(remember { MutableInteractionSource() }, indication = null) {}
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(Modifier.fillMaxWidth().height(150.dp), contentAlignment = Alignment.BottomCenter) {
                val playerWon = o.forPlayer == Outcome.WIN
                val back = if (playerWon) CmImages.portrait(s.opponent.id) else CmImages.player
                val front = if (playerWon) CmImages.player else CmImages.portrait(s.opponent.id)
                Image(
                    painterResource(back), null, contentScale = ContentScale.Crop,
                    modifier = Modifier.offset(x = (-58).dp).size(108.dp).alpha(if (o.forPlayer == Outcome.DRAW) 1f else 0.55f).clip(RoundedCornerShape(32.dp)),
                )
                Image(
                    painterResource(front), null, contentScale = ContentScale.Crop,
                    modifier = Modifier.offset(x = 40.dp).size(136.dp).clip(RoundedCornerShape(38.dp)),
                )
            }
            Text(title, style = CmType.display(48), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Text(
                "by ${o.termination.phrase} · move $moveNo · coached, unrated",
                style = CmType.Lead, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
            )
            val quote = OpponentVoice.line(s.opponent.id, o.forPlayer)
            if (quote.isNotEmpty()) {
                GlassCard(Modifier.fillMaxWidth(), padding = androidx.compose.foundation.layout.PaddingValues(14.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painterResource(CmImages.portrait(s.opponent.id)), null, contentScale = ContentScale.Crop,
                            modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)),
                        )
                        Text("“$quote”", style = CmType.Body.copy(fontFamily = CmFonts.Serif, fontStyle = FontStyle.Italic, fontSize = 17.sp, lineHeight = 22.sp))
                    }
                }
            }
            GlassCard(Modifier.fillMaxWidth(), padding = androidx.compose.foundation.layout.PaddingValues(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CoachOrb(20.dp, animate = false)
                    Text("One thing from this game", style = CmType.Strong.copy(fontSize = 13.sp, color = CmColors.EmeraldText))
                }
                Text(s.lesson, style = CmType.Body.copy(fontSize = 15.sp, lineHeight = 22.sp))
            }
            if (s.reflecting || s.reflection != null) {
                GlassCard(Modifier.fillMaxWidth(), padding = androidx.compose.foundation.layout.PaddingValues(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CoachOrb(20.dp, animate = s.reflecting)
                        Text("Coach’s take", style = CmType.Strong.copy(fontSize = 13.sp, color = CmColors.EmeraldText))
                    }
                    if (s.reflection != null) {
                        Text(coachText(s.reflection), style = CmType.Body.copy(fontSize = 15.sp, lineHeight = 22.sp))
                    } else {
                        AiThinking()
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Stat("Moves", moveNo.toString(), Modifier.weight(1f))
                Stat("Held moves", s.heldMoves.toString(), Modifier.weight(1f))
                Stat("Hints", s.hints.toString(), Modifier.weight(1f))
            }
            GoldButton("Review the game", onReview)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LineButton("Rematch", onRematch, Modifier.weight(1f).height(50.dp), tone = CmColors.Text)
                LineButton("New opponent", onNewOpponent, Modifier.weight(1f).height(50.dp), tone = CmColors.Text)
            }
            TextAction("Home", onHome, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier) {
    GlassCard(modifier, radius = 18.dp, padding = androidx.compose.foundation.layout.PaddingValues(12.dp)) {
        Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = CmType.Number.copy(fontSize = 22.sp))
            Text(label, style = CmType.Small)
        }
    }
}
