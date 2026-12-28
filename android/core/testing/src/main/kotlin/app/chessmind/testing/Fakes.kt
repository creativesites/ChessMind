package app.chessmind.testing

import app.chessmind.auth.AuthBackend
import app.chessmind.auth.AuthRepository
import app.chessmind.common.AppError
import app.chessmind.common.AppResult
import app.chessmind.common.AuthFailure
import app.chessmind.datastore.UserPreferencesRepository
import app.chessmind.model.AuthUser
import app.chessmind.model.UserPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.rules.TestWatcher
import org.junit.runner.Description

class FakeUserPreferencesRepository(initial: UserPreferences = UserPreferences()) : UserPreferencesRepository {
    val state = MutableStateFlow(initial)
    override val preferences = state
    override suspend fun update(transform: (UserPreferences) -> UserPreferences) { state.value = transform(state.value) }
    override suspend fun clear() { state.value = UserPreferences() }
}

class FakeAuthRepository(initial: AuthUser? = null) : AuthRepository {
    private val user = MutableStateFlow(initial)
    override val currentUser: StateFlow<AuthUser?> = user
    override val backend = AuthBackend.FIREBASE

    val accounts = mutableMapOf<String, String>()
    var nextError: AppError? = null
    var deleteError: AppError? = null
    val calls = mutableListOf<String>()

    private fun takeError(): AppError? = nextError.also { nextError = null }

    fun userFor(email: String, verified: Boolean = false, google: Boolean = false) =
        AuthUser("uid-$email", email, null, verified, google)

    override suspend fun signIn(email: String, password: String): AppResult<AuthUser> {
        calls += "signIn:$email"
        takeError()?.let { return AppResult.Err(it) }
        if (accounts[email] != password) return AppResult.Err(AppError.Auth(AuthFailure.WRONG_CREDENTIALS))
        return AppResult.Ok(userFor(email).also { user.value = it })
    }

    override suspend fun createAccount(email: String, password: String): AppResult<AuthUser> {
        calls += "create:$email"
        takeError()?.let { return AppResult.Err(it) }
        if (email in accounts) return AppResult.Err(AppError.Auth(AuthFailure.EMAIL_IN_USE))
        accounts[email] = password
        return AppResult.Ok(userFor(email).also { user.value = it })
    }

    override suspend fun signInWithGoogle(idToken: String): AppResult<AuthUser> {
        calls += "google"
        takeError()?.let { return AppResult.Err(it) }
        return AppResult.Ok(userFor("g@example.com", verified = true, google = true).also { user.value = it })
    }

    override suspend fun sendPasswordReset(email: String): AppResult<Unit> {
        calls += "reset:$email"
        return takeError()?.let { AppResult.Err(it) } ?: AppResult.Ok(Unit)
    }

    override suspend fun sendEmailVerification(): AppResult<Unit> {
        calls += "verify"
        return takeError()?.let { AppResult.Err(it) } ?: AppResult.Ok(Unit)
    }

    override suspend fun reload(): AppResult<AuthUser?> {
        calls += "reload"
        return AppResult.Ok(user.value)
    }

    fun setUser(u: AuthUser?) { user.value = u }

    override suspend fun signOut() { calls += "signOut"; user.value = null }

    override suspend fun deleteAccount(): AppResult<Unit> {
        calls += "delete"
        deleteError?.let { return AppResult.Err(it) }
        user.value = null
        return AppResult.Ok(Unit)
    }
}

/** Runs `viewModelScope` on a test dispatcher. */
@OptIn(ExperimentalCoroutinesApi::class)
class MainDispatcherRule(val dispatcher: TestDispatcher = UnconfinedTestDispatcher()) : TestWatcher() {
    override fun starting(description: Description) = Dispatchers.setMain(dispatcher)
    override fun finished(description: Description) = Dispatchers.resetMain()
}

