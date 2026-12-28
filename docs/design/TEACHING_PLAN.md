# From commentary to teaching: audit and plan

December 2026. The goal: ChessMind should make the player better. That means teaching the opening while it is being
played, giving the player a plan in the middlegame and endgame, and a review that walks through the game step by step.
This document measures how far the app is from that and sets the order of work.

It builds on [`GAME_ANALYSIS_PLAN.md`](GAME_ANALYSIS_PLAN.md) and
[`GAME_ANALYSIS_SPEC.md`](../product/GAME_ANALYSIS_SPEC.md). Where they disagree about the review's structure, this
document is the newer proposal.

## 0. Status

All five steps are written (version 0.8.0). The decisions in §5 were taken as recommended. The sections below describe
the app **before** this work.

| Step | State |
|---|---|
| 1. Truth and reasons | Done. On the 12-game harness: 0 wrong win/loss claims in 110, a specific reason for 145 of 149 mistakes and 336 of 397 good moves. The harness is `TeachingAuditTest`. |
| 2. Guided review | Done. All 97 critical and high moments on the harness are stops. |
| 3. Opening coach | Done: six lessons, opponents with opening books. Stockfish checks every lesson move, detour and book move (`LessonsTest`). |
| 4. Game plan coach | Done: `GameStory`, `Plans`, the Plan button, and a word from the coach when the game changes, at most once every five moves. |
| 5. Learning loop | Done: positions return after 1, 3, 7 and 21 days, the coach watches the player's focus, and the game-over lesson comes from the review. |
| 5. AI gateway | Written and tested, **not deployed**. Setup is in [`backend/README.md`](../../backend/README.md). |

Still open:

- **Not tried on a phone.** Extra engine work on a mid-range phone is the thing to watch (§6).
- **No strong player has read the lessons.** The engine checks the moves, not the teaching. The full text to review is
  in [`OPENING_LESSONS.md`](../product/OPENING_LESSONS.md).
- How often the plan coach speaks in real games has not been measured.
- Lessons don't yet appear as a chapter in the review (§3.4, point 6). The review names the opening and explains its
  moves, but doesn't compare them with the lesson.

## 1. Summary

The foundation is sound: engine, rules, per-move analysis, held moves, retry, skill map. The gap is what sits on top.

1. **The match coach is an alarm, not a teacher.** It speaks when a move is bad or a moment is critical. It has no
   notion of an opening, a plan or the game so far.
2. **The opponents make opening study impossible.** They leave known openings almost at once (§2.1).
3. **The review rates moves but rarely says why.** Some of the reasons it does give are wrong (§2.3).
4. **The step-by-step review mostly exists, but it is hidden** behind a second, weaker review that opens first.
5. **Release builds have no AI coach**, so every player outside our test builds gets only the built-in text.

The central piece of work is a shared **reasons engine**: code that works out *why* a move is good or bad from the
board and the engine's lines. The opening coach, the in-game plans and the review all need it.

## 2. What the audit found

**Method.** The code was read end to end, then run. Twelve games were played by the app's own bots against each other
(Ada standing in for the player), reviewed with the real `GameReviewer`, and worded by the real `ReviewCopy`: 1,112
half-moves, 556 of them the "player's". The existing screens were rendered and checked.

**Limits.** Host Stockfish 16 was used, not the app's 19. Twelve bot games are a small sample and bots don't err
exactly like people. In-game coach behaviour was recomputed from the review's engine lines at Guided level, not
captured from live matches. Nothing was run on a phone. Treat the percentages as sizes, not precise values.

### 2.1 Openings

| Finding | Evidence |
|---|---|
| The match never looks at the opening. | `Openings` is used only by `GameReviewer`. Nothing in `feature/match` refers to it. |
| Opponents don't play openings. | `BotPolicy` picks from engine candidates with added randomness; there is no opening book. |
| So a player can't practise one. | 200 tries per opponent per opening, with the player making the right moves (table below). |
| We know opening names, not ideas. | `openings.tsv.gz` holds positions and names. There are no plans, explanations or common mistakes. |
| Coaching in the opening is close to nil. | The coach spoke on 3 of 120 opening turns. |

How often each opponent's replies allow the player to reach the opening:

| Opening (target position) | Ada | Elena | Tomasz | Marco | Iris |
|---|---|---|---|---|---|
| Italian (1.e4 e5 2.Nf3 Nc6 3.Bc4) | 2% | 3% | 3% | 5% | 2% |
| Ruy Lopez (…3.Bb5) | 3% | 4% | 3% | 4% | 3% |
| Queen's Gambit (1.d4 d5 2.c4) | 22% | 21% | 25% | 24% | 13% |
| London (1.d4 d5 2.Bf4 Nf6 3.e3) | 3% | 4% | 4% | 5% | 4% |

Real opponents won't always allow an opening either. But against 1.e4 these bots often play
1…d6, 1…c6 or even 1…a5, each in roughly one game in ten. That is engine choice plus randomness, not an opening.

### 2.2 Middlegame and endgame

