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
import app.chessmind.feature.history.ReplayRoute
import app.chessmind.feature.review.ReviewRoute
import app.chessmind.feature.coach.ProgressRoute
import app.chessmind.feature.coach.ProgressScreen
import app.chessmind.feature.coach.SkillRoute
import app.chessmind.feature.coach.SkillScreen
import app.chessmind.feature.coach.ThinkRoute
import app.chessmind.feature.coach.ThinkScreen
import app.chessmind.feature.review.ReviewScreen
import app.chessmind.review.ReviewService
import app.chessmind.feature.history.ReplayScreen
import app.chessmind.feature.home.HomeScreen
import app.chessmind.feature.match.MatchRoute
import app.chessmind.feature.match.MatchScreen
import app.chessmind.feature.onboarding.OnboardingScreen
import app.chessmind.feature.play.PlayScreen
import app.chessmind.feature.settings.SettingsScreen
import app.chessmind.feature.world.WorldExit
import app.chessmind.feature.world.WorldScreen
import app.chessmind.model.MatchSetup
import app.chessmind.model.Opponents
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable data object WorldRoute
@Serializable data object HomeRoute
@Serializable data class PlayRoute(val opponentId: String? = null, val online: Boolean = false, val openSetup: Boolean = false, val lessonId: String? = null)
@Serializable data object CoachRoute
@Serializable data object GamesRoute
@Serializable data object SettingsRoute

@Composable
fun AppRoot(viewModel: AppViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val world by viewModel.worldAvailable.collectAsStateWithLifecycle()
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
                AppState.Main -> MainShell(world, viewModel::worldFailed)
            }
        }
    }
}

private val CLASSIC_TABS = listOf(
    DockItem("Home", CmIcons.Home),
    DockItem("Play", CmIcons.Play),
    DockItem("Coach", CmIcons.Coach),
    DockItem("Games", CmIcons.Games),
)

