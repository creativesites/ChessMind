package app.chessmind.screens

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import app.chessmind.board.Board2D
import app.chessmind.chess.Move
import app.chessmind.chess.Position
import app.chessmind.chess.Side
import app.chessmind.chess.Squares
import app.chessmind.designsystem.ChessMindTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Real touch input on the 2D board: drag, tap-tap, illegal drops and a parent that doesn't take the move. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, qualifiers = "w400dp-h860dp-xxhdpi")
class BoardGestureTest {
    @get:Rule val compose = createComposeRule()

    private var position by mutableStateOf(Position.START)
    private var last by mutableStateOf<Move?>(null)
    private val reported = mutableListOf<String>()

    /** [accept] false: the parent records the move but doesn't play it (like a Think it through candidate). */
    private fun board(accept: Boolean = true) {
        compose.setContent {
            ChessMindTheme {
                Box(Modifier.size(400.dp).testTag("board")) {
                    Board2D(
                        position = position,
                        lastMove = last,
                        movableSide = Side.WHITE,
                        onMove = { m ->
                            reported += m.uci()
                            if (accept) {
                                position = position.play(m)
                                last = m
                            }
                        },
                    )
                }
            }
        }
    }

    private fun center(square: String, width: Float): Offset {
        val sq = Squares.parse(square)
        val cell = width / 8
        return Offset((Squares.file(sq) + 0.5f) * cell, (7 - Squares.rank(sq) + 0.5f) * cell)
    }

    private fun snapshot(name: String) {
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        val dir = File("build/screens").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun `dragging a piece plays the move on release`() {
        board()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag("board").performTouchInput {
            down(center("e2", width.toFloat()))
            moveTo(center("e3", width.toFloat()))
        }
        compose.mainClock.advanceTimeBy(120)
        snapshot("board_drag_mid")
        assertTrue("nothing is played while the piece is in hand", reported.isEmpty())
        compose.onNodeWithTag("board").performTouchInput {
            moveTo(center("e4", width.toFloat()))
            up()
        }
        compose.mainClock.advanceTimeBy(500)
        assertEquals(listOf("e2e4"), reported)
        assertEquals(Side.BLACK, position.sideToMove)
        snapshot("board_drag_done")
    }

    @Test
    fun `tap a piece, then tap its target`() {
        board()
        compose.onNodeWithTag("board").performTouchInput { click(center("g1", width.toFloat())) }
        compose.onNodeWithTag("board").performTouchInput { click(center("f3", width.toFloat())) }
        compose.waitForIdle()
        assertEquals(listOf("g1f3"), reported)
    }

    @Test
    fun `an illegal drop or a tap on the same piece plays nothing`() {
        board()
        compose.onNodeWithTag("board").performTouchInput {
            down(center("e2", width.toFloat()))
            moveTo(center("e5", width.toFloat()))
            up()
        }
        compose.onNodeWithTag("board").performTouchInput { click(center("d2", width.toFloat())) }
        compose.onNodeWithTag("board").performTouchInput { click(center("d2", width.toFloat())) }
        compose.onNodeWithTag("board").performTouchInput { click(center("d4", width.toFloat())) } // d2 was deselected
        compose.waitForIdle()
        assertTrue(reported.toString(), reported.isEmpty())
    }

    @Test
    fun `a move the parent records but doesn't play goes back to its square`() {
        board(accept = false)
        compose.onNodeWithTag("board").performTouchInput {
            down(center("d2", width.toFloat()))
            moveTo(center("d4", width.toFloat()))
            up()
        }
        compose.mainClock.advanceTimeBy(1_500)
        assertEquals(listOf("d2d4"), reported)
        // The board is still usable: the same pawn can be moved again.
        compose.onNodeWithTag("board").performTouchInput {
            down(center("d2", width.toFloat()))
            moveTo(center("d3", width.toFloat()))
            up()
        }
        compose.mainClock.advanceTimeBy(500)
        assertEquals(listOf("d2d4", "d2d3"), reported)
        snapshot("board_returned")
    }
}
