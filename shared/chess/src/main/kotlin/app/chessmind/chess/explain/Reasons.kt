package app.chessmind.chess.explain

import app.chessmind.chess.Move
import app.chessmind.chess.PieceType
import app.chessmind.chess.Position
import app.chessmind.chess.San
import app.chessmind.chess.Side
import app.chessmind.chess.Squares
import app.chessmind.chess.bot.Candidate
import app.chessmind.chess.review.GameReviewer
import app.chessmind.chess.uci.UciScore

/** What kind of reason it is, most telling first. */
enum class ReasonKind {
    MATE, ALLOWS_MATE, WINS, LOSES, FORK, ALLOWS, SACRIFICE, PROMOTES, ESCAPES, MISSES, PIN, THREATENS, RECAPTURES, TRADES, PROTECTS,
    CASTLES, PASSED_PAWN, EVADES, CHECK, CLEARS_CASTLING, DEVELOPS, CENTRE, FILE, KING_ACTIVE, OUTPOST, PREVENTS, SUPPORTS,
    KING_COVER, CASTLING_LOST, TEMPO, STRUCTURE, SCOPE,
}

/**
 * One reason a move is good or bad, as a phrase that follows the move: "Nf3 [develops the knight and attacks e5]".
 * [moves] are the moves the phrase names (SAN), the only ones an AI coach may repeat.
 */
data class Reason(val kind: ReasonKind, val text: String, val squares: List<Int> = emptyList(), val moves: Set<String> = emptySet())

/** Who is being spoken to: [player]'s pieces are "your"; everything else is "the". */
data class Voice(val player: Side) {
    fun own(side: Side) = if (side == player) "your" else "the"
}

/**
 * Works out why a move is good or bad (docs/design/TEACHING_PLAN.md §3.1). Every reason comes from the board or from an
 * engine line. When nothing is found the list is empty: callers say so rather than pad.
 */
object Reasons {

    fun name(t: PieceType): String = t.name.lowercase()

    // ---- why a move is good --------------------------------------------------------------------------------------------

