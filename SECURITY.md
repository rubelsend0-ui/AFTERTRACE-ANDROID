# Security

## Reporting a vulnerability

Email `security@aftertrace.app` with a description and reproduction steps. Do not open a public issue for an unfixed vulnerability. We aim to acknowledge within 3 working days.

## Threat model

| Asset | Adversary | Mitigation |
|---|---|---|
| Saved memories (server) | Another user of the service | Every query is scoped by `user_id`; cross-tenant access returns 404, not 403 |
| Saved memories (device) | Someone with the unlocked phone | Vault gate (biometric/PIN) + auto-lock |
| Private memories | Someone with a copy of the database file | AES-256-GCM field encryption, key in Android Keystore |
| Access/refresh tokens | Someone with the device's storage | `EncryptedSharedPreferences` with a Keystore master key |
| Credentials in transit | Network attacker | HTTPS only in release; cleartext allowed only for localhost in debug |
| AI provider key | Logs, backups, other apps | Encrypted storage, never logged, never returned by any endpoint |
| Account takeover | Credential stuffing | Rate limits per IP and per account, bcrypt cost 12, generic login errors |

Out of scope: a rooted device with an unlocked bootloader, a malicious OS build, and physical coercion.

## The 25 required controls

| # | Requirement | Where it is implemented |
|---|---|---|
| 1 | HTTPS-only production communication | `network_security_config.xml` (`cleartextTrafficPermitted="false"`; only `10.0.2.2`/localhost exempt), HSTS header in `main.py` |
| 2 | Secure token storage | `data/security/SecureStore.kt` — EncryptedSharedPreferences, AES256-SIV keys / AES256-GCM values, Keystore master key |
| 3 | Encrypted private data | `VaultCipher.kt` — AES-256-GCM, key generated inside `AndroidKeyStore`, random IV per write, GCM tag verified on read |
| 4 | SQL injection protection | SQLAlchemy Core/ORM with bound parameters everywhere; raw SQL limited to `SELECT 1` |
| 5 | Input validation | Pydantic v2 schemas with length caps, regex colour patterns, URL normalisation; Kotlin use cases reject empty drafts |
| 6 | Output sanitisation | `core/sanitize.py` strips tags and control characters; API returns JSON, never HTML |
| 7 | Authentication rate limiting | `core/rate_limit.py` — fixed window, Redis when available, in-process otherwise; 10 logins/5 min per IP+email, 5 registrations/hour, 240 requests/min global |
| 8 | Secure password hashing | bcrypt, cost 12, 72-byte truncation handled explicitly |
| 9 | JWT expiration | Access tokens 30 min (`exp` required at decode), issuer checked |
| 10 | Refresh token rotation | Opaque 48-byte tokens, only SHA-256 digests stored; every refresh revokes the old token; replay of a rotated token revokes the entire session family |
| 11 | User-level authorization | `deps.get_owned_memory`, `user_id` predicate on every query, 404 on foreign IDs |
| 12 | Secure file uploads | Magic-byte sniffing, per-user directory, random filenames, owner-only download route |
| 13 | File size restrictions | 25 MB cap enforced while streaming (`AFTERTRACE_MAX_UPLOAD_MB`) |
| 14 | MIME type validation | Sniffed type must be in `allowed_upload_types`; declared type is ignored |
| 15 | No hardcoded secrets | `AFTERTRACE_SECRET_KEY`, `DATABASE_URL`, `AI_API_KEY` from environment; `.env.example` only; signing config read from git-ignored `keystore.properties` or env |
| 16 | No sensitive information in logs | Request logs contain method, path, status and duration only; OkHttp logging is BASIC in debug, NONE in release, `Authorization` redacted |
| 17 | Biometric vault protection | `BiometricGate.kt` (BIOMETRIC_WEAK or device credential), PIN fallback, in-memory unlock state with TTL |
| 18 | Account deletion | `DELETE /api/v1/account` requires password + typed confirmation; cascades delete all rows; client wipes local data and Keystore-backed prefs |
| 19 | Data export | `GET /api/v1/account/export` returns user, settings, collections, tags and all memories as JSON |
| 20 | Session revocation | `DELETE /api/v1/auth/sessions/{id}`, logout, and `all_devices` logout; password change revokes every session |
| 21 | API abuse protection | Global + per-endpoint limits, 429 with `Retry-After`, request body caps via Pydantic |
| 22 | Dependency vulnerability checks | Dependabot config, pinned versions, `pip install --no-cache-dir` in a minimal image, no dev deps in production |
| 23 | Secure error handling | Global exception handler returns `{"detail":"Something went wrong"}`; validation errors are field-scoped; stack traces never reach clients |
| 24 | Backup and recovery | Render managed Postgres with daily backups; `docs/DEPLOYMENT.md` documents restore and rollback; client DB excluded from Android backup (`data_extraction_rules.xml`) |
| 25 | Privacy-conscious analytics | No analytics SDK is bundled. An opt-in flag exists server-side and defaults to `false` |

## What is deliberately not claimed

* **The Room database is not encrypted as a whole file.** Vault content is encrypted per field. An attacker with the file and a debug build can read non-private rows (titles, URLs, categories) — that is why private saves are the ones that get sealed.
* **The PIN is a fallback, not a second factor.** It is hashed with 10 000 iterations of SHA-256 over a random 16-byte salt and stored in encrypted preferences; it is not a substitute for device security.
* **The biometric prompt is a UI gate, not a Keystore crypto gate.** Wrapping the key in a `CryptoObject` would lock users out permanently after a biometric re-enrolment. The trade-off is documented here rather than hidden.
* **No secret scanning guarantees.** CI runs tests, not a pentest.

## Deployment checklist

1. `AFTERTRACE_SECRET_KEY` is 64 random hex characters (`openssl rand -hex 32`), set in the platform, never in git.
2. `AFTERTRACE_ENV=production` (disables `/docs`, enables HSTS, disables auto table creation).
3. `DATABASE_URL` points at managed Postgres with backups enabled.
4. `AFTERTRACE_CORS_ORIGINS` is empty unless a browser client exists.
5. `AI_API_KEY` is set per-deployment or left empty to use the local engine only.
6. Migrations run before the app starts (`alembic upgrade head` in the container command).
