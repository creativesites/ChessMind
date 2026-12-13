package app.chessmind.board3d

import app.chessmind.chess.PieceType
import app.chessmind.chess.Side
import app.chessmind.chess.Squares
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StageCameraTest {
    private val cam = StageCamera(1080, 1250)

    @Test
    fun `the board fills the width and sits inside the view`() {
        val corners = listOf(-4.75 to -4.75, 4.75 to -4.75, -4.75 to 4.75, 4.75 to 4.75).map { (x, z) -> cam.project(x, 0.0, z)!! }
        val xs = corners.map { it.first }
        val ys = corners.map { it.second }
        assertTrue("fills the width: ${xs.min()}..${xs.max()}", xs.min() > -30 && xs.max() < 1110 && xs.max() - xs.min() > 1000)
        assertTrue("inside vertically: ${ys.min()}..${ys.max()}", ys.min() >= -1 && ys.max() <= 1251)
        // Perspective: the near edge is wider than the far edge.
        assertTrue(corners[3].first - corners[2].first > corners[1].first - corners[0].first)
        if (System.getenv("CHESSMIND_PRINT_CAMERA") != null) {
            println("eye=${cam.eye.toList()} up=${cam.upVector.toList()} shift=${cam.shift} distance=${cam.distance}")
        }
    }

    @Test
    fun `white's first rank is nearest for White and farthest for Black`() {
        val e1 = cam.projectSquare(Squares.parse("e1"))!!
        val e8 = cam.projectSquare(Squares.parse("e8"))!!
        assertTrue(e1.second > e8.second)
        val black = StageCamera(1080, 1250, orientation = Side.BLACK)
        assertTrue(black.projectSquare(Squares.parse("e1"))!!.second < black.projectSquare(Squares.parse("e8"))!!.second)
        // a-file on the left for White, on the right for Black.
        assertTrue(cam.projectSquare(Squares.parse("a4"))!!.first < cam.projectSquare(Squares.parse("h4"))!!.first)
        assertTrue(black.projectSquare(Squares.parse("a4"))!!.first > black.projectSquare(Squares.parse("h4"))!!.first)
    }

    @Test
    fun `a tap on a square's centre finds that square, both ways round`() {
        for (c in listOf(cam, StageCamera(1080, 1250, orientation = Side.BLACK), StageCamera(720, 1400))) {
            for (sq in 0 until 64) {
                val (x, y) = c.projectSquare(sq)!!
                assertEquals(Squares.name(sq), sq, c.squareAt(x, y))
            }
        }
    }

    @Test
    fun `the player's own view keeps taps on the right squares`() {
        val views = listOf(
            StageCamera(1080, 1250, elevation = 1.2, turn = 0.6),
            StageCamera(1080, 1250, orientation = Side.BLACK, elevation = 0.5, turn = -1.1, zoom = 1.3),
            StageCamera(1080, 1250, elevation = 1.45, turn = 3.0, zoom = 0.8),
        )
        for (c in views) {
            var visible = 0
            for (sq in 0 until 64) {
                val (x, y) = c.projectSquare(sq) ?: continue
                if (x !in 0f..1080f || y !in 0f..1250f) continue // zoomed in: off-screen squares can't be tapped
                visible++
                assertEquals(Squares.name(sq), sq, c.squareAt(x, y))
            }
            assertTrue("most squares stay in view", visible >= 40)
        }
    }

    @Test
    fun `zooming in brings the camera closer and turning moves it around the board`() {
        val base = StageCamera(1080, 1250)
        assertTrue(StageCamera(1080, 1250, zoom = 1.5).distance < base.distance)
        val turned = StageCamera(1080, 1250, turn = Math.PI / 2)
        assertTrue("a quarter turn looks along the ranks", kotlin.math.abs(turned.eye[2]) < 1e-6 && turned.eye[0] > 0)
    }

    @Test
    fun `tapping a tall piece's head picks the piece, not the square behind it`() {
        val e2 = Squares.parse("e2")
        val (x, y) = cam.project(0.5, 0.06 + 0.8, 2.5)!! // high up a king on e2
        val behind = cam.squareAt(x, y)
        assertTrue("without pieces the ray lands further up the board", behind != e2)
        assertEquals(e2, cam.squareAt(x, y, mapOf(e2 to PieceType.KING)))
    }

    @Test
    fun `in the starting position every piece can be picked at its base and at its head`() {
        val start = app.chessmind.chess.Position.START
        val pieces = (0 until 64).mapNotNull { sq -> start.pieceAt(sq)?.let { sq to it.type } }.toMap()
        for (c in listOf(cam, StageCamera(1080, 1250, orientation = Side.BLACK))) {
            for ((sq, type) in pieces) {
                val (x, z) = app.chessmind.board3d.mesh.ChessSet.squareCentre(sq % 8, sq / 8)
                val base = c.projectSquare(sq)!!
                assertEquals("base of ${Squares.name(sq)}", sq, c.squareAt(base.first, base.second, pieces))
                val headHeight = if (type == PieceType.PAWN) 0.45 else 0.7
                val head = c.project(x.toDouble(), 0.06 + headHeight, z.toDouble())!!
                assertEquals("head of ${Squares.name(sq)}", sq, c.squareAt(head.first, head.second, pieces))
            }
        }
    }

    @Test
    fun `projection and ray agree`() {
        for ((px, py) in listOf(100f to 200f, 540f to 625f, 1000f to 1200f)) {
            val hit = cam.onPlane(px, py)
            assertNotNull(hit)
            val back = cam.project(hit!!.first, 0.06, hit.second)!!
            assertTrue(abs(back.first - px) < 0.05f && abs(back.second - py) < 0.05f)
        }
    }

    @Test
    fun `the projection matrix matches project`() {
        val p = cam.projection
        val v = cam.view
        val world = doubleArrayOf(1.5, 0.3, -2.5, 1.0)
        val eye = mul(v, world)
        val clip = mul(p, eye)
        val sx = ((clip[0] / clip[3] + 1) / 2 * cam.width).toFloat()
        val sy = ((1 - clip[1] / clip[3]) / 2 * cam.height).toFloat()
        val expected = cam.project(1.5, 0.3, -2.5)!!
        assertEquals(expected.first, sx, 0.01f)
        assertEquals(expected.second, sy, 0.01f)
    }

    private fun mul(m: DoubleArray, v: DoubleArray) = DoubleArray(4) { r -> (0 until 4).sumOf { c -> m[c * 4 + r] * v[c] } }
}
