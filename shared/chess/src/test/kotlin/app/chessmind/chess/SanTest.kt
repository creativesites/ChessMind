package app.chessmind.chess

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import kotlin.test.assertEquals

class SanTest {

    private fun san(fen: String, uci: String) = San.of(Position.fromFen(fen), Move.fromUci(uci))

    @Test
    fun `basic moves`() {
        assertEquals("e4", San.of(Position.START, Move.fromUci("e2e4")))
        assertEquals("Nf3", San.of(Position.START, Move.fromUci("g1f3")))
    }

    @Test
    fun `captures, checks, mates, castling, promotion`() {
        assertEquals("exd5", san("rnbqkbnr/ppp1pppp/8/3p4/4P3/8/PPPP1PPP/RNBQKBNR w KQkq d6 0 2", "e4d5"))
        assertEquals("O-O", san("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1", "e1g1"))
        assertEquals("O-O-O", san("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1", "e1c1"))
        assertEquals("b8=Q+", san("4k3/1P6/8/8/8/8/8/4K3 w - - 0 1", "b7b8q"))
        assertEquals("Qh4#", San.of(Position.fromFen("rnbqkbnr/pppp1ppp/8/4p3/6P1/5P2/PPPPP2P/RNBQKBNR b KQkq g3 0 2"), Move.fromUci("d8h4")))
    }

    @Test
    fun disambiguation() {
        // Knights on b1 and f1 can both reach d2: file disambiguates.
        assertEquals("Nbd2", san("4k3/8/8/8/8/8/8/1N2KN2 w - - 0 1", "b1d2"))
        // Rooks on a1 and a5 can both reach a3: rank disambiguates.
        assertEquals("R1a3", san("4k3/8/8/R7/8/8/8/R3K3 w - - 0 1", "a1a3"))
        // Queens on a1, a3 and c1 can reach b2: needs the full square for a1.
        assertEquals("Qa1b2", san("4k3/8/8/8/8/Q7/8/Q1Q1K3 w - - 0 1", "a1b2"))
    }

    @Test
    fun `parse accepts SAN variants and UCI`() {
        val p = Position.fromFen("4k3/1P6/8/8/8/8/8/4K3 w - - 0 1")
        assertEquals(Move.fromUci("b7b8q"), San.parse(p, "b8=Q+"))
        assertEquals(Move.fromUci("b7b8q"), San.parse(p, "b8Q"))
        assertEquals(Move.fromUci("b7b8n"), San.parse(p, "b7b8n"))
        assertEquals(Move.fromUci("e1g1"), San.parse(Position.fromFen("4k3/8/8/8/8/8/8/4K2R w K - 0 1"), "0-0"))
        assertThrows<IllegalMoveException> { San.parse(Position.START, "Nf6") }
    }

    @Test
    fun `round trip over a full game`() {
        val sans = "e4 e5 Nf3 Nc6 Bb5 a6 Ba4 Nf6 O-O Be7 Re1 b5 Bb3 d6 c3 O-O h3 Nb8 d4 Nbd7 c4 c6 cxb5 axb5 Nc3 Bb7 Bg5 b4 Nb1 h6 Bh4 c5 dxe5 Nxe4 Bxe7 Qxe7 exd6 Qf6 Nbd2 Nxd6 Nc4 Nxc4 Bxc4 Nb6 Ne5 Rae8 Bxf7+ Rxf7 Nxf7 Rxe1+ Qxe1 Kxf7 Qe3 Qg5 Qxg5 hxg5 b3 Ke6 a3 Kd6 axb4 cxb4 Ra5 Nd5 f3 Bc8 Kf2 Bf5 Ra7 g6 Ra6+ Kc5 Ke1 Nf4 g3 Nxh3 Kd2 Kb5 Rd6 Kc5 Ra6 Nf2 g4 Bd3 Re6".split(" ")
        val game = Game.fromSanMoves(sans)
        assertEquals(sans, game.sanMoves())
    }
}
