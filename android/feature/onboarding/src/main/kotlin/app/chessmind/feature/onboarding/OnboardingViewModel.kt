package app.chessmind.feature.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.chessmind.datastore.UserPreferencesRepository
import app.chessmind.model.BoardStyle
import app.chessmind.model.CoachLevel
import app.chessmind.model.Experience
import app.chessmind.model.Opponent
import app.chessmind.model.Opponents
import app.chessmind.model.RatingSeed
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Prototype onboarding steps 0–5 (docs/UI_REFERENCE.md §2, O1–O6). */
enum class OnboardingStep { WELCOME, EXPERIENCE, COACH_VOICE, BOARD, ACCOUNT, FIRST_OPPONENT }

data class OnboardingUiState(
    val step: OnboardingStep = OnboardingStep.WELCOME,
    val experience: Experience? = null,
    val onlineRating: String = "",
    val coachLevel: CoachLevel = CoachLevel.GUIDED,
    val boardStyle: BoardStyle = BoardStyle.THREE_D,
    /** True when the person came in through "I already have an account". */
    val signInOnly: Boolean = false,
    val verificationSent: Boolean = false,
) {
    val seedEstimate: Int? get() = experience?.let { RatingSeed.estimate(it, onlineRating.toIntOrNull()) }
    val firstOpponent: Opponent get() = Opponents.nearest(seedEstimate ?: 650)
    val canContinue: Boolean get() = step != OnboardingStep.EXPERIENCE || experience != null
}

@HiltViewModel
class OnboardingViewModel @Inject constructor(private val prefs: UserPreferencesRepository) : ViewModel() {
    private val _state = MutableStateFlow(OnboardingUiState())
    val state: StateFlow<OnboardingUiState> = _state.asStateFlow()

    init {
        // Resume choices made before the app was closed mid-onboarding.
        viewModelScope.launch {
            val p = prefs.preferences.first()
            _state.update { it.copy(experience = p.experience, coachLevel = p.coachLevel, boardStyle = p.boardStyle) }
        }
    }

    fun chooseExperience(e: Experience) = _state.update { it.copy(experience = e) }
    fun onOnlineRating(text: String) = _state.update { it.copy(onlineRating = text.filter(Char::isDigit).take(4)) }
    fun chooseCoachLevel(l: CoachLevel) = _state.update { it.copy(coachLevel = l) }
    fun chooseBoard(b: BoardStyle) = _state.update { it.copy(boardStyle = b) }

    fun next() {
        val s = _state.value
        if (!s.canContinue) return
        val nextStep = OnboardingStep.entries.getOrNull(s.step.ordinal + 1) ?: return
        if (s.step != OnboardingStep.WELCOME) save()
        _state.update { it.copy(step = nextStep) }
    }

    fun back() = _state.update {
        when {
            it.step == OnboardingStep.ACCOUNT && it.signInOnly -> it.copy(step = OnboardingStep.WELCOME, signInOnly = false)
            it.step.ordinal in 1..OnboardingStep.ACCOUNT.ordinal -> it.copy(step = OnboardingStep.entries[it.step.ordinal - 1])
            else -> it
        }
    }

    val canGoBack: Boolean get() = _state.value.step.ordinal in 1..OnboardingStep.ACCOUNT.ordinal

    fun alreadyHaveAccount() = _state.update { it.copy(step = OnboardingStep.ACCOUNT, signInOnly = true) }

    /**
     * After the account step. Returning players skip the welcome-opponent step: their settings come from their
     * account (synced from M2). New players meet Ada.
     */
    fun onSignedIn(created: Boolean, verificationSent: Boolean, onFinished: () -> Unit) {
        if (_state.value.signInOnly || !created) {
            finish(onFinished)
        } else {
            _state.update { it.copy(step = OnboardingStep.FIRST_OPPONENT, verificationSent = verificationSent) }
        }
    }

    fun finish(onFinished: () -> Unit) {
        val s = _state.value
        viewModelScope.launch {
            prefs.update {
                it.copy(
                    onboardingComplete = true,
                    experience = s.experience ?: it.experience,
                    seedRating = s.seedEstimate ?: it.seedRating,
                    coachLevel = s.coachLevel,
                    boardStyle = s.boardStyle,
                )
            }
            onFinished()
        }
    }

    private fun save() {
        val s = _state.value
        viewModelScope.launch {
            prefs.update { it.copy(experience = s.experience, seedRating = s.seedEstimate, coachLevel = s.coachLevel, boardStyle = s.boardStyle) }
        }
    }
}
