package app.chessmind.feature.review

import app.chessmind.board.BoardArrow
import app.chessmind.board.MarkKind
import app.chessmind.board.SquareMark
import app.chessmind.chess.Move
import app.chessmind.chess.PieceType
import app.chessmind.chess.Position
import app.chessmind.chess.San
import app.chessmind.chess.Side
import app.chessmind.chess.Squares
import app.chessmind.chess.review.Fact
import app.chessmind.chess.review.Moment
import app.chessmind.chess.review.MomentKind
import app.chessmind.chess.review.MoveNote
import app.chessmind.chess.review.MoveQuality
import app.chessmind.chess.review.MoveTag
import app.chessmind.chess.review.Review

/** A chess idea the review can open a sheet about (prototype `data-sheet="fork"`). */
enum class Concept(val title: String, val body: String, val habit: String) {
    FORK(
        "Fork",
        "One piece attacks two targets at once. Your opponent can only save one. Knights are the classic forkers because their jumps are easy to miss.",
        "Before a quiet move, look for checks, captures and threats, in that order. A fork often starts with a check.",
    ),
    LOOSE_PIECE(
        "Loose piece",
        "A piece that is attacked and not defended. Most games between 1000 and 1300 are lost to a loose piece, not to a deep combination.",
        "Before you let go of a piece, count who attacks its square and who defends it. When a piece leaves its post, ask what it was guarding.",
    ),
    CHECKS_FIRST(
        "Checks, captures, threats",
        "The forcing moves. They limit what your opponent can answer, so they're the quickest to calculate and the easiest to miss.",
        "On every move, run through your checks first, then captures, then threats, before choosing a quiet move.",
    ),
}

/** A run of text; [concept] makes it a tappable chip that opens that concept's sheet. */
data class Span(val text: String, val concept: Concept? = null)

enum class Tone { Good, Chance, Turn }

/** What the review screen says and shows about one moment, built only from the moment's facts. */
data class MomentCopy(
    val kicker: String,
    val tone: Tone,
    val playedLabel: String,
    /** Null when the played move was the best one. */
    val betterLabel: String?,
    val played: List<Span>,
    val better: List<Span>?,
    /** A habit to take away ("Explain more" when the AI coach isn't available). */
    val tip: String,
    /** Plain facts for the AI coach, and the only moves it may name. */
    val facts: List<String>,
    val moves: Set<String>,
)

/** Where the board starts, which move it plays, and what it marks once the move has landed. */
data class MomentScene(
    val position: Position,
    val move: Move,
    val beam: MarkKind,
    val arrows: List<BoardArrow>,
    val marks: List<SquareMark>,
)

/** What the every-move analysis says about one move: short for routine moves, longer where it mattered. */
data class MoveCopy(
    val kicker: String,
    val label: String,
    val text: String,
    val quality: MoveQuality,
    val mine: Boolean,
    /** Context labels with evidence behind them ("Only move", "Missed tactical opportunity"). */
    val tags: List<String> = emptyList(),
    /** The habit to take away, on the player's own errors. */
    val takeaway: String? = null,
)

/** Facts about a whole game for the AI coach, and the only moves it may name. */
data class GameEvidence(val facts: List<String>, val moves: Set<String>)

object ReviewCopy {

    /** "12. Nf3" or "12… Nf6". */
    fun moveLabel(position: Position, move: Move, ply: Int): String {
        val n = position.fullmoveNumber
        return if (position.sideToMove == Side.WHITE) "$n. ${San.of(position, move)}" else "$n… ${San.of(position, move)}"
    }

    /** Evaluation for [player] as "+1.2", "−0.4", or "winning"/"losing" once it's decided. */
    fun evalText(whiteCp: Int, player: Side): String {
        val cp = if (player == Side.WHITE) whiteCp else -whiteCp
        return when {
            cp >= 900 -> "winning for you"
            cp <= -900 -> "losing for you"
            else -> (if (cp >= 0) "+" else "−") + String.format(java.util.Locale.US, "%.1f", kotlin.math.abs(cp) / 100.0)
        }
    }

    /** "Move 18 of 42 · Black's move". */
    fun indicator(ply: Int, plies: Int, mover: Side): String =
        "Move ${moveNumber(ply)} of ${moveNumber(plies - 1)} · ${if (mover == Side.WHITE) "White" else "Black"}'s move"

