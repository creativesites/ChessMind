package app.chessmind.chess.coach

import app.chessmind.chess.Move
import app.chessmind.chess.Piece
import app.chessmind.chess.Position
import app.chessmind.chess.Side
import app.chessmind.chess.Squares
import app.chessmind.chess.bot.Candidate
import app.chessmind.chess.explain.Exchange
import app.chessmind.chess.explain.Reason
import app.chessmind.chess.explain.Reasons
import app.chessmind.chess.explain.Voice
import app.chessmind.chess.uci.UciScore

/**
 * Why a move is held (CHESS_ENGINE_ARCHITECTURE.md §9). Every fact here comes from the board or from Stockfish; the
 * coach's words are built from these and never invent analysis.
 */
sealed interface HoldReason {
    /** The opponent's best reply; null if the engine gave none. */
    val reply: Move?

    /** After [reply], the piece on [victim] is lost. */
    data class LosesPiece(
        override val reply: Move?,
        val victim: Int,
        val piece: Piece,
        val attackers: List<Int>,
        val defenders: List<Int>,
    ) : HoldReason

    /** The opponent gets a forced mate. */
    data class AllowsMate(override val reply: Move?, val mateIn: Int) : HoldReason

    /** A large loss with no single loose piece to point at (a fork, a lost exchange, a positional collapse…). */
    data class Worse(override val reply: Move?) : HoldReason
}

data class Hold(
    val move: Move,
    /** Centipawns given up compared with the best move. */
    val lossCp: Int,
    val reason: HoldReason,
    /** The engine's best move in the position, for Direct coaching. */
    val better: Move?,
    /** What goes wrong, most telling first, each with its evidence ([Reasons]). */
    val why: List<Reason> = emptyList(),
)

object HeldMoveDetector {

    /** A loss this big is always held, whatever the cooldown. */
    const val ALWAYS_HOLD_CP = 500

    /** Plies between holds for anything smaller, so the coach doesn't nag (§9: about one per 8 plies). */
    const val COOLDOWN_PLIES = 8

    /** Positions already this lost aren't coached move by move. */
    const val HOPELESS_CP = -700

    /**
     * Decides whether [move] should be held.
     *
     * @param before the engine's analysis of [position] (scores for the player to move), best first.
     * @param after the engine's best line in the position after [move], scored for the opponent.
     * @param thresholdCp the coaching level's threshold (Subtle 300, Guided 180, Direct 140).
     * @param pliesSinceLastHold null if nothing was held yet this game.
     */
    fun assess(
        position: Position,
        move: Move,
        before: List<Candidate>,
        after: Candidate?,
        thresholdCp: Int,
        pliesSinceLastHold: Int?,
    ): Hold? {
        val best = before.maxByOrNull { it.score } ?: return null
        if (after == null) return null
        if (position.legalMoves().size <= 1) return null
        val bestCp = best.score.centipawns
        if (bestCp <= HOPELESS_CP && best.score !is UciScore.Mate) return null
        val afterForPlayer = -after.score
        val loss = bestCp - afterForPlayer.centipawns
        val opponentMates = afterForPlayer is UciScore.Mate && afterForPlayer.moves < 0
        val alreadyMated = best.score is UciScore.Mate && best.score.moves < 0
        val allowsNewMate = opponentMates && !alreadyMated
        if (loss < thresholdCp && !allowsNewMate) return null
        // A big lead squandered to a still-winning position is not a blunder worth stopping a game for.
        if (!allowsNewMate && afterForPlayer.centipawns >= 500) return null
        val cooling = pliesSinceLastHold != null && pliesSinceLastHold < COOLDOWN_PLIES
        if (cooling && loss < ALWAYS_HOLD_CP && !allowsNewMate) return null

        val afterPos = position.play(move)
        val reply = after.move.takeIf { it in afterPos.legalMoves() }
        val reason = when {
            allowsNewMate -> HoldReason.AllowsMate(reply, -afterForPlayer.moves)
            else -> loosePiece(position, afterPos, move, after.takeIf { reply != null }) ?: HoldReason.Worse(reply)
        }
        return Hold(
            move, loss.coerceAtMost(UciScore.MATE_BASE), reason, best.move.takeIf { it != move },
            why = Reasons.bad(position, move, before.sortedByDescending { it.score }, listOf(after), Voice(position.sideToMove)),
        )
    }

    /**
     * The piece the reply wins. The exchange is followed to its end, so a piece that is simply traded, or attacked but
     * well defended, doesn't count. Null when no single piece on the board can be pointed at.
     */
    private fun loosePiece(position: Position, afterPos: Position, move: Move, reply: Candidate?): HoldReason.LosesPiece? {
        val me = position.sideToMove
        val result = reply?.let { Exchange.follow(position, listOf(move) + it.pv.ifEmpty { listOf(it.move) }, me) } ?: return null
        if (result.net >= 0) return null
        val lost = result.lostNet.filter { afterPos.pieceAt(it.square) == it.piece }.maxByOrNull { it.piece.type.value } ?: return null
        val attackers = afterPos.attackers(lost.square, me.opposite)
        if (attackers.isEmpty()) return null
        return HoldReason.LosesPiece(reply.move, lost.square, lost.piece, attackers, afterPos.attackers(lost.square, me))
    }
}

/**
 * Critical moments for "Think it through" (docs/design/01-product-ux-architecture.md §6.3): the best move is much
 * better than the next one, so finding it matters, and the game is still open.
 */
object CriticalMoment {
    const val GAP_CP = 150
    const val DECIDED_CP = 600

    fun isCritical(position: Position, candidates: List<Candidate>): Boolean {
        if (candidates.size < 2 || position.legalMoves().size < 3) return false
        val sorted = candidates.sortedByDescending { it.score }
        val best = sorted[0].score
        if (best is UciScore.Mate || kotlin.math.abs(best.centipawns) >= DECIDED_CP) return false
        return best.centipawns - sorted[1].score.centipawns >= GAP_CP
    }
}

/** What the opponent threatens: what they would play if it were their move again. */
object Threats {

    /** The same position with the other side to move, or null if that is not a legal position (side to move in check). */
    fun nullMove(position: Position): Position? {
        if (position.isInCheck()) return null
        val parts = position.toFen().split(" ").toMutableList()
        parts[1] = if (position.sideToMove == Side.WHITE) "b" else "w"
        parts[3] = "-"
        return runCatching { Position.fromFen(parts.joinToString(" ")) }.getOrNull()
    }

    data class Threat(val move: Move, val target: Int, val piece: Piece, val gainCp: Int)

    /**
     * Turns the opponent's best move in the null-move position into a threat against one of the player's pieces.
     * [current] is the engine score of the real position for the player; [threatScore] the score of the null-move
     * position for the opponent. A threat counts when it would gain at least [minGainCp].
     */
    fun threat(position: Position, threatMove: Move?, current: UciScore, threatScore: UciScore, minGainCp: Int = 150): Threat? {
        val nm = nullMove(position) ?: return null
        val m = threatMove?.takeIf { it in nm.legalMoves() } ?: return null
        val gain = threatScore.centipawns - (-current).centipawns
        if (gain < minGainCp || !nm.isCapture(m)) return null
        val target = if (nm.isEnPassant(m)) Squares.of(Squares.file(m.to), Squares.rank(m.from)) else m.to
        val piece = position.pieceAt(target)?.takeIf { it.side == position.sideToMove } ?: return null
        return Threat(m, target, piece, gain)
    }
}
