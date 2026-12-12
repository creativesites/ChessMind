# ChessMind — Firebase & GCP Architecture

Status: **Phase 1 planning draft, for review.**

## 1. Projects and environments

| Project | Purpose | Notes |
|---|---|---|
| `chessmind-dev` | Development and CI | Emulators preferred; real services for integration |
| `chessmind-staging` | Release candidates, calibration runs, load tests | Mirrors prod config |
| `chessmind-prod` | Production | Restricted IAM; deploys only through the pipeline |

Each project is one Firebase project in the same GCP project. Use one region throughout (proposal: `europe-west1` or `us-central1`, depending on the main audience; see Q-G1). Keep Firestore, RTDB, Cloud Run and Cloud Tasks co-located.

Infrastructure is declared in Terraform (`infra/`), including Firebase rules deployment through the Firebase CLI in the pipeline. No console-only configuration.

## 2. Service inventory

| Service | Used for | Why this and not something else |
|---|---|---|
| Firebase Auth | Email/password, Google, verification, password reset | Required by brief |
| Firebase App Check (Play Integrity) | Proves requests come from the genuine app | Blocks scripted abuse of AI endpoints and matchmaking |
| Firestore (Native) | Durable data (DATA_MODEL.md §1) | Required by brief |
| Realtime Database | Live game state, clocks, presence | `onDisconnect`, low latency (MULTIPLAYER_ARCHITECTURE.md) |
| Cloud Run `chessmind-api` | All business logic | Modular monolith |
| Cloud Run `chessmind-engine` | Stockfish analysis, bot moves for rated AI games, calibration | CPU-heavy, GPL isolation |
| Cloud Run jobs | Calibration batches, account deletion sweeps, recomputation | Batch work |
| Cloud Tasks | Clock-flag checks, delayed matchmaking widening, retries | Precise scheduled HTTP calls |
| Pub/Sub | `game-finished`, `user-deleted` fan-out | Decouples rating, review, skills and memory |
| Cloud Scheduler | Weekly coach summary, TTL sweeps not covered by Firestore TTL | |
| Secret Manager | Third-party AI keys, signing keys | Required by brief |
| Vertex AI | Gemini and Claude | IAM auth, no API keys (AD-7) |
| Cloud Storage | Engine packs, exports, calibration reports | |
| FCM | Challenges, your-move, results, weekly summary | Required by brief |
| Cloud Logging, Monitoring, Trace, Error Reporting | Observability | |
| Artifact Registry + Cloud Build | Images and pipeline | |

**Deliberately not used at launch:**
- **Cloud Functions.** Everything runs in Cloud Run, so there is one runtime and one language. The single exception may be the Auth `beforeUserCreated` blocking function, if a policy hook is needed.
- **Memorystore and GKE.** No load requires them yet.
- **BigQuery.** It will arrive later through the Firestore export extension, for analytics and calibration data.

## 3. `chessmind-api`

**Stack:** Kotlin, Ktor, kotlinx.serialization, Firebase Admin SDK, Firestore and RTDB clients, and the shared `core:chess` module.

**Request pipeline:**
1. TLS terminates at Cloud Run.
2. Middleware verifies the Firebase ID token (checking revocation on sensitive routes) and the App Check token.
3. The rate limiter is a per-uid token bucket in Firestore, with a coarse in-memory first stage.
4. Idempotency check.
5. Route handler.
6. Structured log entry, without the request body.

**Modules (packages):**

| Module | Responsibilities |
|---|---|
| `profile` | Create the user on first call, handles, settings validation, onboarding seed rating |
| `games` | Start AI games (rated: creates a server-side session), import offline games, finish, list |
| `live` | Online move submission, resign, draw offers, abort, claim win |
| `matchmaking` | Tickets, pairing, widening |
| `challenges` | Create, accept, decline, expire; invite links |
| `ratings` | Glicko-2 updates on `game-finished` |
| `reviews` | Request analysis from the engine service, pick moments, build explanation facts |
| `coach` | Skills, insights, focus, drills, weekly summary |
| `opponents` | Catalogue, versions, memory updates, adaptive offset |
| `ai` | Provider router, fallback manager, adapters, budgets (AI_PROVIDER_ARCHITECTURE.md) |
| `entitlements` | Resolve features per user; default free tier |
| `account` | Export, deletion orchestration |
| `admin` | Bot version promotion, calibration triggers. IAM-protected and not exposed to the app. |

