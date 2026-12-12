package app.chessmind.feature.coach

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.chessmind.chess.review.Phase
import app.chessmind.designsystem.CmColors
import app.chessmind.designsystem.CmImages
import app.chessmind.designsystem.CmType
import app.chessmind.designsystem.CoachOrb
import app.chessmind.designsystem.GlassCard
import app.chessmind.designsystem.SpotBackground
import app.chessmind.model.Opponents
import app.chessmind.review.Skills
import kotlin.math.roundToInt

@Composable
fun ProgressScreen(onBack: () -> Unit, viewModel: ProgressViewModel = hiltViewModel()) {
    val s by viewModel.state.collectAsStateWithLifecycle()
    ProgressContent(s, onBack)
}

/**
 * Progress (prototype `#progress`): each card answers a question about the player's chess. Ratings are calculated on the
 * server, so the rating card says so until the backend is connected; everything else is counted on the phone.
 */
@Composable
fun ProgressContent(s: ProgressUiState, onBack: () -> Unit) {
    SpotBackground(spot = CmColors.Gold.copy(alpha = 0.10f)) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            TopBar("Progress", onBack)
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Column(Modifier.padding(horizontal = 4.dp, vertical = 6.dp)) {
                    Text("Progress", style = CmType.display(44))
                    Text("Every number here answers a question about your chess.", style = CmType.Lead.copy(fontSize = 14.sp), modifier = Modifier.padding(top = 6.dp))
                }

                Section("Am I getting stronger?") {
                    GlassCard(Modifier.fillMaxWidth()) {
                        Text("Your rating appears here once you play rated games.", style = CmType.Strong.copy(fontSize = 15.sp))
                        Text(
                            "Ratings are worked out on ChessMind’s server so nobody can tamper with them. AI and online ratings are kept separate, and coached games don’t count.",
                            style = CmType.Small.copy(fontSize = 13.sp, lineHeight = 19.sp),
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }

                Section("Who do I struggle against?", "Your score by opponent style") {
                    GlassCard(Modifier.fillMaxWidth()) {
                        if (s.opponents.isEmpty()) {
                            Text("Finish a game and your score against each opponent shows here.", style = CmType.Small.copy(fontSize = 13.sp))
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                s.opponents.forEach { OpponentRow(it) }
                                val worst = s.opponents.firstOrNull { it.games >= 2 }
                                val o = worst?.let { Opponents.byId(it.opponentId) }
                                if (worst != null && o != null && s.opponents.size > 1) {
                                    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        CoachOrb(12.dp, Modifier.padding(top = 4.dp), animate = false)
                                        Text(
                                            "${o.style.removePrefix("The ")}s are your hardest match-up: you score ${(worst.score * 100).roundToInt()}% against ${o.firstName}.",
                                            style = CmType.Body.copy(fontSize = 14.sp, lineHeight = 20.sp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Section("Am I blundering less?") {
                    GlassCard(Modifier.fillMaxWidth()) {
                        if (s.blunders.size < 2) {
                            Text("Once a few games are reviewed, this shows your big mistakes per game over time.", style = CmType.Small.copy(fontSize = 13.sp))
                        } else {
                            val now = s.blunders.last()
                            val before = s.blunders.first()
                            Row(verticalAlignment = Alignment.Bottom) {
                                Column(Modifier.weight(1f)) {
                                    Text(Skills.fmt(now), style = CmType.Number.copy(fontSize = 36.sp))
                                    Text("blunders per game, latest games", style = CmType.Small)
                                }
                                val (word, color) = when {
                                    now < before - 0.05 -> "down from ${Skills.fmt(before)}" to CmColors.Emerald
                                    now > before + 0.05 -> "up from ${Skills.fmt(before)}" to CmColors.Coral
                                    else -> "steady" to CmColors.Muted
                                }
                                Text(word, style = CmType.Strong.copy(fontWeight = FontWeight.ExtraBold, color = color), textAlign = TextAlign.End)
                            }
                            Bars(s.blunders, CmColors.Emerald, Modifier.padding(top = 10.dp), height = 70.dp, description = "Blunders per game: ${s.blunders.joinToString { Skills.fmt(it) }}")
                            Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                                Text("First games", style = CmType.Small.copy(fontSize = 11.5.sp), modifier = Modifier.weight(1f))
                                Text("Latest", style = CmType.Small.copy(fontSize = 11.5.sp))
                            }
                        }
                    }
                }

                Section("Where are my games decided?") {
                    GlassCard(Modifier.fillMaxWidth()) {
                        val total = s.phases.sumOf { it.errors }
                        if (total == 0) {
                            Text("Reviewed games show where your costly moves happen: opening, middlegame or endgame.", style = CmType.Small.copy(fontSize = 13.sp))
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                val worst = s.phases.maxBy { it.errors }.phase
                                s.phases.forEach { p ->
                                    val (name, color) = when (p.phase) {
                                        Phase.OPENING -> "Opening" to CmColors.Emerald
                                        Phase.MIDDLEGAME -> "Middlegame" to CmColors.Coral
                                        Phase.ENDGAME -> "Endgame" to CmColors.Gold
                                    }
                                    val note = when {
                                        p.errors == 0 -> "No costly moves here."
                                        p.phase == worst -> "Where most points slip away"
                                        else -> "${p.errors} costly move${if (p.errors == 1) "" else "s"}"
                                    }
                                    PhaseRow(name, note, p.share, color)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun OpponentRow(o: OpponentScore) {
    val opp = Opponents.byId(o.opponentId)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Image(
            painterResource(CmImages.portrait(o.opponentId)), null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)),
        )
        Column(Modifier.weight(1f)) {
            Text(opp?.style ?: o.opponentId, style = CmType.Strong.copy(fontSize = 13.5.sp))
            Text("${opp?.name ?: ""} · ${o.games} game${if (o.games == 1) "" else "s"}", style = CmType.Small.copy(fontSize = 12.sp))
            Row(
                Modifier.fillMaxWidth().padding(top = 6.dp).height(8.dp).clip(RoundedCornerShape(4.dp))
                    .semantics { contentDescription = "${o.wins} won, ${o.draws} drawn, ${o.losses} lost" },
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (o.wins > 0) Box(Modifier.weight(o.wins.toFloat()).fillMaxHeight().background(CmColors.Emerald))
                if (o.draws > 0) Box(Modifier.weight(o.draws.toFloat()).fillMaxHeight().background(Color(0xFF6B6E78)))
                if (o.losses > 0) Box(Modifier.weight(o.losses.toFloat()).fillMaxHeight().background(CmColors.Coral))
            }
        }
        Text("${(o.score * 100).roundToInt()}%", style = CmType.Number.copy(fontSize = 14.sp), textAlign = TextAlign.End, modifier = Modifier.width(46.dp))
    }
}

@Composable
private fun PhaseRow(name: String, note: String, share: Float, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(name, style = CmType.Strong.copy(fontSize = 13.5.sp), modifier = Modifier.width(96.dp))
        Column(Modifier.weight(1f)) {
            Box(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(Color.White.copy(alpha = 0.06f))) {
                Box(Modifier.fillMaxWidth(share.coerceIn(0.02f, 1f)).fillMaxHeight().clip(RoundedCornerShape(5.dp)).background(color))
            }
            Text(note, style = CmType.Small.copy(fontSize = 12.sp), modifier = Modifier.padding(top = 4.dp))
        }
    }
}
