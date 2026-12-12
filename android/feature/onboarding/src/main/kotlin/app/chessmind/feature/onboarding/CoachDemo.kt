package app.chessmind.feature.onboarding

import app.chessmind.board.BoardArrow
import app.chessmind.board.GhostMove
import app.chessmind.board.MarkKind
import app.chessmind.board.SquareMark
import app.chessmind.chess.BoardFacts
import app.chessmind.chess.Move
import app.chessmind.chess.Position
import app.chessmind.chess.Squares
import app.chessmind.model.CoachLevel

/**
 * The "same moment, three voices" demo (prototype step 2). White is holding the f3 knight over d4, where it would be
 * lost. Attackers and defenders are computed by the rules library rather than hard-coded, so the copy and the board
 * can't drift apart.
 */
internal object CoachDemo {
    // Giuoco Piano position from the prototype match (also pinned in shared/chess BoardFactsTest).
    val position: Position = Position.fromFen("r1bq1rk1/ppp2ppp/2np1n2/2b1p3/2B1P3/2PP1N2/PP3PPP/RNBQ1RK1 w - - 0 7")
    val from = Squares.parse("f3")
    val to = Squares.parse("d4")

    /** After the knight lands on d4: who attacks it, who defends it. */
    private val facts = BoardFacts.of(position.play(Move(from, to)), to)
    val attackers: List<Int> = facts.attackers.sorted()
    val defenders: List<Int> = facts.defenders.sorted()

    fun line(level: CoachLevel): String = when (level) {
        CoachLevel.SUBTLE -> "Take another look at d4 before you let go."
        CoachLevel.GUIDED -> "How many Black pieces attack d4, and how many of yours defend it?"
        CoachLevel.DIRECT -> "Nd4 loses the knight: ${count(attackers.size)} pieces attack d4 and only the " +
            defenders.joinToString(" and ") { describe(it) } + " defends it."
    }

    /** Subtle and Guided show only the held move; Direct shows the evidence. */
    fun marks(level: CoachLevel): List<SquareMark> = if (level != CoachLevel.DIRECT) {
        listOf(SquareMark(to, MarkKind.Selected))
    } else {
        attackers.map { SquareMark(it, MarkKind.Threat) } + defenders.map { SquareMark(it, MarkKind.Support) } + SquareMark(to, MarkKind.Selected)
    }

    fun arrows(level: CoachLevel): List<BoardArrow> =
        if (level == CoachLevel.DIRECT) attackers.map { BoardArrow(it, to, MarkKind.Threat) } else emptyList()

    val ghost = GhostMove(from, to)

    private fun describe(square: Int): String {
        val p = position.pieceAt(square) ?: return Squares.name(square)
        return Squares.name(square) + " " + p.type.name.lowercase()
    }

    private fun count(n: Int) = listOf("no", "one", "two", "three", "four", "five").getOrElse(n) { n.toString() }
}
