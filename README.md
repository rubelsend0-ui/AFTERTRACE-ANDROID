# AFTERTRACE

**The Internet never forgets. Your app should.**

AFTERTRACE is an offline-first Android memory app with a Python backend. You save links, videos, screenshots, PDFs, images and plain thoughts from any app through the Android Sharesheet; the app extracts metadata, categorises and summarises what you saved, indexes it for full-text and semantic search on the device, and syncs it to your own account when you are online. Private saves live in an encrypted vault behind biometrics or a PIN.

```
AFTERTRACE/
├── android/        Kotlin · Jetpack Compose · MVVM + Clean Architecture · Hilt · Room · WorkManager
├── backend/        Python · FastAPI · SQLAlchemy · Alembic · PostgreSQL · JWT
├── docs/           Architecture, API reference, deployment, environment variables, privacy, terms
├── .github/        CI: debug APK, signed release, backend tests
├── README.md  SECURITY.md  LICENSE  .gitignore
```

---

## 1. What actually works

Every item below is implemented in code in this repository. Nothing is a placeholder screen or a fake button.

| Area | Behaviour |
|---|---|
| Capture | Link, note, image and PDF modes; Android Sharesheet target for `text/plain`, `image/*`, `application/pdf`, multi-image and `PROCESS_TEXT`; OpenGraph title/description/image extraction with a 512 KB / 12 s ceiling; tracking parameters stripped; `javascript:`, `file:` and `intent:` URLs rejected |
| Home | Total count, "forgotten gems" (older saves ranked by substance and age), category shelves, recent list, pending-sync badge |
| Discover | Category distribution, source (domain) distribution, rediscovery list, which AI engine is active |
| Timeline | Cursor-paged (not offset), grouped into Today / Yesterday / This week / This month / Earlier, date filters, infinite scroll |
| Search | Room FTS4 keyword search with field-weighted re-ranking (title 3×, domain 1.8×, description 1.4×, body 1×), semantic mode by cosine similarity over hashed bag-of-words vectors, tag/category/type/date filters, recent searches, suggestions |
| Vault | Biometric unlock, PIN fallback (iterated SHA-256 over a random salt), AES-256-GCM field encryption with a Keystore key, auto-lock, locked rows redacted in the mapper itself |
| AI | `AiProvider` seam with two real implementations: a local extractive/rule engine (no key, no network) and any OpenAI-compatible chat endpoint (OpenAI, Groq, Together, self-hosted vLLM). Remote failures fall back to local, silently |
| Sync | Push → pull, last-write-wins on `updated_at` with server winning ties, tombstones for deletes, duplicate detection by content fingerprint, durable retry queue, WorkManager every 6 h plus after each capture |
| Account | Register, login, refresh-token rotation with replay detection, per-session revocation, password change, JSON export, account deletion |
| Settings | Theme (system/light/dark), dynamic colour, server address, AI provider + model + key, sync toggles, Wi-Fi only, biometrics, vault auto-lock, export, delete account, about |

## 2. Architecture

```
UI (Compose, one activity)
  └── ViewModel (StateFlow) ──> Use case ──> Repository interface
                                              ├── Local:  Room (+ FTS4)      ← source of truth
                                              ├── Remote: Retrofit/OkHttp    ← reconciliation only
                                              ├── AI:     Local | Remote     ← local is the floor
                                              └── Security: Keystore + EncryptedSharedPreferences
```

* **Offline-first.** Every read comes from Room. The network is only used to reconcile. Killing connectivity breaks sync, not the app.
* **Clean Architecture boundaries.** `domain/` holds models, repository interfaces and use cases with no Android imports beyond coroutines. `data/` implements them. `ui/` knows nothing about DTOs or entities.
* **Single source of truth for encryption.** Private rows are sealed before they reach Room and opened only in `MemoryMapper`, so no screen can accidentally render vault text.

Full detail, including sequence diagrams of capture and sync: [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md).

## 3. Run the backend