| Finding | Evidence |
|---|---|
| The coach is silent on most turns. | It spoke on 38 of 556 turns (18 offers to think and 22 held moves, twice on the same turn). |
| It misses many real mistakes. | Silent on 26 of 45 mistakes, blunders and missed wins. Causes: the 180 cp threshold and the 8-ply cooldown. |
| It never gives a plan. | No coach text covers pawn structure, a plan, an exchange or an endgame technique. |
| It has no memory of the game. | `ExplainRequest` carries one position and facts about one move. `coachLog` is used only after the game. |
| It doesn't know the player. | The Coach tab's weekly focus and skill map are never read by the match. |
| Quiet hints teach nothing. | The reason for a quiet best move is always "It improves your position." |
| The game-over lesson isn't about the chess. | `CoachCopy.lesson` counts held moves and think-throughs. |

Silence is not a fault by itself: a coach that talks every move is worse. The problem is that nothing useful is said
at the moments that call for it: leaving the opening, a change in structure, a trade, entering an endgame.

### 2.3 Game review

**Structure**

- It opens on "moments": at most three cards, the player's moves only, starting at the *turning point* rather than the
  start of the game. The last card's button is "Back to first".
- Full navigation (every move, next key moment, autoplay, retry, engine lines) is behind an "Every move" pill.
- In the 12 games there were 96 critical or high key moments, both sides. The opening cards showed 21 of them.
- The big button in the every-move view is always "Next move". "Next key moment" is a small unlabelled icon, one of
  seven, and skips the "left book" and "endgame begins" stops.
- "Explain more" exists on the moment cards but not in the every-move view.

**Teaching content**

| Finding | Evidence |
|---|---|
| Good moves are never explained. | 0 of 429 of the player's sound moves got a reason. Typical: "Be2 was the engine's move." |
| Most errors have no reason either. | 82 of 127. Typical: "Re1 was an inaccuracy. d5 was more accurate." |
| Phases are measured, not taught. | Accuracy per phase only, and "opening" is hard-coded as the first 10 moves each. |

**Things it gets wrong.** For a teaching app these matter most.

| Bug | Size | Cause |
|---|---|---|
| "X wins the pawn" when the exchange is even | 13 of 42 claims | `ReviewCopy.does` calls every capture a win |
| "…strongest answer is X, winning the queen" when the player recaptures it | 16 of 41 claims | `moveCopy` looks only at the next capture |
| The green best-move arrow starts on the wrong piece or an empty square | 150 of 807 arrows | The arrow is drawn on the position *after* the move played |

`GameReviewer.lostPiece` and `HeldMoveDetector.loosePiece` make the same assumption, so held moves, skill scores and
the facts sent to the AI coach can carry it too. That was found by reading the code, not measured.

One example shows the whole problem. In the Fried Liver position, 5…Nxd5 allows 6.Nxf7, which forks queen and rook
and drags the king into the open. The review says: *"Marco's strongest answer is Nxf7, winning the pawn."* A famous
lesson is on the board and the review misses it.

### 2.4 What to keep

- The rule that Stockfish finds the facts and AI only words them, with `AnswerValidator` rejecting invented moves.
- Held moves, Think it through, and Retry with hints. They make the player think, which is what teaches.
- Stored engine lines: better explanations will apply to old games without re-analysis.
- The board, arrows, coach panel and report sheet. Nothing here needs a visual redesign.

## 3. What we build

### 3.1 The reasons engine (`shared/chess/.../explain`)

Input: a position, a move, the engine's lines. Output: ranked reasons, each with the evidence behind it.

- **Material, correctly.** Follow the line until captures settle, then compare. "Wins", "trades" and "loses" become
  different words.
- **What the move does:** develops, castles, fights for the centre, defends a piece, meets a threat, creates a threat,
  opens a file, makes or stops a passed pawn, activates the king.
- **Why the other move was better:** the difference between the two lines. "After Nxd5, Nxf7 forks your queen and rook;
  Na5 hits the bishop first."
- **No evidence, no claim.** If nothing is found, say the moves are close, or that the point is a long line the player
  can play out. Never pad.

It is pure Kotlin, so it works offline, in release builds, and later on the server.

### 3.2 Opening coach

**What the player sees**

1. The player starts normally. When the moves match a lesson, the coach asks once:
   *"This is heading for the Italian Game. Want to learn it as we play?"* **Teach me** / **Just play**.
2. **Teach me:** before each of the player's moves the coach gives the *idea*, not the move: "Your king's bishop is
   next. Which square looks at f7, Black's weakest point?" The help goes question → marked piece → arrow.
3. A move off the line is not a blunder. The coach says what it changes and offers a takeback or to play on.
4. When the opponent leaves the line, the coach says so and falls back to principles. That is a lesson in itself.
5. At the end of the line comes a handover: what was achieved, the plan from here, and one thing to watch for.
6. Next time it steps back: full guidance, then questions only, then "play it from memory".

A lesson can also be started from the Coach tab or the pre-game sheet, for both colours.

**What it needs**

- `OpeningLesson` data: a move tree with the idea behind each move, common replies, typical mistakes, the resulting
  plan. The engine checks every line in tests.
