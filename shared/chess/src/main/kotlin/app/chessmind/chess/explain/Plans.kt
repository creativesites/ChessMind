package app.chessmind.chess.explain

import app.chessmind.chess.Move
import app.chessmind.chess.PieceType
import app.chessmind.chess.Position
import app.chessmind.chess.San
import app.chessmind.chess.Side
import app.chessmind.chess.Squares
import app.chessmind.chess.bot.Candidate
import app.chessmind.chess.review.GameReviewer

enum class PlanKind {
    CONVERT, HOLD, PUSH_PASSER, STOP_PASSER, ACTIVATE_KING, FINISH_DEVELOPMENT, OPEN_CENTRE, ATTACK_KING, WEAK_PAWN, OPEN_FILE, BREAK, IMPROVE_PIECE,
}

/**
 * A plan for the next few moves. [question] makes the player look for it first; [text] says it outright; [squares] are
 * what to look at; [first] is the engine move that starts it (SAN), for when the player asks to be shown.
 */
data class Plan(val kind: PlanKind, val question: String, val text: String, val squares: List<Int>, val first: String, val move: Move)

enum class Ending(val label: String) {
    PAWN("a king and pawn ending"), ROOK("a rook ending"), QUEEN("a queen ending"), MINOR("a minor-piece ending"), MIXED("an ending")
}

/**
 * Plans from things on the board a player can recognise. A plan is offered only when the engine's own best lines carry
 * it out (docs/design/TEACHING_PLAN.md §3.3): recognising a feature is not enough.
 */
object Plans {
    /** Lines this close to the best one count as the engine's own. */
    private const val CLOSE_CP = 40
    /** How many of the player's own moves into a line a plan may start. */
    private const val OWN_MOVES = 4

    /** What the player sees: the position, the engine's move in it, and the position after. */
    private data class Step(val before: Position, val move: Move, val after: Position)

