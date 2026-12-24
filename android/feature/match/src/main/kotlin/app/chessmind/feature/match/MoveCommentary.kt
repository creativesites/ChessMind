package app.chessmind.feature.match

import app.chessmind.board.BoardArrow
import app.chessmind.board.MarkKind
import app.chessmind.board.SquareMark
import app.chessmind.chess.Move
import app.chessmind.chess.Piece
import app.chessmind.chess.PieceType
import app.chessmind.chess.Position
import app.chessmind.chess.San
import app.chessmind.chess.Side
import app.chessmind.chess.Squares
import app.chessmind.chess.coach.Threats
import app.chessmind.chess.review.GameReviewer
import app.chessmind.chess.review.MoveQuality
import app.chessmind.chess.uci.UciScore
import app.chessmind.designsystem.CoachMood
import app.chessmind.model.CoachLevel

/** A move as the engine saw it, with scores for the side that made it. */
data class JudgedMove(
    /** The position the move was played in. */
    val before: Position,
    val move: Move,
    /** The engine's best move in [before] and its score. */
    val best: Move,
    val bestScore: UciScore,
    /** The score of the move actually played. */
    val score: UciScore,
    /** The score of the engine's second choice, when it gave one. */
    val secondScore: UciScore? = null,
    /** The strongest reply to the move played, when the engine gave one. */
    val reply: Move? = null,
    /** Still in the opening table after this move; [opening] is the name newly reached by it. */
    val book: Boolean = false,
    val opening: String? = null,
    /** Half-moves played, including this one. */
    val ply: Int = 0,
    /** The other side's previous move was a mistake or worse. */
    val opponentErred: Boolean = false,
    /** The move takes back a piece that was just taken: obvious, however forced it is. */
    val retakes: Boolean = false,
    /** The squares the mover's earlier moves landed on. */
    val landed: Set<Int> = emptySet(),
)

/** Something worth saying about one move. [text] is the calm wording; [key] and [vars] let a personality say it its way. */
data class Remark(
    val key: String,
    /** 3 critical, 2 notable, 1 teaching. */
    val priority: Int,
    val mood: CoachMood,
    val quality: MoveQuality,
    val text: String,
    val vars: Map<String, String> = emptyMap(),
    val overlay: CoachOverlay = CoachOverlay(),
)

/**
 * Decides whether a move deserves a word, and which. Most moves don't: the coach stays quiet unless the board or the
 * engine show something particular. Every claim comes from those two; nothing here is guessed.
 */
object MoveCommentary {

    fun quality(m: JudgedMove): MoveQuality {
        val bestCp = m.bestScore.capped()
        val cp = m.score.capped()
        val agreed = m.move == m.best
        val lost = if (agreed) 0.0 else (GameReviewer.winChance(bestCp) - GameReviewer.winChance(cp)).coerceAtLeast(0.0)
        val second = m.secondScore?.capped()
        val onlyMove = agreed && second != null && m.before.legalMoves().size >= 3 &&
            GameReviewer.winChance(bestCp) - GameReviewer.winChance(second) >= GameReviewer.ONLY_MOVE_WL && kotlin.math.abs(bestCp) < 700
        val missedMate = !agreed && m.bestScore.isMating() && !m.score.isMating()
        return when {
            m.book && lost < GameReviewer.MISTAKE_WL -> MoveQuality.BOOK
            missedMate && lost >= 3 -> MoveQuality.MISSED_WIN
            lost >= GameReviewer.MISTAKE_WL && m.opponentErred && bestCp >= GameReviewer.WINNING_CP && cp >= 0 -> MoveQuality.MISSED_WIN
            lost >= GameReviewer.BLUNDER_WL -> MoveQuality.BLUNDER
            lost >= GameReviewer.MISTAKE_WL -> MoveQuality.MISTAKE
            lost >= GameReviewer.INACCURACY_WL -> MoveQuality.INACCURACY
            onlyMove && !m.retakes && bestCp > -300 -> MoveQuality.GREAT
            agreed -> MoveQuality.BEST
            lost < GameReviewer.EXCELLENT_WL -> MoveQuality.EXCELLENT
            else -> MoveQuality.GOOD
        }
    }

