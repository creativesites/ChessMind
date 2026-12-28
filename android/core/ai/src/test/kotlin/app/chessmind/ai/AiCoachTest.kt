package app.chessmind.ai

import app.chessmind.chess.explain.AnswerValidator
import app.chessmind.common.AppResult
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AiCoachTest {
    private val hits = mutableListOf<String>()
    private val keys = mutableListOf<String?>()
    private val bodies = mutableListOf<String>()
    /** model id -> (status, body) */
    private val replies = mutableMapOf<String, Pair<Int, String>>()
    private val slow = java.util.concurrent.ConcurrentHashMap<String, Long>()

    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        executor = java.util.concurrent.Executors.newCachedThreadPool()
        createContext("/") { ex ->
            val model = ex.requestURI.path.substringAfterLast("/").substringBefore(":")
            hits += model
            keys += ex.requestHeaders.getFirst("x-goog-api-key")
            bodies += ex.requestBody.bufferedReader().readText()
            slow[model]?.let { Thread.sleep(it) }
            val (code, body) = replies[model] ?: (500 to "{}")
            val bytes = body.toByteArray()
            ex.sendResponseHeaders(code, bytes.size.toLong())
            ex.responseBody.use { it.write(bytes) }
        }
        start()
    }

    @After fun stop() = server.stop(0)

    private fun answer(text: String, thought: String? = "counting attackers") = """
        {"candidates":[{"content":{"parts":[${thought?.let { """{"text":"$it","thought":true},""" } ?: ""}{"text":"$text"}]},"finishReason":"STOP"}]}
    """.trimIndent()

    private val coach get() = GeminiAiCoach(GeminiClient("test-key", "http://127.0.0.1:${server.address.port}/v1beta"), Dispatchers.IO)

    private val request = ExplainRequest(
        fen = "r1bq1rk1/ppp2ppp/2np1n2/2b1p3/2B1P3/2PP1N2/PP3PPP/RNBQ1RK1 w - - 0 7",
        playerSide = "White", level = "Guided", question = "Explain why Nd4 is a mistake.",
        facts = listOf("After Nd4, Black's best reply is exd4 and White loses the knight."),
        moves = setOf("Nd4", "exd4", "Re1"),
    )

    @Test
    fun `explains with the fast model, skipping its thoughts, and bolds the moves`() = runBlocking {
        replies["gemini-4-hydrogen"] = 200 to answer("Nd4 walks into ...exd4. Count attackers first; Re1 is stronger.")
        val r = coach.explain(request)
        assertEquals(AppResult.Ok("**Nd4** walks into **...exd4**. Count attackers first; **Re1** is stronger."), r)
        assertEquals(listOf("gemini-4-hydrogen"), hits)
        assertEquals("test-key", keys.single())
        assertTrue(bodies.single().contains("\"thinkingLevel\":\"low\""))
        assertTrue("facts reach the model", bodies.single().contains("Allowed moves to mention: Nd4, exd4, Re1."))
    }

    @Test
    fun `falls back to Flash-Lite when Hydrogen is busy`() = runBlocking {
        replies["gemini-4-hydrogen"] = 503 to """{"error":{"message":"high demand"}}"""
        replies["gemini-3.5-flash-lite"] = 200 to answer("Count the attackers on d4 before you move there.", thought = null)
        val r = coach.explain(request)
        assertEquals(AppResult.Ok("Count the attackers on d4 before you move there."), r)
        assertEquals(listOf("gemini-4-hydrogen", "gemini-3.5-flash-lite"), hits)
    }

    @Test
    fun `a slow Hydrogen is overtaken by Flash-Lite`() = runBlocking {
        val fast = listOf(
            GeminiModel("gemini-4-hydrogen", "low", 2048, timeoutMs = 5_000),
            GeminiModel("gemini-3.5-flash-lite", null, 512, timeoutMs = 5_000),
        )
        slow["gemini-4-hydrogen"] = 3_000L
        replies["gemini-4-hydrogen"] = 200 to answer("Too late.")
        replies["gemini-3.5-flash-lite"] = 200 to answer("Count attackers on d4.", thought = null)
        val coach = GeminiAiCoach(GeminiClient("test-key", "http://127.0.0.1:${server.address.port}/v1beta"), Dispatchers.IO, fast = fast)
        val started = System.currentTimeMillis()
        assertEquals(AppResult.Ok("Count attackers on d4."), coach.explain(request))
        assertTrue(System.currentTimeMillis() - started < 2_900)
    }

    @Test
    fun `an answer that invents a move is rejected and the next model is asked`() = runBlocking {
        replies["gemini-4-hydrogen"] = 200 to answer("Play Bxf7+ instead!")
        replies["gemini-3.5-flash-lite"] = 200 to answer("Re1 keeps everything protected.", thought = null)
        assertEquals(AppResult.Ok("**Re1** keeps everything protected."), coach.explain(request))
    }

    @Test
    fun `a rejected key is not retried on other models`() = runBlocking {
        replies["gemini-4-hydrogen"] = 400 to """{"error":{"message":"API key not valid"}}"""
        assertTrue(coach.explain(request) is AppResult.Err)
        assertEquals(1, hits.size)
    }

    @Test
    fun `the reflection uses Neon, then Hydrogen when Neon has no quota`() = runBlocking {
        replies["gemini-4-neon"] = 429 to """{"error":{"message":"quota"}}"""
        replies["gemini-4-hydrogen"] = 200 to answer("You reconsidered Nd4. Next game, scan for loose pieces before every capture.")
        val r = coach.reflect(ReflectRequest("White", "Guided", "You won by checkmate", listOf("Held Nd4; reconsidered."), setOf("Nd4")))
        assertTrue(r is AppResult.Ok)
        assertEquals(listOf("gemini-4-neon", "gemini-4-hydrogen"), hits)
        assertTrue(bodies[0].contains("\"thinkingLevel\":\"medium\""))
    }

    @Test
    fun `validator strips markdown, keeps squares as words and trims long answers`() {
        val ok = AnswerValidator.check("**Nd4** is _risky_: d4 is attacked.", setOf("Nd4"), 200)
        assertEquals(AnswerValidator.Verdict.Ok("**Nd4** is risky: d4 is attacked."), ok)
        assertTrue(AnswerValidator.check("Then O-O-O wins.", setOf("Nd4"), 200) is AnswerValidator.Verdict.Rejected)
        assertTrue(AnswerValidator.check("…Qh4# ends it.", setOf("Qh4#"), 200) is AnswerValidator.Verdict.Ok)
        val long = AnswerValidator.check("One sentence here. " + "Another one that goes on. ".repeat(20), emptySet(), 120)
        assertTrue(long.toString(), (long as AnswerValidator.Verdict.Ok).text.length <= 120 && long.text.endsWith("."))
    }
}
