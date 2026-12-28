package app.chessmind.feature.match

import app.chessmind.board.BoardArrow
import app.chessmind.board.BoardCallout
import app.chessmind.board.MarkKind
import app.chessmind.board.SquareMark
import app.chessmind.chess.Move
import app.chessmind.chess.Piece
import app.chessmind.chess.PieceType
import app.chessmind.chess.Position
import app.chessmind.chess.San
import app.chessmind.chess.Side
import app.chessmind.chess.Squares
import app.chessmind.chess.coach.Hold
import app.chessmind.chess.coach.HoldReason
import app.chessmind.chess.coach.Threats
import app.chessmind.model.CoachLevel

/**
 * The coach's words for Think Before You Move (prototype copy, docs/design/01-product-ux-architecture.md §6.2–6.3).
 * Every claim is built from board facts or the engine's line; nothing here calculates chess.
 *
 * Panel text uses a small markup the screen renders: `**bold**`, `[c]coral[/c]` (threats), `[g]emerald[/g]` (support).
 */
object CoachCopy {

    // ---- Held move (G2/G3) --------------------------------------------------------------------------------------------

    fun heldPanel(position: Position, hold: Hold, level: CoachLevel, shown: Boolean): CoachPanel {
        val me = position.sideToMove
        val opp = sideName(me.opposite)
        val san = San.of(position, hold.move)
        val after = position.play(hold.move)
        val replySan = hold.reason.reply?.let { "…" + San.of(after, it) }
        val better = hold.better?.let { San.of(position, it) }
        val stronger = better?.let { " Stronger is **$it**." }.orEmpty()
        val text = when (level) {
            CoachLevel.SUBTLE -> when (val r = hold.reason) {
                is HoldReason.LosesPiece -> "Take another look at **${Squares.name(r.victim)}** before you let go."
                else -> "Take another look before you let go. What can $opp do next?"
            }
            CoachLevel.GUIDED -> if (!shown) {
                when (val r = hold.reason) {
                    is HoldReason.LosesPiece -> "Before you let go: how many [c]$opp pieces attack ${Squares.name(r.victim)}[/c], " +
                        "and how many of yours [g]defend it[/g]?"
                    is HoldReason.AllowsMate -> "Before you let go: what checks does $opp have after this?"
                    is HoldReason.Worse -> "Before you let go: what is $opp’s best answer to this?"
                }
            } else {
                when (val r = hold.reason) {
                    is HoldReason.LosesPiece -> {
                        val fate = if (r.reply?.to == r.victim) "would be lost" else "is short of defenders there"
                        "[c]${count(r.attackers.size, "attacker")}[/c] (${pieceList(after, r.attackers)}) and " +
                            "[g]${count(r.defenders.size, "defender")}[/g]. Your ${name(r.piece)} $fate."
                    }
                    is HoldReason.AllowsMate -> replySan?.let { "After **$it**, $opp has mate in ${r.mateIn}." }
                        ?: "$opp gets a forced mate after this."
                    is HoldReason.Worse -> why(san, hold) ?: ((replySan?.let { "**$it** is a strong answer. " }.orEmpty()) +
                        "This move gives away about ${pawns(hold.lossCp)}.")
                }
            }
            CoachLevel.DIRECT -> when (val r = hold.reason) {
                is HoldReason.LosesPiece -> {
                    val verb = if (r.attackers.size == 1) "attacks" else "attack"
                    val defence = when (r.defenders.size) {
                        0 -> "nothing defends it"
                        1 -> "only one of your pieces defends it"
                        else -> "only ${r.defenders.size} of your pieces defend it"
                    }
                    "**$san** loses your ${name(r.piece)}: [c]${pieceList(after, r.attackers)}[/c] $verb " +
                        "${Squares.name(r.victim)}, and $defence.$stronger"
                }
                is HoldReason.AllowsMate -> (replySan?.let { "**$san** lets $opp mate: after **$it** it’s mate in ${r.mateIn}." }
                    ?: "**$san** lets $opp force mate.") + stronger
                is HoldReason.Worse -> (
                    why(san, hold) ?: ((replySan?.let { "**$san** runs into **$it**" } ?: "**$san**") + ", which costs you about ${pawns(hold.lossCp)}.")
                    ) + stronger
            }
        }
        val actions = buildList {
            add(CoachButton(CoachAct.RECONSIDER, "Reconsider", primary = true))
            if (level == CoachLevel.GUIDED && !shown) add(CoachButton(CoachAct.SHOW_ME, "Show me"))
            add(CoachButton(CoachAct.PLAY_ANYWAY, "Play anyway", quiet = true))
        }
        return CoachPanel(kicker = "Held move", text = text, actions = actions)
    }