**Scaling:** min instances 1 in prod (avoids cold starts on live moves), concurrency 80, CPU always allocated (needed for background Pub/Sub push handling).

## 4. `chessmind-engine`

- Container runs a Kotlin HTTP wrapper plus a Stockfish binary and the human-move model runtime.
- Private: ingress is internal only and callable only by the `chessmind-api` service account.
- Endpoints: `POST /analyse` (full game, depth or time limit), `POST /bot-move` (position + bot config + memory nudges), `POST /evaluate` (position, MultiPV).
- Concurrency 1–4 per instance, depending on CPU count and the Stockfish `Threads` setting. Autoscales on request load.
- Source distribution and licence notices for the bundled Stockfish build are kept in the image and the repository (see CHESS_ENGINE_ARCHITECTURE.md §8).

## 5. Event flows

**Game finished**
```
live/games module ──(Firestore transaction: write games/{id} result)──▶ publish game-finished{gameId}
   Pub/Sub push subscriptions (each idempotent by gameId):
     ├─▶ /internal/ratings:apply      → ratings/{uid}/pools, history
     ├─▶ /internal/reviews:build      → engine /analyse → moments → template explanations (LLM optional)
     ├─▶ /internal/opponents:observe  → opponentMemory (AI games)
     └─▶ /internal/coach:recompute    → skills, insights, drills (debounced per user)
```
- Each consumer acknowledges only after it commits. Failed messages retry with backoff and go to a dead-letter topic after 10 attempts.
- The client sees progress through Firestore listeners on `games/{id}.reviewStatus`.

**Account deleted**
```
DELETE /v1/account (recent login required) → deletionJobs/{uid} → publish user-deleted
   → delete Firestore user tree, ratings, memories, drills, settings, devices, entitlements, usage
   → anonymise human-vs-human games, delete AI games
   → delete RTDB presence, Storage exports
   → finally Firebase Auth user deletion (Admin SDK) → job complete
```

## 6. Security rules (outline)

Firestore:
- `users/{uid}`: the owner can read; `displayName` and `avatarHue` are writable by the owner with validation; everything else is server-only.
- `users/{uid}/private/**`: owner read/write, with schema validation on `settings`.
- `ratings`, `games`, `opponentMemory`, `entitlements`, `aiUsage`, `matchTickets`, `challenges`: owner or participant read; **no client writes**.
- `opponents/**`: authenticated read; no client writes.
- Default deny for everything else.

Realtime Database:
- `/live/{gameId}`: read if `auth.uid` is in `meta`; write is false (server uses Admin SDK).
- `/presence/{uid}` and `/status/{uid}`: write only own node.

Rules are tested in the emulator in CI (ARCHITECTURE.md §5).

## 7. IAM and service accounts

| Service account | Roles (least privilege) |
|---|---|
| `api-sa` | Firestore user, RTDB admin (scoped to the instance), Pub/Sub publisher, Cloud Tasks enqueuer, Secret Manager accessor (only the AI key secrets), Vertex AI user, invoker on `chessmind-engine` |
| `engine-sa` | Storage object viewer (engine assets) |
| `pubsub-push-sa` | Invoker on `chessmind-api` internal routes |
| `deploy-sa` | Cloud Build deploy to Cloud Run, used only by the pipeline |

Humans get no standing prod data access. Break-glass access is time-boxed and audited.

## 8. Cost notes (to validate in M2)

| Cost driver | Containment |
|---|---|
| Engine CPU (reviews) | Cap analysis depth/time per move. Analyse only key plies deeply. Cache by FEN and engine version. |
| AI tokens | Explanations only for the three moments, on demand for "Explain more", with per-user daily quota and caching by `(momentFactsHash, level, promptVersion)` |
| RTDB bandwidth | Small payloads, append-only moves, no full-state rewrites |
| Firestore reads | Listeners on single docs; paginated history |

## 9. Open GCP questions

| ID | Question |
|---|---|
| Q-G1 | Primary region and data-residency requirements (EU users?) |
| Q-G2 | Who owns the billing account and budget alerts? |
| Q-G3 | Is Claude on Vertex AI available in the chosen region and quota tier? If not, the Claude adapter uses the Anthropic API key from Secret Manager. |
