package app.chessmind.ai

import app.chessmind.common.AppResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Calls the real Gemini API. Runs only when GEMINI_LIVE_KEY is set (never in CI); prints answers and timings. */
class GeminiLiveTest {
    private val key = System.getenv("GEMINI_LIVE_KEY").orEmpty()

    @Test
    fun `live explain and reflect`() = runBlocking {
        assumeTrue("set GEMINI_LIVE_KEY to run", key.isNotBlank())
        val coach = GeminiAiCoach(GeminiClient(key), Dispatchers.IO)
        val explain = ExplainRequest(
            fen = "r1bq1rk1/ppp2ppp/2np1n2/2b1p3/2B1P3/2PP1N2/PP3PPP/RNBQ1RK1 w - - 0 7",
            playerSide = "White", level = "Guided",
            question = "Explain why Nd4 is a mistake and how to spot this kind of problem before moving.",
            facts = listOf(
                "After Nd4, Black's best reply is exd4 and White loses the knight on d4.",
                "d4 is attacked by Black's pawn on e5, knight on c6, bishop on c5.",
                "d4 is defended only by White's pawn on c3.",
                "A stronger move is Re1.",
            ),
            moves = setOf("Nd4", "exd4", "Re1"),
        )
        var t = System.currentTimeMillis()
        val e = coach.explain(explain)
        println("EXPLAIN ${System.currentTimeMillis() - t} ms: $e")
        t = System.currentTimeMillis()
        val r = coach.reflect(
            ReflectRequest(
                "White", "Guided", "the player won by checkmate after 31 moves (1-0)",
                listOf(
                    "Move 7: the coach held Nd4: After Nd4, Black's best reply is exd4 and White loses the knight on d4. The player reconsidered and chose another move.",
                    "Move 15: at a critical moment the player used Think it through: spotted the threat to the bishop on b5, compared 2 candidate moves, and played Ba4, which held up.",
                    "Move 22: the coach held Qxb7: After Qxb7, Black's best reply is Rb8 and White loses the queen on b7. The player played it anyway. Marco punished it with Rb8.",
                    "The player took back 1 time.",
                ),
                setOf("Nd4", "Ba4", "Qxb7", "Rb8"),
            ),
        )
        println("REFLECT ${System.currentTimeMillis() - t} ms: $r")
        assert(e is AppResult.Ok && r is AppResult.Ok)
    }
}
