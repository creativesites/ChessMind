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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * What the player has done on the island (coins, lamps, lessons, saved positions, where the pawn stands): one JSON text
 * the world page writes and reads. The app keeps it but doesn't look inside. Finished games are in [GameRepository].
 */
interface WorldStore {
    suspend fun load(): String?
    suspend fun save(state: String)
    suspend fun clear()
}

class FileWorldStore(private val file: File, private val io: CoroutineDispatcher) : WorldStore {
    private val mutex = Mutex()

    override suspend fun load(): String? = mutex.withLock {
        withContext(io) { if (file.exists()) runCatching { file.readText() }.getOrNull() else null }
    }

    /** Written to a temp file first, so a crash never leaves half a save. */
    override suspend fun save(state: String) = mutex.withLock {
        withContext(io) {
            file.parentFile?.mkdirs()
            val tmp = File(file.path + ".tmp")
            tmp.writeText(state)
            if (!tmp.renameTo(file)) throw IOException("Could not save the island")
        }
    }

    override suspend fun clear() = mutex.withLock { withContext(io) { file.delete() }; Unit }
}

@Module
@InstallIn(SingletonComponent::class)
internal object WorldStoreModule {
    @Provides
    @Singleton
    fun worldStore(@ApplicationContext context: Context, @IoDispatcher io: CoroutineDispatcher): WorldStore =
        FileWorldStore(File(context.filesDir, "world/state.json"), io)
}
