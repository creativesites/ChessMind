# Game Analysis — implementation plan and audit

The product specification is [`docs/product/GAME_ANALYSIS_SPEC.md`](../product/GAME_ANALYSIS_SPEC.md). The approved
prototype stays the visual source of truth: the review keeps its layout (title, advantage ribbon, board, card). New
functions go into that layout or into a report sheet; no screen was redesigned for them.

This document says how each part of the spec is built, what ships in 0.7.0, and what is left. Every entry is one of:

- **Done**: in the app, with tests.
- **Partial**: part of it is in the app; the rest is listed.
- **Server**: needs the backend (Cloud Run, Firestore, Cloud Tasks, AI gateway). These wait for the server setup.
- **Next**: device work not done yet.

## 1. Architecture (spec §4)

The spec's three layers map onto the code like this. Nothing in the AI layer can add a chess fact.

| Layer | Where | What it does |
|---|---|---|
| Stockfish: the truth | `core/engine` `UciEngine`, `EngineGateway` | MultiPV search at fixed limits per analysis level. Scores are side-to-move; the review turns them into White's view (`Review.evals`). It now keeps each line's **principal variation** (`Candidate.pv`), so lines can be shown and played out. |
| ChessMind analysis: rules over the engine's numbers | `shared/chess` `review/GameReview.kt`, `opening/Openings.kt` (pure Kotlin, shared with the future backend) | Per-move classification and context tags, key moments with importance, phases, opening and book length, accuracy overall and per phase, the biggest swing. |
| Learning layer | `core/review` `Skills`, `LearningReports` | Maps errors to the eight skills, the learning report, patterns across games. These feed the skill map, focus and insights on the Coach tab. |
| AI coach: explains, never calculates | `core/ai` `AiCoach` (Gemini, test builds only until the server gateway exists) | Gets only counted facts (`ReviewCopy.gameEvidence`, `MomentCopy.facts`) and the list of moves it may name. With no AI, or a failed call, the built-in text, built from the same facts, is shown. |

Where it runs today: the whole pipeline runs **on the phone** (`ReviewService`). On the server it becomes the
pipeline in spec §9: the `shared/chess` review code is already JVM-only, so the analysis worker can run the same
classification code. That keeps phone and server reviews consistent.

## 2. Data and caching (spec §§8, 9)

- `StoredReview` (one JSON file per game) holds the raw engine lines for every position: move, score, principal
  variation (up to 10 plies). It also stores the engine name, depth, move time, **analysis level** and a format
  version.
  - Version 2 adds lines and the level.
  - Version 1 reviews still load. They show no engine lines and offer "Analyse deeper" to rebuild them.
- Classifications, key moments and copy are **recomputed from the stored lines** on load. Better rules therefore
  apply to old games without re-running the engine, and the same stored lines always give the same review.
- The engine is not deterministic at movetime-bounded limits. Running the same PGN twice can differ slightly. The
  stored lines are what the review stands on, and they are kept.
- **Server**:
  - the Firestore schema from spec §9 (analysis document + per-ply move documents);
  - the PGN stored next to the analysis;
  - engine version and classification-rule version on every analysis;
  - an AI explanation cache.

## 3. Classifications (spec §5)

Thresholds are winning-chance drops (Lichess's curve and limits, so accuracy is comparable with what players see
elsewhere). When the engine scored the played move in the same MultiPV search, that score is used. It has the same
depth as the best move, so there is less noise.

