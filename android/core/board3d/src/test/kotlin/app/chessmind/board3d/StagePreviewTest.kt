package app.chessmind.board3d

import androidx.compose.ui.geometry.Offset
import app.chessmind.board.GhostMove
import app.chessmind.board.MarkKind
import app.chessmind.board.SquareMark
import app.chessmind.board3d.mesh.ChessSet
import app.chessmind.board3d.mesh.Glb
import app.chessmind.board3d.mesh.Mesh
import app.chessmind.board3d.mesh.MeshBuilder
import app.chessmind.board3d.mesh.SetMaterial
import app.chessmind.board3d.mesh.Transform
import app.chessmind.chess.Move
import app.chessmind.chess.Position
import app.chessmind.chess.Side
import app.chessmind.chess.Squares
import app.chessmind.model.BoardTheme
import java.io.File
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Frames from the real [frameOf], baked into glTF scenes with camera settings, so they can be rendered off-device
 * (Filament's gltf_viewer). Runs its checks always; writes files only when CHESSMIND_STAGE_OUT is set.
 */
class StagePreviewTest {
    private val w = 584
    private val h = 640

    private fun inputs(position: Position, marks: List<SquareMark> = emptyList(), ghost: GhostMove? = null, lastMove: Move? = null, selected: Int? = null) =
        Inputs(
            position, BoardTheme.SAGE, marks, ghost, lastMove, selected,
            selected?.let { s -> position.legalMoves().filter { it.from == s }.map { it.to }.toSet() } ?: emptySet(),
            null, emptyMap(), null, null, null, null, true, position.legalMoves(), false,
        )

    @Test
    fun `preview frames`() {
        val cam = StageCamera(w, h)
        val start = frameOf(inputs(Position.START), cam, 1f, 1f, Offset.Zero, 0f, 1f, 1f, 0f)
        assertTrue(start.pieces.size == 32)

        // A coached moment: White holds Nd4?? hovering; the coach marks the pawn that takes it and the defenders.
        var p = Position.START
        for (m in listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1c4", "g8f6", "e1g1", "f8c5")) p = p.play(Move.fromUci(m))
        val held = frameOf(
            inputs(
                p,
                marks = listOf(SquareMark(Squares.parse("e5"), MarkKind.Threat), SquareMark(Squares.parse("c6"), MarkKind.Threat)),
                ghost = GhostMove(Squares.parse("f3"), Squares.parse("d4")),
                lastMove = Move.fromUci("f8c5"),
            ),
            cam, 1f, 1f, Offset.Zero, 0f, 1f, 1f, 0f,
        )
        val hovering = held.pieces.single { it.y > ChessSet.TOP + 0.5f }
        assertTrue(hovering.type == app.chessmind.chess.PieceType.KNIGHT)

        val selected = frameOf(inputs(p, lastMove = Move.fromUci("f8c5"), selected = Squares.parse("f3")), cam, 1f, 1f, Offset.Zero, 0f, 1f, 1f, 0f)

        val out = System.getenv("CHESSMIND_STAGE_OUT") ?: return
        File(out).mkdirs()
        for ((name, f) in listOf("start" to start, "held" to held, "selected" to selected)) {
            File(out, "$name.glb").writeBytes(scene(f))
        }
        val fovFocal = 12.0 / tan(Math.toRadians(cam.fovDegrees / 2))
        File(out, "camera.json").writeText(
            """{"eye":[${cam.eye.joinToString(",")}],"up":[${cam.upVector.joinToString(",")}],"focal":$fovFocal,"shift":${cam.shift}}""",
        )
        // The player's own views: turned and tilted high, and low and zoomed in.
        for ((name, c) in listOf(
            "turned" to StageCamera(w, h, elevation = 1.2, turn = 0.6, zoom = 1.0),
            "low_zoom" to StageCamera(w, h, elevation = 0.5, turn = -0.3, zoom = 1.4),
        )) {
            File(out, "$name.glb").writeBytes(scene(frameOf(inputs(Position.START), c, 1f, 1f, Offset.Zero, 0f, 1f, 1f, 0f)))
            File(out, "${name}_camera.json").writeText(
                """{"eye":[${c.eye.joinToString(",")}],"up":[${c.upVector.joinToString(",")}],"focal":$fovFocal,"shift":${c.shift}}""",
            )
        }
    }

    private fun scene(f: StageFrame): ByteArray {
        val b = ChessSet.board()
        val parts = mutableListOf(
            Glb.Part("frame", b.frame, SetMaterial.FRAME),
            Glb.Part("light", b.light, SetMaterial.lightSquares(f.light and 0xFFFFFF)),
            Glb.Part("dark", b.dark, SetMaterial.darkSquares(f.dark and 0xFFFFFF)),
            Glb.Part("inlay", b.inlay, SetMaterial.METAL),
        )
        for (side in Side.entries) {
            val body = MeshBuilder()
            val accent = MeshBuilder()
            for (d in f.pieces.filter { it.side == side }) {
                val m = app.chessmind.board3d.mesh.ChessSet.piece(d.type)
                body.add(scaled(m.body, d.scale), Transform.at(d.x, d.y, d.z))
                m.accent?.let { accent.add(scaled(it, d.scale), Transform.at(d.x, d.y, d.z)) }
            }
            val white = side == Side.WHITE
            parts += Glb.Part(side.name, body.build(), SetMaterial.body(side, f.pieceSet))
            parts += Glb.Part(side.name + "Eyes", accent.build(), if (white) SetMaterial.OBSIDIAN else SetMaterial.METAL)
        }
        // Overlays: each mark's shape as real geometry, flat on the squares, in an unlit translucent material.
        f.marks.forEachIndexed { i, m ->
            val alphaFill = ((m.color ushr 24) and 0xFF) / 255f
            val shapes = markMeshes(m)
            for ((k, pair) in shapes.withIndex()) {
                val (mesh, alpha) = pair
                parts += Glb.Part("mark$i-$k", mesh, SetMaterial("mark$i-$k", (m.color and 0xFFFFFF).toInt(), 1f, unlitAlpha = alpha.takeIf { it >= 0f } ?: alphaFill))
            }
        }
        return Glb.write(parts)
    }

    private fun scaled(m: Mesh, s: Float): Mesh = if (s == 1f) m else Mesh(FloatArray(m.positions.size) { m.positions[it] * s }, m.normals, m.indices)

    /** Approximations of the overlay shader's shapes as triangles (fill alpha unless given). */
    private fun markMeshes(m: MarkDraw): List<Pair<Mesh, Float>> {
        val y = ChessSet.TOP + 0.004f
        val half = m.size / 2
        fun ring(r0: Float, r1: Float): Mesh {
            val b = MeshBuilder()
            val n = 48
            for (i in 0 until n) {
                val a0 = (2 * PI * i / n).toFloat(); val a1 = (2 * PI * (i + 1) / n).toFloat()
                val v0 = b.vertex(m.x + r0 * cos(a0), y, m.z + r0 * sin(a0), 0f, 1f, 0f)
                val v1 = b.vertex(m.x + r1 * cos(a0), y, m.z + r1 * sin(a0), 0f, 1f, 0f)
                val v2 = b.vertex(m.x + r1 * cos(a1), y, m.z + r1 * sin(a1), 0f, 1f, 0f)
                val v3 = b.vertex(m.x + r0 * cos(a1), y, m.z + r0 * sin(a1), 0f, 1f, 0f)
                b.triangle(v0, v2, v1); b.triangle(v0, v3, v2)
            }
            return b.build()
        }
        fun rect(x0: Float, z0: Float, x1: Float, z1: Float): Mesh {
            val b = MeshBuilder()
            val a = b.vertex(x0, y, z0, 0f, 1f, 0f); val c = b.vertex(x1, y, z0, 0f, 1f, 0f)
            val d = b.vertex(x1, y, z1, 0f, 1f, 0f); val e = b.vertex(x0, y, z1, 0f, 1f, 0f)
            b.triangle(a, d, c); b.triangle(a, e, d)
            return b.build()
        }
        return when (m.shape) {
            MarkShape.Square -> {
                val inner = half * (1 - m.width)
                val list = mutableListOf(rect(m.x - inner, m.z - inner, m.x + inner, m.z + inner) to -1f)
                if (m.width > 0) {
                    list += rect(m.x - half, m.z - half, m.x + half, m.z - inner) to m.line
                    list += rect(m.x - half, m.z + inner, m.x + half, m.z + half) to m.line
                    list += rect(m.x - half, m.z - inner, m.x - inner, m.z + inner) to m.line
                    list += rect(m.x + inner, m.z - inner, m.x + half, m.z + inner) to m.line
                }
                list
            }
            MarkShape.Disc -> listOf(ring(0f, half * m.radius) to -1f)
            MarkShape.Ring -> listOf(ring(half * (m.radius - m.width), half * m.radius) to m.line)
            MarkShape.Glow -> (0 until 6).map { k -> ring(half * k / 6f, half * (k + 1) / 6f) to ((m.color ushr 24) and 0xFF) / 255f * (1 - (k + 0.5f) / 6f) * (1 - (k + 0.5f) / 6f) }
        }
    }
}
