package app.chessmind.feature.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.chessmind.board.Board2D
import app.chessmind.chess.Position
import app.chessmind.designsystem.CmColors
import app.chessmind.designsystem.CmFonts
import app.chessmind.designsystem.CmIcons
import app.chessmind.designsystem.CmImages
import app.chessmind.designsystem.CmTextField
import app.chessmind.designsystem.CmType
import app.chessmind.designsystem.CoachBubble
import app.chessmind.designsystem.GlassIconButton
import app.chessmind.designsystem.GoldButton
import app.chessmind.designsystem.OptionRow
import app.chessmind.designsystem.Pill
import app.chessmind.designsystem.PillTone
import app.chessmind.designsystem.ProgressPips
import app.chessmind.designsystem.Segmented
import app.chessmind.designsystem.SpotBackground
import app.chessmind.designsystem.TextAction
import app.chessmind.model.BoardStyle
import app.chessmind.model.CoachLevel
import app.chessmind.model.Experience

/**
 * Onboarding (prototype steps 0–5). The account step is a slot so this module doesn't depend on feature:auth;
 * the app wires in `AccountStep`.
 */
@Composable
fun OnboardingScreen(
    onFinished: () -> Unit,
    accountStep: @Composable (signInOnly: Boolean, onSignedIn: (created: Boolean, verificationSent: Boolean) -> Unit) -> Unit,
    viewModel: OnboardingViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    BackHandler(enabled = viewModel.canGoBack) { viewModel.back() }

    val spot = if (state.step == OnboardingStep.COACH_VOICE) CmColors.Emerald.copy(alpha = 0.12f) else CmColors.Gold.copy(alpha = 0.18f)
    SpotBackground(spot = spot) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp).height(46.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (viewModel.canGoBack) GlassIconButton(CmIcons.Back, "Back", viewModel::back)
                ProgressPips(count = OnboardingStep.entries.size, reached = state.step.ordinal, modifier = Modifier.weight(1f))
            }
            AnimatedContent(
                targetState = state.step,
                transitionSpec = { (fadeIn() + slideInHorizontally { it / 8 }) togetherWith fadeOut() },
                label = "onboarding",
                modifier = Modifier.weight(1f),
            ) { step ->
                when (step) {
                    OnboardingStep.WELCOME -> Welcome(onBegin = viewModel::next, onSignIn = viewModel::alreadyHaveAccount)
                    OnboardingStep.EXPERIENCE -> StepPage(onContinue = viewModel::next, enabled = state.canContinue) {
                        ExperienceStep(state, viewModel::chooseExperience, viewModel::onOnlineRating)
                    }
                    OnboardingStep.COACH_VOICE -> StepPage(onContinue = viewModel::next) {
                        CoachVoiceStep(state.coachLevel, viewModel::chooseCoachLevel)
                    }
                    OnboardingStep.BOARD -> StepPage(onContinue = viewModel::next) {
                        BoardStep(state.boardStyle, viewModel::chooseBoard)
                    }
                    OnboardingStep.ACCOUNT -> ScrollPage {
                        accountStep(state.signInOnly) { created, sent -> viewModel.onSignedIn(created, sent, onFinished) }
                    }
                    OnboardingStep.FIRST_OPPONENT -> FirstOpponent(state, onPlay = { viewModel.finish(onFinished) })
                }
            }
        }
    }
}

@Composable
private fun ScrollPage(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        content = content,
    )
}

@Composable
private fun StepPage(onContinue: () -> Unit, enabled: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            content = content,
        )
        GoldButton(Copy.CONTINUE, onContinue, enabled = enabled, modifier = Modifier.padding(horizontal = 22.dp, vertical = 14.dp))
    }
}

@Composable
private fun ColumnScope.Title(text: String, lead: String) {
    Text(text, style = CmType.Title, modifier = Modifier.semantics { heading() })
    Text(lead, style = CmType.Lead)
}

// ---- O1 welcome

@Composable
private fun Welcome(onBegin: () -> Unit, onSignIn: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Image(
                painterResource(CmImages.boardPreview3d), contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp).clip(RoundedCornerShape(28.dp)),
            )
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to CmColors.Ink)))
        }
        Column(Modifier.padding(horizontal = 22.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("ChessMind", style = CmType.display(60), modifier = Modifier.semantics { heading() })
            Text(Copy.TAGLINE, style = CmType.Lead.copy(fontSize = 17.sp, color = CmColors.Text))
            Text(Copy.WELCOME_LEAD, style = CmType.Lead)
            Spacer(Modifier.height(4.dp))
            GoldButton(Copy.BEGIN, onBegin)
            TextAction(Copy.HAVE_ACCOUNT, onSignIn, modifier = Modifier.fillMaxWidth())
        }
    }
}

// ---- O2 experience