| Label | Rule (mover's view) |
|---|---|
| Book | The position after the move is in the opening table (Lichess chess-openings, CC0, 3,600 lines / 7,981 positions, bundled), every earlier move was book, and the move didn't lose 10+ points. |
| Great | The engine's move, and every other line it looked at loses ≥ 20 points of winning chances. Requires at least 3 legal moves, a game that isn't decided (|eval| < 7), and the mover not lost (> −3). **Not** a recapture of a piece just taken. |
| Best | The engine's move, or within 0.1 pawn of it. |
| Excellent | Within 2 points of winning chances. |
| Good | Under 5 points. |
| Inaccuracy / Mistake / Blunder | 5 / 10 / 15 points or more. |
| Missed win | 10+ points lost from a position the best move kept at +2.5 or more, ending below +1. |
| Missed draw | The best line was a draw (scored exactly 0.00: perpetual, repetition, fortress), every other line lost, and so did the move played. A merely level position is not a "draw to miss". |
| **Brilliant: held back** | Needs a sacrifice test (SEE) calibrated on real games. A loose "Brilliant" would reward the wrong things, which is what the spec warns against. **Next**, after calibration on a set of real games. |

Context tags (each with evidence):

| Tag | When |
|---|---|
| Only move | As for Great. |
| Strong defensive move | A Great move from a worse position. |
| Missed tactical opportunity | Mistake or worse, and the engine's move was a check, capture, fork or mate. |
| Punished the mistake | The opponent's previous move was a mistake or worse, and this one was Excellent or better. |
| Let the opponent off | The same situation, and this move was a mistake or worse. |

**Next**:

- Excellent conversion, Positional concession, Successful counterattack, Premature attack, Poor exchange, Strong
  practical decision. Each needs an evidence test before it is shown (material balance trend, pawn-structure
  change, king-attack measures).
- Shallow-evaluation guard: label moves at depth < 12 more cautiously.

## 4. Key moments (spec §C)

`GameReviewer.keyMoments`, for both players:

| Importance | Moves |
|---|---|
| Critical | The single biggest swing (the turning point); other blunders, missed wins and missed draws. |
| High | Mistakes and Great moves. |
| Moderate | Moves that punished a mistake. Anything in a game already decided (|eval| ≥ 7) is capped at Moderate. |
| Note (informational) | Where the game left book, and where the endgame began. |

Inaccuracies are never key moments. The list is capped at about one moment per six moves, with a minimum of four,
ranked by importance and then by size. A quiet game gets few moments, and the report says so.

The three coached **moment cards** of the approved design (turning point, missed chance, good move or habit) are
unchanged. Key moments are the navigation layer on top of them.

## 5. Navigation (spec §3)

| Spec | Status |
|---|---|
| Previous / Next half-move | **Done**. Buttons, plus swiping the move card. |
| Previous / Next important | **Done**. Skips notes; says so at the ends. |
| First / Final | **Done** |
| Tap a move in the notation | **Done**. A notation strip under the board, scrolled to the current move, with errors coloured and `?!` / `?` / `??` / `!` marks. |
| Scrub the evaluation graph | **Done** (from 0.4). Key moments for both sides are now dots on the graph. |
| Tap a key moment | **Done**. Ribbon pins (moments view) and the report's key-moment list. |
| Jump to a phase | **Done**. Tap a phase in the report. |
| "Move 18 of 42 · Black's move" | **Done**. Shown on the move card. |
| Autoplay with speed | **Done**. ½×, 1×, 2×. Stops on any manual move. |
| Exact state at every ply | **Done**. The board shows the game position after the move. **Next**: the starting position as a "ply 0" stop. |
| Variations separate from the game | **Done**. A line plays on top of the game position; "Back to the game" returns to the same move. |

## 6. Move-by-move review (spec §B)

Every move of both players has a note: classification, eval before and after (as the "went from … to …" line on
errors), the engine's choice, and up to three engine lines plus the opponent's strongest reply. Each line can be
played out.

- Text is short for routine moves.
- Errors get the best move and what it does (board facts: fork, capture, check, mate), the opponent's strongest
  answer and what it wins, the swing, and, on the player's own errors, a takeaway habit.

**Partial**:

- "the idea" behind a positional best move has no evidence source yet. Explanations name facts; they don't
  speculate.
- AI explanations per move: today "Explain more" exists on the moment cards. Per-move AI goes through the server
  gateway (**Server**) with cached results.

## 7. Variations (spec §D)

**Done**:

- Engine best line, lines 2 and 3, and the opponent's reply line, each with its evaluation.
- Tap a line to play it out on the board (it steps itself, and can be stepped by hand).

**Next**:

- A free analysis board: the player moves pieces, sees an evaluation, saves variations.
- "Human-friendly alternative" next to the engine-best line. It needs a definition with evidence, for example the
  candidate within 0.3 of best whose line has no sacrifice and fewer forcing moves.

## 8. Opening, middlegame, endgame (spec §E)

**Done**:

- ECO code and name from the bundled table.
- Where the game left book, and who left it with which move.
- Accuracy per phase for both players.

**Next**: opening principles from the board:

- development count by move 10;
- centre pawns;
- castling move;
- king safety (pawn shield);
- middlegame and endgame reports (material trend, conversion, king activity).

## 9. Overview and learning report (spec §§A, F)

The report sheet, from the bar-chart button in the review header, shows:

- result;
- accuracy for both players;
- the summary;
- "The coach's take" (AI on the same facts, test builds);
- move-classification counts for both players;
- opening;
- phases;
- the key-moment list (tap to go there);
- the learning report:
  - did well (great moves, punished mistakes, theory followed, an accurate phase, no mistakes);
  - biggest weakness: the skill behind most costly moves, with the first move where it showed;
  - the thinking error behind it;
  - the pattern, if the same skill cost the player in two or more of their last five games;
  - what to practise;
  - next-game focus;
- the analysis level, with "Analyse deeper".

The learning report uses the same `Skills.of` classification as the skill map. A review therefore updates the
coaching profile (skill scores, focus, insights) the moment it exists.

**Partial**:

- Ratings and time control in the overview.
- Skill scores over time per game are kept on the Progress screen, not in the report.

## 10. Interactive learning (spec §6)

| Feature | Status |
|---|---|
| Retry the move | **Done**, on the player's own errors. Shows the exact position before the move; the player moves on the board. A move the engine already scored is judged from those lines; anything else gets a quick engine check (depth 14, 0.3 s). Within 5 points of the best is "That works". The game move is "Same move", with the refutation shown. Unlimited tries; two hints (the piece, then the arrow). |
| Think Like a Chess Player | **Partial**. The guided routine exists as Think it through (Coach tab) and reviews save positions into it. **Next**: start it straight from a review move. |
| Explore variations | **Partial**. See §7. |
| Ask the AI Coach | **Partial**. "Explain more" on moments and "The coach's take" on the game, both evidence-only. **Server**: a conversational Q&A grounded on the position and engine lines, through the AI gateway with Gemini → Claude fallback. |

## 11. Analysis levels (spec §8)

| Level | Limits | Where |
|---|---|---|
| Standard | MultiPV 3, depth 14, 150 ms a position | Every finished game, automatically, on the phone. |
| Deep | MultiPV 3, depth 20, 700 ms a position | On request from the report. The current review stays on screen until the deeper one replaces it. |
| Advanced | Higher depth, more lines, selective deepening of critical positions | **Server** (a phone shouldn't run minutes of search). |

## 12. Failure modes (spec §10)

| Risk | How it's handled |
|---|---|
| Only analysing mistakes | Every move of both sides has a note. |
| LLM chess facts | The AI gets counted facts and a whitelist of moves; the built-in text needs no AI. |
| Generic explanations | Error text names the actual best move, what it does on the board, and the opponent's answer. |
| Too many key moments | Capped; inaccuracies excluded; decided games capped at Moderate. |
| Inconsistency | Stored lines; fixed limits per level; rules recomputed deterministically. |
| Repeated computation | Lines cached per game; deep analysis only on request. |
| No link to future games | The learning report and skill map share one classifier. |
| Overwhelming beginners | The essential sentence comes first. Lines, the report and retry are one tap away. |
| Ignoring the opponent | Notes, key moments, accuracy, counts and phases for both players. |
| Overconfidence on shallow evals | Lichess thresholds and win-chance scaling (small cp changes near ±7 don't count). **Next**: the depth guard (§3). |

## 13. Phases (spec §11)

| Phase | Status |
|---|---|
| 1 Reconstruction and indexing | Done |
| 2 Stockfish for every move | Done (on device) |
| 3 Classifications, graph, key moments | Done |
| 4 Board and navigation | Done |
| 5 AI explanations and narrative | Partial (evidence narrative done; per-move AI is server) |
| 6 Variations and retry | Partial (lines and retry done; free analysis board next) |
| 7 Phase reports | Partial (opening and phase accuracy; principles next) |
| 8 Coach integration | Done (skill map, focus, insights, learning report) |
| 9 Deep and Advanced | Deep done on device; Advanced is server |
| 10 QA, performance, caching | Partial (unit tests per rule; real-game calibration set next) |

## 14. Tests

| Test | Covers |
|---|---|
| `shared/chess` `GameReviewTest` | Book, blunder, turning point, critical count, missed win + missed tactic, Great/only move, missed draw, no drama for small gaps (Best vs Excellent vs Good), the key-moment cap, decided-game moderation. |
| `OpeningsTest` | Najdorf naming, book exit, set-up positions. The table generator is env-gated (`CHESSMIND_OPENINGS_SRC`). |
| `core/review` `ReviewStoreTest` | Version 1 reviews load without lines; lines and level round-trip; a review rebuilt from stored lines has the opening, the swing and the learning report. |
| `ScreenRenderTest` r3–r6 | Navigation and notation, the report sheet, a line played out, retry with a hint. |

## 15. To verify on a phone

- Deep analysis time on a mid-range phone (expected about 40–60 s for 40 moves).
- Swipe on the move card vs vertical scroll inside it.
- Retry on the 3D board (moves go through `Board3D`'s `onMove`; the 2D path is covered by gesture tests).
- Autoplay pacing at each speed.
