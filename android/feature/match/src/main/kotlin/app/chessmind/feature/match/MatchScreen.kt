package app.chessmind.feature.match

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.chessmind.board.Board2D
import app.chessmind.data.Termination
import app.chessmind.data.GameRecord
import app.chessmind.data.branchPoint
import app.chessmind.data.canBranchAt
import androidx.compose.foundation.layout.heightIn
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
import app.chessmind.designsystem.PrimaryButton
import app.chessmind.designsystem.LineButton
import app.chessmind.designsystem.PageBackground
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
        onAskCoach = viewModel::askCoach,
        onPlayFrom = viewModel::playFrom,
        onOpenVersion = { v ->
            when {
                !v.isFinished -> viewModel.openVersion(v.id)
                v.moves.size >= MatchViewModel.REVIEW_MIN_PLIES -> onReview(v.id)
                else -> viewModel.say("That version is too short to review.")
            }
        },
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
    onAskCoach: () -> Unit = {},
    onPlayFrom: (Int) -> Unit = {},
    onOpenVersion: (GameRecord) -> Unit = {},
) {
    var menu by rememberSaveable { mutableStateOf(false) }
    var moves by rememberSaveable { mutableStateOf(false) }
    var confirmResign by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = menu || moves) { menu = false; moves = false }
    val accent = Color(s.opponent.accent)
    val material = remember(s.game) { Material.of(s.game) }
    // Checkmate and stalemate sound as the last piece lands; other endings (resignation, time, draws) sound here.
    val sounds = LocalBoardSounds.current
    val endedAtStart = remember { s.outcome != null }
    LaunchedEffect(s.outcome?.termination) {
        val t = s.outcome?.termination ?: return@LaunchedEffect
        if (!endedAtStart && t != Termination.CHECKMATE && t != Termination.STALEMATE) sounds.play(BoardSound.GameEnd)
    }

    PageBackground {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp)) {
                Spacer(Modifier.height(6.dp))
                MatchTopBar(s.coachLevel.label, s.opening, onLeave) { menu = true }
                Spacer(Modifier.height(6.dp))
                val oppSide = s.playerSide.opposite
                PlayerPlate(
                    portrait = CmImages.portrait(s.opponent.id),
                    name = s.opponent.name,
                    detail = if (s.thinking) "thinking…" else "${s.opponent.rating}",
                    side = oppSide,
                    material = material,
                    clockMs = s.clock?.of(oppSide),
                    active = s.clock?.running == oppSide,
                )
                MoveStrip(s.sans, s.held?.san, Modifier.padding(vertical = 4.dp))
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
                            // No fillMaxWidth: the board stays square inside whatever height is left around the coach.
                            modifier = Modifier.widthIn(max = 560.dp),
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                PlayerPlate(
                    portrait = CmImages.player,
                    name = "You",
                    detail = "${s.playerRating}",
                    side = s.playerSide,
                    material = material,
                    clockMs = s.clock?.of(s.playerSide),
                    active = s.clock?.running == s.playerSide,
                )
                Spacer(Modifier.height(4.dp))
                CoachRow(s.prefs.persona, s.coach, s.checking != null, onCoach, onAskCoach)
                Spacer(Modifier.height(8.dp))
            }
            val context = LocalContext.current
            val can3d = remember { FilamentStageFactory.supported(context) }
            val in3d = s.prefs.boardStyle == BoardStyle.THREE_D && can3d
            val confirming = s.confirming
            if (confirming != null) {
                Box(Modifier.padding(horizontal = 12.dp)) {
                    ConfirmBar(app.chessmind.chess.San.of(s.game.position, confirming), onConfirm, onCancelConfirm)
                }
            } else {
                MatchTabs(
                    onTakeBack = onTakeBack,
                    onHint = onHint,
                    viewLabel = if (in3d) "2D" else "3D",
                    onView = { if (can3d) onView() else onSay("The 3D stage can’t run on this device, so you’re on the 2D board.") },
                    onMoves = { moves = true },
                )
            }
        }

        if (menu) {
            MoreMenu(
                canClaimDraw = s.canClaimDraw,
                onDraw = { menu = false; onOfferDraw() },
                onClaim = { menu = false; onClaimDraw() },
                onFlip = { menu = false; onFlip() },
                onResign = { menu = false; confirmResign = true },
                onClose = { menu = false },
            )
        }
        if (confirmResign) {
            ConfirmResign(s.opponent.firstName, onConfirm = { confirmResign = false; onResign() }, onCancel = { confirmResign = false })
        }

        s.engineProblem?.let { EngineProblem(it, onLeave) }

        Toast(s.message, onMessageShown, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 64.dp))

        AnimatedVisibility(s.phase == MatchPhase.VERSUS || s.phase == MatchPhase.LOADING, enter = fadeIn(), exit = fadeOut(tween(400))) {
            Versus(s, accent)
        }
        AnimatedVisibility(s.phase == MatchPhase.OVER, enter = fadeIn(tween(500)), exit = fadeOut()) {
            GameOver(s, accent, onRematch, onNewOpponent, onHome, onReview = onReview, onEarlier = { moves = true })
        }
        // Over the board, and over the result too: that's where "play from an earlier move" opens it.
        if (moves) {
            Box(Modifier.fillMaxSize().zIndex(16f)) {
                MovesPanel(s, onPlayFrom = { moves = false; onPlayFrom(it) }, onOpenVersion = { moves = false; onOpenVersion(it) }, onClose = { moves = false })
            }
        }
    }
}

