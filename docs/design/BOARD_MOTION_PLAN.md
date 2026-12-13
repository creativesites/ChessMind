# Board motion and interaction — audit and plan

Response to the *Premium Chess Gameplay Motion & Interaction Specification* (December 2026). This document
records what exists, the gaps, the order they are being closed in, and what can only be verified on real hardware.

## 1. What exists (inspected before changing anything)

| Layer | Where | Notes |
|---|---|---|
| Rules and authoritative state | `shared/chess` (`Position`, `Game`), `MatchViewModel` | Boards are presenters: position + last move in, `Move` out. A board never changes game state. |
| 2D renderer | `core/board/Board2D.kt` | Compose `Canvas` in three layers (squares/marks, pieces, beams). Motion is read only in the draw phase; a test proves a moving piece never recomposes the board. |
| 3D renderer | `core/board3d` (`Board3D`, `FilamentStage`, `StageCamera`) | Filament scene fed one immutable `StageFrame` per change; the same input model as 2D. |
| Input | inside each board | Tap-tap and drag with no dead zone; the piece lifts once really dragged. Carried moves land where the finger let go; a move the parent doesn't take glides home. |
| Animation | inside each board | Opponent moves slide (2D) or hop (3D); captured pieces fade or sink; castling rook slides; held (coached) moves hover. |
| Coaching overlays | `SquareMark`, `BoardArrow`, `BoardCallout` | Drawn on their own layer, separate from game pieces. |
| Sound | `BoardSounds` / `SoundPoolBoardSounds` | Move, capture, castle, check, promote, game end. Each move sounds once however it arrived. |
| Preferences | `UserPreferences` (DataStore) | Now also: motion profile, haptics, 3D piece set, 3D view. Provided to every board once, through `LocalBoardSettings`. |

## 2. Spec coverage

✅ done · ◐ partly · ○ not yet

| Spec item | State | Notes |
|---|---|---|
| Smooth translation, natural easing | ✅ | Ease-in-out for arriving moves, gentle ease-out for the player's own. |
| Distance-aware timing | ✅ | `BoardMotion.travelMs`: 1 square = base, a full diagonal ≈ 1.33 × base. |
| Drag with accurate tracking, clean snapping | ✅ | Tested with real touch input (Robolectric). |
| No teleporting / flicker / duplicates | ✅ | A new move is drawn at its start until its animation starts; tested. |
| Captures | ✅ | Fade (2D) / sink (3D). |
| Castling (king and rook together) | ✅ | |
| En passant | ◐ | The opponent's en passant fades the right pawn. On the player's own carried move the pawn vanishes at once. |
| Promotion selector | ✅ | Transition is an instant swap; a cross-fade is planned. |
| Check / checkmate | ✅ | Coral glow on the king; game-over sheet. |
| Resign / draw / game end | ✅ | Game-over sheet and sound. No game-end haptic yet. |
| Selection feedback | ✅ | |
| Animated legal-move indicators | ✅ 2D / ○ 3D | 2D dots and capture rings fade and grow in (130 ms × profile). |
| Distinct capture indicator | ✅ | Ring vs dot. |
| Last-move highlight, optional coordinates | ✅ | |
| Smooth orientation change | ○ | The flip is instant on both boards. |
| Illegal-move feedback | ✅ | 2D: the square flashes coral and the piece glides home, with a reject haptic. 3D: haptic and glide home. |
| Premoves | ○ | Belongs with online play (M6); there is no use for them against the AI. |
| Arrows, candidates, threats, tactical warnings | ✅ | Beams draw in; threats pulse. |
| Smooth transitions between analysis positions | ◐ | Review steps animate the move just played; jumps snap. |
| Profiles: Natural / Relaxed / Fast / Off | ✅ | Settings → Piece movement. Natural travel is 320 ms (2D) and 640 ms (3D hop) per square: deliberately slower than the spec's 160–220 ms after player feedback that 230 ms felt rushed. To be tuned on devices. |
| Reduced motion | ◐ | Compose honours the system "Remove animations" scale. A few fixed delays don't scale yet. |
| Sound and haptics configured separately | ✅ | Settings → Move sounds / Haptics. |
| Undo / takeback | ◐ | Takebacks snap to the earlier position; they don't animate backwards. |
| 60 FPS, off the main thread | ◐ | No per-frame recomposition (tested). 3D frames are built from snapshot state; Filament renders on its own thread. **Not yet measured on hardware.** |
| Clocks independent of animation | ✅ | Clocks tick in the view model; animation never gates state. |
| Rapid moves, latency, reconnection, rejected moves | ◐ | Rapid local moves interrupt cleanly. Network cases arrive with online play (M6). |
| Offline uses the same system | ✅ | There is only one board system. |

### 3D board (player requests, December 2026)

- **Movable view.** Two fingers turn the board (drag sideways), tilt it (drag up or down) and zoom (pinch). One
  finger still moves pieces, and a second finger cancels a pick-up. The view is saved, and "Reset view" appears
  once it differs from the standard one. Taps stay exact from any angle (tested for turned, tilted and zoomed
  views). The framing fits the real board corners, so a turned board never crops.
- **Contrast and variations.** Each theme now has its own 3D square colours: the stage lighting brightens squares a
  lot, and ivory pieces nearly vanished on the old cream squares. There are two new themes (Midnight, Marble) and
  a second 3D piece set (boxwood and rosewood). A unit test keeps light pieces at least 2.5:1 against every
  theme's 3D light squares. Every theme × set combination was checked in off-device Filament renders.

## 3. Next, in order

1. 3D legal-move markers fade in (the same timing as 2D); a coral flash on illegal drops in 3D.
2. Promotion cross-fade; the player's own en passant fades the captured pawn.
3. Smooth flip (2D: rotate the board layer; 3D: animate the camera's turn by π).
4. Takeback animates backwards (the moved piece returns; captured pieces fade back).
5. All fixed delays scale with the motion profile and the system animation scale.
6. Game-end haptic.
7. Premoves, rejected-move rollback and reconnection, with online play (M6).

## 4. Verification

- **Here (automated):** unit tests for timings, camera picking and theme contrast. Robolectric touch tests for drag,
  tap-tap, illegal drops, unclaimed moves, sounds once, no recomposition while moving, and motion off. Rendered
  screens. Off-device Filament renders of every theme and of custom camera views.
- **On devices (not yet done, needed before this is called complete):** frame pacing at 60/90/120 Hz on a
  mid-range phone, all piece types and special moves by hand, rapid moves, takebacks, flips, small and large
  screens, "Remove animations" on, and each motion profile. Nothing here substitutes for that pass.
