package app.chessmind.feature.coach

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.chessmind.board.Board2D
import app.chessmind.board.BoardArrow
import app.chessmind.board.MarkKind
import app.chessmind.board.SquareMark
import app.chessmind.board3d.Board3D
import app.chessmind.board3d.FilamentStageFactory
import app.chessmind.chess.Move
import app.chessmind.chess.San
import app.chessmind.designsystem.CmColors
import app.chessmind.designsystem.CmIcons
import app.chessmind.designsystem.CmType
import app.chessmind.designsystem.CoachButton
import app.chessmind.designsystem.CoachOrb
import app.chessmind.designsystem.EmptyState
import app.chessmind.designsystem.GlassIconButton
import app.chessmind.designsystem.GoldButton
import app.chessmind.designsystem.SpotBackground
import app.chessmind.designsystem.TextAction
import app.chessmind.model.BoardStyle
import kotlinx.coroutines.delay

@Composable
fun ThinkScreen(onBack: () -> Unit, viewModel: ThinkViewModel = hiltViewModel()) {
    val s by viewModel.state.collectAsStateWithLifecycle()
    ThinkContent(
        s = s,
        onBack = onBack,
        actions = ThinkActions(
            tap = viewModel::tap, reveal = viewModel::reveal, toCandidates = viewModel::toCandidates,
            candidate = viewModel::candidate, removeCandidate = viewModel::removeCandidate, check = viewModel::check,
            commit = viewModel::commit, again = viewModel::again, next = viewModel::next,
            view = viewModel::toggleBoardStyle, say = viewModel::say, messageShown = viewModel::messageShown,
        ),
    )
}

class ThinkActions(
    val tap: (Int) -> Unit = {},
    val reveal: () -> Unit = {},
    val toCandidates: () -> Unit = {},
    val candidate: (Move) -> Unit = {},
    val removeCandidate: (Move) -> Unit = {},
    val check: () -> Unit = {},
    val commit: () -> Unit = {},
    val again: () -> Unit = {},
    val next: () -> Unit = {},
    val view: () -> Unit = {},
    val say: (String) -> Unit = {},
    val messageShown: () -> Unit = {},
)

/** Think it through (prototype `#revisit`): Scan, Candidates, Check, Commit on a position from the player's games. */
@Composable
fun ThinkContent(s: ThinkUiState, onBack: () -> Unit, actions: ThinkActions) {
    val context = LocalContext.current
    val can3d = remember { FilamentStageFactory.supported(context) }
    SpotBackground(spot = CmColors.Emerald.copy(alpha = 0.10f)) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            val title = if (s.queue.size > 1) "Think it through · ${s.index + 1} of ${s.queue.size}" else "Think it through"
            TopBar(title, onBack) {
                GlassIconButton(
                    CmIcons.Layers,
                    if (s.prefs.boardStyle == BoardStyle.THREE_D) "Switch to the 2D board" else "Switch to the 3D board",
                    { if (can3d) actions.view() else actions.say("The 3D stage can’t run on this device, so you’re on the 2D board.") },
                )
            }
            val position = s.position
            if (!s.loading && (s.queue.isEmpty() || position == null)) {
                EmptyState(
                    title = "Nothing to think through yet",
                    body = "Save a moment from a game review, or play a few games and I’ll pick positions from them for you.",
                    art = { CoachOrb(84.dp) },
                    action = { GoldButton("Back", onBack) },
                )
                return@Column
            }
            if (position == null) return@Column

            Steps(s.step, Modifier.padding(horizontal = 16.dp))
            Text(s.context, style = CmType.Small.copy(fontSize = 13.sp), modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))

            Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
                val marks = buildList {
                    if (s.step == DrillStep.SCAN) s.found.forEach { add(SquareMark(it, MarkKind.Threat)) }
                }
                val arrows = buildList {
                    when (s.step) {
                        DrillStep.CANDIDATES -> s.candidates.forEach { add(BoardArrow(it.from, it.to, MarkKind.Selected)) }
                        DrillStep.CHECK -> {
                            s.checks.forEach { c ->
                                add(BoardArrow(c.move.from, c.move.to, if (c.ok) MarkKind.Support else MarkKind.Threat))
                                c.reply?.let { add(BoardArrow(it.from, it.to, MarkKind.Threat)) }
                            }
                            if (s.checks.isNotEmpty() && s.checks.none { it.ok }) s.best?.let { add(BoardArrow(it.from, it.to, MarkKind.Support)) }
                        }
                        else -> {}
                    }
                }
                val shown = s.committed?.let { position.play(it) } ?: position
                val movable = if (s.step == DrillStep.CANDIDATES) s.player else null
                val onTap = if (s.step == DrillStep.SCAN) actions.tap else null
                if (can3d && s.prefs.boardStyle == BoardStyle.THREE_D) {
                    Board3D(
                        position = shown, theme = s.prefs.boardTheme, orientation = s.player, marks = marks, arrows = arrows,
                        showCoordinates = s.prefs.showCoordinates, lastMove = s.committed, movableSide = movable,
                        showLegalMoves = s.prefs.showLegalMoves, onMove = actions.candidate, onTapSquare = onTap, callout = s.callout,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Board2D(
                        position = shown, theme = s.prefs.boardTheme, orientation = s.player, marks = marks, arrows = arrows,
                        showCoordinates = s.prefs.showCoordinates, lastMove = s.committed, movableSide = movable,
                        showLegalMoves = s.prefs.showLegalMoves, onMove = actions.candidate, onTapSquare = onTap, callout = s.callout,
                        modifier = Modifier.widthIn(max = 560.dp),
                    )
                }
            }
            Panel(s, onBack, actions)
        }
        ThinkToast(s.message, actions.messageShown, Modifier.align(Alignment.TopCenter).padding(top = 90.dp))
    }
}

