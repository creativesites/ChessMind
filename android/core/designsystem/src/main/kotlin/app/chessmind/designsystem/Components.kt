package app.chessmind.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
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

// ------------------------------------------------------------------ surfaces

/** The page backdrop: ink with a coloured spotlight from above (prototype `.spot`). */
@Composable
fun SpotBackground(
    spot: Color = CmColors.Gold.copy(alpha = 0.18f),
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(0f to CmColors.InkRaised, 0.6f to CmColors.Ink))
            .drawBehind {
                drawRect(
                    Brush.radialGradient(
                        listOf(spot, Color.Transparent),
                        center = Offset(size.width / 2, size.height * 0.3f),
                        radius = size.width * 1.1f,
                    ),
                )
                drawRect(
                    Brush.radialGradient(
                        listOf(CmColors.Emerald.copy(alpha = 0.05f), Color.Transparent),
                        center = Offset(size.width / 2, size.height * 1.1f),
                        radius = size.width * 1.5f,
                    ),
                )
            },
        content = content,
    )
}

/** Translucent card (prototype `.glass`). Real backdrop blur arrives with the board screens (API 31+ only). */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    radius: Dp = 22.dp,
    border: Color = CmColors.Line,
    background: Color = CmColors.Glass,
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

/** Emerald coach panel (prototype `.bubble`): only the coach speaks in emerald. */
@Composable
fun CoachBubble(text: @Composable () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xCC0E221C), Color(0xDB0A1012))))
            .border(1.dp, CmColors.Emerald.copy(alpha = 0.22f), shape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        CoachOrb(size = 18.dp, modifier = Modifier.padding(top = 2.dp))
        text()
    }
}

// ------------------------------------------------------------------- buttons

/** Primary action: gold with a pressed 3D edge (prototype `.btn-gold`). */
@Composable
fun GoldButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leading: ImageVector? = null,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val drop by animateDpAsState(if (pressed) 3.dp else 0.dp, tween(90), label = "drop")
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier
            .fillMaxWidth()
            .height(63.dp)
            .semantics(mergeDescendants = true) {}
            .clickable(source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick),
    ) {
        // The edge underneath.
        Box(
            Modifier
                .fillMaxWidth()
                .height(58.dp)
                .offset(y = 5.dp)
                .clip(shape)
                .background(Color(0xFF6B4C1C).copy(alpha = if (enabled) 1f else 0.4f)),
        )
        Row(
            Modifier
                .fillMaxWidth()
                .height(58.dp)
                .offset(y = drop)
                .clip(shape)
                .background(
                    Brush.verticalGradient(listOf(Color(0xFFF7DFA8), Color(0xFFE4BA6E), Color(0xFFC5954C))),
                    alpha = if (enabled) 1f else 0.45f,
                )
                .drawBehind {
                    drawRect(Color.White.copy(alpha = 0.75f), size = size.copy(height = 1.dp.toPx()))
                },
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leading != null) {
                Icon(leading, null, tint = Color(0xFF2A1C06), modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(10.dp))
            }
            Text(text, style = TextStyle(fontFamily = CmFonts.Sans, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = Color(0xFF2A1C06)))
        }
    }
}

/** Coach action (prototype `.btn-em`). */
@Composable
fun CoachButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier
            .height(49.dp)
            .clickable(source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick),
    ) {
        Box(Modifier.fillMaxWidth().height(46.dp).offset(y = 3.dp).clip(shape).background(Color(0xFF146F55)))
        Box(
            Modifier
                .fillMaxWidth()
                .height(46.dp)
                .offset(y = if (pressed) 2.dp else 0.dp)
                .clip(shape)
                .background(Brush.verticalGradient(listOf(Color(0xFF8DFAD6), Color(0xFF3FD9A6))), alpha = if (enabled) 1f else 0.45f)
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(text, style = CmType.Strong.copy(fontSize = 14.sp, color = Color(0xFF03231A)))
        }
    }
}

/** Secondary outline action (prototype `.btn-line`). */
@Composable
fun LineButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, tone: Color = CmColors.Emerald) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier
            .height(46.dp)
            .clip(shape)
            .background(tone.copy(alpha = 0.06f))
            .border(1.dp, tone.copy(alpha = 0.35f), shape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = CmType.Strong.copy(fontSize = 14.sp, color = if (tone == CmColors.Emerald) Color(0xFFCFF7EA) else tone))
    }
}

/** Tertiary text action (prototype `.btn-txt`). */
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
            .background(CmColors.Text.copy(alpha = if (enabled) 1f else 0.5f))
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

