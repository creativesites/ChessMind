# ChessMind — Product Overview

Status: **Phase 1 planning draft, for review.** Nothing in this document is implemented yet.

## 1. What ChessMind is

ChessMind is an Android chess app for improving players. Tagline: **Play. Understand. Improve.**

The player plays real games against calibrated, human-like AI opponents and against real people. A coach sits beside them during practice games. After every game, the coach turns the player's own moves into the lesson.

Target audience: players rated roughly 600–1600, tuned for 1000–1300. These players know the rules, lose most games to loose pieces and missed tactics, and are not served by engine lines or a 3,000-rated "best move".

## 2. Pillars

| Pillar | What it means in practice |
|---|---|
| Calibrated, human-like AI opponents | Five named opponents (1100–1300 in the prototype). Each plays at its advertised rating and makes the kinds of mistakes people at that rating make. |
| Personalities | Each opponent has a style (Defender, Strategist, Tactician, Aggressor, Creative) that changes which moves it likes, not how strong it is. |
| Opponents that remember | Opponents keep a memory of the player ("You castle after move 12 in 5 of 6 games"). Memory changes their choices, never their advertised rating. |
| In-game coaching | Three voices: Subtle, Guided, Direct. The signature mechanic is the **held move**: a bad move is held over its square until the player reconsiders, asks to be shown why, or plays it anyway. |
| Personal development | Review of key moments, a skill map, a weekly focus, "Think it through" drills built from the player's own positions, and progress answered as plain questions. |
| Human multiplayer | Rated and casual online games, matchmaking, challenges, reconnection. No coaching during games against people. |

## 3. Modes and rules

| Mode | Opponent | Coach during game | Takebacks / hints | Rating |
|---|---|---|---|---|
| Coached practice | AI | On (chosen voice) | Yes | Unrated |
| Rated vs AI | AI | Off, review only | No | AI rating pool |
| Casual online | Person | Off, review only | No | Unrated |
| Rated online | Person | Off, review only | No | Online rating pool |
| Offline practice | AI, on device | On (on-device explanations) | Yes | Unrated (recommended, see Q-P4) |

AI and human ratings are always separate. Ratings are kept per time class (see DATA_MODEL.md).

## 4. Decisions already made (from the engineering brief)

- Kotlin + Jetpack Compose, modular Clean Architecture, dependency injection.
- **An account is required** before using the core app. Sign-in options: email/password, Google, password recovery, email verification and in-app account deletion. There is no anonymous guest mode.
- Firebase: Auth, Firestore, FCM; Realtime Database to be evaluated for live play and presence.
- GCP: Cloud Run, Secret Manager, Cloud Tasks, Pub/Sub, Cloud Logging and Monitoring, Cloud Storage, Cloud Build. Avoid microservice sprawl.
- AI text providers: Gemini as primary, Claude as fallback. OpenAI, Grok and DeepSeek sit behind the same adapter interface. All calls go through a backend router. Fallback happens only on eligible failures.
- The app works online by default. Offline AI play is optional.
- Stockfish (respecting GPL obligations) plus Maia-like human move selection, full rules and an Elo calibration framework.
- Opponent memory with separate layers: base strength, experience, shared knowledge, player-specific adaptation and adaptive difficulty.
- Human multiplayer is core: matchmaking, challenges, server-authoritative validation, clocks, presence and reconnection.
- Glicko-2 or Elo rating, with separate human and AI pools and per-time-control ratings.
- No live coaching in rated human games.
- An entitlement service is planned. There are no payments yet.
- Privacy and data minimisation towards AI providers.
- Milestone reporting labels each item as Designed, Implemented, Tested, Integrated or Production-ready.

## 5. The approved design

The approved visual direction is **"Night Match"**. It is shown in full in `docs/design/prototype-v3/` (live: https://claude.ai/artifact/Kxp5mUyaTMfcmMZkmy1cBB).

UI_REFERENCE.md maps every screen to its engineering module. The prototype is the reference for layout, hierarchy, copy and motion. It is not a code base to port: its chess logic and engine are demo-grade.

## 6. Open product questions (need a decision, not an engineering guess)

| ID | Question | Recommendation | Why it matters |
|---|---|---|---|
| Q-P1 | Must email be verified before **online** play? | Yes for online. Unverified accounts can still play AI. | Abuse and alt-account control vs onboarding friction. |
| Q-P2 | What happens to the clock when an online opponent disconnects? The prototype shows clocks paused. | Clocks **keep running**. The connected player can claim a win after a grace period (e.g. 60 s), and the disconnected player's clock is the limit. | Pausing lets a player disconnect to think. The prototype screen needs a copy change if this is accepted. |
| Q-P3 | Is adaptive difficulty visible to the player, and does it ever apply in rated AI games? | Coached games only, and shown on the opponent capsule ("easing off today"). Never in rated games. | Protects the honesty of advertised ratings. |
| Q-P4 | Are offline AI games rated? | No. They count for history and coaching only. | Results from the device cannot be verified by the server. |
| Q-P5 | Which time classes ship first? | Rapid (10+5, 15+10) and Classical (30+0) for launch; blitz later. | Matches the audience. Each pool needs enough players for matchmaking. |
| Q-P6 | Which AI providers are allowed to receive game data? Should DeepSeek be enabled at all? | Launch with Gemini and Claude (both via Vertex AI). Keep the other adapters built but disabled until a privacy and legal review. | Data residency and provider terms. |
| Q-P7 | Is "Richer explanations" (cloud AI) opt-in or on by default? | Default on, with clear disclosure in onboarding and settings. Templated explanations when off. | Consent and cost. |
| Q-P8 | Target minimum Android version and device tier for the 3D board. | minSdk 26. 3D on by default only on devices that pass a GPU benchmark, otherwise 2D. | Reach vs rendering cost. |
| Q-P9 | Opponent learning that is shared across players ("experience", "shared knowledge"): may one player's games influence another player's opponent? | Yes for aggregated, anonymised opening and pattern statistics. Never per-player facts. | Privacy and explainability. |
| Q-P10 | Can a player have more than one live online game at a time (correspondence)? | No for launch. | Simplifies presence, clocks and notifications. |

The earlier UX questions Q1–Q14 (in `docs/design/01-product-ux-architecture.md`) were not answered. The prototype uses the recommended defaults. They should be confirmed alongside this list.

## 7. Out of scope for the first release

Payments, tournaments, puzzles from external databases, social feeds, spectating, chat between players beyond fixed phrases, web and iOS clients.
