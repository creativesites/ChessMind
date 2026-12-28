package app.chessmind.chess.opening

import app.chessmind.chess.Game
import app.chessmind.chess.Move
import app.chessmind.chess.Position
import app.chessmind.chess.San
import app.chessmind.chess.Side

/** The move the lesson wants from the player: [ask] makes them look for it, [why] says what it does once they've played it. */
data class LessonStep(val move: Move, val san: String, val ask: String, val why: String)

/** An opponent's move in the lesson. The heaviest [weight] is the main line. [note] says what the move is about. */
data class LessonReply(val move: Move, val san: String, val weight: Int, val note: String)

/** Another move players often try here. [isError] is false for a good move that belongs to a different opening. */
data class LessonDetour(val move: Move, val san: String, val text: String, val isError: Boolean)

/**
 * An opening taught by playing it (docs/design/TEACHING_PLAN.md §3.2). Positions are looked up by key, so lines that
 * transpose share their steps. Every line ends on a move of the player's.
 */
class OpeningLesson internal constructor(
    val id: String,
    val name: String,
    val side: Side,
    /** One line for the lesson picker. */
    val blurb: String,
    /** The position that says "this is the opening being played" in a normal game. */
    private val recognisedAt: String,
    private val steps: Map<String, LessonStep>,
    private val replies: Map<String, List<LessonReply>>,
    private val detours: Map<String, List<LessonDetour>>,
    /** The end of the lesson: what the player has, what to do next and what to look out for. */
    val achieved: String,
    val plan: String,
    val watchFor: String,
) {
    /** The player's move here, or null when the lesson has nothing (more) to say. */
    fun step(position: Position): LessonStep? = steps[Openings.key(position)]

    fun replies(position: Position): List<LessonReply> = replies[Openings.key(position)].orEmpty()

    /** What the opponent's move that led to the end of [game] was about. */
    fun note(game: Game): String? {
        val last = game.lastMove ?: return null
        return replies(game.positionAt(game.plyCount - 1)).firstOrNull { it.move == last }?.note
    }

    fun detour(position: Position, move: Move): LessonDetour? = detours[Openings.key(position)].orEmpty().firstOrNull { it.move == move }

    /** Every position the lesson knows, and the detours at one: for tests. */
    internal fun positions(): Set<String> = steps.keys + replies.keys + detours.keys

    internal fun detours(position: Position): List<LessonDetour> = detours[Openings.key(position)].orEmpty()

    /** [game] has become this opening, it is the player's turn and the lesson can take it from here. */
    fun fits(game: Game): Boolean = step(game.position) != null && (0..game.plyCount).any { Openings.key(game.positionAt(it)) == recognisedAt }

    /** The player makes [move] later on in some line, so it's the order that is off, not the idea. */
    fun comesLater(position: Position, move: Move): Boolean {
        val seen = mutableSetOf<String>()
        fun search(p: Position): Boolean {
            if (!seen.add(Openings.key(p))) return false
            step(p)?.let { s -> return s.move == move || search(p.play(s.move)) }
            return replies(p).any { search(p.play(it.move)) }
        }
        val s = step(position) ?: return false
        return search(position.play(s.move))
    }

    /**
     * The opponent's move for this run: the main line first, then whatever the player has practised least.
     *
     * @param finished the lines played to the end before, as UCI moves joined by spaces.
     */
    fun nextReply(game: Game, finished: Collection<String>): LessonReply? {
        val options = replies(game.position)
        return options.minWithOrNull(
            compareBy<LessonReply> { r -> through(paths, game, r).all { it in finished } }
                .thenBy { r -> through(finished, game, r).size }
                .thenByDescending { it.weight },
        )
    }

    private fun through(lines: Collection<String>, game: Game, r: LessonReply): List<String> {
        val path = path(game.play(r.move))
        return lines.filter { it == path || it.startsWith("$path ") }
    }

    private val paths: List<String> by lazy { lines().map(::path) }

    /** Every complete line, for tests and for counting progress. */
    fun lines(): List<Game> {
        val out = mutableListOf<Game>()
        fun walk(g: Game) {
            val s = step(g.position)
            if (s != null) {
                walk(g.play(s.move))
                return
            }
            val r = replies(g.position)
            if (r.isEmpty()) out += g else r.forEach { walk(g.play(it.move)) }
        }
        walk(Game())
        return out
    }

    companion object {
        fun path(game: Game): String = game.moves.joinToString(" ") { it.uci() }
    }
}

/** Builds a lesson from paths in plain notation ("e4 e5 Nf3"). A wrong or illegal move fails as soon as it's loaded. */
internal class LessonBuilder(
    private val id: String,
    private val name: String,
    private val side: Side,
    private val blurb: String,
    private val recognisedAt: String,
) {
    private val steps = LinkedHashMap<String, LessonStep>()
    private val replies = LinkedHashMap<String, MutableList<LessonReply>>()
    private val detours = LinkedHashMap<String, MutableList<LessonDetour>>()
    var achieved = ""
    var plan = ""
    var watchFor = ""

    private fun at(path: String, turn: Side): Position {
        val p = path.split(' ').filter { it.isNotEmpty() }.fold(Game()) { g, san -> g.play(san) }.position
        require(p.sideToMove == turn) { "$id: not $turn's turn after '$path'" }
        return p
    }

    fun you(path: String, san: String, ask: String, why: String) {
        val p = at(path, side)
        require(steps.put(Openings.key(p), LessonStep(San.parse(p, san), san, ask, why)) == null) { "$id: two steps after '$path'" }
    }

    fun they(path: String, san: String, weight: Int, note: String) {
        val p = at(path, side.opposite)
        replies.getOrPut(Openings.key(p)) { mutableListOf() } += LessonReply(San.parse(p, san), san, weight, note)
    }

    private fun detour(path: String, san: String, text: String, isError: Boolean) {
        val p = at(path, side)
        detours.getOrPut(Openings.key(p)) { mutableListOf() } += LessonDetour(San.parse(p, san), san, text, isError)
    }

    /** A good move that leaves this opening. */
    fun other(path: String, san: String, text: String) = detour(path, san, text, false)

    /** A move that goes wrong. */
    fun wrong(path: String, san: String, text: String) = detour(path, san, text, true)

    fun build() = OpeningLesson(id, name, side, blurb, Openings.key(at(recognisedAt)), steps, replies, detours, achieved, plan, watchFor)

    private fun at(path: String): Position = path.split(' ').fold(Game()) { g, san -> g.play(san) }.position
}

internal fun lesson(id: String, name: String, side: Side, blurb: String, recognisedAt: String, content: LessonBuilder.() -> Unit): OpeningLesson =
    LessonBuilder(id, name, side, blurb, recognisedAt).apply(content).build()
