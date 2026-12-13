package app.chessmind.board

import app.chessmind.chess.Squares
import app.chessmind.model.MotionProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BoardMotionTest {
    private fun sq(name: String) = Squares.parse(name)

    @Test
    fun `travel grows gently with distance`() {
        val step = BoardMotion.travelMs(300, MotionProfile.NATURAL, sq("e2"), sq("e3"))
        val long = BoardMotion.travelMs(300, MotionProfile.NATURAL, sq("a1"), sq("h8"))
        assertEquals(300, step)
        assertTrue("long moves take longer", long > step)
        assertTrue("but not in proportion to distance", long < step * 1.45)
    }

    @Test
    fun `profiles scale every timing, and off places pieces at once`() {
        val natural = BoardMotion.travelMs(300, MotionProfile.NATURAL, sq("g1"), sq("f3"))
        assertTrue(BoardMotion.travelMs(300, MotionProfile.RELAXED, sq("g1"), sq("f3")) > natural)
        assertTrue(BoardMotion.travelMs(300, MotionProfile.FAST, sq("g1"), sq("f3")) < natural / 2 + 10)
        assertEquals(0, BoardMotion.travelMs(300, MotionProfile.OFF, sq("g1"), sq("f3")))
        assertEquals(0, BoardMotion.ms(150, MotionProfile.OFF))
        assertEquals(150, BoardMotion.ms(150, MotionProfile.NATURAL))
    }
}
