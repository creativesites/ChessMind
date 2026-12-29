package app.chessmind.feature.match

import app.chessmind.model.MatchSetup
import kotlinx.serialization.Serializable

/** A match against an AI opponent: either a new game from a setup, or a saved game to resume ([resumeId]). */
@Serializable
data class MatchRoute(
    val opponentId: String,
    val coachLevel: String = "GUIDED",
    val baseMinutes: Int = 15,
    val incrementSeconds: Int = 10,
    /** WHITE, BLACK or RANDOM. */
    val side: String = "WHITE",
    val resumeId: String? = null,
    /** An opening lesson to start with. */
    val lessonId: String? = null,
) {
    companion object {
        fun from(setup: MatchSetup) = MatchRoute(
            opponentId = setup.opponentId,
            coachLevel = setup.coachLevel.name,
            baseMinutes = setup.timeControl.baseMinutes,
            incrementSeconds = setup.timeControl.incrementSeconds,
            side = setup.side.name,
            lessonId = setup.lessonId,
        )

        fun resume(opponentId: String, gameId: String) = MatchRoute(opponentId = opponentId, resumeId = gameId)
    }
}
