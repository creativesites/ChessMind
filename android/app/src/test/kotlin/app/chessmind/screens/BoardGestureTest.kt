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
import androidx.compose.runtime.CompositionLocalProvider
import app.chessmind.board.Board2D
import app.chessmind.board.Board2DStats
import app.chessmind.board.BoardSound
import app.chessmind.board.BoardSounds
import app.chessmind.board.BoardSettings
import app.chessmind.board.LocalBoardSettings
import app.chessmind.board.LocalBoardSounds
import app.chessmind.model.MotionProfile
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
    private val heard = mutableListOf<BoardSound>()

    /** [accept] false: the parent records the move but doesn't play it (like a Think it through candidate). */
    private fun board(accept: Boolean = true, settings: BoardSettings = BoardSettings()) {
        compose.setContent {
            ChessMindTheme {
                Box(Modifier.size(400.dp).testTag("board")) {
                    CompositionLocalProvider(LocalBoardSounds provides BoardSounds { heard += it }, LocalBoardSettings provides settings) {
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
    }

    /** Centre of a square on the framed board: the grid sits inside a frame of 5% of the board's width. */
    private fun center(square: String, width: Float): Offset {
        val sq = Squares.parse(square)
        val margin = width * 0.05f
        val cell = (width - 2 * margin) / 8
        return Offset(margin + (Squares.file(sq) + 0.5f) * cell, margin + (7 - Squares.rank(sq) + 0.5f) * cell)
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
    fun `with piece movement off, a tapped move is on its square at once`() {
        board(settings = BoardSettings(motion = MotionProfile.OFF))
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag("board").performTouchInput { click(center("g1", width.toFloat())) }
        compose.mainClock.advanceTimeByFrame()
        compose.onNodeWithTag("board").performTouchInput { click(center("f3", width.toFloat())) }
        compose.mainClock.advanceTimeBy(50)
        assertEquals(listOf("g1f3"), reported)
        snapshot("board_motion_off")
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

    @Test
    fun `a piece in motion never recomposes the board`() {
        board()
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        // Dragging: picking the piece up composes once; following the finger doesn't.
        compose.onNodeWithTag("board").performTouchInput { down(center("e2", width.toFloat())) }
        compose.mainClock.advanceTimeByFrame()
        compose.onNodeWithTag("board").performTouchInput { moveTo(center("e3", width.toFloat())) }
        compose.mainClock.advanceTimeBy(200)
        val lifted = Board2DStats.compositions
        repeat(30) { i ->
            compose.onNodeWithTag("board").performTouchInput { moveTo(center("e3", width.toFloat()) + Offset(i * 3f, -i * 4f)) }
            compose.mainClock.advanceTimeByFrame()
        }
        assertEquals("compositions while dragging", lifted, Board2DStats.compositions)
        compose.onNodeWithTag("board").performTouchInput { moveTo(center("e4", width.toFloat())); up() }
        compose.mainClock.advanceTimeBy(600)

        // The opponent's move slides in over ~15 frames with a handful of compositions at most (start and end).
        val atRest = Board2DStats.compositions
        position = position.play("e7e5")
        last = app.chessmind.chess.Move.fromUci("e7e5")
        repeat(20) { compose.mainClock.advanceTimeByFrame() }
        val during = Board2DStats.compositions - atRest
        assertTrue("compositions during a slide: $during", during <= 4)
    }

    @Test
    fun `each move sounds once, when it lands`() {
        position = Position.fromFen("rnbqkbnr/ppp1pppp/8/3p4/4P3/8/PPPP1PPP/RNBQKBNR w KQkq - 0 2")
        board()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag("board").performTouchInput {
            down(center("e4", width.toFloat()))
            moveTo(center("d5", width.toFloat()))
            up()
        }
        compose.mainClock.advanceTimeByFrame()
        assertTrue("no sound before the piece lands: $heard", heard.isEmpty())
        compose.mainClock.advanceTimeBy(600)
        assertEquals(listOf(BoardSound.Capture), heard)
        // The opponent recaptures: the sound comes as its queen arrives, not when the move starts.
        position = position.play("d8d5")
        last = app.chessmind.chess.Move.fromUci("d8d5")
        compose.mainClock.advanceTimeByFrame()
        assertEquals(1, heard.size)
        compose.mainClock.advanceTimeBy(600)
        assertEquals(listOf(BoardSound.Capture, BoardSound.Capture), heard)
    }
}
