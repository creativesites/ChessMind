package app.chessmind.chess.review

import app.chessmind.chess.Move
import app.chessmind.chess.Piece
import app.chessmind.chess.PieceType
import app.chessmind.chess.Position
import app.chessmind.chess.Side
import app.chessmind.chess.Squares
import app.chessmind.chess.bot.Candidate
import app.chessmind.chess.uci.UciScore
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt

/**
 * The post-game review (DATA_MODEL.md `games/{id}/review/main`, CHESS_ENGINE_ARCHITECTURE.md §1 "Review analysis"):
 * per-ply evaluations for the advantage ribbon and up to three moments worth a look.
 *
 * Every fact comes from Stockfish lines and the board. The words are written elsewhere from these facts (templates, or
 * the AI coach turning them into prose); nothing here is guessed.
 */
data class Review(
    /** Evaluation before each ply and after the last one, from White's side, in centipawns capped at ±[CAP]. */
    val evals: List<Int>,
    val moments: List<Moment>,
    val summary: Summary,
    /** Every costly move the player made while the game was open (for the skill map), oldest first. */
    val errors: List<Moment> = emptyList(),
    /** How many moves the player made. */
    val playerMoves: Int = 0,
    /** A note on every move of the game, both sides, in order (the move-by-move analysis). */
    val notes: List<MoveNote> = emptyList(),
) {
    /** 0–100 for [side]'s moves (Lichess-style, from winning chances), or null if it made none. */
    fun accuracy(side: Side): Int? {
        val mine = notes.filter { it.mover == side }
        if (mine.isEmpty()) return null
        return mine.map { GameReviewer.moveAccuracy(it.winLoss) }.average().roundToInt()
    }

    companion object {
        const val CAP = 1000
    }
}

/** How good a move was, from the drop in winning chances (Lichess thresholds). */
enum class MoveQuality(val label: String) { BEST("Best"), GOOD("Good"), INACCURACY("Inaccuracy"), MISTAKE("Mistake"), BLUNDER("Blunder") }

data class MoveNote(
    val ply: Int,
    val mover: Side,
    val played: Move,
    /** The engine's choice, or null when it agreed with the move played. */
    val best: Move?,
    /** Centipawns lost against the best move, for the mover. */
    val lossCp: Int,
    /** Winning chances lost, in percentage points (0–100). */
    val winLoss: Double,
    val quality: MoveQuality,
)

enum class MomentKind { GOOD_MOVE, GOOD_HABIT, MISSED_CHANCE, TURNING_POINT }

data class Moment(
    /** Index of the move in the game; the position before it is ply [ply]. */
    val ply: Int,
    val kind: MomentKind,
    val fen: String,
    val played: Move,
    /** The engine's choice when it was clearly better than [played]; null when the played move was the best. */
    val better: Move?,
    /** Centipawns given up by [played] (capped). */
    val lossCp: Int,
    /** What [better] does: checks, wins material, forks, mates. */
    val betterFacts: List<Fact>,
    /** What went wrong with [played]: the opponent's best reply and what it wins. */
    val playedFacts: List<Fact>,
    /** The opponent's best reply to [played]. */
    val reply: Move?,
)

/** A board fact about one move, for the coach's words and the board's beams and marks. */
sealed interface Fact {
    data object Check : Fact

    /** The move captures [piece] on [square]. */
    data class Captures(val square: Int, val piece: Piece) : Fact

    /** The piece that moved to [from] attacks all of [targets] at once. */
    data class Fork(val from: Int, val targets: List<Int>) : Fact

    /** The side that played the move can mate in [moves]. */
    data class Mates(val moves: Int) : Fact

    /** The opponent can mate in [moves] after this move. */
    data class AllowsMate(val moves: Int) : Fact

    /** After the opponent's reply the player loses [piece] on [square]. [guardMoved]: the moved piece was guarding it. */
    data class LosesPiece(val square: Int, val piece: Piece, val guardMoved: Boolean) : Fact

    /** The move develops a minor piece from the back rank, or castles (a good-habit moment). */
    data class Develops(val piece: Piece) : Fact
    data object Castles : Fact
}

