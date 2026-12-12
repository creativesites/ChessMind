# ChessMind prototype v3 — all screens

Extends the approved v2 "Night Match" direction to the complete app. The visual language is unchanged; v3 adds the remaining screens, a 2D board option, and the UX changes required by the engineering brief.

Live artifact: https://claude.ai/artifact/Kxp5mUyaTMfcmMZkmy1cBB

Open `index.html` in a browser (needs network for three.js r147 from jsDelivr and Google Fonts). The left rail jumps between screens and toggles prototype states.

## Screens

| Area | Screens |
|---|---|
| Onboarding | Welcome · experience and rating estimate · coach voice demo (Subtle / Guided / Direct on a live held move) · board choice (3D / 2D) · account (Google or email, sign-in, password reset, inline validation) · first opponent with verification notice |
| Home | Next challenge stage, resume match, coach focus, last match |
| Play | AI opponents gallery · Online tab (rated / casual, time controls, matchmaking search, incoming challenge, challenge a friend, offline state) |
| Pre-game | Coached vs Rated, coach level (disabled when rated), clock, side, board |
| Match | 3D or 2D board, switchable mid-game · held move with Reconsider / Show me / Play anyway · hints, takebacks (coached only) · clocks · online opponent with disconnect / reconnect state · flip, offer draw, resign |
| Game over | Result, rating change (rated only), opponent remark, one coach takeaway, review / rematch / new opponent |
| Review | Analysis progress state, advantage ribbon, three moments, played vs better, concept sheet (fork) |
| Coach | Weekly focus, 8-skill map, insights, rating trend, new-player empty state |
| Skill detail | Score, 12-game trend, pattern, moments from your games |
| Think it through | Scan → Candidates → Check → Commit on a position from your games |
| Progress | AI and online ratings kept separate, score by opponent style, blunder rate, phase breakdown |
| Games | Win ring, filters (result, AI / online, rated), game rows, empty state |
| Settings | Profile, board view and colours, coaching defaults, offline pack, notifications, export, delete account, rating calibration explainer |

## Product decisions reflected

- An account is required before the core app (no anonymous default).
- People vs AI: separate ratings everywhere; no coaching, hints or takebacks in rated or online games — the coach returns in the review.
- Online is core: Play tab is "AI opponents | Online".
- Offline is optional: AI games, replays and saved coaching keep working; online features dim.
- Calibrated opponent ratings only change after re-testing; adaptive behaviour never inflates the advertised number.

## Notes

- Chess logic is a demo-grade move generator and shallow search, enough to drive the held-move and Think-it-through flows. It is not the production engine.
- 2D pieces are the cburnett set (GPLv2+, Colin M.L. Burnett), embedded in `pieces.js`.
- The review replays a fixed sample game regardless of the game just played.
