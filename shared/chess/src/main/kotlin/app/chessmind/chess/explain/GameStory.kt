package app.chessmind.chess.explain

import app.chessmind.chess.Game
import app.chessmind.chess.PieceType
import app.chessmind.chess.Position
import app.chessmind.chess.Side
import app.chessmind.chess.Squares
import app.chessmind.chess.opening.Openings
import app.chessmind.chess.review.GameReviewer
import app.chessmind.chess.review.Phase

/** Moments in a game when the plan changes, and a coach has something to say. */
enum class Turn { OUT_OF_OPENING, ENDGAME, AHEAD, BEHIND, THEIR_KING_OPEN, YOUR_KING_OPEN, NEW_PASSER }

/**
 * The game so far, seen from [player]'s side: read off the moves, so it is always true and never needs saving. The
 * coach refers back to it ("You gave up a bishop on move 12, so…").
 */
data class GameStory(
    val player: Side,
    val opening: String?,
    val phase: Phase,
    val ending: Ending?,
    /** Material balance in pawns, once pending captures settle. */
    val material: Int,
    /** Full-move numbers of what has happened; null if it hasn't. */
    val castled: Int?,
    val queensOff: Int?,
    /** The move the player's bishop pair went for a knight, and whether the bishop left covers the light squares. */
    val bishopGone: Pair<Int, Boolean>?,
    /** The biggest single loss of material: move number, and what went. */
    val setback: Pair<Int, PieceType>?,
    val gain: Pair<Int, PieceType>?,
    val yourKingOpen: Boolean,
    val theirKingOpen: Boolean,
    val passers: List<Int>,
) {
    /** One line that connects now with earlier in the game; null when there's nothing worth recalling. */
    val recall: String? get() = when {
        setback != null && material <= -2 -> "You lost a ${Reasons.name(setback.second)} on move ${setback.first}, so every trade from here helps your opponent."
        gain != null && material >= 2 -> "You won a ${Reasons.name(gain.second)} on move ${gain.first}. The rest of the game is about keeping it simple."
        castled == null && phase != Phase.ENDGAME && queensOff == null && yourKingOpen -> "You haven’t castled yet, so check what could open in the centre before you attack."
        bishopGone != null && phase == Phase.MIDDLEGAME -> {
            val lost = if (bishopGone.second) "dark" else "light"
            "You gave up your $lost-squared bishop on move ${bishopGone.first}, so keep an eye on the $lost squares."
        }
        queensOff != null && phase == Phase.MIDDLEGAME -> "Queens came off on move $queensOff, so your king can come toward the centre sooner."
        else -> null
    }

    /** The facts, for an AI coach to put into words. */
    fun facts(): List<String> = buildList {
        opening?.let { add("The opening was the $it.") }
        add("The game is in the ${phase.name.lowercase()}" + (ending?.let { " (${it.label})." } ?: "."))
        add(if (material == 0) "Material is level." else "The player is ${if (material > 0) "ahead" else "behind"} by ${kotlin.math.abs(material)} in material.")
        castled?.let { add("The player castled on move $it.") } ?: add("The player hasn't castled.")
        recall?.let(::add)
    }

    companion object {
        fun of(game: Game, player: Side): GameStory {
            var castled: Int? = null
            var queensOff: Int? = null
            var bishop: Pair<Int, Boolean>? = null
            var setback: Pair<Int, PieceType>? = null
            var gain: Pair<Int, PieceType>? = null
            // Material is compared only at rest: after the player's move and the answer to it.
            var rest = Board.material(game.positionAt(0), player)
            val taken = mutableListOf<Pair<PieceType, Boolean>>()
            game.moves.forEachIndexed { i, m ->
                val p = game.positionAt(i)
                val after = game.positionAt(i + 1)
                val n = p.fullmoveNumber
                if (p.sideToMove == player && p.isCastling(m)) castled = n
                p.capturedPiece(m)?.let { taken += it.type to (it.side != player) }
                if (queensOff == null && !Board.has(after, Side.WHITE, PieceType.QUEEN) && !Board.has(after, Side.BLACK, PieceType.QUEEN)) queensOff = n
                val settled = !p.isCapture(m) || after.legalMoves().none { it.to == m.to }
                if (settled) {
                    val now = Board.material(after, player)
                    if (now <= rest - 2) taken.filter { !it.second }.maxByOrNull { it.first.value }?.let { if (setback == null || it.first.value > setback!!.second.value) setback = n to it.first }
                    if (now >= rest + 2) taken.filter { it.second }.maxByOrNull { it.first.value }?.let { if (gain == null || it.first.value > gain!!.second.value) gain = n to it.first }
                    val mine = Board.squares(after, player, PieceType.BISHOP)
                    if (bishop == null && taken.any { it == PieceType.BISHOP to false } && taken.any { it == PieceType.KNIGHT to true } && mine.size == 1 && now in rest - 1..rest + 1) {
                        bishop = n to isLight(mine.single())
                    }
                    rest = now
                    taken.clear()
                }
            }
            val p = game.position
            val swing = if (p.sideToMove == player) 1 else -1
            // In the middle of an exchange, count the capture still to come.
            val pending = (game.moves.lastOrNull()?.takeIf { game.positionAt(game.plyCount - 1).isCapture(it) }?.let { Exchange.bestCapture(p, it.to) } ?: 0) * swing
            return GameStory(
                player = player,
                opening = Openings.of((0..game.plyCount).map(game::positionAt)).opening?.family,
                phase = GameReviewer.phase(p, game.plyCount),
                ending = Plans.ending(p),
                material = Board.material(p, player) + pending,
                castled = castled, queensOff = queensOff, bishopGone = bishop, setback = setback, gain = gain,
                yourKingOpen = isOpen(p, player), theirKingOpen = isOpen(p, player.opposite),
                passers = Board.passed(p, player).filter { Board.relRank(it, player) >= 3 },
            )
        }

        private fun isLight(sq: Int) = (Squares.file(sq) + Squares.rank(sq)) % 2 == 1

        /** Queens are on and the king has at most one pawn in front of it. */
        private fun isOpen(p: Position, side: Side) = Board.has(p, side.opposite, PieceType.QUEEN) && Board.shield(p, side) <= 1

        /** What changed between two of the player's turns, most important first. */
        fun turn(before: GameStory?, now: GameStory): Turn? {
            before ?: return null
            return when {
                before.phase != Phase.ENDGAME && now.phase == Phase.ENDGAME -> Turn.ENDGAME
                now.material <= -2 && before.material > -2 -> Turn.BEHIND
                now.material >= 2 && before.material < 2 -> Turn.AHEAD
                before.phase == Phase.OPENING && now.phase == Phase.MIDDLEGAME -> Turn.OUT_OF_OPENING
                now.phase == Phase.MIDDLEGAME && now.yourKingOpen && !before.yourKingOpen -> Turn.YOUR_KING_OPEN
                now.phase == Phase.MIDDLEGAME && now.theirKingOpen && !before.theirKingOpen -> Turn.THEIR_KING_OPEN
                now.passers.size > before.passers.size -> Turn.NEW_PASSER
                else -> null
            }
        }
    }
}
