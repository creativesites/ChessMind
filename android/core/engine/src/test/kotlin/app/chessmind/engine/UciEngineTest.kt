package app.chessmind.engine

import app.chessmind.chess.Game
import app.chessmind.chess.Move
import app.chessmind.chess.Position
import app.chessmind.chess.bot.SearchLimits
import app.chessmind.chess.uci.UciScore
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Scripted engine: answers the commands UciEngine sends with canned lines. */
private class FakeEngine(private val searchLines: (String) -> List<String>) : UciChannel {
    val sent = mutableListOf<String>()
    private val out = Channel<String>(Channel.UNLIMITED)
    var alive = true
    var hangOnGo = false
    private var lastPosition = ""

    override val output: ReceiveChannel<String> get() = out
    override val isAlive: Boolean get() = alive

    override fun send(command: String) {
        sent += command
        when {
            command == "uci" -> { out.trySend("id name Fake"); out.trySend("uciok") }
            command == "isready" -> out.trySend("readyok")
            command.startsWith("position") -> lastPosition = command
            command.startsWith("go") && !hangOnGo -> {
                searchLines(lastPosition).forEach { out.trySend(it) }
            }
            command == "stop" -> out.trySend("bestmove e2e4")
        }
    }

    override fun close() {
        alive = false
        out.close()
    }
}

class UciEngineTest {

    private val limits = SearchLimits(multiPv = 3, depth = 10, movetimeMs = 200)

    private val multipv = listOf(
        "info depth 9 multipv 1 score cp 20 pv e2e4 e7e5",
        "info depth 10 multipv 1 score cp 25 lowerbound pv e2e4",
        "info depth 10 multipv 1 score cp 25 pv e2e4 e7e5",
        "info depth 10 multipv 2 score cp 15 pv g1f3 d7d5",
        "info depth 10 multipv 3 score cp 14 pv d2d4 g8f6",
        "bestmove e2e4 ponder e7e5",
    )

    @Test
    fun `starts the engine, sends options and returns ranked candidates`() = runBlocking {
        val fake = FakeEngine { multipv }
        val engine = UciEngine({ fake }, { mapOf("Hash" to "16") }, Dispatchers.IO)
        val result = engine.analyse(Position.START_FEN, emptyList(), limits)
        assertEquals(listOf("e2e4", "g1f3", "d2d4"), result.candidates.map { it.move.uci() })
        assertEquals(UciScore.Cp(25), result.candidates[0].score)
        assertEquals(listOf(1, 2, 3), result.candidates.map { it.rank })
        // The whole principal variation is kept, starting with the move.
        assertEquals(listOf("e2e4", "e7e5"), result.candidates[0].pv.map { it.uci() })
        assertEquals(10, result.depth)
        assertTrue("setoption name Hash value 16" in fake.sent)
        assertTrue("setoption name MultiPV value 3" in fake.sent)
        assertTrue(fake.sent.any { it == "go depth 10 movetime 200" })
    }

    @Test
    fun `sends moves after the start position`() = runBlocking {
        val fake = FakeEngine { multipv }
        val engine = UciEngine({ fake }, { emptyMap() }, Dispatchers.IO)
        engine.analyse(Position.START_FEN, listOf(Move.fromUci("e2e4"), Move.fromUci("e7e5")), limits)
        assertTrue(fake.sent.contains("position fen ${Position.START_FEN} moves e2e4 e7e5"))
    }

    @Test
    fun `restarts a crashed engine on the next call`() = runBlocking {
        var launches = 0
        var current: FakeEngine? = null
        val engine = UciEngine({ launches++; FakeEngine { multipv }.also { current = it } }, { emptyMap() }, Dispatchers.IO)
        engine.analyse(Position.START_FEN, emptyList(), limits)
        current!!.close()
        engine.analyse(Position.START_FEN, emptyList(), limits)
        assertEquals(2, launches)
    }

    @Test
    fun `cancelling a search stops the engine and leaves it usable`() = runBlocking {
        val fake = FakeEngine { multipv }.apply { hangOnGo = true }
        val engine = UciEngine({ fake }, { emptyMap() }, Dispatchers.IO)
        val job = launch { engine.analyse(Position.START_FEN, emptyList(), limits.copy(movetimeMs = 60_000)) }
        // Let the search start, then cancel it.
        withTimeoutOrNull(300) { while (fake.sent.none { it.startsWith("go") }) kotlinx.coroutines.delay(10) }
        job.cancel()
        job.join()
        assertTrue("stop" in fake.sent)
        fake.hangOnGo = false
        val result = engine.analyse(Position.START_FEN, emptyList(), limits)
        assertEquals("e2e4", result.best!!.move.uci())
    }

    @Test(expected = EngineUnavailableException::class)
    fun `reports an engine that cannot start`() = runBlocking<Unit> {
        val engine = UciEngine({ throw java.io.IOException("no binary") }, { emptyMap() }, Dispatchers.IO)
        engine.analyse(Position.START_FEN, emptyList(), limits)
    }

    /**
     * Against a real Stockfish built for the host. Runs when STOCKFISH_BINARY and STOCKFISH_NNUE point at one, e.g.
     * after `make build ARCH=x86-64-sse41-popcnt EXTRACXXFLAGS=-DNNUE_EMBEDDING_OFF` in the Stockfish sources.
     */
    @Test
    fun `real stockfish finds a mate in one and ranks multipv lines`() = runBlocking {
        val binary = System.getenv("STOCKFISH_BINARY")?.let(::File)
        val net = System.getenv("STOCKFISH_NNUE")?.let(::File)
        assumeTrue(binary?.canExecute() == true && net?.isFile == true)
        val engine = UciEngine(
            { ProcessUciChannel(ProcessBuilder(binary!!.path).redirectErrorStream(true).start()) },
            { mapOf("EvalFile" to net!!.path, "Threads" to "1", "Hash" to "16") },
            Dispatchers.IO,
        )
        try {
            val game = Game.fromSanMoves("e4 e5 Bc4 Nc6 Qh5 Nf6".split(" "))
            val result = engine.analyse(game.startPosition.toFen(), game.moves, SearchLimits(4, 8, 1000))
            assertEquals("h5f7", result.best!!.move.uci())
            assertEquals(UciScore.Mate(1), result.best!!.score)
            assertTrue(result.candidates.size >= 3)
            assertTrue(result.candidates.zipWithNext().all { (a, b) -> a.score >= b.score })
            assertTrue(result.candidates.all { it.pv.firstOrNull() == it.move })
        } finally {
            engine.shutdown()
        }
    }
}
