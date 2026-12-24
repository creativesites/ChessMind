package app.chessmind.feature.history

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.chessmind.data.GameRecord
import app.chessmind.data.GameRecord.Outcome
import app.chessmind.designsystem.CmColors
import app.chessmind.designsystem.CmIcons
import app.chessmind.designsystem.CmImages
import app.chessmind.designsystem.CmType
import app.chessmind.designsystem.EmptyState
import app.chessmind.designsystem.GlassCard
import app.chessmind.designsystem.PrimaryButton
import app.chessmind.designsystem.PageTitle
import app.chessmind.designsystem.PageBackground
import app.chessmind.model.Opponents

/** H1: the Games tab (prototype `#history`). */
@Composable
fun GamesScreen(
    onPlayFirst: () -> Unit,
    onResume: (GameRecord) -> Unit,
    onOpen: (GameRecord) -> Unit,
    viewModel: GamesViewModel = hiltViewModel(),
) {
    val s by viewModel.state.collectAsStateWithLifecycle()
    PageBackground {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Spacer(Modifier.height(10.dp))
            PageTitle("Games")
            if (s.loaded && s.all.isEmpty()) {
                EmptyState(
                    title = "Your games will live here",
                    body = "Every game is saved with its replay and key moments, online or not.",
                    art = { Image(painterResource(CmImages.portrait("ada")), null, Modifier.size(110.dp).clip(RoundedCornerShape(32.dp))) },
                    action = { PrimaryButton("Play your first game", onPlayFirst) },
                )
            } else if (s.loaded) {
                Summary(s)
                Chips(s.filter, viewModel::select)
                if (s.shown.isEmpty()) {
                    Text("No games match this filter.", style = CmType.Lead, modifier = Modifier.fillMaxWidth().padding(20.dp))
                }
                s.shown.forEach { g -> GameRow(g, s.accuracy[g.id], onClick = { if (g.isFinished) onOpen(g) else onResume(g) }) }
            }
            Spacer(Modifier.height(110.dp))
        }
    }
}

@Composable
private fun Summary(s: GamesUiState) {
    GlassCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Box(Modifier.size(86.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(86.dp)) {
                    val stroke = 8.dp.toPx()
                    val inset = stroke / 2
                    val arcSize = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke)
                    drawArc(CmColors.wash(0.08f), 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
                    drawArc(CmColors.Good, -90f, 360f * s.scorePercent / 100f, false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
                }
                Text("${s.scorePercent}%", style = CmType.Number.copy(fontSize = 17.sp))
            }
            Column {
                Text("Score", style = CmType.Kicker)
                val n = s.all.size
                Text("$n game${if (n == 1) "" else "s"}", style = CmType.Strong.copy(fontSize = 20.sp))
                Text(
                    buildAnnotatedString {
                        withStyle(SpanStyle(color = CmColors.Good)) { append("${s.wins}W") }
                        append(" · ${s.draws}D · ")
                        withStyle(SpanStyle(color = CmColors.Warn)) { append("${s.losses}L") }
                        val open = s.all.size - s.finished.size
                        if (open > 0) append(" · $open unfinished")
                    },
                    style = CmType.Small.copy(fontSize = 13.sp),
                )
            }
        }
    }
}

@Composable
private fun Chips(selected: GamesFilter, onSelect: (GamesFilter) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        GamesFilter.entries.forEach { f ->
            val on = f == selected
            val shape = RoundedCornerShape(999.dp)
            Box(
                Modifier
                    .height(34.dp)
                    .clip(shape)
                    .background(if (on) CmColors.Primary else CmColors.wash(0.03f))
                    .border(1.dp, if (on) CmColors.Primary else CmColors.Line, shape)
                    .selectable(on, role = Role.Tab) { onSelect(f) }
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(f.label, style = CmType.Strong.copy(fontSize = 13.sp, color = if (on) CmColors.OnPrimary else CmColors.Muted))
            }
        }
    }
}

@Composable
private fun GameRow(g: GameRecord, accuracy: Int?, onClick: () -> Unit) {
    val o = Opponents.byId(g.opponentId)
    val moves = (g.moves.size + 1) / 2
    val shape = RoundedCornerShape(20.dp)
    val tail = when {
        !g.isFinished -> "in progress"
        accuracy != null -> "$accuracy% accuracy"
        else -> "AI · coached"
    }.let { if (g.isBranch) "${g.versionLabel.lowercase()} · $it" else it }
    val sub = "${relativeDay(g.updatedAt)} · $moves move${if (moves == 1) "" else "s"} · $tail"
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(CmColors.Surface)
            .border(1.dp, CmColors.Line, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = "${o?.name ?: "Opponent"}, ${resultWord(g)}, $sub"
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Image(
            painterResource(CmImages.portrait(g.opponentId)), null, contentScale = ContentScale.Crop,
            modifier = Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)),
        )
        Column(Modifier.weight(1f)) {
            Text(o?.name ?: "Opponent", style = CmType.Strong.copy(fontSize = 14.5.sp))
            Text(sub, style = CmType.Small.copy(fontSize = 12.sp))
        }
        ResultBadge(g)
    }
}

@Composable
private fun ResultBadge(g: GameRecord) {
    val (text, fg, bg) = when (g.outcome) {
        Outcome.WIN -> Triple("W", CmColors.Good, CmColors.Good.copy(alpha = 0.14f))
        Outcome.LOSS -> Triple("L", CmColors.Warn, CmColors.Warn.copy(alpha = 0.14f))
        Outcome.DRAW -> Triple("D", CmColors.Muted, CmColors.wash(0.08f))
        null -> Triple("", CmColors.Primary, CmColors.Primary.copy(alpha = 0.14f))
    }
    Box(Modifier.size(30.dp).clip(RoundedCornerShape(10.dp)).background(bg), contentAlignment = Alignment.Center) {
        if (g.outcome == null) {
            Icon(CmIcons.Forward, null, tint = fg, modifier = Modifier.size(16.dp))
        } else {
            Text(text, style = CmType.Number.copy(fontSize = 13.sp, color = fg))
        }
    }
}

private fun resultWord(g: GameRecord) = when (g.outcome) {
    Outcome.WIN -> "won"
    Outcome.LOSS -> "lost"
    Outcome.DRAW -> "drawn"
    null -> "unfinished, tap to resume"
}

internal fun relativeDay(epochMs: Long, now: Long = System.currentTimeMillis()): String {
    val zone = java.time.ZoneId.systemDefault()
    val day = java.time.Instant.ofEpochMilli(epochMs).atZone(zone).toLocalDate()
    val today = java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val days = java.time.temporal.ChronoUnit.DAYS.between(day, today)
    return when {
        days <= 0L -> "Today"
        days == 1L -> "Yesterday"
        days < 7 -> "$days days ago"
        days < 14 -> "1 week ago"
        days < 35 -> "${days / 7} weeks ago"
        else -> day.format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy"))
    }
}