@Composable
private fun Steps(step: DrillStep, modifier: Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        DrillStep.entries.forEach { st ->
            val on = st == step
            val did = st.ordinal < step.ordinal
            val shape = RoundedCornerShape(10.dp)
            Box(
                Modifier
                    .weight(1f)
                    .height(30.dp)
                    .clip(shape)
                    .background(if (on) CmColors.Emerald.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.04f))
                    .border(1.dp, if (on) CmColors.Emerald.copy(alpha = 0.45f) else CmColors.Line, shape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    st.label,
                    style = CmType.Label.copy(
                        fontSize = 12.sp,
                        color = when {
                            on -> Color(0xFFCFF7EA)
                            did -> CmColors.Emerald
                            else -> CmColors.Dim
                        },
                    ),
                )
            }
        }
    }
}

@Composable
private fun Panel(s: ThinkUiState, onBack: () -> Unit, actions: ThinkActions) {
    val shape = RoundedCornerShape(28.dp)
    Column(
        Modifier
            .padding(10.dp)
            .fillMaxWidth()
            .heightIn(min = 190.dp)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xCC0E221C), Color(0xE00A1012))))
            .border(1.dp, CmColors.Emerald.copy(alpha = 0.22f), shape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CoachOrb(20.dp, animate = s.checking)
            Text("Step ${s.step.ordinal + 1} · ${s.step.label}", style = CmType.Strong.copy(fontSize = 13.sp, color = CmColors.EmeraldText))
        }
        Text(s.text, style = CmType.Body.copy(lineHeight = 22.sp), modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        val position = s.position
        when (s.step) {
            DrillStep.CANDIDATES -> if (position != null) s.candidates.forEach { m ->
                CandidateLine(San.of(position, m), "candidate · tap to remove", null) { actions.removeCandidate(m) }
            }
            DrillStep.CHECK -> s.checks.forEach { c ->
                val note = when {
                    c.ok -> "Holds up"
                    c.replySan != null && c.loses != null -> "After …${c.replySan} you lose the ${c.loses.name.lowercase()}"
                    c.replySan != null -> "After …${c.replySan} you’re worse"
                    else -> "You’re worse"
                }
                CandidateLine(c.san, note, c.ok, null)
            }
            DrillStep.COMMIT -> CandidateLine(null, "✓ Scan · ✓ Candidates · ✓ Check", true, null)
            else -> {}
        }
        Spacer(Modifier.weight(1f, fill = false))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            when (s.step) {
                DrillStep.SCAN -> {
                    CoachButton("Next: candidates", actions.toCandidates, Modifier.weight(1f), enabled = s.scanDone)
                    if (!s.scanDone) TextAction("Show me", actions.reveal)
                }
                DrillStep.CANDIDATES -> CoachButton(
                    if (s.candidates.size > 1) "Check both" else "Check it",
                    actions.check,
                    Modifier.weight(1f),
                    enabled = s.candidates.isNotEmpty(),
                )
                DrillStep.CHECK -> {
                    val pick = s.pick
                    if (!s.checking && pick != null && position != null) CoachButton("Play ${San.of(position, pick)}", actions.commit, Modifier.weight(1f))
                    TextAction("Start again", actions.again)
                }
                DrillStep.COMMIT -> {
                    if (s.index + 1 < s.queue.size) CoachButton("Next position", actions.next, Modifier.weight(1f))
                    TextAction("Done", onBack)
                }
            }
        }
    }
}

@Composable
private fun CandidateLine(san: String?, note: String, ok: Boolean?, onClick: (() -> Unit)?) {
    val shape = RoundedCornerShape(14.dp)
    val border = when (ok) {
        true -> CmColors.Emerald.copy(alpha = 0.4f)
        false -> CmColors.Coral.copy(alpha = 0.45f)
        null -> CmColors.Line
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color.White.copy(alpha = 0.04f))
            .border(1.dp, border, shape)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        san?.let { Text(it, style = CmType.Number.copy(fontSize = 14.sp)) }
        Text(
            note,
            style = CmType.Body.copy(
                fontSize = 13.5.sp,
                fontWeight = if (ok != null) FontWeight.Bold else FontWeight.Normal,
                color = when (ok) {
                    true -> CmColors.Emerald
                    false -> CmColors.CoralText
                    null -> CmColors.Muted
                },
            ),
        )
    }
}

@Composable
private fun ThinkToast(message: String?, onShown: () -> Unit, modifier: Modifier) {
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
                .padding(horizontal = 16.dp, vertical = 10.dp),
        )
    }
}