    /**
     * What [move] does in [position], most important first.
     *
     * @param line the engine's line starting with [move], when there is one: gains are followed along it.
     * @param previous the move just played by the other side and the position it was played in, to recognise recaptures.
     */
    fun good(
        position: Position,
        move: Move,
        voice: Voice,
        line: Candidate? = null,
        previous: Pair<Position, Move>? = null,
    ): List<Reason> {
        if (move !in position.legalMoves()) return emptyList()
        val me = position.sideToMove
        val them = me.opposite
        val after = position.play(move)
        val piece = position.pieceAt(move.from)!!
        val to = move.to
        val sq = Squares.name(to)
        val out = mutableListOf<Reason>()
        fun add(kind: ReasonKind, text: String, vararg squares: Int) { out += Reason(kind, text, squares.toList()) }
        fun ref(square: Int, p: Position = after) = "${voice.own(p.pieceAt(square)!!.side)} ${name(p.pieceAt(square)!!.type)}"

        if (after.isCheckmate) return listOf(Reason(ReasonKind.MATE, "is checkmate", listOf(to)))
        (line?.score as? UciScore.Mate)?.takeIf { it.moves > 0 }?.let { add(ReasonKind.MATE, "forces mate in ${it.moves}") }

        // Material, followed until it settles.
        val pv = line?.pv?.takeIf { it.firstOrNull() == move } ?: listOf(move)
        val result = Exchange.follow(position, pv, me)
        val captured = position.capturedPiece(move)
        val recapture = captured != null && previous != null && previous.first.isCapture(previous.second) && previous.second.to == to
        val fork = GameReviewer.fork(after, to)
        val hits = fork?.targets?.map { ref(it) }
        val material = material(result, voice, them)
        when {
            recapture -> add(ReasonKind.RECAPTURES, "takes back on $sq", to)
            result.net >= 1 && result.won.isNotEmpty() -> {
                val how = if (captured != null || pv.size < 3) "" else " a few moves later"
                if (hits != null) add(ReasonKind.FORK, "attacks ${join(hits)} at once and wins $material", *fork.targets.toIntArray())
                else add(ReasonKind.WINS, "wins $material$how", to)
            }
            captured != null && result.net <= -1 && line != null -> add(ReasonKind.SACRIFICE, "offers material that pays off later in the line", to)
            captured != null && result.net == 0 && result.lost.isNotEmpty() -> add(ReasonKind.TRADES, trade(result, position, me), to)
        }
        if (hits != null && result.net < 1) add(ReasonKind.FORK, "attacks ${join(hits)} at once", *fork.targets.toIntArray())
        if (pullsKing(after, pv)) {
            val eyes = after.pieces().filter { (s, p) -> p.side == them && p.type.value > piece.type.value && to in after.attackers(s, me) }.keys.sorted()
            if (hits == null && eyes.isNotEmpty()) add(ReasonKind.FORK, "hits ${join(eyes.map { ref(it) })}, and taking it pulls ${voice.own(them)} king into the open", *eyes.toIntArray())
        }
        if (move.promotion != null) add(ReasonKind.PROMOTES, "promotes to a ${name(move.promotion)}", to)

        // Danger: what was hanging, and what still is.
        val inCheck = position.isInCheck()
        val before = Exchange.hanging(position, me)
        val still = Exchange.hanging(after, me)
        if (inCheck) {
            add(ReasonKind.EVADES, if (piece.type == PieceType.KING) "steps out of check" else if (captured != null) "takes the piece giving check" else "blocks the check", to)
        } else {
            if (move.from in before && to !in still && captured == null) add(ReasonKind.ESCAPES, "gets ${voice.own(me)} ${name(piece.type)} out of danger", to)
            before.keys.filter { it != move.from && it !in still }.maxByOrNull { position.pieceAt(it)!!.type.value }
                ?.let { s -> if (after.pieceAt(s)?.side == me) add(ReasonKind.PROTECTS, "protects ${ref(s)} on ${Squares.name(s)}", s) }
        }

        // Threats this move creates.
        val pin = if (piece.type != PieceType.KING) Board.pin(after, to)?.takeIf { Board.pin(position, move.from) != it } else null
        pin?.let { (front, back) -> add(ReasonKind.PIN, "pins ${ref(front)} to ${ref(back).substringAfter(' ').let { n -> "the $n" }}", front, back) }
        if (after.isInCheck()) {
            add(ReasonKind.CHECK, "gives check", after.kingSquare(them))
        } else if (hits == null && Exchange.bestCapture(after, to) == 0) {
            val was = Exchange.hanging(position, them)
            Exchange.hanging(after, them).filter { (s, g) -> g > (was[s] ?: 0) }.maxByOrNull { it.value }
                ?.let { (s, _) -> add(ReasonKind.THREATENS, "threatens ${ref(s)} on ${Squares.name(s)}", s) }
        }

        if (position.isCastling(move)) add(ReasonKind.CASTLES, "gets ${voice.own(me)} king safe and brings the rook toward the centre", to)
        val moveNo = position.fullmoveNumber
        val endgame = GameReviewer.isEndgame(position)
        when (piece.type) {
            PieceType.PAWN -> pawn(position, after, move, me, voice) { k, t, q -> out += Reason(k, t, q.toList()) }
            PieceType.KNIGHT, PieceType.BISHOP -> if (move.from in Board.minorsAtHome(position, me)) {
                val sees = centre(after, to)
                add(ReasonKind.DEVELOPS, "develops ${voice.own(me)} ${name(piece.type)}" + if (sees.isEmpty()) "" else " and covers ${join(sees)}", to)
                if (clearsCastling(position, after, me)) add(ReasonKind.CLEARS_CASTLING, "clears the way to castle", to)
            } else if (piece.type == PieceType.KNIGHT && Board.isOutpost(after, to, me) && !Board.isOutpost(position, move.from, me)) {
                add(ReasonKind.OUTPOST, "lands on $sq, where no pawn can chase it away", to)
            }
            PieceType.ROOK, PieceType.QUEEN -> {
                val state = Board.file(after, Squares.file(to), me)
                val was = Board.file(position, Squares.file(move.from), me)
                val file = Board.fileName(Squares.file(to))
                if (Squares.file(to) != Squares.file(move.from) && state == FileState.OPEN && was != FileState.OPEN) add(ReasonKind.FILE, "takes the open $file", to)
                else if (piece.type == PieceType.ROOK && Squares.file(to) != Squares.file(move.from) && state == FileState.HALF_OPEN) add(ReasonKind.FILE, "puts pressure down the $file", to)
                if (piece.type == PieceType.ROOK && Board.relRank(to, me) == 6 && Board.relRank(move.from, me) != 6) add(ReasonKind.FILE, "reaches the seventh rank, where the pawns are", to)
                val passer = Board.passed(after, me).firstOrNull { Squares.file(it) == Squares.file(to) && Board.relRank(it, me) > Board.relRank(to, me) }
                if (piece.type == PieceType.ROOK && endgame && passer != null && Squares.file(move.from) != Squares.file(to)) add(ReasonKind.PASSED_PAWN, "gets behind the passed pawn on ${Squares.name(passer)}", passer)
            }
            PieceType.KING -> if (endgame && !inCheck && centreDistance(to) < centreDistance(move.from)) {
                add(ReasonKind.KING_ACTIVE, "brings ${voice.own(me)} king into the game", to)
            }
        }
        // Quieter work, only worth saying when nothing above applies.
        if (out.none { it.kind < ReasonKind.CHECK || it.kind == ReasonKind.DEVELOPS || it.kind == ReasonKind.FILE }) {
            val supported = after.pieces().keys.filter { s ->
                val p = after.pieceAt(s)!!
                p.side == me && s != to && p.type != PieceType.KING && to in after.attackers(s, me) && after.isAttacked(s, them) &&
                    move.from !in position.attackers(s, me)
            }.maxByOrNull { after.pieceAt(it)!!.type.value }
            supported?.let { add(ReasonKind.SUPPORTS, "adds a defender to ${ref(it)} on ${Squares.name(it)}", it) }
            if (piece.type != PieceType.PAWN && piece.type != PieceType.KING) {
                val gained = Board.scope(after, to) - Board.scope(position, move.from)
                if (gained >= 3) add(ReasonKind.SCOPE, "gives ${voice.own(me)} ${name(piece.type)} more squares to work with", to)
                val opened = Board.squares(after, me, PieceType.BISHOP) + Board.squares(after, me, PieceType.ROOK)
                opened.firstOrNull { it != to && Board.scope(after, it) - Board.scope(position, it) >= 3 }
                    ?.let { add(ReasonKind.SCOPE, "opens a line for ${ref(it)} on ${Squares.name(it)}", it) }
            }
            if (moveNo > 1 && piece.type == PieceType.KING && !endgame && Board.shield(after, me) > Board.shield(position, me)) add(ReasonKind.KING_COVER, "tucks ${voice.own(me)} king behind its pawns", to)
        }
        return out.distinctBy { it.text }.sortedBy { it.kind }
    }

