package app.chessmind.model

/** Clock settings. [baseMinutes] = 0 means untimed. */
data class TimeControl(val baseMinutes: Int, val incrementSeconds: Int) {
    val isUntimed: Boolean get() = baseMinutes == 0
    val label: String get() = if (isUntimed) "Untimed" else "$baseMinutes+$incrementSeconds"

    companion object {
        val UNTIMED = TimeControl(0, 0)
        /** The pre-game sheet's choices (prototype `#pClock`). */
        val CHOICES = listOf(UNTIMED, TimeControl(10, 5), TimeControl(15, 10), TimeControl(30, 0))
        val DEFAULT = TimeControl(15, 10)
    }
}

enum class SideChoice(val label: String) { WHITE("White"), RANDOM("Random"), BLACK("Black") }

/** Coached: coach on, hints and takebacks, unrated. Rated: server-run, no help (needs the backend, M4). */
enum class MatchMode(val label: String) { COACHED("Coached"), RATED("Rated") }

data class MatchSetup(
    val opponentId: String,
    val mode: MatchMode = MatchMode.COACHED,
    val coachLevel: CoachLevel = CoachLevel.GUIDED,
    val timeControl: TimeControl = TimeControl.DEFAULT,
    val side: SideChoice = SideChoice.WHITE,
    /** The opening lesson to play, by id; it decides the side. Null: just play. */
    val lessonId: String? = null,
)
