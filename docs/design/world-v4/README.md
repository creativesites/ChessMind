# ChessMind prototype v4: the island

A playable 3D world for the whole app, replacing the dark "Night Match" screens. The island is an 8×8 board, you are a pawn on e2, and every screen is a place you can walk to. Concept only: the Android app is unchanged.

| Place | Square | Replaces |
|---|---|---|
| Crossroads | e2 | Home |
| Frostkeep, Long Garden, Fork Farm, Ember Crater, Oddwood | b7, b5, g4, g7, e7 | The five AI opponents and pre-game |
| Coach's Grove | b3 | Coach tab, skill map (eight trees), Think it through |
| Memory Lane | e4 | Games and review: a finished game as a path whose height is the advantage |
| Open Harbour | h3 | Online play (a sample rival; there is no networking) |
| Workshop | f2 | Settings, board colours, coach voice, sky |
| Promotion Gate | e8 | Progress: one lamp per rival beaten |

Kept from the app: opponents, ratings, traits and quotes; the held move in three voices; coached and rated rules; the Staunton profiles; and the colour roles (gold is you, emerald is the coach, coral is danger).

## Playing chess

The 2D board is the default (`js/flat.js`): drag, tap or use the arrow keys, with coordinates, captured pieces, a move list and coach arrows. The rival and the world stay in view beside it. The button at the top right switches to the 3D board and back at any move; the choice is saved, and it is also in the pre-game and Workshop screens. Memory Lane shows the same 2D board in its card.

2D pieces are our own set, drawn in `js/pieces2d.js`: rounded shapes with one bold outline. No third-party art. On the 3D board the rival's pieces are always dark, with their own colour kept for the trim, and each type has its own top.

## Teaching

Ported from the Android app's teaching work (`claude/nice-lovelace-wx2gst`, draft PR #2), with the same rule: a claim comes from the board or an engine line, or it isn't made.

| In the app | Here |
|---|---|
| Reasons, exchanges, plans, game story (`shared/chess/.../explain`) | `js/teach.js` |
| Six opening lessons and the opponents' books | `js/lessons.js`, generated from the Kotlin |
| Held moves, feedback, lesson coach, plan coach | `js/match.js` |
| Guided review that asks before it tells | `js/lane.js`, on Memory Lane |
| Positions that return after 1, 3, 7 and 21 days; the habit to watch next game | `S.prac` and `S.focus`, in the Coach's Grove |
| AI coach prompts and answer check | `js/ai.js` |

New here: a verdict and reason after every coached move, a word when the rival slips, and **Ask**, a question box about the position on the board. The AI coach only appears where the page can reach Claude (inside a claude.ai artifact). It gets chess facts and an allowed list of moves; an answer that names any other move is not shown. Without it, the built-in words do everything except typed questions.

**How far to trust the verdicts.** This is a small JavaScript search, not Stockfish. On 240 moves from bot games labelled by Stockfish 16 at depth 13, it flagged 74 of 120 real mistakes (24 of 28 blunders), praised 7 of them, and called 3 of 120 sound moves mistakes. The search was tuned while looking at this same set, so expect somewhat worse on new games. The app keeps Stockfish.

### Notes for the Android branch

Found while porting; by reading the code, not by running it there.

- `LineResult.unmatched` cancels equal pieces from the start of the line. When two equal pieces are taken and one is given back, the coach names the later one ("wins the bishop on c8" for a move that takes on e7). Cancelling from the end names the right one.
- `Reasons.bad` only says a move "misses" something when the best line wins material, so a missed mate gets no reason of its own.

## Run

Serve this folder over HTTP and open `index.html`. three.js r166 comes from jsDelivr. Add `#lite` for the lowest graphics setting.

## Code

- `js/chess.js`: rules and search, also the Worker. Two run: one plays, one explains. Demo strength; the app keeps Stockfish.
- `js/world.js`: height field, terrain, grass, water, sky, places. `js/kit.js`: geometry, particles, sound.
- `js/flat.js`, `js/pieces2d.js`: the 2D board and its pieces. `js/board.js` passes every call on to it, so both boards always show the same position.
- `js/board.js`, `js/match.js`, `js/lane.js`: boards, play and coaching, game review.
- `js/actors.js`, `js/main.js`: the pawn, the coach, camera, input, HUD, saving. `js/data.js`: all content.
