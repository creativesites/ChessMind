# ChessMind — Technical Risks

Status: **Phase 1 planning draft, for review.**

Scale: Likelihood and Impact are each Low / Medium / High. Each risk has an owner milestone where it must be retired or accepted.

| ID | Risk | L | I | Mitigation | Retire by |
|---|---|---|---|---|---|
| R-1 | **Stockfish GPL-3.0 on Android.** Distributing it obliges us to provide source. A wrong integration pattern (e.g. JNI linking) could put the app's own code under GPL obligations. | M | H | Separate-process UCI integration. Host the exact source and offer it in the About screen. Get a legal review before the first public build. Option: server-only engine with no device pack. | M3 |
| R-2 | **Maia weights and lc0 licensing or terms** may not allow our use, or may impose GPL on device distribution. | M | M | Verify terms. Fallback C (softmax over Stockfish) always works. Option B: train our own model on CC0 Lichess data. | M8 |
| R-3 | **Human-likeness not achieved.** Bots feel like weakened engines, which defeats a core pillar. | M | H | Calibration framework with move-match metrics, human playtests per band, and comparing the human-model and fallback approaches against each other | M8 |
| R-4 | **Advertised ratings drift** through learning layers. | M | H | Hard bounds on nudges. Rated games exclude adaptive difficulty. Live drift monitoring. Publish rating changes only via new versions. | M8 |
| R-5 | **3D board performance** on mid- and low-end Android devices (jank, battery, heat). Filament plus shadows plus IBL is heavy. | H | M | GPU benchmark at first launch, 2D default on weak devices, a quality tier (shadows off, lower resolution), render only on change (no idle 60 fps), frame-time budget tests on 3 reference devices | M3 |
| R-6 | **3D asset production.** The prototype pieces are procedural; production needs authored glTF with matching look. Needs a 3D artist. | H | M | Start asset work in M2 in parallel. Keep the procedural profiles as the reference. 2D ships first if 3D slips. | M3 |
| R-7 | **Live move latency** with RTDB + HTTPS + Cloud Run cold starts exceeds 400 ms p95 on mobile networks. | M | M | Min instances, same-region co-location, an RTDB-transaction hot path with no Firestore writes per move, and an M6 spike before building UI. Fallback: WebSocket gateway. | M6 |
| R-8 | **Clock fairness disputes:** lag compensation too generous (abuse) or too strict (complaints). | M | M | Capped lag credit, server timestamps, logging per move, tuning in beta | M7 |
| R-9 | **Matchmaking liquidity:** too few players per pool and time control, so long waits. | H | M | Few time controls at launch (Q-P5), wide widening, offer an AI opponent after 45 s, and treat matching casual and rated pools together as an option | M7 |
| R-10 | **AI provider cost overrun** or abuse. | M | M | Templates by default for most text, on-demand LLM, caching by facts hash, quotas, App Check, budget auto-degrade | M5 |
| R-11 | **LLM explanations wrong about the position.** This destroys trust in the coach. | M | H | LLM only rewrites engine facts (AD-5). Output fact validator, golden tests, template fallback. | M5 |
| R-12 | **2D piece set licence** (cburnett GPLv2+) may impose obligations on assets. | M | L | Commission or adopt a permissively licensed set before release. The prototype use is fine for design. | M3 |
| R-13 | **Firebase vendor limits** (RTDB connections per instance, Firestore write rates on hot docs such as `matchTickets` queries). | L | M | Shard RTDB instances if needed. Keep ticket writes per user. Load test in M7. | M7 |
| R-14 | **Google Play policy:** account deletion, Data safety, families policy if minors. | M | H | SECURITY_AND_PRIVACY §4, §8–9 checklist | M9 |
| R-15 | **Shared `core:chess` between Android and backend** creates coupling. A rules bug ships to both. | L | M | Perft and corpus tests gate every change. Semantic versioning of the module. The server pins the version and the client checks protocol version. | M1 |
| R-16 | **Offline/online sync edge cases** (duplicate imports, clock skew, app killed mid-game). | M | L | Immutable finished games, idempotent import keyed by local ULID, server re-validation, unrated offline games | M4 |
| R-17 | **Scope:** the brief covers many large systems (engine, bots, learning, multiplayer, 5 providers, 3D). Trying to build them all at once risks shipping nothing. | H | H | Roadmap slices to a playable vertical first. Providers 3–5 and engine-assist detection are deferred. Strict milestone exit criteria. | Continuous |
| R-18 | **Unanswered product questions** (PRODUCT_OVERVIEW §6) block or change implementation. | M | M | Each question is tied to the milestone that needs it. The recommended default is used if no answer arrives, and recorded. | Per milestone |
| R-19 | **Compose + Filament integration** (SurfaceView lifecycle, touch, overlay composition with glass blur). | M | M | Spike in M2: board with Compose overlays, rotation and backgrounding on 3 devices | M2 |
| R-20 | **Accessibility of a 3D board.** | M | M | 2D board as the accessible path, square semantics on both renderers, TalkBack tests in each feature milestone | M3 |
