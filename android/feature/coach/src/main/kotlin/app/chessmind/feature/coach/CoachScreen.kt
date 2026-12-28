package app.chessmind.feature.coach

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.chessmind.designsystem.CmColors
import app.chessmind.designsystem.CmIcons
import app.chessmind.designsystem.CmType
import app.chessmind.designsystem.CoachButton
import app.chessmind.designsystem.CoachOrb
import app.chessmind.designsystem.EmptyState
import app.chessmind.designsystem.GlassCard
import app.chessmind.designsystem.GlassIconButton
import app.chessmind.designsystem.GoldButton
import app.chessmind.designsystem.LineButton
import app.chessmind.designsystem.PageTitle
import app.chessmind.designsystem.ProgressPips
import app.chessmind.designsystem.SpotBackground
import app.chessmind.review.Insight
import app.chessmind.review.Skill
import app.chessmind.review.SkillMap
import app.chessmind.review.SkillScore
import app.chessmind.review.Skills
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun CoachScreen(
    onPlayCoached: () -> Unit,
    onOpenSettings: () -> Unit,
    onSkill: (Skill) -> Unit = {},
    onProgress: () -> Unit = {},
    onThink: (Skill?) -> Unit = {},
    onLesson: (String) -> Unit = {},
    viewModel: CoachViewModel = hiltViewModel(),
) {
    val s by viewModel.state.collectAsStateWithLifecycle()
    CoachContent(s, onPlayCoached, onOpenSettings, onSkill, onProgress, onThink, onLesson)
}

/** Coach tab (prototype `#coachtab`). Until 3 games are reviewed this is the prototype's empty state. */
@Composable
fun CoachContent(
    s: CoachUiState,
    onPlayCoached: () -> Unit,
    onOpenSettings: () -> Unit,
    onSkill: (Skill) -> Unit,
    onProgress: () -> Unit,
    onThink: (Skill?) -> Unit,
    onLesson: (String) -> Unit = {},
) {
    SpotBackground(spot = CmColors.Emerald.copy(alpha = 0.10f)) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Spacer(Modifier.height(0.dp))
            PageTitle("Coach", Modifier.padding(horizontal = 4.dp)) { GlassIconButton(CmIcons.Settings, "Coaching settings", onOpenSettings) }
            val map = s.map
            if (!s.ready || map == null) {
                val reviewing = s.analysing > 0 && s.finished > s.reviewed
                EmptyState(
                    title = "I’m still getting to know your game",
                    body = if (reviewing) {
                        "Reviewing your games on your phone… ${s.reviewed} of ${minOf(s.finished, Skills.MIN_GAMES)} ready."
                    } else {
                        "Play 3 games and I’ll start to see patterns: what you do well, and what keeps costing you."
                    },
                    art = { CoachOrb(84.dp) },
                    action = {
                        Column {
                            ProgressPips(3, s.reviewed.coerceAtMost(3) - 1, Modifier.width(180.dp).padding(bottom = 18.dp))
                            GoldButton("Play a coached game", onPlayCoached)
                        }
                    },
                )
            } else {
                map.focus?.let { f -> FocusCard(f, s.openDrills, onThink, onPlayCoached) }
                Section("Your skill map", "Built from ${map.games} games. Tap a skill.") {
                    GlassCard(Modifier.fillMaxWidth(), padding = androidx.compose.foundation.layout.PaddingValues(8.dp)) {
                        Radar(map.scores, onSkill, Modifier.fillMaxWidth().height(300.dp))
                    }
                }
                if (map.insights.isNotEmpty()) {
                    Section("What I’ve noticed") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            map.insights.forEach { InsightCard(it) { onSkill(it.skill) } }
                        }
                    }
                }
                ProgressCard(map.games, s.blunders, onProgress)
            }
            Section("Learn an opening", "By playing it, with me beside you.") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    s.lessons.forEach { l -> LessonCard(l) { onLesson(l.id) } }
                }
            }
            Spacer(Modifier.height(110.dp)) // clear of the dock
        }
    }
}

