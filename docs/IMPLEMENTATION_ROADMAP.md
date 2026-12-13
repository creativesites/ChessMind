# ChessMind — Implementation Roadmap

Status: **M1 (engineering foundation) in progress; chess core (M2 engine spike, M3 2D board, the first M4 slice) implemented early, per the product guide's priorities.** See "Current status" below.

## Status vocabulary (used in every milestone report)

| Status | Meaning |
|---|---|
| **Designed** | Specified in docs/prototype; no code |
| **Implemented** | Code exists and builds; may be behind a flag |
| **Tested** | Automated tests cover it and pass in CI |
| **Integrated** | Works end-to-end with real backend services in `staging` |
| **Production-ready** | Meets SLOs, security review done, monitored, documented, released or releasable |

A milestone is done only when its exit criteria are met. "Implemented" alone never counts as done.

## Principles for sequencing

1. **A playable vertical slice early.** Onboarding → play a coached game vs AI → review should work before building wide.
2. **Spikes before commitments** on the riskiest unknowns: the Filament board, on-device Stockfish and live-move latency.
3. **The server is authoritative from day one** for anything that touches ratings.
4. **Defer the optional:** AI providers 3–5, engine-assist detection and payments.

## Milestones

### M0 — Phase 1 planning *(this deliverable)*
Product overview, UI reference, architecture, data model, GCP, AI providers, engine, multiplayer, security, roadmap, risks.
**Exit:** reviewed and approved; open questions answered or defaults accepted.

### M1 — Engineering foundation *(first step after approval)*
- Gradle multi-module skeleton (ARCHITECTURE.md §3.2) with `build-logic` convention plugins, version catalog, detekt/ktlint and dependency verification.
- `core:designsystem`: tokens, fonts, GlassCard, buttons, Segmented, Toggle, BottomSheet, Dock and CoachOrb, with screenshot tests against prototype states.
- `core:chess`: adopt or build the move generator, FEN/SAN/PGN, draw rules, attack/defender facts, perft and corpus tests. Published to the backend build.
- `feature:auth` + `core:auth`: email sign-up/in, Google sign-in, verification email, password reset and sign-out. Deletion is wired to an API stub. Auth-gated navigation graph.
- Firebase/GCP `dev` and `staging` projects via Terraform. Firestore + RTDB rules with emulator tests. App Check in debug-provider mode.
- `chessmind-api` skeleton on Cloud Run: Ktor, ID-token and App Check middleware, idempotency, structured logging, `/v1/me` (create profile on first call), and health checks.
- CI: PR checks for Android and backend, an emulator test job, and Cloud Build deploy to `dev`.

**Exit:** a fresh install can create an account, verify email, sign in with Google, and land on an empty Home. Rules tests and perft run in CI. The API is deployed to `dev`.

### M2 — Spikes and board foundations
- **Filament spike:** an 8×8 board with glTF placeholder pieces, Compose overlays, auto-fit camera, pick and backgrounding, on 3 reference devices. Includes a frame-time report.
- **Stockfish on device spike:** arm64 build, process launch from `nativeLibraryDir`, UCI wrapper, and timing for a 150 ms check.
- **Board2D** complete behind the `BoardRenderer` interface.
- 3D asset pipeline started (artist brief from UI_REFERENCE §5).
- Legal review of Stockfish/piece-set licensing started (R-1, R-12).

**Exit:** spike reports with go/no-go for the 3D approach and the device engine; Board2D is Tested.

### M3 — Boards production
- Board3D on Filament with the final materials, lights, beams, wisp, hold/hover, flip and intro. Quality tiers and a device benchmark.
- Board themes, coordinates and the legal-move setting. Mid-game 2D/3D switching.
- Accessibility semantics on both boards.

**Exit:** both renderers pass shared behaviour tests and screenshot parity with the prototype, and meet the frame-time budget on reference devices.

