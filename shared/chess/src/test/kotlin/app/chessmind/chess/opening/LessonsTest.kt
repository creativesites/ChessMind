package app.chessmind.chess.opening

import app.chessmind.chess.Game
import app.chessmind.chess.Move
import app.chessmind.chess.Position
import app.chessmind.chess.San
import app.chessmind.chess.Side
import app.chessmind.chess.bot.BotBook
import app.chessmind.chess.bot.BotConfig
import java.io.File
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue

class LessonsTest {
    private fun game(moves: String) = Game.fromSanMoves(moves.split(' '))

    @Test
    fun `every line starts at move one, has words at each step and ends on the player's move`() {
        assertEquals(6, Lessons.all.size)
        for (l in Lessons.all) {
            val lines = l.lines()
            assertTrue(lines.size >= 5, "${l.id}: ${lines.size} lines")
            for (g in lines) {
                assertEquals(l.side.opposite, g.sideToMove, "${l.id} ends on the opponent's move: ${g.sanMoves()}")
                assertTrue(g.plyCount in 8..22, "${l.id}: ${g.sanMoves()}")
                for (i in 0 until g.plyCount) {
                    val p = g.positionAt(i)
                    if (p.sideToMove == l.side) {
                        val s = assertNotNull(l.step(p))
                        assertTrue(s.ask.endsWith("?") && s.why.endsWith("."), "${l.id} ${s.san}: ${s.ask}")
                        assertTrue(s.ask.length <= 190 && s.why.length <= 230, "${l.id} ${s.san} is too long")
                        // The question must not give the move away.
                        assertTrue(s.san !in s.ask, "${l.id}: the question names ${s.san}")
                    }
                }
            }
            assertTrue(l.achieved.isNotEmpty() && l.plan.isNotEmpty() && l.watchFor.isNotEmpty())
        }
    }

    @Test
    fun `every step and reply is reached by some line`() {
        for (l in Lessons.all) {
            val seen = l.lines().flatMap { g -> (0..g.plyCount).map { Openings.key(g.positionAt(it)) } }.toSet()
            assertEquals(emptySet(), l.positions() - seen, l.id)
        }
    }

    @Test
    fun `a normal game is recognised once the opening is on the board`() {
        assertNull(Lessons.recognise(game("e4 e5"), Side.WHITE))
        assertEquals("italian", Lessons.recognise(game("e4 e5 Nf3 Nc6"), Side.WHITE)?.id)
        assertEquals("london", Lessons.recognise(game("d4 d5 Bf4 Nf6"), Side.WHITE)?.id)
        assertEquals("queens-gambit", Lessons.recognise(game("d4 d5 c4 e6"), Side.WHITE)?.id)
        assertEquals("open-game", Lessons.recognise(game("e4 e5 Nf3"), Side.BLACK)?.id)
        assertEquals("caro-kann", Lessons.recognise(game("e4 c6 d4"), Side.BLACK)?.id)
        assertEquals("qgd", Lessons.recognise(game("d4 d5 c4 e6 Nc3"), Side.BLACK)?.id)
        // The opponent already left the lesson, or it's not the player's turn.
        assertNull(Lessons.recognise(game("d4 d5 Bf4 g5"), Side.WHITE))
        assertNull(Lessons.recognise(game("e4 e5 Nf3 Nc6 Bc4"), Side.WHITE))
    }

    @Test
    fun `lines that transpose share their steps`() {
        assertEquals("d3", italian.step(game("e4 e5 Nf3 Nc6 Bc4 Bc5 c3 Nf6").position)?.san)
        assertEquals("c3", italian.step(game("e4 e5 Nf3 Nc6 Bc4 Nf6 d3 Bc5").position)?.san)
        assertEquals("O-O", italian.step(game("e4 e5 Nf3 Nc6 Bc4 Nf6 d3 Bc5 c3 d6").position)?.san)
    }

