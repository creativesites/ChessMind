package app.chessmind.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.chessmind.auth.AuthBackend
import app.chessmind.auth.AuthRepository
import app.chessmind.common.AppError
import app.chessmind.common.AppResult
import app.chessmind.common.AuthFailure
import app.chessmind.common.message
import app.chessmind.data.GameRepository
import app.chessmind.review.LearningData
import app.chessmind.datastore.UserPreferencesRepository
import app.chessmind.model.AuthUser
import app.chessmind.model.UserPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DeleteState(val busy: Boolean = false, val error: String? = null, val needsReauth: Boolean = false)

data class SettingsUiState(
    val user: AuthUser? = null,
    val prefs: UserPreferences = UserPreferences(),
    val backend: AuthBackend = AuthBackend.FIREBASE,
    val delete: DeleteState? = null,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val auth: AuthRepository,
    private val prefs: UserPreferencesRepository,
    private val games: GameRepository,
    private val learning: LearningData,
) : ViewModel() {
    private val delete = MutableStateFlow<DeleteState?>(null)

    val state: StateFlow<SettingsUiState> = combine(auth.currentUser, prefs.preferences, delete) { u, p, d ->
        SettingsUiState(u, p, auth.backend, d)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState(backend = auth.backend))

    fun update(transform: (UserPreferences) -> UserPreferences) = viewModelScope.launch { prefs.update(transform) }

    /** Sign-out also clears this device's preferences so the next person starts fresh. */
    fun signOut() = viewModelScope.launch {
        auth.signOut()
        clearLocalData()
    }

    /** Local data belongs to the signed-in account and goes with it (SECURITY_AND_PRIVACY.md). */
    private suspend fun clearLocalData() {
        prefs.clear()
        games.clear()
        learning.clear()
    }

    fun askDelete() = delete.update { DeleteState() }
    fun cancelDelete() = delete.update { null }

    fun confirmDelete() {
        if (delete.value?.busy == true) return
        delete.value = DeleteState(busy = true)
        viewModelScope.launch {
            when (val r = auth.deleteAccount()) {
                is AppResult.Ok -> {
                    clearLocalData()
                    delete.value = null
                }
                is AppResult.Err -> delete.value = DeleteState(
                    error = r.error.message(),
                    needsReauth = r.error == AppError.Auth(AuthFailure.RECENT_LOGIN_REQUIRED),
                )
            }
        }
    }
}
