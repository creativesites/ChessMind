package app.chessmind.board3d.mesh

import app.chessmind.chess.Side
import app.chessmind.model.PieceSet
import app.chessmind.chess.PieceType
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * The sculpted Staunton set and board of the approved prototype (docs/design/prototype-v3/app.js, "piece geometry" and
 * `Board3D`), rebuilt from the same profiles. Units: one square = 1, the board's playing surface is at y = [TOP].
 */
object ChessSet {
    const val TOP = 0.06f
    const val BOARD_HALF = 4.65f
    const val FRAME_BOTTOM = -0.41f

    private val BASE = pts(0.0, 0.0, .37, 0.0, .385, .02, .385, .05, .36, .075, .34, .085, .34, .11, .31, .125)

    private fun profile(vararg tail: Double, end: List<P2> = emptyList()) = BASE + Shapes.spline(pts(*tail)) + end

    /** A piece's parts by material: the body, plus details in the accent material (the knight's eyes). */
    class PieceMesh(val body: Mesh, val accent: Mesh?)

    fun piece(type: PieceType): PieceMesh {
        val body = MeshBuilder()
        var accent: MeshBuilder? = null
        when (type) {
            PieceType.PAWN -> {
                body.add(Shapes.lathe(profile(.31, .125, .25, .15, .19, .19, .14, .25, .115, .32, .17, .35, .17, .37, .11, .39, 0.0, .40)))
                body.add(Shapes.sphere(.125f), Transform.at(0f, .475f, 0f))
            }
            PieceType.ROOK -> {
                body.add(
                    Shapes.lathe(
                        profile(.31, .125, .26, .15, .22, .2, .2, .3, .2, .48, .22, .53, .27, .57, .27, .64, end = pts(.21, .64, .21, .6, 0.0, .6)),
                    ),
                )
                for (i in 0 until 6) {
                    val a = (i / 6.0 * PI * 2).toFloat()
                    body.add(Shapes.box(.1f, .085f, .07f), Transform.at(sin(a) * .24f, .68f, cos(a) * .24f, a))
                }
            }
            PieceType.BISHOP -> {
                body.add(
                    Shapes.lathe(
                        profile(.31, .125, .25, .15, .18, .2, .13, .28, .11, .4, .2, .44, .2, .46, .11, .48, .15, .53, .18, .6, .16, .68, .1, .75, .04, .8, 0.0, .81),
                    ),
                )
                body.add(Shapes.sphere(.048f), Transform.at(0f, .84f, 0f))
            }
            PieceType.QUEEN -> {
                body.add(
                    Shapes.lathe(
                        profile(.31, .125, .26, .15, .19, .21, .14, .3, .115, .48, .22, .53, .22, .55, .13, .58, .16, .68, .21, .8, .235, .85, end = pts(.17, .85, .1, .9, 0.0, .92)),
                    ),
                )
                body.add(Shapes.sphere(.062f), Transform.at(0f, .985f, 0f))
                for (i in 0 until 9) {
                    val a = (i / 9.0 * PI * 2).toFloat()
                    body.add(Shapes.sphere(.032f), Transform.at(sin(a) * .215f, .875f, cos(a) * .215f))
                }
            }
            PieceType.KING -> {
                body.add(
                    Shapes.lathe(
                        profile(.31, .125, .26, .15, .2, .21, .15, .3, .125, .52, .23, .57, .23, .59, .14, .62, .17, .72, .21, .86, .215, .9, end = pts(.15, .9, .1, .95, 0.0, .965)),
                    ),
                )
                body.add(Shapes.box(.055f, .22f, .055f), Transform.at(0f, 1.06f, 0f))
                body.add(Shapes.box(.16f, .055f, .055f), Transform.at(0f, 1.08f, 0f))
            }
            PieceType.KNIGHT -> {
                body.add(Shapes.lathe(profile(.31, .125, .28, .14, .26, .16, .24, .17, end = pts(0.0, .17))))
                val head = Shapes.closedSpline(
                    pts(
                        -.2, .13, .2, .13, .17, .22, .1, .3, .12, .38, .22, .46, .31, .52, .335, .58, .29, .635, .16, .7,
                        .1, .76, .085, .87, .02, .8, -.06, .78, -.14, .7, -.19, .58, -.22, .44, -.23, .28,
                    ),
                )
                // Extruded 0.15 deep, centred, then turned to face the a-file as in the prototype.
                body.add(Shapes.extrude(head, .15f, .04f, .03f, 5), Transform(rotateY = PI.toFloat(), dz = .075f))
                accent = MeshBuilder().apply {
                    add(Shapes.sphere(.028f), Transform.at(-.13f, .66f, .1f))
                    add(Shapes.sphere(.028f), Transform.at(-.13f, .66f, -.1f))
                }
            }
        }
        return PieceMesh(body.build(), accent?.build())
    }