@Composable
private fun LessonCard(l: LessonUi, onClick: () -> Unit) {
    GlassCard(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).clickable(role = Role.Button, onClickLabel = "Learn the ${l.name}", onClick = onClick),
        radius = 22.dp,
        padding = androidx.compose.foundation.layout.PaddingValues(14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(l.name, style = CmType.Strong, modifier = Modifier.weight(1f))
                Kk(if (l.white) "White" else "Black", CmColors.Dim)
            }
            Text(l.blurb, style = CmType.Small)
            if (l.done > 0) Text("${l.done} of ${l.total} lines played through", style = CmType.Small.copy(color = CmColors.EmeraldText))
        }
    }
}

@Composable
private fun FocusCard(f: app.chessmind.review.Focus, openDrills: Int, onThink: (Skill?) -> Unit, onFocusGame: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.linearGradient(listOf(Color(0xB3123026), Color(0xB30C1014))))
            .border(1.dp, CmColors.Emerald.copy(alpha = 0.25f), shape),
    ) {
        CoachOrb(150.dp, Modifier.align(Alignment.TopEnd).offset(x = 30.dp, y = (-30).dp))
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Kk("This week’s focus", CmColors.EmeraldText)
            Text(f.skill.label, style = CmType.display(38))
            Text(
                CoachTabCopy.goal(f.skill, f.clean, f.goalGames, f.windowGames),
                style = CmType.Body.copy(fontSize = 14.5.sp, lineHeight = 21.sp),
                modifier = Modifier.widthIn(max = 250.dp),
            )
            GoalPips(f.windowGames, f.clean)
            Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CoachButton(if (openDrills > 0) "Think it through · $openDrills" else "Think it through", { onThink(f.skill) }, Modifier.weight(1f))
                LineButton("Focus game", onFocusGame)
            }
        }
    }
}

/** The skill map (prototype `#radar`): eight axes, the player's shape in gold, a dot per skill coloured by score. */
@Composable
private fun Radar(scores: List<SkillScore>, onSkill: (Skill) -> Unit, modifier: Modifier) {
    val n = scores.size
    fun point(i: Int, r: Float, cx: Float, cy: Float) =
        Offset(cx + sin(i.toFloat() / n * 2 * PI).toFloat() * r, cy - cos(i.toFloat() / n * 2 * PI).toFloat() * r)
    BoxWithConstraints(modifier) {
        Canvas(Modifier.fillMaxSize()) {
            val cx = size.width / 2
            val cy = size.height / 2
            val r0 = 98.dp.toPx()
            listOf(0.25f, 0.5f, 0.75f, 1f).forEach { k ->
                val p = Path()
                for (i in 0 until n) point(i, r0 * k, cx, cy).let { if (i == 0) p.moveTo(it.x, it.y) else p.lineTo(it.x, it.y) }
                p.close()
                drawPath(p, Color.White.copy(alpha = if (k == 1f) 0.13f else 0.06f), style = Stroke(1.dp.toPx()))
            }
            for (i in 0 until n) drawLine(Color.White.copy(alpha = 0.06f), Offset(cx, cy), point(i, r0, cx, cy), 1.dp.toPx())
            val shape = Path()
            scores.forEachIndexed { i, sc -> point(i, r0 * sc.score / 100f, cx, cy).let { if (i == 0) shape.moveTo(it.x, it.y) else shape.lineTo(it.x, it.y) } }
            shape.close()
            drawPath(shape, Brush.radialGradient(listOf(CmColors.Gold.copy(alpha = 0.04f), CmColors.Gold.copy(alpha = 0.22f)), Offset(cx, cy), r0))
            drawPath(shape, CmColors.Gold.copy(alpha = 0.2f), style = Stroke(5.dp.toPx(), join = StrokeJoin.Round))
            drawPath(shape, CmColors.Gold, style = Stroke(1.5.dp.toPx(), join = StrokeJoin.Round, cap = StrokeCap.Round))
            scores.forEachIndexed { i, sc ->
                val c = point(i, r0 * sc.score / 100f, cx, cy)
                drawCircle(scoreColor(sc.score).copy(alpha = 0.3f), 10.dp.toPx(), c)
                drawCircle(scoreColor(sc.score), 4.5.dp.toPx(), c)
            }
        }
        // Labels, centred on their points just outside the outer ring.
        Layout(
            content = {
                scores.forEach { sc ->
                    val color = when {
                        sc.score >= 60 -> Color(0xFFF7E1B0)
                        sc.score < 45 -> CmColors.CoralText
                        else -> CmColors.Muted
                    }
                    Row(
                        Modifier
                            .heightIn(min = 32.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(role = Role.Button, onClickLabel = "Open ${sc.skill.label}") { onSkill(sc.skill) }
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("${sc.skill.label} ", style = CmType.Label.copy(fontSize = 11.5.sp, color = color))
                        Text("${sc.score}", style = CmType.Number.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = color))
                    }
                }
            },
            modifier = Modifier.fillMaxSize(),
        ) { measurables, constraints ->
            val placeables = measurables.map { it.measure(Constraints()) }
            layout(constraints.maxWidth, constraints.maxHeight) {
                val cx = constraints.maxWidth / 2f
                val cy = constraints.maxHeight / 2f
                val r = (98 + 30).dp.toPx()
                placeables.forEachIndexed { i, p ->
                    val c = point(i, r, cx, cy)
                    p.place((c.x - p.width / 2f).roundToInt(), (c.y - p.height / 2f).roundToInt())
                }
            }
        }
    }
}