    private fun pawn(position: Position, after: Position, move: Move, me: Side, voice: Voice, add: (ReasonKind, String, IntArray) -> Unit) {
        val to = move.to
        val them = me.opposite
        val sq = Squares.name(to)
        val file = Squares.file(to)
        val rel = Board.relRank(to, me)
        if (Board.isPassed(after, to) && rel >= 3) {
            add(ReasonKind.PASSED_PAWN, if (Board.isPassed(position, move.from)) "pushes the passed pawn closer to queening" else "creates a passed pawn on the ${Board.fileName(file)}", intArrayOf(to))
        }
        val attacked = after.pieces().keys.filter { s -> after.pieceAt(s)!!.let { it.side == them && it.type == PieceType.PAWN } && to in after.attackers(s, me) }
        if (file in 3..4 && rel == 3) add(ReasonKind.CENTRE, "takes space in the centre", intArrayOf(to))
        else if (attacked.isNotEmpty()) add(ReasonKind.CENTRE, "challenges ${voice.own(them)} pawn on ${Squares.name(attacked.first())}", attacked.toIntArray())
        val minors = Board.squares(position, me, PieceType.BISHOP).filter { Board.scope(after, it) - Board.scope(position, it) >= 2 }
        minors.firstOrNull()?.let { add(ReasonKind.SCOPE, "opens the way for ${voice.own(me)} bishop on ${Squares.name(it)}", intArrayOf(it)) }
        val covered = listOf(Squares.parse("d4"), Squares.parse("e4"), Squares.parse("d5"), Squares.parse("e5"))
            .filter { Board.relRank(it, me) == 3 && to in after.attackers(it, me) }
        if (covered.isNotEmpty() && attacked.isEmpty()) add(ReasonKind.SUPPORTS, "supports the centre from $sq", covered.toIntArray())
        // h3 and a3: a small pawn move that keeps a piece off the square next to it.
        val kept = after.pieces().keys.filter { s -> after.pieceAt(s)!!.let { it.side == them && (it.type == PieceType.BISHOP || it.type == PieceType.KNIGHT) } }
            .firstNotNullOfOrNull { s ->
                (0..63).firstOrNull { t ->
                    to in after.attackers(t, me) && after.pieceAt(t) == null && s in after.attackers(t, them) && move.from !in position.attackers(t, me) && Board.relRank(t, me) == 3
                }?.let { s to it }
            }
        if (attacked.isEmpty() && covered.isEmpty()) kept?.let { (s, t) ->
            add(ReasonKind.PREVENTS, "keeps ${voice.own(them)} ${name(after.pieceAt(s)!!.type)} out of ${Squares.name(t)}", intArrayOf(t))
        }
    }

