package app.chessmind

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import app.chessmind.board.LocalBoardSettings
import app.chessmind.board.LocalBoardSounds
import app.chessmind.board.SoundPoolBoardSounds
import app.chessmind.designsystem.ChessMindTheme
import app.chessmind.review.ReviewService
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class ChessMindApplication : Application() {
    @Inject lateinit var reviews: ReviewService

    override fun onCreate() {
        super.onCreate()
        // Finished games are reviewed on the phone in the background, so a review is ready when it's opened.
        reviews.start()
    }
}

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val appViewModel: AppViewModel by viewModels()
    private var sounds: SoundPoolBoardSounds? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        val splash = installSplashScreen()
        super.onCreate(savedInstanceState)
        splash.setKeepOnScreenCondition { appViewModel.state.value == AppState.Loading }
        enableEdgeToEdge()
        val boardSounds = SoundPoolBoardSounds(this) { appViewModel.moveSounds.value }.also { sounds = it }
        setContent {
            ChessMindTheme {
                val boardSettings by appViewModel.boardSettings.collectAsStateWithLifecycle()
                CompositionLocalProvider(LocalBoardSounds provides boardSounds, LocalBoardSettings provides boardSettings) {
                    AppRoot(appViewModel)
                }
            }
        }
    }

    override fun onDestroy() {
        sounds?.release()
        sounds = null
        super.onDestroy()
    }
}
