package app.chessmind.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import app.chessmind.model.Appearance
import app.chessmind.model.BoardStyle
import app.chessmind.model.BoardTheme
import app.chessmind.model.CameraView
import app.chessmind.model.CoachLevel
import app.chessmind.model.CoachPersona
import app.chessmind.model.Experience
import app.chessmind.model.MotionProfile
import app.chessmind.model.PieceSet
import app.chessmind.model.UserPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Device-local preferences (DATA_MODEL.md §2: `users/{uid}/settings` becomes the synced copy in M2; until then the
 * device is the source of truth). Nothing here is sensitive.
 */
interface UserPreferencesRepository {
    val preferences: Flow<UserPreferences>
    suspend fun update(transform: (UserPreferences) -> UserPreferences)

    /** Called on sign-out and account deletion so the next person on this device starts fresh. */
    suspend fun clear()
}

@Singleton
class DataStoreUserPreferencesRepository @Inject constructor(
    private val store: DataStore<Preferences>,
) : UserPreferencesRepository {

    override val preferences: Flow<UserPreferences> = store.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map(PreferencesMapper::read)

    override suspend fun update(transform: (UserPreferences) -> UserPreferences) {
        store.edit { prefs -> PreferencesMapper.write(prefs, transform(PreferencesMapper.read(prefs))) }
    }

    override suspend fun clear() {
        store.edit { it.clear() }
    }
}

internal object PreferencesMapper {
    private val ONBOARDED = booleanPreferencesKey("onboarding_complete")
    private val EXPERIENCE = stringPreferencesKey("experience")
    private val SEED = intPreferencesKey("seed_rating")
    private val COACH = stringPreferencesKey("coach_level")
    private val STYLE = stringPreferencesKey("board_style")
    private val THEME = stringPreferencesKey("board_theme")
    private val COORDS = booleanPreferencesKey("show_coordinates")
    private val LEGAL = booleanPreferencesKey("show_legal_moves")
    private val CONFIRM = booleanPreferencesKey("confirm_moves")
    private val SOUNDS = booleanPreferencesKey("move_sounds")
    private val CLOUD = booleanPreferencesKey("cloud_explanations")
    private val HAPTICS = booleanPreferencesKey("haptics")
    private val MOTION = stringPreferencesKey("motion")
    private val PIECES = stringPreferencesKey("piece_set")
    private val TILT = floatPreferencesKey("camera_tilt")
    private val TURN = floatPreferencesKey("camera_turn")
    private val ZOOM = floatPreferencesKey("camera_zoom")

    private val APPEARANCE = stringPreferencesKey("appearance")
    private val PERSONA = stringPreferencesKey("coach_persona")

    private val defaults = UserPreferences()

    fun read(p: Preferences) = UserPreferences(
        onboardingComplete = p[ONBOARDED] ?: defaults.onboardingComplete,
        experience = p[EXPERIENCE].enumOrNull<Experience>(),
        seedRating = p[SEED],
        coachLevel = p[COACH].enumOrNull<CoachLevel>() ?: defaults.coachLevel,
        boardStyle = p[STYLE].enumOrNull<BoardStyle>() ?: defaults.boardStyle,
        boardTheme = p[THEME].enumOrNull<BoardTheme>() ?: BoardTheme.renamed(p[THEME]) ?: defaults.boardTheme,
        showCoordinates = p[COORDS] ?: defaults.showCoordinates,
        showLegalMoves = p[LEGAL] ?: defaults.showLegalMoves,
        confirmMoves = p[CONFIRM] ?: defaults.confirmMoves,
        moveSounds = p[SOUNDS] ?: defaults.moveSounds,
        cloudExplanations = p[CLOUD] ?: defaults.cloudExplanations,
        haptics = p[HAPTICS] ?: defaults.haptics,
        motion = p[MOTION].enumOrNull<MotionProfile>() ?: defaults.motion,
        pieceSet = p[PIECES].enumOrNull<PieceSet>() ?: defaults.pieceSet,
        camera = CameraView(
            p[TILT] ?: defaults.camera.tilt,
            p[TURN] ?: defaults.camera.turn,
            p[ZOOM] ?: defaults.camera.zoom,
        ).clamped(),
        appearance = p[APPEARANCE].enumOrNull<Appearance>() ?: defaults.appearance,
        persona = p[PERSONA].enumOrNull<CoachPersona>() ?: defaults.persona,
    )

    fun write(p: MutablePreferences, u: UserPreferences) {
        p[ONBOARDED] = u.onboardingComplete
        if (u.experience != null) p[EXPERIENCE] = u.experience!!.name else p.remove(EXPERIENCE)
        if (u.seedRating != null) p[SEED] = u.seedRating!! else p.remove(SEED)
        p[COACH] = u.coachLevel.name
        p[STYLE] = u.boardStyle.name
        p[THEME] = u.boardTheme.name
        p[COORDS] = u.showCoordinates
        p[LEGAL] = u.showLegalMoves
        p[CONFIRM] = u.confirmMoves
        p[SOUNDS] = u.moveSounds
        p[CLOUD] = u.cloudExplanations
        p[HAPTICS] = u.haptics
        p[MOTION] = u.motion.name
        p[PIECES] = u.pieceSet.name
        p[TILT] = u.camera.tilt
        p[TURN] = u.camera.turn
        p[ZOOM] = u.camera.zoom
        p[APPEARANCE] = u.appearance.name
        p[PERSONA] = u.persona.name
    }

    /** Unknown names (e.g. after an enum is renamed) fall back to defaults instead of crashing. */
    private inline fun <reified E : Enum<E>> String?.enumOrNull(): E? =
        this?.let { name -> enumValues<E>().firstOrNull { it.name == name } }
}