    /** A line in notation from [start] (the position before ply [ply]): "18… Nxe4 19. Bxe4 d5". */
    fun lineText(start: Position, moves: List<Move>, ply: Int): String = buildString {
        var p = start
        moves.forEachIndexed { i, m ->
            if (m !in p.legalMoves()) return@buildString
            val white = p.sideToMove == Side.WHITE
            if (i > 0) append(' ')
            if (white) append("${p.fullmoveNumber}. ") else if (i == 0) append("${p.fullmoveNumber}… ")
            append(San.of(p, m))
            p = p.play(m)
        }
    }

    /** "!" for great, "?!" / "?" / "??" for errors, as in printed notation. */
    fun symbol(q: MoveQuality): String = when (q) {
        MoveQuality.GREAT -> "!"
        MoveQuality.INACCURACY -> "?!"
        MoveQuality.MISTAKE, MoveQuality.MISSED_WIN, MoveQuality.MISSED_DRAW -> "?"
        MoveQuality.BLUNDER -> "??"
        else -> ""
    }

    /** What a move does, from the board: "forks the queen and the rook", "wins the bishop on e5", "gives check". */
    fun does(position: Position, move: Move, lines: List<app.chessmind.chess.bot.Candidate>): String? {
        val facts = app.chessmind.chess.review.GameReviewer.factsOf(position, move, lines)
        val after = position.play(move)
        val mate = facts.filterIsInstance<Fact.Mates>().firstOrNull()
        val fork = facts.filterIsInstance<Fact.Fork>().firstOrNull()
        val capture = facts.filterIsInstance<Fact.Captures>().firstOrNull()
        val check = Fact.Check in facts
        return when {
            mate != null -> "starts a forced mate"
            fork != null -> "attacks ${targets(after, fork.targets)} at once"
            capture != null && check -> "takes the ${name(capture.piece.type)} with check"
            capture != null -> "wins the ${name(capture.piece.type)} on ${Squares.name(capture.square)}"
            check -> "gives check"
            else -> null
        }
    }

    fun moveCopy(note: MoveNote, before: Position, evals: List<Int>, player: Side, opponent: String, review: Review? = null): MoveCopy {
        val mine = note.mover == player
        val san = San.of(before, note.played)
        val best = note.best?.let { San.of(before, it) }
        val who = if (mine) "You" else opponent
        val after = before.play(note.played)
        val replySan = note.reply?.takeIf { it in after.legalMoves() }?.let { San.of(after, it) }
        val bestDoes = note.best?.let { does(before, it, note.lines) }
        val bestClause = if (best != null && bestDoes != null) " $best $bestDoes." else ""
        val opening = review?.opening?.opening
        val text = when (note.quality) {
            MoveQuality.BOOK -> "$san is opening theory" + (opening?.let { " (${it.family})" } ?: "") + "."
            MoveQuality.GREAT -> "$san was the only good move here: every other move the engine looked at lost ground." +
                (if (MoveTag.STRONG_DEFENCE in note.tags) " It held a difficult position." else "")
            MoveQuality.BEST -> if (mine) "$san was the engine’s move." else "$opponent played $san, the engine’s move."
            MoveQuality.EXCELLENT -> "$san is nearly as good as the engine’s ${best ?: "choice"}."
            MoveQuality.GOOD -> "$san is a good move${best?.let { ". The engine slightly preferred $it" } ?: ""}."
            MoveQuality.INACCURACY -> "$san was an inaccuracy.${best?.let { " $it was more accurate." } ?: ""}"
            MoveQuality.MISTAKE -> "$san was a mistake.${best?.let { " $it was clearly better." } ?: ""}$bestClause"
            MoveQuality.BLUNDER -> "$san was a blunder.${best?.let { " $it was much stronger." } ?: ""}$bestClause"
            MoveQuality.MISSED_WIN -> "$san let a winning position go.${best?.let { " $it kept a clear advantage." } ?: ""}$bestClause"
            MoveQuality.MISSED_DRAW -> "$san lost a position that could be held.${best?.let { " $it was the one move that kept the draw." } ?: ""}"
        }
        val reply = if (note.quality >= MoveQuality.MISTAKE && replySan != null) {
            val takes = after.capturedPiece(note.reply!!)?.takeIf { it.type != PieceType.KING }
            " ${if (mine) opponent else "Your"}${if (mine) "’s" else ""} strongest answer is $replySan" +
                (takes?.let { ", winning the ${name(it.type)}." } ?: ".")
        } else {
            ""
        }
        val context = buildString {
            if (MoveTag.PUNISHED in note.tags) append(" It made the previous mistake count.")
            if (MoveTag.LET_OFF in note.tags) append(" It let the previous mistake go unpunished.")
        }
        val swing = if (note.quality.isError) {
            " The position went from ${evalText(evals[note.ply], player)} to ${evalText(evals[note.ply + 1], player)}."
        } else {
            ""
        }
        val takeaway = if (!mine || note.quality < MoveQuality.MISTAKE) {
            null
        } else {
            val lost = note.reply?.let { r -> r in after.legalMoves() && after.isCapture(r) } == true
            when {
                MoveTag.MISSED_TACTIC in note.tags -> Concept.CHECKS_FIRST.habit
                lost -> Concept.LOOSE_PIECE.habit
                else -> "Before you commit, find your opponent’s best answer to the move you want to play."
            }
        }
        val tags = note.tags.filter { it != MoveTag.PUNISHED && it != MoveTag.LET_OFF }.map { it.label }
        return MoveCopy(
            kicker = "${note.quality.label} · ${if (mine) "You" else who}",
            label = moveLabel(before, note.played, note.ply) + symbol(note.quality),
            text = text + reply + context + swing,
            quality = note.quality,
            mine = mine,
            tags = tags,
            takeaway = takeaway,
        )
    }

