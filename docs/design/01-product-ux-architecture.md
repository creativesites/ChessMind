# ChessMind — Phase 1: Product & UX Architecture

> Status: **Draft for review** · Phase 1 of 5 · No visual design yet
> Owner: Product Design · Last updated: 2026-12-02

This document is the foundation for everything that follows. It's opinionated on purpose: where I think the brief should change, I say so and explain why. Section 9 lists the decisions I need from you before Phase 2 starts.

---

## 1. What ChessMind is (my reading of the brief)

ChessMind is a **chess club in your pocket with two people in it: a sparring partner and a coach.**

- The **opponent** is a believable human-level player. It has a name, a style and a rating you can trust. It wants to win.
- The **coach** sits beside you, not across the board. It speaks rarely, at moments that matter, and only as much as you asked it to. It wants you to get better.
- **Your games are the curriculum.** We don't hand you generic puzzles or courses. We take moments from the games you actually played, show you what happened, and help you notice the same pattern next time.

The promise behind *Play. Understand. Improve.* is a loop:

```
   ┌──────────── PLAY ────────────┐
   │  a calibrated, human-like     │
   │  opponent; coach at your side │
   └──────────────┬───────────────┘
                  ▼
   ┌────────── UNDERSTAND ─────────┐
   │  the 3–5 moments that decided │
   │  the game, in plain language   │
   └──────────────┬───────────────┘
                  ▼
   ┌─────────── IMPROVE ───────────┐
   │  patterns across games become │
   │  a focus; the next game and   │
   │  the coach reinforce it       │
   └──────────────┬───────────────┘
                  └──────► back to PLAY
```

Every screen should exist to serve one part of this loop. If it doesn't, we cut it.

### What makes this different from existing chess apps

| Most chess apps | ChessMind |
|---|---|
| Bots are weakened engines with a number on them | Opponents play like humans at that rating, and the number means something |
| Bots are skins on one engine | Each opponent has a style you can feel over the board |
| Coaching is a review you read after the game | Coaching happens during the game, at the right moment, at the level you chose |
| Reviews are an engine console: centipawns, eval graphs, best-move lists | Reviews tell the story of the game: what decided it and what to take away |
| Training means a separate puzzle feed | Training uses positions from your own games |
| Progress means a rating graph | Progress means knowing what you're getting better at, and what's still costing you games |

---

## 2. Who we're designing for

**Main user: "Dana", 1150.** Dana plays a few times a week, mostly 10–15 minute games. Dana knows the opening principles in theory but drops a piece about once a game. Puzzle feeds feel like homework, and engine reviews are a wall of red. Dana wants to reach 1400 and enjoy the games on the way there.

**Edge users to keep in mind:**
- **"Sam", 700:** a returning casual player. Needs the coach more and is easily overwhelmed.
- **"Priya", 1550:** a club player. Wants a strong sparring partner and a sharp review, and will turn the coach off.

Design rule that follows from this: **the default experience is tuned for Dana, and Sam and Priya each get there with one setting**, not a different app.

---

## 3. Core user journeys

These are the journeys the architecture has to make easy, in priority order.

### J1. First run → first game → first insight (most important)
1. Open app → one short welcome screen (the promise, no carousel).
2. **One question:** "How do you know chess?" (4 options) + optional "I have a rating" field. This seeds a starting estimate.
3. **Pick a coaching style** by seeing it, not by reading about it: the same position, shown three ways (Subtle / Guided / Direct). Tap the one you like.
4. **Meet your first opponent:** we recommend one near your estimate. One tap to play.
5. A coached, untimed first game. The coach introduces itself once, in context.
6. Game ends → completion screen → **one personal insight**, which is the first proof that the app is paying attention.
7. Gentle prompt: "Save your progress" (account creation is deferred and optional).

**Target:** under 60 seconds from install to first move. No account, no questionnaire, no tutorial video.

### J2. Returning player: play now (2 taps maximum)
Home → **Play** card (pre-filled with a suggested opponent and your last settings) → game starts.
Alternatives one tap away: *Rematch last opponent*, *Resume game in progress*.

