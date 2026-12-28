package app.chessmind.feature.match

import app.chessmind.chess.Game
import app.chessmind.chess.Move
import app.chessmind.chess.Position
import app.chessmind.chess.San
import app.chessmind.chess.coach.Hold
import app.chessmind.chess.opening.LessonStep
import app.chessmind.chess.opening.OpeningLesson
import app.chessmind.board.BoardArrow
import app.chessmind.board.MarkKind
import app.chessmind.board.SquareMark

/** How much the player has been shown of the move the lesson wants. */
enum class LessonHelp { MEMORY, QUESTION, PIECE, MOVE }

/** An opening lesson being played (docs/design/TEACHING_PLAN.md §3.2). */
data class LessonRun(
    val lesson: OpeningLesson,
    /** Lines finished in earlier games: moves the player has met before are asked from memory. */
    val finished: Set<String>,
    val help: LessonHelp = LessonHelp.QUESTION,
    /** A move that isn't the lesson's, waiting for "Try again" or "Play it anyway". */
    val tried: Move? = null,
    /** Moves the player needed to be shown, or first got wrong. */
    val slips: Int = 0,
) {
    /** The player has been at this point of the opening before. */
    fun knows(game: Game): Boolean = OpeningLesson.path(game).let { p -> finished.any { p.isEmpty() || it.startsWith("$p ") } }
}

/** The words and pictures of an opening lesson. The chess is in `shared/chess` ([OpeningLesson]). */
object LessonCopy {
    private val justPlay = CoachButton(CoachAct.JUST_PLAY, "Just play", quiet = true)

    fun offer(lesson: OpeningLesson, opponentName: String, runs: Int): CoachPanel = CoachPanel(
        kicker = lesson.name,
        text = if (runs == 0) {
            "This is becoming the **${lesson.name}**. Want to learn it as we play? $opponentName will follow the opening with you."
        } else {
            "The **${lesson.name}** again. Want to practise it? I’ll ask, you find the moves, and $opponentName may try another line."
        },
        actions = listOf(CoachButton(CoachAct.TEACH_ME, if (runs == 0) "Teach me" else "Practise it", primary = true), justPlay),
    )

    fun question(run: LessonRun, game: Game, step: LessonStep): CoachPanel {
        val first = game.plyCount <= 1
        val intro = if (first) "Let’s play the **${run.lesson.name}**. " else ""
        val note = run.lesson.note(game)?.takeIf { run.help <= LessonHelp.QUESTION }?.let { "$it " }.orEmpty()
        val text = when (run.help) {
            LessonHelp.MEMORY -> "$intro${note}You’ve been here before. What do you play?"
            LessonHelp.QUESTION -> "$intro$note**${step.ask}**"
            LessonHelp.PIECE -> "It’s a move with this ${pieceName(game.position, step.move)}. ${step.ask}"
            LessonHelp.MOVE -> "**${step.san}.** ${step.why}"
        }
        val more = when (run.help) {
            LessonHelp.MEMORY -> "Give me a clue"
            LessonHelp.QUESTION -> "Which piece?"
            LessonHelp.PIECE -> "Show me the move"
            LessonHelp.MOVE -> null
        }
        return CoachPanel(
            kicker = run.lesson.name,
            text = text,
            actions = listOfNotNull(more?.let { CoachButton(CoachAct.LESSON_HELP, it, primary = true) }, justPlay),
        )
    }

    fun overlay(help: LessonHelp, step: LessonStep): CoachOverlay = when (help) {
        LessonHelp.MEMORY, LessonHelp.QUESTION -> CoachOverlay()
        LessonHelp.PIECE -> CoachOverlay(marks = listOf(SquareMark(step.move.from, MarkKind.Support)))
        LessonHelp.MOVE -> CoachOverlay(arrows = listOf(BoardArrow(step.move.from, step.move.to, MarkKind.Support)))
    }

    /** What the move did, while the opponent answers. It stays up until the next question. */
    fun played(run: LessonRun, step: LessonStep): CoachPanel = CoachPanel(
        kicker = run.lesson.name,
        text = "[g]${step.san}.[/g] ${step.why}",
        actions = listOf(CoachButton(CoachAct.DISMISS, "Got it")),
        sticky = true,
    )

    /** The player tried another move than the lesson's. [hold] is set when the engine found it to be a mistake. */
    fun detour(run: LessonRun, position: Position, move: Move, step: LessonStep, hold: Hold?, checked: Boolean): CoachPanel {
        val san = San.of(position, move)
        val why = hold?.why?.firstOrNull()
        val known = run.lesson.detour(position, move)
        val text = when {
            known != null -> "**$san.** ${known.text}"
            hold != null -> (if (why != null) "**$san** ${why.text}." else "**$san** gives something away here.") + " ${step.ask}"
            run.lesson.comesLater(position, move) -> "**$san** is part of this opening, only not yet. ${step.ask}"
            checked -> "**$san** is a playable move, but it leaves the ${run.lesson.name}. ${step.ask}"
            else -> "**$san** isn’t the ${run.lesson.name}. ${step.ask}"
        }
        return CoachPanel(
            kicker = if (hold != null || known?.isError == true) "Not this one" else "Another road",
            text = text,
            actions = listOf(CoachButton(CoachAct.LESSON_RETRY, "Try again", primary = true), CoachButton(CoachAct.LESSON_LEAVE, "Play it anyway", quiet = true)),
        )
    }

    /** The end of the lesson, and what comes next. */
    fun handover(lesson: OpeningLesson, slips: Int, castled: Boolean): CoachPanel = CoachPanel(
        kicker = "${lesson.name} · done",
        text = (if (slips == 0) "Every move found on your own. " else "That’s the opening. ") + "${lesson.achieved} **${if (castled) "" else "Castle first. "}${lesson.plan}**",
        actions = listOf(CoachButton(CoachAct.LESSON_WATCH, "What do I watch for?"), CoachButton(CoachAct.DISMISS, "Let’s play", primary = true)),
        sticky = true,
    )

    fun watchFor(lesson: OpeningLesson): CoachPanel = CoachPanel("${lesson.name} · done", lesson.watchFor, listOf(CoachButton(CoachAct.DISMISS, "Let’s play", primary = true)))

    private fun pieceName(position: Position, move: Move) = position.pieceAt(move.from)?.let(CoachCopy::name) ?: "piece"
}
