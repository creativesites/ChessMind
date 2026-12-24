package app.chessmind.board3d

import app.chessmind.board3d.mesh.ChessSet
import app.chessmind.board3d.mesh.Glb
import app.chessmind.board3d.mesh.MeshBuilder
import app.chessmind.board3d.mesh.SetMaterial
import app.chessmind.board3d.mesh.Transform
import app.chessmind.chess.Move
import app.chessmind.chess.Position
import app.chessmind.chess.Side
import app.chessmind.chess.Squares
import app.chessmind.model.BoardTheme
import app.chessmind.model.PieceSet
import java.io.File
import kotlin.math.pow
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The 3D stage's light squares must stay well clear of the light pieces: the stage lighting brightens squares a
 * lot, and on the flat themes' light squares ivory pieces all but disappeared. Writes every theme × set as a glTF
 * scene for an off-device render when CHESSMIND_THEME_OUT is set.
 */
class ThemeContrastTest {
    private fun luminance(rgb: Int): Double {
        fun ch(c: Int) = (c / 255.0).let { if (it <= 0.03928) it / 12.92 else ((it + 0.055) / 1.055).pow(2.4) }
        return 0.2126 * ch((rgb shr 16) and 0xFF) + 0.7152 * ch((rgb shr 8) and 0xFF) + 0.0722 * ch(rgb and 0xFF)
    }

    private fun contrast(a: Int, b: Int): Double {
        val (hi, lo) = listOf(luminance(a), luminance(b)).sortedDescending()
        return (hi + 0.05) / (lo + 0.05)
    }

    @Test
    fun `light pieces stand out on every theme's 3D light squares`() {
        for (theme in BoardTheme.entries) for (set in PieceSet.entries) {
            val c = contrast(set.white, theme.light3d.toInt() and 0xFFFFFF)
            assertTrue("${set.name} on ${theme.name}: $c", c >= 2.5)
        }
    }

    @Test
    fun `theme previews`() {
        val out = System.getenv("CHESSMIND_THEME_OUT") ?: return
        File(out).mkdirs()
        var p = Position.START
        for (m in listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1c4", "g8f6")) p = p.play(Move.fromUci(m))
        for (theme in BoardTheme.entries) for (set in PieceSet.entries) {
            val b = ChessSet.board()
            val parts = mutableListOf(
                Glb.Part("frame", b.frame, SetMaterial.FRAME),
                Glb.Part("light", b.light, SetMaterial.lightSquares(theme.light3d.toInt() and 0xFFFFFF)),
                Glb.Part("dark", b.dark, SetMaterial.darkSquares(theme.dark3d.toInt() and 0xFFFFFF)),
                Glb.Part("inlay", b.inlay, SetMaterial.METAL),
            )
            for (side in Side.entries) {
                val body = MeshBuilder()
                val accent = MeshBuilder()
                for ((sq, piece) in p.pieces()) {
                    if (piece.side != side) continue
                    val (x, z) = ChessSet.squareCentre(Squares.file(sq), Squares.rank(sq))
                    val m = ChessSet.piece(piece.type)
                    body.add(m.body, Transform.at(x, ChessSet.TOP, z))
                    m.accent?.let { accent.add(it, Transform.at(x, ChessSet.TOP, z)) }
                }
                parts += Glb.Part(side.name, body.build(), SetMaterial.body(side, set))
                parts += Glb.Part(side.name + "Eyes", accent.build(), if (side == Side.WHITE) SetMaterial.OBSIDIAN else SetMaterial.METAL)
            }
            File(out, "${theme.name.lowercase()}_${set.name.lowercase()}.glb").writeBytes(Glb.write(parts))
        }
    }
}
