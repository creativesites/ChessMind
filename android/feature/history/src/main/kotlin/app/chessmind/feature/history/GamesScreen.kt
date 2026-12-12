package app.chessmind.feature.history

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import app.chessmind.designsystem.CmColors
import app.chessmind.designsystem.CmImages
import app.chessmind.designsystem.EmptyState
import app.chessmind.designsystem.GoldButton
import app.chessmind.designsystem.PageTitle
import app.chessmind.designsystem.SpotBackground

/** Games tab. Game records arrive with M3; until then this is the prototype's empty state. */
@Composable
fun GamesScreen(onPlayFirst: () -> Unit) {
    SpotBackground(spot = CmColors.Gold.copy(alpha = 0.08f)) {
        Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Spacer(Modifier.height(10.dp))
            PageTitle("Games")
            EmptyState(
                title = "Your games will live here",
                body = "Every game is saved with its replay and key moments, online or not.",
                art = { Image(painterResource(CmImages.portrait("ada")), null, Modifier.size(110.dp).clip(RoundedCornerShape(32.dp))) },
                action = { GoldButton("Play your first game", onPlayFirst) },
            )
        }
    }
}
