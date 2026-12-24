package app.chessmind.feature.match

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.chessmind.chess.PieceType
import app.chessmind.chess.Side
import app.chessmind.chess.review.MoveQuality
import app.chessmind.designsystem.CmColors
import app.chessmind.designsystem.CmIcons
import app.chessmind.designsystem.CmImages
import app.chessmind.designsystem.CmType
import app.chessmind.designsystem.CoachButton
import app.chessmind.designsystem.CoachMood
import app.chessmind.designsystem.GlassIconButton
import app.chessmind.designsystem.LineButton
import app.chessmind.designsystem.TextAction
import app.chessmind.model.CoachPersona
import kotlinx.coroutines.delay

// ---- Top bar -----------------------------------------------------------------------------------------------------------

/** Leave, what is being played (level, then the opening once it has a name), and the game menu. */
@Composable
internal fun MatchTopBar(level: String, opening: String?, onLeave: () -> Unit, onMenu: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        GlassIconButton(CmIcons.ChevronDown, "Leave match (saved)", onLeave)
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Coached · $level", style = CmType.Small.copy(fontSize = 11.5.sp, color = CmColors.Dim), maxLines = 1)
            Text(opening ?: "Your game", style = CmType.Strong.copy(fontSize = 15.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        GlassIconButton(CmIcons.More, "Game menu", onMenu)
    }
}

// ---- Players -----------------------------------------------------------------------------------------------------------

private val Grayscale = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

/** One player: face, name, what they have taken (and by how much they're ahead), and their clock. */
@Composable
internal fun PlayerPlate(
    portrait: Int,
    name: String,
    detail: String,
    /** The side this player plays: the pieces they took are the other colour. */
    side: Side,
    material: Material,
    clockMs: Long?,
    active: Boolean,
) {
    Row(
        Modifier.fillMaxWidth().height(48.dp).semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Image(
            painterResource(portrait), null, contentScale = ContentScale.Crop, colorFilter = Grayscale,
            modifier = Modifier
                .size(38.dp)
                .border(if (active) 2.dp else 1.dp, if (active) CmColors.Text else CmColors.Line, CircleShape)
                .padding(if (active) 3.dp else 1.dp)
                .clip(CircleShape)
                .background(CmColors.Raised),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(name, style = CmType.Strong.copy(fontSize = 14.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(detail, style = CmType.Small.copy(fontSize = 12.sp, color = CmColors.Dim), maxLines = 1)
            }
            TakenRow(material.takenBy(side), side.opposite, material.lead(side))
        }
        if (clockMs != null) Clock(clockMs, active)
    }
}

/** The captured pieces, like kinds overlapping, then "+N" for the side that is ahead. */
@Composable
private fun TakenRow(taken: List<PieceType>, colour: Side, lead: Int) {
    val words = taken.groupingBy { it }.eachCount().entries.joinToString(", ") { (type, n) -> "$n ${type.name.lowercase()}" }
    Row(
        Modifier.height(18.dp).semantics {
            if (taken.isNotEmpty() || lead > 0) contentDescription = "Captured: ${words.ifEmpty { "nothing" }}${if (lead > 0) ", $lead ahead" else ""}"
        },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        taken.groupBy { it }.forEach { (type, group) ->
            Row(horizontalArrangement = Arrangement.spacedBy((-9).dp)) {
                repeat(group.size) {
                    Image(
                        painterResource(CmImages.piece("${if (colour == Side.WHITE) "w" else "b"}${type.letter.uppercaseChar()}")), null,
                        // Silhouettes: they read the same on light and dark, whichever colour was taken.
                        colorFilter = ColorFilter.tint(CmColors.Muted),
                        modifier = Modifier.size(17.dp),
                    )
                }
            }
        }
        if (lead > 0) {
            Text(
                "+$lead",
                style = CmType.Number.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Bold),
                modifier = Modifier.clip(CircleShape).background(CmColors.Fill).padding(horizontal = 6.dp),
            )
        }
    }
}

@Composable
private fun Clock(ms: Long, on: Boolean) {
    val low = on && ms < 10_000
    Text(
        formatClock(ms),
        style = CmType.Number.copy(
            fontSize = 19.sp,
            color = when {
                low -> CmColors.Bg
                on -> CmColors.OnPrimary
                else -> CmColors.Dim
            },
        ),
        textAlign = TextAlign.Center,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(
                when {
                    low -> CmColors.Warn
                    on -> CmColors.Primary
                    else -> CmColors.Fill2
                },
            )
            .widthIn(min = 70.dp)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    )
}

internal fun formatClock(ms: Long): String {
    if (ms < 10_000) return "0:%02d.%d".format(ms / 1000, (ms % 1000) / 100)
    val total = (ms + 999) / 1000
    return "%d:%02d".format(total / 60, total % 60)
}

// ---- Moves --------------------------------------------------------------------------------------------------------------

/** The game so far on one line, scrolled to the latest. A held move shows at the end until the player decides. */
@Composable
internal fun MoveStrip(sans: List<String>, held: String?, modifier: Modifier = Modifier) {
    val all = if (held != null) sans + "$held?" else sans
    val scroll = rememberScrollState()
    LaunchedEffect(all.size, scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
    Row(
        modifier.fillMaxWidth().height(24.dp).horizontalScroll(scroll),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        all.forEachIndexed { ply, san ->
            val last = ply == all.lastIndex
            val isHeld = held != null && last
            Text(
                if (ply % 2 == 0) "${ply / 2 + 1}. $san" else san,
                style = CmType.Number.copy(
                    fontSize = 13.sp,
                    fontWeight = if (last) FontWeight.SemiBold else FontWeight.Normal,
                    color = when {
                        isHeld -> CmColors.Warn
                        last -> CmColors.Text
                        else -> CmColors.Muted
                    },
                ),
                maxLines = 1,
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(if (last) CmColors.Fill else androidx.compose.ui.graphics.Color.Transparent)
                    .padding(horizontal = 7.dp, vertical = 2.dp),
            )
        }
    }
}

// ---- The coach ----------------------------------------------------------------------------------------------------------

/**
 * The coach, sitting beside the board: always there, quiet unless there is something to say. Tapping the owl brings back
 * the last remark, or asks for a hint.
 */
@Composable
internal fun CoachRow(
    persona: CoachPersona,
    panel: CoachPanel?,
    thinking: Boolean,
    onAct: (CoachAct) -> Unit,
    onAsk: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 112.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        CoachFigure(
            persona = persona,
            mood = panel?.mood ?: if (thinking) CoachMood.THINKING else CoachMood.CALM,
            speech = panel?.text,
            onClick = onAsk,
        )
        if (panel != null) CoachBubble(persona, panel, onAct, Modifier.weight(1f))
    }
}

/** The owl, from pre-rendered frames: it breathes, blinks, mouths a new remark and wears the mood of it. */
@Composable
private fun CoachFigure(persona: CoachPersona, mood: CoachMood, speech: String?, onClick: () -> Unit) {
    var blinking by remember { mutableStateOf(false) }
    var talking by remember { mutableStateOf(false) }
    LaunchedEffect(persona) {
        while (true) {
            delay(3_600)
            blinking = true
            delay(130)
            blinking = false
        }
    }
    LaunchedEffect(speech) {
        if (speech != null) {
            repeat((speech.length / 16).coerceIn(3, 9)) {
                talking = true
                delay(140)
                talking = false
                delay(110)
            }
        }
        talking = false
    }
    val breath by rememberInfiniteTransition(label = "breath")
        .animateFloat(1f, 1.015f, infiniteRepeatable(tween(2_400), RepeatMode.Reverse), label = "breath")
    val frame = when {
        talking -> CoachMood.TALK
        blinking -> CoachMood.BLINK
        else -> mood
    }
    Image(
        painterResource(CmImages.coach(persona, frame)), null,
        contentScale = ContentScale.Fit,
        modifier = Modifier
            .size(width = 88.dp, height = 108.dp)
            .graphicsLayer {
                scaleY = breath
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f)
            }
            .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "Ask ${persona.label}" },
    )
}

