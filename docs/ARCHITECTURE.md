# ChessMind — System Architecture

Status: **Phase 1 planning draft, for review.** Everything here is *Designed*; nothing is implemented.

Related: FIREBASE_GCP_ARCHITECTURE.md (backend), CHESS_ENGINE_ARCHITECTURE.md, AI_PROVIDER_ARCHITECTURE.md, MULTIPLAYER_ARCHITECTURE.md, DATA_MODEL.md.

## 1. System at a glance

```
┌──────────────────────────── Android app (Kotlin, Compose) ────────────────────────────┐
│ feature:*  ──▶ domain (use cases) ──▶ data (repositories) ──▶ Room · DataStore · APIs │
│ core:chess (rules, pure Kotlin)   core:engine (Stockfish process + human-move model)  │
│ core:board (2D Canvas / 3D Filament)   core:coach (held-move detection, templates)    │
└───────────────┬─────────────────────────┬────────────────────────────┬────────────────┘
        Firebase Auth ID token      Firestore / RTDB listeners      FCM
                │                         │                            │
┌───────────────▼─────────────── Google Cloud ─────────────────────────▼────────────────┐
│ Cloud Run: chessmind-api  (modular monolith, Kotlin/Ktor)                             │
│   auth · profile · games · ratings · matchmaking · challenges · reviews · coach ·     │
│   opponents · ai-gateway · entitlements · account-deletion · sync                     │
│ Cloud Run: chessmind-engine (Stockfish + human-move model, analysis & bot moves)      │
│ Firestore (durable) · Realtime Database (live games, presence) · Cloud Storage        │
│ Cloud Tasks (clock flags, delayed jobs) · Pub/Sub (game-finished events)              │
│ Secret Manager · Vertex AI (Gemini, Claude) · external AI APIs (optional)             │
└───────────────────────────────────────────────────────────────────────────────────────┘
```

**Two backend services, not ten.** `chessmind-api` is a modular monolith: each domain is a package with its own routes, service and repository, sharing one deployment. `chessmind-engine` is separate for three reasons:
- Its CPU profile is very different from the API's.
- It scales on its own.
- It keeps the GPL-licensed Stockfish binary in its own container.

A domain is split out only when there is measured evidence it needs to be.

## 2. Key architectural decisions

| # | Decision | Alternatives considered | Reason |
|---|---|---|---|
| AD-1 | One pure-Kotlin rules module, `core:chess`, shared by Android and the backend | Separate rules on each side | The server is authoritative, so the client and server must agree on legality, SAN and draw rules byte-for-byte. |
| AD-2 | Backend written in Kotlin (Ktor) on Cloud Run | TypeScript Cloud Functions | Reuses `core:chess`; one language for the team; Cloud Run handles long requests and concurrency better. |
| AD-3 | Firestore holds durable data; Realtime Database holds live game state and presence | Firestore only | RTDB has `onDisconnect`, lower latency and cheaper frequent small writes. See MULTIPLAYER_ARCHITECTURE.md. |
| AD-4 | Clients never write ratings, results, game moves in online games, opponent memory or entitlements | Client writes checked by security rules | The brief forbids relying on client checks for security-sensitive operations. |
| AD-5 | The LLM never decides chess facts | The LLM analyses positions | Engines are the ground truth. The LLM only turns structured engine facts into words. This prevents confident wrong explanations. |
| AD-6 | Held-move detection runs on the device | Server round trip | Must answer in under ~300 ms, must work offline, and is only used in unrated games, so it does not need to be trusted. |
| AD-7 | Gemini and Claude are called through Vertex AI using service-account IAM | Provider API keys | No long-lived secret to leak for the two main providers. Other providers' keys go in Secret Manager. |
| AD-8 | The 3D board uses Filament | SceneView, Unity, custom GL | Google's PBR renderer: small, supports glTF and IBL, and can be embedded in Compose via `AndroidView`/`SurfaceView`. Unity is too heavy for one view. |

## 3. Android architecture

### 3.1 Layers