// ---- Pieces of the match screen ---------------------------------------------------------------------------------------

private val TextStyle12Mono get() = CmType.Number.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium)

@Composable
private fun ConfirmBar(san: String, onConfirm: () -> Unit, onCancel: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextAction("Cancel", onCancel)
        PrimaryButton("Play $san", onConfirm, Modifier.weight(1f))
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
                if (bold) pop() else pushStyle(SpanStyle(fontWeight = FontWeight.ExtraBold, color = CmColors.Text))
                bold = !bold
            }
            "[c]" -> pushStyle(SpanStyle(color = CmColors.Warn, fontWeight = FontWeight.Bold))
            "[g]" -> pushStyle(SpanStyle(color = CmColors.Good, fontWeight = FontWeight.Bold))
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
        PrimaryButton("Resign", onConfirm)
        TextAction("Keep playing", onCancel, Modifier.fillMaxWidth())
    }
}

@Composable
private fun BoxScope.MovesPanel(
    s: MatchUiState,
    onPlayFrom: (Int) -> Unit,
    onOpenVersion: (GameRecord) -> Unit,
    onClose: () -> Unit,
) {
    var selected by rememberSaveable(s.gameId) { mutableStateOf<Int?>(null) }
    Scrim(onClose)
    GlassCard(
        Modifier.align(Alignment.BottomCenter).zIndex(9f).navigationBarsPadding().padding(10.dp).fillMaxWidth(),
        radius = 28.dp,
        padding = androidx.compose.foundation.layout.PaddingValues(18.dp),
    ) {
        Text("Moves", style = CmType.display(28))
        if (s.sans.isEmpty()) {
            Text("No moves yet.", style = CmType.Lead)
        } else {
            Column(Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState())) {
                s.sans.indices.chunked(2).forEachIndexed { number, pair ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("${number + 1}.", style = TextStyle12Mono.copy(fontSize = 14.sp, color = CmColors.Dim), modifier = Modifier.width(36.dp))
                        repeat(2) { column ->
                            val ply = pair.getOrNull(column)
                            Box(
                                Modifier
                                    .weight(1f)
                                    .height(34.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (ply != null && ply == selected) CmColors.Fill else Color.Transparent)
                                    .then(if (ply != null) Modifier.clickable(role = Role.Button) { selected = ply } else Modifier)
                                    .padding(horizontal = 8.dp),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                Text(ply?.let { s.sans[it] }.orEmpty(), style = TextStyle12Mono.copy(fontSize = 14.sp, color = CmColors.Text))
                            }
                        }
                    }
                }
            }
            val move = selected?.takeIf { it < s.game.plyCount }
            val point = move?.let { s.game.branchPoint(it, s.playerSide) }
            if (move != null && point != null && s.game.canBranchAt(point, s.outcome != null)) {
                val name = "${move / 2 + 1}${if (move % 2 == 0) "." else "…"} ${s.sans[move]}"
                PrimaryButton(if (point == move) "Play differently from $name" else "Play on from $name", { onPlayFrom(point) })
            } else {
                Text(
                    if (move == null) "Tap a move to play it differently." else "There’s nothing to play from there.",
                    style = CmType.Small,
                )
            }
        }
        if (s.versions.size > 1) {
            Text("Versions", style = CmType.Strong.copy(fontSize = 13.sp, color = CmColors.Dim))
            Column(Modifier.heightIn(max = 160.dp).verticalScroll(rememberScrollState())) {
                s.versions.forEach { v -> VersionRow(v, current = v.id == s.gameId) { onOpenVersion(v) } }
            }
        }
        TextAction("Close", onClose, Modifier.fillMaxWidth())
    }
}

