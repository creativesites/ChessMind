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

2D pieces are the cburnett set (GPLv2+, Colin M.L. Burnett), as in prototype-v3. On the 3D board the rival's pieces are always dark, with their own colour kept for the trim, and each type has its own top.

## Run

Serve this folder over HTTP and open `index.html`. three.js r166 comes from jsDelivr. Add `#lite` for the lowest graphics setting.

## Code

- `js/chess.js`: rules and search, also the Worker. Demo strength; the app keeps Stockfish.
- `js/world.js`: height field, terrain, grass, water, sky, places. `js/kit.js`: geometry, particles, sound.
- `js/flat.js`, `js/pieces2d.js`: the 2D board and its pieces. `js/board.js` passes every call on to it, so both boards always show the same position.
- `js/board.js`, `js/match.js`, `js/lane.js`: boards, play and coaching, game review.
- `js/actors.js`, `js/main.js`: the pawn, the coach, camera, input, HUD, saving. `js/data.js`: all content.
