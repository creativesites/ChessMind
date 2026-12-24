package app.chessmind.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.runtime.staticCompositionLocalOf
import app.chessmind.model.CoachPersona
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.RepeatMode

// ------------------------------------------------------------------ surfaces

/** The page backdrop: plain, so the board and the words carry the screen. */
@Composable
fun PageBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(modifier.fillMaxSize().background(CmColors.Bg), content = content)
}

/** A quiet card: the page's content sits on these. */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    radius: Dp = 18.dp,
    border: Color = CmColors.Line,
    background: Color = CmColors.Surface,
    padding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(radius)
    Column(
        modifier
            .clip(shape)
            .background(background)
            .border(1.dp, border, shape)
            .padding(padding),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
}

/** What the coach says, beside the coach. */
@Composable
fun CoachBubble(text: @Composable () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .clip(shape)
            .background(CmColors.Surface)
            .border(1.dp, CmColors.Line, shape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        CoachOrb(size = 28.dp)
        text()
    }
}

// ------------------------------------------------------------------- buttons

/** The main action of a screen or sheet. */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leading: ImageVector? = null,
) {
    Row(
        modifier
            .fillMaxWidth()
            .height(52.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .pressable(RoundedCornerShape(14.dp), CmColors.Primary, enabled, onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            Icon(leading, null, tint = CmColors.OnPrimary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
        }
        Text(text, style = CmType.Strong.copy(fontSize = 16.sp, color = CmColors.OnPrimary))
    }
}

/** A clickable surface that dims a little while pressed. */
@Composable
private fun Modifier.pressable(shape: Shape, color: Color, enabled: Boolean, onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    return this
        .semantics(mergeDescendants = true) {}
        .clip(shape)
        .background(if (pressed) color.copy(alpha = color.alpha * 0.75f) else color)
        .clickable(source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
}

/** The answer the coach is suggesting. */
@Composable
fun CoachButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Box(
        modifier
            .height(44.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .pressable(RoundedCornerShape(12.dp), CmColors.Primary, enabled, onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = CmType.Strong.copy(fontSize = 14.sp, color = CmColors.OnPrimary))
    }
}

/** A secondary action; [tone] colours the words when the action means something (a warning, for one). */
@Composable
fun LineButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, tone: Color = CmColors.Text) {
    Box(
        modifier
            .height(44.dp)
            .pressable(RoundedCornerShape(12.dp), CmColors.Fill, true, onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = CmType.Strong.copy(fontSize = 14.sp, color = tone))
    }
}

/** Tertiary text action. */
@Composable
fun TextAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = CmColors.Muted) {
    Box(
        modifier
            .heightIn(min = 46.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = CmType.Body.copy(fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = color))
    }
}

/** Light "Continue with Google" button (prototype `.gbtn`). */
@Composable
fun GoogleButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Row(
        modifier
            .fillMaxWidth()
            .height(54.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = if (enabled) 1f else 0.5f))
            .border(1.dp, CmColors.Line, RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(CmIcons.Google, null, tint = Color(0xFF15161A), modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, style = CmType.Strong.copy(fontWeight = FontWeight.ExtraBold, color = Color(0xFF15161A)))
    }
}

// ------------------------------------------------------------------ controls

/** A segmented control: one choice of a few. */
@Composable
fun <T> Segmented(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(11.dp))
            .background(CmColors.Fill2)
            .padding(2.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        options.forEach { option ->
            val on = option == selected
            val bg by animateColorAsState(if (on) CmColors.Chosen else Color.Transparent, label = "segment")
            Box(
                Modifier
                    .weight(1f)
                    .height(38.dp)
                    .shadow(if (on) 1.dp else 0.dp, RoundedCornerShape(9.dp))
                    .clip(RoundedCornerShape(9.dp))
                    .background(bg)
                    .selectable(on, enabled = enabled, role = Role.Tab) { onSelect(option) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label(option),
                    style = CmType.Strong.copy(
                        fontSize = 13.sp,
                        color = when {
                            !enabled -> CmColors.Dim.copy(alpha = 0.5f)
                            on -> CmColors.Text
                            else -> CmColors.Muted
                        },
                    ),
                )
            }
        }
    }
}

/** Selectable option row with an image (prototype `.opt`). */
@Composable
fun OptionRow(
    image: Int,
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(20.dp)
    Row(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(CmColors.Surface)
            .border(if (selected) 2.dp else 1.dp, if (selected) CmColors.Primary else CmColors.Line, shape)
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(painterResource(image), null, Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)), contentScale = ContentScale.Crop)
        Column(Modifier.weight(1f)) {
            Text(title, style = CmType.Strong)
            Text(subtitle, style = CmType.Small)
        }
        Box(
            Modifier
                .size(22.dp)
                .clip(CircleShape)
                .then(
                    if (selected) {
                        Modifier.background(CmColors.Primary)
                    } else {
                        Modifier.border(1.5.dp, CmColors.wash(0.25f), CircleShape)
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) Icon(CmIcons.Check, null, tint = CmColors.OnPrimary, modifier = Modifier.size(14.dp))
        }
    }
}

