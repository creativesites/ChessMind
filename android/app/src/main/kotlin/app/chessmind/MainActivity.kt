package app.chessmind

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import app.chessmind.board.LocalBoardSounds
import app.chessmind.board.SoundPoolBoardSounds
import app.chessmind.designsystem.ChessMindTheme
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class ChessMindApplication : Application()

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
                CompositionLocalProvider(LocalBoardSounds provides boardSounds) { AppRoot(appViewModel) }
            }
        }
    }

    override fun onDestroy() {
        sounds?.release()
        sounds = null
        super.onDestroy()
    }
}
