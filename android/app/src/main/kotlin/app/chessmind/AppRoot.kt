package app.chessmind

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import app.chessmind.designsystem.CmColors
import app.chessmind.designsystem.CmIcons
import app.chessmind.designsystem.Dock
import app.chessmind.designsystem.DockItem
import app.chessmind.feature.auth.AccountMode
import app.chessmind.feature.auth.AccountStep
import app.chessmind.feature.coach.CoachScreen
import app.chessmind.feature.history.GamesScreen
import app.chessmind.feature.home.HomeScreen
import app.chessmind.feature.onboarding.OnboardingScreen
import app.chessmind.feature.play.PlayScreen
import app.chessmind.feature.settings.SettingsScreen
import app.chessmind.model.Opponent
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable data object HomeRoute
@Serializable data class PlayRoute(val opponentId: String? = null, val online: Boolean = false)
@Serializable data object CoachRoute
@Serializable data object GamesRoute
@Serializable data object SettingsRoute

@Composable
fun AppRoot(viewModel: AppViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Box(Modifier.fillMaxSize().background(CmColors.Ink)) {
        Crossfade(state, label = "app") { s ->
            when (s) {
                AppState.Loading -> Unit // the splash screen stays up until this resolves (MainActivity)
                AppState.Onboarding -> OnboardingScreen(
                    onFinished = {}, // AppViewModel moves to Main when preferences say onboarding is complete
                    accountStep = { signInOnly, onSignedIn ->
                        AccountStep(
                            initialMode = if (signInOnly) AccountMode.SIGN_IN else AccountMode.CREATE,
                            onSignedIn = { onSignedIn(it.created, it.verificationSent) },
                        )
                    },
                )
                AppState.Main -> MainShell()
            }
        }
    }
}

private val TABS = listOf(
    DockItem("Home", CmIcons.Home),
    DockItem("Play", CmIcons.Play),
    DockItem("Coach", CmIcons.Coach),
    DockItem("Games", CmIcons.Games),
)

@Composable
private fun MainShell() {
    val nav = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val entry by nav.currentBackStackEntryAsState()
    val dest = entry?.destination
    val selected = when {
        dest?.hasRoute<PlayRoute>() == true -> 1
        dest?.hasRoute<CoachRoute>() == true -> 2
        dest?.hasRoute<GamesRoute>() == true -> 3
        else -> 0
    }
    val showDock = dest?.hasRoute<SettingsRoute>() != true

    fun tab(route: Any) = nav.navigate(route) {
        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }

    // Matches are built in M3/M4. Until then say so plainly rather than open a fake game.
    val comingSoon: (Opponent) -> Unit = { o ->
        scope.launch { snackbar.showSnackbar("Games against ${o.firstName} arrive in the next build.") }
    }

    Box(Modifier.fillMaxSize()) {
        NavHost(nav, startDestination = HomeRoute) {
            composable<HomeRoute> {
                HomeScreen(
                    onOpenSettings = { nav.navigate(SettingsRoute) },
                    onOpenCoach = { tab(CoachRoute) },
                    onEnterMatch = comingSoon,
                    onPlayOnline = { tab(PlayRoute(online = true)) },
                )
            }
            composable<PlayRoute> {
                val r = it.toRoute<PlayRoute>()
                PlayScreen(onChallenge = comingSoon, initialOpponentId = r.opponentId, startOnline = r.online)
            }
            composable<CoachRoute> {
                CoachScreen(onPlayCoached = { tab(PlayRoute()) }, onOpenSettings = { nav.navigate(SettingsRoute) })
            }
            composable<GamesRoute> { GamesScreen(onPlayFirst = { tab(PlayRoute()) }) }
            composable<SettingsRoute> {
                SettingsScreen(onBack = { nav.popBackStack() }, appVersion = BuildConfig.VERSION_NAME)
            }
        }
        if (showDock) {
            Dock(
                TABS, selected,
                onSelect = { i -> tab(listOf(HomeRoute, PlayRoute(), CoachRoute, GamesRoute)[i]) },
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp),
            )
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 90.dp)) {
            androidx.compose.material3.Snackbar(containerColor = CmColors.InkRaised, contentColor = CmColors.Text) { Text(it.visuals.message) }
        }
    }
}