    @Test
    fun `the first run is the main line and later runs bring what was practised least`() {
        fun run(finished: List<String>): Game {
            var g = Game()
            while (true) {
                val s = italian.step(g.position)
                g = if (s != null) g.play(s.move) else g.play((italian.nextReply(g, finished) ?: return g).move)
            }
        }
        val done = mutableListOf<String>()
        repeat(italian.lines().size) { done += OpeningLesson.path(run(done)) }
        assertTrue(done[0].startsWith("e2e4 e7e5 g1f3 b8c6 f1c4 f8c5 c2c3"))
        assertEquals(done.size, done.toSet().size, "a line came back before the others were seen")
        // The second run already meets another third move.
        assertTrue(!done[1].startsWith("e2e4 e7e5 g1f3 b8c6 f1c4 f8c5"))
    }

    @Test
    fun `a move from later in the opening is told apart from a wrong one`() {
        val p = game("e4 e5 Nf3 Nc6").position
        assertTrue(italian.comesLater(p, San.parse(p, "d3")))
        assertTrue(!italian.comesLater(p, San.parse(p, "h4")))
        assertEquals(false, italian.detour(p, San.parse(p, "Bb5"))?.isError)
        assertNull(italian.detour(p, San.parse(p, "h4")))
    }

    @Test
    fun `opponents play real openings, each to their own taste`() {
        // Pip is a beginner and has no book: the first moves are as homemade as the rest.
        for (bot in BotConfig.all.filter { it != BotConfig.beginner }) {
            val firsts = (0 until 40).map { BotBook.choose(Position.START, bot.id, Random(it)) }
            assertTrue(firsts.all { it != null && it in Position.START.legalMoves() })
            assertTrue(firsts.toSet().size >= 2, bot.id)
            for (first in listOf("e4", "d4")) assertNotNull(BotBook.choose(game(first).position, bot.id, Random(1)), "${bot.id} has no answer to $first")
        }
        assertNull(BotBook.choose(game("a4 h5").position, "marco", Random(1)))
        val ada = (0 until 100).count { BotBook.choose(Position.START, "ada", Random(it)) == Move.fromUci("d2d4") }
        val marco = (0 until 100).count { BotBook.choose(Position.START, "marco", Random(it)) == Move.fromUci("d2d4") }
        assertTrue(ada > marco)
    }

    /**
     * Stockfish checks what is taught: the player's moves are sound, "wrong" moves really are worse, and other
     * openings really are playable. Skipped where Stockfish isn't installed (`apt install stockfish`, or `CHESSMIND_STOCKFISH=/path`).
     */
    @Test
    fun `Stockfish agrees with every lesson`() {
        val exe = File(System.getenv("CHESSMIND_STOCKFISH") ?: "/usr/games/stockfish")
        assumeTrue(exe.canExecute(), "Stockfish isn't installed here")
        data class Check(val label: String, val position: Position, val move: Move, val min: Int, val max: Int)
        val checks = Lessons.all.flatMap { l ->
            val seen = mutableSetOf<String>()
            l.lines().flatMap { g ->
                (0 until g.plyCount).flatMap { i ->
                    val p = g.positionAt(i)
                    if (p.sideToMove != l.side || !seen.add(Openings.key(p))) emptyList() else buildList {
                        val path = "${l.id} [${g.sanMoves().take(i).joinToString(" ")}]"
                        val s = l.step(p)!!
                        add(Check("$path ${s.san}", p, s.move, -999, 60))
                        l.detours(p).forEach { d ->
                            add(if (d.isError) Check("$path wrong ${d.san}", p, d.move, 35, 100_000) else Check("$path other ${d.san}", p, d.move, -999, 60))
                        }
                    }
                }
            }
        } + BotConfig.all.flatMap { b -> BotBook.moves(b.id).map { (p, m) -> Check("${b.id} book ${San.of(p, m)} in $p", p, m, -999, 90) } }.distinctBy { it.position to it.move }
        val pool = Executors.newFixedThreadPool(Runtime.getRuntime().availableProcessors())
        val engines = ThreadLocal.withInitial { Stockfish(exe) }
        val problems = try {
            checks.map { c ->
                pool.submit(Callable {
                    val e = engines.get()
                    fun loss(depth: Int) = e.score(c.position, null, depth) - e.score(c.position, c.move, depth)
                    // A quick look settles most moves; anything out of range gets a deeper one before it counts.
                    val loss = loss(15).let { if (it in c.min..c.max) it else loss(20) }
                    if (loss in c.min..c.max) null else "${c.label}: loses $loss"
                })
            }.mapNotNull { it.get() }
        } finally {
            pool.shutdown()
        }
        assertEquals(emptyList(), problems, "\n" + problems.joinToString("\n"))
    }

