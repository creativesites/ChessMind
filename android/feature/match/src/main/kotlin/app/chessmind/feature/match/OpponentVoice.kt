package app.chessmind.feature.match

import app.chessmind.data.GameRecord.Outcome

/** What each opponent says when a game ends (prototype QUOTES, plus draws). */
internal object OpponentVoice {
    private val lines = mapOf(
        "marco" to Triple(
            "You held off my attack. I’ll remember that.",
            "You defended well early. Next time I’m coming for your king sooner.",
            "A draw? I had you on the ropes. Again.",
        ),
        "pip" to Triple(
            "You got me! Show me how you did that?",
            "I won? I actually won!",
            "Nobody won. We both learned something.",
        ),
        "bea" to Triple(
            "Good game. I went exploring a bit too far.",
            "Found one! Check your pieces next time.",
            "All square. Another go?",
        ),
        "ada" to Triple(
            "You found a way through. Well played.",
            "Patience wins. You almost had it.",
            "Neither of us cracked. I respect that.",
        ),
        "elena" to Triple(
            "Clean plan. I didn’t see it coming.",
            "Your bishops never got going. Watch those pawn chains.",
            "Balanced to the end. Let’s see who plans better next time.",
        ),
        "tomasz" to Triple(
            "No loose pieces today. Impressive.",
            "Loose pieces. You know they’re my favourite.",
            "Nothing hanging on either side. Rare.",
        ),
        "iris" to Triple(
            "You weren’t fooled. I like that.",
            "Unusual, wasn’t it? Come back for another.",
            "A strange game. My favourite kind.",
        ),
    )

    /** [outcome] is the player's. */
    fun line(opponentId: String, outcome: Outcome): String {
        val t = lines[opponentId] ?: return ""
        return when (outcome) {
            Outcome.WIN -> t.first
            Outcome.LOSS -> t.second
            Outcome.DRAW -> t.third
        }
    }
}