    /** What to say about the player's own move, or null to stay quiet. */
    fun yours(m: JudgedMove, level: CoachLevel, opponent: String): Remark? {
        val quality = quality(m)
        val before = m.before
        val after = before.play(m.move)
        val me = before.sideToMove
        val san = San.of(before, m.move)
        val piece = before.pieceAt(m.move.from) ?: return null
        val base = mapOf("san" to san, "them" to opponent)
        fun remark(key: String, priority: Int, mood: CoachMood, text: String, vars: Map<String, String> = emptyMap(), overlay: CoachOverlay = CoachOverlay()) =
            Remark(key, priority, mood, quality, text, base + vars, overlay)

        if (after.legalMoves().isEmpty() && after.isInCheck()) {
            return remark("mate", 3, CoachMood.HAPPY, "**$san** is checkmate. Every escape square is covered. Beautifully finished.")
        }
        val fork = forkTargets(after, m.move.to)
        val pin = pinFrom(after, m.move.to)
        val wasHanging = hanging(before, me)
        val nowHanging = hanging(after, me)
        val theirHanging = hanging(after, me.opposite)
        val theirBefore = hanging(before, me.opposite)
        val safe = nowHanging.none { it.square == m.move.to }
        val newThreats = theirHanging.filter { t -> theirBefore.none { it.square == t.square } }

        when (quality) {
            MoveQuality.GREAT -> return remark("great", 3, CoachMood.HAPPY, "**$san!** That was the only move that keeps your position. You found it.")
            MoveQuality.MISSED_WIN, MoveQuality.MISSED_DRAW -> {
                val mate = m.bestScore.isMating()
                return remark(
                    if (mate) "missMate" else "miss", 2, CoachMood.CONCERNED,
                    if (mate) "There was a **forced mate** here. Look for every check." else "That’s playable, but $opponent had just slipped. There was a way to [g]punish it[/g].",
                    overlay = bestArrow(m, level),
                )
            }
            MoveQuality.INACCURACY, MoveQuality.MISTAKE, MoveQuality.BLUNDER -> {
                val priority = if (quality == MoveQuality.INACCURACY) 2 else 3
                val mood = if (quality == MoveQuality.INACCURACY) CoachMood.THINKING else CoachMood.CONCERNED
                val lost = nowHanging.firstOrNull()
                val replySan = m.reply?.takeIf { it in after.legalMoves() }?.let { San.of(after, it) }
                if (m.score.isMated()) {
                    return remark("letsMate", priority, mood, "**$san** lets $opponent force mate. Always count their checks first.")
                }
                if (lost != null && wasHanging.none { it.square == lost.square }) {
                    val attackers = after.attackers(lost.square, me.opposite)
                    val defenders = after.attackers(lost.square, me)
                    val name = lost.piece.name()
                    val square = Squares.name(lost.square)
                    return remark(
                        "hangs", priority, mood,
                        "**$san** leaves your $name on $square [c]loose[/c]: ${count(attackers.size, "attacker")}, ${count(defenders.size, "defender")}.",
                        mapOf("piece" to name, "square" to square, "attackers" to "${attackers.size}", "defenders" to "${defenders.size}"),
                        CoachOverlay(listOf(SquareMark(lost.square, MarkKind.Threat)), threatArrows(attackers, lost.square)),
                    )
                }
                if (lost != null) {
                    val name = lost.piece.name()
                    val square = Squares.name(lost.square)
                    return remark(
                        "stillHangs", priority, mood, "Your $name on $square [c]still needs help[/c]. **$san** looks elsewhere.",
                        mapOf("piece" to name, "square" to square),
                        CoachOverlay(arrows = threatArrows(after.attackers(lost.square, me.opposite), lost.square)),
                    )
                }
                if (piece.type == PieceType.QUEEN && m.ply <= 14) {
                    return remark("queenBad", priority, mood, "The queen out this early becomes a target. Knights and bishops first.")
                }
                if (replySan != null) {
                    val slip = if (quality == MoveQuality.INACCURACY) "A small slip." else "Look for their reply before you move."
                    return remark(
                        "allows", priority, mood, "**$san** allows **…$replySan**, a strong answer. $slip",
                        mapOf("reply" to replySan),
                        CoachOverlay(arrows = listOf(BoardArrow(m.reply.from, m.reply.to, MarkKind.Threat))),
                    )
                }
                val bestSan = San.of(before, m.best)
                return remark("drifts", priority, mood, "**$san** gives away some of your position. **$bestSan** kept more.", mapOf("best" to bestSan), bestArrow(m, level))
            }
            else -> Unit
        }

        val name = piece.name()
        val captured = before.capturedPiece(m.move)
        return when {
            before.isCastling(m.move) -> remark("castle", 1, CoachMood.HAPPY, "Castled. Your king is tucked away and your rook joins the game. [g]Two jobs, one move[/g].")
            fork.size >= 2 && safe -> {
                val targets = join(fork.take(2).mapNotNull { after.pieceAt(it)?.name() })
                remark(
                    "fork", 2, CoachMood.HAPPY, "A [g]fork[/g]: your $name hits the $targets at once.", mapOf("piece" to name, "targets" to targets),
                    CoachOverlay(arrows = fork.map { BoardArrow(m.move.to, it, MarkKind.Support) }),
                )
            }
            captured != null && captured.type.value - (if (safe) 0 else piece.type.value) >= 2 -> {
                val what = captured.name()
                val line = if (captured.type.value >= 5) "Nice. You won the $what." else "Nice. That $what was there for the taking."
                remark("won", 2, CoachMood.HAPPY, "$line Now keep your pieces protected.", mapOf("captured" to what))
            }
            pin != null && safe -> {
                val pinned = after.pieceAt(pin.pinned)?.name() ?: return null
                val behind = after.pieceAt(pin.behind)?.name() ?: return null
                remark(
                    "pin", 2, CoachMood.HAPPY, "That [g]pins[/g] their $pinned to the $behind. It can’t move without a price.",
                    mapOf("piece" to pinned, "behind" to behind), CoachOverlay(arrows = listOf(BoardArrow(m.move.to, pin.behind, MarkKind.Support))),
                )
            }
            newThreats.isNotEmpty() && safe -> {
                val target = newThreats.first()
                val what = target.piece.name()
                val square = Squares.name(target.square)
                remark(
                    "threat", 1, CoachMood.HAPPY, "Good pressure: your $name now [g]threatens the $what[/g] on $square.",
                    mapOf("piece" to name, "target" to what, "square" to square),
                    CoachOverlay(arrows = listOf(BoardArrow(m.move.to, target.square, MarkKind.Support))),
                )
            }
            quality == MoveQuality.BOOK && m.opening != null ->
                remark("book", 1, CoachMood.HAPPY, "This is the **${m.opening}**. Fight for the centre, develop, then castle.", mapOf("name" to m.opening))
            piece.type == PieceType.PAWN && m.ply <= 6 && m.move.to in CENTRE ->
                remark("centre", 1, CoachMood.HAPPY, "**$san** claims the [g]centre[/g] and opens lines for your pieces.")
            (piece.type == PieceType.KNIGHT || piece.type == PieceType.BISHOP) && m.ply <= 20 && onBackRank(m.move.from, me) -> {
                val left = homeMinors(after, me)
                if (left > 0) {
                    remark(
                        "develop", 1, CoachMood.HAPPY, "Good development. Your $name is in play; ${count(left, "minor piece")} still at home.",
                        mapOf("piece" to name, "left" to count(left, "minor piece")),
                    )
                } else {
                    remark("developDone", 1, CoachMood.HAPPY, "All your knights and bishops are out. Time to connect the rooks.")
                }
            }
            piece.type == PieceType.QUEEN && m.ply <= 10 && captured == null && homeMinors(after, me) >= 3 ->
                remark("earlyQueen", 1, CoachMood.THINKING, "Early queen moves can cost time: every attack on her develops their pieces.")
            m.ply <= 16 && captured == null && piece.type != PieceType.PAWN && piece.type != PieceType.KING && m.move.from in m.landed && homeMinors(after, me) > 0 ->
                remark("movedTwice", 1, CoachMood.THINKING, "The $name has moved twice while others wait at home. Could a new piece join instead?", mapOf("piece" to name))
            else -> null
        }
    }

