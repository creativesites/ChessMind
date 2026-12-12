# ChessMind — Security & Privacy

Status: **Phase 1 planning draft, for review.** This is an engineering plan, not legal advice. The privacy policy, terms and data-processing agreements need counsel.

## 1. Non-negotiables (from the brief)

1. No privileged service-account credentials and no unrestricted AI provider secrets in the Android app.
2. Platform-owned API keys never appear in Android source, APKs, client configuration, public repositories, logs or analytics events.
3. Provider credentials live in GCP Secret Manager. Better still, they don't exist: Gemini and Claude are reached via Vertex AI with IAM.
4. Security-sensitive operations are never decided by client checks.
5. Only the chess position, relevant game context and needed learning information are sent to AI providers.
6. Credentials and sensitive user content are never logged unnecessarily.

## 2. Threat model (summary)

| Threat | Example | Mitigation |
|---|---|---|
| Key extraction from APK | Decompile to find an AI key and run up our bill | No keys in the app (AD-7). The app talks only to our API. App Check. Per-user quotas and a global budget cap. |
| Forged results / ratings | Modified client posts "I won" | Results are computed server-side only. Rated AI and online moves are validated server-side. Offline games are unrated (Q-P4). Rules forbid client writes. |
| Scripted API abuse | Bots hammering matchmaking or AI endpoints | App Check (Play Integrity), ID-token auth, per-uid rate limits, Cloud Armor in front of Cloud Run if needed |
| Account takeover | Credential stuffing | Firebase Auth protections. Email enumeration protection enabled. Recent-login checks for deletion and email change. Optional email verification gate for online play (Q-P1). |
| Data exposure via rules | A user reads someone else's games or settings | Default-deny rules, owner/participant checks, emulator tests in CI |
| Cheating in online games | Engine assistance in another app | Out-of-band detection later (MULTIPLAYER §8). Coaching lock during live games. |
| Prompt injection | Display name or free text steering the LLM | No user free text goes into prompts. Facts are structured JSON. Outputs are validated. |
| PII leaking to AI providers | Email in a prompt | Allowlist redactor (AI_PROVIDER §6). Golden tests check payloads. |
| Supply chain | A malicious dependency | Gradle dependency verification, Renovate with review, minimal dependencies, pinned container base images, SBOM in CI |
| Insider / ops | Broad prod access | No standing prod data access. Audited break-glass. Least-privilege service accounts. |
| Log leakage | Tokens or emails in logs | Structured logging with a deny-list filter (Authorization, tokens, emails). Request bodies are never logged. Tests on the log formatter. |

## 3. Authentication & session

- **Firebase Auth providers:**
  - Email/password, with a minimum of 8 characters. Breached-password checks are recommended via Identity Platform if it is enabled.
  - Google, via Android Credential Manager.
- **Auth gate:** the main navigation graph is unreachable without a signed-in user. Every backend endpoint verifies the ID token, so the gate does not depend on the client.
- **Email verification:** a link is sent on sign-up (the prototype's O6 pill). It is enforced server-side for online play if Q-P1 is accepted.
- **Password reset:** Firebase reset email. The UI never reveals whether an email exists ("If an account exists, we've sent a link").
- **Sign-out** revokes local state: Room user data is cleared and the FCM token is deleted from the server.
- **Token revocation** is checked on sensitive routes (deletion, export, email change).

## 4. Account deletion (Google Play requirement)

- **In-app path:** Settings → Delete account. It requires re-authentication (screen A2), shows a confirmation sheet (S2), then calls `DELETE /v1/account`.
- **Web path:** Google Play requires a deletion request page reachable outside the app. A simple Cloud Run page with Firebase Auth sign-in serves this.
- **Server orchestration** (FIREBASE_GCP §5):
  - Hard-delete personal data.
  - Anonymise human-vs-human game records.
  - Delete opponent memory about the user.
  - Delete Auth last.
  - Complete within 30 days, with a confirmation email.
- **Export before deletion:** a PGN of all games plus a JSON of profile and settings (S0 "Export my games").

## 5. Data inventory and minimisation

| Data | Purpose | Shared with |
|---|---|---|
| Email | Sign-in, account notices | Firebase Auth only |
| Display name, handle | Shown to opponents in online play | Other players (handle) |
| Games, moves, clocks | Play, review, rating | Opponent (their own game) |
| Skills, insights, opponent memory | Coaching | Nobody |
| FEN + engine facts + coach level + rating band | AI explanations | Enabled AI providers, under the consent setting |
| Device FCM token | Notifications | Google FCM |
| Crash and performance data | Stability | Firebase Crashlytics / Performance |

Analytics events contain no free text, emails, handles or FENs. Event parameters are allowlisted in `core:analytics`.

## 6. Secrets management

| Secret | Where | Access |
|---|---|---|
| OpenAI / xAI / DeepSeek / (Anthropic fallback) keys | Secret Manager | `api-sa` only, per-secret IAM |
| Invite-link signing key | Secret Manager | `api-sa` |
| Firebase Admin | No key file: Cloud Run uses the attached service account | n/a |
| `google-services.json` | Repo, per flavour | Not secret (identifies the project). Protection comes from rules, App Check and API key restrictions. |
| Android Firebase API key | In `google-services.json` | Restricted in GCP to the app's package and SHA-1 and to the needed Firebase APIs |
| Release signing key | Play App Signing + an upload key in CI secrets | Release pipeline only |

The repository has secret scanning enabled (GitHub secret scanning + gitleaks in CI). `.env` files and `*.json` credentials are git-ignored.

## 7. Transport and storage

- TLS everywhere, with Android Network Security Config disallowing cleartext. Certificate pinning is not used: it is fragile with Google front ends, and App Check covers the main risk.
- Data at rest uses Google-managed encryption for Firestore, RTDB and Storage. The local Room database holds only the user's own games and cached data, which is not sensitive enough to need SQLCipher; this is a decision to confirm.
- Backups: Firestore scheduled exports to a locked bucket, with a 30-day retention matching the deletion promise.

## 8. Children and age

- Chess attracts under-13 users. The data-collection, COPPA and GDPR-K posture is a **product/legal decision** (Q-S1).
- **Recommendation:** collect an age gate at sign-up. Under-13 users are blocked or restricted (no online play, no cloud AI) per the decision. Don't build features that depend on knowing a child's identity.

## 9. Compliance checklist (to complete before production)

- [ ] Privacy policy and terms published, and linked in onboarding (O5 footnote) and Settings
- [ ] Google Play Data safety form matches §5
- [ ] DPAs / terms reviewed for each enabled AI provider, plus zero-retention settings where offered
- [ ] Third-party licence notices: Stockfish GPL source offer, piece set attribution (CHESS_ENGINE §8)
- [ ] Account deletion in-app and web
- [ ] Region and data residency decision (Q-G1)
- [ ] Age policy (Q-S1)
- [ ] Penetration test of API and rules before public launch

## 10. Open questions

| ID | Question |
|---|---|
| Q-S1 | Minimum age, and what is restricted for minors |
| Q-S2 | Can players report or block others from the game-over screen at launch? Recommendation: block yes, report later. |
| Q-S3 | Are display names free text (needs moderation) or handle only? Recommendation: handle only for online play at launch. |