class FakeGameRepository : app.chessmind.data.GameRepository {
    val saved = MutableStateFlow<Map<String, app.chessmind.data.GameRecord>>(emptyMap())
    var cleared = 0
    override val games = saved.map { m -> m.values.sortedByDescending { it.updatedAt } }
    override suspend fun get(id: String) = saved.value[id]
    override suspend fun save(record: app.chessmind.data.GameRecord) { saved.value = saved.value + (record.id to record) }
    override suspend fun delete(id: String) { saved.value = saved.value - id }
    override suspend fun clear() { cleared++; saved.value = emptyMap() }
}

/**
 * Engine stand-in. By default ranks every legal move equally (score 0), so bots play a legal move; set [respond] to
 * script specific analyses, or [failure] to simulate a device without an engine.
 */
class FakeEngineGateway : app.chessmind.engine.EngineGateway {
    var failure: app.chessmind.engine.EngineUnavailableException? = null
    var calls = 0
    var respond: (app.chessmind.chess.Game) -> List<app.chessmind.chess.bot.Candidate> = { g ->
        g.position.legalMoves().take(4).mapIndexed { i, m ->
            app.chessmind.chess.bot.Candidate(m, app.chessmind.chess.uci.UciScore.Cp(0), i + 1)
        }
    }

    override suspend fun analyse(game: app.chessmind.chess.Game, limits: app.chessmind.chess.bot.SearchLimits): app.chessmind.engine.EngineAnalysis {
        calls++
        failure?.let { throw it }
        return app.chessmind.engine.EngineAnalysis(respond(game), limits.depth)
    }

    /** Answers for lone positions (null-move threat checks). Defaults to "nothing much". */
    var respondPosition: (app.chessmind.chess.Position) -> List<app.chessmind.chess.bot.Candidate> = { p ->
        p.legalMoves().take(1).map { app.chessmind.chess.bot.Candidate(it, app.chessmind.chess.uci.UciScore.Cp(0), 1) }
    }

    override suspend fun analyse(position: app.chessmind.chess.Position, limits: app.chessmind.chess.bot.SearchLimits): app.chessmind.engine.EngineAnalysis {
        calls++
        failure?.let { throw it }
        return app.chessmind.engine.EngineAnalysis(respondPosition(position), limits.depth)
    }

    override suspend fun newGame() {}
}

/** Scripted AI coach: records requests and answers from [answer] (or fails when it returns null). */
class FakeAiCoach(override val available: Boolean = true) : app.chessmind.ai.AiCoach {
    val explained = mutableListOf<app.chessmind.ai.ExplainRequest>()
    val reflected = mutableListOf<app.chessmind.ai.ReflectRequest>()
    var answer: (String) -> String? = { "A clear explanation." }

    override suspend fun explain(request: app.chessmind.ai.ExplainRequest): app.chessmind.common.AppResult<String> {
        explained += request
        return answer(request.question)?.let { app.chessmind.common.AppResult.Ok(it) }
            ?: app.chessmind.common.AppResult.Err(app.chessmind.common.AppError.Network)
    }

    override suspend fun reflect(request: app.chessmind.ai.ReflectRequest): app.chessmind.common.AppResult<String> {
        reflected += request
        return answer("reflect")?.let { app.chessmind.common.AppResult.Ok(it) }
            ?: app.chessmind.common.AppResult.Err(app.chessmind.common.AppError.Network)
    }
}

class FakeLessonStore(initial: Map<String, app.chessmind.data.LessonProgress> = emptyMap()) : app.chessmind.data.LessonStore {
    override val progress = MutableStateFlow(initial)
    override suspend fun update(lessonId: String, transform: (app.chessmind.data.LessonProgress) -> app.chessmind.data.LessonProgress) {
        progress.value = progress.value + (lessonId to transform(progress.value[lessonId] ?: app.chessmind.data.LessonProgress()))
    }
    override suspend fun clear() { progress.value = emptyMap() }
}

class FakeCoachMemory(var focus: app.chessmind.data.GameFocus? = null) : app.chessmind.data.CoachMemory {
    val findings = MutableStateFlow<Map<String, String>>(emptyMap())
    override suspend fun focus() = focus
    override fun finding(gameId: String) = findings.map { it[gameId] }
}