/**
 * Labelled text field (prototype `.fld` + `.inp`). Keeps a value/onValueChange API for screens, backed by the
 * state-based text field internally; passwords use [BasicSecureTextField] so they are never echoed or autocorrected.
 */
@Composable
fun CmTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    isError: Boolean = false,
    password: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    monospace: Boolean = false,
    imeAction: ImeAction = ImeAction.Next,
    onIme: () -> Unit = {},
) {
    val state = rememberTextFieldState(value)
    val latestOnChange by rememberUpdatedState(onValueChange)
    val latestValue by rememberUpdatedState(value)
    // External changes (e.g. the view model clearing the password) flow in; typing flows out.
    LaunchedEffect(value) {
        if (state.text.toString() != value) state.setTextAndPlaceCursorAtEnd(value)
    }
    LaunchedEffect(state) {
        snapshotFlow { state.text.toString() }.collect { if (it != latestValue) latestOnChange(it) }
    }
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val shape = RoundedCornerShape(14.dp)
    val borderColor = when {
        isError -> CmColors.Warn.copy(alpha = 0.7f)
        focused -> CmColors.Primary.copy(alpha = 0.6f)
        else -> CmColors.Line
    }
    val textStyle = (if (monospace) CmType.Number else CmType.Body).copy(color = CmColors.Text, fontSize = 15.sp)
    val decorator = TextFieldDecorator { inner ->
        Box(
            Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clip(shape)
                .background(CmColors.Fill2)
                .border(1.dp, borderColor, shape)
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (state.text.isEmpty()) Text(placeholder, style = textStyle.copy(color = CmColors.Dim))
            inner()
        }
    }
    val fieldModifier = Modifier.fillMaxWidth().semantics { contentDescription = label }
    val action = KeyboardActionHandler { onIme() }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = CmType.Label)
        if (password) {
            BasicSecureTextField(
                state = state,
                modifier = fieldModifier,
                textStyle = textStyle,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = imeAction),
                onKeyboardAction = action,
                interactionSource = source,
                cursorBrush = SolidColor(CmColors.Primary),
                decorator = decorator,
            )
        } else {
            BasicTextField(
                state = state,
                modifier = fieldModifier,
                textStyle = textStyle,
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction, autoCorrectEnabled = false),
                onKeyboardAction = action,
                lineLimits = TextFieldLineLimits.SingleLine,
                interactionSource = source,
                cursorBrush = SolidColor(CmColors.Primary),
                decorator = decorator,
            )
        }
    }
}

/** On/off switch (prototype `.tg`). */
@Composable
fun CmToggle(checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val track by animateColorAsState(if (checked) ToggleOn else CmColors.Fill, label = "track")
    val knob by animateDpAsState(if (checked) 22.dp else 2.dp, label = "knob")
    Box(
        modifier
            .size(width = 50.dp, height = 30.dp)
            .clip(CircleShape)
            .background(track)
            .toggleable(checked, role = Role.Switch, onValueChange = onCheckedChange),
    ) {
        Box(Modifier.offset(x = knob, y = 2.dp).size(26.dp).clip(CircleShape).background(Color.White))
    }
}

private val ToggleOn = Color(0xFF5C9A74)

enum class PillTone { Neutral, Coach, Danger }

/** Small status capsule (prototype `.pill`). */
@Composable
fun Pill(text: String, modifier: Modifier = Modifier, tone: PillTone = PillTone.Neutral, dot: Boolean = false) {
    val fg = when (tone) {
        PillTone.Neutral -> CmColors.Muted
        PillTone.Coach -> CmColors.Good
        PillTone.Danger -> CmColors.Warn
    }
    Row(
        modifier
            .height(26.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(CmColors.Fill2)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (dot) Box(Modifier.size(7.dp).clip(CircleShape).background(if (tone == PillTone.Danger) CmColors.Warn else CmColors.Good))
        Text(text, style = CmType.Label.copy(fontSize = 12.sp, color = fg))
    }
}

/** Onboarding progress (prototype `.prog`). */
@Composable
fun ProgressPips(count: Int, reached: Int, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .semantics { contentDescription = "Step ${reached + 1} of $count" },
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        repeat(count) { i ->
            val c by animateColorAsState(if (i <= reached) CmColors.Primary else CmColors.Fill, label = "pip")
            Box(Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(c))
        }
    }
}

/** The coach's face, for the places that only need to say who is speaking. */
@Composable
fun CoachOrb(size: Dp, modifier: Modifier = Modifier, persona: CoachPersona = LocalCoachPersona.current) {
    Image(
        painterResource(CmImages.coachHead(persona)),
        contentDescription = null,
        modifier = modifier.size(size).clip(CircleShape).background(CoachPlate),
        contentScale = ContentScale.Crop,
    )
}

/** Behind the coach's head: dark in both appearances, so a white owl still shows on a white sheet. */
private val CoachPlate = Color(0xFF2C2C30)