### J3. Discover a new opponent
Home or Opponents tab → browse by rating band and style → opponent profile (style, tendencies, your record against them) → **Play** → pre-game sheet → game.

### J4. A coached game with a meaningful intervention
Mid-game, Dana selects a move that hangs a knight → the move is **held, not played** → the coach responds at Dana's chosen level → Dana reconsiders or plays anyway → the game continues. Later, at a critical position, the coach offers a **"Think it through"** moment (see 6.3).

### J5. After the game: understand it
Completion → **Review** → "Key moments" (3–5 cards) → tap one → board jumps to that move → what you played, what was better, why, what happened next → **"Revisit this position"** saves it for practice.

### J6. Work on a weakness
Coach tab → "Your current focus: piece safety (4 of last 6 games)" → evidence (the actual moments) → actions: *Revisit 5 positions* / *Play a focus game* (the coach watches for this theme specifically).

### J7. Resume an interrupted game
App killed or phone call mid-game → reopen → Home shows "Game in progress vs Marco · your move" as the top card → one tap restores the exact state, clocks paused.

### J8. Rated game → rating change
Pre-game sheet → Rated → coach goes quiet → game ends → rating change shown with context ("+14 · beat a 1250 opponent") → review now has full coaching.

### J9. A rivalry develops (long-term)
After several games with the same opponent, their profile shows a head-to-head history and **what they've noticed about you** ("Marco has noticed you often castle late"). Over time, opponents become characters you have history with.

---

## 4. Information architecture

### 4.1 What I'm changing from the brief

1. **Merge "Personal Coach" and "Progress & Statistics" into one area: _Coach_.** The brief describes them separately, but they answer the same question: *how am I doing, and what should I work on?* Two areas would split insight from evidence. Inside Coach, insights come first and statistics support them.
2. **Remove "Choose Elo" and "Choose Playing Style" as separate entry points.** The opponent roster already *is* the rating × style grid. Rating and style become **filters** in opponent discovery, not separate flows.
3. **Replace "Adaptive Challenge" as described.** An opponent that silently adjusts its strength contradicts the core promise that ratings mean something. See 7.3 for the alternative: *Next Challenge*, a recommendation engine that picks the right calibrated opponent for you, plus an explicitly labelled "Adaptive" sparring mode that shows no rating.
4. **Make "Think Before You Move" part of coached games, not a separate mode.** Making players do it on every move is exhausting and turns a game into homework. It works best at the 2–4 critical moments per game, and as a way to practise positions from your own games (see 6.3).
5. **Add "Learning activities" with discipline:** only two at launch, both built from your own games: *Revisit* (positions you got wrong) and *Focus game* (a game where the coach watches one theme). No puzzle feed, no courses, no lesson library at launch.

### 4.2 Navigation: 4 bottom tabs

```
┌─────────┬─────────────┬─────────┬─────────┐
│  Home   │  Opponents  │  Coach  │  Games  │
└─────────┴─────────────┴─────────┴─────────┘
       Profile avatar (top-right of Home) → Profile & Settings
```

| Tab | Job | Why it earns a tab |
|---|---|---|
| **Home** | Start playing. Resume. One insight. | Playing is the main action, so the first tab leads with it |
| **Opponents** | Discover, compare and revisit opponents | Opponents are a core differentiator with lasting relationships; they deserve their own place |
| **Coach** | Your development: focus, strengths, weaknesses, progress, practice | The "Improve" part of the loop |
| **Games** | History, reviews, replays, filters | The "Understand" part; reviews must be easy to find again |

**Why not a "Play" tab?** Home *is* the Play screen. A separate Play tab would duplicate Home's primary action and leave Home as a passive dashboard, which is exactly the cluttered home screen the brief warns against. Play setup is a **bottom sheet** that opens from anywhere (Home, an opponent profile, Rematch).

**Why not 5 tabs with Settings?** Settings is visited rarely. It belongs behind the profile avatar, like in most premium Android apps.

**During a game, the bottom navigation is hidden.** The game is full screen and immersive. Leaving it is an explicit action, and the game is preserved.

### 4.3 Sitemap