    /** What to point out about the opponent's move, without giving the answer away; null to stay quiet. */
    fun theirs(m: JudgedMove, level: CoachLevel, opponent: String): Remark? {
        val quality = quality(m)
        val before = m.before
        val after = before.play(m.move)
        val them = before.sideToMove
        val you = them.opposite
        val san = San.of(before, m.move)
        val piece = before.pieceAt(m.move.from) ?: return null
        val base = mapOf("san" to san, "them" to opponent)
        fun remark(key: String, priority: Int, mood: CoachMood, text: String, vars: Map<String, String> = emptyMap(), overlay: CoachOverlay = CoachOverlay()) =
            Remark(key, priority, mood, quality, text, base + vars, overlay)

        if (after.legalMoves().isEmpty() && after.isInCheck()) {
            return remark("themMated", 3, CoachMood.CONCERNED, "**$san** is checkmate. Let’s see where your king ran out of squares, then go again.")
        }
        val fork = forkTargets(after, m.move.to)
        val pin = pinFrom(after, m.move.to)
        val safe = hanging(after, them).none { it.square == m.move.to }
        // What they left loose, and what of yours they now threaten.
        val theirLoose = hanging(after, them)
        val mine = hanging(after, you)
        val mineBefore = hanging(before, you)
        val threatened = mine.firstOrNull { h -> mineBefore.none { it.square == h.square } }
        val square = Squares.name(m.move.to)

        return when {
            quality == MoveQuality.MISTAKE || quality == MoveQuality.BLUNDER || quality == MoveQuality.MISSED_WIN -> {
                val loose = theirLoose.firstOrNull()
                if (level == CoachLevel.DIRECT && loose != null) {
                    val name = loose.piece.name()
                    remark(
                        "themSlipDirect", 3, CoachMood.THINKING, "$opponent slipped. Their $name on ${Squares.name(loose.square)} is [g]there to be won[/g].",
                        mapOf("piece" to name, "square" to Squares.name(loose.square)), CoachOverlay(marks = listOf(SquareMark(loose.square, MarkKind.Support))),
                    )
                } else {
                    val word = if (quality == MoveQuality.BLUNDER) "blunder" else "mistake"
                    remark("themSlip", 3, CoachMood.THINKING, "$opponent just made a $word. [g]Look closely[/g]: what did that move stop defending?", mapOf("cls" to word))
                }
            }
            fork.size >= 2 && safe -> {
                val name = piece.name()
                val targets = join(fork.take(2).mapNotNull { after.pieceAt(it)?.name() })
                remark(
                    "themFork", 3, CoachMood.CONCERNED, "[c]Fork.[/c] The $name on $square attacks your $targets together.",
                    mapOf("piece" to name, "square" to square, "targets" to targets),
                    CoachOverlay(arrows = fork.map { BoardArrow(m.move.to, it, MarkKind.Threat) }),
                )
            }
            threatened != null -> {
                val name = threatened.piece.name()
                val at = Squares.name(threatened.square)
                if (level == CoachLevel.SUBTLE) {
                    remark("themThreatSubtle", 2, CoachMood.THINKING, "Look around before you reply. Something changed.", mapOf("piece" to name, "square" to at))
                } else {
                    remark(
                        "themThreat", 2, CoachMood.CONCERNED, "Careful: $opponent’s **$san** [c]threatens your $name[/c] on $at.",
                        mapOf("piece" to name, "square" to at),
                        CoachOverlay(listOf(SquareMark(threatened.square, MarkKind.Threat)), threatArrows(after.attackers(threatened.square, them), threatened.square)),
                    )
                }
            }
            after.isInCheck() -> remark("themCheck", 1, CoachMood.THINKING, "Check. You can move the king, block, or capture. Compare all three.")
            quality == MoveQuality.GREAT -> remark("themBrilliant", 2, CoachMood.THINKING, "$opponent found **$san**, the only good move. Respect it, then find your answer.")
            pin != null -> {
                val pinned = after.pieceAt(pin.pinned)?.name() ?: return null
                val behind = after.pieceAt(pin.behind)?.name() ?: return null
                remark(
                    "themPin", 2, CoachMood.THINKING, "Your $pinned is [c]pinned[/c] to your $behind. You could break the pin or protect it.",
                    mapOf("piece" to pinned, "behind" to behind), CoachOverlay(arrows = listOf(BoardArrow(m.move.to, pin.behind, MarkKind.Threat))),
                )
            }
            quality == MoveQuality.BOOK && m.opening != null ->
                remark("themBook", 1, CoachMood.CALM, "$opponent chooses the **${m.opening}**.", mapOf("name" to m.opening))
            else -> null
        }
    }

