package app.chessmind.chess.bot

import app.chessmind.chess.Game
import app.chessmind.chess.Move
import app.chessmind.chess.Position
import app.chessmind.chess.opening.Openings
import kotlin.random.Random

/**
 * The openings each opponent likes. Without one a bot picks among moves the engine rates about equal, which gives
 * first moves no person plays; with one, a player meets the same openings they'd meet anywhere else.
 */
object BotBook {
    private class Line(val weight: Int, val moves: String)

    private val WHITE = mapOf(
        "solid" to listOf(
            Line(5, "d4 d5 Bf4 Nf6 e3 e6 Nf3 Bd6 Bg3"), Line(3, "d4 Nf6 Bf4 g6 e3 Bg7 Nf3 O-O Be2"), Line(3, "d4 d5 Nf3 Nf6 c4 e6 Nc3 Be7 Bf4"),
            Line(2, "e4 e5 Nf3 Nc6 Nc3 Nf6 Bb5"), Line(2, "e4 c5 Nf3 d6 Bb5+"), Line(2, "e4 e6 d4 d5 exd5 exd5 Nf3"), Line(2, "e4 c6 d4 d5 exd5 cxd5 Bd3"),
        ),
        "classical" to listOf(
            Line(5, "d4 d5 c4 e6 Nc3 Nf6 Bg5 Be7 e3"), Line(3, "d4 d5 c4 c6 Nf3 Nf6 Nc3"), Line(2, "d4 d5 c4 dxc4 e3 Nf6 Bxc4"), Line(3, "d4 Nf6 c4 g6 Nc3 Bg7 e4 d6 Nf3"),
            Line(3, "d4 Nf6 c4 e6 Nc3 Bb4 e3"), Line(2, "c4 e5 Nc3 Nf6 Nf3 Nc6 g3"), Line(2, "e4 e5 Nf3 Nc6 Bb5 a6 Ba4 Nf6 O-O"),
        ),
        "sharp" to listOf(
            Line(5, "e4 e5 Nf3 Nc6 Bc4 Bc5 c3 Nf6 d4"), Line(3, "e4 e5 Nf3 Nc6 Bc4 Nf6 Ng5"), Line(4, "e4 e5 Nf3 Nc6 d4 exd4 Nxd4"), Line(2, "e4 e5 Nc3 Nf6 f4"),
            Line(4, "e4 c5 Nf3 d6 d4 cxd4 Nxd4 Nf6 Nc3"), Line(3, "e4 c5 Nf3 Nc6 d4 cxd4 Nxd4"), Line(3, "e4 c6 d4 d5 e5 Bf5 h4"), Line(3, "e4 e6 d4 d5 Nc3"), Line(2, "e4 d5 exd5 Qxd5 Nc3"),
            Line(2, "d4 d5 c4 e6 Nc3 Nf6 cxd5 exd5 Bg5"),
        ),
        "mixed" to listOf(
            Line(3, "c4 e5 Nc3 Nf6 g3"), Line(3, "Nf3 d5 g3 Nf6 Bg2"), Line(3, "e4 e5 Bc4 Nf6 d3"), Line(3, "d4 Nf6 Bg5"), Line(2, "e4 c5 Nc3 Nc6 g3"), Line(2, "e4 e6 d3 d5 Nd2"),
            Line(2, "e4 c6 Nc3 d5 Nf3 Bg4 h3"), Line(2, "d4 d5 Bf4 c5 e3"),
        ),
    )

