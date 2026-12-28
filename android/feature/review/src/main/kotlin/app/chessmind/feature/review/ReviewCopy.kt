package app.chessmind.feature.review

import app.chessmind.chess.Move
import app.chessmind.chess.Position
import app.chessmind.chess.San
import app.chessmind.chess.Side
import app.chessmind.chess.explain.Reason
import app.chessmind.chess.explain.ReasonKind
import app.chessmind.chess.explain.Reasons
import app.chessmind.chess.explain.Voice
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

/**
 * What the review says about one move: what happened and why, then why the engine's move was better. Every sentence
 * comes from [Reasons]; when nothing specific is found, the words say so instead of padding.
 */
data class MoveCopy(
    val kicker: String,
    val label: String,
    val text: String,
    val quality: MoveQuality,
    val mine: Boolean,
    /** Why the engine's move was better, when there is something to say. */
    val better: String? = null,
    /** "Better · Na5", for the switch above the card. */
    val betterLabel: String? = null,
    /** "+0.3 → −2.5", for errors. */
    val change: String? = null,
    /** Context labels with evidence behind them ("Only move", "Missed tactical opportunity"). */
    val tags: List<String> = emptyList(),
    /** The habit to take away, on the player's own errors. */
    val takeaway: String? = null,
    /** The idea behind it, with a page of its own. */
    val concept: Concept? = null,
    /** What to look at on the board after the move played, and after the better one. */
    val marks: List<Int> = emptyList(),
    val betterMarks: List<Int> = emptyList(),
    /** A specific reason was found (measured by the audit test). */
    val hasReason: Boolean = false,
    /** Plain facts for the AI coach, and the only moves it may name. */
    val facts: List<String> = emptyList(),
    val moves: Set<String> = emptySet(),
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

    fun moveCopy(note: MoveNote, before: Position, evals: List<Int>, player: Side, opponent: String, review: Review? = null, previous: Pair<Position, Move>? = null): MoveCopy {
        val mine = note.mover == player
        val voice = Voice(player)
        val san = San.of(before, note.played)
        val best = note.best?.let { San.of(before, it) }
        val opening = review?.opening?.opening
        val error = note.quality.isError
        val subject = if (mine) san else "$opponent’s $san"

        val good = if (error) emptyList() else Reasons.good(before, note.played, voice, note.lines.firstOrNull { it.move == note.played }, previous)
        val bad = if (error) Reasons.bad(before, note.played, note.lines, note.replies, voice) else emptyList()
        val bestReasons = if (error && note.best != null) Reasons.good(before, note.best!!, voice, note.lines.firstOrNull(), previous) else emptyList()

        val verdict = when (note.quality) {
            MoveQuality.BOOK -> "$subject is opening theory" + (opening?.let { " (${it.family})" } ?: "")
            MoveQuality.GREAT -> "$subject was the only good move here" + if (MoveTag.STRONG_DEFENCE in note.tags) ", and it held a difficult position" else ""
            MoveQuality.INACCURACY -> "$subject was an inaccuracy"
            MoveQuality.MISTAKE -> "$subject was a mistake"
            MoveQuality.BLUNDER -> "$subject was a blunder"
            MoveQuality.MISSED_WIN -> if (mine) "$san let a winning position go" else "$subject let a winning position go"
            MoveQuality.MISSED_DRAW -> "$subject lost a position that could be held"
            else -> subject
        }
        val main = bad.filter { it.kind != ReasonKind.MISSES }.ifEmpty { bad }
        val text = when {
            error && main.isNotEmpty() -> "$verdict: it ${main[0].text}." + (second(main)?.let { " It also ${it.text}." } ?: "")
            error -> "$verdict. Nothing is lost at once; it’s a matter of ${if (note.lossCp < 100) "small differences" else "what each move leads to"}."
            good.isEmpty() -> when (note.quality) {
                MoveQuality.BOOK, MoveQuality.GREAT -> "$verdict."
                MoveQuality.BEST -> "$subject was the engine’s choice. It keeps things steady; there’s no single point to it."
                else -> "$subject keeps things steady. Several moves were about equal here."
            }
            note.quality == MoveQuality.BOOK -> "$verdict. It ${good[0].text}."
            note.quality == MoveQuality.GREAT -> "$verdict: it ${good[0].text}."
            else -> "$subject ${good[0].text}." + (second(good)?.let { " It also ${it.text}." } ?: "")
        } + when {
            MoveTag.PUNISHED in note.tags -> " It makes the last mistake count."
            MoveTag.LET_OFF in note.tags -> " It also lets the last mistake go unpunished."
            else -> ""
        }
        val better = when {
            best == null || !error -> null
            bestReasons.isEmpty() -> "$best was ${if (note.quality == MoveQuality.INACCURACY) "a little more accurate" else "better"}. Play out the engine’s line to see how."
            else -> "$best was ${if (note.quality == MoveQuality.INACCURACY) "more accurate" else "better"}: it ${bestReasons[0].text}." + (second(bestReasons)?.let { " It also ${it.text}." } ?: "")
        }
        val lead = main.firstOrNull()
        val concept = when {
            !error -> Concept.FORK.takeIf { good.any { it.kind == ReasonKind.FORK } }
            lead?.kind == ReasonKind.LOSES -> Concept.LOOSE_PIECE
            bad.any { "at once" in it.text } || bestReasons.any { it.kind == ReasonKind.FORK } -> Concept.FORK
            MoveTag.MISSED_TACTIC in note.tags -> Concept.CHECKS_FIRST
            else -> null
        }
        val takeaway = if (!mine || note.quality < MoveQuality.INACCURACY) null else when (lead?.kind) {
            ReasonKind.ALLOWS_MATE -> "Before you move, look at every check your opponent would have."
            ReasonKind.LOSES -> if ("guarding" in lead.text) "When a piece leaves its post, ask what it was guarding." else "Before you let go of a piece, count who attacks its square and who defends it."
            ReasonKind.ALLOWS -> "Before you commit, find your opponent’s best answer to the move you want to play."
            ReasonKind.MISSES -> "Look at your checks and captures first, then the quiet moves."
            ReasonKind.CASTLING_LOST, ReasonKind.KING_COVER -> "Your king’s safety comes before most other plans."
            ReasonKind.TEMPO -> "In the opening, bring out a new piece with each move when you can."
            else -> if (note.quality < MoveQuality.MISTAKE) null else if (MoveTag.MISSED_TACTIC in note.tags) Concept.CHECKS_FIRST.habit else "Compare two candidate moves before you choose one."
        }
        val label = moveLabel(before, note.played, note.ply)
        val facts = buildList {
            add("${if (mine) "The player" else "The opponent"} played $san on move ${moveNumber(note.ply)}. It was rated: ${note.quality.label.lowercase()}.")
            (if (error) bad else good).take(3).forEach { add("$san ${it.text}.") }
            if (best != null && error) add("The stronger move was $best.")
            bestReasons.take(2).forEach { add("$best ${it.text}.") }
        }
        return MoveCopy(
            kicker = "${note.quality.label} · ${if (mine) "You" else opponent}",
            label = label + symbol(note.quality),
            text = text,
            quality = note.quality,
            mine = mine,
            better = better,
            betterLabel = best?.let { "${if (error) "Better" else "Engine"} · $it" },
            change = if (error) "${evalText(evals[note.ply], player)} → ${evalText(evals[note.ply + 1], player)}" else null,
            tags = note.tags.filter { it != MoveTag.PUNISHED && it != MoveTag.LET_OFF }.map { it.label },
            takeaway = takeaway,
            concept = concept,
            marks = (if (error) main else good).firstOrNull()?.squares.orEmpty(),
            betterMarks = bestReasons.firstOrNull()?.squares.orEmpty(),
            hasReason = if (error) bad.isNotEmpty() || bestReasons.isNotEmpty() else good.isNotEmpty(),
            facts = facts,
            moves = buildSet {
                add(san)
                best?.let(::add)
                (bad + good + bestReasons).forEach { addAll(it.moves) }
            },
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

    /** The start of the review: how the game went, in two or three short sentences. */
    fun story(review: Review, game: app.chessmind.chess.Game, result: String?, player: Side, opponent: String): String {
        val facts = gameEvidence(review, game, result, player, opponent).facts
        val name = review.opening.opening?.family
        val swing = facts.firstOrNull { it.startsWith("The game turned") }
        return listOfNotNull(
            facts.first(),
            name?.let { "The opening was the $it." },
            review.summary.ledUntilMove?.takeIf { swing != null }?.let { "You were better until move $it." },
            swing ?: "No single move decided it.",
        ).joinToString(" ")
    }

    /** A second reason worth adding: one about something else than the first. */
    private fun second(reasons: List<Reason>): Reason? = reasons.drop(1).firstOrNull { it.squares != reasons[0].squares || it.squares.isEmpty() }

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
}
