package app.chessmind.model

/** Onboarding O2: "How do you know chess?" */
enum class Experience(val title: String, val subtitle: String) {
    LEARNING("Just learning", "I know how the pieces move"),
    CASUAL("Casual player", "Games with friends and family"),
    ONLINE("I play online", "I have a rating somewhere"),
    CLUB("Club or tournament", "Rated over-the-board games"),
}

/** Starting rating estimate (DATA_MODEL.md §5: new pools start at the seed rating). */
object RatingSeed {
    const val DEFAULT_ONLINE = 1150
    private const val ONLINE_DISCOUNT = 0.95
    private val PLAUSIBLE_ONLINE = 301..2999

    fun estimate(experience: Experience, onlineRating: Int? = null): Int = when (experience) {
        Experience.LEARNING -> 650
        Experience.CASUAL -> 900
        Experience.CLUB -> 1450
        Experience.ONLINE ->
            if (onlineRating != null && onlineRating in PLAUSIBLE_ONLINE) {
                (Math.round(onlineRating * ONLINE_DISCOUNT / 10.0) * 10).toInt()
            } else {
                DEFAULT_ONLINE
            }
    }
}
