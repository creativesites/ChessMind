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

## Run

Serve this folder over HTTP and open `index.html`. three.js r166 comes from jsDelivr. Add `#lite` for the lowest graphics setting.

## Code

- `js/chess.js`: rules and search, also the Worker. Demo strength; the app keeps Stockfish.
- `js/world.js`: height field, terrain, grass, water, sky, places. `js/kit.js`: geometry, particles, sound.
- `js/board.js`, `js/match.js`, `js/lane.js`: boards, play and coaching, game review.
- `js/actors.js`, `js/main.js`: the pawn, the coach, camera, input, HUD, saving. `js/data.js`: all content.
