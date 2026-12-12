package app.chessmind.chess

enum class GameResult(val pgn: String) {
    WHITE_WINS("1-0"), BLACK_WINS("0-1"), DRAW("1/2-1/2");

    companion object {
        fun winner(side: Side): GameResult = if (side == Side.WHITE) WHITE_WINS else BLACK_WINS
    }
}

/** How a game ended, or [Ongoing]. Only rules decided by the board are here; resignation, timeout etc. are recorded by callers. */
sealed interface GameStatus {
    data object Ongoing : GameStatus
    data class Checkmate(val winner: Side) : GameStatus
    data object Stalemate : GameStatus
    data object InsufficientMaterial : GameStatus
    /** Automatic draw: the same position occurred five times (FIDE 9.6.1). */
    data object FivefoldRepetition : GameStatus
    /** Automatic draw: 75 moves by each side without a capture or pawn move (FIDE 9.6.2). */
    data object SeventyFiveMoveRule : GameStatus

    val isOver: Boolean get() = this != Ongoing

    val result: GameResult?
        get() = when (this) {
            Ongoing -> null
            is Checkmate -> GameResult.winner(winner)
            else -> GameResult.DRAW
        }
}

/**
 * An immutable game: a start position plus the moves played. Every [play] returns a new [Game],
 * which makes it safe to hold in UI state.
 */
class Game private constructor(
    val startPosition: Position,
    val moves: List<Move>,
    private val positions: List<Position>,
) {
    constructor(start: Position = Position.START) : this(start, emptyList(), listOf(start))

    val position: Position get() = positions.last()
    val sideToMove: Side get() = position.sideToMove
    val plyCount: Int get() = moves.size
    val lastMove: Move? get() = moves.lastOrNull()

    /** Position before ply [index] (0-based), or the current position for index == plyCount. */
    fun positionAt(ply: Int): Position = positions[ply]

    fun play(move: Move): Game {
        if (status.isOver) throw IllegalMoveException("The game is over")
        val next = position.play(move)
        return Game(startPosition, moves + move, positions + next)
    }

    fun play(san: String): Game = play(San.parse(position, san))

    /** Removes the last [plies] moves. Used for coached-game takebacks. */
    fun undo(plies: Int = 1): Game {
        require(plies in 0..moves.size) { "Cannot undo $plies plies" }
        if (plies == 0) return this
        return Game(startPosition, moves.dropLast(plies), positions.dropLast(plies))
    }

    val status: GameStatus by lazy {
        val p = position
        when {
            p.legalMoves().isEmpty() -> if (p.isInCheck()) GameStatus.Checkmate(p.sideToMove.opposite) else GameStatus.Stalemate
            p.isInsufficientMaterial() -> GameStatus.InsufficientMaterial
            repetitionCount() >= 5 -> GameStatus.FivefoldRepetition
            p.halfmoveClock >= 150 -> GameStatus.SeventyFiveMoveRule
            else -> GameStatus.Ongoing
        }
    }

    /** A draw the player to move may claim: threefold repetition (FIDE 9.2). */
    val canClaimThreefold: Boolean get() = !status.isOver && repetitionCount() >= 3

    /** A draw the player to move may claim: 50 moves without capture or pawn move (FIDE 9.3). */
    val canClaimFiftyMoves: Boolean get() = !status.isOver && position.halfmoveClock >= 100

    /** How many times the current position has occurred, counting only positions since the last irreversible move. */
    fun repetitionCount(): Int {
        val key = position.repetitionKey()
        val window = position.halfmoveClock.coerceAtMost(positions.size - 1)
        var count = 0
        // Same side to move occurs every 2 plies.
        var i = positions.size - 1
        while (i >= positions.size - 1 - window) {
            if (positions[i].repetitionKey() == key) count++
            i -= 2
        }
        return count
    }

    /** SAN for every move, in order. */
    fun sanMoves(): List<String> = moves.mapIndexed { i, m -> San.of(positions[i], m) }

    companion object {
        fun fromUciMoves(uciMoves: List<String>, start: Position = Position.START): Game =
            uciMoves.fold(Game(start)) { g, uci -> g.play(Move.fromUci(uci)) }

        fun fromSanMoves(sanMoves: List<String>, start: Position = Position.START): Game =
            sanMoves.fold(Game(start)) { g, san -> g.play(san) }
    }
}
