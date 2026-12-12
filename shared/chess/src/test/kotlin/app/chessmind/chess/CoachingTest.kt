package app.chessmind.chess

import app.chessmind.chess.bot.Candidate
import app.chessmind.chess.coach.CriticalMoment
import app.chessmind.chess.coach.HeldMoveDetector
import app.chessmind.chess.coach.HoldReason
import app.chessmind.chess.coach.Threats
import app.chessmind.chess.uci.UciScore
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CoachingTest {

    private fun c(p: Position, san: String, cp: Int, rank: Int = 1) = Candidate(San.parse(p, san), UciScore.Cp(cp), rank)
    private fun sq(name: String) = Squares.parse(name)

    // Italian: White to move. Nd4?? walks into ...exd4 / ...Nxd4 / ...Bxd4 (the onboarding demo position).
    private val italian = Position.fromFen("r1bq1rk1/ppp2ppp/2np1n2/2b1p3/2B1P3/2PP1N2/PP3PPP/RNBQ1RK1 w - - 0 7")

    @Test
    fun `holds a move that hangs a knight and names attackers and defenders`() {
        val move = San.parse(italian, "Nd4")
        val after = italian.play(move)
        val reply = Candidate(San.parse(after, "exd4"), UciScore.Cp(260), 1)
        val hold = HeldMoveDetector.assess(italian, move, listOf(c(italian, "Re1", 30)), reply, 180, null)
        assertNotNull(hold)
        assertEquals(290, hold.lossCp)
        val r = assertIs<HoldReason.LosesPiece>(hold.reason)
        assertEquals(sq("d4"), r.victim)
        assertEquals(PieceType.KNIGHT, r.piece.type)
        assertEquals(listOf("c5", "e5", "c6").map(::sq).sorted(), r.attackers.sorted())
        assertEquals(listOf(sq("c3")), r.defenders)
        assertEquals("f1e1", hold.better!!.uci())
    }

    @Test
    fun `thresholds follow the coaching level`() {
        val move = San.parse(italian, "h3")
        val after = Candidate(San.parse(italian.play(move), "d5"), UciScore.Cp(170), 1)
        val before = listOf(c(italian, "Re1", 30))
        assertNull(HeldMoveDetector.assess(italian, move, before, after, 300, null), "Subtle ignores a 2-pawn slip")
        assertNotNull(HeldMoveDetector.assess(italian, move, before, after, 180, null), "Guided holds it")
    }

    @Test
    fun `cooldown suppresses mistakes but never blunders`() {
        val move = San.parse(italian, "Nd4")
        val reply = Candidate(San.parse(italian.play(move), "exd4"), UciScore.Cp(260), 1)
        val before = listOf(c(italian, "Re1", 30))
        assertNull(HeldMoveDetector.assess(italian, move, before, reply, 180, pliesSinceLastHold = 4))
        val bigReply = reply.copy(score = UciScore.Cp(700))
        assertNotNull(HeldMoveDetector.assess(italian, move, before, bigReply, 180, pliesSinceLastHold = 4))
    }

    @Test
    fun `allowing mate is always held, even during the cooldown`() {
        // 1.e4 e5 2.f3: now g4?? allows ...Qh4#.
        val pos = Position.fromFen("rnbqkbnr/pppp1ppp/8/4p3/4P3/5P2/PPPP2PP/RNBQKBNR w KQkq - 0 2")
        val g4 = San.parse(pos, "g4")
        val mate = Candidate(San.parse(pos.play(g4), "Qh4#"), UciScore.Mate(1), 1)
        val hold = HeldMoveDetector.assess(pos, g4, listOf(c(pos, "Nc3", -40)), mate, 300, pliesSinceLastHold = 2)
        val reason = assertIs<HoldReason.AllowsMate>(hold!!.reason)
        assertEquals(1, reason.mateIn)
        assertEquals("d8h4", reason.reply!!.uci())
    }

    @Test
    fun `no hold when the position is already hopeless or still clearly winning`() {
        val move = San.parse(italian, "Nd4")
        val reply = Candidate(San.parse(italian.play(move), "exd4"), UciScore.Cp(260), 1)
        assertNull(HeldMoveDetector.assess(italian, move, listOf(c(italian, "Re1", -900)), reply, 180, null))
        val stillWinning = reply.copy(score = UciScore.Cp(-600))
        assertNull(HeldMoveDetector.assess(italian, move, listOf(c(italian, "Re1", 1200)), stillWinning, 180, null))
    }

    @Test
    fun `critical moments need a clear gap in an open game`() {
        assertTrue(CriticalMoment.isCritical(italian, listOf(c(italian, "Re1", 40), c(italian, "h3", -150, 2))))
        assertTrue(!CriticalMoment.isCritical(italian, listOf(c(italian, "Re1", 40), c(italian, "h3", 10, 2))))
        assertTrue(!CriticalMoment.isCritical(italian, listOf(c(italian, "Re1", 900), c(italian, "h3", 100, 2))))
    }

    @Test
    fun `finds the opponent's threat with a null move`() {
        // Black to move would play ...Bxf2+? No: here Black threatens nothing; White's knight on g5 after h6 is attacked.
        val p = Position.fromFen("r1bqkb1r/pppp1pp1/2n2n1p/4p1N1/2B1P3/8/PPPP1PPP/RNBQK2R w KQkq - 0 5")
        val nm = Threats.nullMove(p)!!
        assertEquals(Side.BLACK, nm.sideToMove)
        val hxg5 = San.parse(nm, "hxg5")
        val t = Threats.threat(p, hxg5, current = UciScore.Cp(20), threatScore = UciScore.Cp(280))
        assertNotNull(t)
        assertEquals(sq("g5"), t.target)
        assertEquals(PieceType.KNIGHT, t.piece.type)
        assertNull(Threats.threat(p, hxg5, current = UciScore.Cp(20), threatScore = UciScore.Cp(40)), "no real gain, no threat")
        assertNull(Threats.nullMove(Position.fromFen("4k3/8/8/8/8/8/4r3/4K3 w - - 0 1")), "in check: no null move")
    }
}