### M4 — Play vs AI (coached), the vertical slice
- Onboarding O1–O6, Home, Play · AI opponents, the pre-game sheet, versus, and the Match screen with `LocalAiSession`.
- Bot policy **C** (Stockfish MultiPV softmax) with five bot configs.
- Held move at all 3 levels (CHESS_ENGINE §9) with templated coach text, Show me, Reconsider and Play anyway. Hints, takebacks, game over and local history.
- Server game record on finish (`POST /v1/games` for coached games). Offline pack download. Offline play and import sync.

**Exit:** a new user completes onboarding and a full coached game against each bot on a mid-range device, online and offline. The games appear in history after sync.

### M5 — Review, coaching and AI gateway
- `chessmind-engine` service; `game-finished` pipeline; review analysis; moment selection; the advantage ribbon; Played vs Better; concept sheets.
- AI gateway with the **Gemini and Claude** adapters, router, fallback manager, cache, quotas, validator and golden tests. "Explain more".
- Coach tab: skills, insights, weekly focus, skill detail. Think it through drills. Progress (AI pool) and the new-player empty states.

**Exit:** the review is ready within 20 s p95. The fallback behaviour is proven by fault-injection tests (5xx/429 → fallback; 400/401 → no fallback). Explanations pass the golden set.

### M6 — Ratings, rated AI and online core
- **Latency spike first** (R-7). Then:
  - Glicko-2 rating service and pools, rated AI games with server-side bot moves.
  - The RTDB live pipeline, matchmaking, challenges, presence and server clocks with flag tasks.
  - Play · Online screens and the online match UI (coaching locked).

**Exit:** two devices on different networks complete rated games with correct clocks and ratings, with p95 move round trip under 400 ms.

### M7 — Multiplayer hardening and notifications
- Reconnection, disconnect claims (Q-P2), aborts, draw/repetition claims, rematch, blocks, abandonment limits. FCM for challenges, your-move and results. Load test; chaos tests.

**Exit:** the load test target from MULTIPLAYER §10 is met; no open sev-1 or sev-2 bugs in the multiplayer suite.

### M8 — Human-like opponents and learning
- Human-move model (option A or B) on server and device.
- The calibration framework and first published calibration reports.
- Opponent memory layers with bounds, and "What X has noticed".
- Adaptive difficulty in coached games (Q-P3). Drift monitoring.

**Exit:** each bot's calibration report passes. A blind playtest rates bots as more human-like than option C.

### M9 — Launch readiness
- Entitlement service (free tier, server-resolved features). Account deletion on the web. Data export.
- Compliance checklist (SECURITY_AND_PRIVACY §9). Pen test. Performance and battery pass. Play Store listing. Staged rollout.

**Exit:** all launch items are Production-ready; go/no-go review.

### Later (not scheduled)
OpenAI, Grok and DeepSeek adapters enabled (after Q-P6); engine-assist detection; blitz pool; tournaments; payments via the entitlement service.

## Dependency view

```
M0 → M1 → M2 → M3 ─┐
            └──────→ M4 → M5 → M6 → M7 → M9
                                   └→ M8 ─┘
```

M3 and M4 overlap: M4 can start on Board2D while Board3D finishes.

## Current status (M1 in progress, chess core started)

