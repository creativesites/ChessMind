package app.chessmind

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.chessmind.auth.AuthRepository
import app.chessmind.datastore.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/** Top-level gate (ARCHITECTURE.md §4): no part of the main app is reachable without a signed-in account. */
sealed interface AppState {
    data object Loading : AppState
    /** Signed out, or signed in but hasn't finished onboarding on this device. */
    data object Onboarding : AppState
    data object Main : AppState
}

@HiltViewModel
class AppViewModel @Inject constructor(auth: AuthRepository, prefs: UserPreferencesRepository) : ViewModel() {
    /** Read by the board sounds on every play, so the Settings toggle applies at once. */
    val moveSounds: StateFlow<Boolean> = prefs.preferences.map { it.moveSounds }
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)


    val state: StateFlow<AppState> = combine(auth.currentUser, prefs.preferences) { user, p ->
        if (user != null && p.onboardingComplete) AppState.Main else AppState.Onboarding
    }.stateIn(viewModelScope, SharingStarted.Eagerly, AppState.Loading)
}
