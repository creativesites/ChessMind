# ChessMind Game Analysis — product specification

> The product owner's specification for Game Analysis, recorded as given (December 2026). It defines what the review
> screens must do; the approved prototype (`docs/design/prototype-v3`) stays the visual source of truth. How it is
> being built, and what is done, is in [`docs/design/GAME_ANALYSIS_PLAN.md`](../design/GAME_ANALYSIS_PLAN.md).

---

I really like this direction. And I want to make one distinction that should shape the entire feature:

ChessMind should not merely tell a player whether a move was good or bad. It should help them understand the entire game, understand why it unfolded the way it did, recognise the decisions that mattered, and carry something useful into their next game.

That's the difference between an engine-analysis screen and a genuinely intelligent chess-learning system.

I agree with using Chess.com's Game Review as our benchmark. We should borrow its strongest interaction patterns: move-by-move navigation, evaluations, move classifications, key moments, alternative moves and explanations. But ChessMind should go further in the depth of its explanations, the continuity of its coaching and the way it turns analysis into a personal learning journey.

I would design this as one of ChessMind's flagship features, not a small tab attached to game history.

### ChessMind Game Analysis

Full-game intelligence · Move-by-move exploration · Personal improvement

The experience should have two complementary ways of exploring the same analysis:

* Full Game Review: Every move is analysed, from the first move to the final position.

* Key Moments: A curated route through the most important decisions, mistakes, turning points and missed opportunities.

These are not two different analyses. They are two navigation modes over the same complete analysis dataset.

That is important. When someone taps Next, they should be able to move through every single ply. When they choose Next Key Moment, they should jump to the next significant event without losing their place in the game.

### 1\. What we should take from Chess.com — and improve

Chess.com makes an important distinction between Game Review and Self Analysis:

* Game Review gives you a guided breakdown, move classifications, key moments, accuracy and coach explanations.

* Self Analysis lets you explore engine lines, alternative moves and positions independently.

* Its navigation supports individual moves as well as jumping between key moves. Chess.com Help Center +2

I'd combine the strengths of both into a more cohesive ChessMind experience.

| Chess.com concept          | ChessMind implementation                     |
| -------------------------- | -------------------------------------------- |
| Game Review                | Complete AI-powered Game Review              |
| Move-by-move navigation    | Every half-move, for both players            |
| Next key move              | Next Important Moment                        |
| Accuracy                   | Accuracy plus meaningful skill metrics       |
| Coach explanation          | Contextual AI chess coach                    |
| Best move and alternatives | Engine-backed candidate moves and variations |
| Retry mistakes             | Interactive decision replay                  |
| Self Analysis              | Explore Position mode                        |
| Game highlights            | Full-game narrative and learning report      |

One improvement I'd make: never let the key-moment feature hide the rest of the game. A player should be able to inspect move 3, move 17, move 42 or any other position, even when the engine considers it unremarkable.

And I would not restrict analysis to the user's moves. We need to analyse both sides. Sometimes the most important lesson comes from understanding why the opponent's seemingly harmless move was actually excellent.

### 2\. The complete game analysis experience

I'd organise the experience into six connected sections.

### Game Review

ILLUSTRATIVE PRODUCT LAYOUT

Your game

Review complete

### 84.6%

Illustrative move accuracy · Not a rating

### 2

Inaccuracies

### 1

Mistake

### 0

Blunders

Game advantage

Illustrative evaluation timeline, not actual game data.

### Move 18 · A critical decision

Mistake

White to move

What happened

You moved your bishop, allowing your opponent to win a central pawn with tempo.

What you missed

A developing move that also defended the pawn and improved your position.

The lesson

Before moving a piece, check whether your opponent has a forcing capture or threat.

‹ Previous move

Next important moment →

Conceptual layout only. Final visuals follow the approved ChessMind design system.

### A. Game Overview

The first screen should answer: How did I play, and what happened in this game?

It should include:

* Result: win, loss or draw.

* Player and opponent ratings, where available.

* Time control and game duration.

* Overall accuracy for both players.

* Move classification distribution.

* Evaluation graph across the game.

* Opening name and opening performance.

* Performance by game phase.

* Number of important moments.

* Biggest turning point.

* A short AI-generated summary of the game.

I want the summary to describe the actual story of the game, not generate generic commentary.

