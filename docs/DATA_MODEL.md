# ChessMind — Data Model

Status: **Phase 1 planning draft, for review.**

Conventions:
- IDs are server-generated ULIDs unless noted. `uid` is the Firebase Auth UID.
- Timestamps are server timestamps (UTC).
- **Writer** says who may write a document: `client` (via security rules), `server` (Cloud Run with Admin SDK), or `client*` (client may write only the listed fields).
- No email, display name or uid is ever copied into documents sent to AI providers (see SECURITY_AND_PRIVACY.md).

## 1. Firestore (durable data)

### 1.1 Users

`users/{uid}` — writer: server (created on first sign-in), client* (`displayName`, `avatarHue`)

| Field | Type | Notes |
|---|---|---|
| `displayName` | string | Shown in-app. Unique `handle` is separate. |
| `handle` | string | Unique, lowercase, 3–20 chars. Uniqueness is enforced by `handles/{handle}`. |
| `avatarHue` | int | For the initials avatar |
| `experience` | enum | `learning`, `casual`, `online`, `club` (onboarding O2) |
| `seedRating` | int | Initial estimate from onboarding |
| `createdAt`, `lastActiveAt` | timestamp | |
| `emailVerified` | bool | Mirrored from Auth by the server |
| `status` | enum | `active`, `deleting`, `suspended` |
| `schemaVersion` | int | |

`handles/{handle}` → `{ uid }` — writer: server (transaction with the user doc).

`users/{uid}/private/settings` — writer: client (validated by rules)

| Field | Notes |
|---|---|
| `board` (`3d`/`2d`), `theme`, `coordinates`, `showLegal`, `confirmMoves` | Board preferences |
| `coachLevel` (`subtle`/`guided`/`direct`), `thinkItThrough` | Coaching defaults |
| `defaultClock`, `defaultMode` | Game defaults |
| `cloudExplanations` (bool), `consentVersion` | AI consent (Q-P7) |
| `notifications.{challenges,yourMove,weekly}` | |
| `updatedAt` + per-field `updatedAtMs` map | Used for last-writer-wins sync |

`users/{uid}/private/devices/{installationId}` — FCM token and platform. Writer: client (own docs only).

### 1.2 Ratings

`ratings/{uid}/pools/{poolId}` — writer: server only

Pools are `{opponentType}_{timeClass}`, for example `ai_rapid`, `human_rapid`, `human_classical`. Opponent types: `ai`, `human`. Time classes: `blitz`, `rapid`, `classical` (Q-P5).

| Field | Notes |
|---|---|
| `rating`, `rd`, `volatility` | Glicko-2 |
| `games`, `wins`, `losses`, `draws` | |
| `provisional` | true while `rd` > threshold |
| `peak`, `updatedAt` | |

`ratings/{uid}/history/{gameId}` — writer: server. Holds `poolId`, `before`, `after`, `rdAfter` and `at`. Feeds the Progress chart.

### 1.3 Games

`games/{gameId}` — writer: server only (offline games are imported through the API)

| Field | Notes |
|---|---|
| `type` | `ai_coached`, `ai_rated`, `human_casual`, `human_rated`, `offline` |
| `players.white` / `players.black` | `{ kind: user/bot, uid?, botId?, botVersion?, ratingBefore }` |
| `participants` | `[uid…]` for queries and rules |
| `timeControl` | `{ initialMs, incrementMs }` or null for untimed |
| `startFen` | null = standard start |
| `moves` | Array of UCI strings. A long game is well under the 1 MiB document limit. |
| `clockMs` | Remaining milliseconds after each ply (parallel array, timed games only) |
| `result`, `termination` | `1-0`/`0-1`/`1/2-1/2`; `checkmate`, `resignation`, `timeout`, `abandon`, `stalemate`, `repetition`, `fifty`, `insufficient`, `agreement` |
| `rated`, `poolId` | |
| `coach` | `{ level, heldMoves: [{ ply, move, decision: reconsidered/showMe/playedAnyway }] }`. Coached games only. |
| `source` | `live`, `local_ai`, `offline_import` |
| `startedAt`, `endedAt`, `createdAt` | |
| `reviewStatus` | `pending`, `ready`, `failed` |

`games/{gameId}/review/main` — writer: server

| Field | Notes |
|---|---|
| `engineVersion`, `analysisDepth` | Reproducibility |
| `evals` | Per-ply eval (centipawns, capped) for the advantage ribbon. Never shown as numbers in the UI. |
| `moments` | 3 entries: `{ ply, kind (goodHabit/missedChance/turningPoint/blunder), fen, played, better?, motifs[], concepts[], facts{} }` |
| `explanations` | Map of momentId → `{ short, long?, source: template/llm, providerUsed?, promptVersion }` |
| `summary` | "You led until move 23" style facts |

### 1.4 Coaching and skills

`users/{uid}/skills/current` — writer: server

| Field | Notes |
|---|---|
| `axes` | Map of the 8 skills → `{ score 0–100, trend[12], sampleGames }` (tactics, pieceSafety, opening, kingSafety, calculation, positional, endgame, timeUse) |
| `focus` | `{ skill, goal, progress, weekOf }` |
| `computedFrom` | Last N game IDs |

`users/{uid}/insights/{insightId}` — writer: server. Fields: `skill`, `text facts` (structured), `evidenceGameIds`, `createdAt`, `dismissed`.

