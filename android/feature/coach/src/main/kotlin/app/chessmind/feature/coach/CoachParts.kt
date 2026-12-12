package app.chessmind.feature.coach

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.chessmind.designsystem.CmColors
import app.chessmind.designsystem.CmType

/** Gold for a strength, coral for what's being worked on, ivory in between (prototype radar colours). */
internal fun scoreColor(score: Int): Color = when {
    score >= 60 -> CmColors.Gold
    score < 45 -> CmColors.Coral
    else -> CmColors.Text
}

internal fun scoreWord(score: Int): String = when {
    score >= 60 -> "Strength"
    score < 45 -> "Working on"
    else -> "Steady"
}

/** Section heading (prototype `.sec > h3` with its `small`). */
@Composable
internal fun Section(title: String, sub: String? = null, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.padding(start = 4.dp, top = 6.dp)) {
            Text(title, style = CmType.Strong.copy(fontSize = 16.sp, fontWeight = FontWeight.ExtraBold))
            sub?.let { Text(it, style = CmType.Small.copy(fontWeight = FontWeight.SemiBold, color = CmColors.Dim), modifier = Modifier.padding(top = 2.dp)) }
        }
        content()
    }
}

/** The goal pips (prototype `.goalpips`): emerald and glowing for each clean game. */
@Composable
internal fun GoalPips(count: Int, done: Int, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().semantics { contentDescription = "$done of $count" }, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(count) { i ->
            val on = i < done
            Box(
                Modifier
                    .weight(1f)
                    .height(8.dp)
                    .drawBehind {
                        if (on) drawRoundRect(CmColors.Emerald.copy(alpha = 0.25f), topLeft = Offset(-3.dp.toPx(), -3.dp.toPx()), size = size.copy(size.width + 6.dp.toPx(), size.height + 6.dp.toPx()), cornerRadius = androidx.compose.ui.geometry.CornerRadius(7.dp.toPx()))
                    }
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (on) CmColors.Emerald else Color.White.copy(alpha = 0.1f)),
            )
        }
    }
}

/** A score ring (prototype `ring()`), 0–100. */
@Composable
internal fun ScoreRing(score: Int, color: Color, size: Dp = 96.dp) {
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val w = 8.dp.toPx()
            val inset = w / 2 + 4.dp.toPx()
            val arc = androidx.compose.ui.geometry.Size(this.size.width - inset * 2, this.size.height - inset * 2)
            drawArc(Color.White.copy(alpha = 0.08f), 0f, 360f, false, Offset(inset, inset), arc, style = Stroke(w))
            drawArc(color.copy(alpha = 0.25f), -90f, 3.6f * score, false, Offset(inset, inset), arc, style = Stroke(w * 2f, cap = StrokeCap.Round))
            drawArc(color, -90f, 3.6f * score, false, Offset(inset, inset), arc, style = Stroke(w, cap = StrokeCap.Round))
        }
        Text("$score", style = CmType.Number.copy(fontSize = 24.sp))
    }
}

/** Bar chart (prototype `.bars`): the newest bar is bright. */
@Composable
internal fun Bars(values: List<Double>, color: Color, modifier: Modifier = Modifier, height: Dp = 96.dp, description: String) {
    val max = (values.maxOrNull() ?: 0.0).coerceAtLeast(1.0)
    Row(
        modifier.fillMaxWidth().height(height).semantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        values.forEachIndexed { i, v ->
            val now = i == values.lastIndex
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .height((height * (v / max).toFloat()).coerceAtLeast(4.dp))
                    .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 2.dp, bottomEnd = 2.dp))
                    .background(if (now) color else color.copy(alpha = 0.45f)),
            )
        }
    }
}

/** A small bold kicker line (prototype `.kk`). */
@Composable
internal fun Kk(text: String, color: Color = CmColors.Muted, modifier: Modifier = Modifier) {
    Text(text, style = CmType.Kicker.copy(color = color), modifier = modifier)
}
