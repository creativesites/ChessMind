package app.chessmind.feature.play

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.chessmind.designsystem.CmColors
import app.chessmind.designsystem.CmImages
import app.chessmind.designsystem.CmType
import app.chessmind.designsystem.PersonaPicker
import app.chessmind.designsystem.PrimaryButton
import app.chessmind.designsystem.Segmented
import app.chessmind.model.BoardStyle
import app.chessmind.model.CoachLevel
import app.chessmind.model.CoachPersona
import app.chessmind.model.MatchMode
import app.chessmind.model.MatchSetup
import app.chessmind.model.Opponent
import app.chessmind.model.SideChoice
import app.chessmind.model.TimeControl

/** P4: the pre-game sheet (prototype `#pre`). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PreGameSheet(
    opponent: Opponent,
    defaultCoachLevel: CoachLevel,
    boardStyle: BoardStyle,
    onBoardStyle: (BoardStyle) -> Unit,
    persona: CoachPersona,
    onPersona: (CoachPersona) -> Unit,
    onStart: (MatchSetup) -> Unit,
    onDismiss: () -> Unit,
) {
    var coach by rememberSaveable { mutableStateOf(defaultCoachLevel) }
    var clock by rememberSaveable { mutableStateOf(TimeControl.CHOICES.indexOf(TimeControl.DEFAULT)) }
    var side by rememberSaveable { mutableStateOf(SideChoice.WHITE) }
    var note by rememberSaveable { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = CmColors.Surface,
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Image(
                    painterResource(CmImages.portrait(opponent.id)), null, contentScale = ContentScale.Crop,
                    modifier = Modifier.size(58.dp).clip(RoundedCornerShape(18.dp)),
                )
                Column(Modifier.weight(1f)) {
                    Text(opponent.name, style = CmType.display(28))
                    Text("${opponent.style} · ${opponent.rating} provisional", style = CmType.Small.copy(fontSize = 13.sp))
                }
            }
            Field("Game") {
                Segmented(MatchMode.entries, MatchMode.COACHED, { it.label }, { mode ->
                    if (mode == MatchMode.RATED) note = "Rated games run on the ChessMind server, which isn’t live yet. This one is coached."
                })
                Text("Coach on, takebacks allowed. Doesn’t change your rating.", style = CmType.Small)
            }
            Field("Coach") {
                PersonaPicker(persona, onPersona)
            }
            Field("How much help") {
                Segmented(CoachLevel.entries, coach, { it.label }, { coach = it })
            }
            Field("Clock") {
                Segmented(TimeControl.CHOICES.indices.toList(), clock, { TimeControl.CHOICES[it].label }, { clock = it })
            }
            Field("Play as") {
                Segmented(SideChoice.entries, side, { it.label }, { side = it })
            }
            Field("Board") {
                Segmented(BoardStyle.entries.reversed(), boardStyle, { it.label }, onBoardStyle)
            }
            note?.let { Text(it, style = CmType.Small.copy(color = CmColors.Primary)) }
            Spacer(Modifier.height(2.dp))
            PrimaryButton("Start match", {
                onStart(MatchSetup(opponent.id, MatchMode.COACHED, coach, TimeControl.CHOICES[clock], side))
            })
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun Field(label: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = CmType.Kicker)
        content()
    }
}