```
UI (Compose screens, ViewModels; UDF: State + Intent → Effect)
  │ depends on
Domain (use cases, domain models; pure Kotlin, no Android)
  │ depends on interfaces implemented by
Data (repositories; Room, DataStore, Retrofit/Ktor client, Firebase SDKs)
```

- **UDF:** each screen has one immutable `UiState`, receives `UiEvent`s, and emits one-shot `UiEffect`s (navigation, toasts) through a `Channel`.
- **Concurrency:** coroutines and `Flow`. Repositories expose `Flow` for observable data and `suspend` for commands. Engine work runs on a dedicated dispatcher.
- **DI:** Hilt. Each module provides its own bindings; feature modules only see domain interfaces.
- **Navigation:** Navigation Compose with type-safe routes. Auth gating is a top-level graph: `Splash → (Onboarding | Auth) → Main`. The main graph holds the four dock tabs, each with its own back stack.
- **Errors:** repositories return `Result<T, AppError>`. `AppError` is a sealed class (Network, Unauthorized, Forbidden, NotFound, Conflict, RateLimited, Server, Validation, Unknown). Screens map errors to copy from UI_REFERENCE.md.

### 3.2 Module graph

```
:app
:core:model          domain models (Game, Move, Opponent, Rating, Skill, Moment …), no Android
:core:common         Result, AppError, dispatchers, time, logging facade
:core:chess          rules, FEN/PGN/SAN, attack maps, draw rules, perft tests   (Kotlin/JVM, shared with backend)
:core:engine         EngineGateway: on-device Stockfish process, human-move model, remote engine client
:core:coach          held-move detection, moment classification, templated explanations (on-device)
:core:board          BoardRenderer interface, Board2D (Canvas), Board3D (Filament), shared input model
:core:designsystem   tokens, typography, components from UI_REFERENCE.md §3
:core:ui             shared screen scaffolds, offline banner, error views
:core:data           repositories + sync (WorkManager)
:core:database       Room entities, DAOs, migrations
:core:datastore      settings (Proto DataStore)
:core:network        API client, auth interceptor (Firebase ID token), App Check token, retry policy
:core:auth           Firebase Auth wrapper, Google sign-in (Credential Manager)
:core:notifications  FCM, channels, deep links
:core:analytics      privacy-filtered analytics facade
:feature:onboarding :feature:auth :feature:home :feature:play :feature:online :feature:match
:feature:review :feature:coach :feature:progress :feature:history :feature:settings
```

Rules:
- Feature modules never depend on each other. Cross-feature navigation uses route contracts in `:app`.
- `core:chess` and `core:model` have no Android dependencies. They are published to the backend as a Gradle included build.
- A Gradle convention plugin (`build-logic/`) holds the shared Android, Compose, Hilt, Kotlin and test configuration.

### 3.3 Key domain interfaces (sketch)

```kotlin
interface BoardRenderer {            // implemented by Board2D and Board3D
    fun setPosition(position: Position)
    suspend fun animateMove(move: Move)
    fun hold(move: Move)             // float the piece over the target square
    suspend fun release(back: Boolean)
    fun mark(square: Square, kind: MarkKind)
    fun clearMarks(kinds: Set<MarkKind>? = null)
    fun beam(from: Square, to: Square, tone: BeamTone, delayMs: Long = 0)
    fun clearBeams()
    fun flip()
    val taps: Flow<Square>
}

interface EngineGateway {
    suspend fun bestMoves(position: Position, limit: SearchLimit, multiPv: Int = 1): List<ScoredLine>
    suspend fun humanMove(position: Position, bot: BotConfig, context: GameContext): Move
}

interface CoachEngine {               // on-device, deterministic, no network
    suspend fun assess(before: Position, candidate: Move, level: CoachLevel): HeldMove?
    fun explain(held: HeldMove, level: CoachLevel): CoachMessage   // templated
}

interface GameSession {               // local AI game or online game; same UI contract
    val state: StateFlow<GameState>
    suspend fun submit(move: Move): SubmitResult
    suspend fun resign(); suspend fun offerDraw(); suspend fun takeback(): Boolean
}
```

