package app.chessmind.model

import org.junit.Assert.assertEquals
import org.junit.Test

class RatingSeedTest {
    @Test
    fun `fixed estimates per experience`() {
        assertEquals(650, RatingSeed.estimate(Experience.LEARNING))
        assertEquals(900, RatingSeed.estimate(Experience.CASUAL))
        assertEquals(1450, RatingSeed.estimate(Experience.CLUB))
    }

    @Test
    fun `online rating is discounted and rounded, implausible input falls back`() {
        assertEquals(1140, RatingSeed.estimate(Experience.ONLINE, 1200))
        assertEquals(1150, RatingSeed.estimate(Experience.ONLINE, null))
        assertEquals(1150, RatingSeed.estimate(Experience.ONLINE, 42))
        assertEquals(1150, RatingSeed.estimate(Experience.ONLINE, 5000))
    }

    @Test
    fun `nearest opponent`() {
        assertEquals("ada", Opponents.nearest(650).id)
        assertEquals("tomasz", Opponents.nearest(1184).id)
        assertEquals("iris", Opponents.nearest(1450).id)
    }

    @Test
    fun `shown name falls back to email`() {
        assertEquals("Dana", AuthUser("u", "dana@example.com", null, false, false).shownName)
        assertEquals("Dana K", AuthUser("u", "x@y.z", "Dana K", false, false).shownName)
    }
}
