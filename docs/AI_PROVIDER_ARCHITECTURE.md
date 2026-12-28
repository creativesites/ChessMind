# ChessMind — AI Provider Architecture

Status: **Phase 1 planning draft, for review.**

## 1. What the language models are for (and not for)

| LLMs do | LLMs never do |
|---|---|
| Turn structured engine facts into a short, level-appropriate explanation ("Explain more", review moments, weekly summary, insight wording) | Choose moves, evaluate positions, count attackers or decide whether a move is a blunder |
| Adapt tone to Subtle / Guided / Direct | Run during rated or online games for the player in that game |
| Rephrase opponent "noticed" notes from structured observations | See the player's name, email, uid or free-text personal data |

Every explanation request carries a **facts payload** produced by `core:chess` and the engine (attackers, defenders, material swing, best line, motif tags). The prompt tells the model to use only those facts. A validator rejects outputs that mention squares or pieces absent from the facts and then falls back to the template.

**Everything works without an LLM.** Templated explanations (`core:coach`) are the baseline, used offline, when the player opts out, and when all providers fail.

## 2. Components

```
            ┌───────────── chessmind-api / ai module ──────────────┐
request ──▶ │ AiService (task API: explainMoment, weeklySummary …)  │
            │   ├─ PromptRegistry  (versioned templates per task)   │
            │   ├─ Redactor        (strips anything not allowlisted)│
            │   ├─ Budget/Quota    (per user, per task, global)     │
            │   ├─ ResponseCache   (Firestore, key = facts hash)    │
            │   ├─ ProviderRouter  (policy per task)                │
            │   │    └─ FallbackManager (eligibility, attempts)     │
            │   │         ├─ GeminiAdapter   (Vertex AI, IAM)       │
            │   │         ├─ ClaudeAdapter   (Vertex AI, IAM)       │
            │   │         ├─ OpenAiAdapter   (API key, Secret Mgr)  │
            │   │         ├─ GrokAdapter     (API key, Secret Mgr)  │
            │   │         └─ DeepSeekAdapter (API key, Secret Mgr)  │
            │   ├─ OutputValidator (schema + fact check)            │
            │   └─ UsageRecorder   (metadata only)                  │
            └───────────────────────────────────────────────────────┘
```

The Android app calls task endpoints such as `POST /v1/coach/moments/{id}:explain`. It never names a provider or model, and never holds a provider key.

## 3. Adapter interface

```kotlin
interface AiProviderAdapter {
    val id: ProviderId                       // GEMINI, CLAUDE, OPENAI, GROK, DEEPSEEK
    suspend fun generate(req: AiRequest, deadline: Instant): AiResult
}

data class AiRequest(
    val task: AiTask,                        // EXPLAIN_MOMENT, EXPLAIN_MORE, WEEKLY_SUMMARY, OPPONENT_NOTE
    val system: String, val user: String,    // rendered from PromptRegistry
    val responseSchema: JsonSchema?,         // structured output where supported
    val maxOutputTokens: Int, val temperature: Double,
    val requestId: String,                   // idempotency / tracing; never user identity
)

sealed interface AiResult {
    data class Success(val text: String, val usage: Usage, val model: String) : AiResult
    data class Failure(val kind: FailureKind, val retryAfter: Duration?, val sentToProvider: Boolean) : AiResult
}

enum class FailureKind {
    UNAVAILABLE, SERVER_ERROR, RATE_LIMITED, CONNECTION, TIMEOUT,      // potentially eligible
    INVALID_REQUEST, AUTH, PERMISSION, CONTENT_BLOCKED, QUOTA_EXHAUSTED_BILLING, UNKNOWN // never fall back (see §4)
}
```

Each adapter maps provider-specific status codes and errors to `FailureKind`. Model IDs are configuration (`config/app` + env), never code constants, so models can be swapped without a release.

## 4. Routing and fallback policy

Default policy per task: `primary = GEMINI`, `fallbacks = [CLAUDE]`. OpenAI, Grok and DeepSeek are implemented but **disabled** until approved (Q-P6). The policy can be overridden per task in `config/app` without redeploying.

**Within one provider (retries):**
- `RATE_LIMITED`: honour `retryAfter` if it fits the deadline, at most 2 retries with jittered backoff.
- `SERVER_ERROR` / `UNAVAILABLE` / `CONNECTION`: at most 1 retry.

**Moving to the next provider (fallback) only when all of these hold:**
1. The failure kind is `UNAVAILABLE`, `SERVER_ERROR` (5xx), `CONNECTION`, or `RATE_LIMITED` after retries are exhausted.
2. The provider's circuit breaker, or the per-request outcome, indicates a provider-side problem.
3. Enough time remains before the request deadline.
4. The fallback provider is enabled for this task, and the user's data-sharing consent covers it.

**Never fall back on:**
- `INVALID_REQUEST` and `CONTENT_BLOCKED`. These are our bugs or content issues. Fix them, alert, and serve the template.
- `AUTH` and `PERMISSION`. These are configuration problems: alert and serve the template.
- `QUOTA_EXHAUSTED_BILLING`. Alert and serve the template.

