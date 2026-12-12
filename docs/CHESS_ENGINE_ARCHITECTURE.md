# ChessMind — Chess Engine Architecture

Status: **Phase 1 planning draft, for review.** Licensing statements are an engineering reading. They must be confirmed by legal review before release (TECHNICAL_RISKS R-1).

## 1. Layers

| Layer | Where | Purpose |
|---|---|---|
| Rules (`core:chess`) | Android + backend | Legality, game state, SAN/FEN/PGN, draw rules, attack maps |
| Search engine (Stockfish) | Device (optional pack) + `chessmind-engine` | Ground-truth evaluation, analysis, best lines |
| Human-move model (Maia-like) | Device (optional pack) + `chessmind-engine` | Probability of each move for a player at rating X |
| Bot policy | Device + server | Combines the human-move model, engine, style and memory into one chosen move |
| Coach analysis (`core:coach`) | Device | Held-move detection, Show-me facts, templated text |
| Review analysis | Server (device fallback offline) | Per-ply evals, moment selection, motif tagging |

## 2. Rules module (`core:chess`)

- **Build or adopt?** Recommended: adopt a permissively licensed Kotlin/Java move generator (candidate: `bhlangonijr/chesslib`, Apache-2.0, to be verified) behind our own `Position`/`Move` types. If it fails our perft and performance tests, write our own bitboard generator behind the same API.
- **Must support:** castling rights, en passant, promotion (all pieces), check, checkmate, stalemate, threefold repetition (claim and automatic fivefold), the 50-move rule (claim and automatic 75-move), insufficient material, and timeout vs insufficient material (draw).
- **Facts API for coaching:** `attackers(square, side)`, `defenders(square, side)` including x-rays, `hanging(side)`, `see(move)` (static exchange evaluation), `checks/captures/threats(side)`, motif detectors (fork, pin, skewer, discovered attack, back rank, overloaded defender).
- **Tests:** perft to depth 6 on the standard positions; SAN round-trips over a 10k-game PGN corpus; property tests (make/unmake identity).

The prototype's attacker and defender counting (`attackersOf` / `defendersOf`) is the behavioural reference for the "3 attack · 1 defends" label. Production replaces it with SEE-aware counts.

## 3. Stockfish integration

**On device (optional offline pack; also used for coached games when online):**
- Stockfish is built for `arm64-v8a`, plus `armeabi-v7a` if Q-P8 requires it. It is packaged as an executable named `libstockfish.so` in `jniLibs` and launched with `ProcessBuilder` from `nativeLibraryDir`. This is the common way to stay compliant with Android's W^X rules.
- UCI over stdin/stdout, wrapped in `UciEngine` (a coroutine actor with a command queue, timeouts and restart on crash).
- Running as a **separate process** (not JNI-linked) keeps the boundary clear for GPL purposes (§8).
- The NNUE network is delivered in the offline pack, not the base APK, to keep the install small.
- Resource limits: `Threads=1–2`, `Hash=16–64 MB`, and movetime caps per use (held-move check ≤ 150 ms, hint ≤ 400 ms).

**Server (`chessmind-engine`):**
- Same Stockfish version, x86-64 build, `Threads` = vCPU count, hash sized to memory.
- Used for game reviews, rated-AI bot moves, calibration, and evaluating drills.

Engine version is recorded with every review and calibration so results are reproducible.

## 4. Human-like move selection (bot policy)

Goal: a 1200 bot should make 1200 moves. That means good moves most of the time, plausible human errors some of the time, and never random engine-strength blunders such as hanging a queen for no reason at 1250.

### 4.1 Human-move model

- **Approach:** a Maia-style policy network trained to predict the move a human at a given rating band plays. Options, in order of preference:

| Option | What it involves | Status |
|---|---|---|
| A | Use published Maia weights (rating-band models). Convert to ONNX/TFLite and run a single policy evaluation (no search), with the lc0 112-plane input encoding. | Licence and terms to verify, R-2 |
| B | Train our own Maia-like model on Lichess open-database games (CC0) per rating band | Controlled licence; costs training time |
| C | Interim with no network: Stockfish MultiPV plus a calibrated softmax over centipawn loss, with rating-dependent temperature and a blunder model | Simplest; least human-like |

- **Plan:** ship C first (M4) as a fallback that always works. Then integrate A or B (M8), which becomes the default once calibration shows it is closer to human play.

### 4.2 Move choice

```
candidates = top-k by human-model probability  ∪  Stockfish MultiPV(k)        (k ≈ 6–8)
score(m)   = log P_human(m | band)
           + w_style · styleBonus(m)               // aggression, simplification, pawn breaks …
           + w_memory · memoryNudge(m)             // player-specific preferences (bounded)
           − guard(m)                              // forbid gross blunders above a band-dependent cap
pick       = sample(softmax(score / T_band))
```

- `guard`: a move that loses more than the band's blunder cap (for example 600 cp at 1250) is resampled. This happens unless the bot's per-game blunder budget allows it, so human-like errors happen at realistic rates without absurd play.
- `styleBonus` comes from the bot config. It only re-ranks among already plausible moves (it is applied after the human-model top-k), so style can't change strength much. Calibration verifies this (§7).
- **Time behaviour:** move delay is sampled from a human-like distribution, longer in complex positions and when in check. This is UX only and never adds strength.

### 4.3 Bot config (versioned, `opponents/{botId}/versions/{v}`)

