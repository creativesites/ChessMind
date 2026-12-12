package app.chessmind.chess.uci

import app.chessmind.chess.Move

/** An engine score from the side to move's point of view. */
sealed interface UciScore : Comparable<UciScore> {
    /** Centipawns. */
    data class Cp(val value: Int) : UciScore

    /** Mate in [moves] full moves; negative means the side to move is getting mated. */
    data class Mate(val moves: Int) : UciScore

    /**
     * A single number for comparing and subtracting scores. Mates map beyond any real evaluation, nearer mates being
     * larger, so "mate in 2" > "mate in 5" > +20.00 > … > "mated in 5" > "mated in 2".
     */
    val centipawns: Int
        get() = when (this) {
            is Cp -> value.coerceIn(-MATE_BASE + 1000, MATE_BASE - 1000)
            is Mate -> if (moves > 0) MATE_BASE - moves * 10 else -MATE_BASE - moves * 10
        }

    override fun compareTo(other: UciScore): Int = centipawns.compareTo(other.centipawns)

    /** The same score from the opponent's point of view. */
    operator fun unaryMinus(): UciScore = when (this) {
        is Cp -> Cp(-value)
        is Mate -> Mate(-moves)
    }

    companion object {
        const val MATE_BASE = 100_000
    }
}

/** One `info … multipv k … score … pv …` line. Lines without a score or a PV are not represented. */
data class UciInfo(
    val depth: Int,
    val multiPv: Int,
    val score: UciScore,
    /** The score is only a bound (`lowerbound`/`upperbound`), reported mid-search. */
    val isBound: Boolean,
    val pv: List<Move>,
    val nodes: Long?,
)

object Uci {

    /** Parses an `info` line that carries a score and a principal variation; null for anything else. */
    fun parseInfo(line: String): UciInfo? {
        val t = line.trim().split(WS)
        if (t.firstOrNull() != "info") return null
        var depth = -1
        var multiPv = 1
        var score: UciScore? = null
        var bound = false
        var nodes: Long? = null
        var pv: List<Move> = emptyList()
        var i = 1
        while (i < t.size) {
            when (t[i]) {
                "depth" -> depth = t.getOrNull(++i)?.toIntOrNull() ?: return null
                "multipv" -> multiPv = t.getOrNull(++i)?.toIntOrNull() ?: return null
                "nodes" -> nodes = t.getOrNull(++i)?.toLongOrNull()
                "score" -> {
                    val kind = t.getOrNull(++i)
                    val v = t.getOrNull(++i)?.toIntOrNull() ?: return null
                    score = when (kind) {
                        "cp" -> UciScore.Cp(v)
                        "mate" -> UciScore.Mate(v)
                        else -> return null
                    }
                }
                "lowerbound", "upperbound" -> bound = true
                "pv" -> {
                    pv = t.subList(i + 1, t.size).mapNotNull { runCatching { Move.fromUci(it) }.getOrNull() }
                    i = t.size
                }
                // A free-text field: nothing after it is structured.
                "string" -> i = t.size
            }
            i++
        }
        val s = score ?: return null
        if (depth < 0 || pv.isEmpty()) return null
        return UciInfo(depth, multiPv, s, bound, pv, nodes)
    }

    /** `bestmove e2e4 ponder e7e5` → e2e4. `bestmove (none)` (no legal moves) → null. */
    fun parseBestMove(line: String): BestMove? {
        val t = line.trim().split(WS)
        if (t.firstOrNull() != "bestmove" || t.size < 2) return null
        val move = runCatching { Move.fromUci(t[1]) }.getOrNull()
        val ponder = t.indexOf("ponder").takeIf { it > 0 }?.let { t.getOrNull(it + 1) }
            ?.let { runCatching { Move.fromUci(it) }.getOrNull() }
        return BestMove(move, ponder)
    }

    data class BestMove(val move: Move?, val ponder: Move?)

    private val WS = Regex("\\s+")
}
