# The island

A playable 3D world for the whole app, replacing the dark "Night Match" screens. The island is an 8×8 board, you are a pawn on e2, and every screen is a place you can walk to. The files in `www/` run in two places:

- **In the Android app**, packaged by `android/feature/world` and shown first when the app opens. Stockfish plays and judges; games, reviews, settings and the skill map are the app's own.
- **In a browser**, as a prototype on its own. It then uses its own small search, sample skill history, and the browser's storage.

There is no build step: change a file here and both change.

| Place | Square | Replaces |
|---|---|---|
| Crossroads | e2 | Home |
| Daisy Patch, Lookout Hill, Frostkeep, Long Garden, Fork Farm, Ember Crater, Oddwood | c3, g3, b7, b5, g4, g7, e7 | The seven AI opponents (500 to 1300) and pre-game |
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

**How far to trust the verdicts.** In the app they come from Stockfish. In a browser they come from a small JavaScript search. On 240 moves from bot games labelled by Stockfish 16 at depth 13, it flagged 74 of 120 real mistakes (24 of 28 blunders), praised 7 of them, and called 3 of 120 sound moves mistakes. The search was tuned while looking at this same set, so expect somewhat worse on new games.

### Known gap in the app's coach

`Reasons.bad` only says a move "misses" something when the best line wins material, so a missed mate gets no reason of its own.

## Learning and habit

- **Your path** (`js/path.js`): six stages from Pawn to Champion (safe pieces, free material, checkmate, forks, pins and skewers, endgames). Each is a two-card lesson, puzzles (eight solved first time) and a goal to meet in a real game.
- **Puzzles** (`js/puzzles.js`): 40 per theme from the Lichess puzzle database (CC0), written by `node tools/puzzles/make.js lichess_db_puzzle.csv`.
- **Today**: three positions, your own due mistakes first, with a day streak.
- **Three moments**: after a game, replay its three costliest positions on the board. The full walk on Memory Lane is optional.
- **Honest progress**: a win that leaned on shown hints (more than one) or takebacks (more than three) pays less and lights no lamp.

## Run

Serve `www/` over HTTP and open `index.html`. Nothing is loaded from the network: three.js r166 and the fonts are in `www/vendor`, with their licences. Add `#lite` for the lowest graphics setting.

To try the page against the real app code and a real Stockfish without a phone, see `WorldServer` in `android/feature/world/src/test`. It answers the messages below over HTTP; give the page a `window.chessmind` that posts to it.

## How the page talks to the app

`js/app.js` holds a message port that Android gives only to this page (`addWebMessageListener`). The page sends `{id, op, ...}` and gets `{id, r}` or `{id, e}`; the app also sends news as `{ev, d}`. Kotlin's side is `WorldApi.kt`.

| `op` | What it does |
|---|---|
| `boot` | Settings, saved island, starting rating, unfinished games, skill map |
| `search` | Stockfish's best lines in a position |
| `pick` | The rival's move, from the app's bots and opening book |
| `game` | Keeps the game after every move; a finished one is reviewed |
| `games`, `review` | Finished games; Stockfish's lines for each position of one |
| `save`, `prefs`, `onboard` | The island's own state; shared settings; the first question |
| `ai` | The AI coach, when the app has a route to one |
| `ready`, `failed`, `buzz`, `go` | Loaded; couldn't start; vibrate; open a classic screen |

`js/engine.js` turns Stockfish's lines into the answers `chess.js` gives, so the coaching code is the same in both places. If Stockfish can't run, the page says so and uses its own search.

## Code

- `js/chess.js`: rules and search, also the Worker. Two run: one plays, one explains. In the app it only stands in if Stockfish can't run.
- `js/world.js`: height field, terrain, grass, water, sky, places. `js/kit.js`: geometry, particles, sound.
- `js/flat.js`, `js/pieces2d.js`: the 2D board and its pieces. `js/board.js` passes every call on to it, so both boards always show the same position.
- `js/board.js`, `js/match.js`, `js/lane.js`: boards, play and coaching, game review.
- `js/actors.js`, `js/main.js`: the pawn, the coach, camera, input, HUD, saving. `js/data.js`: all content.