| Area | Designed | Implemented | Tested | Integrated | Production-ready |
|---|---|---|---|---|---|
| UX + visual design (all screens) | ✅ | — | — | — | — |
| Interactive prototype (`docs/design/prototype-v3`) | ✅ | ✅ (prototype only) | Manual | — | n/a |
| `shared/chess` rules library (moves, FEN, SAN, PGN, draws, board facts) | ✅ | ✅ | ✅ perft + unit tests | — | — |
| Android: build-logic, modules, design system | ✅ | ✅ | Partly (no screenshot tests yet) | — | — |
| Android: onboarding O1–O6, account (email, Google, reset, verification), Home, Play gallery, Coach/Games empty states, Settings | ✅ | ✅ | ✅ view-model tests | — (needs Firebase project) | — |
| Android: Board2D (tap and drag, legal moves, promotion, check, last-move animation, flip, TalkBack per square) | ✅ | ✅ | ✅ renders + touch tests | — | — |
| On-device Stockfish 19 (NDK build script, own process, UCI wrapper, NNUE install, idle shutdown) | ✅ | ✅ | ✅ wrapper tests, plus real-engine test in CI | — (not yet run on a physical device) | — |
| Bot policy v0: five personalities, softmax over centipawn loss, style re-ranking, lapses, human think time (`shared/chess`) | ✅ | ✅ | ✅ unit tests | — | — (**ratings uncalibrated**, shown as "provisional") |
| Coached match vs AI: pre-game sheet, versus intro, clocks with increment, takeback, staged hint, draw offer/claim, resign, game over, resume | ✅ | ✅ | ✅ view-model tests + renders | — | — |
| Games tab (local records, filters, resume, replay) | ✅ | ✅ | ✅ repository tests + renders | — (Firestore sync with backend) | — |
| Think Before You Move: held moves at 3 levels (Show me beams and attack/defend label, Reconsider, Play anyway, "That cost you" takeback offer), Think it through at critical moments (Scan, Candidates, Check, Commit), game-over lesson | ✅ | ✅ | ✅ detector unit tests, flow view-model tests + renders | — | — (thresholds untuned on real games) |
| AI coach (test builds): "Explain more" on coach panels and the post-game "Coach's take", Gemini 4 Hydrogen / 3.5 Flash-Lite (hedged) and Gemini 4 Neon, grounded facts + answer validator | ✅ | ✅ (debug builds, direct test key) | ✅ fake-server tests + opt-in live test | — (gateway not deployed) | — |
| Board3D (Filament): prototype set and board generated in Kotlin as glTF, room lighting, key-light shadows, ACES; tap and drag with head-first picking, 640 ms hops, held-move hover, coach marks, arrows, callout, promotion; View switch; falls back to 2D if the renderer can't start or crashed before | ✅ | ✅ | ✅ geometry, camera and touch tests; Filament renders checked off-device (gltf_viewer) | — (not yet run on a physical device) | — |
| 2D board feel: prototype frame, draw-phase motion (no recomposition per frame), baked shadow sprites, curved beams, move sounds; optimised `internal` test build with a baseline profile | ✅ | ✅ | ✅ composition-count and sound tests + renders | — (not yet profiled on a physical device) | — |
| Game review on device (interim for the server pipeline): Stockfish lines per position, up to three moments (turning point, missed chance, good move/habit) from board facts, advantage ribbon, Played vs Better, concept sheets, Explain more, Save; auto-review of finished games | ✅ | ✅ | ✅ reviewer unit tests, drill flow tests + renders | — (server review pipeline in M5) | — |
| Coach tab: weekly focus, skill map, insights, skill pages, Think it through on saved positions (engine-checked candidates), Progress (score by opponent, blunders per game, phases) | ✅ | ✅ | ✅ view-model tests + renders | — (ratings and sync need the backend) | — |
| Every-move review (best / good / inaccuracy / mistake / blunder by drop in winning chances, accuracy per side, best-move arrow); accuracy on Games rows; Home "Resume match" for the newest unfinished game; slower, softer board motion (2D 320 ms slides, 3D 640 ms hops) | ✅ | ✅ | ✅ chess-core, view-model and render tests | — (server review replaces on-device analysis in M5) | — |
| Board motion system (docs/design/BOARD_MOTION_PLAN.md): Natural / Relaxed / Fast / Off profiles with distance-aware timing, haptics separate from sound, animated legal-move dots, illegal-drop feedback; 3D view turned, tilted and zoomed with two fingers (saved, resettable); 3D square colours per theme for contrast, Midnight and Marble themes, boxwood-and-rosewood set | ✅ | ✅ | ✅ timing, camera-picking, theme-contrast and touch tests; off-device Filament renders | — (frame pacing and feel need a device pass) | — |
| Game Analysis (docs/product/GAME_ANALYSIS_SPEC.md, plan docs/design/GAME_ANALYSIS_PLAN.md): engine lines kept and playable, Book / Great / Excellent / Missed win / Missed draw ratings with context tags, opening name and book exit (Lichess CC0 table), key moments for both sides with importance, first / final / key-moment / autoplay navigation with notation strip and "Move N of M", retry your mistakes with hints, game report (accuracy, counts, phases, key moments, evidence summary, learning report), Standard and Deep analysis levels | ✅ | ✅ | ✅ classification, opening, store-compatibility and render tests; real Stockfish line test | — (Advanced level, per-move AI, Firestore schema and analysis worker are server work) | — |
| Rated games, ratings | ✅ | — | — | — | — |
| Backend `chessmind-api` skeleton (ID token, App Check, idempotency, logging, `/v1/me`) | ✅ | ✅ | ✅ | — (not deployed) | — |
| Firestore + RTDB + Storage rules | ✅ | ✅ | ✅ emulator tests | — | — |
| CI (GitHub Actions: chess, Android, backend, rules, secret scan) | ✅ | ✅ | First run on push | — | — |
| Terraform / `dev` + `staging` projects, Cloud Build deploy | ✅ | — | — | — | — |
| AI provider gateway, engine, bots, multiplayer | ✅ | — | — | — | — |

