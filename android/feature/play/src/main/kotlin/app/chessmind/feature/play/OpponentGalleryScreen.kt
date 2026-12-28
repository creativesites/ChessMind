package app.chessmind.feature.play

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.chessmind.designsystem.CmColors
import app.chessmind.designsystem.CmIcons
import app.chessmind.designsystem.CmImages
import app.chessmind.designsystem.CmType
import app.chessmind.designsystem.EmptyState
import app.chessmind.designsystem.GlassCard
import app.chessmind.designsystem.GlassIconButton
import app.chessmind.designsystem.GoldButton
import app.chessmind.designsystem.PageTitle
import app.chessmind.designsystem.Pill
import app.chessmind.designsystem.Segmented
import app.chessmind.designsystem.SpotBackground
import app.chessmind.model.MatchSetup
import app.chessmind.model.Opponent
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.saveable.rememberSaveable
import app.chessmind.model.Opponents
import kotlinx.coroutines.launch

private enum class PlayTab(val label: String) { AI("AI opponents"), ONLINE("Online") }

/** Play tab: the AI opponent gallery (prototype "gallery") and an Online placeholder until M6. */
@Composable
fun PlayScreen(
    onStartMatch: (MatchSetup) -> Unit,
    initialOpponentId: String? = null,
    startOnline: Boolean = false,
    openSetup: Boolean = false,
    initialLesson: String? = null,
    viewModel: PlayViewModel = hiltViewModel(),
) {
    val coachLevel by viewModel.coachLevel.collectAsStateWithLifecycle()
    val boardStyle by viewModel.boardStyle.collectAsStateWithLifecycle()
    var setupFor by rememberSaveable { mutableStateOf(if (openSetup) initialOpponentId else null) }
    val onChallenge: (Opponent) -> Unit = { setupFor = it.id }
    var tab by remember { mutableIntStateOf(if (startOnline) 1 else 0) }
    val start = Opponents.all.indexOfFirst { it.id == initialOpponentId }.coerceAtLeast(0)
    val pager = rememberPagerState(initialPage = start) { Opponents.all.size }
    val scope = rememberCoroutineScope()
    val current = Opponents.all[pager.currentPage]
    val accent = Color(current.accent)

    SpotBackground(spot = accent.copy(alpha = if (tab == 0) 0.16f else 0.06f)) {
        Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Spacer(Modifier.height(10.dp))
            PageTitle("Play")
            Spacer(Modifier.height(12.dp))
            Segmented(PlayTab.entries, PlayTab.entries[tab], { it.label }, { tab = it.ordinal })
            if (tab == 1) {
                EmptyState(
                    title = "Online play is on its way",
                    body = "Rated and casual games against people, with fair clocks and no engine help. Until then, the AI opponents are ready.",
                    art = { Image(painterResource(CmImages.portrait("tomasz")), null, Modifier.size(110.dp).clip(RoundedCornerShape(32.dp))) },
                    action = { GoldButton("Play an AI opponent", { tab = 0 }) },
                )
            } else {
                Box(Modifier.fillMaxWidth().height(330.dp)) {
                    HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
                        val o = Opponents.all[page]
                        Image(
                            painterResource(CmImages.portrait(o.id)),
                            contentDescription = "${o.name}, ${o.style}, rated ${o.rating}",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize().padding(horizontal = 40.dp, vertical = 10.dp),
                        )
                    }
                    Row(Modifier.fillMaxWidth().align(Alignment.Center), horizontalArrangement = Arrangement.SpaceBetween) {
                        GlassIconButton(CmIcons.Back, "Previous opponent", {
                            scope.launch { pager.animateScrollToPage((pager.currentPage - 1).coerceAtLeast(0)) }
                        }, Modifier.alpha(if (pager.currentPage == 0) 0.3f else 1f))
                        GlassIconButton(CmIcons.Forward, "Next opponent", {
                            scope.launch { pager.animateScrollToPage((pager.currentPage + 1).coerceAtMost(Opponents.all.lastIndex)) }
                        }, Modifier.alpha(if (pager.currentPage == Opponents.all.lastIndex) 0.3f else 1f))
                    }
                }
                Roster(pager.currentPage) { scope.launch { pager.animateScrollToPage(it) } }
                Spacer(Modifier.height(14.dp))
                OpponentSheet(current, onChallenge)
            }
            Spacer(Modifier.height(110.dp))
        }
    }
    setupFor?.let(Opponents::byId)?.let { o ->
        PreGameSheet(
            o, coachLevel, boardStyle, viewModel::setBoardStyle,
            onStart = { setupFor = null; onStartMatch(it) }, onDismiss = { setupFor = null },
            initialLesson = initialLesson,
        )
    }
}

@Composable
private fun Roster(selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
        Opponents.all.forEachIndexed { i, o ->
            val on = i == selected
            Image(
                painterResource(CmImages.portrait(o.id)), null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(CmColors.Glass)
                    .border(if (on) 2.dp else 1.dp, if (on) Color(o.accent) else CmColors.Line, RoundedCornerShape(14.dp))
                    .alpha(if (on) 1f else 0.55f)
                    .selectable(on, role = Role.Tab) { onSelect(i) }
                    .semantics { contentDescription = o.name },
            )
        }
    }
}

@Composable
private fun OpponentSheet(o: Opponent, onChallenge: (Opponent) -> Unit) {
    val accent = Color(o.accent)
    GlassCard(modifier = Modifier.fillMaxWidth(), radius = 26.dp, padding = androidx.compose.foundation.layout.PaddingValues(20.dp)) {
        Text(o.name, style = CmType.display(40), modifier = Modifier.semantics { heading() })
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(o.style, style = CmType.Strong.copy(color = accent))
            Text("${o.rating}", style = CmType.Number.copy(color = CmColors.Gold))
            // Ratings are targets until the calibration pipeline signs them off (CHESS_ENGINE_ARCHITECTURE.md §7).
            Text("provisional", style = CmType.Small)
        }
        Text(o.description, style = CmType.Lead)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Opponent.TRAIT_LABELS.zip(o.traits).forEach { (label, v) -> Meter(label, v, accent) }
        }
        if (o.noticed == null) {
            Pill("You haven’t played ${o.firstName} yet")
        }
        Spacer(Modifier.height(4.dp))
        GoldButton("Challenge ${o.firstName}", { onChallenge(o) })
    }
}

@Composable
private fun Meter(label: String, value: Int, accent: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = "$label $value out of 10" },
    ) {
        Text(label, style = CmType.Label, modifier = Modifier.width(78.dp))
        Box(Modifier.weight(1f).height(6.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.08f))) {
            Box(Modifier.fillMaxWidth(value / 10f).height(6.dp).clip(CircleShape).background(accent))
        }
    }
}