For example:

"You handled the opening comfortably and developed your pieces well. However, in the middlegame you underestimated a central pawn break. Your opponent gradually took control, but you recovered some initiative in the endgame. The decisive factor was your king activity in the final phase."

That narrative should be generated from actual move and position evidence.

### B. Complete Move-by-Move Review

This is the heart of the product.

Every move by White and Black must have its own analysis entry. A complete chess game of 40 moves per player therefore has up to 80 individual move entries.

For every move, ChessMind should be able to show:

* The move played.

* Who played it.

* The position before the move.

* The position after the move.

* The engine's evaluation before and after.

* The move classification.

* The best available alternative, if relevant.

* The opponent's strongest response.

* What the move accomplished or failed to accomplish.

* The strategic or tactical idea behind it.

* Whether the move fits the player's recurring patterns.

* A useful learning takeaway.

Not every move needs a long essay. That's an important distinction.

If the move is perfectly reasonable, the explanation might be two sentences. If it changes the entire game, the analysis should be much more extensive.

The analysis must be available for every move, not only the moves that deserve criticism.

### C. Important Moments

This is where ChessMind should make the experience significantly better.

The system should automatically identify meaningful moments throughout the game:

* Opening mistakes.

* Missed development opportunities.

* Tactical opportunities.

* Hanging pieces.

* Missed captures.

* Missed checkmates.

* Missed defensive resources.

* Incorrect exchanges.

* Poor pawn breaks.

* King safety problems.

* Strategic turning points.

* Endgame mistakes.

* Winning positions that were thrown away.

* Defensive moves that saved a difficult position.

Each important moment should have a clear explanation of why it matters.

I'd also include different levels of importance:

| Importance    | Meaning                                         |
| ------------- | ----------------------------------------------- |
| Critical      | Major swing in the game or decisive opportunity |
| High          | Significant tactical or strategic consequence   |
| Moderate      | Important improvement opportunity               |
| Informational | Useful positional or opening insight            |

The AI should not manufacture drama. A move isn't critical simply because it was classified as an inaccuracy.

### D. Variations and alternative moves

This is where users should be able to understand what would have happened if they had played differently.

For every important mistake or missed opportunity, show:

* The move actually played.

* The engine's best move.

* The opponent's strongest reply.

* The resulting position.

* Why the alternative was better.

* What the user should have noticed.

The user should be able to tap a variation and watch the moves play out on the board.

We should support multiple candidate lines, not just one. For example:

* Best continuation.

* Practical alternative.

* Defensive resource.

* Tactical continuation.

We must distinguish the engine's objectively best move from a human-friendly alternative. Sometimes a move is technically best but very difficult to find or execute at the player's level.

### E. Opening, Middlegame and Endgame analysis

A game should not be treated as one undifferentiated collection of moves.

Each phase needs its own evaluation.

Opening

* Opening identification and ECO code.

* Whether the player followed established opening principles.

* Development speed.

* Centre control.

* King safety.

* Opening mistakes and missed opportunities.

* Familiarity with the position.

* What the player should study next.

Middlegame

* Tactical awareness.

* Piece coordination.

* Pawn structure.

* Weak squares and outposts.

* King safety.

* Exchanges and their consequences.

* Planning and positional understanding.

* Calculation and candidate-move selection.

Endgame

* King activity.

* Pawn structure and passed pawns.

* Piece coordination.

* Opposition and key squares where applicable.

* Conversion technique.

* Defensive technique.

* Theoretical positions and missed winning/drawing resources.

A player should be able to see which phase is costing them the most points over time.

### F. Final Learning Report

This is the part I would make distinctly ChessMind.

At the end of the review, the system should turn the entire game into a practical improvement plan.

Not just "You made two mistakes."

Instead:

* What did you do well?

* What was your biggest weakness in this game?

* What thinking error caused the most damage?

* What pattern should you watch out for?

* What should you practise before your next game?

* What is one thing you should deliberately focus on next time?

For example:

Your strongest area

Piece development

You developed your minor pieces efficiently and secured king safety before launching an attack.

Your biggest improvement area

Opponent threat recognition

On several occasions, you considered your own intended move without first checking your opponent's forcing responses.

Your next-game focus

Use the opponent-first thinking routine

Before committing to a move, ask:

