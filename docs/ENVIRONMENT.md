# Environment variables

## Backend

Set these in the platform dashboard (Render, Docker `-e`, or `backend/.env` locally). Never commit real values.

### Required in production

| Variable | Example | Purpose |
|---|---|---|
| `AFTERTRACE_SECRET_KEY` | 64 hex chars | Signs JWTs and derives the key-encryption key. Rotating it invalidates sessions and stored per-user AI keys |
| `DATABASE_URL` | `postgresql+psycopg2://user:pass@host:5432/aftertrace` | Database connection. SQLite is supported for local development only |
| `AFTERTRACE_ENV` | `production` | Disables `/docs`, enables HSTS, stops auto table creation |

### Optional

| Variable | Default | Purpose |
|---|---|---|
| `AFTERTRACE_ACCESS_TOKEN_MINUTES` | `30` | Access token lifetime |
| `AFTERTRACE_REFRESH_TOKEN_DAYS` | `30` | Refresh token lifetime |
| `AFTERTRACE_CORS_ORIGINS` | empty | Comma-separated browser origins. Leave empty for mobile-only |
| `REDIS_URL` | empty | Enables distributed rate limiting; falls back to in-process |
| `AI_API_KEY` | empty | OpenAI-compatible key. Empty ⇒ local engine only |
| `AI_BASE_URL` | `https://api.openai.com/v1` | Provider base URL |
| `AI_MODEL` | `gpt-4o-mini` | Chat model name |
| `AI_TIMEOUT_SECONDS` | `20` | Provider request timeout |
| `AFTERTRACE_MAX_UPLOAD_MB` | `25` | Upload ceiling |
| `AFTERTRACE_UPLOAD_DIR` | `/tmp/aftertrace-uploads` | Where uploads are written. On Render this is ephemeral — mount a disk for persistence |
| `PORT` | `8000` | Port uvicorn binds to |

## Android

Configured at runtime in Settings, not compiled in — so a user can point the app at their own backend.

| Setting | Default | Notes |
|---|---|---|
| Server / API address | `https://aftertrace-api.onrender.com/` | Any HTTPS host; `http://10.0.2.2:8000/` for an emulator |
| AI provider base URL | `https://api.openai.com/v1` | Empty ⇒ local engine |
| AI model | `gpt-4o-mini` | |
| AI API key | none | Stored in EncryptedSharedPreferences, never logged, never synced |

### Build-time (CI / local release signing)

| Variable | Purpose |
|---|---|
| `AFTERTRACE_KEYSTORE_PATH` | Path to the release keystore |
| `AFTERTRACE_KEYSTORE_PASSWORD` | Store password |
| `AFTERTRACE_KEY_ALIAS` | Key alias |
| `AFTERTRACE_KEY_PASSWORD` | Key password |

GitHub Actions equivalents (repository secrets): `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`.

## What must never be committed

`backend/.env`, `android/keystore.properties`, `*.jks`, `*.keystore`, `local.properties`, any API key, any `DATABASE_URL` containing credentials. `.gitignore` covers all of them; the CI workflows fail fast rather than silently signing with a default key.