/** The personality the player chose, provided once at the root. */
val LocalCoachPersona = staticCompositionLocalOf { CoachPersona.SAGE }

// --------------------------------------------------------------------- dock

data class DockItem(val label: String, val icon: ImageVector)

/** The four-tab dock (Home · Play · Coach · Games). */
@Composable
fun Dock(items: List<DockItem>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(20.dp)
    Row(
        modifier
            .fillMaxWidth()
            .height(64.dp)
            .shadow(10.dp, shape, ambientColor = Color(0x40000000), spotColor = Color(0x40000000))
            .clip(shape)
            .background(CmColors.Surface)
            .border(1.dp, CmColors.Line, shape)
            .selectableGroup(),
    ) {
        items.forEachIndexed { i, item ->
            val on = i == selected
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxSize()
                    .selectable(on, role = Role.Tab) { onSelect(i) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(item.icon, null, tint = if (on) CmColors.Text else CmColors.Dim, modifier = Modifier.size(22.dp))
                Spacer(Modifier.height(4.dp))
                Text(item.label, style = CmType.Label.copy(fontSize = 11.sp, color = if (on) CmColors.Text else CmColors.Dim))
            }
        }
    }
}

// -------------------------------------------------------------------- misc

/** Screen title row (prototype `.ph`). */
@Composable
fun PageTitle(text: String, modifier: Modifier = Modifier, trailing: @Composable (() -> Unit)? = null) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = CmType.display(44), modifier = Modifier.weight(1f))
        trailing?.invoke()
    }
}

/** Round icon button with a glass background. */
@Composable
fun GlassIconButton(icon: ImageVector, contentDescription: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(46.dp)
            .clip(CircleShape)
            .background(CmColors.Surface)
            .border(1.dp, CmColors.Line, CircleShape)
            .clickable(role = Role.Button, onClickLabel = contentDescription, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = CmColors.Text, modifier = Modifier.size(20.dp))
    }
}

/** Centered empty state (prototype `.empty`). */
@Composable
fun EmptyState(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    art: @Composable () -> Unit,
    action: @Composable (() -> Unit)? = null,
) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 30.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        art()
        Text(title, style = CmType.display(34), textAlign = TextAlign.Center)
        Text(body, style = CmType.Lead, textAlign = TextAlign.Center)
        action?.invoke()
    }
}

/** The coach personalities as four faces to pick from, with the chosen one's description underneath. */
@Composable
fun PersonaPicker(selected: CoachPersona, onSelect: (CoachPersona) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CoachPersona.entries.forEach { persona ->
                val on = persona == selected
                val shape = RoundedCornerShape(14.dp)
                Column(
                    Modifier
                        .weight(1f)
                        .clip(shape)
                        .background(if (on) CmColors.Fill else CmColors.Fill2)
                        .border(if (on) 1.5.dp else 0.dp, if (on) CmColors.Primary else Color.Transparent, shape)
                        .selectable(on, role = Role.RadioButton) { onSelect(persona) }
                        .padding(vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    CoachOrb(44.dp, persona = persona)
                    Text(persona.label, style = CmType.Strong.copy(fontSize = 13.sp))
                }
            }
        }
        Text(selected.summary, style = CmType.Small)
    }
}

/**
 * The owl, from pre-rendered frames: it breathes, blinks, mouths a new remark ([speech]) and wears its [mood].
 * [onClick], when given, is what tapping the owl asks.
 */
@Composable
fun CoachFigure(
    mood: CoachMood,
    speech: String?,
    modifier: Modifier = Modifier,
    persona: CoachPersona = LocalCoachPersona.current,
    size: Dp = 108.dp,
    onClick: (() -> Unit)? = null,
) {
    var blinking by remember { mutableStateOf(false) }
    var talking by remember { mutableStateOf(false) }
    LaunchedEffect(persona) {
        while (true) {
            delay(3_600)
            blinking = true
            delay(130)
            blinking = false
        }
    }
    LaunchedEffect(speech) {
        if (speech != null) {
            repeat((speech.length / 16).coerceIn(3, 9)) {
                talking = true
                delay(140)
                talking = false
                delay(110)
            }
        }
        talking = false
    }
    val breath by rememberInfiniteTransition(label = "breath")
        .animateFloat(1f, 1.015f, infiniteRepeatable(tween(2_400), RepeatMode.Reverse), label = "breath")
    val frame = when {
        talking -> CoachMood.TALK
        blinking -> CoachMood.BLINK
        else -> mood
    }
    val tap = if (onClick == null) {
        Modifier
    } else {
        Modifier
            .clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "Ask ${persona.label}" }
    }
    Image(
        painterResource(CmImages.coach(persona, frame)), null,
        contentScale = ContentScale.Fit,
        modifier = modifier
            // The frames are 360 by 440.
            .size(width = size * (360f / 440f), height = size)
            .graphicsLayer {
                scaleY = breath
                transformOrigin = TransformOrigin(0.5f, 1f)
            }
            .then(tap),
    )
}