    /** The lessons as a document for chess players to check: `CHESSMIND_LESSON_SHEET=/path/file.md ./gradlew test`. */
    @Test
    fun `write the lesson sheet`() {
        val file = System.getenv("CHESSMIND_LESSON_SHEET")
        assumeTrue(file != null, "CHESSMIND_LESSON_SHEET isn't set")
        File(file!!).writeText(
            buildString {
                appendLine("# The six opening lessons, as the player reads them\n")
                appendLine("Written by `LessonsTest` from the lesson data, so edit the lessons and not this file. The player sees the")
                appendLine("question first; the move and the explanation come after they have played it or asked for help.")
                for (l in Lessons.all) {
                    appendLine("\n## ${l.name} (you play ${if (l.side == app.chessmind.chess.Side.WHITE) "White" else "Black"})\n\n${l.blurb}")
                    val seen = mutableSetOf<String>()
                    l.lines().forEachIndexed { n, g ->
                        val sans = g.sanMoves()
                        fun numbered(i: Int) = "${i / 2 + 1}${if (i % 2 == 0) "." else "…"}${sans[i]}"
                        appendLine("\n### Line ${n + 1}: ${sans.indices.joinToString(" ") { if (it % 2 == 0) "${it / 2 + 1}.${sans[it]}" else sans[it] }}\n")
                        for (i in 0 until g.plyCount) {
                            val p = g.positionAt(i)
                            if (!seen.add(Openings.key(p) + g.moves[i].uci())) continue
                            if (p.sideToMove != l.side) {
                                l.note(Game.fromUciMoves(g.moves.take(i + 1).map { it.uci() }))?.let { appendLine("- ${numbered(i)}: $it") }
                                continue
                            }
                            val s = l.step(p)!!
                            appendLine("- **${numbered(i)}** ${s.ask}  \n  ${s.why}")
                            l.detours(p).forEach { d -> appendLine("  - Instead ${d.san}${if (d.isError) " (called a mistake)" else ""}: ${d.text}") }
                        }
                    }
                    appendLine("\n**At the end:** ${l.achieved} ${l.plan}\n\n**What to watch for:** ${l.watchFor}")
                }
            },
        )
    }

    private class Stockfish(exe: File) {
        private val process = ProcessBuilder(exe.path).redirectErrorStream(true).start().also { p -> Runtime.getRuntime().addShutdownHook(Thread { p.destroy() }) }
        private val out = process.outputStream.bufferedWriter()
        private val input = process.inputStream.bufferedReader()

        /** Centipawns for the side to move, for the best move or for [only]. */
        fun score(p: Position, only: Move?, depth: Int): Int {
            out.write("ucinewgame\nposition fen ${p.toFen()}\ngo depth $depth" + (only?.let { " searchmoves ${it.uci()}" } ?: "") + "\n")
            out.flush()
            var score = 0
            while (true) {
                val line = input.readLine() ?: error("Stockfish stopped")
                if (line.startsWith("bestmove")) return score
                Regex("score (cp|mate) (-?\\d+)").find(line)?.let { m ->
                    val n = m.groupValues[2].toInt()
                    score = if (m.groupValues[1] == "cp") n else if (n > 0) 10_000 - n else -10_000 - n
                }
            }
        }
    }
}
