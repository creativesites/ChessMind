package app.chessmind.chess.bot

/**
 * How a bot leans when several moves are about equally good. Weights are roughly -1..1. Style is converted into at most
 * [BotConfig.styleWeightCp] centipawns, so it re-ranks plausible moves but cannot make the bot much stronger or weaker
 * (CHESS_ENGINE_ARCHITECTURE.md §4.2).
 */
data class BotStyle(
    /** Checks, moves toward the enemy king, pawn storms. */
    val aggression: Double = 0.0,
    /** Captures and checks of any kind. */
    val forcing: Double = 0.0,
    /** Castling, retreating loose pieces, trading. */
    val solidity: Double = 0.0,
    /** Non-forcing manoeuvres and development. */
    val quiet: Double = 0.0,
    /** Good moves that are not the engine's first choice. */
    val originality: Double = 0.0,
)

/** Engine work for one bot move. The search stops at whichever limit comes first. */
data class SearchLimits(val multiPv: Int, val depth: Int, val movetimeMs: Long)

/**
 * A bot's playing strength and character. The interim "softmax over centipawn loss" policy (option C in
 * CHESS_ENGINE_ARCHITECTURE.md §4.1); a Maia-like human-move model replaces it later.
 *
 * Ratings are **targets, not calibrated results**: they become advertised ratings only after the calibration pipeline
 * (§7) passes for this [version].
 */
data class BotConfig(
    val id: String,
    val version: Int,
    val targetRating: Int,
    /** Softmax temperature in centipawns. Higher means more, and larger, inaccuracies. */
    val temperatureCp: Double,
    /** Temperature for the first moves, so openings vary between games. */
    val openingTemperatureCp: Double,
    /** Moves losing more than this are never chosen, outside a blunder. */
    val blunderCapCp: Int,
    /** Chance per move of a human-style lapse: a wider cap and a hotter softmax for that one move. */
    val blunderChance: Double,
    /** Chance of overlooking a mate in one. */
    val missMateInOneChance: Double,
    val style: BotStyle,
    val styleWeightCp: Double,
    val search: SearchLimits,
) {
    companion object {
        private val SEARCH = SearchLimits(multiPv = 8, depth = 10, movetimeMs = 700)

        /** The five launch personalities. Version 0 = uncalibrated starting values. */
        // The two gentle ones see less far and choose among many more moves, so they give things away as beginners do.
        val beginner = BotConfig(
            id = "pip", version = 0, targetRating = 500,
            temperatureCp = 320.0, openingTemperatureCp = 170.0, blunderCapCp = 900, blunderChance = 0.2,
            missMateInOneChance = 0.6,
            style = BotStyle(forcing = 0.4, originality = 0.5),
            styleWeightCp = 60.0, search = SearchLimits(multiPv = 24, depth = 4, movetimeMs = 350),
        )
        val explorer = BotConfig(
            id = "bea", version = 0, targetRating = 800,
            temperatureCp = 190.0, openingTemperatureCp = 80.0, blunderCapCp = 650, blunderChance = 0.11,
            missMateInOneChance = 0.35,
            style = BotStyle(aggression = 0.4, originality = 0.3),
            styleWeightCp = 45.0, search = SearchLimits(multiPv = 16, depth = 6, movetimeMs = 450),
        )
        val defender = BotConfig(
            id = "ada", version = 0, targetRating = 1100,
            temperatureCp = 115.0, openingTemperatureCp = 40.0, blunderCapCp = 460, blunderChance = 0.05,
            missMateInOneChance = 0.15,
            style = BotStyle(solidity = 1.0, aggression = -0.5, quiet = 0.3),
            styleWeightCp = 35.0, search = SEARCH,
        )
        val strategist = BotConfig(
            id = "elena", version = 0, targetRating = 1150,
            temperatureCp = 105.0, openingTemperatureCp = 35.0, blunderCapCp = 430, blunderChance = 0.045,
            missMateInOneChance = 0.12,
            style = BotStyle(quiet = 1.0, solidity = 0.4, forcing = -0.3),
            styleWeightCp = 35.0, search = SEARCH,
        )
        val tactician = BotConfig(
            id = "tomasz", version = 0, targetRating = 1200,
            temperatureCp = 92.0, openingTemperatureCp = 35.0, blunderCapCp = 390, blunderChance = 0.04,
            missMateInOneChance = 0.08,
            style = BotStyle(forcing = 1.0, aggression = 0.3),
            styleWeightCp = 35.0, search = SEARCH,
        )
        val aggressor = BotConfig(
            id = "marco", version = 0, targetRating = 1250,
            temperatureCp = 82.0, openingTemperatureCp = 35.0, blunderCapCp = 360, blunderChance = 0.035,
            missMateInOneChance = 0.06,
            style = BotStyle(aggression = 1.0, forcing = 0.4, solidity = -0.5),
            styleWeightCp = 40.0, search = SEARCH,
        )
        val creative = BotConfig(
            id = "iris", version = 0, targetRating = 1300,
            temperatureCp = 72.0, openingTemperatureCp = 45.0, blunderCapCp = 330, blunderChance = 0.03,
            missMateInOneChance = 0.05,
            style = BotStyle(originality = 1.0, quiet = 0.3),
            styleWeightCp = 35.0, search = SEARCH,
        )

        val all: List<BotConfig> = listOf(beginner, explorer, defender, strategist, tactician, aggressor, creative)

        fun byId(id: String): BotConfig? = all.firstOrNull { it.id == id }
    }
}