    private val BLACK = mapOf(
        "solid" to listOf(
            Line(5, "e4 c6 d4 d5 Nc3 dxe4 Nxe4 Bf5"), Line(4, "e4 c6 d4 d5 e5 Bf5"), Line(3, "e4 c6 d4 d5 exd5 cxd5"), Line(4, "e4 e5 Nf3 Nc6 Bc4 Be7"), Line(2, "e4 c6 Nf3 d5"),
            Line(5, "d4 d5 c4 e6 Nc3 Nf6 Bg5 Be7"), Line(3, "d4 d5 c4 c6 Nf3 Nf6"), Line(3, "d4 d5 Bf4 Nf6 e3 e6"), Line(3, "d4 d5 Nf3 Nf6"), Line(2, "c4 e6 Nc3 d5"), Line(2, "Nf3 d5"),
        ),
        "classical" to listOf(
            Line(6, "e4 e5 Nf3 Nc6 Bb5 a6 Ba4 Nf6 O-O Be7"), Line(5, "e4 e5 Nf3 Nc6 Bc4 Bc5 c3 Nf6"), Line(3, "e4 e5 Nf3 Nc6 d4 exd4 Nxd4 Nf6"), Line(3, "e4 e6 d4 d5 Nc3 Nf6"), Line(2, "e4 e5 Bc4 Nf6"),
            Line(4, "d4 d5 c4 e6 Nc3 Nf6 Bg5 Be7"), Line(3, "d4 Nf6 c4 e6 Nc3 Bb4"), Line(3, "d4 d5 Bf4 c5 e3 Nc6"), Line(3, "d4 d5 Nf3 Nf6"), Line(2, "c4 e5"), Line(2, "Nf3 Nf6"),
        ),
        "sharp" to listOf(
            Line(5, "e4 c5 Nf3 d6 d4 cxd4 Nxd4 Nf6 Nc3 a6"), Line(3, "e4 c5 Nf3 Nc6 d4 cxd4 Nxd4 Nf6"), Line(6, "e4 e5 Nf3 Nc6 Bc4 Nf6"), Line(3, "e4 e5 Nf3 Nc6 Bb5 Nf6"), Line(2, "e4 e5 Nf3 Nc6 d4 exd4 Nxd4 Bc5"), Line(2, "e4 e5 f4 exf4"),
            Line(5, "d4 Nf6 c4 g6 Nc3 Bg7 e4 d6 Nf3 O-O"), Line(3, "d4 d5 c4 dxc4"), Line(3, "d4 Nf6 Bf4 g6"), Line(3, "d4 d5 Bf4 c5 e3 Nc6"), Line(2, "c4 e5"), Line(2, "Nf3 d5"),
        ),
        "mixed" to listOf(
            Line(4, "e4 d5 exd5 Qxd5 Nc3 Qa5"), Line(4, "e4 e5 Nf3 Nc6 Bc4 Bc5"), Line(3, "e4 e6 d4 d5 e5 c5"), Line(3, "e4 c5 Nf3 e6"), Line(2, "e4 c6 d4 d5 e5 c5"), Line(2, "e4 g6 d4 Bg7"),
            Line(4, "d4 f5"), Line(3, "d4 d5 c4 c6"), Line(3, "d4 Nf6 c4 e6 Nf3 b6"), Line(3, "d4 d5 Bf4 Nf6 e3 Bf5"), Line(2, "c4 c5"), Line(2, "Nf3 c5"),
        ),
    )

    private val TASTE = mapOf("bea" to "classical", "ada" to "solid", "elena" to "classical", "tomasz" to "sharp", "marco" to "sharp", "iris" to "mixed")

    private class Entry(val position: Position, val moves: LinkedHashMap<Move, Int> = LinkedHashMap())

    private val books: Map<String, Map<String, Entry>> by lazy {
        TASTE.values.toSet().associateWith { taste ->
            val book = HashMap<String, Entry>()
            fun add(lines: List<Line>, side: app.chessmind.chess.Side) = lines.forEach { line ->
                var g = Game()
                line.moves.split(' ').forEach { san ->
                    val p = g.position
                    val next = g.play(san)
                    // A line belongs to one side: the other side's moves in it are only the way there.
                    if (p.sideToMove == side) book.getOrPut(Openings.key(p)) { Entry(p) }.moves.merge(next.lastMove!!, line.weight, Int::plus)
                    g = next
                }
            }
            add(WHITE.getValue(taste), app.chessmind.chess.Side.WHITE)
            add(BLACK.getValue(taste), app.chessmind.chess.Side.BLACK)
            book
        }
    }

    /** The move [botId] plays from memory here, or null once it has to think for itself. */
    fun choose(position: Position, botId: String, random: Random): Move? {
        val moves = books[TASTE[botId]]?.get(Openings.key(position))?.moves ?: return null
        var pick = random.nextInt(moves.values.sum())
        return moves.entries.first { (_, w) -> (pick < w).also { pick -= w } }.key
    }

    /** Every book move of [botId], for tests. */
    internal fun moves(botId: String): List<Pair<Position, Move>> =
        books[TASTE[botId]].orEmpty().values.flatMap { e -> e.moves.keys.map { e.position to it } }
}