- First set, for 600–1600 players. White: Italian, London, Queen's Gambit. Black: 1…e5 and the Caro-Kann against
  1.e4, the Queen's Gambit Declined against 1.d4.
- **An opening book for the opponents.** In a lesson the opponent follows the line, with common side-lines mixed in as
  the player improves. In normal games each opponent gets a small weighted repertoire that fits their character.
- Per-opening progress stored on the device.

### 3.3 Game plan coach (middlegame and endgame)

**`GameStory`** holds the match so far: opening, structure, plan, what went wrong, material and king safety over time.
Every coach message and AI request reads it, so advice can refer back: "You gave up the bishop on move 12, so keep the
dark squares covered."

**The coach speaks at turning points, not on every move:**

| When | What it gives |
|---|---|
| Leaving the opening | Where both sides stand, one plan, the piece to improve first |
| The structure or king safety changes | What changed, and how the plan changes |
| Before a major trade | Whether trading helps, given who is ahead |
| After a mistake by either side | How to hold on, or how to make it count |
| Entering an endgame | The type, the goal (win or hold), the technique: king to the centre, opposition, rook behind the pawn |
| The player taps "What's my plan?" | The current plan at any time |

- Plans come from recognisable features (open file, isolated pawn, passed pawn, weak king, bad piece). **A plan is
  shown only if the engine's own top lines support it.**
- Coaching level sets how much: Subtle on request only, Guided a question first, Direct the plan outright.
- The weekly focus changes what the coach watches for. A piece-safety player gets a lower hold threshold for loose
  pieces.
- Held moves gain a line of context from the story. The cooldown no longer hides clear mistakes; those get a quiet
  note after the move rather than a hold.
- Hints for quiet moves use the reasons engine.

### 3.4 One guided review

One screen with one route through the game, starting at the start:

1. **Opening screen:** result, accuracy, a two-sentence story, **Start review**.
2. **Next** goes to the next stop, and the skipped moves play quickly on the board. A stop is a key moment by either
   side, or a chapter break (end of opening, start of endgame).
3. **Key moments / Every move** is a visible switch by the button. It changes what Next does and keeps the player's
   place. Every move has feedback either way.
4. **At the player's own mistakes it asks first:** "This move let Marco back in. What would you play?" Try it, take a
   hint, or see the answer. It is always skippable.
5. **Each stop explains** what happened, why, what was better, and the habit. The idea plays out on the board.
6. **Chapters teach:** the opening against its lesson; the middlegame plan and whether it was followed; the endgame
   type and technique.
7. **Finish:** one lesson, one position saved to practise, and what the coach will watch for next game.

This replaces the three moment cards. The board, ribbon, transport, retry, lines and report are reused.

What makes it better than Chess.com for our purpose: it asks before it tells, it knows the opening being studied, it
remembers earlier games, and it carries the lesson into the next match.

### 3.5 The learning loop

- Lesson → match → review → practice → next match all read the same focus and opening progress.
- Saved positions come back after 1, 3, 7 and 21 days instead of once.
- The game-over lesson comes from the review's biggest finding.

### 3.6 AI coach in release builds

The gateway in [`AI_PROVIDER_ARCHITECTURE.md`](../AI_PROVIDER_ARCHITECTURE.md) must be deployed before real players
get AI explanations. Everything above works without it. AI then adds natural wording, answers to "why not this move?"
and the story of the game.

## 4. Order of work

| Step | Delivers | Done when (same 12-game harness) |
|---|---|---|
| **1. Truth and reasons** | The three bugs fixed; reasons engine; used in review, held moves and hints; the harness added to the tests | No false win/loss claims; no misplaced arrows; at least 80% of the player's errors have a specific reason |
| **2. Guided review** | §3.4 | A first-time user goes from start to lesson using only Next; every critical or high moment is a stop |
| **3. Opening coach** | §3.2 with the Italian first, then the other five; opponent opening books | In a lesson the opponent follows the line; every lesson line passes the engine check |
| **4. Game plan coach** | §3.3 | A plan at each phase change; every plan shown is backed by an engine line; no more than about one unprompted message per 5 moves |
| **5. Learning loop and AI gateway** | §§3.5, 3.6 | AI explanations in a release build; focus carried between games |

Step 1 goes first because the others would otherwise repeat its errors with more confidence. Steps 2 and 3 don't
depend on each other and can swap.

## 5. Decisions needed

| Question | Recommendation |
|---|---|
| Should the opponent follow the line in a lesson? | Yes, and say so. Practice needs the position on the board. |
| Is the first set of six openings right? | Yes. Few and well taught beats many. |
| Who checks the lesson text? | A strong player should read each lesson. The engine can check moves, not teaching. |
| When does the AI gateway go live? | After step 3. It costs money per use, and the built-in coaching should be good on its own first. |

## 6. Risks

- **Too much talk.** Mitigation: message budget, one-tap "less", and Subtle stays quiet.
- **Confident but wrong advice.** Mitigation: evidence for every claim, plans checked against engine lines, and the
  harness run on every change.
- **Phone speed.** Extra engine work happens during the opponent's thinking time; needs a check on a mid-range phone.
- **Lesson content is real writing work.** The Italian is built first to prove the format.