### M1 remaining

- Firebase/GCP projects and Terraform; deploy the API to `dev` (needs the GCP project and region, Q-G1).
- `/v1/me` creating the profile document on first call (needs Firestore).
- Server-side account deletion orchestration. The app currently deletes the Firebase Auth user directly; there is no
  server data yet to remove.
- Screenshot tests for design-system components; detekt/ktlint and Gradle dependency verification.
- Move UI copy from Kotlin `Copy` objects to string resources before localisation.
- Age policy (Q-S1) is not implemented in sign-up yet.

### Chess core: next steps

- Run on physical devices: engine start time, the 98 MB net copy on first match, memory, and the 150 ms held-move check
  budget (M2 spike exit criteria).
- Move review analysis to the server pipeline (M5) and keep the on-device review as the offline fallback; skill
  scores currently count engine-confirmed errors over the last 12 reviewed games.
- Tune the coaching thresholds (hold 300/180/140 cp, critical-moment gap 150 cp, "holds up" within 70 cp) on real
  games once there are some, and check the held-move check stays inside its time budget on mid-range phones.
- Move the NNUE net into a Play Asset Delivery pack, so the base APK stays small and the engine is the optional offline
  pack the architecture describes.
- Calibration harness for the bot policy (§7 of CHESS_ENGINE_ARCHITECTURE.md). Until it passes, ratings stay
  "provisional".
- Gesture tests for Board2D (tap, drag, promotion) in instrumented tests.

### Defaults taken to start M1

| Question | Default applied |
|---|---|
| Q-P8 minSdk | 26 (compileSdk 37.2 because current Compose requires it; targetSdk 36) |
| Q-P1 email verification | Sign-up sends a link; Home asks the player to confirm. AI play is open; online play will require it (enforced by the API in M6). |
| AD-2 backend language | Kotlin + Ktor, sharing `shared/chess` with the app |
| Q-G1 region, Q-S1 age policy | Still open: nothing built depends on them yet |
| Q-P8 32-bit devices | armeabi-v7a Stockfish is built too (it adds 0.4 MB compressed) |
| Stockfish version | 19 (`sf_19`); the net ships inside the APK until the asset pack exists |
| Bot strength model | Option C (MultiPV + softmax) first, as planned; the Maia-like model comes later |

## Decisions that were needed before M1 (see defaults above)

These need an answer, or explicit acceptance of the recommended default:

| Question | Needed for |
|---|---|
| Q-G1 | Region |
| Q-P8 | minSdk and device tier |
| Q-S1 | Age policy (affects sign-up) |
| Q-P1 | Email verification gate |
| AD-2 | Kotlin backend (vs TypeScript), as it shapes the repository layout |

Repository layout proposal:

```
/android        Gradle project (app, core/*, feature/*, build-logic)
/backend        Ktor services (api, engine) — includes /shared/chess via Gradle included build
/shared/chess   core:chess (Kotlin/JVM), consumed by android and backend
/infra          Terraform, Firebase rules, CI config
/docs           these documents + design
```
