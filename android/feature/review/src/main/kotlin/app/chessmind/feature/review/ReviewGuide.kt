package app.chessmind.feature.review

import app.chessmind.chess.Game
import app.chessmind.chess.Side
import app.chessmind.chess.explain.GameStory
import app.chessmind.chess.explain.Plans
import app.chessmind.chess.review.Importance
import app.chessmind.chess.review.KeyMoment
import app.chessmind.chess.review.Phase
import app.chessmind.chess.review.Review

/** How Next moves through the game. Switching keeps the place. */
enum class ReviewMode(val label: String) { KEY("Key moments"), EVERY("Every move") }

enum class ReviewStage { START, WALK, FINISH }

/** A part of the game, with what it was about. */
data class Chapter(val phase: Phase, val title: String, val text: String)

/** A move the guided review stops at: a key moment, the start of a chapter, or both. */
data class Stop(val ply: Int, val key: KeyMoment? = null, val chapter: Chapter? = null)

/**
 * The guided path through a game (docs/design/TEACHING_PLAN.md §3.4): the key moments of both sides in order, and a
 * stop where each part of the game begins.
 */
object ReviewGuide {
    /** A chapter starting this close before a key moment is told at that moment, not at a stop of its own. */
    private const val MERGE_PLIES = 3

    fun stops(review: Review, game: Game, player: Side): List<Stop> {
        val keys = review.keyMoments.filter { it.importance != Importance.INFO }.associateBy { it.ply }
        val stops = keys.mapValues { (ply, k) -> Stop(ply, k) }.toMutableMap()
        chapters(review, game, player).forEach { (start, chapter) ->
            val ply = stops.keys.filter { it in start..start + MERGE_PLIES && stops[it]?.chapter == null }.minOrNull() ?: start
            stops[ply] = (stops[ply] ?: Stop(ply)).copy(chapter = chapter)
        }
        return stops.values.sortedBy { it.ply }
    }

    /** Where each phase begins, and what to know about it. The opening is told where the game left the book. */
    private fun chapters(review: Review, game: Game, player: Side): List<Pair<Int, Chapter>> {
        val notes = review.notes
        if (notes.isEmpty()) return emptyList()
        val name = review.opening.opening?.family
        val book = review.opening.bookPlies
        return Phase.entries.mapNotNull { phase ->
            val first = notes.firstOrNull { it.phase == phase }?.ply ?: return@mapNotNull null
            val accuracy = review.accuracy(player, phase)?.let { " Your accuracy here was $it%." }.orEmpty()
            when (phase) {
                Phase.OPENING -> {
                    val at = book.coerceIn(0, notes.size - 1)
                    val text = when {
                        name == null -> "The goals in any opening: get your pieces out, take a share of the centre and castle."
                        book < notes.size -> "You played the $name. Known theory ends here, after ${moves(book)}: from now on the ideas matter more than the moves."
                        else -> "You played the $name, and the game stayed in known theory."
                    }
                    at to Chapter(phase, "The opening", text + accuracy)
                }
                Phase.MIDDLEGAME -> first to Chapter(phase, "The middlegame", (plan(review, game, player, first) ?: "From here a plan matters more than single moves: look for your least active piece and a target to aim at.") + accuracy)
                Phase.ENDGAME -> {
                    val ending = Plans.ending(game.positionAt(first))
                    first to Chapter(phase, "The endgame", (ending?.let { "This is ${it.label}. ${Plans.technique(it)}" } ?: "Few pieces are left.") + accuracy)
                }
            }
        }
    }

    /** The plan the player had when the middlegame began, if the engine's lines show one; with a look back at the opening. */
    private fun plan(review: Review, game: Game, player: Side, from: Int): String? {
        val note = review.notes.drop(from).firstOrNull { it.mover == player } ?: return null
        val plan = Plans.of(game.positionAt(note.ply), note.lines).firstOrNull() ?: return null
        val story = GameStory.of(Game.fromUciMoves(game.moves.take(note.ply).map { it.uci() }, game.positionAt(0)), player)
        return "From here a plan matters more than single moves. ${plan.text}" + (story.recall?.let { " $it" } ?: "")
    }

    private fun moves(plies: Int): String = ((plies + 1) / 2).let { if (it == 1) "1 move" else "$it moves" }
}
