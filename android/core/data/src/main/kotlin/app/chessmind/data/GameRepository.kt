package app.chessmind.data

import android.content.Context
import app.chessmind.common.IoDispatcher
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/**
 * Games played on this device, newest first. Online-first sync to Firestore arrives with the backend (DATA_MODEL.md);
 * until then this is the only copy, cleared on sign-out together with the other local data.
 */
interface GameRepository {
    val games: Flow<List<GameRecord>>

    suspend fun get(id: String): GameRecord?

    suspend fun save(record: GameRecord)

    suspend fun delete(id: String)

    suspend fun clear()
}

/** One small JSON file per game. Writes go to a temp file first, so a crash never leaves a half-written game. */
class FileGameRepository(
    private val dir: File,
    private val io: CoroutineDispatcher,
) : GameRepository {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private val mutex = Mutex()
    private val cache = MutableStateFlow<Map<String, GameRecord>?>(null)

    override val games: Flow<List<GameRecord>> = flow {
        if (cache.value == null) mutex.withLock { loaded() }
        emitAll(cache.filterNotNull().map { m -> m.values.sortedByDescending { it.updatedAt } })
    }

    private suspend fun loaded(): MutableMap<String, GameRecord> {
        cache.value?.let { return it.toMutableMap() }
        val map = withContext(io) {
            dir.mkdirs()
            dir.listFiles { f -> f.extension == "json" }.orEmpty().mapNotNull { f ->
                runCatching { json.decodeFromString(GameRecord.serializer(), f.readText()) }.getOrNull()
            }.associateBy { it.id }
        }
        cache.value = map
        return map.toMutableMap()
    }

    override suspend fun get(id: String): GameRecord? = mutex.withLock { loaded()[id] }

    override suspend fun save(record: GameRecord) = mutex.withLock {
        val map = loaded()
        withContext(io) {
            dir.mkdirs()
            val tmp = File(dir, "${record.id}.json.tmp")
            tmp.writeText(json.encodeToString(GameRecord.serializer(), record))
            if (!tmp.renameTo(File(dir, "${record.id}.json"))) throw IOException("Could not save game ${record.id}")
        }
        map[record.id] = record
        cache.value = map
    }

    override suspend fun delete(id: String) = mutex.withLock {
        val map = loaded()
        withContext(io) { File(dir, "$id.json").delete() }
        map.remove(id)
        cache.value = map
    }

    override suspend fun clear() = mutex.withLock {
        withContext(io) { dir.listFiles()?.forEach { it.delete() } }
        cache.value = emptyMap()
    }
}

@Module
@InstallIn(SingletonComponent::class)
internal abstract class DataModule {
    @Binds
    abstract fun gameRepository(impl: InjectedFileGameRepository): GameRepository
}

@Singleton
internal class InjectedFileGameRepository @Inject constructor(
    @ApplicationContext context: Context,
    @IoDispatcher io: CoroutineDispatcher,
) : GameRepository by FileGameRepository(File(context.filesDir, "games"), io)
