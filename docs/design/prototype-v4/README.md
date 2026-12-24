# Prototype v4: match screen redesign

A playable web prototype of a new match screen. It is a design proposal: nothing under `android/` has changed.

## Open it

Serve the folder over HTTP (the engine runs in a Web Worker) and open `index.html`:

```sh
python3 -m http.server 8000 --directory docs/design/prototype-v4
```

three.js r147 and the fonts load from a CDN, so it needs a network connection.

To jump straight to the new behaviour, open the ••• menu and pick **Try a moment**.

## What is new

- **Sage, a 3D coach.** An owl that blinks, follows the board, talks and reacts to the position.
- **Comments on moves that matter.** Both sides' moves are classified (brilliant, great, best, book, inaccuracy,
  mistake, blunder, miss, threat, chance). The coach speaks on some of them, not all; "How much Sage says" sets how often.
- **A new 3D board.** Drag to orbit, pinch or scroll to zoom, camera presets, tap or drag to move. Taps prefer legal
  destinations, so a tall piece does not hide the square behind it.
- **In-game review.** An evaluation graph, per-side tallies and jumps between key moments.

The current match features are carried over: coach levels, held moves, Think it through, staged hints, takeback, move
confirmation, draw offers, resign, clocks, 2D board, board themes, piece sets and the five opponents.

## What is a stand-in

| Here | In the app |
| --- | --- |
| `js/engine.js`, a shallow alpha-beta search | Stockfish |
| `js/coach.js`, rule-based comments | `CoachCopy`, or Gemini for the wording |
| `js/stage3d.js` (three.js) | `core/board3d` (Filament) |
| `js/owl.js`, a procedural owl | A glTF model with the same moods |

The engine searches only a few plies, so some verdicts differ from what Stockfish would say. Opponent strength and
accuracy figures are approximations.
