package app.chessmind.chess.review

import app.chessmind.chess.Game
import app.chessmind.chess.Move
import app.chessmind.chess.PieceType
import app.chessmind.chess.Position
import app.chessmind.chess.Side
import app.chessmind.chess.Squares
import app.chessmind.chess.bot.Candidate
import app.chessmind.chess.uci.UciScore
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GameReviewTest {
    private fun sq(n: String) = Squares.parse(n)

    /**
     * Two Knights, Fried Liver line, the player has Black. Scores are made up (side to move's view) but shaped like a
     * real game: 3…Nf6 is the only good move, 5…Nxd5? lets White take on f7.
     */
    private val uci = listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1c4", "g8f6", "f3g5", "d7d5", "e4d5", "f6d5", "g5f7")
    private val game = Game.fromUciMoves(uci)
    private val positions = (0..uci.size).map(game::positionAt)
    private val moves = uci.map(Move::fromUci)

    private fun lines(ply: Int, vararg l: Pair<String, Int>) =
        l.mapIndexed { k, (m, cp) -> Candidate(Move.fromUci(m), UciScore.Cp(cp), k + 1) }.also { c ->
            c.forEach { assertTrue(it.move in positions[ply].legalMoves(), "${it.move} legal at ply $ply") }
        }

    private val analyses = listOf(
        lines(0, "e2e4" to 20, "d2d4" to 18),
        lines(1, "e7e5" to -20, "c7c5" to -25),
        lines(2, "g1f3" to 25, "b1c3" to 15),
        lines(3, "b8c6" to -25, "d7d6" to -40),
        lines(4, "f1c4" to 30, "f1b5" to 30),
        lines(5, "g8f6" to -30, "f8e7" to -170),
        lines(6, "f3g5" to 30, "d2d3" to 25),
        lines(7, "d7d5" to -30, "f8c5" to -120),
        lines(8, "e4d5" to 30, "c4d5" to -60),
        lines(9, "c6a5" to -30, "f6d5" to -250),
        lines(10, "g5f7" to 250, "d2d4" to 220).map { c -> if (c.rank == 1) c.copy(pv = listOf("g5f7", "e8f7", "d1f3").map(Move::fromUci)) else c },
        lines(11, "e8f7" to -250),
    )

    @Test
    fun `finds the turning point and the only move`() {
        val r = GameReviewer.review(positions, moves, analyses, Side.BLACK)
        assertEquals(12, r.evals.size)
        assertEquals(20, r.evals[0])
        assertEquals(250, r.evals[11]) // White's view
        assertEquals(listOf(MomentKind.GOOD_MOVE, MomentKind.TURNING_POINT), r.moments.map { it.kind })

        val good = r.moments[0]
        assertEquals(5, good.ply)
        assertEquals(Move.fromUci("g8f6"), good.played)
        assertNull(good.better)

        val turn = r.moments[1]
        assertEquals(9, turn.ply)
        assertEquals(Move.fromUci("c6a5"), turn.better)
        assertEquals(220, turn.lossCp)
        assertEquals(Move.fromUci("g5f7"), turn.reply)
        // Nxf7 can be taken back, so no pawn is "lost": the point is what the knight attacks.
        assertTrue(turn.playedFacts.none { it is Fact.LosesPiece })
        assertEquals(listOf(sq("d8"), sq("h8")), turn.playedFacts.filterIsInstance<Fact.AllowsFork>().single().targets)

        // Every move gets a note; 5...Nxd5 (−220 cp from an equal game) is a blunder, 3...Nf6 the engine's move.
        assertEquals(11, r.notes.size)
        assertEquals(MoveQuality.BLUNDER, r.notes[9].quality)
        assertEquals(Move.fromUci("c6a5"), r.notes[9].best)
        // 3...Nf6 is theory (the Two Knights), so it's a book move; the blunder isn't, even though the line is named.
        assertEquals(MoveQuality.BOOK, r.notes[5].quality)
        assertEquals("Italian Game", r.opening.opening?.family)
        assertTrue(r.accuracy(Side.WHITE)!! > r.accuracy(Side.BLACK)!!)
        // The blunder is the game's turning point, and the only critical moment.
        val key = r.keyAt(9)
        assertEquals(Importance.CRITICAL, key?.importance)
        assertEquals(KeyReason.TURNING_POINT, key?.reason)
        assertEquals(1, r.keyMoments.count { it.importance == Importance.CRITICAL })
        assertEquals(Move.fromUci("g5f7"), r.notes[9].reply)
        assertEquals(4, r.counts(Side.BLACK)[MoveQuality.BOOK]) // 1…e5, 2…Nc6, 3…Nf6, 4…d5

        assertNull(r.summary.ledUntilMove)
        assertEquals(6, r.summary.turnedAtMove)
    }

    @Test
    fun `a knight check on two pieces is a fork`() {
        // White knight d5 can jump to c7: check on e8, and the rook on a8 hangs.
        val p = Position.fromFen("r3k3/8/8/3N4/8/8/8/4K3 w - - 0 1")
        val facts = GameReviewer.factsOf(p, Move.fromUci("d5c7"), emptyList())
        assertTrue(Fact.Check in facts)
        val fork = assertIs<Fact.Fork>(facts.single { it is Fact.Fork })
        assertEquals(listOf(sq("a8"), sq("e8")), fork.targets)
    }

    @Test
    fun `a piece that is simply taken doesn't fork`() {
        // Nc7+ but the black rook on c8 just takes it, and nothing else is attacked twice.
        val p = Position.fromFen("2r1k3/8/8/3N4/8/8/8/4K3 w - - 0 1")
        val after = p.play(Move.fromUci("d5c7"))
        assertNull(GameReviewer.fork(after, sq("c7")))
    }

    @Test
    fun `a missed forcing win is a missed chance, with its facts`() {
        // White to move could play Nc7+ (fork); played Kd2 instead and the position stayed level.
        val start = Position.fromFen("r3k3/8/8/3N4/8/8/8/4K3 w - - 0 1")
        val g = Game.fromUciMoves(listOf("e1d2", "a8a7"), start)
        val ps = (0..2).map(g::positionAt)
        val an = listOf(
            listOf(Candidate(Move.fromUci("d5c7"), UciScore.Cp(500), 1), Candidate(Move.fromUci("e1d2"), UciScore.Cp(0), 2)),
            listOf(Candidate(Move.fromUci("a8a7"), UciScore.Cp(0), 1)),
            listOf(Candidate(Move.fromUci("d2e3"), UciScore.Cp(0), 1)),
        )
        val r = GameReviewer.review(ps, listOf(Move.fromUci("e1d2"), Move.fromUci("a8a7")), an, Side.WHITE)
        val m = r.moments.single()
        assertEquals(MomentKind.TURNING_POINT, m.kind) // the costliest move is reported once, as the turning point
        assertEquals(Move.fromUci("d5c7"), m.better)
        assertNotNull(m.betterFacts.filterIsInstance<Fact.Fork>().singleOrNull())
    }

    @Test
    fun `a checkmate at the end is scored as decided`() {
        val g = Game.fromUciMoves(listOf("f2f3", "e7e5", "g2g4", "d8h4"))
        val ps = (0..4).map(g::positionAt)
        val mv = listOf("f2f3", "e7e5", "g2g4", "d8h4").map(Move::fromUci)
        val an = listOf(
            listOf(Candidate(Move.fromUci("e2e4"), UciScore.Cp(20), 1)),
            listOf(Candidate(Move.fromUci("e7e5"), UciScore.Cp(60), 1)),
            listOf(Candidate(Move.fromUci("e2e4"), UciScore.Cp(-50), 1), Candidate(Move.fromUci("g2g4"), UciScore.Mate(-1), 2)),
            listOf(Candidate(Move.fromUci("d8h4"), UciScore.Mate(1), 1)),
            emptyList(),
        )
        val r = GameReviewer.review(ps, mv, an, Side.WHITE)
        assertEquals(-Review.CAP, r.evals.last())
        val turn = r.moments.single { it.kind == MomentKind.TURNING_POINT }
        assertEquals(2, turn.ply)
        assertEquals(Move.fromUci("e2e4"), turn.better)
        assertTrue(turn.playedFacts.any { it is Fact.AllowsMate && it.moves == 1 })
    }

    private val forkStart = Position.fromFen("r3k3/8/8/3N4/8/8/8/4K3 w - - 0 1")

    /** One White move from [forkStart] with the given engine lines (no book: a set-up position). */
    private fun one(played: String, vararg l: Pair<String, Int>): MoveNote {
        val g = Game.fromUciMoves(listOf(played), forkStart)
        val ps = (0..1).map(g::positionAt)
        val an = listOf(
            l.mapIndexed { k, (m, cp) -> Candidate(Move.fromUci(m), UciScore.Cp(cp), k + 1) },
            listOf(Candidate(ps[1].legalMoves().first(), UciScore.Cp(0), 1)),
        )
        return GameReviewer.review(ps, listOf(Move.fromUci(played)), an, Side.WHITE).notes.single()
    }

    @Test
    fun `a winning fork let go is a missed win and a missed tactic`() {
        val n = one("e1d2", "d5c7" to 500, "e1d2" to 0)
        assertEquals(MoveQuality.MISSED_WIN, n.quality)
        assertTrue(MoveTag.MISSED_TACTIC in n.tags)
        assertTrue(n.quality.isError)
    }

    @Test
    fun `the only move that holds is great, and missing it is a missed draw`() {
        val found = one("e1d2", "e1d2" to 0, "e1e2" to -300, "e1f2" to -320)
        assertEquals(MoveQuality.GREAT, found.quality)
        assertTrue(MoveTag.ONLY_MOVE in found.tags)

        val missed = one("e1e2", "e1d2" to 0, "e1e2" to -300)
        assertEquals(MoveQuality.MISSED_DRAW, missed.quality)
    }

    @Test
    fun `small differences are not dramatised`() {
        // Second best close behind: the best move is just Best, not Great.
        assertEquals(MoveQuality.BEST, one("e1d2", "e1d2" to 30, "e1e2" to 10).quality)
        // A move 20 cp worse than the best is Excellent; 40 cp is Good (60 would be an inaccuracy near equality).
        assertEquals(MoveQuality.EXCELLENT, one("e1e2", "e1d2" to 30, "e1e2" to 10).quality)
        assertEquals(MoveQuality.GOOD, one("e1e2", "e1d2" to 30, "e1e2" to -10).quality)
    }

    @Test
    fun `key moments are capped and a decided game stays moderate`() {
        assertEquals(4, GameReviewer.keyLimit(10))
        assertEquals(10, GameReviewer.keyLimit(60))
        // Already +8: letting more of it go is never critical.
        val n = one("e1e2", "d5c7" to 800, "e1e2" to 450)
        val keys = GameReviewer.keyMoments(listOf(n), app.chessmind.chess.opening.OpeningInfo(null, 0), 1)
        assertTrue(keys.all { it.importance >= Importance.MODERATE }, "$keys")
    }
}
