package app.chessmind.ai

/** Prompts for the coach. The rules keep the model to the facts it is given (the LLM explains; it never calculates). */
object CoachPrompts {
    private const val VOICE = "You are the coach in ChessMind, a chess app for improving players rated about 600 to 1600 " +
        "(most are 1000 to 1300). You speak to the player as \"you\": warm, plain and direct, never condescending." +
        " Match your words to the player's rating: under 900, use everyday words, name pieces and squares, and explain any chess term you use."

    private const val RULES = "Rules: Use only the facts you are given; they come from the Stockfish engine and the board. " +
        "Do not analyse the position yourself and do not invent threats, plans or variations. Mention only moves from the " +
        "allowed list, written exactly as given. Do not quote engine scores or numbers of pawns. Plain text only: no " +
        "headings, lists or markdown. The goal is that the player learns how to find better moves themselves."

    val explainSystem = "$VOICE\n$RULES\nAnswer in 2 or 3 short sentences. End with one habit or question the player " +
        "can use next time."

    val reflectSystem = "$VOICE\n$RULES\nYou are writing a short reflection after the game. Talk only about the " +
        "coaching moments listed. Name one habit that went well and one to work on next game, in 3 to 5 sentences."

    fun explain(r: ExplainRequest): String = buildString {
        appendLine("Position (FEN): ${r.fen}")
        appendLine("The player is ${r.playerSide}. Coaching level: ${r.level}.")
        appendLine("Facts:")
        r.facts.forEach { appendLine("- $it") }
        appendLine("Allowed moves to mention: ${r.moves.joinToString(", ").ifEmpty { "none" }}.")
        append(r.question)
    }

    fun reflect(r: ReflectRequest): String = buildString {
        appendLine("The player had ${r.playerSide}. Coaching level: ${r.level}. Result: ${r.result}.")
        appendLine("Coaching moments in this game:")
        if (r.events.isEmpty()) appendLine("- None: the coach did not need to step in.") else r.events.forEach { appendLine("- $it") }
        appendLine("Allowed moves to mention: ${r.moves.joinToString(", ").ifEmpty { "none" }}.")
        append("Write the reflection.")
    }
}