    /** The main reason a held move is bad, from the board and the engine's line; null when none was found. */
    private fun why(san: String, hold: Hold): String? = hold.why.firstOrNull()?.let { "**$san** ${it.text}." }

    /** "Show me": who attacks and who defends, drawn on the board (prototype `.beam` + `.lab`). */
    fun heldOverlay(position: Position, hold: Hold): CoachOverlay {
        val after = position.play(hold.move)
        return when (val r = hold.reason) {
            is HoldReason.LosesPiece -> CoachOverlay(
                marks = r.attackers.map { SquareMark(it, MarkKind.Threat) } + r.defenders.map { SquareMark(it, MarkKind.Support) },
                arrows = r.attackers.map { BoardArrow(it, r.victim, MarkKind.Threat) } +
                    r.defenders.map { BoardArrow(it, r.victim, MarkKind.Support) },
                callout = BoardCallout(
                    r.victim,
                    listOf(
                        "${r.attackers.size} attack" to MarkKind.Threat,
                        "${r.defenders.size} ${if (r.defenders.size == 1) "defends" else "defend"}" to MarkKind.Support,
                    ),
                ),
            )
            else -> r.reply?.takeIf { it in after.legalMoves() }?.let {
                CoachOverlay(marks = listOf(SquareMark(it.to, MarkKind.Threat)), arrows = listOf(BoardArrow(it.from, it.to, MarkKind.Threat)))
            } ?: CoachOverlay()
        }
    }

    /** After "Reconsider": a nudge toward a better plan, never the move itself. */
    fun goodCall(position: Position, hold: Hold, plyCount: Int, recall: String? = null): CoachPanel {
        val text = if (hold.reason is HoldReason.AllowsMate) {
            "Look for a move that keeps your king safe. Check every check first."
        } else {
            val home = if (plyCount < 30) undevelopedMinors(position, position.sideToMove) else emptyList()
            when (home.size) {
                0 -> "Look for a move that keeps every piece protected."
                1 -> "Your ${home[0]} is still at home. Could it join the game?"
                else -> "Your ${naturalJoin(home)} are still at home. Which one wants to join the game?"
            }
        }
        return CoachPanel(kicker = "Good call", text = listOfNotNull(text, recall).joinToString(" "))
    }

    /** A slip too soon after the last pause to stop the game for: a note in passing. */
    fun passing(san: String, hold: Hold): String? = hold.why.firstOrNull()?.let { "Careful: $san ${it.text}." }

    /** The bot cashed in on a move the player played through (prototype "That cost you"). */
    fun thatCostYou(opponentName: String, before: Position, botMove: Move, risky: Hold, player: Side): CoachPanel? {
        val taken = before.capturedPiece(botMove)?.takeIf { it.side == player }
        val reason = risky.reason
        val headline = when {
            reason is HoldReason.LosesPiece && taken != null && botMove.to == reason.victim -> "$opponentName took your ${name(taken)}."
            reason.reply == botMove -> "$opponentName found **…${San.of(before, botMove)}**."
            else -> return null
        }
        return CoachPanel(
            kicker = "That cost you",
            text = "$headline Takebacks are on in coached games. Try that position again?",
            actions = listOf(CoachButton(CoachAct.TAKE_BACK, "Take back", primary = true), CoachButton(CoachAct.PLAY_ON, "Play on", quiet = true)),
            sticky = true,
        )
    }

    // ---- Think it through (critical moments) ----------------------------------------------------------------------------

    val offer = CoachPanel(
        kicker = "Think it through",
        text = "This is an important moment. Think it through?",
        actions = listOf(CoachButton(CoachAct.THINK, "Think it through", primary = true), CoachButton(CoachAct.NOT_NOW, "Not now", quiet = true)),
    )