`GameSession` has two implementations:
- `LocalAiSession`: Room-backed and engine-driven. Used for coached, rated-vs-AI and offline games.
- `OnlineSession`: the server is authoritative, state comes from RTDB, and moves are sent to the API.

**Rated games against AI.** The bot's moves are computed and signed by the server, so the result can be trusted for rating. The local engine is used only for coached and offline play. See CHESS_ENGINE_ARCHITECTURE.md §6.

### 3.4 Local storage

| Store | Contents |
|---|---|
| Room | Games and moves (including offline games), pending sync ops, cached reviews and moments, opponents and bot configs, skill snapshots |
| Proto DataStore | Settings (board, theme, coach level, defaults, consents) |
| Files | Offline engine pack (Stockfish net, human-move model), downloaded via the Play Asset Delivery or a signed Cloud Storage URL |
| EncryptedSharedPreferences | Nothing secret is stored. Firebase manages its own tokens. |

### 3.5 Offline and sync

- Connectivity comes from `ConnectivityManager`. Firebase's own offline state is not used.
- A `SyncWorker` (WorkManager, with network constraint and backoff) uploads completed offline games through `POST /v1/games:import`. The server re-validates every move. Games are immutable once finished, so they never conflict.
- Settings use per-field last-writer-wins with a client timestamp; the server keeps the newest.
- Skills, insights and ratings are server-computed only. The client replaces its cache with the server copy and never merges.

## 4. Backend architecture (summary)

Details are in FIREBASE_GCP_ARCHITECTURE.md.

- `chessmind-api` routes: `/v1/me`, `/v1/games`, `/v1/games/{id}/review`, `/v1/ratings`, `/v1/matchmaking`, `/v1/challenges`, `/v1/live/{gameId}/moves`, `/v1/coach/*`, `/v1/ai/*` (internal), `/v1/opponents`, `/v1/account:delete`, `/v1/entitlements`.
- Each request must carry a Firebase ID token and an App Check token, both verified in middleware.
- Every write endpoint takes an `Idempotency-Key` header.
- Event flow: `game.finished` → Pub/Sub → rating update, review analysis, skill and insight recompute, opponent memory update. Every consumer is idempotent and keyed by `gameId`.

## 5. Testing strategy

| Layer | Tests |
|---|---|
| `core:chess` | Perft suites (standard positions to depth 5–6), FEN/PGN/SAN round-trips, draw rules, property tests. Runs on the JVM for client and server. |
| Engine | UCI protocol fakes; a golden-move suite for bot configs; calibration harness (CHESS_ENGINE_ARCHITECTURE.md §7) |
| Domain | Unit tests with fakes; no Android |
| Data | Room in-memory tests; API contract tests against an OpenAPI spec; Firestore and RTDB rules tests in the Firebase Emulator Suite |
| UI | Compose UI tests per screen state; screenshot tests (Roborazzi or Paparazzi) against prototype states |
| Backend | Ktor test host; emulator-backed integration tests; load tests for matchmaking and live moves |
| End to end | Two emulated devices playing an online game through emulators (CI nightly) |

## 6. Build, CI and release

- GitHub Actions (or Cloud Build) runs lint, detekt, ktlint, unit tests, screenshot tests and a debug build on each PR. Backend images are built with Cloud Build and deployed to a `dev` project.
- Environments: three separate Firebase/GCP projects — `chessmind-dev`, `chessmind-staging`, `chessmind-prod`. Each Android build flavour has its own `google-services.json`; this file is not a secret but is kept per environment.
- Release: Play Console internal → closed → production tracks. Backend deploys use Cloud Run revisions with gradual traffic splitting.

## 7. Observability

- Android: Crashlytics, Performance Monitoring, and a privacy-filtered analytics facade (no free text, no FEN tied to identity in analytics).
- Backend: structured JSON logs (with request ID, uid hash and route; no request bodies), Cloud Trace, and dashboards for API latency, live-move latency, matchmaking wait, AI provider latency, errors and cost, and engine queue depth.
- SLOs to set before launch:

| Metric | Target |
|---|---|
| Live move round trip p95 | < 400 ms |
| API availability | 99.9% |
| Review ready p95 | < 20 s after game end |
