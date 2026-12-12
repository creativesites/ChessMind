# ChessMind backend

`api/` is the `chessmind-api` Cloud Run service (Kotlin + Ktor; docs/ARCHITECTURE.md §6). M1 skeleton:

| Endpoint | Auth | Purpose |
|---|---|---|
| `GET /healthz` | none | Liveness/readiness |
| `GET /v1/me` | Firebase ID token + App Check | The verified caller (uid, email verified, sign-in provider) |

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
`FIREBASE_PROJECT_NUMBER`, `APP_CHECK_MODE` (`enforce` default, or `monitor`). None of these are secrets. AI provider
keys will come from Secret Manager (M7), never from env vars or the image.