    private val skip = CoachButton(CoachAct.NOT_NOW, "Skip this", quiet = true)

    fun scan(position: Position, threat: Threats.Threat?): CoachPanel {
        val opp = sideName(position.sideToMove.opposite)
        return if (threat != null) {
            CoachPanel(
                kicker = "Think it through",
                text = "**Scan.** What is $opp threatening? Tap the piece that’s in danger.",
                actions = listOf(skip),
                step = ThinkStep.SCAN,
            )
        } else {
            CoachPanel(
                kicker = "Think it through",
                text = "**Scan.** $opp has no direct threat right now, so the question is what you can do. " +
                    "Look at your checks, captures and attacks.",
                actions = listOf(CoachButton(CoachAct.NEXT, "Next: candidates", primary = true), skip),
                step = ThinkStep.SCAN,
            )
        }
    }

    fun scanSolved(position: Position, threat: Threats.Threat): CoachPanel {
        val sq = Squares.name(threat.target)
        val by = position.pieceAt(threat.move.from)
        val defenders = position.attackers(threat.target, position.sideToMove)
        val text = if (defenders.isEmpty()) {
            "Yes. Your ${name(threat.piece)} on $sq is [c]attacked[/c] and nothing defends it. That’s a loose piece."
        } else {
            "Yes. Your ${name(threat.piece)} on $sq is [c]attacked${by?.let { " by the ${name(it)}" }.orEmpty()}[/c], " +
                "and defending it isn’t enough."
        }
        return CoachPanel(
            kicker = "Think it through",
            text = text,
            actions = listOf(CoachButton(CoachAct.NEXT, "Next: candidates", primary = true), skip),
            step = ThinkStep.SCAN,
        )
    }

    fun scanOverlay(threat: Threats.Threat) = CoachOverlay(
        marks = listOf(SquareMark(threat.target, MarkKind.Threat)),
        arrows = listOf(BoardArrow(threat.move.from, threat.target, MarkKind.Threat)),
    )

    /** A wrong tap in the Scan step; shown as a toast. */
    fun scanMiss(position: Position, square: Int): String {
        val me = position.sideToMove
        val piece = position.pieceAt(square)
        if (piece == null || piece.side != me) return "Tap one of your own pieces."
        val attackers = position.attackers(square, me.opposite)
        val sq = Squares.name(square)
        return if (attackers.isEmpty()) {
            "Nothing attacks your ${name(piece)} on $sq. Look again."
        } else {
            "Your ${name(piece)} on $sq is attacked, but that’s not the biggest danger. Look again."
        }
    }

    fun candidates(position: Position, picks: List<Move>): CoachPanel {
        val listed = if (picks.isEmpty()) "" else " Your ${if (picks.size == 1) "pick" else "picks"}: " +
            picks.joinToString(", ") { "**${San.of(position, it)}**" } + "."
        val actions = buildList {
            if (picks.isNotEmpty()) add(CoachButton(CoachAct.CHECK, if (picks.size == 1) "Check it" else "Check both", primary = true))
            if (picks.isNotEmpty()) add(CoachButton(CoachAct.START_OVER, "Clear"))
            add(skip)
        }
        return CoachPanel(
            kicker = "Think it through",
            text = "**Candidates.** Now pick up to two moves you’re considering. Nothing is played yet.$listed",
            actions = actions,
            step = ThinkStep.CANDIDATES,
        )
    }

    fun candidateOverlay(picks: List<Move>) = CoachOverlay(arrows = picks.map { BoardArrow(it.from, it.to, MarkKind.Selected) })

    fun checking(): CoachPanel = CoachPanel(
        kicker = "Think it through",
        text = "**Check.** For each move: what’s the reply?",
        actions = emptyList(),
        step = ThinkStep.CHECK,
    )