@Composable
private fun ColumnScope.ExperienceStep(state: OnboardingUiState, onChoose: (Experience) -> Unit, onRating: (String) -> Unit) {
    Title(Copy.EXPERIENCE_TITLE, Copy.EXPERIENCE_LEAD)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Experience.entries.forEachIndexed { i, e ->
            OptionRow(CmImages.experienceTiles[i], e.title, e.subtitle, selected = state.experience == e, onClick = { onChoose(e) })
        }
    }
    if (state.experience == Experience.ONLINE) {
        CmTextField(
            value = state.onlineRating, onValueChange = onRating, label = Copy.ONLINE_RATING,
            placeholder = "e.g. 1150", keyboardType = KeyboardType.Number, monospace = true,
        )
    }
    state.seedEstimate?.let { seed ->
        Text(
            buildAnnotatedString {
                append("We’ll start you around ")
                withStyle(SpanStyle(fontFamily = CmFonts.Mono, fontWeight = FontWeight.SemiBold, color = CmColors.Text)) { append(seed.toString()) }
                append(". It adjusts after every game.")
            },
            style = CmType.Lead.copy(fontSize = 13.5.sp),
        )
    }
}

// ---- O3 coach voice

@Composable
private fun ColumnScope.CoachVoiceStep(level: CoachLevel, onChoose: (CoachLevel) -> Unit) {
    Title(Copy.COACH_TITLE, Copy.COACH_LEAD)
    Board2D(
        position = CoachDemo.position,
        marks = CoachDemo.marks(level),
        arrows = CoachDemo.arrows(level),
        ghost = CoachDemo.ghost,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).widthIn(max = 320.dp).align(Alignment.CenterHorizontally),
    )
    CoachBubble(text = { Text(CoachDemo.line(level), style = CmType.Body.copy(color = CmColors.EmeraldText)) })
    Segmented(CoachLevel.entries, level, { it.label }, onChoose, coach = true)
}

// ---- O4 board

@Composable
private fun ColumnScope.BoardStep(style: BoardStyle, onChoose: (BoardStyle) -> Unit) {
    Title(Copy.BOARD_TITLE, Copy.BOARD_LEAD)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        BoardStyle.entries.forEach { b ->
            val on = b == style
            val shape = RoundedCornerShape(22.dp)
            Column(
                Modifier
                    .weight(1f)
                    .clip(shape)
                    .background(if (on) CmColors.Gold.copy(alpha = 0.08f) else CmColors.Glass)
                    .border(1.dp, if (on) CmColors.Gold.copy(alpha = 0.6f) else CmColors.Line, shape)
                    .selectable(on, role = Role.RadioButton) { onChoose(b) }
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(14.dp))) {
                    if (b == BoardStyle.THREE_D) {
                        Image(painterResource(CmImages.boardPreview3d), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    } else {
                        Board2D(Position.START, showCoordinates = false, modifier = Modifier.fillMaxSize())
                    }
                }
                Text(b.label, style = CmType.Strong)
                Text(b.summary, style = CmType.Small)
            }
        }
    }
}

// ---- O6 first opponent

@Composable
private fun FirstOpponent(state: OnboardingUiState, onPlay: () -> Unit) {
    val ada = state.firstOpponent
    val accent = Color(ada.accent)
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
            Image(
                painterResource(CmImages.portrait(ada.id)), contentDescription = "${ada.name}, ${ada.style}",
                contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().padding(24.dp),
            )
        }
        Column(Modifier.padding(horizontal = 22.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (state.verificationSent) Pill(Copy.VERIFICATION_SENT, tone = PillTone.Coach, dot = true)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(accent))
                Text(Copy.FIRST_OPPONENT, style = CmType.Kicker.copy(color = CmColors.EmeraldText))
            }
            Text(ada.name, style = CmType.display(48), modifier = Modifier.semantics { heading() })
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(ada.style, style = CmType.Strong.copy(color = accent))
                Text("${ada.rating}", style = CmType.Number.copy(color = CmColors.Gold))
                Text("calibrated", style = CmType.Small)
            }
            Text(Copy.ADA_LEAD, style = CmType.Lead)
            GoldButton(Copy.PLAY_FIRST, onPlay)
        }
    }
}

/** Prototype copy (docs/design/prototype-v3/index.html). Moves to string resources with localisation. */
internal object Copy {
    const val TAGLINE = "Play. Understand. Improve."
    const val WELCOME_LEAD = "A real opponent across the board. A coach beside you. Your own games as the lesson."
    const val BEGIN = "Begin"
    const val HAVE_ACCOUNT = "I already have an account"
    const val CONTINUE = "Continue"
    const val EXPERIENCE_TITLE = "How do you know chess?"
    const val EXPERIENCE_LEAD = "One question. Your games will tell us the rest."
    const val ONLINE_RATING = "Your online rating (optional)"
    const val COACH_TITLE = "How should your coach speak?"
    const val COACH_LEAD = "Same moment, three voices. Change it in any game."
    const val BOARD_TITLE = "Choose your board"
    const val BOARD_LEAD = "Switch any time, even mid-game."
    const val VERIFICATION_SENT = "Verification link sent to your email"
    const val FIRST_OPPONENT = "Your first opponent"
    const val ADA_LEAD = "Patient and solid. She won’t punish every slip, but she’ll make you earn the win. The coach will be at your side."
    const val PLAY_FIRST = "Play your first game"
}