```
App launch
├── Onboarding (first run only)
│   ├── O1 Welcome
│   ├── O2 "How do you know chess?" (+ optional rating)
│   ├── O3 Choose coaching style (live examples)
│   └── O4 Meet your first opponent → G1 Live game
│
├── HOME (tab 1)
│   ├── Resume card (if game in progress) → G1
│   ├── Play card (suggested opponent + last settings) → P1 Pre-game sheet → G1
│   ├── Rematch / recent opponents row
│   ├── Coach insight (1 line) → C1
│   ├── Last game summary → R1 Review
│   └── Profile avatar → S0 Profile & Settings
│
├── OPPONENTS (tab 2)
│   ├── OP1 Roster (filter: rating band, style; sort: recommended/rating)
│   │   └── OP2 Opponent profile
│   │       ├── Style & tendencies, strengths
│   │       ├── Your head-to-head record & games → R1
│   │       ├── "What they've noticed about you" (rivalry)
│   │       └── Play → P1
│   └── OP3 Next Challenge (recommended progression)
│
├── COACH (tab 3)
│   ├── C1 Coach overview
│   │   ├── Current focus (1 theme) + evidence
│   │   ├── Strengths / areas to improve (skill map)
│   │   ├── Recent insights feed
│   │   └── Rating summary
│   ├── C2 Skill detail (e.g. "Piece safety") → evidence moments → R1 at that move
│   ├── C3 Progress (rating history, results by band/style, trends)
│   ├── C4 Revisit (practice positions from your own games)
│   └── C5 Focus game setup → P1 (preset) → G1
│
├── GAMES (tab 4)
│   ├── H1 Game history (filters: result, opponent, style, rated/coached, date)
│   └── R1 Game review
│       ├── R2 Key moments
│       ├── R3 Move-by-move replay (+ alternatives, explanations)
│       └── R4 Phase summary (opening / middlegame / endgame)
│
├── PLAY FLOW (modal, launched from anywhere)
│   ├── P1 Pre-game sheet (opponent, mode, colour, time, coaching level)
│   ├── G1 Live game
│   │   ├── G2 Coach drawer (expanded)
│   │   ├── G3 Think-it-through moment
│   │   ├── G4 Game menu (resign, draw, takeback, settings, coach level)
│   │   ├── G5 Promotion picker, draw offer, resign confirm
│   │   └── G6 Pause / leave game
│   └── G7 Game complete → R1 / Rematch / New opponent / Home
│
└── PROFILE & SETTINGS (S0)
    ├── Profile (name, rating, account / sync)
    ├── Board & pieces, Sound & haptics, Gameplay (move confirmation, coordinates, premoves)
    ├── Coaching (default level, Think-it-through, notifications)
    ├── Game defaults (mode, time control, colour)
    ├── Appearance (theme)
    ├── Account, data & privacy (export PGN, delete data, AI processing consent)
    └── About / Calibration explainer
```

### 4.4 Screen inventory

**Launch scope = 27 screens/sheets.** IDs are stable so later documents and the coding agent can refer to them.

| ID | Screen | Type | Primary action |
|---|---|---|---|
| O1–O4 | Onboarding | Full screen | Get to the first game |
| HM | Home | Tab | Play |
| P1 | Pre-game sheet | Bottom sheet | Start game |
| OP1 | Opponent roster | Tab | Open a profile |
| OP2 | Opponent profile | Screen | Play this opponent |
| OP3 | Next Challenge | Screen/section | Accept challenge |
| G1 | Live game | Full screen | Make a move |
| G2 | Coach drawer | Bottom sheet over the controls area | Read / act on coaching |
| G3 | Think it through | In-game state | Choose candidates, commit |
| G4 | Game menu | Sheet | Resign / draw / takeback / settings |
| G5 | Promotion, draw offer, resign confirm | Dialogs | Confirm |
| G6 | Leave game | Dialog | Save & leave |
| G7 | Game complete | Full screen | Review |
| R1–R4 | Review (summary, key moments, replay, phases) | Screen + states | Understand a moment |
| C1 | Coach overview | Tab | Act on the current focus |
| C2 | Skill detail | Screen | See evidence → revisit |
| C3 | Progress | Screen | Understand the trend |
| C4 | Revisit | Screen | Practise a position |
| C5 | Focus game | Preset → P1 | Start a focused game |
| H1 | Game history | Tab | Open a game |
| S0–S6 | Profile & settings group | Screens | Adjust |
| X1 | Concept card ("What's a fork?") | Sheet, from any coach text | Learn a term |
| X2 | Calibration explainer ("What does 1200 mean here?") | Sheet | Build trust |