`users/{uid}/drills/{drillId}` ("Think it through") — writer: server for creation; client* for `attempts`, `completedAt`.
Fields: `fen`, `sourceGameId`, `ply`, `skill`, `looseTargets[]`, `bestMoves[]`, `status`.

### 1.5 Opponents (bots)

`opponents/{botId}` — writer: server (admin tooling)

| Field | Notes |
|---|---|
| `name`, `style`, `persona` (copy), `material`, `accent` | Presentation |
| `advertisedRating` | Calibrated rating; changes only after recalibration |
| `activeVersion` | Points to the version subcollection |

`opponents/{botId}/versions/{version}` — immutable. Holds the engine config (see CHESS_ENGINE_ARCHITECTURE.md §4), calibration report ID, `calibratedRating ± CI`, and `createdAt`.

`opponents/{botId}/knowledge/shared` — writer: server. Aggregated and anonymised: opening tree statistics, frequent mistakes by rating band (Q-P9).

`opponentMemory/{botId}_{uid}` — writer: server

| Field | Notes |
|---|---|
| `games`, `record` | Head-to-head |
| `observations` | Structured traits, for example `{ trait: "lateCastling", evidence: 5, of: 6 }` |
| `preferences` | Bounded style nudges derived from observations (e.g. prefer kingside attack lines) |
| `noteFacts` | Inputs to "What Marco has noticed" |
| `adaptive` | `{ offset, reason, updatedAt }`. Coached games only (Q-P3). |

### 1.6 Multiplayer

`matchTickets/{uid}` — writer: server. Fields: `poolId`, `rating`, `rd`, `range`, `createdAt`, `status`, `gameId?`.

`challenges/{challengeId}` — writer: server. Fields: `from`, `to`, `timeControl`, `rated`, `color`, `status`, `expiresAt`, `gameId?`.

`friends/{uid}/list/{otherUid}` — writer: server (on accepted invite).

### 1.7 Entitlements and usage

`entitlements/{uid}` — writer: server only. Fields: `tier` (`free`), `features` map, `source` (`default`/`grant`), `updatedAt`. Client reads only.

`aiUsage/{uid}_{yyyymmdd}` — writer: server. Holds counters per task type and an estimated cost. Used for per-user quotas.

### 1.8 Operations

| Path | Purpose |
|---|---|
| `idempotency/{key}` | Response cache for write endpoints. TTL 24 h. |
| `deletionJobs/{uid}` | Account deletion progress |
| `config/app` | Minimum app version, feature flags, provider routing overrides |

Use Firestore TTL policies on `idempotency`, `matchTickets` and expired `challenges`.

## 2. Realtime Database (live state)

Writer is the server for all game paths. Clients have read access only, granted to the participants.

```
/live/{gameId}
    meta:   { white: uid, black: uid, timeControl, rated, poolId, startedAt }
    state:  { ply, fen, lastMove, turn, status, result?, termination? }
    clock:  { whiteMs, blackMs, turnStartedAt (server ms), serverNow }
    moves:  { "0": "e2e4", "1": "e7e5", … }     // append-only
    offers: { draw: uid|null, rematch: uid|null }
/presence/{uid}
    { online: bool, lastSeen, gameId? }          // client writes own node; onDisconnect sets offline
/status/{uid}/connections/{pushId}               // client-managed, standard RTDB presence pattern
```

Once a game finishes, the API writes the final record to Firestore and deletes `/live/{gameId}` after 10 minutes.

## 3. Cloud Storage

| Path | Contents | Access |
|---|---|---|
| `engine-packs/{version}/…` | Offline engine pack (Stockfish build, NNUE, human-move model) | Signed URL, entitled users |
| `exports/{uid}/{exportId}.pgn` | PGN export | Signed URL, 1 h |
| `calibration/{runId}/…` | Calibration reports | Admin only |

## 4. Room (on device)

| Entity | Key fields |
|---|---|
| `GameEntity` | `id` (local ULID), `serverId?`, `type`, `opponentId`, `moves` (UCI list), `clock`, `result`, `syncState` (`local`, `pending`, `synced`, `rejected`), `updatedAt` |
| `MomentEntity` | Cached review moments by gameId |
| `OpponentEntity` / `BotVersionEntity` | Cached bot catalogue and configs for offline play |
| `SkillSnapshotEntity` | Last server skills snapshot |
| `DrillEntity` | Drills, with local attempt state |
| `PendingOpEntity` | Outbox: `{ id, kind, payload, idempotencyKey, attempts, nextAttemptAt }` |

## 5. Ratings: Glicko-2 rules

- One rating period per game; the update is applied immediately (the common online adaptation).
- New pools start at the onboarding `seedRating` with RD 350. The prototype's 1184 is an example.
- AI games: the bot is treated as a fixed opponent at its `advertisedRating` with a small fixed RD (for example 50). Bots never receive rating updates from players.
- Adaptive offsets (coached games only) never feed a rating, because coached games are unrated.
- Abandonment counts as a loss for the player who left.
- Server recomputation is idempotent, keyed by `gameId`. Corrections replay history for that pool.

## 6. Data retention (proposed, needs product/legal sign-off)

| Data | Retention |
|---|---|
| Games, reviews, ratings | Until account deletion |
| AI request logs | Metadata only (provider, task, latency, tokens, cost, status) for 90 days. Prompts and outputs are not stored. |
| Opponent memory | Until account deletion, or a per-opponent reset by the player |
| Crash and analytics data | Per Firebase defaults, with no free text |
| Deleted account | Hard delete within 30 days. Online games against other people keep the move record with the player replaced by "Deleted player". |
