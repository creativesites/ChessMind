# M1 build — rendered screens

Rendered from the real Compose code (not the prototype) by `app/src/test/.../ScreenRenderTest.kt`, using Robolectric's
native graphics. Regenerate with:

```
cd android && ./gradlew :app:testDebugUnitTest --tests '*ScreenRenderTest*'   # PNGs in app/build/screens/
```

- `sheet_onboarding.jpg` — O1 welcome, O2 experience, O3 coach voice (Direct), O4 board, O5 account, O6 first opponent
- `sheet_main.jpg` — Home (unverified email), Play gallery, Coach and Games empty states, Settings
- `sheet_match.jpg` — chess core: versus intro, match (2D board), hint nudge and reveal, game over, pre-game sheet, Games tab, replay.
