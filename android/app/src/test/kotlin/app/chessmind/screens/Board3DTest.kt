package app.chessmind.screens

import android.app.Application
import android.content.Context
import android.view.TextureView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import app.chessmind.board3d.Board3D
import app.chessmind.board3d.MarkShape
import app.chessmind.board3d.Stage
import app.chessmind.board3d.StageFactory
import app.chessmind.board3d.StageFrame
import app.chessmind.board3d.mesh.ChessSet
import app.chessmind.chess.Move
import app.chessmind.chess.PieceType
import app.chessmind.chess.Position
import app.chessmind.chess.Side
import app.chessmind.chess.Squares
import app.chessmind.designsystem.ChessMindTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The 3D board's behaviour, with a recording stage in place of Filament: real touches at the points where squares
 * appear on screen, and the frames the renderer would draw.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, qualifiers = "w400dp-h860dp-xxhdpi")
class Board3DTest {
    @get:Rule val compose = createComposeRule()

    private var position by mutableStateOf(Position.START)
    private var last by mutableStateOf<Move?>(null)
    private val reported = mutableListOf<String>()

    private class Recorder : Stage {
        val frames = mutableListOf<StageFrame>()
        var destroyed = false
        override fun draw(frame: StageFrame) { frames += frame }
        override fun destroy() { destroyed = true }
    }

    private val recorder = Recorder()
    private var created = 0
    private val factory = object : StageFactory {
        override fun create(context: Context, view: TextureView, onFirstFrame: () -> Unit): Stage { created++; return recorder }
    }

    private fun board(movable: Side? = Side.WHITE, factory: StageFactory = this.factory) {
        compose.setContent {
            ChessMindTheme {
                Box(Modifier.size(400.dp, 460.dp).testTag("board")) {
                    Board3D(
                        position = position,
                        lastMove = last,
                        movableSide = movable,
                        onMove = { m ->
                            reported += m.uci()
                            position = position.play(m)
                            last = m
                        },
                        stageFactory = factory,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        // The set is built off the main thread before the first frame.
        if (factory === this.factory) compose.waitUntil(5_000) { recorder.frames.isNotEmpty() }
        compose.waitForIdle()
    }

    private fun at(square: String): Offset {
        val (x, y) = recorder.frames.last().camera.projectSquare(Squares.parse(square))!!
        return Offset(x, y)
    }

    @Test
    fun `the stage gets the whole set on the board`() {
        board()
        val f = recorder.frames.last()
        assertEquals(32, f.pieces.size)
        val king = f.pieces.single { it.type == PieceType.KING && it.side == Side.WHITE }
        val (x, z) = ChessSet.squareCentre(4, 0)
        assertEquals(x, king.x, 1e-4f)
        assertEquals(z, king.z, 1e-4f)
        assertEquals(ChessSet.TOP, king.y, 1e-4f)
    }

    @Test
    fun `dragging e2 to e4 plays e4`() {
        board()
        compose.onNodeWithTag("board").performTouchInput {
            down(at("e2"))
            moveTo((at("e2") + at("e4")) / 2f)
            moveTo(at("e4"))
            up()
        }
        compose.waitForIdle()
        assertEquals(listOf("e2e4"), reported)
    }

    @Test
    fun `tap a piece, see its moves, tap a square`() {
        board()
        compose.onNodeWithTag("board").performTouchInput { click(at("g1")) }
        compose.waitForIdle()
        val dots = recorder.frames.last().marks.filter { it.shape == MarkShape.Disc }
        assertEquals("f3 and h3", 2, dots.size)
        compose.onNodeWithTag("board").performTouchInput { click(at("f3")) }
        compose.waitForIdle()
        assertEquals(listOf("g1f3"), reported)
    }

    @Test
    fun `a dropped piece that isn't legal goes home`() {
        board()
        compose.onNodeWithTag("board").performTouchInput {
            down(at("e2"))
            moveTo(at("e3"))
            moveTo(at("e5"))
            up()
        }
        compose.waitForIdle()
        assertTrue(reported.isEmpty())
        val pawn = recorder.frames.last().pieces.filter { it.type == PieceType.PAWN && it.side == Side.WHITE }
        val (x, z) = ChessSet.squareCentre(4, 1)
        assertTrue(pawn.any { kotlin.math.abs(it.x - x) < 1e-3 && kotlin.math.abs(it.z - z) < 1e-3 && it.y == ChessSet.TOP })
    }

    @Test
    fun `the opponent's knight hops to its square`() {
        position = Position.START.play(Move.fromUci("e2e4"))
        board(movable = null)
        val reply = Move.fromUci("g8f6")
        val before = recorder.frames.size
        position = position.play(reply)
        last = reply
        compose.waitForIdle()
        val heights = recorder.frames.drop(before).map { f -> f.pieces.filter { it.type == PieceType.KNIGHT && it.side == Side.BLACK }.maxOf { it.y } }
        assertTrue("the knight rises over a meter-high arc (${heights.max()})", heights.max() > ChessSet.TOP + 1.0f)
        assertTrue("in several frames, not a jump", heights.count { it > ChessSet.TOP + 0.05f } >= 10)
        val landed = recorder.frames.last().pieces.filter { it.type == PieceType.KNIGHT && it.side == Side.BLACK }
        val (x, z) = ChessSet.squareCentre(Squares.file(Squares.parse("f6")), Squares.rank(Squares.parse("f6")))
        assertTrue(landed.any { kotlin.math.abs(it.x - x) < 1e-3 && kotlin.math.abs(it.z - z) < 1e-3 && it.y == ChessSet.TOP && it.squash == 1f })
    }

    @Test
    fun `a device without 3D gets the 2D board`() {
        val none = object : StageFactory {
            override fun supported(context: Context) = false
            override fun create(context: Context, view: TextureView, onFirstFrame: () -> Unit): Stage? { created++; return null }
        }
        board(factory = none)
        assertEquals(0, created)
        // The 2D board takes the same moves.
        compose.onNodeWithTag("board").performTouchInput {
            val cell = 400.dp.toPx() / 8
            val top = (460.dp.toPx() - 400.dp.toPx()) / 2
            down(Offset(4.5f * cell, top + 6.5f * cell))
            moveTo(Offset(4.5f * cell, top + 4.5f * cell))
            up()
        }
        compose.waitForIdle()
        assertEquals(listOf("e2e4"), reported)
    }

    @Test
    fun `leaving the screen releases the renderer`() {
        var shown by mutableStateOf(true)
        compose.setContent {
            if (shown) Board3D(position = position, stageFactory = factory, modifier = Modifier.size(300.dp))
        }
        compose.waitForIdle()
        assertFalse(recorder.destroyed)
        shown = false
        compose.waitForIdle()
        assertTrue(recorder.destroyed)
    }
}
