package app.chessmind.model

/** An AI opponent as presented to the player (docs/design/prototype-v3, OPP). Engine config arrives in M4. */
data class Opponent(
    val id: String,
    val name: String,
    val rating: Int,
    val style: String,
    val description: String,
    /** ARGB accent colour of the opponent's material. */
    val accent: Long,
    /** Attack, Tactics, Solidity, Patience on a 0–10 scale. */
    val traits: List<Int>,
    /** What this opponent has noticed about the player. Empty until they have played each other (M8). */
    val noticed: String?,
) {
    val firstName: String get() = name.substringBefore(' ')

    companion object {
        val TRAIT_LABELS = listOf("Attack", "Tactics", "Solidity", "Patience")
    }
}

object Opponents {
    val pip = Opponent(
        id = "pip", name = "Pip Sallow", rating = 500, style = "The Beginner",
        description = "Learning, like you. Grabs what looks shiny and often forgets what is behind.",
        accent = 0xFFFF9FC0, traits = listOf(4, 2, 2, 2), noticed = null,
    )
    val bea = Opponent(
        id = "bea", name = "Bea Marlow", rating = 800, style = "The Explorer",
        description = "Brings pieces out fast and goes looking for checks. Sometimes leaves one behind.",
        accent = 0xFF5FD3E6, traits = listOf(6, 4, 3, 3), noticed = null,
    )
    val ada = Opponent(
        id = "ada", name = "Ada Lindqvist", rating = 1100, style = "The Defender",
        description = "Builds fortresses and waits for you to overreach. Patience beats her; hurry and she counterattacks.",
        accent = 0xFF4FD1A1, traits = listOf(3, 5, 9, 8), noticed = null,
    )
    val elena = Opponent(
        id = "elena", name = "Elena Voss", rating = 1150, style = "The Strategist",
        description = "Quiet moves and long plans. She squeezes with pawn structure rather than tricks.",
        accent = 0xFFA9C2EE, traits = listOf(4, 6, 8, 9), noticed = null,
    )
    val tomasz = Opponent(
        id = "tomasz", name = "Tomasz Král", rating = 1200, style = "The Tactician",
        description = "Hunts for forks, pins and loose pieces on every single move.",
        accent = 0xFFE6C27A, traits = listOf(6, 9, 5, 5), noticed = null,
    )
    val marco = Opponent(
        id = "marco", name = "Marco Reyes", rating = 1250, style = "The Aggressor",
        description = "Throws pawns at your king early and dares you to defend accurately under pressure.",
        accent = 0xFFFF7D5C, traits = listOf(9, 7, 3, 4), noticed = null,
    )
    val iris = Opponent(
        id = "iris", name = "Iris Okafor", rating = 1300, style = "The Creative",
        description = "Unusual but sound ideas that pull you out of familiar patterns.",
        accent = 0xFFC3B4FF, traits = listOf(7, 7, 6, 6), noticed = null,
    )

    /** Ordered by rating, as in the Play gallery. */
    val all: List<Opponent> = listOf(pip, bea, ada, elena, tomasz, marco, iris)

    fun byId(id: String): Opponent? = all.firstOrNull { it.id == id }

    /** The opponent nearest to [rating], for the Home "Next challenge" card. */
    fun nearest(rating: Int): Opponent = all.minBy { kotlin.math.abs(it.rating - rating) }
}
