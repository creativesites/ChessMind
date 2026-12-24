package app.chessmind.data

import app.chessmind.chess.Game
import app.chessmind.chess.GameResult
import app.chessmind.chess.GameStatus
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
    /** Versions ("play differently"): the game the family started from, the one this split off, and the moves they share. */
    val rootId: String? = null,
    val parentId: String? = null,
    val branchPly: Int? = null,
) {
    /** A replay from an earlier position. It is for learning, so it doesn't count in the player's results. */
    val isBranch: Boolean get() = parentId != null

    /** The same for a game and every version of it. */
    val familyId: String get() = rootId ?: id

    val versionLabel: String get() = branchPly?.let { "Version from move ${it / 2 + 1}" } ?: "Original"

    /** A new version that shares the first [ply] moves and goes on from there, without a clock. This game is kept. */
    fun branch(newId: String, ply: Int, now: Long): GameRecord = GameRecord(
        id = newId,
        opponentId = opponentId,
        playerSide = playerSide,
        startedAt = now,
        updatedAt = now,
        startFen = startFen,
        moves = moves.take(ply),
        coached = coached,
        coachLevel = coachLevel,
        botVersion = botVersion,
        rootId = familyId,
        parentId = id,
        branchPly = ply,
    )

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

/** Whether a new version can start after [ply] moves: an earlier position (or a finished game's) with a move left to play. */
fun Game.canBranchAt(ply: Int, finished: Boolean): Boolean =
    ply in 0..plyCount && (finished || ply < plyCount) && undo(plyCount - ply).status == GameStatus.Ongoing

/** Where "play from here" picks up for the move at [index]: before the player's own move, after the opponent's. */
fun Game.branchPoint(index: Int, player: Side): Int = if (positionAt(index).sideToMove == player) index else index + 1
