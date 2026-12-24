package app.chessmind.feature.match

import app.chessmind.ai.ExplainRequest
import app.chessmind.chess.Move
import app.chessmind.chess.Position
import app.chessmind.chess.San
import app.chessmind.chess.Squares
import app.chessmind.chess.coach.Hold
import app.chessmind.chess.coach.HoldReason
import app.chessmind.model.CoachLevel

/**
 * Turns what the engine and the board established into plain facts for the AI coach. The model words these; it is
 * never asked to find anything out for itself. Only chess content goes out: no names or account data.
 */
object AiFacts {

    /** Why a held move is a mistake (Show me / Direct / "That cost you"). */
    fun held(position: Position, hold: Hold, level: CoachLevel, playedAnyway: Move? = null): ExplainRequest {
        val me = CoachCopy.sideName(position.sideToMove)
        val opp = CoachCopy.sideName(position.sideToMove.opposite)
        val san = San.of(position, hold.move)
        val after = position.play(hold.move)
        val reply = hold.reason.reply?.let { San.of(after, it) }
        val better = hold.better?.let { San.of(position, it) }
        val facts = buildList {
            when (val r = hold.reason) {
                is HoldReason.LosesPiece -> {
                    val sq = Squares.name(r.victim)
                    add(
                        if (reply != null) "After $san, $opp's best reply is $reply and $me loses the ${CoachCopy.name(r.piece)} on $sq."
                        else "After $san, $me's ${CoachCopy.name(r.piece)} on $sq can be lost.",
                    )
                    add("$sq is attacked by $opp's ${pieces(after, r.attackers)}.")
                    add(if (r.defenders.isEmpty()) "Nothing of $me's defends $sq." else "$sq is defended only by $me's ${pieces(after, r.defenders)}.")
                }
                is HoldReason.AllowsMate -> add(
                    if (reply != null) "After $san, $opp plays $reply and can force checkmate in ${r.mateIn}."
                    else "After $san, $opp can force checkmate.",
                )
                is HoldReason.Worse -> add(
                    if (reply != null) "After $san, $opp's best reply is $reply, and the engine rates $san as a clear mistake."
                    else "The engine rates $san as a clear mistake.",
                )
            }
            better?.let { add("A stronger move is $it.") }
            if (playedAnyway != null) add("The player played $san anyway, and $opp answered ${San.of(after, playedAnyway)}.")
        }
        return ExplainRequest(
            fen = position.toFen(),
            playerSide = me,
            level = level.label,
            question = "Explain why $san is a mistake and how to spot this kind of problem before moving.",
            facts = facts,
            moves = setOfNotNull(san, reply, better, playedAnyway?.let { San.of(after, it) }),
        )
    }

    /** The engine's move behind a revealed hint. */
    fun hint(position: Position, move: Move, level: CoachLevel): ExplainRequest {
        val me = CoachCopy.sideName(position.sideToMove)
        val san = San.of(position, move)
        val piece = position.pieceAt(move.from)
        val after = position.play(move)
        val facts = buildList {
            add("The engine's best move here is $san.")
            piece?.let { add("It moves the ${CoachCopy.name(it)} from ${Squares.name(move.from)} to ${Squares.name(move.to)}.") }
            position.capturedPiece(move)?.let { add("It captures the ${CoachCopy.name(it)}.") }
            if (after.isCheckmate) add("It is checkmate.") else if (after.isInCheck()) add("It gives check.")
            if (move.promotion != null) add("It promotes the pawn.")
        }
        return ExplainRequest(
            position.toFen(), me, level.label,
            "Explain what $san does, in words the player can reuse to find moves like it.", facts, setOf(san),
        )
    }

    /** The candidates compared in Think it through. */
    fun checked(position: Position, rows: List<CandidateRow>, threat: String?, level: CoachLevel): ExplainRequest {
        val me = CoachCopy.sideName(position.sideToMove)
        val facts = buildList {
            add(threat ?: "The opponent had no direct threat.")
            rows.forEach { add("Candidate ${it.san}: ${if (it.ok) "holds up against the best reply" else it.verdict.replace("…", "")}.") }
        }
        val replies = rows.flatMap { r -> Regex("""…(\S+)""").findAll(r.verdict).map { it.groupValues[1] }.toList() }
        return ExplainRequest(
            position.toFen(), me, level.label,
            "Explain what separates the candidate that holds up from the one that doesn't.",
            facts, (rows.map { it.san } + replies).toSet(),
        )
    }

    private fun pieces(position: Position, squares: List<Int>): String =
        squares.joinToString(", ") { sq -> position.pieceAt(sq)?.let { "${CoachCopy.name(it)} on ${Squares.name(sq)}" } ?: Squares.name(sq) }
}

/** A remark on a move, for "Explain more": the plain facts it was built from, and the moves the answer may name. */
internal fun remarkFacts(judged: JudgedMove, remark: Remark, level: CoachLevel): ExplainRequest {
    val before = judged.before
    val mover = CoachCopy.sideName(before.sideToMove)
    val san = San.of(before, judged.move)
    val best = San.of(before, judged.best)
    val after = before.play(judged.move)
    val reply = judged.reply?.takeIf { it in after.legalMoves() }?.let { San.of(after, it) }
    val facts = buildList {
        add("$mover played $san.")
        add(remark.text.replace(Regex("""\*\*|\[/?[cg]]"""), "").replace("…", ""))
        if (judged.best != judged.move) add("The engine preferred $best.")
        reply?.let { add("The strongest reply to $san is $it.") }
    }
    return ExplainRequest(
        fen = before.toFen(),
        playerSide = mover,
        level = level.label,
        question = "Explain what matters about $san, in words the player can reuse.",
        facts = facts,
        moves = setOfNotNull(san, best, reply),
    )
}
