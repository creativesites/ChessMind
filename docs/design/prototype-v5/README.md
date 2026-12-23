# Prototype v5: minimal match screen, coach choice and versions

A playable web prototype of a new match screen. It is a design proposal: nothing under `android/` has changed.
It builds on [prototype v4](../prototype-v4/README.md).

## Open it

Serve the folder over HTTP (the engine runs in a Web Worker) and open `index.html`:

```sh
python3 -m http.server 8000 --directory docs/design/prototype-v5
```

three.js r147 and the Inter font load from a CDN, so it needs a network connection.

To jump straight to the coach, open the ••• menu and pick **Try a moment**.

## What changed since v4

- **A quieter look.** Black, white and greys with system type; colour is kept for move verdicts, threats and support.
  Light and dark appearances (Auto follows the device).
- **A new 2D board.** Flat squares and an original flat piece set, drawn as SVG in `js/pieces.js`.
- **Captured pieces and score.** Each player's plate shows what they have taken and, for the side ahead, `+N`.
- **Four coaches.** Sage (calm), Vex (sarcastic), Pip (funny) and Otto (strict). Each has its own lines
  (`js/voices.js`), owl and speech settings. The coach is separate from **Guidance** (Subtle, Guided, Direct), which
  still sets how much help you get.
- **Step-by-step review.** Back, Next, Play/Pause and Key moments, with a comment on every move.
- **Versions.** Play differently from any move: move a piece during review, tap **Try here**, or pick a move from the
  Moves list. The game resumes from there against the same opponent, and every line is saved under **Versions**.
  A new version is untimed. One you leave without moving in is discarded.

The current match features are carried over: held moves, Think it through, staged hints, takeback, move confirmation,
draw offers, resign, clocks, 3D board, piece sets and the five opponents.

## What is a stand-in

| Here | In the app |
| --- | --- |
| `js/engine.js`, a shallow alpha-beta search | Stockfish |
| `js/coach.js` and `js/voices.js`, rule-based comments | `CoachCopy`, or Gemini for the wording |
| `js/stage3d.js` (three.js) | `core/board3d` (Filament) |
| `js/owl.js`, a procedural owl | A glTF model with the same moods |
| Saved versions in `localStorage` | The app's game store |

The engine searches only a few plies, so some verdicts differ from what Stockfish would say. Opponent strength and
accuracy figures are approximations.
