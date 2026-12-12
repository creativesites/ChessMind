package app.chessmind.chess

/** Minimal PGN export for game export (S0 "Export my games"). Import is not needed in M1. */
object Pgn {

    fun export(game: Game, tags: Map<String, String> = emptyMap(), result: GameResult? = game.status.result): String {
        val resultText = result?.pgn ?: "*"
        val allTags = LinkedHashMap<String, String>().apply {
            put("Event", tags["Event"] ?: "ChessMind game")
            put("Site", tags["Site"] ?: "ChessMind")
            put("Date", tags["Date"] ?: "????.??.??")
            put("Round", tags["Round"] ?: "-")
            put("White", tags["White"] ?: "?")
            put("Black", tags["Black"] ?: "?")
            put("Result", resultText)
            tags.forEach { (k, v) -> if (k !in this) put(k, v) }
            if (game.startPosition != Position.START) {
                put("SetUp", "1")
                put("FEN", game.startPosition.toFen())
            }
        }
        val header = allTags.entries.joinToString("\n") { (k, v) -> "[$k \"${v.replace("\\", "\\\\").replace("\"", "\\\"")}\"]" }

        val start = game.startPosition
        val sans = game.sanMoves()
        val tokens = ArrayList<String>()
        sans.forEachIndexed { i, san ->
            val whiteMoves = (start.sideToMove == Side.WHITE) == (i % 2 == 0)
            val moveNumber = start.fullmoveNumber + (i + if (start.sideToMove == Side.BLACK) 1 else 0) / 2
            when {
                whiteMoves -> tokens += "$moveNumber. $san"
                i == 0 -> tokens += "$moveNumber... $san"
                else -> tokens += san
            }
        }
        tokens += resultText
        return header + "\n\n" + wrap(tokens.joinToString(" "), 80) + "\n"
    }

    private fun wrap(text: String, width: Int): String {
        val lines = ArrayList<String>()
        var line = StringBuilder()
        for (word in text.split(' ')) {
            if (line.isNotEmpty() && line.length + 1 + word.length > width) {
                lines += line.toString()
                line = StringBuilder()
            }
            if (line.isNotEmpty()) line.append(' ')
            line.append(word)
        }
        if (line.isNotEmpty()) lines += line.toString()
        return lines.joinToString("\n")
    }
}