* What changed after my opponent's move?

* What is their strongest threat?

* What happens if I play my intended move?

This report should feed directly into the user's persistent ChessMind coaching profile.

### 3\. The actual review navigation

I want to be particularly deliberate about this because the navigation determines whether the analysis feels like a learning experience or just a report.

There should be a persistent board, move navigation and contextual explanation panel.

### The navigation controls

### Review navigation

Previous

Go back one half-move.

Next

Go forward one half-move.

Previous important

Jump to the previous key moment.

Next important

Jump to the next key moment.

First move

Return to the start.

Final position

Jump to the end of the game.

Additional navigation

* Tap any move in the notation list.

* Swipe through moves.

* Scrub through the evaluation graph.

* Tap any key moment in the game summary.

* Use keyboard navigation where supported.

* Jump between opening, middlegame and endgame.

There should also be a clear indicator showing where the user is:

`Move 18 of 42 · Black's move`

And an optional autoplay mode where the user can watch the game unfold at adjustable speeds.

### A crucial detail: preserve the complete game state

When navigating, the board must represent the exact position at the selected move. This includes:

* Castling rights.

* En passant rights.

* Half-move and full-move counters.

* Captured pieces.

* Promotion.

* Position repetition context.

When a user explores an alternative line, that variation must be separate from the original game. Returning to the original line must restore the correct position and analysis.

### 4\. The AI analysis engine: how we make this genuinely intelligent

This is probably the most important technical decision in the entire feature.

I would not have Gemini or Claude independently look at a chessboard and decide whether a move was good. That would be unreliable.

Chess engines establish the chess truth. AI explains that truth in human language.

Our architecture should have three cooperating layers.

Layer 1 — Chess analysis engine

### Stockfish

Position evaluation, best moves, variations, tactical opportunities and objective move quality.

Layer 2 — Analysis intelligence

### ChessMind Analysis Service

Move classification, turning-point detection, game-phase analysis, strategic patterns and player-specific insight.

Layer 3 — AI Chess Coach

### Gemini → Claude fallback

Explanations, narrative, teaching, personalised recommendations and conversational follow-up.

### Layer 1: Stockfish — the objective evaluator

For every move, Stockfish should analyse the position before and after the move.

It should provide:

* Evaluation score.

* Best continuation.

* Multiple principal variations.

* Tactical opportunities.

* Material changes.

* Mate threats and forced sequences.

* Position assessments at a configurable search depth.

We should use MultiPV where appropriate to examine multiple candidate moves.

We also need to normalise evaluations to a consistent perspective. A positive score should always mean an advantage for White, for example, so the backend can correctly calculate the impact of each move.

### Layer 2: ChessMind analysis intelligence

This layer converts raw engine output into structured game knowledge.

For each move, it should determine:

* Was the move objectively strong?

* Did it materially change the evaluation?

* Was there a missed tactical opportunity?

* Was the move strategically reasonable?

* Was it the best practical choice for the player's level?

* Did it introduce a weakness that became important later?

* Was the opponent's response particularly strong?

* Did the position change from winning to drawn, or drawn to losing?

It also identifies the important moments across the game.

One subtle but important point: the system must distinguish a move that loses material immediately from one that creates a strategic weakness several moves later. Both matter, but they are different types of lessons.

### Layer 3: AI coach

The LLM receives structured evidence, not an invitation to invent its own chess analysis.

For example, it might receive:

* FEN before the move.

* FEN after the move.

* Move played.

* Engine evaluation before and after.

* Best move.

* Top candidate variations.

* Tactical motifs detected.

* Material balance.

* Opening/game-phase context.

* Player's relevant historical weaknesses.

It then generates the explanation.

The explanation must be grounded in the supplied evidence. Where evidence is insufficient, it should say so rather than inventing a tactical reason.

Gemini remains the primary provider, with Claude as fallback, consistent with the wider ChessMind architecture. Other providers can be added through the same provider abstraction.

### Why this separation matters

It allows us to change AI models without changing the underlying chess analysis.

We can also improve the explanations without rerunning every Stockfish evaluation. That reduces cost and makes saved analysis reusable.

### 5\. Move classifications and accuracy

We should provide familiar chess classifications, but make them meaningful and consistent.