@Composable
private fun MainShell(world: Boolean, onWorldFailed: () -> Unit) {
    val nav = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val entry by nav.currentBackStackEntryAsState()
    val dest = entry?.destination
    // The island is one more tab, in front, when this phone can run it.
    val tabs = if (world) listOf(DockItem("Island", CmIcons.Globe)) + CLASSIC_TABS else CLASSIC_TABS
    val onWorld = world && (dest == null || dest.hasRoute<WorldRoute>())
    val selected = (if (world) 1 else 0) + when {
        dest?.hasRoute<PlayRoute>() == true -> 1
        dest?.hasRoute<CoachRoute>() == true -> 2
        dest?.hasRoute<GamesRoute>() == true -> 3
        else -> 0
    }
    val showDock = !onWorld && dest?.hasRoute<SettingsRoute>() != true && dest?.hasRoute<MatchRoute>() != true &&
        dest?.hasRoute<ReplayRoute>() != true && dest?.hasRoute<ReviewRoute>() != true &&
        dest?.hasRoute<SkillRoute>() != true && dest?.hasRoute<ProgressRoute>() != true && dest?.hasRoute<ThinkRoute>() != true

    fun tab(route: Any) = nav.navigate(route) {
        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }

    val startMatch: (MatchSetup) -> Unit = { setup -> nav.navigate(MatchRoute.from(setup)) }
    val leaveMatch: () -> Unit = { if (!nav.popBackStack()) tab(HomeRoute) }

    Box(Modifier.fillMaxSize()) {
        // Under the classic screens rather than in the NavHost, so the island is still there when they close.
        if (world) {
            WorldScreen(
                active = onWorld,
                onExit = { e ->
                    when (e) {
                        WorldExit.Settings -> nav.navigate(SettingsRoute)
                        WorldExit.Progress -> nav.navigate(ProgressRoute)
                        WorldExit.Classic -> nav.navigate(HomeRoute)
                        is WorldExit.Review -> nav.navigate(ReviewRoute(e.gameId))
                    }
                },
                onUnavailable = onWorldFailed,
            )
            if (!onWorld) Box(Modifier.fillMaxSize().background(CmColors.Ink))
        }
        NavHost(nav, startDestination = if (world) WorldRoute else HomeRoute) {
            composable<WorldRoute> {}
            composable<HomeRoute> {
                HomeScreen(
                    onOpenSettings = { nav.navigate(SettingsRoute) },
                    onOpenCoach = { tab(CoachRoute) },
                    onEnterMatch = { o -> tab(PlayRoute(opponentId = o.id, openSetup = true)) },
                    onResume = { m -> nav.navigate(MatchRoute.resume(m.opponent.id, m.gameId)) },
                    onPlayOnline = { tab(PlayRoute(online = true)) },
                )
            }
            composable<PlayRoute> {
                val r = it.toRoute<PlayRoute>()
                PlayScreen(onStartMatch = startMatch, initialOpponentId = r.opponentId, startOnline = r.online, openSetup = r.openSetup, initialLesson = r.lessonId)
            }
            composable<CoachRoute> {
                CoachScreen(
                    onPlayCoached = { tab(PlayRoute()) },
                    onOpenSettings = { nav.navigate(SettingsRoute) },
                    onSkill = { skill -> nav.navigate(SkillRoute(skill.name)) },
                    onProgress = { nav.navigate(ProgressRoute) },
                    onThink = { skill -> nav.navigate(ThinkRoute(skill?.name)) },
                    onLesson = { id -> tab(PlayRoute(opponentId = Opponents.elena.id, openSetup = true, lessonId = id)) },
                )
            }
            composable<GamesRoute> {
                GamesScreen(
                    onPlayFirst = { tab(PlayRoute()) },
                    onResume = { g -> nav.navigate(MatchRoute.resume(g.opponentId, g.id)) },
                    // Finished games open their review; short or unfinished ones the plain replay.
                    onOpen = { g ->
                        if (g.isFinished && g.moves.size >= ReviewService.MIN_PLIES) nav.navigate(ReviewRoute(g.id)) else nav.navigate(ReplayRoute(g.id))
                    },
                )
            }
            composable<MatchRoute> {
                MatchScreen(
                    onLeave = leaveMatch,
                    onNewOpponent = { nav.popBackStack(); tab(PlayRoute()) },
                    onHome = { nav.popBackStack(); tab(HomeRoute) },
                    onReview = { id -> nav.navigate(ReviewRoute(id)) { popUpTo<MatchRoute> { inclusive = true } } },
                )
            }
            composable<ReplayRoute> { ReplayScreen(onBack = { nav.popBackStack() }) }
            composable<SkillRoute> {
                SkillScreen(
                    onBack = { nav.popBackStack() },
                    onOpenGame = { id -> nav.navigate(ReviewRoute(id)) },
                    onThink = { skill -> nav.navigate(ThinkRoute(skill.name)) },
                )
            }
            composable<ProgressRoute> { ProgressScreen(onBack = { nav.popBackStack() }) }
            composable<ThinkRoute> { ThinkScreen(onBack = { nav.popBackStack() }) }
            composable<ReviewRoute> { ReviewScreen(onBack = { if (!nav.popBackStack()) tab(GamesRoute) }) }
            composable<SettingsRoute> {
                SettingsScreen(onBack = { nav.popBackStack() }, appVersion = BuildConfig.VERSION_NAME)
            }
        }
        if (showDock) {
            Dock(
                tabs, selected,
                onSelect = { i -> tab((if (world) listOf(WorldRoute) else emptyList<Any>()).plus(listOf(HomeRoute, PlayRoute(), CoachRoute, GamesRoute))[i]) },
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp),
            )
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 90.dp)) {
            androidx.compose.material3.Snackbar(containerColor = CmColors.InkRaised, contentColor = CmColors.Text) { Text(it.visuals.message) }
        }
    }
}