    fun checked(position: Position, rows: List<CandidateRow>, pick: Move?): CoachPanel {
        val opp = sideName(position.sideToMove.opposite)
        val text = when {
            pick == null && rows.size == 1 -> "**Check.** That one doesn’t hold up. What else is there?"
            pick == null -> "**Check.** Neither holds up. What else is there?"
            rows.size == 1 -> "**Check.** It holds up against $opp’s best reply."
            rows.all { it.ok } -> "**Check.** Both hold up."
            else -> "**Check.** One of them holds up."
        }
        val actions = if (pick != null) {
            listOf(CoachButton(CoachAct.PLAY_PICK, "Play ${San.of(position, pick)}", primary = true), CoachButton(CoachAct.START_OVER, "Start over"))
        } else {
            listOf(CoachButton(CoachAct.START_OVER, "Pick again", primary = true), skip)
        }
        return CoachPanel(kicker = "Think it through", text = text, actions = actions, step = ThinkStep.CHECK, rows = rows)
    }

    fun checkOverlay(rows: List<Pair<Move, Boolean>>) =
        CoachOverlay(arrows = rows.map { (m, ok) -> BoardArrow(m.from, m.to, if (ok) MarkKind.Support else MarkKind.Threat) })

    /** One row of the Check step: "Holds up" or what goes wrong after the reply. */
    fun verdict(position: Position, hold: Hold?, ok: Boolean): String {
        if (ok) return "Holds up"
        if (hold == null) return "Playable, but there’s better"
        val after = position.play(hold.move)
        val reply = hold.reason.reply?.let { "…" + San.of(after, it) }
        return when (val r = hold.reason) {
            is HoldReason.LosesPiece -> reply?.let { "After $it you lose the ${name(r.piece)}" } ?: "You lose the ${name(r.piece)}"
            is HoldReason.AllowsMate -> reply?.let { "After $it you get mated" } ?: "It allows mate"
            is HoldReason.Worse -> reply?.let { "After $it you’re worse" } ?: "You’d be worse"
        }
    }

    fun habit(threatFound: Boolean): CoachPanel = CoachPanel(
        kicker = "Think it through",
        text = "Habit check: you ${if (threatFound) "scanned the threat" else "scanned for threats"}, compared candidates and " +
            "checked the reply before moving. That routine is what stops loose pieces.",
        step = ThinkStep.COMMIT,
        habit = true,
        sticky = true,
    )

    // ---- Game over ------------------------------------------------------------------------------------------------------

    /** "One thing from this game" (prototype game-over card). */
    fun lesson(reconsidered: Int, playedAnyway: Int, thinkThroughs: Int): String = when {
        reconsidered > 0 -> "You reconsidered ${count(reconsidered, "held move")}. Checking what’s attacked before you let go " +
            "is exactly the habit we’re building."
        playedAnyway > 0 -> "You played through a held move. The review shows what it cost, and what you could have played instead."
        thinkThroughs > 0 -> "You thought it through at ${count(thinkThroughs, "important moment")}: scan, candidates, check. " +
            "That routine is how better moves get found."
        else -> "No held moves this game. The review shows where it was decided."
    }

    // ---- Words ----------------------------------------------------------------------------------------------------------

    fun sideName(side: Side) = if (side == Side.WHITE) "White" else "Black"

    fun name(piece: Piece) = piece.type.name.lowercase()

    private fun count(n: Int, noun: String) = "$n $noun${if (n == 1) "" else "s"}"

    private fun pawns(cp: Int): String {
        val n = ((cp + 50) / 100).coerceIn(1, 9)
        return if (n == 1) "a pawn" else "$n pawns’ worth"
    }

    private fun pieceList(position: Position, squares: List<Int>): String =
        naturalJoin(squares.map { sq -> position.pieceAt(sq)?.let { "${name(it)} ${Squares.name(sq)}" } ?: Squares.name(sq) })

    private fun naturalJoin(items: List<String>): String = when (items.size) {
        0 -> ""
        1 -> items[0]
        else -> items.dropLast(1).joinToString(", ") + " and " + items.last()
    }

    /** Knights and bishops still on their starting squares, e.g. "knight on b1". */
    private fun undevelopedMinors(position: Position, side: Side): List<String> {
        val rank = if (side == Side.WHITE) "1" else "8"
        val homes = listOf("b" to PieceType.KNIGHT, "g" to PieceType.KNIGHT, "c" to PieceType.BISHOP, "f" to PieceType.BISHOP)
        return homes.mapNotNull { (file, type) ->
            val sq = file + rank
            position.pieceAt(sq)?.takeIf { it.side == side && it.type == type }?.let { "${name(it)} on $sq" }
        }
    }
}
