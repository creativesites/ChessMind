# ChessMind — UI Reference

Status: **Phase 1 planning draft.** This document maps the approved design to engineering work. It does not change the design.

Approved reference: `docs/design/prototype-v3/` (live: https://claude.ai/artifact/Kxp5mUyaTMfcmMZkmy1cBB). The earlier v2 artifact covered Home, Gallery, Match and Review; v3 is a superset of it.

**Rule for implementation:** match the prototype's layout, hierarchy, copy, colour roles and motion. Where Android conventions or accessibility require a change (system back, insets, TalkBack, font scaling), make the smallest change and record it in this file.

## 1. Design tokens

| Token | Value | Use |
|---|---|---|
| `ink` | #07080C | App background |
| `txt` | #F4EFE6 | Primary text |
| `mut` | #A9ABB6 | Secondary text |
| `dim` | #858895 | Tertiary text, disabled |
| `gold` | #E6C27A | Primary actions, ratings, the player's achievements |
| `em` (emerald) | #5CF2C0 | **Coach only**: coach orb, coach panels, defenders, good moves |
| `coral` | #FF7D5C | Threats, attackers, mistakes, losses |
| `glass` | rgba(17,19,27,.62) + 20 dp blur | Cards and panels |
| `line` | 1 px white at ~8% | Card borders |

Colour roles are semantic and must not be swapped: emerald means "the coach is speaking", coral means "danger", gold means "you".

**Typography**

| Face | Use |
|---|---|
| Instrument Serif | Display: names, screen titles, results |
| Manrope | All UI text |
| JetBrains Mono | Numbers: ratings, clocks, move lists |

All three are open-licensed Google Fonts and should be bundled, not downloaded at runtime.

**Board themes**

| Theme | 2D light | 2D dark | 3D dark tile |
|---|---|---|---|
| Forest (default) | #D9CBB0 | #2C5446 | #23463A |
| Walnut | #E6CFA8 | #7B5536 | #5E3D26 |
| Slate | #CFD5DD | #3F4C5E | #344052 |

**Primary button:** gold with a 3D pressed edge, 56 dp tall. Variants: `btn-em` (coach actions), `btn-line` (secondary), `btn-txt` (tertiary).

## 2. Screen inventory → modules

Screen IDs follow `docs/design/01-product-ux-architecture.md`. Modules are defined in ARCHITECTURE.md.

| ID | Screen | Prototype anchor | Feature module | Data / services |
|---|---|---|---|---|
| O1 | Welcome | `#onb` step 0 | `feature:onboarding` | none |
| O2 | Experience + rating estimate | step 1 | `feature:onboarding` | `RatingSeedUseCase` |
| O3 | Coach voice demo | step 2 | `feature:onboarding` | `core:chess` (static position), `core:board` |
| O4 | Board choice | step 3 | `feature:onboarding` | `SettingsRepository` |
| O5 | Account: create / sign in / Google / reset | step 4, reset sheet | `feature:auth` | `AuthRepository` (Firebase Auth) |
| O6 | First opponent + verification notice | step 5 | `feature:onboarding` | `OpponentRepository` |
| HM | Home | `#home` | `feature:home` | Opponents, last game, coach focus |
| P1 | Play · AI opponents | `#gallery` | `feature:play` | `OpponentRepository`, opponent memory summary |
| P2 | Play · Online | `#online` | `feature:online` | Matchmaking, challenges, presence |
| P3 | Matchmaking search | `#search` overlay | `feature:online` | Matchmaking API |
| P4 | Pre-game sheet | `#pre` | `feature:play` | `GameSetup` |
| G0 | Versus transition | `#vs` | `feature:match` | none |
| G1 | Match (3D / 2D) | `#match` | `feature:match` | `GameSession`, `EngineGateway`, `CoachEngine` |
| G2 | Held move (Subtle / Guided / Direct) | coach panel | `feature:match` | `CoachEngine` (on-device) |
| G3 | Show me (attack / defence beams) | beams + label | `feature:match` + `core:board` | `core:chess` attack maps |
| G4 | Hint, takeback | action bar | `feature:match` | Engine |
| G5 | More menu: draw, flip, resign | `#more` | `feature:match` | `GameSession` |
| G6 | Online disconnect / reconnect | `#net` banner | `feature:match` | Presence (RTDB) |
| G7 | Game over | `#done` | `feature:match` | Rating result, coach takeaway |
| R1 | Review (analysis progress, ribbon, moments) | `#review` | `feature:review` | `ReviewRepository`, analysis service |
| R2 | Played vs better | segmented toggle | `feature:review` | Moment data |
| R3 | Explain more (online) | `#mMore` | `feature:review` | AI gateway |
| R4 | Concept sheet (e.g. fork) | sheet `fork` | `feature:review` | Concept catalogue |
| C1 | Coach tab: focus, skill map, insights | `#coachtab` | `feature:coach` | `SkillRepository`, `InsightRepository` |
| C2 | Skill detail | `#skill` | `feature:coach` | Skill history, moments |
| C3 | Think it through (Scan → Candidates → Check → Commit) | `#revisit` | `feature:coach` | `core:chess`, engine |
| C4 | Progress | `#progress` | `feature:progress` | Rating history, aggregates |
| C5 | Coach empty state (new player) | `.empty` | `feature:coach` | none |
| H1 | Games (history, filters, empty) | `#history` | `feature:history` | `GameRepository` |
| S0 | Settings | `#prefs` | `feature:settings` | Settings, account, offline pack |
| S1 | Rating calibration explainer | sheet `cal` | `feature:settings` | Opponent ratings |
| S2 | Delete account | sheet `delete` | `feature:settings` → `feature:auth` | Account deletion API |
| X1 | Offline state | `body.offline` | `core:ui` banner | `ConnectivityMonitor` |
| X2 | Toasts | `#toast` | `core:designsystem` | none |

Screens implied by the brief but **not yet designed** (to be designed in the same style before their milestone):

| ID | Screen | Needed for |
|---|---|---|
| A1 | Email verification pending / resend | Auth (M1) |
| A2 | Re-authenticate before deletion or email change | Auth (M1) |
| N1 | Challenge received (push → in-app) | Multiplayer (M6) |
| N2 | Friend search / invite link | Multiplayer (M6) |
| E1 | Generic error, maintenance and forced-update screens | M1 |
| E2 | AI explanation unavailable (all providers failed) | M5 |

## 3. Shared components (`core:designsystem`)

| Component | Prototype class | Notes |
|---|---|---|
| `GlassCard` | `.glass`, `.gc` | Blur needs API 31+ (`RenderEffect`). Below that, use a flat translucent fill. |
| `GoldButton`, `CoachButton`, `LineButton`, `TextButton` | `.btn-*` | 48 dp minimum touch target |
| `Segmented` | `.sg` (with `.em` and `.dis` variants) | Used for mode, coach level, clock, board |
| `Toggle` | `.tg` | Material 3 Switch, restyled |
| `BottomSheet` | `.bs`, `.ov` | ModalBottomSheet with a handle |
| `Dock` | `#dock` | Four tabs: Home · Play · Coach · Games |
| `CoachOrb` | `.orb` | Emerald sphere. Animated in a match, static elsewhere. |
| `PlayerCapsule` | `.cap` | Portrait, name, rating, clock |
| `MoveStrip` | `#mv` | Last eight plies. The held move is shown in coral with "?" |
| `AdvantageRibbon` | `#rib` | Gold above the line, coral below, moment pins |
| `SkillRadar` | `#radar` | Eight axes. Tappable labels open skill detail. |
| `MiniBoard` | `.mini` | Static board with marks and arrows |
| `Portrait` | rendered sculpture | Pre-rendered PNG/WebP assets on Android (see §5) |

## 4. Board

Both boards expose one interface (`BoardRenderer` in ARCHITECTURE.md) so the match, review and drill screens don't care which board is showing. The player can switch boards mid-game, except while a move is held.

| Capability | 2D (Compose Canvas) | 3D (Filament) |
|---|---|---|
| Pieces | cburnett set (GPLv2+), or a commissioned set (see TECHNICAL_RISKS R-12) | glTF sculpted set matching the prototype: ivory and obsidian, plus opponent materials |
| Select / legal moves | Square highlight + dots / capture rings | Lift piece + dots / rings |
| Last move | Gold squares | Gold tiles |
| Held move | Piece floats on target with coral glow; ghost on origin | Piece hovers with coral under-glow |
| Show me | Curved SVG-style arrows with glow and arrowhead | Light tubes drawn progressively |
| Attackers / defenders | Coral / emerald squares (pulsing) | Same, as additive tiles |
| Coach wisp | Orb in the frame corner, moves to the held square | Floating light with point light |
| Flip | Yes | Rotate board root |
| Intro | Fade/scale | Camera sweep |

**Camera rule (3D):** the board auto-fits between the top and bottom UI insets and stays centred. The values used are `elev`, `top`, `bot`, `fov` and `wide`, from `Board3D.fit()` in `app.js`.

## 5. Assets

| Asset | Prototype source | Production plan |
|---|---|---|
| 3D pieces | Lathe profiles + extruded knight in `app.js` | Model in Blender from the same profiles, export glb, LODs. Knight needs a proper sculpt. |
| Opponent portraits | Rendered at runtime | Pre-render at 3 densities in the build pipeline |
| Materials | Ivory, obsidian, oxblood, marble, brass, jade, glass, gold | Filament material definitions, tuned to ACES tone mapping and exposure 0.92 |
| Human avatars | Initials on a gradient | Same; uploaded photos are out of scope |
| Icons | Inline SVG (Lucide-style) | Vector drawables |

## 6. Motion

| Moment | Duration | Easing |
|---|---|---|
| Piece move | 420 ms (2D), 520 ms (3D), hop height by piece | ease-in-out cubic |
| Held hover | 480–620 ms in, then 2.4 Hz bob | — |
| Beam draw | 480–520 ms, staggered 150–180 ms | ease-in-out cubic |
| Sheet | 300–350 ms | standard decelerate |
| Versus | 1.9 s total | — |

All motion respects the system "remove animations" setting (`RM` in the prototype): moves snap, bobbing stops, the stage stops rotating.

## 7. Copy

The prototype copy is the source. Rules:
- Use plain words. The coach asks questions before it gives answers.
- No exclamation marks, no fake urgency, no engine jargon (no centipawns, no "+1.3").
- In rated and online games the coach is silent and says so ("The coach waits for the review").

## 8. Accessibility requirements

- Each square is announced, e.g. "e4, white knight, legal move". Moves can be entered by selecting two squares with TalkBack.
- The held move is announced through the polite live region, with each coach action as a button.
- Colour is never the only signal. Attack and defence counts are always shown as text ("3 attack · 1 defends").
- Text scales to 200%, and the board shrinks before text truncates.
- 2D is the recommended board for TalkBack users. Offer it in onboarding when TalkBack is on.

## 9. Things the prototype fakes

The prototype simulates the following. Production replaces each fake with a real system:
- Opponent moves come from a 3-ply search. Production uses the engine plus the human-move model.
- The review replays a fixed sample game.
- Ratings, history, skills, insights and the online player count are static data.
- Matchmaking, challenges and disconnects are timers.
- Sign-in accepts any valid-looking email.
- Clocks pause during disconnects, which contradicts the Q-P2 recommendation.