**Avoiding duplicate billing:**
- `TIMEOUT` with `sentToProvider = true` is ambiguous, because the provider may still finish and bill. For user-facing tasks the deadline is short (for example 8 s). After an ambiguous timeout we serve the template instead of a second paid call, unless the task is marked `fallbackOnAmbiguousTimeout` (off by default).
- At most one in-flight paid call per `requestId`. Hedged (parallel) requests are not used.
- The response cache is checked before any call. Identical facts, level and prompt version return the cached text.
- Client retries reuse the same `Idempotency-Key`, so a refresh never triggers a second generation.

**Circuit breaker per provider:** if more than 50% of the last 20 calls failed with eligible errors, the provider is "open" for 30 s and the router starts with the fallback. One probe request then tests recovery.

## 5. Prompt management

- Templates live in the repo (`backend/ai/prompts/{task}/{version}.md`), are reviewed like code, and are referenced by `promptVersion`.
- Inputs: the facts payload (JSON), the coach level, the player's rating band (for example "1000–1200", never the exact rating) and the locale.
- Outputs use a JSON schema (`{ short: string ≤ 220 chars, long?: string ≤ 600 }`) where the provider supports structured output; otherwise the text is parsed and validated.
- A golden test set runs on every prompt change and every model change: 50 moments with expected facts. It checks that the output mentions only allowed squares and pieces and stays within length and tone rules.

## 6. Data minimisation (what leaves our systems)

| Allowed | Not allowed |
|---|---|
| FEN, move list (SAN) near the moment, engine facts, motif tags, coach level, rating band, locale | Name, handle, email, uid, device IDs, IP-derived location, free text typed by the user, opponent memory about a named player, other players' identities |

- The `Redactor` builds the payload from an **allowlist**, so fields can't leak by accident.
- Provider-side data controls: where the provider offers zero-retention or no-training options, they are enabled and the settings are recorded in the provider registry.

## 7. Secrets

- Gemini and Claude are reached through Vertex AI using the `api-sa` identity, so no key exists.
- OpenAI, xAI and DeepSeek keys live in Secret Manager as one secret per provider per environment. They are loaded at startup into memory, never logged and never returned. Rotation is manual quarterly or on suspicion; a new version is created, then the old one is disabled.
- If Claude must use the direct Anthropic API (Q-G3), its key follows the same rules.

## 8. Quotas, cost and observability

| Control | Value |
|---|---|
| Per-user daily quota per task | For example 30 "Explain more" a day for the free tier, via the entitlement service |
| Global daily budget | Alert at 50/80/100% of budget. At 100%, LLM tasks degrade to templates automatically. |

- Metrics per provider and task: latency, success rate, failure kinds, fallbacks taken, tokens and estimated cost.
- Logs record metadata only. Prompt and output text are not logged in production. A sampled debug mode exists in dev/staging with synthetic accounts only.

## 9. Consent and UX

- Onboarding and Settings state that richer explanations use cloud AI providers, and list what is sent (Q-P7).
- If cloud explanations are off, "Explain more" shows the longer template text.
- If all providers fail, the player sees the template with no error dialog. Error screen E2 is used only when no explanation can be shown at all.

## 9a. What is built

`POST /v1/coach/explain` and `POST /v1/coach/reflect` (`backend/api/.../ai`), and `GatewayAiCoach` in the app. Neither
is deployed.

| Built | Not built yet |
|---|---|
| Gemini on Vertex AI with the service's own identity | Other providers |
| Several models per task, tried one after another under §4's rules; no hedging, no call after an ambiguous timeout | Retries within one model, circuit breaker |
| Cache by facts, per-player and total daily limits | Shared across instances: both are in memory, so run one instance until they move to Firestore |
| `AnswerValidator` on the server and again on the phone (one class, in `shared/chess`) | JSON-schema output, the golden prompt set |
| Allowlisted request fields with size limits; metadata-only logs | Budget alerts |

## 10. Interim: direct test key (debug builds only)

Until the AI gateway is deployed, the project owner chose to let **debug builds** call Gemini directly with a test key,
an explicit, temporary exception to §7 for testing on their own device.

- The key lives in the git-ignored `android/local.properties` as `chessmind.geminiKey=…` (or `-Pchessmind.geminiKey`).
  It is compiled into **debug** builds only (`core:ai` `BuildConfig.GEMINI_TEST_KEY`); release builds get an empty
  value and have no AI until the gateway exists. It is sent only in the `x-goog-api-key` header to
  `generativelanguage.googleapis.com`, never in a URL, log or error message.
- Anyone with a debug APK can extract the key. Use a key restricted to the Gemini API with a low quota, and rotate it
  once the gateway is live.
- Routing (`GeminiAiCoach`): in-game "Explain more" uses **Gemini 4 Hydrogen** (thinking level low), with **Gemini 3.5
  Flash-Lite** started alongside after 2.5 s (a hedged request; first valid answer wins). The post-game "Coach's take"
  uses **Gemini 4 Neon** (thinking level medium), then Hydrogen, then Flash-Lite.
- Grounding: requests carry a FEN, the side, the coaching level, plain facts from Stockfish and the board, and the
  list of moves the answer may mention. `AnswerValidator` rejects any answer that names another move, strips markdown
  and caps the length; a rejected answer counts as a failure and the next model is asked.
- Measured from the development container (Dec 2026): Flash-Lite ≈0.7 s; Hydrogen 8–70 s (varies with demand, and it
  sometimes answers 503); Neon returned 429 (no quota on the test key's plan).