/** "You led until move 23". All from the player's side. */
data class Summary(
    /** The full move (1-based) where the player was last clearly better, if they ever were. */
    val ledUntilMove: Int?,
    /** The full move where the game turned against the player for good, if it did. */
    val turnedAtMove: Int?,
    val bestEval: Int,
    val worstEval: Int,
)

enum class Phase { OPENING, MIDDLEGAME, ENDGAME }

object GameReviewer {
    /** Opening for the first 10 moves each; endgame once little but kings, pawns and a few pieces are left. */
    fun phase(position: Position, ply: Int): Phase {
        val material = position.pieces().values.filter { it.type != PieceType.KING && it.type != PieceType.PAWN }.sumOf { it.type.value }
        return when {
            material <= 14 -> Phase.ENDGAME
            ply < 20 -> Phase.OPENING
            else -> Phase.MIDDLEGAME
        }
    }

    /** A loss this big at one move is a turning point. */
    const val TURNING_CP = 150
    /** A missed forcing win at least this big is a missed chance. */
    const val MISSED_CP = 100
    /** Within this of the best move counts as finding it. */
    const val FOUND_CP = 15
    /** The best move had to be this much better than the second for finding it to be worth praise. */
    const val ONLY_MOVE_GAP = 120
    /** "Clearly better" for the summary. */
    const val LEAD_CP = 100
    /** Past this the game is decided; moves there aren't coached as moments. */
    const val DECIDED_CP = 700

    /**
     * Reviews a finished game.
     *
     * @param positions the positions before each move, plus the final one (moves.size + 1 entries).
     * @param analyses the engine's best lines for each of [positions] (MultiPV 2 or more helps find "only moves"),
     *   scored for the side to move. A terminal position may have no lines.
     */
    fun review(positions: List<Position>, moves: List<Move>, analyses: List<List<Candidate>>, player: Side): Review {
        require(positions.size == moves.size + 1 && analyses.size == positions.size) { "One analysis per position" }
        val evals = positions.indices.map { i -> whiteEval(positions[i], analyses[i]) }

        data class Ply(val i: Int, val loss: Int, val best: Move?, val gap: Int, val bestCp: Int)
        val plies = moves.indices.filter { positions[it].sideToMove == player }.map { i ->
            val mover = positions[i].sideToMove
            val sign = if (mover == Side.WHITE) 1 else -1
            val sorted = analyses[i].sortedByDescending { it.score }
            val bestCp = sorted.firstOrNull()?.let { capped(it.score) } ?: evals[i] * sign
            val afterCp = evals[i + 1] * sign
            val best = sorted.firstOrNull()?.move
            val loss = if (best == moves[i]) 0 else (bestCp - afterCp).coerceAtLeast(0)
            val gap = if (sorted.size >= 2) capped(sorted[0].score) - capped(sorted[1].score) else 0
            Ply(i, loss, best, gap, bestCp)
        }
        val open = plies.filter { abs(it.bestCp) < DECIDED_CP }

        val chosen = mutableListOf<Moment>()
        fun taken(i: Int) = chosen.any { abs(it.ply - i) < 2 }

        // The turning point: the costliest move while the game was still open.
        open.filter { it.loss >= TURNING_CP }.maxByOrNull { it.loss }?.let { p ->
            chosen += moment(positions, moves, analyses, p.i, MomentKind.TURNING_POINT, p.best, p.loss)
        }
        // A missed chance: a forcing move (check, capture, fork, mate) that won clearly more than what was played.
        open.filter { it.loss >= MISSED_CP && !taken(it.i) && it.best != null }
            .map { it to factsOf(positions[it.i], it.best!!, analyses[it.i]) }
            .filter { (_, facts) -> facts.any { it is Fact.Check || it is Fact.Captures || it is Fact.Fork || it is Fact.Mates } }
            .maxByOrNull { (p, _) -> p.loss }
            ?.let { (p, _) -> chosen += moment(positions, moves, analyses, p.i, MomentKind.MISSED_CHANCE, p.best, p.loss) }
        // A good move: the player found the only good move.
        open.filter { it.loss <= FOUND_CP && it.gap >= ONLY_MOVE_GAP && !taken(it.i) }
            .maxByOrNull { it.gap }
            ?.let { p -> chosen += moment(positions, moves, analyses, p.i, MomentKind.GOOD_MOVE, null, 0) }
        // Otherwise a good habit from the opening: castling, or developing a knight or bishop.
        if (chosen.none { it.kind == MomentKind.GOOD_MOVE }) {
            plies.filter { it.i < 24 && it.loss <= 30 && !taken(it.i) }
                .firstOrNull { habitOf(positions[it.i], moves[it.i]) != null }
                ?.let { p -> chosen += moment(positions, moves, analyses, p.i, MomentKind.GOOD_HABIT, null, p.loss) }
        }
        // Still room: the next costliest moves.
        open.filter { it.loss >= MISSED_CP && !taken(it.i) }.sortedByDescending { it.loss }.forEach { p ->
            if (chosen.size < 3 && !taken(p.i)) chosen += moment(positions, moves, analyses, p.i, MomentKind.MISSED_CHANCE, p.best, p.loss)
        }

        val errors = open.filter { it.loss >= MISSED_CP }.map { p ->
            chosen.firstOrNull { it.ply == p.i } ?: moment(positions, moves, analyses, p.i, MomentKind.MISSED_CHANCE, p.best, p.loss)
        }
        val notes = moves.indices.map { i -> note(positions, moves, analyses, evals, i) }
        return Review(evals, chosen.take(3).sortedBy { it.ply }, summary(evals, player), errors, plies.size, notes)
    }