/** Segmented control (prototype `.sg`; `coach = true` is the emerald `.sg.em` variant). */
@Composable
fun <T> Segmented(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    coach: Boolean = false,
    enabled: Boolean = true,
) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color.White.copy(alpha = 0.04f))
            .border(1.dp, CmColors.Line, shape)
            .padding(4.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEach { option ->
            val on = option == selected
            val bg by animateColorAsState(
                when {
                    !on -> Color.Transparent
                    coach -> CmColors.Emerald.copy(alpha = 0.16f)
                    else -> Color.White.copy(alpha = 0.12f)
                },
                label = "segment",
            )
            Box(
                Modifier
                    .weight(1f)
                    .height(38.dp)
                    .clip(RoundedCornerShape(10.dp))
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
                            on && coach -> Color(0xFFCFF7EA)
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
            .background(if (selected) CmColors.Gold.copy(alpha = 0.08f) else CmColors.Glass)
            .border(1.dp, if (selected) CmColors.Gold.copy(alpha = 0.6f) else CmColors.Line, shape)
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
                        Modifier.background(CmColors.Gold)
                    } else {
                        Modifier.border(1.5.dp, Color.White.copy(alpha = 0.2f), CircleShape)
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) Icon(CmIcons.Check, null, tint = Color(0xFF2A1C06), modifier = Modifier.size(14.dp))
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
        isError -> CmColors.Coral.copy(alpha = 0.7f)
        focused -> CmColors.Gold.copy(alpha = 0.6f)
        else -> CmColors.Line
    }
    val textStyle = (if (monospace) CmType.Number else CmType.Body).copy(color = CmColors.Text, fontSize = 15.sp)
    val decorator = TextFieldDecorator { inner ->
        Box(
            Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clip(shape)
                .background(Color.White.copy(alpha = 0.04f))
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
                cursorBrush = SolidColor(CmColors.Gold),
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
                cursorBrush = SolidColor(CmColors.Gold),
                decorator = decorator,
            )
        }
    }
}

/** On/off switch (prototype `.tg`). */
@Composable
fun CmToggle(checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val track by animateColorAsState(if (checked) Color(0xFF3FD9A6) else Color.White.copy(alpha = 0.12f), label = "track")
    val knob by animateDpAsState(if (checked) 22.dp else 2.dp, label = "knob")
    Box(
        modifier
            .size(width = 50.dp, height = 30.dp)
            .clip(CircleShape)
            .background(track)
            .toggleable(checked, role = Role.Switch, onValueChange = onCheckedChange),
    ) {
        Box(Modifier.offset(x = knob, y = 2.dp).size(26.dp).clip(CircleShape).background(CmColors.Text))
    }
}

enum class PillTone { Neutral, Coach, Danger }

/** Small status capsule (prototype `.pill`). */
@Composable
fun Pill(text: String, modifier: Modifier = Modifier, tone: PillTone = PillTone.Neutral, dot: Boolean = false) {
    val (fg, bg, line) = when (tone) {
        PillTone.Neutral -> Triple(CmColors.Muted, Color.White.copy(alpha = 0.05f), CmColors.Line)
        PillTone.Coach -> Triple(CmColors.EmeraldText, CmColors.Emerald.copy(alpha = 0.08f), CmColors.Emerald.copy(alpha = 0.3f))
        PillTone.Danger -> Triple(Color(0xFFFFC2B2), CmColors.Coral.copy(alpha = 0.08f), CmColors.Coral.copy(alpha = 0.35f))
    }
    val shape = RoundedCornerShape(999.dp)
    Row(
        modifier
            .height(26.dp)
            .clip(shape)
            .background(bg)
            .border(1.dp, line, shape)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (dot) Box(Modifier.size(7.dp).clip(CircleShape).background(if (tone == PillTone.Danger) CmColors.Coral else CmColors.Emerald))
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
            val c by animateColorAsState(if (i <= reached) CmColors.Gold else Color.White.copy(alpha = 0.1f), label = "pip")
            Box(Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(c))
        }
    }
}

/** The coach's emerald sphere (prototype `.orb`), breathing unless animations are off. */
@Composable
fun CoachOrb(size: Dp, modifier: Modifier = Modifier, animate: Boolean = true) {
    val breathe = if (animate) {
        val t = rememberInfiniteTransition(label = "orb")
        t.animateFloat(1f, 1.06f, infiniteRepeatable(tween(1900, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "breathe").value
    } else {
        1f
    }
    Canvas(modifier.size(size).scale(breathe)) {
        val r = this.size.minDimension / 2
        drawCircle(Brush.radialGradient(listOf(CmColors.Emerald.copy(alpha = 0.35f), Color.Transparent), radius = r * 2.2f), radius = r * 2.2f)
        drawCircle(
            Brush.radialGradient(
                0f to Color(0xFFF0FFF9), 0.28f to Color(0xFF7CF7CF), 0.58f to Color(0xFF1FB389), 1f to Color(0xFF063325),
                center = Offset(this.size.width * 0.34f, this.size.height * 0.3f),
                radius = r * 1.4f,
            ),
            radius = r,
        )
    }
}

// --------------------------------------------------------------------- dock

data class DockItem(val label: String, val icon: ImageVector)

/** The four-tab dock (Home · Play · Coach · Games). */
@Composable
fun Dock(items: List<DockItem>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(24.dp)
    Row(
        modifier
            .fillMaxWidth()
            .height(66.dp)
            .clip(shape)
            .background(Color(0xE611131B))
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
                Icon(item.icon, null, tint = if (on) CmColors.Gold else CmColors.Dim, modifier = Modifier.size(22.dp))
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
            .background(CmColors.Glass)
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