**Global states we'll design once and reuse:** empty states (no games, no insights yet, no rivals), loading (on-device analysis in progress), offline (AI explanations unavailable, everything else works), error (corrupted save, failed sync), paywall (if Q11 says yes).

---

## 5. How the main features connect

The connections matter more than the individual screens. These are the threads:

1. **Moments are the shared unit.** A *moment* is one position + what you played + what was better + a theme (e.g., "undefended piece"). Moments are created during the game (coach interventions), surfaced in the review (key moments), collected into skills (Coach → Piece safety → 7 moments), and practised in Revisit. **One data object, four views.** This is what makes the product feel coherent and not like disconnected features.
2. **The current focus drives the coach.** Coach tab sets "Focus: piece safety". During games the coach watches for that theme first, the review highlights it, and Home's insight line mentions it. The player feels a single coherent teacher.
3. **Opponents carry history.** Every game links to an opponent. The opponent profile shows your record, your games and (in a rivalry) what they've noticed. Rematch is always one tap from completion and from Home.
4. **Ratings flow from rated games only** (see 7.2). Coached games feed the *skill model*, not the rating. That keeps the rating honest and the coaching free.
5. **Every coach statement can be traced back to a position.** Coach text always links to the moment on the board it refers to. No unsupported advice. This is the visual guarantee of "LLMs don't decide chess truth".

---

## 6. Key interaction concepts (the ideas the design will be built around)

### 6.1 The board is the coach's main voice
The coach mostly **draws on the board** (arrows, highlighted squares, a ghost piece showing a threat) and uses only one short line of text. Words are for *why*, and the board shows *what*. This keeps the board central and reduces text, which is also cheaper and works offline.

### 6.2 The held move
In coached games, if you select a move that the engine flags as a real mistake (threshold tuned by coaching level), the move is **held**: the piece moves visually with a soft amber tint, and the coach responds. Your options are **Reconsider** (the piece slides back) or **Play it anyway**. Coaching levels control *what the coach says*:

