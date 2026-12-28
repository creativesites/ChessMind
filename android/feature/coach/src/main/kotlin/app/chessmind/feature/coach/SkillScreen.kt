package app.chessmind.feature.coach

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.chessmind.board.Board2D
import app.chessmind.board.BoardArrow
import app.chessmind.board.MarkKind
import app.chessmind.board.SquareMark
import app.chessmind.chess.Position
import app.chessmind.chess.review.Fact
import app.chessmind.designsystem.CmColors
import app.chessmind.designsystem.CmIcons
import app.chessmind.designsystem.CmType
import app.chessmind.designsystem.CoachOrb
import app.chessmind.designsystem.GlassCard
import app.chessmind.designsystem.GlassIconButton
import app.chessmind.designsystem.GoldButton
import app.chessmind.designsystem.SpotBackground
import app.chessmind.review.Skill
import app.chessmind.review.SkillMoment

@Composable
fun SkillScreen(onBack: () -> Unit, onOpenGame: (String) -> Unit, onThink: (Skill) -> Unit, viewModel: SkillViewModel = hiltViewModel()) {
    val s by viewModel.state.collectAsStateWithLifecycle()
    SkillContent(s, onBack, onOpenGame, onThink)
}

/** A skill's page (prototype `#skill`): score, the last 12 games, the coach's pattern, and moments from the player's games. */
@Composable
fun SkillContent(s: SkillUiState, onBack: () -> Unit, onOpenGame: (String) -> Unit, onThink: (Skill) -> Unit) {
    val score = s.score?.score ?: 0
    val color = scoreColor(score)
    SpotBackground(spot = (if (score < 45) CmColors.Coral else CmColors.Gold).copy(alpha = 0.10f)) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            TopBar("Skill", onBack)
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column(Modifier.padding(horizontal = 4.dp, vertical = 6.dp)) {
                    Kk(scoreWord(score), color)
                    Text(s.skill.label, style = CmType.display(46), modifier = Modifier.padding(top = 4.dp))
                }
                GlassCard(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        ScoreRing(score, color)
                        Text(s.skill.description, style = CmType.Body.copy(fontSize = 14.sp, lineHeight = 21.sp, color = Color(0xFFD3D0C8)))
                    }
                }
                val trend = s.score?.trend.orEmpty()
                if (trend.isNotEmpty()) {
                    Section("Last ${trend.size} games", "${s.skill.unit}, lower is better") {
                        GlassCard(Modifier.fillMaxWidth()) {
                            Bars(
                                trend.map(Int::toDouble),
                                if (score >= 60) CmColors.Gold else CmColors.Coral,
                                description = "${s.skill.unit}: ${trend.joinToString()}",
                            )
                            Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                                Text("${trend.size} games ago", style = CmType.Small.copy(fontSize = 11.5.sp), modifier = Modifier.weight(1f))
                                Text("Last game", style = CmType.Small.copy(fontSize = 11.5.sp))
                            }
                        }
                    }
                }
                s.pattern?.let { p ->
                    Section("Your pattern") {
                        val shape = RoundedCornerShape(22.dp)
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clip(shape)
                                .background(Brush.verticalGradient(listOf(Color(0xB80E221C), Color(0xB80A1012))))
                                .border(1.dp, CmColors.Emerald.copy(alpha = 0.22f), shape)
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CoachOrb(14.dp, animate = false)
                                Kk("Coach", CmColors.EmeraldText)
                            }
                            Text(p, style = CmType.Body.copy(lineHeight = 22.sp))
                        }
                    }
                }
                if (s.moments.isNotEmpty()) {
                    Section("Moments from your games") {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(horizontal = 0.dp)) {
                            items(s.moments, key = { "${it.game.record.id}-${it.moment.ply}" }) { m -> MomentTile(m) { onOpenGame(m.game.record.id) } }
                        }
                    }
                }
                if (s.drills > 0) {
                    GoldButton("Think it through · ${s.drills} position${if (s.drills == 1) "" else "s"}", { onThink(s.skill) }, Modifier.fillMaxWidth())
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
internal fun TopBar(title: String, onBack: () -> Unit, trailing: @Composable (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        GlassIconButton(CmIcons.Back, "Back", onBack)
        Text(title, style = CmType.Strong, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
        if (trailing != null) trailing() else Spacer(Modifier.size(46.dp))
    }
}

/** A moment as a small board with the square or move that mattered (prototype `.moms`). */
@Composable
private fun MomentTile(m: SkillMoment, onClick: () -> Unit) {
    val position = remember(m) { Position.fromFen(m.moment.fen) }
    val lost = m.moment.playedFacts.filterIsInstance<Fact.LosesPiece>().firstOrNull()
    val better = m.moment.better
    val marks = buildList {
        add(SquareMark(m.moment.played.from, MarkKind.Threat))
        lost?.let { add(SquareMark(it.square, MarkKind.Threat)) }
    }
    val arrows = buildList { better?.let { add(BoardArrow(it.from, it.to, MarkKind.Support)) } }
    val what = when {
        m.moment.playedFacts.any { it is Fact.AllowsMate } -> "this allowed mate"
        m.moment.betterFacts.any { it is Fact.Fork } -> "a fork you missed"
        lost != null && lost.guardMoved -> "a guard walked away"
        lost != null -> "a piece left loose"
        m.moment.betterFacts.any { it is Fact.Captures && it.wins } -> "a free piece you missed"
        else -> "a costly move"
    }
    GlassCard(
        Modifier.width(168.dp).clip(RoundedCornerShape(20.dp)).clickable(role = Role.Button, onClickLabel = "Open the review", onClick = onClick),
        radius = 20.dp,
        padding = PaddingValues(10.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.fillMaxWidth()) {
                Board2D(
                    position = position,
                    orientation = position.sideToMove,
                    marks = marks,
                    arrows = arrows,
                    showCoordinates = false,
                    framed = false,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Text("${CoachTabCopy.caption(m)} · $what", style = CmType.Small.copy(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium))
        }
    }
}