| Classification | Meaning                                                          |
| -------------- | ---------------------------------------------------------------- |
| Brilliant      | Exceptional move, often involving a difficult or unexpected idea |
| Great          | Particularly strong move with significant value                  |
| Best           | Engine's preferred move                                          |
| Excellent      | Very strong move                                                 |
| Good           | Sound move with no significant problem                           |
| Book           | Recognised opening theory                                        |
| Inaccuracy     | Small but meaningful loss of advantage                           |
| Mistake        | Significant deterioration                                        |
| Blunder        | Serious error, often changing the outcome                        |
| Missed win     | An opportunity to secure a winning position was missed           |
| Missed draw    | A drawing resource was overlooked                                |

I would also introduce ChessMind's own contextual labels:

* Strong defensive move

* Only move

* Missed tactical opportunity

* Excellent conversion

* Positional concession

* Successful counterattack

* Premature attack

* Poor exchange

* Strong practical decision

These additional labels help us explain the nature of a decision, rather than just its numerical quality.

One caution: we should not hand out Brilliant or Great labels just to make the review entertaining. Classification thresholds must be calibrated and tested.

### Accuracy shouldn't be the whole story

Chess.com itself cautions that accuracy is an engine-based measure, not the same as a player's rating. Chess.com Help Center +1

I'd retain accuracy because users understand it, but add other metrics:

* Tactical awareness.

* Piece safety.

* Opening discipline.

* Positional understanding.

* Calculation quality.

* Defensive awareness.

* Endgame technique.

* Decision consistency.

A player could score 85% accuracy and still have a serious weakness in recognising threats. ChessMind should be able to identify that.

### 6\. The interactive learning features

This is where I want ChessMind to become more than a passive analysis viewer.

### A. Retry the move

When the user makes an important mistake, they should be able to return to the original position and try again.

The system should:

* Restore the exact position before the mistake.

* Ask the player to find a better move.

* Allow them to think and play.

* Evaluate their attempt.

* Explain why it works or doesn't.

* Reveal the strongest continuation.

For example:

"What should you have done here? Your opponent is threatening to win your knight. Can you find a move that deals with the threat while improving your position?"

The player should be allowed to try more than once, with hints available.

### B. Think Like a Chess Player

Instead of simply revealing the best move, we can introduce a guided thinking exercise.

The coach asks:

* What is your opponent threatening?

* Are any of your pieces undefended?

* What are your candidate moves?

* What happens after your opponent's strongest reply?

* Which move improves your position without creating a weakness?

This is especially useful for beginner and intermediate players.

### C. Explore variations

Allow the user to move pieces freely on an analysis board.

They can:

* Test alternative moves.

* Explore engine variations.

* Compare different continuations.

* See evaluation changes.

* Return to the original game.

* Save interesting variations.

The system should clearly distinguish original game moves from user-created analysis variations.

### D. Ask the AI Coach

This is an opportunity to make the analysis conversational.

The player could ask:

* "Why was this move so bad?"

* "Why couldn't I just take that pawn?"

* "Show me the tactical idea."

* "What would a stronger player have considered?"

* "Explain this position as if I'm a 1000-rated player."

* "Can you show me another way to defend this?"

The coach should answer using the current position and engine evidence, not generic chess knowledge alone.

### 7\. Personal Chess Coach integration

This is one of the most important differentiators.

Every completed analysis should contribute useful information to the user's long-term learning profile.

However, we shouldn't just store every mistake as an isolated record. We need to identify recurring patterns.

Imagine a player makes the following mistakes across several games:

* Leaves pieces undefended.

* Fails to notice opponent threats.

* Pushes pawns before completing development.

* Exchanges pieces without considering the resulting endgame.

ChessMind should recognise these as recurring behaviours.

### Personal Chess Development Profile

ILLUSTRATIVE PROFILE

Tactical awareness

68/100

Opening principles

82/100

Piece safety

55/100

Positional understanding

64/100

Endgame technique

48/100

Threat recognition

52/100

Current training priority

Threat recognition and endgame technique.

Scores are illustrative. Actual scores require a calibrated, evidence-based scoring model.

The player should see how their skills evolve over time.

The coach could then say:

"You have improved your piece development over your last 10 games. However, threat recognition remains a recurring challenge. Let's work on identifying forcing moves before committing to your own plans."

