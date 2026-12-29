package app.chessmind.designsystem

import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Line icons from the prototype (24×24, 1.8 stroke). Tinted by the caller. */
object CmIcons {
    private fun icon(name: String, vararg paths: String, stroke: Float = 1.8f): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            paths.forEach {
                addPath(
                    pathData = addPathNodes(it),
                    stroke = SolidColor(Color.White),
                    strokeLineWidth = stroke,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }.build()

    val Home = icon("home", "M3 10.5 12 3l9 7.5V20a1 1 0 0 1-1 1h-5v-6H9v6H4a1 1 0 0 1-1-1z")
    val Play = icon("play", "M9 21h6M10 17h4l1-6h-6zM9 11c-1.5-1-2-2.6-1.4-4.2C8.3 5 10 4 12 4s3.7 1 4.4 2.8c.6 1.6.1 3.2-1.4 4.2")
    val Coach = icon("coach", "M12 2.5 14.2 9.8 21.5 12 14.2 14.2 12 21.5 9.8 14.2 2.5 12 9.8 9.8z")
    val Games = icon("games", "M8 6h12M8 12h12M8 18h12M4 6h.01M4 12h.01M4 18h.01")
    val Back = icon("back", "m15 18-6-6 6-6")
    val Forward = icon("forward", "m9 18 6-6-6-6")
    val Globe = icon("globe", "M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18", "M3 12h18", "M12 3c2.5 2.6 3.8 5.6 3.8 9s-1.3 6.4-3.8 9c-2.5-2.6-3.8-5.6-3.8-9S9.5 5.6 12 3")
    val Settings = icon("settings", "M4 6h10M18 6h2M4 12h4M12 12h8M4 18h12M20 18h0", "M14 6a2 2 0 1 0 4 0a2 2 0 1 0 -4 0", "M8 12a2 2 0 1 0 4 0a2 2 0 1 0 -4 0", "M16 18a2 2 0 1 0 4 0a2 2 0 1 0 -4 0")
    val Check = icon("check", "M5 12.5 10 17.5 19 7.5", stroke = 2.2f)
    val Google = icon("google", "M22 12a10 10 0 1 1-10-10", "M12 12h8", stroke = 2.4f)
    val ChevronDown = icon("chevron-down", "m6 9 6 6 6-6")
    val More = icon("more", "M5 12h.01M12 12h.01M19 12h.01", stroke = 3.2f)
    val Takeback = icon("takeback", "M9 14 4 9l5-5", "M4 9h11a5 5 0 0 1 0 10h-3")
    val Layers = icon("layers", "M12 3 3 8l9 5 9-5zM3 16l9 5 9-5M3 12l9 5 9-5")
    val Target = icon("target", "M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18", "M12 8a4 4 0 1 0 0 8a4 4 0 1 0 0-8")
    val Moves = icon("moves", "M4 7h16M4 12h16M4 17h10")
    val Draw = icon("draw", "M7 11h10M7 15h10", "M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18")
    val Flip = icon("flip", "M20 11a8 8 0 0 0-14.9-3M4 4v4h4M4 13a8 8 0 0 0 14.9 3M20 20v-4h-4")
    val Resign = icon("resign", "M5 21V4h11l-2 4 2 4H5")
    val Close = icon("close", "M6 6l12 12M18 6 6 18")
    val First = icon("first", "M6 6v12", "m17 18-6-6 6-6")
    val Last = icon("last", "M18 6v12", "m7 18 6-6-6-6")
    val PrevKey = icon("prev-key", "m14 18-6-6 6-6", "M19 9.5 21.5 12 19 14.5 16.5 12z")
    val NextKey = icon("next-key", "m10 18 6-6-6-6", "M5 9.5 7.5 12 5 14.5 2.5 12z")
    val Autoplay = icon("autoplay", "M8 5.5v13l10.5-6.5z")
    val Pause = icon("pause", "M9 6v12M15 6v12", stroke = 2.4f)
    val Report = icon("report", "M4 20h16", "M7 16v-5M12 16V6M17 16v-8")
}
