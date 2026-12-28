package app.chessmind.data

import app.chessmind.chess.Game
import app.chessmind.chess.GameResult
import app.chessmind.chess.Position
import app.chessmind.chess.Side
import kotlinx.serialization.Serializable

/** Why a game ended. Board-decided endings mirror [app.chessmind.chess.GameStatus]; the rest are player or clock events. */
enum class Termination(val phrase: String) {
    CHECKMATE("checkmate"),
    RESIGNATION("resignation"),
    TIMEOUT("time"),
    STALEMATE("stalemate"),
    INSUFFICIENT_MATERIAL("insufficient material"),
    THREEFOLD_REPETITION("repetition"),
    FIVEFOLD_REPETITION("repetition"),
    FIFTY_MOVES("the 50-move rule"),
    SEVENTY_FIVE_MOVES("the 75-move rule"),
    AGREEMENT("agreement"),
    TIMEOUT_VS_INSUFFICIENT("time, with no mating material"),
}

/**
 * A game against an AI opponent, stored on the device. One record per game; it is rewritten as the game goes on so a
 * game left mid-way can be resumed.
 */
@Serializable
data class GameRecord(
    val id: String,
    val opponentId: String,
    /** "w" or "b". */
    val playerSide: String,
    val startedAt: Long,
    val updatedAt: Long,
    val startFen: String = Position.START_FEN,
    /** UCI moves from [startFen]. */
    val moves: List<String> = emptyList(),
    /** PGN result ("1-0", "0-1", "1/2-1/2"); null while the game is unfinished. */
    val result: String? = null,
    val termination: Termination? = null,
    val baseMinutes: Int = 0,
    val incrementSeconds: Int = 0,
    val whiteClockMs: Long? = null,
    val blackClockMs: Long? = null,
    val coached: Boolean = true,
    val coachLevel: String = "GUIDED",
    val hints: Int = 0,
    val takebacks: Int = 0,
    /** Think Before You Move: moves the coach paused on, and what the player did about them. */
    val heldMoves: Int = 0,
    val reconsidered: Int = 0,
    val playedAnyway: Int = 0,
    /** Critical moments worked through with the Scan / Candidates / Check routine. */
    val thinkThroughs: Int = 0,
    /** Bot config version, so results can be tied to the strength that produced them (calibration, §7). */
    val botVersion: Int = 0,
    /** The opening lesson still being played in this game ([app.chessmind.chess.opening.Lessons]), so it goes on after a break. */
    val lesson: String? = null,
) {
    val isFinished: Boolean get() = result != null
    val side: Side get() = if (playerSide == "b") Side.BLACK else Side.WHITE

    val gameResult: GameResult? get() = GameResult.entries.firstOrNull { it.pgn == result }

    /** Win, loss or draw from the player's side; null if unfinished. */
    val outcome: Outcome?
        get() = when (gameResult) {
            null -> null
            GameResult.DRAW -> Outcome.DRAW
            GameResult.winner(side) -> Outcome.WIN
            else -> Outcome.LOSS
        }

    fun toGame(): Game = Game.fromUciMoves(moves, Position.fromFen(startFen))

    enum class Outcome { WIN, LOSS, DRAW }
}
