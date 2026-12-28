package app.chessmind.feature.world

import app.chessmind.ai.UnavailableAiCoach
import app.chessmind.chess.Game
import app.chessmind.chess.Position
import app.chessmind.chess.bot.SearchLimits
import app.chessmind.data.FileGameRepository
import app.chessmind.data.FileWorldStore
import app.chessmind.engine.EngineGateway
import app.chessmind.engine.ProcessUciChannel
import app.chessmind.engine.UciEngine
import app.chessmind.review.FileReviewStore
import app.chessmind.review.ReviewService
import app.chessmind.testing.FakeUserPreferencesRepository
import com.sun.net.httpserver.HttpServer
import java.io.File
import java.net.InetSocketAddress
import java.util.concurrent.Executors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assume.assumeNotNull
import org.junit.Test

/**
 * Not a test: lets the world's page be tried in a desktop browser against the real app code and a real Stockfish.
 * `WORLD_SERVER_PORT=8790 WORLD_SERVER_DIR=/tmp/world STOCKFISH_BINARY=… ./gradlew :feature:world:testDebugUnitTest --tests '*WorldServer'`.
 * Listens on this machine only. POST one message to `/`; the reply is one JSON message per line (world/README.md).
 */
class WorldServer {
    @Test
    fun serve() {
        val port = System.getenv("WORLD_SERVER_PORT")
        val binary = System.getenv("STOCKFISH_BINARY")
        assumeNotNull(port, binary)
        val dir = File(System.getenv("WORLD_SERVER_DIR") ?: "build/world")
        val uci = UciEngine({ ProcessUciChannel(ProcessBuilder(binary).redirectErrorStream(true).start()) }, {
            buildMap { System.getenv("STOCKFISH_NNUE")?.let { put("EvalFile", it) }; put("Threads", "1"); put("Hash", "32") }
        }, Dispatchers.IO)
        val engine = object : EngineGateway {
            override suspend fun analyse(game: Game, limits: SearchLimits) = uci.analyse(game.startPosition.toFen(), game.moves, limits)
            override suspend fun analyse(position: Position, limits: SearchLimits) = uci.analyse(position.toFen(), emptyList(), limits)
            override suspend fun newGame() = uci.newGame()
        }
        val games = FileGameRepository(File(dir, "games"), Dispatchers.IO)
        val reviews = FileReviewStore(File(dir, "reviews"), Dispatchers.IO)
        val service = ReviewService(reviews, games, engine, CoroutineScope(SupervisorJob() + Dispatchers.Default)).also { it.start() }
        val api = WorldApi(engine, games, service, reviews, FakeUserPreferencesRepository(), FileWorldStore(File(dir, "state.json"), Dispatchers.IO), UnavailableAiCoach())
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", port!!.toInt()), 0)
        server.executor = Executors.newCachedThreadPool()
        server.createContext("/") { x ->
            x.responseHeaders.add("Access-Control-Allow-Origin", "*")
            val body = x.requestBody.readBytes().decodeToString()
            x.sendResponseHeaders(200, 0)
            x.responseBody.bufferedWriter().use { out ->
                if (body.isNotBlank()) runBlocking {
                    val a = api.answer(Json.parseToJsonElement(body).jsonObject) { name, d -> synchronized(out) { out.write(event(name, d).toString() + "\n"); out.flush() } }
                    if (a != null) out.write("$a\n")
                }
            }
        }
        server.start()
        Thread.sleep((System.getenv("WORLD_SERVER_MINUTES")?.toLong() ?: 60) * 60_000)
        server.stop(0)
    }
}
