package app.chessmind.engine

import app.chessmind.chess.Game
import app.chessmind.chess.bot.SearchLimits

/**
 * The app's single door to a chess engine (CHESS_ENGINE_ARCHITECTURE.md §3). On device this is Stockfish in its own
 * process; the server-side gateway for rated games arrives with the backend engine service.
 */
interface EngineGateway {
    /** Analyses the current position of [game]. Throws [EngineUnavailableException] if no engine can run. */
    suspend fun analyse(game: Game, limits: SearchLimits): EngineAnalysis

    /** Clears engine state between games. */
    suspend fun newGame()
}
