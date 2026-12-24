package app.chessmind

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.chessmind.auth.AuthRepository
import app.chessmind.board.BoardSettings
import app.chessmind.datastore.UserPreferencesRepository
import app.chessmind.model.Appearance
import app.chessmind.model.CameraView
import app.chessmind.model.CoachPersona
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Top-level gate (ARCHITECTURE.md §4): no part of the main app is reachable without a signed-in account. */
sealed interface AppState {
    data object Loading : AppState
    /** Signed out, or signed in but hasn't finished onboarding on this device. */
    data object Onboarding : AppState
    data object Main : AppState
}

@HiltViewModel
class AppViewModel @Inject constructor(auth: AuthRepository, private val prefs: UserPreferencesRepository) : ViewModel() {
    private val saveCamera: (CameraView) -> Unit = { v -> viewModelScope.launch { prefs.update { it.copy(camera = v.clamped()) } } }

    /** Board preferences every board reads (motion, haptics, 3D set and view), provided once at the root. */
    val boardSettings: StateFlow<BoardSettings> = prefs.preferences
        .map { p -> BoardSettings(p.motion, p.haptics, p.pieceSet, p.camera, saveCamera) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, BoardSettings(onCameraChange = saveCamera))

    /** Read by the board sounds on every play, so the Settings toggle applies at once. */
    val moveSounds: StateFlow<Boolean> = prefs.preferences.map { it.moveSounds }
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    /** Null until read, so the first frame isn't drawn in the wrong appearance and then switched. */
    val appearance: StateFlow<Appearance?> = prefs.preferences.map { it.appearance }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val persona: StateFlow<CoachPersona> = prefs.preferences.map { it.persona }
        .stateIn(viewModelScope, SharingStarted.Eagerly, CoachPersona.SAGE)

    val state: StateFlow<AppState> = combine(auth.currentUser, prefs.preferences) { user, p ->
        if (user != null && p.onboardingComplete) AppState.Main else AppState.Onboarding
    }.stateIn(viewModelScope, SharingStarted.Eagerly, AppState.Loading)
}
