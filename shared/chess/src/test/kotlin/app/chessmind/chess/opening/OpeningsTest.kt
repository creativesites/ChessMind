package app.chessmind.chess.opening

import app.chessmind.chess.Game
import app.chessmind.chess.Position
import java.io.File
import java.util.zip.GZIPOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OpeningsTest {
    @Test
    fun namesTheDeepestOpeningAndCountsBookMoves() {
        val game = Game.fromSanMoves("e4 c5 Nf3 d6 d4 cxd4 Nxd4 Nf6 Nc3 a6 h4".split(' '))
        val positions = (0..game.moves.size).map(game::positionAt)
        val info = Openings.of(positions)
        assertEquals("B90", info.opening?.eco)
        assertTrue(info.opening!!.name.startsWith("Sicilian Defense: Najdorf"), info.opening.name)
        assertEquals("Sicilian Defense", info.opening.family)
        // 6.h4 isn't in the table... unless it is; either way book stops at or after the Najdorf.
        assertTrue(info.bookPlies >= 10, "book ${info.bookPlies}")
    }

    @Test
    fun aMoveOffTheTableEndsTheBook() {
        val game = Game.fromSanMoves("e4 e5 Ke2 Ke7 Ke1".split(' '))
        val positions = (0..game.moves.size).map(game::positionAt)
        val info = Openings.of(positions)
        assertTrue(info.bookPlies in 2..4)
        assertTrue(Openings.isBook(positions[1]))
    }

    @Test
    fun aSetUpPositionHasNoOpening() {
        val p = Position.fromFen("8/8/8/4k3/8/8/4P3/4K3 w - - 0 1")
        assertNull(Openings.of(listOf(p, p)).opening)
    }

    /** Regenerates the bundled table: CHESSMIND_OPENINGS_SRC=<dir with a.tsv..e.tsv>. */
    @Test
    fun compileTable() {
        val src = System.getenv("CHESSMIND_OPENINGS_SRC") ?: return
        val rows = ('a'..'e').asSequence().flatMap { c ->
            File(src, "$c.tsv").readLines().drop(1).asSequence().map { l -> l.split('\t').let { Triple(it[0], it[1], it[2]) } }
        }
        val lines = Openings.compile(rows)
        val out = File("src/main/resources/app/chessmind/chess/openings.tsv.gz")
        GZIPOutputStream(out.outputStream()).bufferedWriter().use { w -> lines.forEach { w.write(it); w.write("\n") } }
        println("openings: ${lines.size} positions, ${out.length()} bytes")
    }
}