@Composable
private fun VersionRow(v: GameRecord, current: Boolean, onClick: () -> Unit) {
    val moves = (v.moves.size + 1) / 2
    val state = when (v.outcome) {
        Outcome.WIN -> "you won"
        Outcome.LOSS -> "you lost"
        Outcome.DRAW -> "draw"
        null -> "in progress"
    }
    Row(
        Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (current) CmColors.Fill else Color.Transparent)
            .then(if (current) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick))
            .padding(horizontal = 10.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(v.versionLabel, style = CmType.Strong.copy(fontSize = 14.sp), modifier = Modifier.weight(1f))
        Text(if (current) "on the board" else "$moves move${if (moves == 1) "" else "s"} · $state", style = CmType.Small)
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
        PrimaryButton("Leave the match", onLeave)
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
                .background(CmColors.Raised)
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
            .background(CmColors.Bg)
            .clickable(remember { MutableInteractionSource() }, indication = null) {},
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
            VersusPlayer(CmImages.player, s.playerName, "${s.playerRating}", Modifier.offset(x = (-140 * (1 - go.value)).dp).alpha(go.value))
            Text(
                "versus",
                style = CmType.display(44).copy(fontStyle = FontStyle.Italic, color = CmColors.Primary),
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
        }
    }
}

@Composable
private fun VersusPlayer(portrait: Int, name: String, sub: String, modifier: Modifier, ring: Color = CmColors.Line) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Image(
            painterResource(portrait), null, contentScale = ContentScale.Crop,
            modifier = Modifier.size(132.dp).clip(RoundedCornerShape(38.dp)).background(CmColors.Raised)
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
    onEarlier: () -> Unit,
) {
    val o = s.outcome ?: return
    val title = when (o.forPlayer) {
        Outcome.WIN -> "You won"
        Outcome.LOSS -> "${s.opponent.firstName} wins"
        Outcome.DRAW -> "Draw"
    }
    val moveNo = (s.game.plyCount + 1) / 2
    PageBackground(modifier = Modifier.zIndex(15f)) {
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
                        Text("“$quote”", style = CmType.Body.copy(fontFamily = CmFonts.Sans, fontStyle = FontStyle.Italic, fontSize = 17.sp, lineHeight = 22.sp))
                    }
                }
            }
            GlassCard(Modifier.fillMaxWidth(), padding = androidx.compose.foundation.layout.PaddingValues(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CoachOrb(20.dp)
                    Text("One thing from this game", style = CmType.Strong.copy(fontSize = 13.sp, color = CmColors.Good))
                }
                Text(s.lesson, style = CmType.Body.copy(fontSize = 15.sp, lineHeight = 22.sp))
            }
            if (s.reflecting || s.reflection != null) {
                GlassCard(Modifier.fillMaxWidth(), padding = androidx.compose.foundation.layout.PaddingValues(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CoachOrb(20.dp)
                        Text("Coach’s take", style = CmType.Strong.copy(fontSize = 13.sp, color = CmColors.Good))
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
            PrimaryButton("Review the game", onReview)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LineButton("Rematch", onRematch, Modifier.weight(1f).height(50.dp), tone = CmColors.Text)
                LineButton("New opponent", onNewOpponent, Modifier.weight(1f).height(50.dp), tone = CmColors.Text)
            }
            TextAction("Play from an earlier move", onEarlier, Modifier.fillMaxWidth())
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
