package app.chessmind.feature.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.chessmind.auth.AuthBackend
import app.chessmind.board.Board2D
import app.chessmind.chess.Position
import app.chessmind.designsystem.CmColors
import app.chessmind.designsystem.CmIcons
import app.chessmind.designsystem.CmImages
import app.chessmind.designsystem.CmToggle
import app.chessmind.designsystem.CmType
import app.chessmind.designsystem.GlassCard
import app.chessmind.designsystem.GlassIconButton
import app.chessmind.designsystem.PrimaryButton
import app.chessmind.designsystem.LineButton
import app.chessmind.designsystem.PersonaPicker
import app.chessmind.designsystem.Pill
import app.chessmind.designsystem.PillTone
import app.chessmind.designsystem.Segmented
import app.chessmind.designsystem.PageBackground
import app.chessmind.model.Appearance
import app.chessmind.model.BoardStyle
import app.chessmind.model.BoardTheme
import app.chessmind.model.CameraView
import app.chessmind.model.MotionProfile
import app.chessmind.model.PieceSet
import app.chessmind.model.CoachLevel

@Composable
fun SettingsScreen(onBack: () -> Unit, appVersion: String, viewModel: SettingsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var showLicences by remember { mutableStateOf(false) }
    val p = state.prefs

    PageBackground {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                GlassIconButton(CmIcons.Back, "Back", onBack)
                Text("Settings", style = CmType.Strong.copy(fontSize = 17.sp), textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                Spacer(Modifier.size(46.dp))
            }
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Profile(state)
                Section("Appearance") {
                    Item("Theme", "Auto follows your phone.") {}
                    Segmented(
                        Appearance.entries, p.appearance, { it.label }, { a -> viewModel.update { it.copy(appearance = a) } },
                        modifier = Modifier.padding(horizontal = 14.dp).padding(bottom = 6.dp),
                    )
                }
                Section("Board") {
                    Item("Board view", "You can also switch from any board.") {}
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(horizontal = 14.dp)) {
                        BoardStyle.entries.forEach { b ->
                            Choice(b.label, selected = p.boardStyle == b, onClick = { viewModel.update { it.copy(boardStyle = b) } }, Modifier.weight(1f)) {
                                if (b == BoardStyle.THREE_D) {
                                    Image(painterResource(CmImages.boardPreview3d), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                                } else {
                                    Board2D(Position.START, theme = p.boardTheme, showCoordinates = false, framed = false, modifier = Modifier.fillMaxSize())
                                }
                            }
                        }
                    }
                    Item("Board colours", null) {}
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp).padding(bottom = 6.dp),
                    ) {
                        BoardTheme.entries.forEach { t ->
                            Choice(t.label, selected = p.boardTheme == t, onClick = { viewModel.update { it.copy(boardTheme = t) } }, Modifier.width(92.dp)) {
                                Swatch(t, threeD = p.boardStyle == BoardStyle.THREE_D)
                            }
                        }
                    }
                    if (p.boardStyle == BoardStyle.THREE_D) {
                        Item("3D pieces", null) {}
                        Segmented(
                            PieceSet.entries, p.pieceSet, { it.label }, { set -> viewModel.update { it.copy(pieceSet = set) } },
                            modifier = Modifier.padding(horizontal = 14.dp).padding(bottom = 6.dp),
                        )
                        Item(
                            "3D view",
                            if (p.camera.isDefault) "Two fingers turn, tilt and zoom the 3D board." else "Your own angle. Tap to go back to the standard view.",
                            onClick = if (p.camera.isDefault) null else ({ viewModel.update { it.copy(camera = CameraView()) } }),
                        ) {}
                    }
                    Item("Piece movement", p.motion.summary) {}
                    Segmented(
                        MotionProfile.entries, p.motion, { it.label }, { m -> viewModel.update { it.copy(motion = m) } },
                        modifier = Modifier.padding(horizontal = 14.dp).padding(bottom = 6.dp),
                    )
                    ToggleItem("Coordinates", null, p.showCoordinates) { v -> viewModel.update { it.copy(showCoordinates = v) } }
                    ToggleItem("Show legal moves", null, p.showLegalMoves) { v -> viewModel.update { it.copy(showLegalMoves = v) } }
                    ToggleItem("Confirm moves", "Tap twice before a move is played", p.confirmMoves) { v -> viewModel.update { it.copy(confirmMoves = v) } }
                    ToggleItem("Move sounds", null, p.moveSounds) { v -> viewModel.update { it.copy(moveSounds = v) } }
                    ToggleItem("Haptics", "A light tap as pieces are picked up and land", p.haptics) { v -> viewModel.update { it.copy(haptics = v) } }
                }
                Section("Coaching") {
                    Item("Your coach", "The same advice, said their way.") {}
                    PersonaPicker(
                        p.persona, { c -> viewModel.update { it.copy(persona = c) } },
                        Modifier.padding(horizontal = 14.dp).padding(bottom = 6.dp),
                    )
                    Item("How much help", "For coached games. Rated and online games stay quiet.") {}
                    Segmented(
                        CoachLevel.entries, p.coachLevel, { it.label }, { l -> viewModel.update { it.copy(coachLevel = l) } },
                        modifier = Modifier.padding(horizontal = 14.dp).padding(bottom = 6.dp),
                    )
                    ToggleItem("Richer explanations", "Uses online AI. Off keeps coaching short and on your phone.", p.cloudExplanations) { v ->
                        viewModel.update { it.copy(cloudExplanations = v) }
                    }
                }
                Section("Account and privacy") {
                    Item("Sign out", null, onClick = viewModel::signOut) {}
                    Item("Delete account", "Removes games, ratings and coach history", danger = true, onClick = viewModel::askDelete) {}
                }
                Section("About") {
                    Item("Open-source licences", null, onClick = { showLicences = true }) {}
                }
                Text(
                    "ChessMind $appVersion" + if (state.backend == AuthBackend.LOCAL_DEBUG) " · local test accounts" else "",
                    style = CmType.Small.copy(fontSize = 12.sp), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp),
                )
            }
        }
    }
    state.delete?.let { DeleteSheet(it, viewModel::confirmDelete, viewModel::cancelDelete, viewModel::signOut) }
    if (showLicences) LicencesSheet { showLicences = false }
}

