package app.chessmind.ai

import app.chessmind.auth.ApiCredentials
import app.chessmind.common.AppError
import app.chessmind.common.AppResult
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GatewayAiCoachTest {
    private var status = 200
    private var reply = """{"text":"**Re1** keeps everything protected."}"""
    private val seen = mutableListOf<Pair<String, Map<String, String?>>>()
    private val bodies = mutableListOf<String>()

    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        createContext("/") { ex ->
            seen += ex.requestURI.path to listOf("Authorization", "X-Firebase-AppCheck", "Idempotency-Key").associateWith { ex.requestHeaders.getFirst(it) }
            bodies += ex.requestBody.bufferedReader().readText()
            val b = reply.toByteArray()
            ex.sendResponseHeaders(status, b.size.toLong())
            ex.responseBody.use { it.write(b) }
        }
        start()
    }

    @After fun stop() = server.stop(0)

    private class Credentials(val id: String?) : ApiCredentials {
        override suspend fun idToken() = id
        override suspend fun appCheckToken() = "app"
    }

    private fun coach(id: String? = "user") = GatewayAiCoach("http://127.0.0.1:${server.address.port}", Credentials(id), Dispatchers.IO)

    private val request = ExplainRequest("8/8/8/8/8/8/8/K1k5 w - - 0 1", "White", "Guided", "Why?", listOf("One fact.\nOn two lines."), setOf("Re1", "…exd4", "a rook lift"))

    @Test
    fun `sends facts with both proofs and no prompt`() = runBlocking {
        assertEquals(AppResult.Ok("**Re1** keeps everything protected."), coach().explain(request))
        val (path, headers) = seen.single()
        assertEquals("/v1/coach/explain", path)
        assertEquals("Bearer user", headers["Authorization"])
        assertEquals("app", headers["X-Firebase-AppCheck"])
        assertTrue(Regex("[A-Za-z0-9_-]{16,64}").matches(headers["Idempotency-Key"]!!))
        val body = Json.parseToJsonElement(bodies.single()).jsonObject
        assertEquals(setOf("fen", "playerSide", "level", "question", "facts", "moves"), body.keys)
        assertEquals("One fact. On two lines.", body["facts"]!!.jsonArray.single().jsonPrimitive.content)
        assertEquals(listOf("Re1", "exd4"), body["moves"]!!.jsonArray.map { it.jsonPrimitive.content })
    }

    @Test
    fun `failures are reported once, never retried`() = runBlocking {
        status = 503
        assertTrue(coach().explain(request) is AppResult.Err)
        status = 429
        assertEquals(AppResult.Err(AppError.RateLimited), coach().explain(request))
        assertEquals(2, seen.size)
        status = 200
        reply = """{"text":"Play Bxf7+ instead!"}"""
        assertTrue(coach().explain(request) is AppResult.Err)
    }

    @Test
    fun `nothing is sent when nobody is signed in`() = runBlocking {
        assertEquals(AppResult.Err(AppError.NotConfigured), coach(null).reflect(ReflectRequest("White", "Guided", "a draw", emptyList(), emptySet())))
        assertTrue(seen.isEmpty())
    }
}