    /**
     * The game in a few sentences (spec §A), every one counted from the review: result, opening, accuracy, the move
     * that decided it, and the phases. The AI coach gets the same sentences as its only facts.
     */
    fun gameEvidence(review: Review, game: app.chessmind.chess.Game, result: String?, player: Side, opponent: String): GameEvidence {
        val moves = mutableSetOf<String>()
        val facts = buildList {
            val n = (game.moves.size + 1) / 2
            val colour = if (player == Side.WHITE) "White" else "Black"
            add(
                when (title(result, player, opponent)) {
                    "You won" -> "You won in $n moves with $colour."
                    "A draw" -> "The game was drawn after $n moves; you had $colour."
                    "Unfinished" -> "The game stopped after $n moves; you had $colour."
                    else -> "$opponent won in $n moves; you had $colour."
                },
            )
            review.opening.opening?.let { o ->
                val book = review.opening.bookPlies
                add("The opening was the ${o.name} (${o.eco})" + (if (book >= 2) ", and both sides followed theory for ${moveNumber(book - 1)} moves." else "."))
            }
            val me = review.accuracy(player)
            val them = review.accuracy(player.opposite)
            if (me != null && them != null) add("Your accuracy was $me%; $opponent's was $them%.")
            review.biggestSwing?.let { s ->
                val before = game.positionAt(s.ply)
                val label = moveLabel(before, s.played, s.ply)
                val san = San.of(before, s.played)
                moves += san
                val whose = if (s.mover == player) "your" else "$opponent's"
                val bestSan = s.best?.let { San.of(before, it) }?.also { moves += it }
                add("The game turned on move ${moveNumber(s.ply)}: $whose $label was ${article(s.quality.label)} ${s.quality.label.lowercase()}" + (bestSan?.let { ", and $it was the move." } ?: "."))
            }
            val mine = review.notes.filter { it.mover == player }
            val errs = mine.count { it.quality >= MoveQuality.MISTAKE }
            val theirs = review.notes.count { it.mover != player && it.quality >= MoveQuality.MISTAKE }
            add("You made ${count(errs, "mistake or blunder", "mistakes or blunders")}; $opponent made ${count(theirs, "", "")}".trimEnd() + ".")
            val phases = app.chessmind.chess.review.Phase.entries.mapNotNull { p ->
                review.accuracy(player, p)?.takeIf { mine.count { it.phase == p } >= 3 }?.let { p to it }
            }
            if (phases.size >= 2) {
                val best = phases.maxBy { it.second }
                val worst = phases.minBy { it.second }
                if (best.second - worst.second >= 8) add("Your best phase was the ${best.first.name.lowercase()} (${best.second}%); the ${worst.first.name.lowercase()} was the hardest (${worst.second}%).")
            }
        }
        return GameEvidence(facts, moves)
    }