    /** The board, split by material. */
    class BoardMesh(val frame: Mesh, val light: Mesh, val dark: Mesh, val inlay: Mesh)

    fun board(): BoardMesh {
        // Frame: a rounded slab 9.3 wide, 0.36 deep plus a 0.05 bevel, its top face just under the squares.
        val slab = Shapes.extrude(Shapes.roundedRect(-BOARD_HALF, -BOARD_HALF, 2 * BOARD_HALF, 2 * BOARD_HALF, .42f), .36f, .05f, .05f, 4)
        val frame = MeshBuilder().apply { addRotatedFlat(slab, -.36f) }.build()
        val light = MeshBuilder()
        val dark = MeshBuilder()
        val tile = Shapes.box(.994f, .06f, .994f)
        for (file in 0 until 8) for (rank in 0 until 8) {
            val (x, z) = squareCentre(file, rank)
            (if ((file + rank) % 2 == 1) light else dark).add(tile, Transform.at(x, .03f, z))
        }
        val inlay = MeshBuilder().apply {
            add(Shapes.box(8.2f, .02f, .035f), Transform.at(0f, .055f, 4.08f))
            add(Shapes.box(8.2f, .02f, .035f), Transform.at(0f, .055f, -4.08f))
            add(Shapes.box(.035f, .02f, 8.2f), Transform.at(4.08f, .055f, 0f))
            add(Shapes.box(.035f, .02f, 8.2f), Transform.at(-4.08f, .055f, 0f))
        }
        return BoardMesh(frame, light.build(), dark.build(), inlay.build())
    }

    /** World centre (x, z) of a square; White's first rank is nearest the camera (+z). */
    fun squareCentre(file: Int, rank: Int): Pair<Float, Float> = (file - 3.5f) to (3.5f - rank)

    /** Lays an extrusion (outline in XY, depth along +Z) flat: rotated -90° about X so depth points up, then lowered by [dy]. */
    private fun MeshBuilder.addRotatedFlat(m: Mesh, dy: Float) {
        val base = vertexCount
        for (i in 0 until m.vertexCount) {
            val x = m.positions[3 * i]; val y = m.positions[3 * i + 1]; val z = m.positions[3 * i + 2]
            val nx = m.normals[3 * i]; val ny = m.normals[3 * i + 1]; val nz = m.normals[3 * i + 2]
            vertex(x, z + dy, -y, nx, nz, -ny)
        }
        for (t in m.indices.indices step 3) triangle(base + m.indices[t], base + m.indices[t + 1], base + m.indices[t + 2])
    }
}

/** Physically based materials matching the prototype's three.js `MeshPhysicalMaterial`s. Colours are sRGB hex. */
data class SetMaterial(
    val name: String,
    val color: Int,
    val roughness: Float,
    val metallic: Float = 0f,
    val clearcoat: Float = 0f,
    val clearcoatRoughness: Float = 0f,
    /** For previews only: an unlit, translucent overlay with this opacity. */
    val unlitAlpha: Float? = null,
) {
    companion object {
        val IVORY = SetMaterial("ivory", PieceSet.CLASSIC.white, .34f, clearcoat = 1f, clearcoatRoughness = .14f)
        val OBSIDIAN = SetMaterial("obsidian", 0x121317, .18f, metallic = .05f, clearcoat = 1f, clearcoatRoughness = .06f)
        val METAL = SetMaterial("metal", 0xB4B7BD, .3f, metallic = 1f)
        val FRAME = SetMaterial("frame", 0x101116, .32f, metallic = .2f, clearcoat = 1f, clearcoatRoughness = .2f)
        /** A side's body in the player's [PieceSet]: the classic finishes, in that set's colours. */
        fun body(side: Side, set: PieceSet): SetMaterial =
            if (side == Side.WHITE) IVORY.copy(color = set.white) else OBSIDIAN.copy(color = set.black)

        fun lightSquares(color: Int) = SetMaterial("light", color, .42f, clearcoat = .35f, clearcoatRoughness = .3f)
        fun darkSquares(color: Int) = SetMaterial("dark", color, .3f, clearcoat = .6f, clearcoatRoughness = .2f)
    }
}