    /** Plans for the side to move that [lines] support, most useful first. */
    fun of(position: Position, lines: List<Candidate>): List<Plan> {
        val best = lines.maxByOrNull { it.score } ?: return emptyList()
        if (best.move !in position.legalMoves()) return emptyList()
        val me = position.sideToMove
        val them = me.opposite
        val steps = lines.filter { best.score.centipawns - it.score.centipawns <= CLOSE_CP }.sortedByDescending { it.score }.flatMap { own(position, it) }
        val cp = best.score.centipawns
        val material = Board.material(position, me)
        val endgame = GameReviewer.isEndgame(position)
        val out = mutableListOf<Plan>()
        fun name(sq: Int) = "${Reasons.name(position.pieceAt(sq)!!.type)} on ${Squares.name(sq)}"
        fun plan(kind: PlanKind, question: String, text: String, squares: List<Int>, by: (Step) -> Boolean) {
            val step = steps.firstOrNull(by) ?: return
            out += Plan(kind, question, text, squares, San.of(step.before, step.move), step.move)
        }

        if (material >= 2 && cp >= 200) {
            plan(
                PlanKind.CONVERT, "You’re ahead in material. What kind of trades help you: pieces or pawns?",
                "You’re ahead in material, so make the game simpler: trade pieces, not pawns, and don’t rush. Every piece that comes off makes your extra material count for more.", emptyList(),
            ) { true }
        } else if (material <= -2 && cp <= -200) {
            plan(
                PlanKind.HOLD, "You’re behind in material. Do you want pieces to come off, or stay on?",
                "You’re behind in material, so keep the game complicated: avoid trading pieces, keep yours active, and set a small problem with every move.", emptyList(),
            ) { true }
        }

        Board.passed(position, me).filter { Board.relRank(it, me) >= 3 }.maxByOrNull { Board.relRank(it, me) }?.let { p ->
            plan(
                PlanKind.PUSH_PASSER, "One of your pawns has no enemy pawn left to stop it. Which one, and what would help it forward?",
                "Your pawn on ${Squares.name(p)} is passed: no enemy pawn can stop it. Put your pieces behind it and push it when the next square is safe.", listOf(p),
            ) { s -> s.move.from == p || Squares.of(Squares.file(p), Squares.rank(p) + if (me == Side.WHITE) 1 else -1).let { ahead -> s.move.to in s.after.attackers(ahead, me) && s.move.from !in s.before.attackers(ahead, me) } }
        }
        Board.passed(position, them).filter { Board.relRank(it, them) >= 4 }.maxByOrNull { Board.relRank(it, them) }?.let { p ->
            val ahead = Squares.of(Squares.file(p), Squares.rank(p) + if (them == Side.WHITE) 1 else -1)
            plan(
                PlanKind.STOP_PASSER, "Your opponent has a pawn that can run. Which one, and where would you stop it?",
                "The pawn on ${Squares.name(p)} is passed, so it comes first: put a piece in front of it on ${Squares.name(ahead)}, or attack it, before it moves again.", listOf(p, ahead),
            ) { s -> s.move.to == ahead || s.move.to == p || s.after.pieceAt(p) != null && s.move.to in s.after.attackers(p, me) }
        }
        val king = position.kingSquare(me)
        if (endgame && !position.isInCheck()) {
            fun centre(sq: Int) = listOf("d4", "e4", "d5", "e5").minOf { Board.distance(sq, Squares.parse(it)) }
            if (centre(king) >= 2) plan(
                PlanKind.ACTIVATE_KING, "Few pieces are left. Which of yours is doing nothing yet, but no longer has to hide?",
                "With few pieces left the king is a strong piece. Bring it toward the centre, where it helps your pawns and attacks theirs.", listOf(king),
            ) { s -> s.move.from == s.before.kingSquare(me) && centre(s.move.to) < centre(s.move.from) }
        }
        val home = Board.minorsAtHome(position, me)
        val uncastled = Board.kingInCentre(position, me) && Board.has(position, them, PieceType.QUEEN) && !endgame
        if (home.isNotEmpty() && !endgame) {
            plan(
                PlanKind.FINISH_DEVELOPMENT, "Which of your pieces haven’t joined the game yet?",
                "Finish getting your pieces out: the ${Reasons.join(home.map(::name))} ${if (home.size == 1) "is" else "are"} still at home." + if (uncastled) " Then castle." else "", home,
            ) { s -> s.move.from in home || s.before.isCastling(s.move) }
        } else if (uncastled) {
            plan(PlanKind.FINISH_DEVELOPMENT, "Is your king where you want it to be when the centre opens?", "Castle soon: your king is still in the centre, where files can open.", listOf(king)) { it.before.isCastling(it.move) }
        }
        val target = position.kingSquare(them)
        if (!endgame && Board.kingInCentre(position, them) && position.fullmoveNumber >= 8) {
            plan(
                PlanKind.OPEN_CENTRE, "Where is your opponent’s king, and what would make it uncomfortable there?",
                "Your opponent’s king is still in the centre. Open lines there before it castles: pawn breaks and trades in the middle work for you.", listOf(target),
            ) { s -> Squares.file(s.move.to) in 2..5 && (s.before.isCapture(s.move) || s.before.pieceAt(s.move.from)?.type == PieceType.PAWN) || s.after.isInCheck() }
        } else if (!endgame && Board.shield(position, them) <= 1 && Board.has(position, me, PieceType.QUEEN)) {
            plan(
                PlanKind.ATTACK_KING, "Look at the pawns around your opponent’s king. What do you notice?",
                "Your opponent’s king has little cover. Bring your queen and one more piece toward it, and look at every check.", listOf(target),
            ) { s -> s.after.isInCheck() || Board.distance(s.move.to, s.after.kingSquare(them)) <= 2 && s.before.pieceAt(s.move.from)?.type != PieceType.KING }
        }
        Board.isolated(position, them).filter { Board.file(position, Squares.file(it), me) == FileState.HALF_OPEN && !Board.isPassed(position, it) }.forEach { p ->
            plan(
                PlanKind.WEAK_PAWN, "One of your opponent’s pawns can’t be defended by another pawn. Which one?",
                "The pawn on ${Squares.name(p)} has no pawns beside it, so only pieces can defend it. Aim your rooks and pieces at it and tie your opponent down.", listOf(p),
            ) { s -> s.move.to == p || s.after.pieceAt(p) != null && s.move.to in s.after.attackers(p, me) && s.move.from !in s.before.attackers(p, me) }
        }
        val rooks = Board.squares(position, me, PieceType.ROOK)
        if (rooks.isNotEmpty()) (0..7).filter { f -> Board.file(position, f, me) == FileState.OPEN && rooks.none { Squares.file(it) == f } }.forEach { f ->
            plan(
                PlanKind.OPEN_FILE, "One file has no pawns on it. Which of your pieces belongs there?",
                "The ${Board.fileName(f)} is open. Put a rook on it: open files are how rooks get into the other side’s position.", (0..7).map { Squares.of(f, it) }.filter { position.pieceAt(it) != null },
            ) { s -> Squares.file(s.move.to) == f && s.before.pieceAt(s.move.from)?.type == PieceType.ROOK }
        }
        steps.firstOrNull { s -> s.before.pieceAt(s.move.from)?.type == PieceType.PAWN && !s.before.isCapture(s.move) && challenged(s, me) != null }?.let { s ->
            val c = challenged(s, me)!!
            plan(
                PlanKind.BREAK, "Your pieces need room. Which pawn move would challenge the pawn on ${Squares.name(c)}?",
                "The move to prepare is ${San.of(s.before, s.move)}. It challenges the pawn on ${Squares.name(c)} and opens the position for your pieces.", listOf(s.move.to, c),
            ) { it === s }
        }
        if (!endgame && home.isEmpty()) {
            val idle = (Board.squares(position, me, PieceType.KNIGHT) + Board.squares(position, me, PieceType.BISHOP)).minByOrNull { Board.scope(position, it) }
            if (idle != null && Board.scope(position, idle) <= 3) plan(
                PlanKind.IMPROVE_PIECE, "Which of your pieces is doing the least?",
                "Your ${name(idle)} has little to do. Before starting anything, find it a square where it takes part.", listOf(idle),
            ) { it.move.from == idle }
        }
        return out.distinctBy { it.kind }
    }

