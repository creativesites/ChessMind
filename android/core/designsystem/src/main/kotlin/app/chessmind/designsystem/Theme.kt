package app.chessmind.designsystem

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** The colours of one appearance (docs/design/prototype-v5/css/app.css). */
@Immutable
data class CmPalette(
    val dark: Boolean,
    val bg: Color,
    val surface: Color,
    val raised: Color,
    val chosen: Color,
    val text: Color,
    val muted: Color,
    val dim: Color,
    val primary: Color,
    val onPrimary: Color,
    val good: Color,
    val warn: Color,
    val line: Color,
    val fill: Color,
    val fill2: Color,
) {
    companion object {
        val Dark = CmPalette(
            dark = true,
            bg = Color(0xFF0B0B0C), surface = Color(0xFF161618), raised = Color(0xFF232326), chosen = Color(0xFF48484D),
            text = Color(0xFFF5F5F7), muted = Color(0xFFB4B4BA), dim = Color(0xFF84848B),
            primary = Color(0xFFF5F5F7), onPrimary = Color(0xFF101012),
            good = Color(0xFF7CC4A5), warn = Color(0xFFF0907C),
            line = Color(0x17FFFFFF), fill = Color(0x3D787880), fill2 = Color(0x21787880),
        )
        val Light = CmPalette(
            dark = false,
            bg = Color(0xFFF4F4F6), surface = Color(0xFFFFFFFF), raised = Color(0xFFFFFFFF), chosen = Color(0xFFFFFFFF),
            text = Color(0xFF1D1D1F), muted = Color(0xFF4C4C51), dim = Color(0xFF6E6E75),
            primary = Color(0xFF1D1D1F), onPrimary = Color(0xFFFFFFFF),
            good = Color(0xFF1F7355), warn = Color(0xFFB23C28),
            line = Color(0x17000000), fill = Color(0x2B787880), fill2 = Color(0x1A787880),
        )
    }
}

/**
 * The colours in use. Quiet and neutral: black, white and greys carry the interface; colour appears only where it means
 * something ([Good] for support and good moves, [Warn] for threats and mistakes).
 *
 * The values follow [ChessMindTheme]'s appearance. They are snapshot state, so anything that reads them while composing
 * or drawing updates when the appearance changes.
 */
object CmColors {
    var palette: CmPalette by mutableStateOf(CmPalette.Dark)
        internal set

    val Bg get() = palette.bg
    val Surface get() = palette.surface
    val Raised get() = palette.raised
    val Chosen get() = palette.chosen
    val Text get() = palette.text
    val Muted get() = palette.muted
    val Dim get() = palette.dim
    val Primary get() = palette.primary
    val OnPrimary get() = palette.onPrimary
    val Good get() = palette.good
    val Warn get() = palette.warn
    val Line get() = palette.line
    val Fill get() = palette.fill
    val Fill2 get() = palette.fill2

    /** A faint tint of the text colour: lighter than the page when dark, darker when light. */
    fun wash(alpha: Float): Color = palette.text.copy(alpha = alpha)
}

object CmFonts {
    /** The system's own type (Roboto, or the maker's choice), so the app reads like the rest of the phone. */
    val Sans: FontFamily = FontFamily.Default
}

object CmType {
    /** Hero names and screen titles ("Play", "Marco Reyes"). */
    fun display(size: Int): TextStyle {
        // The old serif ran small; the system face needs less size for the same presence.
        val s = size * 0.72f
        return TextStyle(
            fontFamily = CmFonts.Sans, fontWeight = FontWeight.Bold, fontSize = s.sp, lineHeight = (s * 1.15f).sp,
            letterSpacing = (-0.022).em, color = CmColors.Text,
        )
    }

    val Title get() = display(40)
    val Body get() = TextStyle(fontFamily = CmFonts.Sans, fontSize = 15.sp, lineHeight = 21.sp, color = CmColors.Text)
    val Lead get() = Body.copy(color = CmColors.Muted)
    val Small get() = TextStyle(fontFamily = CmFonts.Sans, fontSize = 12.5.sp, lineHeight = 17.sp, color = CmColors.Muted)
    val Label get() = TextStyle(fontFamily = CmFonts.Sans, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = CmColors.Muted)
    val Kicker get() = TextStyle(fontFamily = CmFonts.Sans, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = CmColors.Dim)
    val Strong get() = TextStyle(fontFamily = CmFonts.Sans, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = CmColors.Text)

    /** Clocks, ratings and counts: digits of equal width, so they don't shift as they change. */
    val Number get() = TextStyle(
        fontFamily = CmFonts.Sans, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum",
        color = CmColors.Text,
    )
}

/** @param dark the appearance to use; the caller resolves "follow the system". */
@Composable
fun ChessMindTheme(dark: Boolean = true, content: @Composable () -> Unit) {
    val palette = if (dark) CmPalette.Dark else CmPalette.Light
    // Set before the content composes, so the first frame already has the right colours.
    CmColors.palette = palette
    val scheme = (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = palette.primary,
        onPrimary = palette.onPrimary,
        secondary = palette.good,
        error = palette.warn,
        background = palette.bg,
        onBackground = palette.text,
        surface = palette.surface,
        onSurface = palette.text,
        surfaceContainer = palette.surface,
        surfaceContainerHigh = palette.raised,
        surfaceContainerLow = palette.surface,
        onSurfaceVariant = palette.muted,
        outline = palette.line,
    )
    MaterialTheme(
        colorScheme = scheme,
        typography = MaterialTheme.typography.run {
            copy(
                bodyLarge = CmType.Body, bodyMedium = CmType.Body, bodySmall = CmType.Small,
                labelLarge = CmType.Strong, labelMedium = CmType.Label, labelSmall = CmType.Kicker,
                titleLarge = CmType.Strong.copy(fontSize = 17.sp), titleMedium = CmType.Strong,
                headlineLarge = CmType.Title, headlineMedium = CmType.display(34), displayLarge = CmType.display(60),
            )
        },
        content = content,
    )
}
