package app.chessmind.feature.history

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding

import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.chessmind.board.Board2D
import app.chessmind.chess.Game
import app.chessmind.data.GameRecord
import app.chessmind.data.GameRecord.Outcome
import app.chessmind.data.GameRepository
import app.chessmind.datastore.UserPreferencesRepository
import app.chessmind.designsystem.CmColors
import app.chessmind.designsystem.CmIcons
import app.chessmind.designsystem.CmType
import app.chessmind.designsystem.GlassIconButton
import app.chessmind.designsystem.SpotBackground
import app.chessmind.model.Opponents
import app.chessmind.model.UserPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
data class ReplayRoute(val gameId: String)

data class ReplayUiState(
    val record: GameRecord? = null,
    val game: Game = Game(),
    val sans: List<String> = emptyList(),
    val ply: Int = 0,
    val prefs: UserPreferences = UserPreferences(),
    val missing: Boolean = false,
)

@HiltViewModel
class ReplayViewModel @Inject constructor(
    savedState: SavedStateHandle,
    games: GameRepository,
    prefs: UserPreferencesRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(ReplayUiState())
    val state: StateFlow<ReplayUiState> = _state.asStateFlow()

    init {
        val id = savedState.get<String>("gameId").orEmpty()
        viewModelScope.launch {
            val record = games.get(id)
            val game = record?.let { runCatching { it.toGame() }.getOrNull() }
            _state.value = if (record == null || game == null) {
                ReplayUiState(missing = true)
            } else {
                ReplayUiState(record, game, game.sanMoves(), game.plyCount, prefs.preferences.first())
            }
        }
    }

    fun goTo(ply: Int) = _state.update { it.copy(ply = ply.coerceIn(0, it.game.plyCount)) }
}

/** A read-only replay of a game (unfinished or too short to review); finished games open the review instead. */
@Composable
fun ReplayScreen(onBack: () -> Unit, viewModel: ReplayViewModel = hiltViewModel()) {
    val s by viewModel.state.collectAsStateWithLifecycle()
    val r = s.record
    val o = r?.let { Opponents.byId(it.opponentId) }
    SpotBackground(spot = (o?.let { Color(it.accent) } ?: CmColors.Gold).copy(alpha = 0.10f)) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GlassIconButton(CmIcons.Back, "Back", onBack)
                Column {
                    Text(if (o != null) "vs ${o.name}" else "Game", style = CmType.display(28))
                    if (r != null) {
                        val outcome = when (r.outcome) {
                            Outcome.WIN -> "You won"
                            Outcome.LOSS -> "${o?.firstName ?: "Opponent"} won"
                            Outcome.DRAW -> "Draw"
                            null -> "Unfinished"
                        }
                        Text(
                            listOfNotNull(outcome, r.termination?.let { "by ${it.phrase}" }, relativeDay(r.updatedAt)).joinToString(" · "),
                            style = CmType.Small,
                        )
                    }
                }
            }
            if (s.missing) {
                Text("This game couldn’t be opened.", style = CmType.Lead)
                return@Column
            }
            if (r == null) return@Column
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Board2D(
                    position = s.game.positionAt(s.ply),
                    theme = s.prefs.boardTheme,
                    orientation = r.side,
                    showCoordinates = s.prefs.showCoordinates,
                    lastMove = if (s.ply > 0) s.game.moves[s.ply - 1] else null,
                    modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(),
                )
            }
            MoveRibbon(s.sans, s.ply, viewModel::goTo)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StepButton("Start", Modifier.weight(1f)) { viewModel.goTo(0) }
                StepButton("Back", Modifier.weight(1f)) { viewModel.goTo(s.ply - 1) }
                StepButton("Next", Modifier.weight(1f)) { viewModel.goTo(s.ply + 1) }
                StepButton("End", Modifier.weight(1f)) { viewModel.goTo(s.game.plyCount) }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun MoveRibbon(sans: List<String>, ply: Int, onSelect: (Int) -> Unit) {
    val list = rememberLazyListState()
    LaunchedEffect(ply) { if (ply > 0) list.animateScrollToItem((ply - 1).coerceAtLeast(0)) }
    LazyRow(state = list, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().height(36.dp)) {
        itemsIndexed(sans) { i, san ->
            val on = i == ply - 1
            val label = if (i % 2 == 0) "${i / 2 + 1}. $san" else san
            Box(
                Modifier
                    .height(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (on) CmColors.Gold.copy(alpha = 0.18f) else Color.Transparent)
                    .clickable(role = Role.Button) { onSelect(i + 1) }
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(label, style = CmType.Number.copy(fontSize = 13.sp, color = if (on) CmColors.Text else CmColors.Dim))
            }
        }
    }
}

@Composable
private fun StepButton(label: String, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier
            .height(50.dp)
            .clip(shape)
            .background(CmColors.Glass)
            .border(1.dp, CmColors.Line, shape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = CmType.Strong.copy(fontSize = 14.sp))
    }
}