    /** Winning chances (0–100) for a centipawn score, the curve Lichess uses. */
    fun winChance(cp: Int): Double = 50 + 50 * (2 / (1 + exp(-0.00368208 * cp)) - 1)

    /** Accuracy of one move from the winning chances it lost (Lichess's formula). */
    fun moveAccuracy(winLoss: Double): Double = (103.1668 * exp(-0.04354 * winLoss) - 3.1669).coerceIn(0.0, 100.0)

    private fun note(positions: List<Position>, moves: List<Move>, analyses: List<List<Candidate>>, evals: List<Int>, i: Int): MoveNote {
        val mover = positions[i].sideToMove
        val sign = if (mover == Side.WHITE) 1 else -1
        val sorted = analyses[i].sortedByDescending { it.score }
        val best = sorted.firstOrNull()?.move
        val bestCp = sorted.firstOrNull()?.let { capped(it.score) } ?: evals[i] * sign
        val afterCp = evals[i + 1] * sign
        val agreed = best == null || best == moves[i]
        val loss = if (agreed) 0 else (bestCp - afterCp).coerceAtLeast(0)
        val winLoss = if (agreed) 0.0 else (winChance(bestCp) - winChance(afterCp)).coerceAtLeast(0.0)
        val quality = when {
            agreed -> MoveQuality.BEST
            winLoss >= 15 -> MoveQuality.BLUNDER
            winLoss >= 10 -> MoveQuality.MISTAKE
            winLoss >= 5 -> MoveQuality.INACCURACY
            loss <= 10 -> MoveQuality.BEST
            else -> MoveQuality.GOOD
        }
        return MoveNote(i, mover, moves[i], best.takeIf { !agreed }, loss, winLoss, quality)
    }

    private fun moment(
        positions: List<Position>,
        moves: List<Move>,
        analyses: List<List<Candidate>>,
        i: Int,
        kind: MomentKind,
        best: Move?,
        loss: Int,
    ): Moment {
        val position = positions[i]
        val played = moves[i]
        val better = best?.takeIf { it != played && kind != MomentKind.GOOD_MOVE && kind != MomentKind.GOOD_HABIT }
        val reply = analyses.getOrNull(i + 1)?.maxByOrNull { it.score }?.move?.takeIf { it in positions[i + 1].legalMoves() }
        val playedFacts = buildList {
            if (kind == MomentKind.GOOD_HABIT) habitOf(position, played)?.let(::add)
            addAll(factsOf(position, played, emptyList()).filter { it is Fact.Check || it is Fact.Captures || it is Fact.Fork })
            analyses.getOrNull(i + 1)?.maxByOrNull { it.score }?.score?.let { s ->
                if (s is UciScore.Mate && s.moves > 0) add(Fact.AllowsMate(s.moves))
            }
            if (reply != null && kind != MomentKind.GOOD_MOVE && kind != MomentKind.GOOD_HABIT) lostPiece(position, played, positions[i + 1], reply)?.let(::add)
        }
        return Moment(
            ply = i,
            kind = kind,
            fen = position.toFen(),
            played = played,
            better = better,
            lossCp = loss.coerceAtMost(Review.CAP),
            betterFacts = better?.let { factsOf(position, it, analyses[i]) }.orEmpty(),
            playedFacts = playedFacts,
            reply = reply,
        )
    }

