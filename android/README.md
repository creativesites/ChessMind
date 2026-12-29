# ChessMind Android

Jetpack Compose app, multi-module (docs/ARCHITECTURE.md §3).

```
app/                    AppRoot state machine (signed out → onboarding → main), dock + navigation
build-logic/            Convention plugins (SDK levels, Kotlin, Compose, Hilt, feature modules)
core/model              Plain Kotlin models (opponents, preferences, rating seed)
core/common             AppResult/AppError, dispatchers, input validation
core/designsystem       Night Match tokens, fonts, art, components (GoldButton, GlassCard, Segmented, Dock, CoachOrb…)
core/board              Board2D: tap/drag moves, legal-move dots, promotion, check, animation, per-square TalkBack
core/engine             EngineGateway → Stockfish in its own process over UCI (UciEngine, NNUE install)
core/data               GameRepository: games on this device (JSON files), resumable
core/datastore          UserPreferencesRepository (DataStore)
core/auth               AuthRepository: Firebase, or a local test stand-in on debug builds without Firebase config
core/testing            Fakes for unit tests
feature/*               onboarding, auth, home, play (gallery + pre-game), match, coach, history (games + replay), settings
feature/world           The island: the playable 3D world, first screen of the app (see below)
../shared/chess         Rules library (included build), shared with the backend
```

## Build

Requirements: JDK 21, Android SDK platform 37.2 (`sdkmanager "platforms;android-37.2"`), and an NDK
(`sdkmanager "ndk;30.0.16248370"`, r27c or newer) for Stockfish.

```
./gradlew assembleDebug            # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest :core:model:test
```

### Stockfish

The engine is built from source, not committed. On the first build, `:core:engine:buildStockfish` runs
`core/engine/stockfish/build-stockfish.sh`. The script clones Stockfish `sf_19` (pinned to its commit) and fetches the
NNUE net, checking its SHA-256. It cross-compiles `libstockfish.so` for arm64-v8a, armeabi-v7a and x86_64 into
`core/engine/src/main/jniLibs/`. The net goes to `core/engine/src/main/assets/nnue/`. Later builds reuse the outputs.

- It needs bash, git, curl and make (Linux, macOS or WSL). On Windows outside WSL, run the script once from WSL or
  Git Bash, or build with `-PskipStockfish`. The app then runs, and a match says the engine is unavailable.
- The binary runs as a separate process from `nativeLibraryDir` (`packaging.jniLibs.useLegacyPackaging = true`).
- To test the UCI wrapper against a real engine, build Stockfish for your machine and set `STOCKFISH_BINARY` and
  `STOCKFISH_NNUE` before `./gradlew :core:engine:testDebugUnitTest`. CI does this.
- The net is about 98 MB, so the debug APK is about 119 MB. Before release it moves to a Play Asset Delivery pack
  (CHESS_ENGINE_ARCHITECTURE.md §3).

### The island

`feature/world` shows the page in [`../world`](../world/README.md) in a WebView. The page is packaged as assets and has
no network access: `WorldHost` answers every request itself, and only the packaged page gets the message port to
`WorldApi`, which serves Stockfish, the bots, saved games, reviews, settings and the AI coach.

The island stays loaded, asleep, behind the classic screens, and the dock's first tab leads back to it. The classic
screens are the whole app when the phone's WebView is older than 92, when the page keeps crashing, or when the player
picks them after a slow start.

### 3D board

`core:board3d` draws the board with Filament (AD-8). The pieces and board are generated in Kotlin from the prototype's
profiles, as glTF; the lighting file and two small materials are committed assets, rebuilt as described in
`core/board3d/materials/README.md`. The 3D board falls back to the 2D board when Filament can't load. It also falls
back when a renderer started in an earlier run never showed a frame, which suggests a native crash. A reinstall tries
3D again.

To look at the set off-device, run `CHESSMIND_GLB_OUT=<dir> ./gradlew :core:board3d:testDebugUnitTest` (one file per
piece, plus the board and the starting position). `CHESSMIND_STAGE_OUT=<dir>` writes real board frames with their
camera, for Filament's `gltf_viewer`.

## Firebase

`app/google-services.json` is **not committed** (it is per environment). Download it from the Firebase console
(Project settings → Your apps → Android `app.chessmind`) and place it in `app/`. The Google Services plugin is applied
only when the file exists.

- **With the file:** real Firebase Auth. Enable the Email/Password and Google providers, turn on email enumeration
  protection, and add the debug and release SHA-1/SHA-256 fingerprints so Google sign-in works.
- **Without it, debug build:** sign-in is skipped. A local "Test player" is signed in automatically and onboarding
  goes straight past the account step (`SKIP_SIGN_IN`, debug builds only). Build with `-Pchessmind.skipSignIn=false`
  to test the account screens instead; accounts are then stored only on the device (`LocalDebugAuthRepository`,
  PBKDF2-hashed) and the screen shows "Test build: accounts stay on this device". Google sign-in reports that the build
  isn't connected.
- **Without it, release build:** account actions report that the build isn't connected; nothing is stored.

**AI coach in test builds:** put a Gemini key in `local.properties` as `chessmind.geminiKey=…` (git-ignored). Debug
builds then show "Explain more" in coach panels and a "Coach's take" after the game. Release builds never carry a key
(docs/AI_PROVIDER_ARCHITECTURE.md §10). To try the real API from a JVM test: `GEMINI_LIVE_KEY=… ./gradlew
:core:ai:testDebugUnitTest --tests '*GeminiLiveTest*'`.

No API keys or service credentials ever go into this project (docs/SECURITY_AND_PRIVACY.md §4).
