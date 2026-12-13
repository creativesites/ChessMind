package app.chessmind.board3d

import app.chessmind.board3d.mesh.ChessSet
import app.chessmind.chess.PieceType
import app.chessmind.chess.Side
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * The 3D board's camera, framed like the prototype's `Board3D.fit()`: looking at the board's centre from [elevation]
 * radians above the horizon, pulled in until the board (and the tops of the far pieces) just fills the view, then
 * shifted so the board sits centred between the [topPx] and [bottomPx] margins. The player's side is nearest.
 *
 * It is the single source of the projection: Filament renders with [projection] and [view], and taps, labels and
 * arrows use [project] and [ray] — so what the player touches is exactly what they see.
 */
class StageCamera(
    val width: Int,
    val height: Int,
    val orientation: Side = Side.WHITE,
    val elevation: Double = 0.84,
    val fovDegrees: Double = 28.0,
    val topPx: Float = 0f,
    val bottomPx: Float = 0f,
    /** How wide the board may be in normalised device units (2 = exactly the view's width). */
    val wide: Double = 2.0,
    /** The player's own rotation around the board (radians), on top of the side they play. */
    val turn: Double = 0.0,
    /** How much closer than "the whole board just fits" the camera is (1 = fits). */
    val zoom: Double = 1.0,
) {
    val near = 1.0
    val far = 100.0
    /** Rotation of the whole view about the board's centre: 0 from White's side, π from Black's, plus [turn]. */
    val yaw = (if (orientation == Side.WHITE) 0.0 else PI) + turn
    private val aspect = width.toDouble() / height.coerceAtLeast(1)
    private val focal = 1.0 / tan(Math.toRadians(fovDegrees) / 2)

    /** Distance of the eye from the board's centre. */
    val distance: Double
    /** Vertical shift of the image in normalised device units. */
    val shift: Double
    val eye: DoubleArray

    // Camera basis (world space): right, up, and forward (towards the target).
    private lateinit var right: DoubleArray
    private lateinit var up: DoubleArray
    private lateinit var forward: DoubleArray
    private var eyeTmp = DoubleArray(3)

    init {
        val top = 1 - 2 * topPx / height.coerceAtLeast(1)
        val bot = -1 + 2 * bottomPx / height.coerceAtLeast(1)
        // The board's outer corners plus the heads of both back ranks, where they really are: from any angle the
        // player turns to, the whole board and the far pieces fit.
        val points = buildList {
            for (x in listOf(-4.75, 4.75)) for (z in listOf(-4.75, 4.75)) add(doubleArrayOf(x, 0.0, z))
            for (x in listOf(-4.0, 4.0)) for (z in listOf(-3.5, 3.5)) add(doubleArrayOf(x, 1.15, z))
        }
        var d = 40.0
        while (d > 6) {
            place(d)
            val b = bounds(points, 0.0)
            if (b[1] - b[0] > wide || b[3] - b[2] > top - bot) { d += 0.1; break }
            d -= 0.1
        }
        d /= zoom.coerceAtLeast(0.1)
        distance = d
        place(d)
        val b = bounds(points, 0.0)
        shift = (top + bot) / 2 - (b[2] + b[3]) / 2
        eye = position(d)
    }

    private fun rotate(p: DoubleArray): DoubleArray {
        val c = cos(yaw); val s = sin(yaw)
        return doubleArrayOf(p[0] * c + p[2] * s, p[1], -p[0] * s + p[2] * c)
    }

    private fun position(d: Double) = rotate(doubleArrayOf(0.0, d * sin(elevation), d * cos(elevation)))

    private fun place(d: Double) {
        val e = position(d)
        val f = normalize(doubleArrayOf(-e[0], -e[1], -e[2]))
        val r = normalize(cross(f, doubleArrayOf(0.0, 1.0, 0.0)))
        forward = f; right = r; up = cross(r, f)
        eyeTmp = e
    }


    /** x0, x1, y0, y1 of [points] in normalised device coordinates. */
    private fun bounds(points: List<DoubleArray>, shiftY: Double): DoubleArray {
        val out = doubleArrayOf(9.0, -9.0, 9.0, -9.0)
        for (p in points) {
            val n = ndc(p, shiftY) ?: continue
            out[0] = minOf(out[0], n[0]); out[1] = maxOf(out[1], n[0]); out[2] = minOf(out[2], n[1]); out[3] = maxOf(out[3], n[1])
        }
        return out
    }

    private fun ndc(p: DoubleArray, shiftY: Double): DoubleArray? {
        val v = doubleArrayOf(p[0] - eyeTmp[0], p[1] - eyeTmp[1], p[2] - eyeTmp[2])
        val z = dot(v, forward)
        if (z <= near) return null
        return doubleArrayOf(dot(v, right) * focal / aspect / z, dot(v, up) * focal / z + shiftY)
    }

    /** Screen position (pixels, y down) of a world point, or null if it is behind the camera. */
    fun project(x: Double, y: Double, z: Double): Pair<Float, Float>? {
        val n = ndc(doubleArrayOf(x, y, z), shift) ?: return null
        return ((n[0] + 1) / 2 * width).toFloat() to ((1 - n[1]) / 2 * height).toFloat()
    }

    /** Screen position of the centre of a square at height [y]. */
    fun projectSquare(square: Int, y: Double = ChessSet.TOP.toDouble()): Pair<Float, Float>? {
        val (x, z) = ChessSet.squareCentre(square % 8, square / 8)
        return project(x.toDouble(), y, z.toDouble())
    }

    /** The world-space ray under a screen point: origin (the eye) and unit direction. */
    fun ray(px: Float, py: Float): Pair<DoubleArray, DoubleArray> {
        val nx = px / width.toDouble() * 2 - 1
        val ny = 1 - py / height.toDouble() * 2 - shift
        val cx = nx * aspect / focal
        val cy = ny / focal
        val d = normalize(doubleArrayOf(right[0] * cx + up[0] * cy + forward[0], right[1] * cx + up[1] * cy + forward[1], right[2] * cx + up[2] * cy + forward[2]))
        return eye to d
    }

    /** Where the ray under a screen point meets the horizontal plane at height [y]: (x, z), or null if it doesn't. */
    fun onPlane(px: Float, py: Float, y: Double = ChessSet.TOP.toDouble()): Pair<Double, Double>? {
        val (o, d) = ray(px, py)
        if (d[1] > -1e-6) return null
        val t = (y - o[1]) / d[1]
        return (o[0] + d[0] * t) to (o[2] + d[2] * t)
    }

    /**
     * The square under a screen point. [pieces] are tested first, each as a short wide body with a narrower head
     * (finials left out), so touching a tall piece's head picks its square rather than the square behind it, and
     * nearer pieces win where they overlap.
     */
    fun squareAt(px: Float, py: Float, pieces: Map<Int, PieceType> = emptyMap()): Int? {
        val (o, d) = ray(px, py)
        var best: Int? = null
        var bestT = Double.MAX_VALUE
        for ((sq, type) in pieces) {
            val (cx, cz) = ChessSet.squareCentre(sq % 8, sq / 8)
            val shape = SHAPES.getValue(type)
            val base = ChessSet.TOP.toDouble()
            val t = listOfNotNull(
                rayCylinder(o, d, cx.toDouble(), cz.toDouble(), BODY_RADIUS, base, base + BODY_HEIGHT),
                rayCylinder(o, d, cx.toDouble(), cz.toDouble(), shape.first, base, base + shape.second),
            ).minOrNull() ?: continue
            if (t < bestT) { bestT = t; best = sq }
        }
        if (best != null) return best
        val (x, z) = onPlane(px, py) ?: return null
        return squareAtPoint(x, z)
    }

    /** Pixels per square around a square, for sizing overlays drawn over the board. */
    fun cellPx(square: Int): Float {
        val (x, z) = ChessSet.squareCentre(square % 8, square / 8)
        val a = project(x - 0.5, ChessSet.TOP.toDouble(), z.toDouble()) ?: return 0f
        val b = project(x + 0.5, ChessSet.TOP.toDouble(), z.toDouble()) ?: return 0f
        return sqrt((a.first - b.first) * (a.first - b.first) + (a.second - b.second) * (a.second - b.second))
    }

    /** Column-major view matrix (world to camera). */
    val view: DoubleArray get() {
        val e = eye
        return doubleArrayOf(
            right[0], up[0], -forward[0], 0.0,
            right[1], up[1], -forward[1], 0.0,
            right[2], up[2], -forward[2], 0.0,
            -dot(right, e), -dot(up, e), dot(forward, e), 1.0,
        )
    }

    /** Column-major perspective projection, including the vertical [shift]. */
    val projection: DoubleArray get() {
        val a = focal / aspect
        val b = focal
        val c = (far + near) / (near - far)
        val dd = 2 * far * near / (near - far)
        // Clip y gets shift * w added: a pure translation of the image in device units.
        return doubleArrayOf(
            a, 0.0, 0.0, 0.0,
            0.0, b, 0.0, 0.0,
            0.0, -shift, c, -1.0,
            0.0, 0.0, dd, 0.0,
        )
    }

    /** Column-major camera-to-world matrix (the inverse of [view]). */
    val model: DoubleArray get() = doubleArrayOf(
        right[0], right[1], right[2], 0.0,
        up[0], up[1], up[2], 0.0,
        -forward[0], -forward[1], -forward[2], 0.0,
        eye[0], eye[1], eye[2], 1.0,
    )

    val upVector: DoubleArray get() = up.copyOf()

    companion object {
        private const val BODY_RADIUS = 0.33
        private const val BODY_HEIGHT = 0.3
        /** Each piece's head: radius and height above its base (the cross, crown balls and finials don't count). */
        private val SHAPES = mapOf(
            PieceType.PAWN to (0.17 to 0.6), PieceType.KNIGHT to (0.22 to 0.87), PieceType.BISHOP to (0.18 to 0.84),
            PieceType.ROOK to (0.27 to 0.72), PieceType.QUEEN to (0.23 to 0.98), PieceType.KING to (0.22 to 0.9),
        )

        fun squareAtPoint(x: Double, z: Double): Int? {
            val file = floor(x + 4).toInt()
            val rank = floor(4 - z).toInt()
            return if (file in 0..7 && rank in 0..7) rank * 8 + file else null
        }

        private fun dot(a: DoubleArray, b: DoubleArray) = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
        private fun cross(a: DoubleArray, b: DoubleArray) =
            doubleArrayOf(a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])
        private fun normalize(a: DoubleArray): DoubleArray {
            val l = sqrt(dot(a, a))
            return doubleArrayOf(a[0] / l, a[1] / l, a[2] / l)
        }

        /** Nearest t where the ray enters a vertical cylinder (side or top cap), or null. */
        private fun rayCylinder(o: DoubleArray, d: DoubleArray, cx: Double, cz: Double, r: Double, y0: Double, y1: Double): Double? {
            val ox = o[0] - cx; val oz = o[2] - cz
            val a = d[0] * d[0] + d[2] * d[2]
            val b = 2 * (ox * d[0] + oz * d[2])
            val c = ox * ox + oz * oz - r * r
            var best: Double? = null
            if (a > 1e-12) {
                val disc = b * b - 4 * a * c
                if (disc >= 0) {
                    val t = (-b - sqrt(disc)) / (2 * a)
                    val y = o[1] + d[1] * t
                    if (t > 0 && y in y0..y1) best = t
                }
            }
            if (d[1] < -1e-9) { // top cap, seen from above
                val t = (y1 - o[1]) / d[1]
                val x = ox + d[0] * t; val z = oz + d[2] * t
                if (t > 0 && x * x + z * z <= r * r && (best == null || t < best)) best = t
            }
            return best
        }
    }
}