    /** What [move] does in [position]. Mate facts need the engine lines of [position]. */
    fun factsOf(position: Position, move: Move, lines: List<Candidate>): List<Fact> {
        val after = position.play(move)
        return buildList {
            lines.firstOrNull { it.move == move }?.score?.let { s -> if (s is UciScore.Mate && s.moves > 0) add(Fact.Mates(s.moves)) }
            if (after.isInCheck()) add(Fact.Check)
            position.capturedPiece(move)?.let { piece ->
                val square = if (position.isEnPassant(move)) Squares.of(Squares.file(move.to), Squares.rank(move.from)) else move.to
                add(Fact.Captures(square, piece))
            }
            fork(after, move.to)?.let(::add)
        }
    }

    /**
     * A fork: the piece on [from] attacks two or more enemy pieces that are worth more than it or are undefended
     * (the king counts when it's in check).
     */
    fun fork(position: Position, from: Int): Fact.Fork? {
        val piece = position.pieceAt(from) ?: return null
        val them = piece.side.opposite
        val targets = position.pieces()
            .filter { (sq, p) -> p.side == them && from in position.attackers(sq, piece.side) }
            .filter { (sq, p) ->
                p.type == PieceType.KING || p.type.value > piece.type.value || position.attackers(sq, them).isEmpty()
            }
            .keys.sorted()
        // The forking piece must survive the moment: not simply taken for free.
        val safe = position.attackers(from, them).isEmpty() || position.attackers(from, piece.side).isNotEmpty() ||
            targets.any { position.pieceAt(it)?.type == PieceType.KING }
        return if (targets.size >= 2 && safe) Fact.Fork(from, targets) else null
    }

    /** After [played] and the reply, the piece the player loses, if the reply captures one. */
    private fun lostPiece(before: Position, played: Move, after: Position, reply: Move): Fact.LosesPiece? {
        if (!after.isCapture(reply)) return null
        val piece = after.pieceAt(reply.to) ?: return null
        if (piece.type == PieceType.KING) return null
        // Was the moved piece guarding the lost one before it moved?
        val guardMoved = reply.to != played.to && played.from in before.attackers(reply.to, before.sideToMove)
        return Fact.LosesPiece(reply.to, piece, guardMoved)
    }

    private fun habitOf(position: Position, move: Move): Fact? {
        if (position.isCastling(move)) return Fact.Castles
        val piece = position.pieceAt(move.from) ?: return null
        val home = if (piece.side == Side.WHITE) 0 else 7
        return if ((piece.type == PieceType.KNIGHT || piece.type == PieceType.BISHOP) && Squares.rank(move.from) == home) Fact.Develops(piece) else null
    }

    private fun whiteEval(position: Position, lines: List<Candidate>): Int {
        val sign = if (position.sideToMove == Side.WHITE) 1 else -1
        val best = lines.maxByOrNull { it.score }
        if (best != null) return capped(best.score) * sign
        // No lines: the game is over in this position.
        if (position.legalMoves().isEmpty() && position.isInCheck()) return -Review.CAP * sign
        return 0
    }

    private fun capped(s: UciScore): Int = s.centipawns.coerceIn(-Review.CAP, Review.CAP)

    private fun summary(evals: List<Int>, player: Side): Summary {
        val mine = evals.map { if (player == Side.WHITE) it else -it }
        fun move(ply: Int) = ply / 2 + 1
        val lastLead = mine.indexOfLast { it >= LEAD_CP }.takeIf { it >= 0 }
        // Turned: from this ply on the player stayed clearly worse.
        val turned = mine.indices.firstOrNull { i -> mine.drop(i).all { it <= -LEAD_CP } }?.takeIf { it < mine.size - 1 || mine.last() <= -LEAD_CP }
        return Summary(
            ledUntilMove = lastLead?.takeIf { turned != null && it < turned }?.let(::move),
            turnedAtMove = turned?.let(::move),
            bestEval = mine.maxOrNull() ?: 0,
            worstEval = mine.minOrNull() ?: 0,
        )
    }
}
