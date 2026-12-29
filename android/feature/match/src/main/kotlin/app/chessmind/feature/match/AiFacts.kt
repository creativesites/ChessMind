package app.chessmind.feature.match

import app.chessmind.ai.ExplainRequest
import app.chessmind.chess.Move
import app.chessmind.chess.Position
import app.chessmind.chess.San
import app.chessmind.chess.Squares
import app.chessmind.chess.coach.Hold
import app.chessmind.chess.coach.HoldReason
import app.chessmind.chess.explain.GameStory
import app.chessmind.chess.explain.Reason
import app.chessmind.model.CoachLevel

/**
 * Turns what the engine and the board established into plain facts for the AI coach. The model words these; it is
 * never asked to find anything out for itself. Only chess content goes out: no names or account data.
 */
object AiFacts {

    /** Why a held move is a mistake (Show me / Direct / "That cost you"). */
    fun held(position: Position, hold: Hold, level: CoachLevel, playedAnyway: Move? = null, story: GameStory? = null): ExplainRequest {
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
            hold.why.forEach { add("$san ${it.text}.") }
            better?.let { add("A stronger move is $it.") }
            story?.recall?.let { add("Earlier in the game: $it") }
            if (playedAnyway != null) add("The player played $san anyway, and $opp answered ${San.of(after, playedAnyway)}.")
        }
        return ExplainRequest(
            fen = position.toFen(),
            playerSide = me,
            level = level.label,
            question = "Explain why $san is a mistake and how to spot this kind of problem before moving.",
            facts = facts,
            moves = setOfNotNull(san, reply, better, playedAnyway?.let { San.of(after, it) }) + hold.why.flatMap { it.moves },
        )
    }

    /** The engine's move behind a revealed hint. */
    fun hint(position: Position, move: Move, level: CoachLevel, why: List<Reason> = emptyList()): ExplainRequest {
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
            why.forEach { add("$san ${it.text}.") }
        }
        return ExplainRequest(
            position.toFen(), me, level.label,
            "Explain what $san does, in words the player can reuse to find moves like it.", facts, setOf(san) + why.flatMap { it.moves },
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
