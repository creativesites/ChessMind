package app.chessmind.feature.match

import app.chessmind.board.MarkKind
import app.chessmind.board.SquareMark
import app.chessmind.chess.Position
import app.chessmind.chess.explain.Ending
import app.chessmind.chess.explain.GameStory
import app.chessmind.chess.explain.Plan
import app.chessmind.chess.explain.PlanKind
import app.chessmind.chess.explain.Plans
import app.chessmind.chess.explain.Turn
import app.chessmind.chess.review.Phase
import app.chessmind.model.CoachLevel

/**
 * The coach on plans (docs/design/TEACHING_PLAN.md §3.3): speaks when the game changes, connects it with what
 * happened before, and asks before it tells. Plans come from the board and the engine's lines ([Plans]).
 */
object PlanCopy {
    const val KICKER = "Game plan"

    /** The plan put as a question (Guided), or told (Direct, or once the player asks to be shown). */
    fun panel(plan: Plan, story: GameStory, turn: Turn?, shown: Boolean): CoachPanel {
        val lead = turn?.let { lead(it, story, plan) }
        val recall = story.recall?.takeIf { !shown && plan.kind != PlanKind.CONVERT && plan.kind != PlanKind.HOLD }
        val text = listOfNotNull(lead, recall, if (shown) plan.text else "**${plan.question}**").joinToString(" ")
        return CoachPanel(
            kicker = KICKER,
            text = text,
            actions = if (shown) listOf(CoachButton(CoachAct.DISMISS, "Got it"))
            else listOf(CoachButton(CoachAct.PLAN_SHOW, "Show me the plan", primary = true), CoachButton(CoachAct.DISMISS, "I’ll find it", quiet = true)),
        )
    }

    fun overlay(plan: Plan): CoachOverlay = CoachOverlay(marks = plan.squares.take(8).map { SquareMark(it, MarkKind.Support) })

    /** The game has changed but the engine's lines show no single plan: how to think in this kind of position. */
    fun general(story: GameStory, turn: Turn?): CoachPanel {
        val text = when {
            story.ending != null -> "This is ${story.ending!!.label}. ${Plans.technique(story.ending!!)}"
            story.phase == Phase.OPENING -> "No special plan yet: bring out a piece that is still at home, keep an eye on the centre and get your king safe."
            else -> listOfNotNull(turn?.takeIf { it == Turn.OUT_OF_OPENING }?.let { "The opening is over." }, story.recall).joinToString(" ", postfix = " ").trimStart() +
                "No single plan stands out here. Find your piece with the least to do and give it a better square, and ask what your opponent wants next."
        }
        return CoachPanel(KICKER, text)
    }

    private fun lead(turn: Turn, story: GameStory, plan: Plan): String? = when (turn) {
        Turn.OUT_OF_OPENING -> "The opening is over, so now a plan matters."
        Turn.ENDGAME -> when (story.ending) {
            null, Ending.MIXED -> "The endgame has begun."
            else -> "This is now ${story.ending!!.label}."
        }
        // The plan says it itself.
        Turn.AHEAD -> if (plan.kind == PlanKind.CONVERT) null else "You’re ahead in material."
        Turn.BEHIND -> if (plan.kind == PlanKind.HOLD) null else "You’re behind in material."
        Turn.THEIR_KING_OPEN -> "Your opponent’s king has lost its cover."
        Turn.YOUR_KING_OPEN -> "Your king has lost some of its cover, so check your opponent’s checks first."
        Turn.NEW_PASSER -> "You have a passed pawn now."
    }

    /** What the AI coach may use to say more about the plan. */
    fun facts(plan: Plan, story: GameStory, position: Position, level: CoachLevel) = app.chessmind.ai.ExplainRequest(
        fen = position.toFen(),
        playerSide = CoachCopy.sideName(story.player),
        level = level.label,
        question = "Explain this plan for the next few moves and how the player can recognise it in other games.",
        facts = story.facts() + plan.text,
        moves = emptySet(),
    )
}
