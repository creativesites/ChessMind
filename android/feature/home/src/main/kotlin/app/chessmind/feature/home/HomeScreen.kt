package app.chessmind.feature.home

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.chessmind.designsystem.CmColors
import app.chessmind.designsystem.CmIcons
import app.chessmind.designsystem.CmImages
import app.chessmind.designsystem.CmType
import app.chessmind.designsystem.CoachOrb
import app.chessmind.designsystem.GlassCard
import app.chessmind.designsystem.GoldButton
import app.chessmind.designsystem.LineButton
import app.chessmind.designsystem.SpotBackground
import app.chessmind.designsystem.TextAction
import app.chessmind.model.Opponent

@Composable
fun HomeScreen(
    onOpenSettings: () -> Unit,
    onOpenCoach: () -> Unit,
    onEnterMatch: (Opponent) -> Unit,
    onResume: (LiveMatch) -> Unit,
    onPlayOnline: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val accent = Color(state.next.accent)
    SpotBackground(spot = accent.copy(alpha = 0.16f)) {
        Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Hud(state, onOpenSettings, onOpenCoach)
            Box(Modifier.fillMaxWidth().height(300.dp), contentAlignment = Alignment.BottomCenter) {
                Image(
                    painterResource(CmImages.portrait(state.next.id)), contentDescription = null,
                    contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(top = 10.dp),
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(accent))
                Text(state.live?.let { if (it.yourMove) Copy.LIVE_YOURS else Copy.LIVE_THEIRS } ?: Copy.NEXT_CHALLENGE, style = CmType.Kicker)
            }
            Text(state.next.name, style = CmType.display(52), modifier = Modifier.semantics { heading() })
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(state.next.style, style = CmType.Strong.copy(color = accent))
                Text("${state.next.rating}", style = CmType.Number.copy(color = CmColors.Gold))
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Top) {
                val live = state.live
                GoldButton(
                    if (live != null) Copy.RESUME_MATCH else Copy.ENTER_MATCH,
                    { if (live != null) onResume(live) else onEnterMatch(state.next) },
                    modifier = Modifier.weight(1f),
                )
                Box(
                    Modifier
                        .size(58.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(CmColors.Glass)
                        .border(1.dp, CmColors.Line, RoundedCornerShape(18.dp))
                        .clickable(role = Role.Button, onClick = onPlayOnline)
                        .semantics { contentDescription = Copy.PLAY_ONLINE },
                    contentAlignment = Alignment.Center,
                ) { Icon(CmIcons.Globe, null, tint = CmColors.Text, modifier = Modifier.size(22.dp)) }
            }
            Spacer(Modifier.height(16.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (state.needsVerification) VerifyCard(state, viewModel::resendVerification, viewModel::checkVerification)
                CoachCard(onOpenCoach)
            }
            Spacer(Modifier.height(110.dp)) // clears the dock
        }
    }
}

@Composable
private fun Hud(state: HomeUiState, onOpenSettings: () -> Unit, onOpenCoach: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(CmColors.Glass)
                .border(1.dp, CmColors.Line, RoundedCornerShape(999.dp))
                .clickable(role = Role.Button, onClickLabel = Copy.PROFILE, onClick = onOpenSettings)
                .padding(start = 5.dp, end = 16.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Image(
                painterResource(CmImages.player), null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(40.dp).clip(CircleShape).border(1.5.dp, CmColors.Gold, CircleShape),
            )
            Column {
                Text(state.user?.shownName ?: "", style = CmType.Strong)
                Text("${state.rating}", style = CmType.Number.copy(fontSize = 12.5.sp, color = CmColors.Muted))
            }
        }
        Spacer(Modifier.weight(1f))
        Box(
            Modifier
                .size(50.dp)
                .clip(CircleShape)
                .background(CmColors.Glass)
                .border(1.dp, CmColors.Line, CircleShape)
                .clickable(role = Role.Button, onClickLabel = Copy.COACH, onClick = onOpenCoach)
                .semantics { contentDescription = Copy.COACH },
            contentAlignment = Alignment.Center,
        ) { CoachOrb(22.dp) }
    }
}

@Composable
private fun CoachCard(onOpen: () -> Unit) {
    GlassCard(border = CmColors.Emerald.copy(alpha = 0.22f), modifier = Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOpen)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CoachOrb(14.dp)
            Text(Copy.COACH_KICKER, style = CmType.Kicker.copy(color = CmColors.EmeraldText))
        }
        Text(Copy.COACH_BODY, style = CmType.Body)
        Text(Copy.COACH_CTA, style = CmType.Strong.copy(fontSize = 13.sp, color = CmColors.Emerald))
    }
}

@Composable
private fun VerifyCard(state: HomeUiState, onResend: () -> Unit, onCheck: () -> Unit) {
    GlassCard(border = CmColors.Gold.copy(alpha = 0.3f), modifier = Modifier.fillMaxWidth()) {
        Text(Copy.VERIFY_KICKER, style = CmType.Kicker.copy(color = CmColors.Gold))
        Text(Copy.VERIFY_BODY.format(state.user?.email ?: "your email"), style = CmType.Body)
        state.verifyNote?.let { Text(it, style = CmType.Small) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            LineButton(Copy.VERIFY_CHECK, onCheck, tone = CmColors.Gold)
            TextAction(Copy.VERIFY_RESEND, onResend)
        }
    }
}

internal object Copy {
    const val NEXT_CHALLENGE = "Next challenge"
    const val ENTER_MATCH = "Enter match"
    const val RESUME_MATCH = "Resume match"
    const val LIVE_YOURS = "Match in progress · your move"
    const val LIVE_THEIRS = "Match in progress · their move"
    const val PLAY_ONLINE = "Play online"
    const val PROFILE = "Profile and settings"
    const val COACH = "Coach"
    const val COACH_KICKER = "Coach · getting to know you"
    const val COACH_BODY = "Play 3 games and I’ll start to see patterns: what you do well, and what keeps costing you."
    const val COACH_CTA = "Open coach"
    const val VERIFY_KICKER = "Confirm your email"
    const val VERIFY_BODY = "We sent a link to %s. Confirming keeps your account recoverable and unlocks online play."
    const val VERIFY_CHECK = "I’ve confirmed"
    const val VERIFY_RESEND = "Resend link"
}
