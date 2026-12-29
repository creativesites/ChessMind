package app.chessmind.screens

import app.chessmind.chess.Game
import app.chessmind.chess.GameStatus
import app.chessmind.chess.Move
import app.chessmind.chess.PieceType
import app.chessmind.chess.Position
import app.chessmind.chess.Side
import app.chessmind.chess.bot.BotConfig
import app.chessmind.chess.bot.BotPolicy
import app.chessmind.chess.bot.Candidate
import app.chessmind.chess.bot.SearchLimits
import app.chessmind.chess.review.GameReviewer
import app.chessmind.chess.review.Importance
import app.chessmind.engine.ProcessUciChannel
import app.chessmind.engine.UciEngine
import app.chessmind.feature.review.ReviewCopy
import app.chessmind.feature.review.ReviewGuide
import app.chessmind.review.StoredLine
import java.io.File
import java.util.TreeMap
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Holds the review's words to the engine's lines over whole games (docs/design/TEACHING_PLAN.md §5): nothing claimed
 * that the line doesn't show, and most mistakes explained. Needs Stockfish on the test machine (`apt install
 * stockfish`, or `CHESSMIND_STOCKFISH=/path`); skipped without it. The games are kept in `build/audit`, so a second
 * run only checks the words.
 */
class TeachingAuditTest {
    @Serializable
    private data class Played(val white: Boolean, val opponent: String, val moves: List<String>, val lines: List<List<StoredLine>>)

    private val engine = File(System.getenv("CHESSMIND_STOCKFISH") ?: "/usr/games/stockfish")
    private val dir = File("build/audit")

    private fun games(count: Int): List<Played> {
        val file = File(dir, "games-$count.json")
        if (file.exists()) return Json.decodeFromString(file.readText())
        assumeTrue("Stockfish isn't installed here", engine.canExecute())
        val games = runBlocking {
            (0 until count).map { g ->
                async(Dispatchers.IO.limitedParallelism(Runtime.getRuntime().availableProcessors())) {
                    val e = UciEngine(
                        { ProcessUciChannel(ProcessBuilder(engine.path).redirectErrorStream(true).start()) },
                        { mapOf("Threads" to "1", "Hash" to "16") }, Dispatchers.IO,
                    )
                    val random = Random(g + 100)
                    val white = g % 2 == 0
                    val opponent = BotConfig.all[1 + g % 4]
                    var game = Game()
                    while (game.status == GameStatus.Ongoing && game.plyCount < 100) {
                        val config = if ((game.sideToMove == Side.WHITE) == white) BotConfig.defender else opponent
                        val found = e.analyse(Position.START_FEN, game.moves, config.search.copy(movetimeMs = 80)).candidates
                        game = game.play(BotPolicy.choose(game.position, found, config, random).move)
                    }
                    val lines = (0..game.moves.size).map { i ->
                        if (game.positionAt(i).legalMoves().isEmpty()) emptyList()
                        else e.analyse(Position.START_FEN, game.moves.take(i), SearchLimits(3, 14, 150)).candidates.map(StoredLine::of)
                    }
                    e.shutdown()
                    Played(white, opponent.id, game.moves.map { it.uci() }, lines)
                }
            }.awaitAll()
        }
        dir.mkdirs()
        file.writeText(Json.encodeToString(games))
        return games
    }

    private fun material(p: Position, s: Side) = p.pieces().values.filter { it.type != PieceType.KING }.sumOf { if (it.side == s) it.type.value else -it.type.value }

    /** Counted here on its own, not with the code under test: the best and worst balance the line reaches for [s]. */
    private fun swing(from: Position, line: List<Move>, s: Side): IntRange {
        val start = material(from, s)
        var p = from
        val seen = mutableListOf(0)
        line.forEachIndexed { i, m ->
            if (m !in p.legalMoves()) return@forEachIndexed
            p = p.play(m)
            // Only count when the last capture isn't taken straight back.
            val next = line.getOrNull(i + 1)
            if (next != null) {
                if (next.to != m.to) seen += material(p, s) - start
            } else {
                // The line stops here, perhaps in the middle of an exchange: finish it with a retake that is final.
                val retake = p.legalMoves().filter { it.to == m.to }.map(p::play).firstOrNull { q -> q.legalMoves().none { it.to == m.to } }
                seen += material(retake ?: p, s) - start
            }
        }
        return seen.min()..seen.max()
    }

    @Test
    fun `the review claims only what the engine lines show`() {
        val stats = TreeMap<String, Int>()
        fun count(key: String, by: Int = 1) { stats[key] = (stats[key] ?: 0) + by }
        val out = StringBuilder()
        val wrong = mutableListOf<String>()
        games(12).forEachIndexed { g, played ->
            val game = Game.fromUciMoves(played.moves)
            val me = if (played.white) Side.WHITE else Side.BLACK
            val positions = (0..game.moves.size).map(game::positionAt)
            val analyses: List<List<Candidate>> = played.lines.map { l -> l.mapIndexed { i, x -> x.toCandidate(i + 1) } }
            val review = GameReviewer.review(positions, game.moves, analyses, me)
            val stops = ReviewGuide.stops(review, game, me).associateBy { it.ply }
            count("big moments", review.keyMoments.count { it.importance <= Importance.HIGH })
            count("big moments stopped at", review.keyMoments.count { k -> k.importance <= Importance.HIGH && k.ply in stops })
            out.appendLine("== game $g, player ${if (played.white) "White" else "Black"} against ${played.opponent}: ${review.opening.opening?.name}")
            review.notes.forEach { n ->
                val before = positions[n.ply]
                val previous = if (n.ply > 0) positions[n.ply - 1] to game.moves[n.ply - 1] else null
                val c = ReviewCopy.moveCopy(n, before, review.evals, me, "Marco", review, previous)
                stops[n.ply]?.chapter?.let { out.appendLine("  -- ${it.title}: ${it.text}") }
                out.appendLine("${c.label} [${c.kicker}${c.change?.let { " $it" } ?: ""}] ${c.text}${c.better?.let { " | $it" } ?: ""}${c.takeaway?.let { " >> $it" } ?: ""}")
                val line = listOf(n.played) + n.replies.firstOrNull()?.pv.orEmpty()
                if (" loses " in c.text) {
                    count("claims of a loss")
                    if (swing(before, line, n.mover).first >= 0) wrong += "game $g: ${c.label} ${c.text} (${ReviewCopy.lineText(before, line, n.ply)})"
                }
                val better = n.lines.firstOrNull()
                if (" wins " in c.better.orEmpty() && better != null && n.best != null) {
                    count("claims of a win")
                    if (swing(before, better.pv, n.mover).last <= 0) wrong += "game $g: ${c.label} ${c.better} (${ReviewCopy.lineText(before, better.pv, n.ply)})"
                }
                n.best?.let { if (before.pieceAt(it.from)?.side != n.mover) wrong += "game $g: ${c.label} the better move has no piece to move" }
                if (n.mover == me) {
                    val kind = if (n.quality.isError) "mistakes" else "good moves"
                    count(kind)
                    if (c.hasReason) count("$kind with a reason")
                }
            }
        }
        dir.mkdirs()
        File(dir, "review.txt").writeText(out.toString())
        File(dir, "stats.txt").writeText(stats.entries.joinToString("\n") { "${it.key}: ${it.value}" } + "\n\nwrong: ${wrong.size}\n" + wrong.joinToString("\n"))
        assertEquals("Claims the line doesn't support:\n" + wrong.joinToString("\n"), 0, wrong.size)
        assertTrue("Mistakes with a reason: $stats", stats.getValue("mistakes with a reason") >= 0.8 * stats.getValue("mistakes"))
        assertTrue("Good moves with a reason: $stats", stats.getValue("good moves with a reason") >= 0.7 * stats.getValue("good moves"))
        assertEquals("Every big moment is a stop: $stats", stats["big moments"], stats["big moments stopped at"])
    }
}
