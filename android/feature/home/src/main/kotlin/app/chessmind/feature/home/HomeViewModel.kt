package app.chessmind.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.chessmind.auth.AuthRepository
import app.chessmind.common.AppResult
import app.chessmind.common.message
import app.chessmind.datastore.UserPreferencesRepository
import app.chessmind.model.AuthUser
import app.chessmind.model.Opponent
import app.chessmind.model.Opponents
import app.chessmind.model.RatingSeed
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HomeUiState(
    val user: AuthUser? = null,
    /** Until rated games exist (M5) this is the onboarding estimate. */
    val rating: Int = RatingSeed.DEFAULT_ONLINE,
    val next: Opponent = Opponents.ada,
    val needsVerification: Boolean = false,
    val verifyNote: String? = null,
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val auth: AuthRepository,
    prefs: UserPreferencesRepository,
) : ViewModel() {
    private val note = MutableStateFlow<String?>(null)

    val state: StateFlow<HomeUiState> = combine(auth.currentUser, prefs.preferences, note) { user, p, n ->
        val rating = p.seedRating ?: RatingSeed.DEFAULT_ONLINE
        HomeUiState(
            user = user,
            rating = rating,
            next = Opponents.nearest(rating),
            needsVerification = user != null && !user.isEmailVerified && !user.signedInWithGoogle,
            verifyNote = n,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    fun resendVerification() = viewModelScope.launch {
        note.value = when (val r = auth.sendEmailVerification()) {
            is AppResult.Ok -> "Sent. Check your inbox, then come back here."
            is AppResult.Err -> r.error.message()
        }
    }

    fun checkVerification() = viewModelScope.launch {
        note.value = when (val r = auth.reload()) {
            is AppResult.Ok -> if (r.value?.isEmailVerified == true) null else "Not verified yet. Tap the link in the email first."
            is AppResult.Err -> r.error.message()
        }
    }
}