    // ---- Board facts --------------------------------------------------------------------------------------------------

    data class Loose(val square: Int, val piece: Piece, val gain: Int)

    /** The most material the side to move can win on [square] by trading there, smallest attacker first. */
    private fun exchange(position: Position, square: Int): Int {
        val victim = position.pieceAt(square) ?: return 0
        val move = position.legalMoves()
            .filter { it.to == square && position.isCapture(it) }
            .minByOrNull { m -> position.pieceAt(m.from)!!.let { if (it.type == PieceType.KING) 100 else it.type.value } }
            ?: return 0
        return (victim.type.value - exchange(position.play(move), square)).coerceAtLeast(0)
    }

    /** [side]'s pieces that the other side could win material from, biggest first. */
    fun hanging(position: Position, side: Side): List<Loose> {
        // The question is what the other side could take, so it has to be their turn.
        val theirTurn = if (position.sideToMove == side) Threats.nullMove(position) ?: return emptyList() else position
        return theirTurn.pieces()
            .filter { (_, p) -> p.side == side && p.type != PieceType.KING }
            .map { (sq, p) -> Loose(sq, p, exchange(theirTurn, sq)) }
            .filter { it.gain >= 1 }
            .sortedByDescending { it.gain }
    }

    /** The enemy pieces that the piece on [from] attacks and would be worth taking. */
    private fun forkTargets(after: Position, from: Int): List<Int> {
        val attacker = after.pieceAt(from) ?: return emptyList()
        return after.pieces()
            .filter { (sq, p) -> p.side != attacker.side && from in after.attackers(sq, attacker.side) }
            .filter { (sq, p) ->
                p.type == PieceType.KING ||
                    (p.type != PieceType.PAWN && (p.type.value > attacker.type.value || after.attackers(sq, p.side).isEmpty()))
            }
            .keys.sorted()
    }

