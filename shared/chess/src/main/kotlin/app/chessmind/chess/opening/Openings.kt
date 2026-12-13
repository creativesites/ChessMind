package app.chessmind.chess.opening

import app.chessmind.chess.Move
import app.chessmind.chess.Position
import java.util.zip.GZIPInputStream

/** A named opening (ECO code and name), from the Lichess chess-openings table (CC0, github.com/lichess-org/chess-openings). */
data class Opening(val eco: String, val name: String) {
    /** "Sicilian Defense" for "Sicilian Defense: Najdorf Variation". */
    val family: String get() = name.substringBefore(':')
}

/** Where the game left known theory. */
data class OpeningInfo(
    /** The deepest named opening the game reached, if any. */
    val opening: Opening?,
    /** How many plies from the start were book moves (the moves until the game first left the table). */
    val bookPlies: Int,
)

/**
 * Opening theory: every position on a named line of the table. A move is "book" when the position it reaches is in the
 * table and every move before it was book too. Positions are matched on piece placement, side to move and castling
 * rights (en passant is left out so transpositions with a double pawn step still match).
 */
object Openings {
    private const val RESOURCE = "/app/chessmind/chess/openings.tsv.gz"

    /** Position key → the opening named there, or null for a position that is only on the way to one. */
    private val table: Map<String, Opening?> by lazy { load() }

    fun key(position: Position): String = position.toFen().split(' ').take(3).joinToString(" ")

    fun isBook(position: Position): Boolean = key(position) in table

    fun named(position: Position): Opening? = table[key(position)]

    /** Opening and book length of a game from the standard start. A game from a set-up position has no opening. */
    fun of(positions: List<Position>): OpeningInfo {
        if (positions.isEmpty() || positions.first() != Position.START) return OpeningInfo(null, 0)
        var opening: Opening? = null
        var book = 0
        for (i in 1 until positions.size) {
            val k = key(positions[i])
            if (k !in table) break
            book = i
            table[k]?.let { opening = it }
        }
        return OpeningInfo(opening, book)
    }

    private fun load(): Map<String, Opening?> {
        val stream = Openings::class.java.getResourceAsStream(RESOURCE) ?: return emptyMap()
        val map = HashMap<String, Opening?>(12_000)
        GZIPInputStream(stream).bufferedReader().useLines { lines ->
            lines.forEach { line ->
                val parts = line.split('\t')
                when (parts.size) {
                    1 -> map.putIfAbsent(parts[0], null)
                    3 -> map[parts[0]] = Opening(parts[1], parts[2])
                }
            }
        }
        return map
    }

    /** Builds the table's lines from the Lichess TSVs (eco, name, pgn): one per position, named ones with ECO and name. */
    fun compile(rows: Sequence<Triple<String, String, String>>): List<String> {
        val named = LinkedHashMap<String, Opening>()
        val passed = LinkedHashSet<String>()
        rows.forEach { (eco, name, pgn) ->
            var position = Position.START
            val sans = pgn.split(' ').filter { it.isNotBlank() && !it.endsWith('.') }
            sans.forEachIndexed { i, san ->
                val move: Move = app.chessmind.chess.San.parse(position, san)
                position = position.play(move)
                val k = key(position)
                if (i == sans.lastIndex) {
                    // The shortest line wins a transposed position (the more general name).
                    val prev = named[k]
                    if (prev == null || prev.name.length > name.length) named[k] = Opening(eco, name)
                } else {
                    passed += k
                }
            }
        }
        return named.map { (k, o) -> "$k\t${o.eco}\t${o.name}" } + passed.filter { it !in named }
    }
}