    // ---- why a move is bad ---------------------------------------------------------------------------------------------

    /**
     * What goes wrong with [played]: material it loses, what it lets the opponent do, what it gives up, and what the
     * better move ([lines] first) had to offer. [replies] are the engine's lines after it.
     */
    fun bad(position: Position, played: Move, lines: List<Candidate>, replies: List<Candidate>, voice: Voice): List<Reason> {
        val me = position.sideToMove
        val them = me.opposite
        val after = position.play(played)
        val piece = position.pieceAt(played.from)!!
        val reply = replies.firstOrNull()?.takeIf { it.move in after.legalMoves() }
        val best = lines.firstOrNull()?.takeIf { it.move != played }
        val out = mutableListOf<Reason>()

        val replySan = reply?.let { San.of(after, it.move) }
        (reply?.score as? UciScore.Mate)?.takeIf { it.moves > 0 && lines.firstOrNull()?.score.let { s -> !(s is UciScore.Mate && s.moves < 0) } }?.let {
            out += Reason(ReasonKind.ALLOWS_MATE, if (it.moves == 1) "allows $replySan, which is mate" else "lets in a forced mate, starting with $replySan", listOf(reply.move.to), setOf(replySan!!))
        }
        val bestNet = best?.let { Exchange.follow(position, it.pv.ifEmpty { listOf(it.move) }, me).net } ?: 0
        if (reply != null) {
            val line = listOf(played) + reply.pv.ifEmpty { listOf(reply.move) }
            val result = Exchange.follow(position, line, me, patience = 3)
            val lost = result.lostNet.maxByOrNull { it.piece.type.value }
            if (result.net < 0 && result.net < bestNet && lost != null) {
                // Name the square as the player sees it now, before the line runs.
                val now = lost.square.takeIf { after.pieceAt(it) == lost.piece }
                val guard = now != null && now != played.to && played.from in position.attackers(now, me) && played.to !in after.attackers(now, me)
                val text = "loses " + losses(result, voice, me, now) + (if (lost.ply <= 1) " to $replySan" else " after $replySan") +
                    if (guard) ", because the ${name(piece.type)} was guarding it" else ""
                out += Reason(ReasonKind.LOSES, text, listOfNotNull(now), setOf(replySan!!))
            }
            // The opponent's best answer and what it does for them.
            val gives = good(after, reply.move, voice, reply, position to played).firstOrNull { it.kind !in DULL }
            if (gives != null && out.none { it.kind == ReasonKind.ALLOWS_MATE } && !(gives.kind == ReasonKind.WINS && out.isNotEmpty())) {
                out += Reason(ReasonKind.ALLOWS, "allows $replySan, which ${gives.text}", gives.squares, setOf(replySan!!))
            }
        }
        if (best != null && bestNet >= 1) {
            good(position, best.move, voice, best).firstOrNull { it.kind == ReasonKind.WINS || it.kind == ReasonKind.FORK || it.kind == ReasonKind.MATE }?.let {
                val san = San.of(position, best.move)
                out += Reason(ReasonKind.MISSES, "misses $san, which ${it.text}", it.squares, setOf(san))
            }
        }
        out += habits(position, after, played, voice)
        return out.distinctBy { it.text }.sortedBy { it.kind }
    }

    /** Concessions anyone can see on the board: castling given up, the king's cover opened, time lost. */
    private fun habits(position: Position, after: Position, move: Move, voice: Voice): List<Reason> = buildList {
        val me = position.sideToMove
        val piece = position.pieceAt(move.from)!!
        fun rights(p: Position) = p.toFen().split(' ')[2].count { it != '-' && it.isUpperCase() == (me == Side.WHITE) }
        if (piece.type == PieceType.KING && !position.isCastling(move) && rights(position) > 0) {
            add(Reason(ReasonKind.CASTLING_LOST, "gives up the right to castle", listOf(move.to)))
        }
        val king = position.kingSquare(me)
        if (piece.type == PieceType.PAWN && !Board.kingInCentre(position, me) && Board.has(position, me.opposite, PieceType.QUEEN) &&
            Board.shield(after, me) < Board.shield(position, me)
        ) {
            add(Reason(ReasonKind.KING_COVER, "loosens the pawns in front of ${voice.own(me)} king", listOf(king)))
        }
        val home = Board.minorsAtHome(position, me)
        if (position.fullmoveNumber <= 12 && home.size >= 2 && move.from !in home && piece.type != PieceType.PAWN && piece.type != PieceType.KING && !position.isCapture(move)) {
            val out = if (piece.type == PieceType.QUEEN) "brings the queen out" else "moves the ${name(piece.type)} again"
            add(Reason(ReasonKind.TEMPO, "$out while ${if (home.size == 2) "two" else if (home.size == 3) "three" else "four"} pieces are still at home", home))
        }
        val isolated = Board.isolated(after, me).size - Board.isolated(position, me).size
        if (isolated > 0 && !Board.isPassed(after, move.to)) add(Reason(ReasonKind.STRUCTURE, "leaves a pawn with no neighbours to defend it", Board.isolated(after, me)))
    }