    /** The built-in game summary: the evidence, as prose. */
    fun summary(review: Review, game: app.chessmind.chess.Game, result: String?, player: Side, opponent: String): String =
        gameEvidence(review, game, result, player, opponent).facts.joinToString(" ")

    private fun count(n: Int, one: String, many: String): String = when {
        one.isEmpty() -> if (n == 0) "none" else "$n"
        n == 0 -> "no $many"
        n == 1 -> "1 $one"
        else -> "$n $many"
    }

    private fun article(word: String) = if (word.first().lowercaseChar() in "aeiou") "an" else "a"

    fun moveNumber(ply: Int) = ply / 2 + 1

    fun title(result: String?, player: Side, opponentFirstName: String): String = when (result) {
        "1/2-1/2" -> "A draw"
        "1-0" -> if (player == Side.WHITE) "You won" else "$opponentFirstName won"
        "0-1" -> if (player == Side.BLACK) "You won" else "$opponentFirstName won"
        else -> "Unfinished"
    }

    /** "34 moves · coached, unrated · you led until move 23". */
    fun subtitle(plies: Int, coached: Boolean, review: Review?): String = buildList {
        add("${(plies + 1) / 2} moves")
        add(if (coached) "coached, unrated" else "rated")
        review?.summary?.let { s ->
            when {
                s.ledUntilMove != null -> add("you led until move ${s.ledUntilMove}")
                s.turnedAtMove != null -> add("it turned at move ${s.turnedAtMove}")
                s.worstEval > -Review.CAP / 10 && s.bestEval >= 300 -> add("you were in control")
            }
        }
    }.joinToString(" · ")

