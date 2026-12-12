package app.chessmind.feature.coach

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.chessmind.designsystem.CmColors
import app.chessmind.designsystem.CmIcons
import app.chessmind.designsystem.CoachOrb
import app.chessmind.designsystem.EmptyState
import app.chessmind.designsystem.GlassIconButton
import app.chessmind.designsystem.GoldButton
import app.chessmind.designsystem.PageTitle
import app.chessmind.designsystem.ProgressPips
import app.chessmind.designsystem.SpotBackground

/** Coach tab. Until the player has 3 analysed games (M7) this is the prototype's empty state. */
@Composable
fun CoachScreen(gamesPlayed: Int = 0, onPlayCoached: () -> Unit, onOpenSettings: () -> Unit) {
    SpotBackground(spot = CmColors.Emerald.copy(alpha = 0.10f)) {
        Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Spacer(Modifier.height(10.dp))
            PageTitle("Coach") { GlassIconButton(CmIcons.Settings, "Coaching settings", onOpenSettings) }
            EmptyState(
                title = "I’m still getting to know your game",
                body = "Play 3 games and I’ll start to see patterns: what you do well, and what keeps costing you.",
                art = { CoachOrb(84.dp) },
                action = {
                    Column {
                        ProgressPips(3, gamesPlayed.coerceAtMost(3) - 1, Modifier.width(180.dp).padding(bottom = 18.dp))
                        GoldButton("Play a coached game", onPlayCoached)
                    }
                },
            )
        }
    }
}