@Composable
private fun InsightCard(insight: Insight, onClick: () -> Unit) {
    val color = when {
        insight.good -> CmColors.Emerald
        insight.skill == Skill.OPENING -> CmColors.Gold
        else -> Color(0xFFFF9B85)
    }
    GlassCard(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).clickable(role = Role.Button, onClick = onClick),
        radius = 20.dp,
        padding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Kk(insight.kicker, color)
            Text(insight.text, style = CmType.Body.copy(fontSize = 14.5.sp, lineHeight = 21.sp))
            Row(Modifier.fillMaxWidth()) {
                Text("From your last ${insight.fromGames} games", style = CmType.Small.copy(fontWeight = FontWeight.SemiBold), modifier = Modifier.weight(1f))
                Text("See the moments", style = CmType.Small.copy(fontWeight = FontWeight.Bold, color = CmColors.Gold))
            }
        }
    }
}

/** The way into Progress. Ratings come from the server; until then this shows the on-device measure, blunders per game. */
@Composable
private fun ProgressCard(games: Int, blunders: List<Double>, onProgress: () -> Unit) {
    GlassCard(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).clickable(role = Role.Button, onClick = onProgress)) {
        Kk("Progress")
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                val now = blunders.lastOrNull()
                if (now != null) {
                    Text(Skills.fmt(now), style = CmType.Number.copy(fontSize = 30.sp))
                    Text("blunders per game lately · $games reviewed", style = CmType.Small)
                } else {
                    Text("$games", style = CmType.Number.copy(fontSize = 30.sp))
                    Text("games reviewed", style = CmType.Small)
                }
            }
            Sparkline(blunders, Modifier.width(140.dp).height(40.dp))
        }
    }
}

@Composable
internal fun Sparkline(values: List<Double>, modifier: Modifier, color: Color = CmColors.Gold) {
    Canvas(modifier) {
        if (values.size < 2) return@Canvas
        val lo = values.min()
        val hi = (values.max()).coerceAtLeast(lo + 1)
        val p = Path()
        values.forEachIndexed { i, v ->
            val x = i / (values.size - 1f) * size.width
            val y = size.height - 4.dp.toPx() - ((v - lo) / (hi - lo)).toFloat() * (size.height - 8.dp.toPx())
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        drawPath(p, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