    fun copy(m: Moment, opponent: String): MomentCopy {
        val position = Position.fromFen(m.fen)
        val me = position.sideToMove
        val playedSan = San.of(position, m.played)
        val betterSan = m.better?.let { San.of(position, it) }
        val after = position.play(m.played)
        val replySan = m.reply?.takeIf { it in after.legalMoves() }?.let { San.of(after, it) }
        val n = moveNumber(m.ply)
        val moved = position.pieceAt(m.played.from)?.type
        val kicker = when (m.kind) {
            MomentKind.GOOD_MOVE -> "Good move · move $n"
            MomentKind.GOOD_HABIT -> "Good habit · move $n"
            MomentKind.MISSED_CHANCE -> "Missed chance · move $n"
            MomentKind.TURNING_POINT -> "Turning point · move $n"
        }
        val tone = when (m.kind) {
            MomentKind.GOOD_MOVE, MomentKind.GOOD_HABIT -> Tone.Good
            MomentKind.MISSED_CHANCE -> Tone.Chance
            MomentKind.TURNING_POINT -> Tone.Turn
        }

        val lost = m.playedFacts.filterIsInstance<Fact.LosesPiece>().firstOrNull()
        val allowsMate = m.playedFacts.filterIsInstance<Fact.AllowsMate>().firstOrNull()
        val betterFork = m.betterFacts.filterIsInstance<Fact.Fork>().firstOrNull()
        val betterMate = m.betterFacts.filterIsInstance<Fact.Mates>().firstOrNull()
        val betterCapture = m.betterFacts.filterIsInstance<Fact.Captures>().firstOrNull()
        val betterCheck = Fact.Check in m.betterFacts

        val played: List<Span> = when (m.kind) {
            MomentKind.GOOD_MOVE -> {
                val fork = m.playedFacts.filterIsInstance<Fact.Fork>().firstOrNull()
                if (fork != null) {
                    listOf(Span("You found $playedSan. It attacks ${targets(after, fork.targets)} at once, a "), Span("fork", Concept.FORK), Span(". Most other moves here would have let the chance go."))
                } else {
                    listOf(Span("You found $playedSan. Most other moves here lose ground, so finding it took a careful look. That's the habit: compare before you commit."))
                }
            }
            MomentKind.GOOD_HABIT -> {
                val habit = m.playedFacts.firstOrNull { it is Fact.Castles || it is Fact.Develops }
                if (habit is Fact.Castles) {
                    listOf(Span("You castled with $playedSan. A safe king makes every later decision easier, and your rook can join the game."))
                } else {
                    val piece = (habit as? Fact.Develops)?.piece?.type?.let(::name) ?: "piece"
                    listOf(Span("You developed your $piece with $playedSan. Every piece that joins the game early is one more defender and one more attacker later."))
                }
            }
            MomentKind.MISSED_CHANCE, MomentKind.TURNING_POINT -> when {
                allowsMate != null -> listOf(
                    Span("$playedSan let $opponent force mate" + (replySan?.let { ", starting with $it." } ?: ".")),
                )
                lost != null && lost.guardMoved && moved != null -> listOf(
                    Span("$playedSan took your ${name(moved)}'s protection away from your ${name(lost.piece.type)} on ${Squares.name(lost.square)}."),
                    Span(replySan?.let { " $opponent answered $it." } ?: ""),
                )
                lost != null && lost.square == m.played.to -> listOf(
                    Span("$playedSan put your ${name(lost.piece.type)} where it could be taken"),
                    Span(replySan?.let { ": $opponent answered $it." } ?: "."),
                )
                lost != null -> listOf(
                    Span("After $playedSan your ${name(lost.piece.type)} on ${Squares.name(lost.square)} was left "),
                    Span("loose", Concept.LOOSE_PIECE),
                    Span(replySan?.let { ", and $opponent answered $it." } ?: "."),
                )
                m.kind == MomentKind.MISSED_CHANCE && betterCheck -> listOf(
                    Span("$playedSan is a reasonable move, but a check was available, and "),
                    Span("checks come first", Concept.CHECKS_FIRST),
                    Span("."),
                )
                m.kind == MomentKind.MISSED_CHANCE && betterCapture != null -> listOf(
                    Span("$playedSan is a reasonable move, but there was a ${name(betterCapture.piece.type)} to win."),
                )
                m.kind == MomentKind.MISSED_CHANCE -> listOf(Span("$playedSan is a reasonable move, but a stronger one was there."))
                else -> listOf(Span("After $playedSan the game turned" + (replySan?.let { ": $opponent's best answer was $it." } ?: ".")))
            }
        }

        val betterMove = m.better
        val better: List<Span>? = if (betterSan == null || betterMove == null) null else betterSan.let { b ->
            val afterBetter = position.play(betterMove)
            when {
                betterMate != null -> listOf(Span("$b starts a forced mate."))
                betterFork != null -> listOf(
                    Span("$b attacks ${targets(afterBetter, betterFork.targets)} at once, a "),
                    Span("fork", Concept.FORK),
                    Span(". $opponent can only save one."),
                )
                betterCapture != null && betterCheck -> listOf(Span("$b takes the ${name(betterCapture.piece.type)} with check."))
                betterCapture != null -> listOf(Span("$b takes the ${name(betterCapture.piece.type)} on ${Squares.name(betterCapture.square)}."))
                betterCheck -> listOf(Span("$b gives check and keeps the initiative."))
                lost != null && guards(afterBetter, betterMove.to, lost.square, me) -> listOf(
                    Span("$b keeps your ${name(lost.piece.type)} on ${Squares.name(lost.square)} protected and still does useful work."),
                )
                lost != null && afterBetter.pieceAt(lost.square)?.side == me && afterBetter.attackers(lost.square, me.opposite).isEmpty() -> listOf(
                    Span("$b keeps your ${name(lost.piece.type)} out of reach."),
                )
                else -> listOf(Span("$b was the stronger move here. Compare the two and look at what each leaves unprotected."))
            }
        }

        val concept = (better.orEmpty() + played).firstNotNullOfOrNull { it.concept }
        val tip = when {
            m.kind == MomentKind.GOOD_HABIT -> "Keep doing this: get your knights and bishops out and castle before starting an attack."
            m.kind == MomentKind.GOOD_MOVE -> "When most moves look fine, compare two or three candidates before you choose. That's how you found this one."
            allowsMate != null -> "When your king is short of defenders, check every forcing move your opponent has before you play."
            lost != null && lost.guardMoved -> "When a piece leaves its post, ask what it was guarding. On ${Squares.name(m.played.from)} it protected ${Squares.name(lost.square)}; once it left, that piece was loose."
            concept != null -> concept.habit
            else -> Concept.LOOSE_PIECE.habit
        }

        val facts = buildList {
            add("The player (${if (me == Side.WHITE) "White" else "Black"}) played $playedSan on move $n.")
            when (m.kind) {
                MomentKind.GOOD_MOVE -> add("$playedSan was the best move, and most alternatives were clearly worse.")
                MomentKind.GOOD_HABIT -> add("$playedSan was a sound developing move.")
                else -> {
                    if (replySan != null) add("The opponent's best reply was $replySan.")
                    if (allowsMate != null) add("After $playedSan the opponent can force mate.")
                    lost?.let {
                        add("After the reply the player loses the ${name(it.piece.type)} on ${Squares.name(it.square)}.")
                        if (it.guardMoved && moved != null) add("The ${name(moved)} that moved was guarding ${Squares.name(it.square)} before it moved.")
                    }
                }
            }
            if (betterSan != null) {
                add("The stronger move was $betterSan.")
                if (betterCheck) add("$betterSan gives check.")
                betterFork?.let { add("$betterSan attacks ${targets(position.play(m.better!!), it.targets)} at once (a fork).") }
                betterCapture?.let { add("$betterSan captures the ${name(it.piece.type)} on ${Squares.name(it.square)}.") }
                if (betterMate != null) add("$betterSan leads to a forced mate.")
            }
        }
        return MomentCopy(
            kicker = kicker,
            tone = tone,
            playedLabel = "You played $playedSan",
            betterLabel = betterSan?.let { "Better · $it" },
            played = played,
            better = better,
            tip = tip,
            facts = facts,
            moves = setOfNotNull(playedSan, betterSan, replySan),
        )
    }

