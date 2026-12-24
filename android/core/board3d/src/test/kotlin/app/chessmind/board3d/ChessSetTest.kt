package app.chessmind.board3d

import app.chessmind.board3d.mesh.ChessSet
import app.chessmind.board3d.mesh.Glb
import app.chessmind.board3d.mesh.MeshBuilder
import app.chessmind.board3d.mesh.SetMaterial
import app.chessmind.board3d.mesh.Transform
import app.chessmind.board3d.mesh.Mesh
import app.chessmind.board3d.mesh.SetAssets
import app.chessmind.chess.PieceType
import app.chessmind.chess.Side
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChessSetTest {
    @Test
    fun `pieces stand on the board at the prototype's heights`() {
        val heights = PieceType.entries.associateWith { ChessSet.piece(it).body.max(1) }
        assertEquals(0.6f, heights.getValue(PieceType.PAWN), 0.01f)
        assertEquals(1.17f, heights.getValue(PieceType.KING), 0.01f) // the cross: 0.22 tall, centred at 1.06
        assertTrue(heights.getValue(PieceType.QUEEN) in 1.0f..1.1f)
        PieceType.entries.forEach { t ->
            val m = ChessSet.piece(t).body
            assertEquals("$t sits on y = 0", 0f, m.min(1), 1e-4f)
            assertTrue("$t fits its square", m.max(0) < 0.5f && m.min(0) > -0.5f && m.max(2) < 0.5f && m.min(2) > -0.5f)
        }
    }

    @Test
    fun `every mesh is well formed and faces outwards`() {
        val meshes = PieceType.entries.flatMap { listOfNotNull(ChessSet.piece(it).body, ChessSet.piece(it).accent) } +
            ChessSet.board().let { listOf(it.frame, it.light, it.dark, it.inlay) }
        meshes.forEach { m ->
            assertTrue(m.indices.isNotEmpty() && m.indices.size % 3 == 0)
            assertTrue(m.indices.all { it in 0 until m.vertexCount })
            for (i in 0 until m.vertexCount) {
                val l = sqrt(m.normals[3 * i] * m.normals[3 * i] + m.normals[3 * i + 1] * m.normals[3 * i + 1] + m.normals[3 * i + 2] * m.normals[3 * i + 2])
                assertEquals(1f, l, 1e-3f)
            }
            assertTrue("triangles wind with their normals", agreement(m) > 0.97)
        }
    }

    @Test
    fun `board squares are coloured like a chess board`() {
        val b = ChessSet.board()
        assertEquals(32 * 24, b.light.vertexCount)
        assertEquals(32 * 24, b.dark.vertexCount)
        assertEquals(ChessSet.TOP, b.light.max(1), 1e-5f)
        // a1 (x -3.5, z 3.5) is dark.
        assertTrue((0 until b.dark.vertexCount).any { abs(b.dark.positions[3 * it] + 3.997f) < 1e-3f && abs(b.dark.positions[3 * it + 2] - 3.997f) < 1e-3f })
    }

    @Test
    fun `glb files are valid binary glTF`() {
        val glb = SetAssets.piece(PieceType.KNIGHT, Side.BLACK)
        val b = ByteBuffer.wrap(glb).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(0x46546C67, b.getInt(0))
        assertEquals(2, b.getInt(4))
        assertEquals(glb.size, b.getInt(8))
        val jsonLen = b.getInt(12)
        val json = String(glb, 20, jsonLen)
        assertTrue(json.contains("KHR_materials_clearcoat") && json.contains("\"accent\""))
        val out = System.getenv("CHESSMIND_GLB_OUT") ?: return
        File(out).mkdirs()
        PieceType.entries.forEach { t -> Side.entries.forEach { s -> File(out, "${s.name.lowercase()}_${t.name.lowercase()}.glb").writeBytes(SetAssets.piece(t, s)) } }
        File(out, "board.glb").writeBytes(SetAssets.board(0xD9CBB0, 0x2C5446))
        File(out, "scene.glb").writeBytes(startScene())
    }

    /** The whole set in the starting position, baked into one file for viewers. */
    private fun startScene(): ByteArray {
        val b = ChessSet.board()
        val parts = mutableListOf(
            Glb.Part("frame", b.frame, SetMaterial.FRAME),
            Glb.Part("light", b.light, SetMaterial.lightSquares(0xD9CBB0)),
            Glb.Part("dark", b.dark, SetMaterial.darkSquares(0x2C5446)),
            Glb.Part("inlay", b.inlay, SetMaterial.METAL),
        )
        val back = listOf(PieceType.ROOK, PieceType.KNIGHT, PieceType.BISHOP, PieceType.QUEEN, PieceType.KING, PieceType.BISHOP, PieceType.KNIGHT, PieceType.ROOK)
        for (side in Side.entries) {
            val body = MeshBuilder()
            val accent = MeshBuilder()
            for (file in 0 until 8) {
                for ((rank, type) in listOf((if (side == Side.WHITE) 0 else 7) to back[file], (if (side == Side.WHITE) 1 else 6) to PieceType.PAWN)) {
                    val (x, z) = ChessSet.squareCentre(file, rank)
                    val m = ChessSet.piece(type)
                    body.add(m.body, Transform.at(x, ChessSet.TOP, z))
                    m.accent?.let { accent.add(it, Transform.at(x, ChessSet.TOP, z)) }
                }
            }
            val white = side == Side.WHITE
            parts += Glb.Part("${side.name.lowercase()}", body.build(), if (white) SetMaterial.IVORY else SetMaterial.OBSIDIAN)
            parts += Glb.Part("${side.name.lowercase()}Eyes", accent.build(), if (white) SetMaterial.OBSIDIAN else SetMaterial.METAL)
        }
        return Glb.write(parts)
    }

    /** Share of triangles whose winding normal points the same way as their vertex normals. */
    private fun agreement(m: Mesh): Double {
        var ok = 0
        var total = 0
        for (t in m.indices.indices step 3) {
            val (a, b, c) = Triple(m.indices[t], m.indices[t + 1], m.indices[t + 2])
            fun p(i: Int, k: Int) = m.positions[3 * i + k]
            val ux = p(b, 0) - p(a, 0); val uy = p(b, 1) - p(a, 1); val uz = p(b, 2) - p(a, 2)
            val vx = p(c, 0) - p(a, 0); val vy = p(c, 1) - p(a, 1); val vz = p(c, 2) - p(a, 2)
            val nx = uy * vz - uz * vy; val ny = uz * vx - ux * vz; val nz = ux * vy - uy * vx
            if (nx * nx + ny * ny + nz * nz < 1e-14f) continue
            val sx = m.normals[3 * a] + m.normals[3 * b] + m.normals[3 * c]
            val sy = m.normals[3 * a + 1] + m.normals[3 * b + 1] + m.normals[3 * c + 1]
            val sz = m.normals[3 * a + 2] + m.normals[3 * b + 2] + m.normals[3 * c + 2]
            total++
            if (nx * sx + ny * sy + nz * sz > 0) ok++
        }
        return ok.toDouble() / total
    }
}
