# ChessMind — Multiplayer Architecture

Status: **Phase 1 planning draft, for review.**

## 1. Principles

- The **server is authoritative.** Clients propose moves; the API validates them with `core:chess` and is the only writer of game state.
- **Fan-out through Realtime Database.** Clients listen to `/live/{gameId}`. They never connect to Cloud Run with long-lived sockets, so there is no sticky-session or instance-affinity problem.
- **Server clocks.** Remaining time is computed from server timestamps. Client clocks only display a projection.
- **No coaching in human games.** The client hides coaching; the server enforces it (§8).

## 2. Why RTDB + HTTPS instead of WebSockets on Cloud Run

| Option | Verdict |
|---|---|
| WebSocket to Cloud Run | Workable, but both players must reach shared state across instances. It needs Redis or pub/sub between instances, has connection limits per instance and request timeouts (max 60 min), and reconnect logic of our own. |
| Firestore listeners | Good durability, but every move is a document write, and there's no `onDisconnect`. Latency is acceptable but higher. |
| **RTDB listeners + HTTPS POST for moves** | Chosen. Built-in presence via `onDisconnect`, low latency, small payloads, automatic client reconnection, and simple server writes. |

This is to be validated by the M6 spike: measure p95 move round trip between two real devices on mobile networks, against a target below 400 ms.

## 3. Live game lifecycle

```
pairing (matchmaking or challenge)
  └─ API creates games/{id} (status: starting) + /live/{id} (meta, state, clock)
     clients get gameId via matchTickets/{uid} or challenges/{id} listener (and FCM if backgrounded)
  └─ both clients open /live/{id}; first-move timer (e.g. 30 s) via Cloud Tasks → abort if no move
playing
  └─ client: POST /v1/live/{id}/moves { ply, uci, clientSentAt } + Idempotency-Key
     API (Firestore-free hot path):
        1. load /live/{id}/state + clock (RTDB transaction)
        2. check sender's turn, ply == state.ply, legality via core:chess
        3. elapsed = now − turnStartedAt − lagCredit(≤ 300 ms); remaining −= elapsed; if < 0 → timeout
        4. remaining += increment; append move; update fen, turn, ply, turnStartedAt = now
        5. schedule Cloud Task "flag-check(gameId, ply+1)" at now + opponentRemaining
        6. detect end (mate, stalemate, auto-draws) → finish
     opponent sees update via RTDB listener
finishing
  └─ write final games/{id} (moves, clocks, result) in one Firestore write → publish game-finished
  └─ /live/{id}.state.status = finished; deleted after 10 min
```

**Flag check:** the Cloud Task runs at the opponent's projected flag time.
- If `ply` is unchanged and the clock is at or below zero, the game ends by timeout. If the side that has time left has insufficient mating material, it is a draw.
- Stale tasks (`ply` has advanced) do nothing. Tasks are named `flag-{gameId}-{ply}` so duplicates are rejected.

**Concurrency:** move submission uses an RTDB transaction on `/live/{id}/state`, so a double tap or a race between two devices is safe. The idempotency key makes client retries safe.

## 4. Matchmaking

**Scale assumption for launch:** hundreds of concurrent seekers, not tens of thousands. The design deliberately avoids a separate matchmaking service.

- `POST /v1/matchmaking { poolId, timeControl }` creates `matchTickets/{uid}`.
- **Pair on arrival:** a Firestore transaction queries open tickets in the same `poolId` and time control within the current range, oldest first. It skips:
  - the requester,
  - recent opponents (to avoid instant rematches with the same person),
  - blocked users.

  If a candidate is found, the transaction marks both tickets `matched` and creates the game. Otherwise the ticket is written `open`.
- **Widening:**

  | Seconds waiting | Range |
  |---|---|
  | 0–2 | ±100 |
  | 2–10 | ±150 |
  | 10+ | +50 every 5 s, up to ±400 |

  A Cloud Task re-runs the pairing for the ticket at each step. The prototype's "widening to ±150" copy reflects this.