That's much more valuable than analysing the same type of mistake over and over without remembering the player's history.

### 8\. How deep should the analysis go?

I propose three analysis levels.

Standard Review

Default

Complete game coverage, accessible explanations.

* Every move evaluated.

* Move classifications.

* Key moments.

* Main engine variations.

* AI explanations.

* Game overview and learning report.

Deep Analysis

For players who want to understand more.

* Greater engine search effort.

* More candidate moves.

* Deeper tactical and positional explanations.

* More detailed opening and endgame analysis.

* Expanded alternative variations.

* Stronger pattern identification.

Advanced Analysis

For experienced players and serious study.

* High-depth engine analysis.

* MultiPV exploration.

* Complex tactical sequences.

* Strategic plans and positional assessments.

* Detailed evaluation of critical positions.

* Advanced variations and endgame considerations.

These levels should change the actual analysis effort, not merely the length of the AI's response.

A sensible implementation is to calculate a complete standard analysis first, then allow deeper analysis to enrich selected positions or the whole game.

We should also cache engine results and AI explanations so opening the same review again doesn't incur unnecessary processing.

### 9\. Technical implementation architecture

Here's how I'd build the analysis pipeline.

```mermaid

flowchart TD
    A[Game Completed] --> B[Persist PGN and Game Metadata]
    B --> C[Validate and Reconstruct Full Game]
    C --> D[Identify Every Position and Move]
    D --> E[Stockfish Analysis Pipeline]
    E --> F[Evaluate Before and After Every Move]
    F --> G[Generate Candidate Lines and Variations]
    G --> H[ChessMind Analysis Intelligence]
    H --> I[Classifications and Key Moments]
    I --> J[Game Phase and Pattern Analysis]
    J --> K[AI Explanation Generation]
    K --> L[Quality and Evidence Validation]
    L --> M[Persist Complete Review]
    M --> N[Interactive Game Review]
    M --> O[Update Personal Chess Profile]
    O --> P[Future Coaching Recommendations]
```

### Suggested backend responsibilities

| Component                 | Responsibility                                  |
| ------------------------- | ----------------------------------------------- |
| Game ingestion            | Validate PGN and reconstruct positions          |
| Chess analysis worker     | Run Stockfish analysis                          |
| Position evaluator        | Calculate evaluations and move impact           |
| Classification service    | Assign move classifications                     |
| Key moment detector       | Identify significant decisions                  |
| Game intelligence service | Opening, middlegame, endgame and game narrative |
| AI explanation service    | Generate contextual teaching explanations       |
| Review storage            | Persist all analysis results                    |
| Player learning service   | Update recurring strengths and weaknesses       |

Given our Firebase and GCP direction, I'd use Cloud Run for backend APIs and analysis workers, Firestore for review records and learning profiles, and Cloud Tasks or Pub/Sub for asynchronous analysis jobs.

Stockfish should run in a controlled backend environment for online full-game analysis. We can later consider local analysis for offline games.

### Data model

I would separate the original game from its analysis.

A simplified structure:

```text
users/{userId}/games/{gameId}
    metadata
    pgn
    result
    timeControl
    whitePlayer
    blackPlayer

users/{userId}/games/{gameId}/analysis/{analysisId}
    status
    analysisLevel
    engineVersion
    summary
    accuracy
    phaseAnalysis
    evaluationTimeline

users/{userId}/games/{gameId}/analysis/{analysisId}/moves/{ply}
    moveNumber
    color
    uci
    san
    fenBefore
    fenAfter
    evaluationBefore
    evaluationAfter
    classification
    bestMove
    principalVariations
    explanation
    keyMoment
    learningTags

users/{userId}/chessProfile
    skillMetrics
    recurringPatterns
    strengths
    weaknesses
    trainingPriorities
    progressHistory
```

This is a conceptual schema, not a final Firestore design. We'll need to consider document limits, pagination, subcollection queries, access patterns and retention before implementation.

One important requirement: store the original PGN and analysis engine version. If our classification logic or engine changes later, we should know which analysis produced each result.

### 10\. Things I absolutely don't want us to get wrong

There are several failure modes that would undermine the entire feature.

* Only analysing mistakes: Every move needs an analysis record, including excellent moves and routine moves.

* LLM-generated chess facts: AI must not invent variations, tactics or best moves.