| | Subtle | Guided | Direct |
|---|---|---|---|
| Triggers on | Blunders only | Mistakes + blunders, missed tactics | Mistakes, blunders, missed opportunities, key ideas |
| Held-move response | "Take another look?" + a highlight on the endangered square | A question: "What happens to your knight after …Bxe4?" + arrow | Explanation + the better move shown as a ghost + "why" |
| Proactive hints | None (coach glyph glows when there's a hint; tap to see it) | At critical moments | At critical moments + opening/plan comments |
| Feels like | A friend tapping your shoulder | A coach asking questions | A teacher explaining |

The coach **never comments on every move.** We'll set a budget (for example, at most ~1 unprompted intervention per 5 moves at Guided) so it stays meaningful.

### 6.3 "Think it through" (the brief's *Think Before You Move*)
At a **critical moment** (the engine sees a big gap between the best move and plausible alternatives), the coach offers: *"This is an important moment. Think it through?"* You can accept or ignore it.

If accepted, a guided 3-step interaction happens **on the board**, in the coach drawer:
1. **Scan:** "What is Black threatening?" Tap the squares/pieces. Immediate feedback.
2. **Candidates:** "Show me up to 3 moves you're considering." Each appears as a ghost arrow.
3. **Check:** for each candidate, the coach shows the opponent's most likely reply (with Maia-style human likelihood). "If Nxe5, Black plays …Qa5+ and wins your knight."
4. **Commit:** play your chosen move. The coach notes the habit, not just the move.

The same interaction is reused in **Revisit** (C4) for positions from your own games. One mechanic, two places. It's never a timed puzzle and there's never a fail screen.

### 6.4 Reviews tell a story
The review opens on **Key moments**, not on move 1 and not on an eval graph:
> *"You were better out of the opening. On move 18 you missed a fork, and the game turned on move 23 when your bishop was left undefended."*

Then 3–5 moment cards. The advantage is shown as a simple **advantage bar** with words (Winning · Better · Equal · Worse · Losing). Numbers (and accuracy) are hidden behind an "Engine details" toggle for players like Priya.

### 6.5 Calibration you can trust, without explaining Maia
Every rating badge carries a small "calibrated" mark. Tapping it opens X2: *"Marco plays like a typical 1200-rated player. We test this against thousands of real games. Marco learns from experience, but his rating never changes without being re-tested and announced."* That one paragraph covers the whole architecture.

---

## 7. Opinionated positions (where I'm challenging the brief)

### 7.1 Opponents are fixed characters with fixed ratings
For memory, relationships and calibration to mean anything, **a named opponent should have one rating**. "Marco, 1200, Aggressor" is a person. "Aggressor, slider 600–2000" is a setting.
- Launch roster: **~20 named opponents**, roughly every 75–100 points from ~600 to ~2000, with styles **rotated** so every ±150 window has at least 3 different styles.
- **Custom game** offers an unnamed *Sparring partner* at any rating and style, without memory or relationship. This handles the "I want exactly 1275" need without diluting the characters.

### 7.2 Separate "Coached" games from "Rated" games
If the coach can hold your blunders, a rating earned that way is meaningless, and it would make our calibrated opponents look miscalibrated.
- **Coached** (default): coach on, takebacks allowed, untimed or relaxed clocks. Feeds the skill model. **No rating change.**
- **Rated:** coach silent until the end, no takebacks, clock on. Changes your ChessMind rating.
- The player always knows which one they're in: a mode chip on the pre-game sheet and in the game header.

### 7.3 Adaptive difficulty: recommend, don't secretly adjust
- **Next Challenge** (OP3): after each rated game, we recommend the next opponent (slightly above your level, or a style you struggle against). This is adaptive progression with honest ratings.
- **Optional "Adaptive sparring"**: a separate opponent with no rating shown, explicitly labelled as adjusting to you. Unrated. This is for people who just want a close game.

### 7.4 Keep the four learning layers visibly separate in the UI
| Concept | Where it appears | What the user sees |
|---|---|---|
| Base strength | Rating badge everywhere | "1200 · Calibrated" |
| Opponent experience | Opponent profile | "Plays a more careful opening since last update" (versioned, like release notes) |
| Player-specific adaptation | Opponent profile, rivalry section | "Marco has noticed you often castle late" (on/off per opponent) |
| Adaptive difficulty | Only on the Adaptive sparring partner | "Adjusts to you · unrated" |

### 7.5 Things I'd leave out at launch
- **Opponent chat / trash talk.** It's gimmicky and blurs the opponent/coach split. Personality should come through the *play*, plus one short line on the completion screen at most.
- **Streaks, XP, badges, leagues.** These go against "calm, focused, premium" and train people to optimise the metric instead of their chess.
- **Accuracy % as a headline number.** It's demoralising and misleading at 1000–1300 (a 72% "accuracy" win feels like failure). It stays available, but tucked away.
- **Blitz/bullet.** They work against "understand your decisions". Launch with untimed, 15+10, 10+5 and 30+0. Revisit 5+3 later.
- **Human vs human online play.** It's out of scope and changes the product category.

### 7.6 Offline-first behaviour should shape the UI
- On-device: rules, opponents, engine analysis, **templated** coach messages ("Your knight on e4 is undefended"), review key moments.
- Cloud (when available): richer natural-language explanations ("Explain more"), the review narrative paragraph, cross-game insights wording.
- Design consequence: **every coach message has a short on-device version.** "Explain more" is the only action that needs the network, and it has a clear offline state. Nothing in gameplay waits on a network call.

---

## 8. Missing pieces I've added

- **Pre-game sheet (P1)**: the single place for mode, colour, clock and coaching. Defaults are remembered, so it's usually just one tap on "Play".
- **Game complete (G7)**: a moment of closure before the review. Result, one insight, rating change (if rated), opponent's one-line reaction, and the actions: Review · Rematch · New opponent.
- **Resume & interruption handling (J7)**: auto-save every move, and clocks pause when the app is backgrounded in coached games. Rated games get a 60s grace period, then the clock pauses with a note (we're not a server-arbitrated platform, so there's no reason to punish a phone call).
- **Concept cards (X1)**: any chess term in coach text ("fork", "outpost", "opposition") is tappable and opens a 3-line explanation with a mini-board.
- **Calibration explainer (X2)**: trust is a feature and needs its own surface.
- **Empty states with a purpose**: e.g. Coach tab before 3 games: "Play 3 games and I'll start to see patterns. Here's what I noticed from your first one."
- **Analysis-in-progress state**: on-device review takes a few seconds. The review shows the result immediately and fills in moments as they're ready (progressive, not a spinner).
- **Data controls**: export PGN, delete history, consent for sending positions to cloud AI.

---

## 9. Decisions I need from you

My recommendation is listed first for each.

| # | Decision | My recommendation | Alternatives |
|---|---|---|---|
| **Q1** | Navigation | 4 tabs: Home · Opponents · Coach · Games | 5 tabs with a separate Play tab; or 3 tabs (fold Opponents into Home) |
| **Q2** | Merge Personal Coach + Progress | Yes, into one "Coach" tab | Keep them separate |
| **Q3** | Opponent model | Fixed named characters at fixed ratings (~20), plus an unnamed custom sparring partner | Personality + adjustable rating slider |
| **Q4** | Coached vs Rated | Separate modes; only Rated affects rating | Every game rated; or coached games rated if only Subtle coaching is used |
| **Q5** | Rating scale | Anchor to the **Lichess** scale (Maia's training data) and call it "ChessMind rating", with an "≈ Lichess" note in X2 | Chess.com scale; FIDE-like scale. *This matters: at 1000–1300 these scales differ by 200–400 points, so "1200" means different things to different users.* |
| **Q6** | Opponent memory scope | **Per player**: "Marco has played you 12 times and noticed…", stored locally | Global (learns from all users, cloud) + per player; this affects privacy, offline and what the profile can say |
| **Q7** | Player-specific adaptation | On by default in Coached games, shown transparently; **off** in Rated games so ratings stay fair | Always on; always opt-in |
| **Q8** | The coach's identity | An unnamed **"Coach"** with its own symbol (not a face), so it's clearly distinct from opponents | A named coach persona (e.g. a character with a portrait) |
| **Q9** | Opponent personality expression | Through play + one short line at game end. No in-game chat | Occasional in-game reactions; none at all |
| **Q10** | Time controls at launch | Untimed, 10+5, 15+10, 30+0 | Add 5+3 blitz; or untimed only at launch |
| **Q11** | Premium | Decide the model now so the design can include it honestly. My suggestion: free = all opponents + on-device coaching + reviews; premium = cloud explanations ("Explain more", narrative reviews, deep insights) + rivalries | No monetisation in the prototype; or a different split |
| **Q12** | Accuracy % | Hidden behind "Engine details" | Shown in the review header |
| **Q13** | Account | Local-first, no sign-up needed; optional sign-in for sync/backup | Required sign-in |
| **Q14** | Landscape | Phase 1 portrait only; landscape gameplay layout documented, not prototyped | Prototype landscape too |

---

## 10. What happens next

Once you've answered (or overruled) the decisions above:

**Phase 2 — Visual direction.** I'll present three genuinely different directions, each shown on the same two screens (Home + Live game with an active coach intervention) so you can compare them fairly. Working titles:
1. **"Study"**: warm, editorial, library-like. Serif display type, ivory and walnut, a tournament-hall calm.
2. **"Instrument"**: precise and engineered. Near-black surfaces, a single gold accent, a tight grid, like a premium watch face.
3. **"Night Garden"**: deep green and charcoal, soft emerald light, calmer and more atmospheric, built for long evening sessions.

Each will come with HEX palettes, a type pairing, board/piece treatment, nav treatment and the coach drawer design, rendered as viewable mockups.
