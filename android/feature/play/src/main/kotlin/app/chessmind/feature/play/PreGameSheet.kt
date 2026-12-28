package app.chessmind.feature.play

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import app.chessmind.chess.Side
import app.chessmind.chess.opening.Lessons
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
import app.chessmind.designsystem.GoldButton
import app.chessmind.designsystem.Segmented
import app.chessmind.model.BoardStyle
import app.chessmind.model.CoachLevel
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
    onStart: (MatchSetup) -> Unit,
    onDismiss: () -> Unit,
    initialLesson: String? = null,
) {
    var coach by rememberSaveable { mutableStateOf(defaultCoachLevel) }
    var clock by rememberSaveable { mutableStateOf(TimeControl.CHOICES.indexOf(TimeControl.DEFAULT)) }
    var side by rememberSaveable { mutableStateOf(SideChoice.WHITE) }
    var lessonId by rememberSaveable { mutableStateOf(initialLesson) }
    val lesson = Lessons.byId(lessonId)
    var note by rememberSaveable { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = CmColors.InkRaised,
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
            Field("Opening") {
                OpeningPicker(lessonId) { lessonId = it }
                Text(
                    lesson?.let { "${it.blurb} You play ${if (it.side == Side.WHITE) "White" else "Black"}, and ${opponent.firstName} follows the opening. You can stop the lesson at any move." }
                        ?: "Just play. If you head for an opening I can teach, I’ll offer once.",
                    style = CmType.Small,
                )
            }
            Field("Coach") {
                Segmented(CoachLevel.entries, coach, { it.label }, { coach = it }, coach = true)
            }
            Field("Clock") {
                Segmented(TimeControl.CHOICES.indices.toList(), clock, { TimeControl.CHOICES[it].label }, { clock = it })
            }
            // A lesson decides the side.
            if (lesson == null) Field("Play as") {
                Segmented(SideChoice.entries, side, { it.label }, { side = it })
            }
            Field("Board") {
                Segmented(BoardStyle.entries.reversed(), boardStyle, { it.label }, onBoardStyle)
            }
            note?.let { Text(it, style = CmType.Small.copy(color = CmColors.Gold)) }
            Spacer(Modifier.height(2.dp))
            GoldButton(if (lesson != null) "Start the lesson" else "Start match", {
                onStart(MatchSetup(opponent.id, MatchMode.COACHED, coach, TimeControl.CHOICES[clock], side, lessonId))
            })
            Spacer(Modifier.height(12.dp))
        }
    }
}

/** Free play, or one of the openings the coach teaches. */
@Composable
private fun OpeningPicker(selected: String?, onSelect: (String?) -> Unit) {
    val options = listOf<Pair<String?, String>>(null to "Free play") + Lessons.all.map { it.id to it.name }
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { (id, name) ->
            val on = id == selected
            val shape = RoundedCornerShape(999.dp)
            Text(
                name,
                style = CmType.Strong.copy(fontSize = 13.5.sp, color = if (on) CmColors.EmeraldText else CmColors.Muted),
                modifier = Modifier
                    .clip(shape)
                    .background(if (on) CmColors.Emerald.copy(alpha = 0.14f) else CmColors.Glass)
                    .border(1.dp, if (on) CmColors.Emerald.copy(alpha = 0.5f) else CmColors.Line, shape)
                    .selectable(on, role = Role.RadioButton) { onSelect(id) }
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            )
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
