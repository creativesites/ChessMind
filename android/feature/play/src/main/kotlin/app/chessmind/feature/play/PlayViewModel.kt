package app.chessmind.feature.play

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.chessmind.datastore.UserPreferencesRepository
import app.chessmind.model.BoardStyle
import app.chessmind.model.CoachLevel
import app.chessmind.model.CoachPersona
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class PlayViewModel @Inject constructor(private val prefs: UserPreferencesRepository) : ViewModel() {
    /** The coach level chosen in onboarding or settings, preselected in the pre-game sheet. */
    val coachLevel: StateFlow<CoachLevel> = prefs.preferences.map { it.coachLevel }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CoachLevel.GUIDED)

    /** The board view; choosing one in the pre-game sheet keeps it for later games too. */
    val boardStyle: StateFlow<BoardStyle> = prefs.preferences.map { it.boardStyle }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BoardStyle.THREE_D)

    val persona: StateFlow<CoachPersona> = prefs.preferences.map { it.persona }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CoachPersona.SAGE)

    fun setPersona(persona: CoachPersona) {
        viewModelScope.launch { prefs.update { it.copy(persona = persona) } }
    }

    fun setBoardStyle(style: BoardStyle) {
        viewModelScope.launch { prefs.update { it.copy(boardStyle = style) } }
    }
}
