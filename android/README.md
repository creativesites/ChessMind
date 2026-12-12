# ChessMind Android

Jetpack Compose app, multi-module (docs/ARCHITECTURE.md §3).

```
app/                    AppRoot state machine (signed out → onboarding → main), dock + navigation
build-logic/            Convention plugins (SDK levels, Kotlin, Compose, Hilt, feature modules)
core/model              Plain Kotlin models (opponents, preferences, rating seed)
core/common             AppResult/AppError, dispatchers, input validation
core/designsystem       Night Match tokens, fonts, art, components (GoldButton, GlassCard, Segmented, Dock, CoachOrb…)
core/board              Board2D (static; interaction in M3) + screen-reader description
core/datastore          UserPreferencesRepository (DataStore)
core/auth               AuthRepository: Firebase, or a local test stand-in on debug builds without Firebase config
core/testing            Fakes for unit tests
feature/*               onboarding, auth, home, play, coach, history, settings
../shared/chess         Rules library (included build), shared with the backend
```

## Build

Requirements: JDK 21, Android SDK platform 37.2 (`sdkmanager "platforms;android-37.2"`).

```
./gradlew assembleDebug            # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest :core:model:test
```

## Firebase

`app/google-services.json` is **not committed** (it is per environment). Download it from the Firebase console
(Project settings → Your apps → Android `app.chessmind`) and place it in `app/`. The Google Services plugin is applied
only when the file exists.

- **With the file:** real Firebase Auth. Enable the Email/Password and Google providers, turn on email enumeration
  protection, and add the debug and release SHA-1/SHA-256 fingerprints so Google sign-in works.
- **Without it, debug build:** accounts are stored only on the device (`LocalDebugAuthRepository`, PBKDF2-hashed).
  The account screen shows "Test build: accounts stay on this device". Google sign-in reports that the build isn't
  connected.
- **Without it, release build:** account actions report that the build isn't connected; nothing is stored.

No API keys or service credentials ever go into this project (docs/SECURITY_AND_PRIVACY.md §4).