* Generic explanations: "You should develop your pieces" isn't sufficient when the actual problem was a specific tactical threat.

* Too many key moments: The system should prioritise genuinely meaningful decisions rather than highlighting every small evaluation fluctuation.

* Confusing engine precision with human understanding: Explain why the move matters at the user's playing level.

* Inconsistent analysis: Use controlled engine settings, documented versions and stable evaluation conventions.

* Expensive repeated computation: Cache analysis and use deeper searches selectively.

* No connection to future games: The analysis must update the player's learning profile.

* Overwhelming beginners: Present the essential lesson first, with deeper technical details available on demand.

* Ignoring the opponent: Analyse both players, including their strong moves and missed opportunities.

A further consideration: engine evaluations can fluctuate significantly with search depth, especially in complicated positions. We should avoid making confident claims based on shallow evaluations or tiny numerical changes.

### 11\. Recommended implementation phases

I would build this in stages, but the first release must already be a complete game review—not a limited analysis that we later promise to improve.

| Phase | Deliverable                                                      |
| ----- | ---------------------------------------------------------------- |
| 1     | PGN reconstruction, full-game move indexing and position history |
| 2     | Stockfish evaluation pipeline for every move                     |
| 3     | Classifications, evaluation graph and key moment detection       |
| 4     | Interactive board and full move-by-move navigation               |
| 5     | AI explanations and complete game narrative                      |
| 6     | Variations, retry mistakes and interactive exploration           |
| 7     | Opening, middlegame and endgame reports                          |
| 8     | Personal Chess Coach integration                                 |
| 9     | Deep and Advanced analysis modes                                 |
| 10    | Quality assurance, performance, caching and cost optimisation    |

For quality assurance, we need test games covering checkmates, draws, tactical swings, missed wins, quiet positional games, opening novelties, endgames and games where both players play accurately.

We should also test the same PGN repeatedly to verify that engine classifications and persisted results remain consistent under the same configuration.

### 12\. The final product experience

Here's how I envision a player using ChessMind:

* Finish a game

    A game ends against an AI opponent or another player. ChessMind saves the complete game.

* Open Game Review

    The player gets the overview, evaluation graph, performance summary and a short explanation of how the game unfolded.

* Explore the entire game

    They can move through every move, inspect both players' decisions, and read the relevant explanation.

* Jump to important moments

    They can skip between critical mistakes, tactical opportunities, strong moves and turning points.

* Explore alternatives

    They can replay mistakes, investigate engine variations and ask the coach questions.

* Receive a learning report

    ChessMind identifies the most valuable lessons and recommends what to work on.

* Carry lessons into the next game

    The Personal Chess Coach tracks those patterns and helps the player apply what they learned.

### My final product recommendation

I would make Game Analysis one of the three central experiences in ChessMind:

* Play: Experience chess against AI opponents and real people.

* Understand: Analyse the complete game and understand the decisions.

* Improve: Build long-term chess ability through personalised coaching.

That's a very strong product loop.

One additional feature I'd reserve for later is a Game-to-Training conversion: ChessMind automatically turns mistakes and recurring weaknesses into personalised practice scenarios. Instead of sending someone to a generic puzzle collection, it creates practice from positions and patterns they actually struggled with.

That could become a genuinely powerful differentiator.

I would now treat this as the product specification for ChessMind Game Analysis and use it to guide the architecture and implementation. The approved UI artifact should remain the visual source of truth; this plan defines the functionality that the screens need to support.

For reference, the official Chess.com documentation is useful for validating the navigation and analysis concepts:

* [How Game Review works](https://support.chess.com/en/articles/8584089-how-does-game-review-work?utm_source=chatgpt.com)

* [Game Review on mobile](https://support.chess.com/en/articles/10328363-how-do-i-use-game-review-on-the-app?utm_source=chatgpt.com)

* [Game Analysis and engine settings](https://support.chess.com/en/articles/8583757-how-do-i-use-game-analysis?ref_id=9730606&utm_source=chatgpt.com)

* [Analysis board and variations](https://support.chess.com/en/articles/8583825-how-do-i-use-the-analysis-board?ref_id=20034698&utm_source=chatgpt.com)

My view: we should aim for Chess.com-level review usability, but make the lasting value of every review the player's improvement—not the accuracy number they receive.
