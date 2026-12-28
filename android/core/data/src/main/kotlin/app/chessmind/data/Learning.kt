package app.chessmind.data

import android.content.Context
import app.chessmind.common.IoDispatcher
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import java.io.IOException
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/** How far the player is with one opening lesson. */
@Serializable
data class LessonProgress(
    /** The lines played to the end, as UCI moves joined by spaces. */
    val finished: Set<String> = emptySet(),
    /** Times the lesson was played to the end. */
    val runs: Int = 0,
    /** Times in a row the player preferred to just play when the lesson was offered. */
    val declined: Int = 0,
)

/** Opening lesson progress on this device, by lesson id. */
interface LessonStore {
    val progress: Flow<Map<String, LessonProgress>>
    suspend fun update(lessonId: String, transform: (LessonProgress) -> LessonProgress)
    suspend fun clear()
}

class FileLessonStore(private val file: File, private val io: CoroutineDispatcher) : LessonStore {
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = MapSerializer(String.serializer(), LessonProgress.serializer())
    private val mutex = Mutex()
    private val cache = MutableStateFlow<Map<String, LessonProgress>?>(null)

    override val progress: Flow<Map<String, LessonProgress>> = flow {
        if (cache.value == null) mutex.withLock { loaded() }
        emitAll(cache.filterNotNull())
    }

    private suspend fun loaded(): Map<String, LessonProgress> {
        cache.value?.let { return it }
        val map = withContext(io) {
            if (!file.exists()) emptyMap() else runCatching { json.decodeFromString(serializer, file.readText()) }.getOrDefault(emptyMap())
        }
        cache.value = map
        return map
    }

    override suspend fun update(lessonId: String, transform: (LessonProgress) -> LessonProgress) = mutex.withLock {
        val map = loaded()
        val next = map + (lessonId to transform(map[lessonId] ?: LessonProgress()))
        withContext(io) {
            file.parentFile?.mkdirs()
            val tmp = File(file.path + ".tmp")
            tmp.writeText(json.encodeToString(serializer, next))
            if (!tmp.renameTo(file)) throw IOException("Could not save lesson progress")
        }
        cache.value = next
    }

    override suspend fun clear() = mutex.withLock {
        withContext(io) { file.delete() }
        cache.value = emptyMap()
    }
}

/** What the player is working on, for the coach at the board. */
data class GameFocus(
    /** "Piece safety". */
    val label: String,
    /** What to do about it this game. */
    val reminder: String,
    /** The coach pauses on smaller slips too, because this is about not giving things away. */
    val watchful: Boolean,
)

/** What earlier games say to the coach at the board. Implemented by `:core:review`. */
interface CoachMemory {
    /** The weakest skill, once there are enough reviewed games. */
    suspend fun focus(): GameFocus?

    /** The one thing to take from [gameId], as soon as its review is ready. */
    fun finding(gameId: String): Flow<String?>
}

@Module
@InstallIn(SingletonComponent::class)
internal object LearningModule {
    @Provides
    @Singleton
    fun lessonStore(@ApplicationContext context: Context, @IoDispatcher io: CoroutineDispatcher): LessonStore =
        FileLessonStore(File(context.filesDir, "lessons/progress.json"), io)
}
