package app.chessmind.datastore

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import app.chessmind.model.Appearance
import app.chessmind.model.BoardStyle
import app.chessmind.model.BoardTheme
import app.chessmind.model.CameraView
import app.chessmind.model.MotionProfile
import app.chessmind.model.PieceSet
import app.chessmind.model.CoachLevel
import app.chessmind.model.CoachPersona
import app.chessmind.model.Experience
import app.chessmind.model.UserPreferences
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

@OptIn(ExperimentalCoroutinesApi::class)
class DataStoreUserPreferencesRepositoryTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun TestScope.store() = PreferenceDataStoreFactory.create(scope = backgroundScope) {
        tmp.newFile("test.preferences_pb").also { it.delete() }
    }

    @Test
    fun emptyStoreGivesDefaults() = runTest(UnconfinedTestDispatcher()) {
        val repo = DataStoreUserPreferencesRepository(store())
        assertEquals(UserPreferences(), repo.preferences.first())
    }

    @Test
    fun roundTripsEveryField() = runTest(UnconfinedTestDispatcher()) {
        val repo = DataStoreUserPreferencesRepository(store())
        val wanted = UserPreferences(
            onboardingComplete = true, experience = Experience.ONLINE, seedRating = 1140,
            coachLevel = CoachLevel.DIRECT, boardStyle = BoardStyle.TWO_D, boardTheme = BoardTheme.OCEAN,
            showCoordinates = false, showLegalMoves = false, confirmMoves = true, cloudExplanations = false,
            haptics = false, motion = MotionProfile.RELAXED, pieceSet = PieceSet.WOOD, camera = CameraView(1.1f, -0.5f, 1.3f),
            appearance = Appearance.LIGHT, persona = CoachPersona.VEX,
        )
        repo.update { wanted }
        assertEquals(wanted, repo.preferences.first())
        repo.update { it.copy(experience = null, seedRating = null) }
        assertEquals(wanted.copy(experience = null, seedRating = null), repo.preferences.first())
    }

    @Test
    fun unknownEnumNamesFallBackToDefaults() = runTest(UnconfinedTestDispatcher()) {
        val store = store()
        store.edit { it[stringPreferencesKey("coach_level")] = "SHOUTY" }
        assertEquals(CoachLevel.GUIDED, DataStoreUserPreferencesRepository(store).preferences.first().coachLevel)
    }

    @Test
    fun retiredBoardThemesKeepTheirColourFamily() = runTest(UnconfinedTestDispatcher()) {
        val store = store()
        store.edit { it[stringPreferencesKey("board_theme")] = "MIDNIGHT" }
        assertEquals(BoardTheme.OCEAN, DataStoreUserPreferencesRepository(store).preferences.first().boardTheme)
    }

    @Test
    fun clearResetsToDefaults() = runTest(UnconfinedTestDispatcher()) {
        val repo = DataStoreUserPreferencesRepository(store())
        repo.update { it.copy(onboardingComplete = true) }
        repo.clear()
        assertEquals(UserPreferences(), repo.preferences.first())
    }
}