@Composable
private fun CoachBubble(persona: CoachPersona, panel: CoachPanel, onAct: (CoachAct) -> Unit, modifier: Modifier) {
    val shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 6.dp)
    val alarm = panel.kicker == "Held move" || panel.kicker == "That cost you"
    Column(
        modifier
            .heightIn(max = 320.dp)
            .clip(shape)
            .background(CmColors.Surface)
            .border(if (alarm) 1.5.dp else 1.dp, if (alarm) CmColors.Warn else CmColors.Line, shape)
            .verticalScroll(rememberScrollState())
            .padding(start = 13.dp, end = 13.dp, top = 10.dp, bottom = 11.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(persona.label, style = CmType.Strong.copy(fontSize = 12.5.sp))
            panel.quality?.let { QualityChip(it) }
            Spacer(Modifier.weight(1f))
            Text(panel.kicker, style = CmType.Small.copy(fontSize = 12.sp, color = if (alarm) CmColors.Warn else CmColors.Dim), maxLines = 1)
            if (panel.passive) {
                Box(
                    Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Button) { onAct(CoachAct.DISMISS) }
                        .semantics { contentDescription = "Close" },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(CmIcons.Close, null, tint = CmColors.Dim, modifier = Modifier.size(14.dp))
                }
            }
        }
        panel.step?.let { StepPills(it) }
        Text(coachText(panel.text), style = CmType.Body.copy(fontSize = 14.5.sp, lineHeight = 21.sp, color = CmColors.Text))
        panel.rows.forEach { CandidateRowView(it) }
        when {
            panel.aiBusy -> AiThinking()
            panel.aiText != null -> Text(
                coachText(panel.aiText),
                style = CmType.Body.copy(fontSize = 13.5.sp, lineHeight = 20.sp, color = CmColors.Muted),
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(CmColors.Fill2).padding(horizontal = 10.dp, vertical = 8.dp),
            )
        }
        if (panel.habit) {
            Text("✓ Scan · ✓ Candidates · ✓ Check", style = CmType.Strong.copy(fontSize = 12.5.sp, color = CmColors.Good))
        }
        // A remark is closed with its ×; "Got it" would say the same thing twice.
        val buttons = panel.actions.filter { !(panel.passive && it.act == CoachAct.DISMISS) }
        if (buttons.isNotEmpty()) BubbleActions(buttons, onAct)
    }
}

