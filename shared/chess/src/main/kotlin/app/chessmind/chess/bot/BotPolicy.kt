package app.chessmind.chess.bot

import app.chessmind.chess.Move
import app.chessmind.chess.PieceType
import app.chessmind.chess.Position
import app.chessmind.chess.Side
import app.chessmind.chess.Squares
import app.chessmind.chess.uci.UciScore
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * A move the engine considered, with its score for the side to move. [rank] is 1 for the engine's first choice.
 * [pv] is the engine's principal variation starting with [move] (empty when it wasn't kept).
 */
data class Candidate(val move: Move, val score: UciScore, val rank: Int, val pv: List<Move> = emptyList())

/** The move a bot decided on, with the facts behind it (for logs and calibration, never shown as "engine says"). */
data class BotChoice(
    val move: Move,
    /** Centipawns given up compared with the best candidate. */
    val lossCp: Int,
    val lapse: Boolean,
    val eligible: Int,
)

/**
 * Picks a human-like move from engine candidates: usually a good one, sometimes an inaccuracy and rarely a lapse.
 * The choice never adds strength beyond what the search found. Deterministic for a given [Random].
 */
object BotPolicy {

    fun choose(position: Position, candidates: List<Candidate>, config: BotConfig, random: Random): BotChoice {
        require(candidates.isNotEmpty()) { "No candidates" }
        val sorted = candidates.distinctBy { it.move }.sortedByDescending { it.score }
        val best = sorted.first()
        val bestCp = best.score.centipawns

        if (best.score == UciScore.Mate(1) && random.nextDouble() >= config.missMateInOneChance) {
            return BotChoice(best.move, 0, lapse = false, eligible = 1)
        }

        val lapse = random.nextDouble() < config.blunderChance
        val cap = if (lapse) config.blunderCapCp * 3 else config.blunderCapCp
        val opening = position.fullmoveNumber <= OPENING_MOVES
        val temperature = when {
            lapse -> config.temperatureCp * 2.5
            opening -> config.openingTemperatureCp
            else -> config.temperatureCp
        }

        val eligible = sorted.filter { bestCp - it.score.centipawns <= cap }
        val utilities = eligible.map { c ->
            val loss = (bestCp - c.score.centipawns).toDouble()
            (-loss + config.styleWeightCp * styleScore(position, c, config.style)) / temperature
        }
        val top = utilities.max()
        val weights = utilities.map { exp(it - top) }
        var pick = random.nextDouble() * weights.sum()
        var chosen = eligible.last()
        for (i in eligible.indices) {
            pick -= weights[i]
            if (pick <= 0) {
                chosen = eligible[i]
                break
            }
        }
        return BotChoice(chosen.move, bestCp - chosen.score.centipawns, lapse, eligible.size)
    }

    /**
     * How long a human would take, in milliseconds. UX only: the move is already chosen. Quick for forced moves and
     * recaptures, longer when several moves are close or when in check.
     */
    fun thinkTimeMs(
        position: Position,
        candidates: List<Candidate>,
        lastMove: Move?,
        random: Random,
        remainingClockMs: Long? = null,
    ): Long {
        val legal = position.legalMoves().size
        if (legal == 1) return 450
        val bestCp = candidates.maxOfOrNull { it.score.centipawns } ?: 0
        val close = candidates.count { bestCp - it.score.centipawns <= 50 }
        var ms = 1400.0 + 280.0 * (close - 1).coerceAtLeast(0)
        if (position.isInCheck()) ms += 700
        if (position.fullmoveNumber <= OPENING_MOVES) ms *= 0.55
        if (lastMove != null && candidates.firstOrNull()?.move?.to == lastMove.to) ms *= 0.6
        ms *= exp(gaussian(random) * 0.35)
        var result = ms.toLong().coerceIn(400, 7000)
        if (remainingClockMs != null) result = minOf(result, max(250, remainingClockMs / 25))
        return result
    }

    /** Style preference for a candidate, roughly -1.5..1.5. */
    internal fun styleScore(position: Position, c: Candidate, style: BotStyle): Double {
        val m = c.move
        val us = position.sideToMove
        val mover = position.pieceAt(m.from) ?: return 0.0
        val after = position.play(m)
        val check = if (after.isInCheck()) 1.0 else 0.0
        val capture = if (position.isCapture(m)) 1.0 else 0.0
        val castle = if (position.isCastling(m)) 1.0 else 0.0
        val enemyKing = position.kingSquare(us.opposite)
        val approach = ((distance(m.from, enemyKing) - distance(m.to, enemyKing)) / 3.0).coerceIn(-1.0, 1.0)
        val forward = if (us == Side.WHITE) Squares.rank(m.to) - Squares.rank(m.from) else Squares.rank(m.from) - Squares.rank(m.to)
        val pawnStorm = if (mover.type == PieceType.PAWN && forward > 0 &&
            abs(Squares.file(m.from) - Squares.file(enemyKing)) <= 2 && position.fullmoveNumber > 6
        ) 1.0 else 0.0
        val retreat = if (forward < 0 && capture == 0.0 && mover.type != PieceType.KING) 1.0 else 0.0
        val captured = position.capturedPiece(m)
        val trade = if (captured != null && captured.type != PieceType.PAWN && captured.type.value == mover.type.value) 1.0 else 0.0
        val backRank = if (us == Side.WHITE) 0 else 7
        val development = if ((mover.type == PieceType.KNIGHT || mover.type == PieceType.BISHOP) &&
            Squares.rank(m.from) == backRank && position.fullmoveNumber <= 12
        ) 1.0 else 0.0
        val quietMove = if (capture == 0.0 && check == 0.0) 1.0 else 0.0
        val notFirst = ((c.rank - 1).coerceIn(0, 3)) / 3.0

        val score = style.aggression * (0.5 * check + 0.6 * approach + 0.5 * pawnStorm - 0.3 * trade) +
            style.forcing * (0.55 * check + 0.55 * capture) +
            style.solidity * (0.7 * castle + 0.3 * retreat + 0.4 * trade - 0.3 * pawnStorm) +
            style.quiet * (0.35 * quietMove + 0.35 * development + 0.2 * castle) +
            style.originality * 0.8 * notFirst
        return score.coerceIn(-1.5, 1.5)
    }

    private fun distance(a: Int, b: Int): Int =
        max(abs(Squares.file(a) - Squares.file(b)), abs(Squares.rank(a) - Squares.rank(b)))

    private fun gaussian(random: Random): Double {
        val u1 = random.nextDouble().coerceAtLeast(1e-12)
        val u2 = random.nextDouble()
        return sqrt(-2.0 * ln(u1)) * kotlin.math.cos(2 * Math.PI * u2)
    }

    private const val OPENING_MOVES = 6
}