```bash
cd backend
python -m venv .venv && source .venv/bin/activate
pip install -r requirements-dev.txt
cp .env.example .env                     # then edit AFTERTRACE_SECRET_KEY
alembic upgrade head                     # creates the schema
uvicorn app.main:app --reload --port 8000
```

Health check: `GET http://localhost:8000/health` → `{"status":"ok", ...}`
Interactive docs (development only): `http://localhost:8000/docs`

Tests:

```bash
cd backend && python -m pytest          # 58 tests
```

## 4. Build the Android app

Requires JDK 17 and the Android SDK (compileSdk 35, minSdk 26).

```bash
cd android
gradle wrapper            # once, if gradlew is absent from your clone
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
./gradlew :app:connectedDebugAndroidTest    # needs a device/emulator
```

The APK lands at `android/app/build/outputs/apk/debug/app-debug.apk`.

**A debug APK is not committed to this repository.** It is produced by the `Android Debug` workflow (`.github/workflows/android-debug.yml`) and attached as a build artifact on every push, or locally by the command above.

### Pointing the app at your backend

Settings → Server → API address. Defaults to `https://aftertrace-api.onrender.com/`. For an emulator, `http://10.0.2.2:8000/` is permitted in cleartext by the debug network-security config; everything else is HTTPS-only.

### Signing a release build

Never commit a keystore. Provide either `android/keystore.properties` (git-ignored) or these environment variables:

| Variable | Meaning |
|---|---|
| `AFTERTRACE_KEYSTORE_PATH` | path to the `.jks` |
| `AFTERTRACE_KEYSTORE_PASSWORD` | store password |
| `AFTERTRACE_KEY_PASSWORD` | key password |
| `AFTERTRACE_KEY_ALIAS` | key alias |

Without them the release build still compiles, just unsigned.

## 5. Tests

| Suite | Count | Covers |
|---|---|---|
| `backend/tests` | 58 | auth, token rotation and replay, authorization across tenants, memory CRUD, duplicate detection, search ranking and semantic mode, sync conflicts/tombstones/duplicates, sanitisation, rate limiting, security headers, uploads, AI fallbacks, export and account deletion |
| `android/app/src/test` | 5 files | URL safety and normalisation, timeline bucketing, text features (stemming, synonyms, cosine), local AI provider, share-draft building, `CaptureViewModel` state machine |
| `android/app/src/androidTest` | 3 files | Room FTS4 search against real SQLite, soft delete/restore, pending-sync drain, vault cipher round-trip and tamper detection, Compose UI assertions |

The backend suite is verified green (58 passed) in the environment this project was assembled in. The Android suites require an Android SDK, which that environment did not have — they run in CI.

## 6. Documentation

| Document | Contents |
|---|---|
| [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) | Layers, data model, capture and sync flows, AI design, performance notes |
| [`docs/API.md`](docs/API.md) | Every endpoint, payloads, status codes, error shapes |
| [`docs/DEPLOYMENT.md`](docs/DEPLOYMENT.md) | Render blueprint, Docker, migrations, backups, rollback |
| [`docs/ENVIRONMENT.md`](docs/ENVIRONMENT.md) | Every environment variable, required vs optional |
| [`SECURITY.md`](SECURITY.md) | Threat model, the 25 required controls and how each is met, known limitations |
| [`docs/privacy-policy.md`](docs/privacy-policy.md) | What is collected, where it lives, how to delete it |
| [`docs/terms-of-service.md`](docs/terms-of-service.md) | Acceptable use, data ownership, liability |

## 7. Known limitations (stated, not hidden)

* The Room database file is **not** transparently encrypted (that would need SQLCipher). Private rows are encrypted at the field level instead; see `SECURITY.md`.
* The local AI engine is extractive and rule-based, not a neural model. It is genuinely useful for summaries, categories and similarity, and it is the reason AI features work offline — but it is not a frontier LLM.
* Remote AI embeddings are not used; similarity always runs on the local vector so results never depend on the provider.
* `gradle-wrapper.jar` is not committed (binary), so run `gradle wrapper` once or let CI provision Gradle.

## 8. Licence

MIT — see [`LICENSE`](LICENSE).
