package app.chessmind.chess.review

import app.chessmind.chess.Move
import app.chessmind.chess.Piece
import app.chessmind.chess.PieceType
import app.chessmind.chess.Position
import app.chessmind.chess.Side
import app.chessmind.chess.Squares
import app.chessmind.chess.bot.Candidate
import app.chessmind.chess.explain.Board
import app.chessmind.chess.explain.Exchange
import app.chessmind.chess.explain.ReasonKind
import app.chessmind.chess.explain.Reasons
import app.chessmind.chess.explain.Voice
import app.chessmind.chess.opening.OpeningInfo
import app.chessmind.chess.opening.Openings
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
    /** The opening the game followed and how long it stayed in book. */
    val opening: OpeningInfo = OpeningInfo(null, 0),
    /** The moves worth stopping at, both sides, in game order, ranked by how much they mattered. */
    val keyMoments: List<KeyMoment> = emptyList(),
) {
    /** 0–100 for [side]'s moves (Lichess-style, from winning chances), or null if it made none. */
    fun accuracy(side: Side): Int? = accuracyOf(notes.filter { it.mover == side })

    /** Accuracy of [side]'s moves in [phase], or null if it made none there. */
    fun accuracy(side: Side, phase: Phase): Int? = accuracyOf(notes.filter { it.mover == side && it.phase == phase })

    /** How many of [side]'s moves got each rating. */
    fun counts(side: Side): Map<MoveQuality, Int> = notes.filter { it.mover == side }.groupingBy { it.quality }.eachCount()

    /** The move that swung the game most (either side), if any move swung it by a mistake or more. */
    val biggestSwing: MoveNote? get() = notes.filter { it.quality.isError }.maxByOrNull { it.winLoss }?.takeIf { it.winLoss >= 10 }

    /** The key moment at [ply], if that move is one. */
    fun keyAt(ply: Int): KeyMoment? = keyMoments.firstOrNull { it.ply == ply }

    private fun accuracyOf(list: List<MoveNote>): Int? =
        if (list.isEmpty()) null else list.map { GameReviewer.moveAccuracy(it.winLoss) }.average().roundToInt()

    companion object {
        const val CAP = 1000
    }
}

/**
 * How good a move was, from the drop in winning chances (Lichess thresholds: 5 / 10 / 15 points) and the engine's
 * other lines. Ordered from best to worst; everything from [INACCURACY] on is an error.
 *
 * There is no "Brilliant" yet: it needs a sacrifice test calibrated on real games, and a label handed out loosely
 * would teach the wrong thing (GAME_ANALYSIS_PLAN.md §Classification).
 */
enum class MoveQuality(val label: String) {
    /** Still in the opening table, and not a mistake. */
    BOOK("Book"),
    /** The best move, when every other move the engine looked at was clearly worse (an only move that wasn't obvious). */
    GREAT("Great"),
    BEST("Best"),
    /** Not the engine's first choice, but within 2 points of winning chances. */
    EXCELLENT("Excellent"),
    GOOD("Good"),
    INACCURACY("Inaccuracy"),
    MISTAKE("Mistake"),
    /** A winning position let go: the best move kept a clear win, the move played didn't. */
    MISSED_WIN("Missed win"),
    /**
     * The engine's best line was a draw (scored exactly 0.00: perpetual check, repetition, a fortress), every other line
     * it looked at lost, and the move played lost. A merely level position isn't a "draw" to miss.
     */
    MISSED_DRAW("Missed draw"),
    BLUNDER("Blunder"),
    ;

    val isError: Boolean get() = this >= INACCURACY
}

/** What else a move did, each with board or engine evidence. */
enum class MoveTag(val label: String) {
    /** Every other line the engine looked at lost at least 20 points of winning chances. */
    ONLY_MOVE("Only move"),
    /** An only move found from a worse position. */
    STRONG_DEFENCE("Strong defensive move"),
    /** The engine's move was forcing (check, capture, fork or mate) and the move played was a mistake or worse. */
    MISSED_TACTIC("Missed tactical opportunity"),
    /** The opponent had just made a mistake and this move made them pay. */
    PUNISHED("Punished the mistake"),
    /** The opponent had just made a mistake and this move let them off. */
    LET_OFF("Let the opponent off"),
}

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
    val tags: Set<MoveTag> = emptySet(),
    val phase: Phase = Phase.MIDDLEGAME,
    /** The engine's lines in the position before the move, best first (each with its continuation when it was kept). */
    val lines: List<Candidate> = emptyList(),
    /** The engine's lines after the move: the opponent's strongest reply first. */
    val replies: List<Candidate> = emptyList(),
) {
    /** The opponent's strongest reply to the move played. */
    val reply: Move? get() = replies.firstOrNull()?.move
}