/** Buttons side by side when there are two; stacked rows when there are more, so no label is squeezed. */
@Composable
private fun BubbleActions(buttons: List<app.chessmind.feature.match.CoachButton>, onAct: (CoachAct) -> Unit) {
    val main = buttons.filter { !it.quiet }
    val quiet = buttons.filter { it.quiet }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (main.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                main.forEach { b ->
                    if (b.primary) CoachButton(b.label, { onAct(b.act) }, Modifier.weight(1f))
                    else LineButton(b.label, { onAct(b.act) }, Modifier.weight(1f))
                }
            }
        }
        if (quiet.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                quiet.forEach { b -> TextAction(b.label, { onAct(b.act) }, Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun QualityChip(quality: MoveQuality) {
    val bad = quality != MoveQuality.GREAT
    val glyph = when (quality) {
        MoveQuality.BLUNDER -> "??"
        MoveQuality.MISTAKE -> "?"
        MoveQuality.INACCURACY -> "?!"
        MoveQuality.GREAT -> "!"
        else -> "×"
    }
    val tone = if (bad) CmColors.Warn else CmColors.Good
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.size(17.dp).clip(CircleShape).background(tone), contentAlignment = Alignment.Center) {
            Text(glyph, style = CmType.Strong.copy(fontSize = 9.sp, lineHeight = 9.sp, color = CmColors.Bg))
        }
        Text(quality.label, style = CmType.Strong.copy(fontSize = 12.sp, color = tone), maxLines = 1)
    }
}

@Composable
internal fun AiThinking() {
    val t = rememberInfiniteTransition(label = "ai")
    val a by t.animateFloat(0.35f, 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "pulse")
    Text("The coach is putting it into words…", style = CmType.Small.copy(color = CmColors.Muted), modifier = Modifier.alpha(a))
}

@Composable
private fun StepPills(current: ThinkStep) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
        ThinkStep.entries.forEach { step ->
            val done = step.ordinal < current.ordinal || current == ThinkStep.COMMIT
            val on = step == current
            Text(
                (if (done && !on) "✓ " else "") + step.label,
                style = CmType.Label.copy(
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = when {
                        on -> CmColors.OnPrimary
                        done -> CmColors.Good
                        else -> CmColors.Dim
                    },
                ),
                modifier = Modifier.clip(CircleShape).background(if (on) CmColors.Primary else CmColors.Fill2).padding(horizontal = 7.dp, vertical = 3.dp),
            )
        }
    }
}

@Composable
private fun CandidateRowView(row: CandidateRow) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(CmColors.Fill2)
            .padding(horizontal = 10.dp, vertical = 7.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(row.san, style = CmType.Number.copy(fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold), modifier = Modifier.widthIn(min = 40.dp))
        Text(
            (if (row.ok) "✓ " else "✗ ") + row.verdict,
            style = CmType.Body.copy(fontSize = 13.sp, color = if (row.ok) CmColors.Good else CmColors.Warn),
        )
    }
}

// ---- Tab bar ------------------------------------------------------------------------------------------------------------

@Composable
internal fun MatchTabs(onTakeBack: () -> Unit, onHint: () -> Unit, viewLabel: String, onView: () -> Unit, onMoves: () -> Unit) {
    Column {
        Box(Modifier.fillMaxWidth().height(1.dp).background(CmColors.Line))
        Row(Modifier.fillMaxWidth().height(56.dp)) {
            Tab("Takeback", CmIcons.Takeback, onTakeBack)
            Tab("Hint", CmIcons.Coach, onHint)
            Tab(viewLabel, CmIcons.Layers, onView, description = "Switch to the $viewLabel board")
            Tab("Moves", CmIcons.Moves, onMoves)
        }
    }
}

@Composable
private fun RowScope.Tab(label: String, icon: ImageVector, onClick: () -> Unit, description: String = label) {
    Column(
        Modifier
            .weight(1f)
            .fillMaxSize()
            .clickable(role = Role.Button, onClickLabel = description, onClick = onClick)
            .semantics { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, tint = CmColors.Muted, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(3.dp))
        Text(label, style = CmType.Label.copy(fontSize = 10.5.sp))
    }
}