    /** What kind of ending it is; null while there is still a middlegame on the board. */
    fun ending(position: Position): Ending? {
        if (!GameReviewer.isEndgame(position)) return null
        val types = position.pieces().values.map { it.type }.filter { it != PieceType.KING && it != PieceType.PAWN }.toSet()
        return when {
            types.isEmpty() -> Ending.PAWN
            types == setOf(PieceType.ROOK) -> Ending.ROOK
            types == setOf(PieceType.QUEEN) -> Ending.QUEEN
            types.all { it == PieceType.KNIGHT || it == PieceType.BISHOP } -> Ending.MINOR
            else -> Ending.MIXED
        }
    }

    /** The one technique worth remembering in each kind of ending. */
    fun technique(e: Ending): String = when (e) {
        Ending.PAWN -> "King first: walk it in front of your pawn, and try to face the other king with one square between you, so it has to step aside."
        Ending.ROOK -> "Rooks belong behind passed pawns, yours or theirs, and an active rook is worth more than a pawn."
        Ending.QUEEN -> "Look for checks before every move, and keep your own king covered: one careless move allows endless checks."
        Ending.MINOR -> "Put your pawns where your opponent’s piece can’t attack them, and bring your king up early."
        Ending.MIXED -> "Bring the king toward the centre, keep your pieces active and look for a pawn that can become passed."
    }

    private fun challenged(s: Step, me: Side): Int? = s.after.pieces().keys.firstOrNull {
        val p = s.after.pieceAt(it)!!
        p.type == PieceType.PAWN && p.side != me && Squares.file(it) in 2..5 && s.move.to in s.after.attackers(it, me)
    }

    private fun own(position: Position, c: Candidate): List<Step> {
        val steps = mutableListOf<Step>()
        var p = position
        for ((i, m) in c.pv.ifEmpty { listOf(c.move) }.withIndex()) {
            if (steps.size >= OWN_MOVES || m !in p.legalMoves()) break
            val after = p.play(m)
            if (i % 2 == 0) steps += Step(p, m, after)
            p = after
        }
        return steps
    }
}
