# ChessMind backend

`api/` is the `chessmind-api` Cloud Run service (Kotlin + Ktor; docs/ARCHITECTURE.md §6). M1 skeleton:

| Endpoint | Auth | Purpose |
|---|---|---|
| `GET /healthz` | none | Liveness/readiness |
| `GET /v1/me` | Firebase ID token + App Check | The verified caller (uid, email verified, sign-in provider) |
| `POST /v1/coach/explain` | Firebase ID token + App Check | Words one moment of a game from the facts the app sends |
| `POST /v1/coach/reflect` | Firebase ID token + App Check | A short reflection after a game |

Cross-cutting pieces every later endpoint uses:

- **Firebase ID-token verification** against Google's public keys (issuer, audience = project ID, expiry, signature). No
  service-account key is needed or used.
- **App Check** (`X-Firebase-AppCheck`) on everything under `/v1`. `APP_CHECK_MODE=monitor` logs instead of rejecting,
  for rollout.
- **Idempotency** — `POST/PUT/PATCH/DELETE` require an `Idempotency-Key`; the first 2xx response is replayed for
  retries (per user + method + path + key, 24 h). In-memory now, Firestore-backed from M3.
- **One error shape** — `{"error":{"code","message","requestId"}}`.
- **Structured JSON logs** for Cloud Logging, with a request ID (from `X-Cloud-Trace-Context` or generated, echoed as
  `X-Request-Id`). Method, path and status only — never headers, tokens or bodies.

## Run

```
./gradlew :api:test
FIREBASE_PROJECT_ID=my-project FIREBASE_PROJECT_NUMBER=123456789 ./gradlew :api:run
```

Container (from the repository root): `docker build -f backend/Dockerfile -t chessmind-api .`

Configuration is by environment variable on the Cloud Run service: `PORT`, `FIREBASE_PROJECT_ID`,
`FIREBASE_PROJECT_NUMBER`, `APP_CHECK_MODE` (`enforce` default, or `monitor`). None of these are secrets.

## The coach's AI gateway

Off until `AI_PROJECT` is set; the coach endpoints then answer 503 and the app uses its own explanations. Prompts are in
`ai/prompts/{task}/{version}.md`. A changed prompt needs a new version, because answers are cached per version.

| Variable | Meaning |
|---|---|
| `AI_PROJECT` | Google Cloud project with the Vertex AI API enabled |
| `AI_LOCATION` | Vertex location (default `global`) |
| `AI_EXPLAIN_MODELS` | Gemini model IDs for in-game explanations, in order of preference, comma separated. Use fast ones: the whole request has 12 seconds |
| `AI_REFLECT_MODELS` | The same for the reflection after a game (45 seconds) |
| `AI_DAILY_PER_USER` | Paid requests per player per day (default 40) |
| `AI_DAILY_TOTAL` | Paid requests per day for the whole service (default 2000) |

The quickest way, from your computer: `PROJECT=your-gcp-project backend/deploy.sh`. It enables the APIs, builds the
container in Cloud Build, deploys one instance and prints what to do in the app. The steps it covers, by hand:


1. Give the Cloud Run service account the role `roles/aiplatform.user`. There is no API key.
2. Deploy with **at most one instance**. The cache, the daily limits and the idempotency store are in memory, so each
   instance would count its own.
3. Register the app for App Check with Play Integrity in the Firebase console. Start with `APP_CHECK_MODE=monitor`.
4. Build the app with `google-services.json` and `-Pchessmind.aiGatewayUrl=https://<service address>`.
