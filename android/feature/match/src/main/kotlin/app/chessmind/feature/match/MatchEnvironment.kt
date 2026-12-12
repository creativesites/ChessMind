package app.chessmind.feature.match

import android.os.SystemClock
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.util.UUID
import javax.inject.Inject
import kotlin.random.Random

/** Time, randomness and ids for a match, replaceable in tests. */
interface MatchEnvironment {
    /** Monotonic milliseconds, for clocks. */
    fun elapsedMs(): Long

    /** Wall-clock milliseconds, for timestamps on saved games. */
    fun wallMs(): Long

    fun random(): Random

    fun newId(): String
}

internal class AndroidMatchEnvironment @Inject constructor() : MatchEnvironment {
    override fun elapsedMs(): Long = SystemClock.elapsedRealtime()
    override fun wallMs(): Long = System.currentTimeMillis()
    override fun random(): Random = Random.Default
    override fun newId(): String = UUID.randomUUID().toString()
}

@Module
@InstallIn(SingletonComponent::class)
internal abstract class MatchModule {
    @Binds
    abstract fun environment(impl: AndroidMatchEnvironment): MatchEnvironment
}