    private data class Pin(val pinned: Int, val behind: Int)

    /** A pin made by the sliding piece on [from]: an enemy piece that can't leave the line without exposing a bigger one. */
    private fun pinFrom(after: Position, from: Int): Pin? {
        val slider = after.pieceAt(from) ?: return null
        val directions = when (slider.type) {
            PieceType.BISHOP -> DIAGONAL
            PieceType.ROOK -> STRAIGHT
            PieceType.QUEEN -> DIAGONAL + STRAIGHT
            else -> return null
        }
        for ((df, dr) in directions) {
            var file = Squares.file(from) + df
            var rank = Squares.rank(from) + dr
            var front: Pair<Int, Piece>? = null
            while (file in 0..7 && rank in 0..7) {
                val square = Squares.of(file, rank)
                val piece = after.pieceAt(square)
                if (piece != null) {
                    if (piece.side == slider.side) break
                    val first = front
                    if (first == null) {
                        if (piece.type == PieceType.KING) break
                        front = square to piece
                    } else {
                        if (first.second.type != PieceType.PAWN && (piece.type == PieceType.KING || piece.type.value > first.second.type.value + 1)) {
                            return Pin(first.first, square)
                        }
                        break
                    }
                }
                file += df
                rank += dr
            }
        }
        return null
    }

    private fun homeMinors(position: Position, side: Side): Int {
        val rank = if (side == Side.WHITE) 0 else 7
        return listOf(1 to PieceType.KNIGHT, 6 to PieceType.KNIGHT, 2 to PieceType.BISHOP, 5 to PieceType.BISHOP)
            .count { (file, type) -> position.pieceAt(Squares.of(file, rank))?.let { it.side == side && it.type == type } == true }
    }

    private fun onBackRank(square: Int, side: Side) = Squares.rank(square) == if (side == Side.WHITE) 0 else 7

    // ---- Words --------------------------------------------------------------------------------------------------------

    private fun bestArrow(m: JudgedMove, level: CoachLevel) =
        if (level == CoachLevel.DIRECT) CoachOverlay(arrows = listOf(BoardArrow(m.best.from, m.best.to, MarkKind.Support))) else CoachOverlay()

    private fun threatArrows(attackers: List<Int>, square: Int) = attackers.map { BoardArrow(it, square, MarkKind.Threat) }

    private fun Piece.name() = type.name.lowercase()

    private fun count(n: Int, noun: String) = "$n $noun${if (n == 1) "" else "s"}"

    private fun join(items: List<String>) = if (items.size < 2) items.joinToString("") else items.dropLast(1).joinToString(", ") + " and " + items.last()

    private fun UciScore.capped() = centipawns.coerceIn(-1000, 1000)
    private fun UciScore.isMating() = this is UciScore.Mate && moves > 0
    private fun UciScore.isMated() = this is UciScore.Mate && moves < 0

    private val CENTRE = setOf(Squares.parse("d4"), Squares.parse("e4"), Squares.parse("d5"), Squares.parse("e5"))
    private val DIAGONAL = listOf(1 to 1, 1 to -1, -1 to 1, -1 to -1)
    private val STRAIGHT = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)
}
