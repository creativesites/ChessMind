package app.chessmind.engine

import android.content.Context
import app.chessmind.chess.Game
import app.chessmind.chess.Position
import app.chessmind.chess.bot.SearchLimits
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Stockfish running as a separate process from `nativeLibraryDir` (the only executable app location under W^X).
 * Shut down after [IDLE_SHUTDOWN_MS] without use, to give its memory back.
 */
class StockfishEngineGateway(
    private val context: Context,
    io: CoroutineDispatcher,
) : EngineGateway {

    private val scope = CoroutineScope(SupervisorJob() + io)
    private var idleJob: Job? = null
    private val nnue by lazy { NnueInstaller(context) }

    private val engine = UciEngine(
        launch = {
            val binary = File(context.applicationInfo.nativeLibraryDir, "libstockfish.so")
            if (!binary.canExecute()) throw EngineUnavailableException("Stockfish is not available for this device")
            ProcessUciChannel(ProcessBuilder(binary.path).redirectErrorStream(true).start())
        },
        options = {
            mapOf(
                "EvalFile" to nnue.install().path,
                "Threads" to THREADS.toString(),
                "Hash" to HASH_MB.toString(),
            )
        },
        io = io,
    )

    override suspend fun analyse(game: Game, limits: SearchLimits): EngineAnalysis {
        idleJob?.cancel()
        return try {
            engine.analyse(game.startPosition.toFen(), game.moves, limits)
        } finally {
            scheduleIdleShutdown()
        }
    }

    override suspend fun analyse(position: Position, limits: SearchLimits): EngineAnalysis {
        idleJob?.cancel()
        return try {
            engine.analyse(position.toFen(), emptyList(), limits)
        } finally {
            scheduleIdleShutdown()
        }
    }

    override suspend fun newGame() {
        idleJob?.cancel()
        try {
            engine.newGame()
        } finally {
            scheduleIdleShutdown()
        }
    }

    private fun scheduleIdleShutdown() {
        idleJob?.cancel()
        idleJob = scope.launch {
            delay(IDLE_SHUTDOWN_MS)
            engine.shutdown()
        }
    }

    private companion object {
        const val IDLE_SHUTDOWN_MS = 120_000L
        val THREADS = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 2)
        const val HASH_MB = 32
    }
}
