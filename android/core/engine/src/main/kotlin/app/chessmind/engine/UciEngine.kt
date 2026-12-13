package app.chessmind.engine

import app.chessmind.chess.Move
import app.chessmind.chess.bot.Candidate
import app.chessmind.chess.bot.SearchLimits
import app.chessmind.chess.uci.Uci
import app.chessmind.chess.uci.UciInfo
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull

/** The engine's view of a position: its candidate moves, best first. */
data class EngineAnalysis(val candidates: List<Candidate>, val depth: Int) {
    val best: Candidate? get() = candidates.firstOrNull()
}

class EngineUnavailableException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Talks UCI to one engine process. Calls are serialised; the process is started on first use and restarted if it dies.
 * A cancelled search is stopped and drained, so the engine is always left idle and ready.
 */
class UciEngine(
    private val launch: () -> UciChannel,
    /** `setoption` name → value, sent once after every (re)start. */
    private val options: () -> Map<String, String>,
    private val io: CoroutineDispatcher,
    private val startTimeoutMs: Long = 10_000,
) {
    private val mutex = Mutex()
    private var channel: UciChannel? = null
    private var multiPv = 1

    /** Fresh game: clears the engine's hash so analyses don't depend on earlier games. */
    suspend fun newGame() = mutex.withLock {
        withContext(io) {
            val c = ensureStarted()
            c.send("ucinewgame")
            awaitReady(c)
        }
    }

    /**
     * Searches the position reached from [fen] after [moves]. Returns one candidate per MultiPV line from the deepest
     * completed iteration.
     */
    suspend fun analyse(fen: String, moves: List<Move>, limits: SearchLimits): EngineAnalysis = mutex.withLock {
        withContext(io) {
            val c = ensureStarted()
            if (limits.multiPv != multiPv) {
                c.send("setoption name MultiPV value ${limits.multiPv}")
                multiPv = limits.multiPv
            }
            val pos = if (moves.isEmpty()) "position fen $fen" else "position fen $fen moves ${moves.joinToString(" ") { it.uci() }}"
            c.send(pos)
            c.send("go depth ${limits.depth} movetime ${limits.movetimeMs}")
            val lines = HashMap<Int, UciInfo>()
            var finished = false
            try {
                withTimeout(limits.movetimeMs + SEARCH_GRACE_MS) {
                    while (true) {
                        val line = c.output.receiveCatching().getOrNull()
                            ?: throw EngineUnavailableException("Engine exited during search")
                        if (line.startsWith("bestmove")) break
                        val info = Uci.parseInfo(line) ?: continue
                        if (info.isBound) continue
                        val prev = lines[info.multiPv]
                        if (prev == null || info.depth >= prev.depth) lines[info.multiPv] = info
                    }
                }
                finished = true
            } catch (e: TimeoutCancellationException) {
                restart()
                throw EngineUnavailableException("Engine did not answer in time", e)
            } finally {
                if (!finished && channel != null) withContext(NonCancellable) { stopAndDrain(c) }
            }
            // MultiPV lines can lag one iteration behind line 1; keep only those from line 1's depth or one less.
            val depth = lines[1]?.depth ?: 0
            val candidates = lines.values
                .filter { it.depth >= depth - 1 }
                .sortedBy { it.multiPv }
                .map { Candidate(it.pv.first(), it.score, it.multiPv, it.pv) }
                .distinctBy { it.move }
            EngineAnalysis(candidates, depth)
        }
    }

    suspend fun shutdown() = mutex.withLock { withContext(io) { restart() } }

    private suspend fun ensureStarted(): UciChannel {
        channel?.let { if (it.isAlive) return it }
        restart()
        val c = try {
            launch()
        } catch (e: Exception) {
            throw EngineUnavailableException("Could not start the engine", e)
        }
        channel = c
        multiPv = 1
        try {
            withTimeout(startTimeoutMs) {
                c.send("uci")
                awaitLine(c) { it == "uciok" }
                options().forEach { (name, value) -> c.send("setoption name $name value $value") }
                awaitReady(c)
            }
        } catch (e: TimeoutCancellationException) {
            restart()
            throw EngineUnavailableException("Engine did not start", e)
        }
        return c
    }

    private suspend fun awaitReady(c: UciChannel) {
        c.send("isready")
        awaitLine(c) { it == "readyok" }
    }

    private suspend fun awaitLine(c: UciChannel, match: (String) -> Boolean) {
        while (true) {
            val line = c.output.receiveCatching().getOrNull() ?: throw EngineUnavailableException("Engine exited")
            if (match(line.trim())) return
        }
    }

    private suspend fun stopAndDrain(c: UciChannel) {
        runCatching { c.send("stop") }
        val drained = withTimeoutOrNull(STOP_GRACE_MS) {
            var done = false
            while (!done) {
                val line = c.output.receiveCatching().getOrNull() ?: break
                done = line.startsWith("bestmove")
            }
            done
        }
        if (drained != true) restart()
    }

    private fun restart() {
        channel?.let { runCatching { it.close() } }
        channel = null
    }

    private companion object {
        const val SEARCH_GRACE_MS = 5_000L
        const val STOP_GRACE_MS = 1_500L
    }
}