    /** What the board does for this moment: the played or the better move, and the marks once it has landed. */
    fun scene(m: Moment, showBetter: Boolean): MomentScene {
        val position = Position.fromFen(m.fen)
        val me = position.sideToMove
        val good = m.kind == MomentKind.GOOD_MOVE || m.kind == MomentKind.GOOD_HABIT
        val better = m.better
        if (showBetter && better != null) {
            val after = position.play(better)
            val arrows = mutableListOf<BoardArrow>()
            val marks = mutableListOf<SquareMark>()
            m.betterFacts.filterIsInstance<Fact.Fork>().firstOrNull()?.let { f ->
                f.targets.forEach { t -> arrows += BoardArrow(better.to, t, MarkKind.Threat); marks += SquareMark(t, MarkKind.Threat) }
            }
            m.playedFacts.filterIsInstance<Fact.LosesPiece>().firstOrNull()?.let { l ->
                if (guards(after, better.to, l.square, me)) {
                    arrows += BoardArrow(better.to, l.square, MarkKind.Support)
                    marks += SquareMark(l.square, MarkKind.Support)
                }
            }
            return MomentScene(position, better, MarkKind.Support, arrows, marks)
        }
        val arrows = mutableListOf<BoardArrow>()
        val marks = mutableListOf<SquareMark>()
        if (good) {
            val after = position.play(m.played)
            m.playedFacts.filterIsInstance<Fact.Fork>().firstOrNull()?.targets?.forEach { t ->
                arrows += BoardArrow(m.played.to, t, MarkKind.Threat); marks += SquareMark(t, MarkKind.Threat)
            }
            if (after.isInCheck()) marks += SquareMark(after.kingSquare(after.sideToMove), MarkKind.Threat)
        } else {
            m.playedFacts.filterIsInstance<Fact.LosesPiece>().firstOrNull()?.let { marks += SquareMark(it.square, MarkKind.Threat) }
            m.reply?.let { arrows += BoardArrow(it.from, it.to, MarkKind.Threat) }
        }
        return MomentScene(position, m.played, if (good) MarkKind.Support else MarkKind.Threat, arrows, marks)
    }

    /** True if the piece on [from] defends [square] for [side] in [position]. */
    private fun guards(position: Position, from: Int, square: Int, side: Side): Boolean =
        position.pieceAt(square)?.side == side && from in position.attackers(square, side)

    private fun targets(position: Position, squares: List<Int>): String {
        val names = squares.mapNotNull { sq -> position.pieceAt(sq)?.type?.let { "the ${name(it)}" } }
        return when (names.size) {
            0 -> "two pieces"
            1 -> names[0]
            else -> names.dropLast(1).joinToString(", ") + " and " + names.last()
        }
    }

    fun name(t: PieceType) = t.name.lowercase()
}