/** How much a moment mattered. Few moves are [CRITICAL]: a quiet game has quiet moments. */
enum class Importance(val label: String) { CRITICAL("Critical"), HIGH("High"), MODERATE("Moderate"), INFO("Note") }

enum class KeyReason(val label: String) {
    TURNING_POINT("Turning point"),
    BLUNDER("Blunder"),
    MISSED_WIN("Missed win"),
    MISSED_DRAW("Missed draw"),
    MISTAKE("Mistake"),
    GREAT_MOVE("Great move"),
    PUNISHED("Punished a mistake"),
    LEFT_BOOK("Out of the opening book"),
    ENDGAME("The endgame begins"),
}

/** A move worth stopping at in Key Moments mode (spec §C). */
data class KeyMoment(val ply: Int, val importance: Importance, val reason: KeyReason)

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
    /** A tactic worth looking for: a check, a fork, a mate, or a capture that wins something. An even trade isn't one. */
    val isForcing: Boolean get() = this is Check || this is Fork || this is Mates || (this is Captures && wins)

    data object Check : Fact

    /** The move captures [piece] on [square]. [wins]: more comes off for the other side once the exchange is over. */
    data class Captures(val square: Int, val piece: Piece, val wins: Boolean) : Fact

    /** The piece that moved to [from] attacks all of [targets] at once. */
    data class Fork(val from: Int, val targets: List<Int>) : Fact

    /** The side that played the move can mate in [moves]. */
    data class Mates(val moves: Int) : Fact

    /** The opponent can mate in [moves] after this move. */
    data class AllowsMate(val moves: Int) : Fact

    /** After the opponent's reply the player loses [piece] on [square]. [guardMoved]: the moved piece was guarding it. */
    data class LosesPiece(val square: Int, val piece: Piece, val guardMoved: Boolean) : Fact

    /** The opponent's reply [by] hits [targets] at once and comes out ahead: the tactic this move walked into. */
    data class AllowsFork(val by: Move, val targets: List<Int>) : Fact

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
    /** Little but kings, pawns and a few pieces are left. */
    fun isEndgame(position: Position): Boolean =
        position.pieces().values.filter { it.type != PieceType.KING && it.type != PieceType.PAWN }.sumOf { it.type.value } <= 14

    /** The opening lasts while the knights and bishops are still coming out: at least 5 moves each, at most 15. */
    fun phase(position: Position, ply: Int): Phase = when {
        isEndgame(position) -> Phase.ENDGAME
        ply < 10 -> Phase.OPENING
        ply < 30 && Side.entries.sumOf { Board.minorsAtHome(position, it).size } >= 3 -> Phase.OPENING
        else -> Phase.MIDDLEGAME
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
            .filter { (_, facts) -> facts.any { it.isForcing } }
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
        val opening = Openings.of(positions)
        val notes = ArrayList<MoveNote>(moves.size)
        moves.indices.forEach { i -> notes += note(positions, moves, analyses, evals, i, opening.bookPlies, notes.lastOrNull()) }
        val keys = keyMoments(notes, opening, moves.size)
        return Review(evals, chosen.take(3).sortedBy { it.ply }, summary(evals, player), errors, plies.size, notes, opening, keys)
    }

    /** Winning chances (0–100) for a centipawn score, the curve Lichess uses. */
    fun winChance(cp: Int): Double = 50 + 50 * (2 / (1 + exp(-0.00368208 * cp)) - 1)

    /** Accuracy of one move from the winning chances it lost (Lichess's formula). */
    fun moveAccuracy(winLoss: Double): Double = (103.1668 * exp(-0.04354 * winLoss) - 3.1669).coerceIn(0.0, 100.0)

    /** Winning chances lost before this counts as an inaccuracy, a mistake, a blunder (Lichess). */
    const val INACCURACY_WL = 5.0
    const val MISTAKE_WL = 10.0
    const val BLUNDER_WL = 15.0
    /** Every other line must lose this much winning chance for the best move to be an only move ("Great"). */
    const val ONLY_MOVE_WL = 20.0
    /** Within this many points of the best move is "Excellent". */
    const val EXCELLENT_WL = 2.0
    /** A position the mover was winning (for "Missed win"). */
    const val WINNING_CP = 250

    private fun note(
        positions: List<Position>,
        moves: List<Move>,
        analyses: List<List<Candidate>>,
        evals: List<Int>,
        i: Int,
        bookPlies: Int,
        previous: MoveNote?,
    ): MoveNote {
        val position = positions[i]
        val played = moves[i]
        val mover = position.sideToMove
        val sign = if (mover == Side.WHITE) 1 else -1
        val sorted = analyses[i].sortedByDescending { it.score }
        val best = sorted.firstOrNull()?.move
        val bestCp = sorted.firstOrNull()?.let { capped(it.score) } ?: evals[i] * sign
        // When the engine scored the move played in the same search, use that score: same depth, less noise.
        val afterCp = sorted.firstOrNull { it.move == played }?.let { capped(it.score) } ?: evals[i + 1] * sign
        val agreed = best == null || best == played
        val loss = if (agreed) 0 else (bestCp - afterCp).coerceAtLeast(0)
        val winLoss = if (agreed) 0.0 else (winChance(bestCp) - winChance(afterCp)).coerceAtLeast(0.0)
        val second = sorted.getOrNull(1)?.let { capped(it.score) }
        val onlyMove = agreed && second != null && position.legalMoves().size >= 3 &&
            winChance(bestCp) - winChance(second) >= ONLY_MOVE_WL && abs(bestCp) < DECIDED_CP
        // Taking back a piece that was just taken is usually the only move, and also obvious: not "Great".
        val recapture = i > 0 && positions[i - 1].isCapture(moves[i - 1]) && moves[i - 1].to == played.to
        val quality = when {
            i + 1 <= bookPlies && winLoss < MISTAKE_WL -> MoveQuality.BOOK
            winLoss >= MISTAKE_WL && bestCp >= WINNING_CP && afterCp < 100 -> MoveQuality.MISSED_WIN
            winLoss >= MISTAKE_WL && bestCp == 0 && second != null && second <= -200 && afterCp <= -200 -> MoveQuality.MISSED_DRAW
            winLoss >= BLUNDER_WL -> MoveQuality.BLUNDER
            winLoss >= MISTAKE_WL -> MoveQuality.MISTAKE
            winLoss >= INACCURACY_WL -> MoveQuality.INACCURACY
            onlyMove && !recapture && bestCp > -300 -> MoveQuality.GREAT
            agreed || loss <= 10 -> MoveQuality.BEST
            winLoss < EXCELLENT_WL -> MoveQuality.EXCELLENT
            else -> MoveQuality.GOOD
        }
        val tags = buildSet {
            if (onlyMove && !recapture) add(MoveTag.ONLY_MOVE)
            if (quality == MoveQuality.GREAT && bestCp <= -50) add(MoveTag.STRONG_DEFENCE)
            if (quality >= MoveQuality.MISTAKE && best != null && !agreed) {
                val facts = factsOf(position, best, analyses[i])
                if (facts.any { it.isForcing }) add(MoveTag.MISSED_TACTIC)
            }
            if (previous != null && previous.quality >= MoveQuality.MISTAKE && previous.quality != MoveQuality.BOOK) {
                if (quality <= MoveQuality.EXCELLENT) add(MoveTag.PUNISHED)
                if (quality >= MoveQuality.MISTAKE) add(MoveTag.LET_OFF)
            }
        }
        return MoveNote(
            ply = i,
            mover = mover,
            played = played,
            best = best.takeIf { !agreed },
            lossCp = loss,
            winLoss = winLoss,
            quality = quality,
            tags = tags,
            phase = phase(position, i),
            lines = sorted,
            replies = analyses.getOrNull(i + 1).orEmpty().sortedByDescending { it.score },
        )
    }

    /** Most moments a game shows besides notes: about one in six moves, never fewer than four. */
    fun keyLimit(moves: Int): Int = maxOf(4, moves / 6)

    /**
     * The key moments (spec §C): errors and great moves by both sides, ranked by how much they changed the game, plus
     * a note where the opening ended and where the endgame began. A move in a game that was already decided is never
     * more than moderate, and a quiet game gets few moments rather than invented ones.
     */
    fun keyMoments(notes: List<MoveNote>, opening: OpeningInfo, moves: Int): List<KeyMoment> {
        val swing = notes.filter { it.quality.isError }.maxByOrNull { it.winLoss }?.takeIf { it.winLoss >= BLUNDER_WL }
        val ranked = notes.mapNotNull { n ->
            val before = n.lines.firstOrNull()?.let { capped(it.score) } ?: 0
            val decided = abs(before) >= DECIDED_CP
            fun level(i: Importance) = if (decided && i < Importance.MODERATE) Importance.MODERATE else i
            when {
                n == swing -> KeyMoment(n.ply, Importance.CRITICAL, KeyReason.TURNING_POINT)
                n.quality == MoveQuality.MISSED_WIN -> KeyMoment(n.ply, level(Importance.CRITICAL), KeyReason.MISSED_WIN)
                n.quality == MoveQuality.MISSED_DRAW -> KeyMoment(n.ply, level(Importance.CRITICAL), KeyReason.MISSED_DRAW)
                n.quality == MoveQuality.BLUNDER -> KeyMoment(n.ply, level(Importance.CRITICAL), KeyReason.BLUNDER)
                n.quality == MoveQuality.MISTAKE -> KeyMoment(n.ply, level(Importance.HIGH), KeyReason.MISTAKE)
                n.quality == MoveQuality.GREAT -> KeyMoment(n.ply, level(Importance.HIGH), KeyReason.GREAT_MOVE)
                MoveTag.PUNISHED in n.tags -> KeyMoment(n.ply, Importance.MODERATE, KeyReason.PUNISHED)
                else -> null
            }
        }
        val weight = notes.associate { it.ply to it.winLoss }
        val kept = ranked.sortedWith(compareBy<KeyMoment> { it.importance }.thenByDescending { weight[it.ply] ?: 0.0 })
            .take(keyLimit(moves))
        val info = buildList {
            if (opening.bookPlies in 1 until moves) add(KeyMoment(opening.bookPlies, Importance.INFO, KeyReason.LEFT_BOOK))
            notes.firstOrNull { it.phase == Phase.ENDGAME }?.takeIf { it.ply > 0 }?.let { add(KeyMoment(it.ply, Importance.INFO, KeyReason.ENDGAME)) }
        }.filter { i -> kept.none { it.ply == i.ply } }
        return (kept + info).sortedBy { it.ply }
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
            if (reply != null && kind != MomentKind.GOOD_MOVE && kind != MomentKind.GOOD_HABIT) {
                val line = analyses[i + 1].maxBy { it.score }
                lostPiece(position, played, positions[i + 1], line)?.let(::add)
                Reasons.good(positions[i + 1], reply, Voice(position.sideToMove), line).firstOrNull { it.kind == ReasonKind.FORK }
                    ?.takeIf { line.score.centipawns > 0 }?.let { add(Fact.AllowsFork(reply, it.squares)) }
            }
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
                val pv = lines.firstOrNull { it.move == move }?.pv.orEmpty().ifEmpty { listOf(move) }
                add(Fact.Captures(square, piece, wins = Exchange.follow(position, pv, position.sideToMove).net >= 1))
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

    /** The piece the player loses for good after [played], if the reply's line comes out ahead (not an even trade). */
    private fun lostPiece(before: Position, played: Move, after: Position, reply: Candidate): Fact.LosesPiece? {
        val me = before.sideToMove
        val result = Exchange.follow(before, listOf(played) + reply.pv.ifEmpty { listOf(reply.move) }, me)
        if (result.net >= 0) return null
        val lost = result.lostNet.maxByOrNull { it.piece.type.value } ?: return null
        // The square has to mean something on the board the player is looking at.
        if (after.pieceAt(lost.square) != lost.piece) return null
        // Was the moved piece guarding the lost one before it moved?
        val guardMoved = lost.square != played.to && played.from in before.attackers(lost.square, me)
        return Fact.LosesPiece(lost.square, lost.piece, guardMoved)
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