```json
{
  "band": 1250,
  "humanModel": "maia-1200@v1 | softmax-fallback@v1",
  "temperature": 0.85,
  "blunderCapCp": 600, "blunderBudgetPerGame": 1.2,
  "style": { "aggression": 0.8, "kingAttack": 0.9, "simplify": -0.3, "pawnStorm": 0.7 },
  "opening": { "book": "marco-v3", "depth": 8 },
  "memory": { "maxNudge": 0.15 },
  "engine": { "stockfish": "17.x", "multipv": 6, "movetimeMs": 120 }
}
```

## 5. Opponent learning: the five separate layers

| Layer | Changes with | Affects | Affects advertised rating? |
|---|---|---|---|
| **Base strength** | A new bot version, after recalibration | Everything | Yes, but only when re-tested and published (copy: "Re-tested, now 1275") |
| **Experience** | Aggregated results of this bot across all games | Opening-book weights (which lines to repeat or avoid) | No. Recalibration guards against drift (§7). |
| **Shared knowledge** | Aggregated, anonymised patterns across all players by band | Which plausible moves to prefer against typical weaknesses | No. Bounded like experience (Q-P9). |
| **Player-specific adaptation** | This player's games against this bot (`opponentMemory`) | Style nudges, e.g. aiming at a late-castled king; the "What Marco has noticed" copy | No. `maxNudge` bounds the score change. |
| **Adaptive difficulty** | Recent results of this player in coached games | Temperature/blunder budget offset | No. **Coached games only**, shown to the player (Q-P3). |

**Invariant:** in rated AI games only the base strength and the bounded nudges apply. The adaptive layer is off. Calibration runs with all learning layers at their maximum allowed nudge, to prove the rating holds.

## 6. Where moves are computed

| Game type | Bot move computed | Trust |
|---|---|---|
| Coached AI | On device (falls back to server if no offline pack) | Not needed (unrated) |
| Offline AI | On device | Unrated (Q-P4) |
| Rated AI | **Server** (`/bot-move`). The client sends moves; the server validates and replies. | Required for the rating |
| Online human | n/a. The server validates both players' moves. | Required |

Rated AI games use the same server-authoritative move pipeline as online games (MULTIPLAYER_ARCHITECTURE.md), but without RTDB fan-out: plain HTTPS request/response.

## 7. Elo calibration framework

**Goal:** an advertised rating means "plays like a typical player at that rating" on our own rating scale. That scale is anchored to an external human scale (proposal: Lichess rapid), and the anchoring must be documented.

**Pipeline (Cloud Run jobs, results in `calibration/{runId}`):**
1. **Move-match accuracy:** on held-out Lichess games from players in band ±50, measure how often the bot's top choice matches the human move, and the distribution of centipawn loss and blunder rate per phase. The bot must sit within tolerance of the band's human statistics.
2. **Bot-vs-reference matches:** at least 2,000 games against a reference ladder. The ladder is the human-move model at fixed bands (A/B) or Stockfish `UCI_LimitStrength`. Note: Stockfish's `UCI_Elo` is anchored to engine rating lists, not human ratings, so it is used only as a stable ladder after its own mapping is measured. Fit the rating with confidence intervals.
3. **Style neutrality:** compare the same band with and without style/memory nudges. The difference in performance must be within ±25 points.
4. **Live monitoring after launch:** for rated AI games, compare expected vs actual score by player rating. Alert if a bot's implied rating drifts beyond ±50 over a rolling 1,000 games.

**Publishing rule:** a bot's `advertisedRating` changes only through a new version whose calibration report passes, with release notes. The UI calibration sheet (S1) explains this.

## 8. Licensing (needs legal confirmation)

| Component | Licence (to verify) | Obligation as we understand it |
|---|---|---|
| Stockfish | GPL-3.0 | **Android:** distributing the binary requires shipping the licence and making the exact corresponding source available (link in the About screen plus a source archive we host). Running it as a separate process and talking UCI is the common way to avoid the app itself becoming a derivative work. Counsel must confirm. **Server:** no distribution, so no source obligation, but we still keep the source for the build. |
| Maia weights / lc0 code | GPL-3.0 (verify, including the weights' terms) | Same pattern as Stockfish if shipped on device. Option B (own model) avoids this. |
| Lichess database | CC0 | None |
| cburnett piece set (2D) | GPLv2+ (verify), or CC BY-SA in some sources | Attribution, plus possible copyleft on the image assets. Consider commissioning our own set (R-12). |
| chesslib | Apache-2.0 (verify) | Notice |

The About screen and a `THIRD_PARTY_NOTICES` file must list everything above.

## 9. Held-move detection (on device)

```
on candidate move m in a coached game:
  if time since last held move < cooldown, or move is forced → play
  before = eval(position, 120 ms) ; after = −eval(position+m, 120 ms)
  loss = before − after   (pawns, clamped)
  if loss ≥ threshold[level] AND (SEE shows material loss OR mate threat) → HOLD
     facts = { victim square, attackers[], defenders[], refutation, betterMove }
```

| Coach level | Threshold | Rough meaning |
|---|---|---|
| Subtle | ≥ 3.0 | Only clear blunders |
| Guided | ≥ 1.8 | |
| Direct | ≥ 1.4 | |

- These thresholds come from the prototype and must be tuned with playtests.
- At most about one hold per 8 plies, so the coach doesn't nag.
- The p95 time budget from tap to hold is 300 ms, using the device engine with a movetime cap. Without the offline pack, held-move detection uses a fast `core:chess` SEE plus 2-ply check, so the core coaching moment still works.
