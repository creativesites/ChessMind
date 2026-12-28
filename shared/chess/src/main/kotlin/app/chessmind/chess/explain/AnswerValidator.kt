package app.chessmind.chess.explain

/**
 * Checks a model answer before the player sees it (on the phone and in the gateway): no moves beyond the allowed list, no markdown, a sensible length.
 * Allowed moves come back bolded (`**Nf3**`) for the coach panel's markup.
 */
object AnswerValidator {
    /** Piece moves, pawn captures and castling. Bare squares ("d4") are ordinary words in an explanation. */
    private val moveToken = Regex("""(?<![A-Za-z0-9])(?:\.\.\.|…)?(O-O-O|O-O|[KQRBN][a-h]?[1-8]?x?[a-h][1-8]|[a-h]x[a-h][1-8](?:=[QRBN])?|[a-h][1-8]=[QRBN])[+#]?(?![A-Za-z0-9])""")

    sealed interface Verdict {
        data class Ok(val text: String) : Verdict
        data class Rejected(val reason: String) : Verdict
    }

    fun check(raw: String, allowed: Set<String>, maxChars: Int): Verdict {
        var text = raw.replace(Regex("""[*_#`>]+"""), "").replace(Regex("""\s+"""), " ").trim()
        if (text.isBlank()) return Verdict.Rejected("empty")
        val canonical = allowed.map(::canonical).toSet()
        for (m in moveToken.findAll(text)) {
            if (canonical(m.groupValues[1]) !in canonical) return Verdict.Rejected("mentions ${m.value}")
        }
        if (text.length > maxChars) {
            val cut = text.take(maxChars)
            text = cut.substring(0, (cut.lastIndexOf(". ").takeIf { it > maxChars / 2 }?.plus(1)) ?: cut.length).trim()
        }
        val bolded = moveToken.replace(text) { "**${it.value}**" }
        return Verdict.Ok(bolded)
    }

    private fun canonical(san: String) = san.trim().removePrefix("...").removePrefix("…").trimEnd('+', '#')
}
