package app.chessmind.designsystem

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.chessmind.core.designsystem.R

/**
 * Night Match design tokens (docs/UI_REFERENCE.md §1).
 * Colour roles are semantic: emerald = the coach speaking, coral = danger, gold = you.
 */
object CmColors {
    val Ink = Color(0xFF07080C)
    val InkRaised = Color(0xFF0B0D13)
    val Text = Color(0xFFF4EFE6)
    val Muted = Color(0xFFA9ABB6)
    val Dim = Color(0xFF858895)
    val Gold = Color(0xFFE6C27A)
    val Emerald = Color(0xFF5CF2C0)
    val EmeraldText = Color(0xFFBFF5E3)
    val Coral = Color(0xFFFF7D5C)
    val CoralText = Color(0xFFFFB39E)
    val Glass = Color(0x9E11131B)
    val Line = Color(0x17FFFFFF)
}

object CmFonts {
    val Serif = FontFamily(
        Font(R.font.instrument_serif_regular, FontWeight.Normal),
        Font(R.font.instrument_serif_regular_italic, FontWeight.Normal, FontStyle.Italic),
    )
    val Sans = FontFamily(
        Font(R.font.manrope_regular, FontWeight.Normal),
        Font(R.font.manrope_medium, FontWeight.Medium),
        Font(R.font.manrope_semibold, FontWeight.SemiBold),
        Font(R.font.manrope_bold, FontWeight.Bold),
        Font(R.font.manrope_extrabold, FontWeight.ExtraBold),
    )
    val Mono = FontFamily(
        Font(R.font.jetbrains_mono_regular, FontWeight.Normal),
        Font(R.font.jetbrains_mono_semibold, FontWeight.SemiBold),
    )
}

object CmType {
    /** Hero names and screen titles ("ChessMind", "Marco Reyes"). */
    fun display(size: Int) = TextStyle(fontFamily = CmFonts.Serif, fontSize = size.sp, lineHeight = (size * 1.02).sp, letterSpacing = (-0.01).em, color = CmColors.Text)
    val Title = display(40)
    val Body = TextStyle(fontFamily = CmFonts.Sans, fontSize = 15.sp, lineHeight = 21.sp, color = CmColors.Text)
    val Lead = Body.copy(color = CmColors.Muted)
    val Small = TextStyle(fontFamily = CmFonts.Sans, fontSize = 12.5.sp, lineHeight = 17.sp, color = CmColors.Muted)
    val Label = TextStyle(fontFamily = CmFonts.Sans, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = CmColors.Muted)
    val Kicker = TextStyle(fontFamily = CmFonts.Sans, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, color = CmColors.Muted)
    val Strong = TextStyle(fontFamily = CmFonts.Sans, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = CmColors.Text)
    val Number = TextStyle(fontFamily = CmFonts.Mono, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.02).em, color = CmColors.Text)
}

@Composable
fun ChessMindTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = CmColors.Gold,
            onPrimary = Color(0xFF2A1C06),
            secondary = CmColors.Emerald,
            onSecondary = Color(0xFF03231A),
            error = CmColors.Coral,
            background = CmColors.Ink,
            onBackground = CmColors.Text,
            surface = CmColors.InkRaised,
            onSurface = CmColors.Text,
            onSurfaceVariant = CmColors.Muted,
            outline = CmColors.Line,
        ),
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