@Composable
private fun Profile(state: SettingsUiState) {
    GlassCard(Modifier.fillMaxWidth(), padding = PaddingValues(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Image(
                painterResource(CmImages.player), null, contentScale = ContentScale.Crop,
                modifier = Modifier.size(64.dp).clip(CircleShape).border(1.5.dp, CmColors.Primary, CircleShape),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(state.user?.shownName.orEmpty(), style = CmType.display(32))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(state.user?.email.orEmpty(), style = CmType.Small.copy(fontSize = 13.sp))
                    if (state.user?.isEmailVerified == true) Pill("Verified", tone = PillTone.Coach)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Stat("AI rating", state.prefs.seedRating?.toString() ?: "–", Modifier.weight(1f))
            Stat("Online rapid", "–", Modifier.weight(1f))
            Stat("Games", "0", Modifier.weight(1f))
        }
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(14.dp)).background(CmColors.wash(0.035f)).border(1.dp, CmColors.Line, RoundedCornerShape(14.dp)).padding(10.dp),
    ) {
        Text(label, style = CmType.Label.copy(fontSize = 11.5.sp))
        Text(value, style = CmType.Number.copy(fontSize = 20.sp))
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = CmType.Kicker, modifier = Modifier.padding(start = 4.dp).semantics { heading() })
        GlassCard(Modifier.fillMaxWidth(), padding = PaddingValues(vertical = 6.dp), content = content)
    }
}

@Composable
private fun Item(
    title: String,
    subtitle: String?,
    danger: Boolean = false,
    onClick: (() -> Unit)? = null,
    trailing: @Composable () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = CmType.Strong.copy(color = if (danger) CmColors.Warn else CmColors.Text))
            subtitle?.let { Text(it, style = CmType.Small) }
        }
        trailing()
    }
}

@Composable
private fun ToggleItem(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Item(title, subtitle) { CmToggle(checked, onChange) }
}

@Composable
private fun Choice(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier, art: @Composable () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier
            .clip(shape)
            .background(if (selected) CmColors.Primary.copy(alpha = 0.08f) else Color.Transparent)
            .border(1.dp, if (selected) CmColors.Primary.copy(alpha = 0.6f) else CmColors.Line, shape)
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(10.dp))) { art() }
        Text(label, style = CmType.Label.copy(color = if (selected) CmColors.Text else CmColors.Muted), maxLines = 1, softWrap = false)
    }
}

@Composable
private fun Swatch(t: BoardTheme, threeD: Boolean) {
    // The 3D stage uses its own, deeper square colours; show the ones the player will actually see.
    val light = Color(if (threeD) t.light3d else t.light)
    val dark = Color(if (threeD) t.dark3d else t.dark)
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.weight(1f)) {
            Box(Modifier.weight(1f).fillMaxSize().background(light))
            Box(Modifier.weight(1f).fillMaxSize().background(dark))
        }
        Row(Modifier.weight(1f)) {
            Box(Modifier.weight(1f).fillMaxSize().background(dark))
            Box(Modifier.weight(1f).fillMaxSize().background(light))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DeleteSheet(state: DeleteState, onConfirm: () -> Unit, onCancel: () -> Unit, onSignOut: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onCancel, containerColor = CmColors.Surface) {
        Column(Modifier.padding(horizontal = 22.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("Delete your account?", style = CmType.display(34))
            Text(
                "This permanently deletes your games, ratings, coach history and what opponents have learned about you. It can’t be undone.",
                style = CmType.Lead,
            )
            state.error?.let { Text(it, style = CmType.Small.copy(color = CmColors.Warn)) }
            if (state.needsReauth) {
                PrimaryButton("Sign out and sign in again", onSignOut)
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LineButton("Keep my account", onCancel, Modifier.weight(1f), tone = CmColors.Text)
                    LineButton(if (state.busy) "Deleting…" else "Delete", { if (!state.busy) onConfirm() }, Modifier.weight(1f), tone = CmColors.Warn)
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LicencesSheet(onClose: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onClose, containerColor = CmColors.Surface) {
        Column(
            Modifier.padding(horizontal = 22.dp).padding(bottom = 28.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Open-source licences", style = CmType.display(34))
            LICENCES.forEach { (name, text) ->
                Column {
                    Text(name, style = CmType.Strong)
                    Text(text, style = CmType.Small)
                }
            }
        }
    }
}

private val LICENCES = listOf(
    "Stockfish 19" to "The chess engine your AI opponents think with. GNU General Public License v3. It runs as a separate " +
        "program on your device. Its complete source code, and how we build it, is available at " +
        "github.com/official-stockfish/Stockfish (tag sf_19) and in the ChessMind repository (core/engine/stockfish).",
    "Chess piece images (cburnett)" to "By Colin M.L. Burnett, GPLv2 or later. Placeholder art; replaced before release.",
    "Instrument Serif, Manrope, JetBrains Mono" to "SIL Open Font License 1.1.",
    "AndroidX, Jetpack Compose, Hilt, Firebase SDKs" to "Apache License 2.0.",
    "Kotlin and kotlinx libraries" to "Apache License 2.0.",
)