- **Cancel:** `DELETE /v1/matchmaking`. Tickets have a 2-minute TTL.
- **Fairness:** colours alternate based on each player's recent colour history.
- **Ratings in the pool** are Glicko-2 ratings, with high-RD (provisional) players allowed a wider initial range.

**Scale-up path:** if the transaction contention or the query rate becomes a bottleneck, move the queue to Memorystore (Redis sorted sets) behind the same API. The client contract doesn't change.

## 5. Challenges

- **Direct challenge** (username or friend): `POST /v1/challenges { to, timeControl, rated, color }` creates the challenge and sends an FCM push to the recipient. It expires after 2 minutes, or 24 hours for "play later" if that is added.
- **Invite link:** creates an open challenge with a one-time token. The link is opened through App Links into the app.
- **Accept** creates the game exactly like a pairing. **Decline** and expiry update the status and notify the sender.
- Rate limits: at most 5 outstanding challenges per user. A player can block another, which prevents challenges and pairing.

## 6. Presence and reconnection

- The client keeps `/status/{uid}/connections/{pushId}` with `onDisconnect().remove()`. The server derives `/presence/{uid}` (online, lastSeen, gameId).
- **Opponent disconnects** (recommended behaviour, Q-P2):
  - Their clock **keeps running**.
  - The connected player sees "opponent disconnected" and a countdown. The grace period is 60 s, or their remaining time if shorter.
  - After the grace period, the connected player can **claim a win**, or a draw if they cannot mate.
  - If the disconnected player's clock runs out first, the normal flag applies.
  - Before move 2, a disconnect aborts the game (no rating change).
- **Own reconnection:** RTDB resyncs automatically. On cold start, the app asks `GET /v1/live/active` and resumes the game screen. Moves that failed to send are retried with the same idempotency key; if `ply` has moved on, the server rejects them with `409 Conflict` and the client resyncs.
- **The prototype currently shows clocks paused.** The banner copy changes to "lena.k disconnected · their clock is running · claim win in 0:45" if Q-P2 is accepted.

## 7. Draws, resignation, abort, rematch

- **Draw offer:** the offer is stored in `/live/{id}/offers/draw`. It is cancelled automatically when the offering side moves. Accepting finishes the game. Offers are limited to one per 10 plies.
- **Threefold repetition and 50-move:** the server ends the game automatically at fivefold and 75 moves. A claim at threefold and 50 moves is available via a button.
- **Resign:** at any time after the first move. Before both players have moved, it counts as an abort.
- **Rematch:** an offer on the game-over screen within 30 s, with colours swapped.

## 8. Fair play

- **Coaching lock:** while a user has an active rated or casual human game, the API refuses coach, hint, analysis and explanation requests for any position, including positions from other games. The client hides the features as well.
- **Engine assistance detection** (post-launch, M9+): server-side statistics on rated games (move-match with engine, time usage patterns), with a manual review queue. Out of scope for the first online release, but game data is retained to allow it.
- **Abuse limits:** abandonment rate limits and temporary matchmaking cool-downs. Repeated abusive handles are reported via the moderation backlog.

## 9. Notifications (FCM)

| Event | Push when app backgrounded | In-app |
|---|---|---|
| Challenge received | Yes (high priority) | Card on Play · Online |
| Match found while backgrounded | Yes (high priority) | Opens match |
| Your move (opponent moved, app backgrounded) | Yes, collapsible per game | n/a |
| Game result / review ready | Normal priority, optional | Badge |
| Weekly coach summary | Weekly, opt-out | Coach tab |

Sending is server-side only, via the Admin SDK, to tokens in `users/{uid}/private/devices`. Invalid tokens are pruned on send failure.

## 10. Test plan specific to multiplayer

- **Deterministic simulation tests** of the move pipeline: races, retries, idempotency, flags and stale tasks.
- **Two-device end-to-end test** in CI against the emulators.
- **Network chaos:** latency, packet loss and airplane-mode toggles on real devices before beta.
- **Load test:** 500 concurrent games at 1 move/5 s each, plus a matchmaking burst. Track p95 latency and RTDB connection count.