    // ---- words ---------------------------------------------------------------------------------------------------------

    /** Reasons too thin to hang a mistake on ("allows Kh1, which steps out of check"). */
    private val DULL = setOf(
        ReasonKind.EVADES, ReasonKind.CHECK, ReasonKind.SCOPE, ReasonKind.RECAPTURES, ReasonKind.TRADES, ReasonKind.SUPPORTS, ReasonKind.DEVELOPS,
        ReasonKind.PROTECTS, ReasonKind.CLEARS_CASTLING, ReasonKind.KING_COVER, ReasonKind.CASTLES, ReasonKind.ESCAPES, ReasonKind.PREVENTS,
    )

    /** "the knight on c6", "a rook for a bishop". */
    private fun material(r: LineResult, voice: Voice, them: Side): String {
        val won = r.wonNet.maxByOrNull { it.piece.type.value } ?: return "material"
        val paid = r.lostNet.maxByOrNull { it.piece.type.value }?.piece?.type
        val type = won.piece.type
        val it = "${voice.own(them)} ${name(type)} on ${Squares.name(won.square)}"
        return if (paid == null || (paid == PieceType.PAWN && type != PieceType.PAWN)) it else if (paid.value > type.value) "material" else "a ${name(type)} for a ${name(paid)}"
    }

    private fun losses(r: LineResult, voice: Voice, me: Side, now: Int?): String {
        val lost = r.lostNet.maxBy { it.piece.type.value }.piece.type
        val got = r.wonNet.maxByOrNull { it.piece.type.value }?.piece?.type
        val it = "${voice.own(me)} ${name(lost)}" + (now?.let { s -> " on ${Squares.name(s)}" } ?: "")
        return if (got == null || (got == PieceType.PAWN && lost != PieceType.PAWN)) it else if (got.value > lost.value) "material" else "$it for a ${name(got)}"
    }

    private fun trade(r: LineResult, position: Position, me: Side): String {
        val won = r.won.first().piece.type
        val lost = r.lost.first().piece.type
        val what = if (won == lost) "trades ${name(won)}s" else "trades the ${name(lost)} for the ${name(won)}"
        return what + if (Board.material(position, me) >= 2) ", which suits the side that is ahead" else ""
    }

    /** The line goes on with the king taking the piece and leaving its back rank, with queens still on. */
    private fun pullsKing(after: Position, pv: List<Move>): Boolean {
        val take = pv.getOrNull(1)?.takeIf { it in after.legalMoves() } ?: return false
        val them = after.sideToMove
        return take.to == pv[0].to && after.pieceAt(take.from)?.type == PieceType.KING &&
            Board.relRank(take.to, them) >= 1 && Board.has(after, them.opposite, PieceType.QUEEN)
    }

    private fun centre(p: Position, from: Int): List<String> {
        val side = p.pieceAt(from)!!.side
        return listOf("d4", "e4", "d5", "e5").filter { from in p.attackers(Squares.parse(it), side) }
    }

    private fun clearsCastling(before: Position, after: Position, me: Side): Boolean {
        val r = if (me == Side.WHITE) 0 else 7
        val rights = after.toFen().split(' ')[2]
        fun empty(p: Position, vararg files: Int) = files.all { p.pieceAt(Squares.of(it, r)) == null }
        val k = if (me == Side.WHITE) 'K' else 'k'
        val q = if (me == Side.WHITE) 'Q' else 'q'
        return (k in rights && empty(after, 5, 6) && !empty(before, 5, 6)) || (q in rights && empty(after, 1, 2, 3) && !empty(before, 1, 2, 3))
    }

    private fun centreDistance(sq: Int): Int = listOf("d4", "e4", "d5", "e5").minOf { Board.distance(sq, Squares.parse(it)) }

    fun join(items: List<String>): String = when (items.size) {
        0 -> ""
        1 -> items[0]
        else -> items.dropLast(1).joinToString(", ") + " and " + items.last()
    }
}
