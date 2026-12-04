# API reference

Base URL: `https://<host>/api/v1` · All responses are JSON. Authenticated calls use `Authorization: Bearer <access_token>`.

## Errors

| Status | Meaning | Body |
|---|---|---|
| 400 | Business rule violation | `{"detail": "..."}` |
| 401 | Missing/expired token, bad credentials | `{"detail": "..."}` |
| 404 | Not found **or not yours** | `{"detail": "..."}` |
| 409 | Conflict (duplicate memory, existing email, stale write) | `{"detail": {...}}` |
| 415 / 413 | Unsupported file type / too large | `{"detail": "..."}` |
| 422 | Validation failure | `{"detail": "Invalid input", "errors": [{"field": "...", "message": "..."}]}` |
| 429 | Rate limited | `{"detail": "..."}` + `Retry-After` |
| 500 | Unexpected | `{"detail": "Something went wrong"}` — never a stack trace |

## System

| Method | Path | Notes |
|---|---|---|
| GET | `/health` | `{status, version, database, ai_provider}` |
| GET | `/ready` | `{ready: true}` |

## Auth

| Method | Path | Body | Returns |
|---|---|---|---|
| POST | `/auth/register` | `{email, password, display_name?}` | 201 `TokenPair` |
| POST | `/auth/login` | `{email, password, device_label?}` | 200 `TokenPair` |
| POST | `/auth/refresh` | `{refresh_token}` | 200 `TokenPair` (rotates) |
| POST | `/auth/logout` | `{refresh_token, all_devices?}` | 204 |
| GET | `/auth/me` | — | `User` |
| PATCH | `/auth/me` | `{display_name?}` | `User` |
| POST | `/auth/change-password` | `{current_password, new_password}` | 204, revokes all sessions |
| GET | `/auth/sessions` | — | `[{id, device_label, created_at, expires_at}]` |
| DELETE | `/auth/sessions/{id}` | — | 204 |

`TokenPair`: `{access_token, refresh_token, token_type, expires_at, user}`.

Password rules: 10–128 characters, at least one letter and one digit, not a known-common string.

## Memories

| Method | Path | Notes |
|---|---|---|
| GET | `/memories` | Query: `limit` (≤100), `offset`, `category`, `domain`, `content_type`, `collection_id`, `favorite`, `include_private`, `include_deleted`, `date_from`, `date_to` |
| POST | `/memories` | `{title?, description?, url?, content_text?, content_type?, category?, summary?, tags[], collection_id?, is_private?, is_favorite?, client_id?}` → 201, 409 if duplicate |
| GET | `/memories/{id}` | 404 when not owned |
| PATCH | `/memories/{id}` | Partial update; `updated_at` older than stored → 409 |
| POST | `/memories/{id}/favorite` | Toggles |
| POST | `/memories/{id}/restore` | Undoes a soft delete |
| DELETE | `/memories/{id}?hard=false` | Soft delete by default (tombstone) |
| GET | `/memories/stats` | Totals, favourites, private, by category, by type |

## Collections & tags

| Method | Path | Notes |
|---|---|---|
| GET | `/collections` | Includes `memory_count` |
| POST | `/collections` | `{name, description?, color?, icon?, is_private?}` |
| PATCH | `/collections/{id}` | Full replace of the editable fields |
| POST | `/collections/{id}/memories/{memory_id}` | Moves a memory into a collection |
| DELETE | `/collections/{id}` | Detaches memories, then deletes |
| GET | `/tags` | `[{id, name, memory_count}]` |
| POST | `/tags` | `{name}` (idempotent) |
| DELETE | `/tags/{id}` | |

## Search

| Method | Path | Notes |
|---|---|---|
| POST | `/search` | `{query, mode: "keyword"\|"semantic", tags[], category?, domain?, content_type?, date_from?, date_to?, include_private?, limit?, offset?}` → `{items: [{memory, score, reason}], total, mode, took_ms}` |
| GET | `/search/suggestions?q=` | Up to 8 titles |
| GET | `/search/recent` | Last searches |
| DELETE | `/search/recent` | 204 |
| GET | `/search/facets` | Category and domain counts |

## Sync

| Method | Path | Notes |
|---|---|---|
| POST | `/sync/push` | `{items: [SyncMemoryPayload], since?, device_id?}` → `{accepted[], conflicts[], duplicates[], server_time, pulled[], tombstones[]}` |
| GET | `/sync/pull?since=&limit=` | `{items[], tombstones[], server_time, has_more}` |
| POST | `/sync/full-resync` | 202; marks rows for a full push |

Conflict policy: last-write-wins on `updated_at`; the server wins ties and returns its row in `conflicts[]`.

## AI

| Method | Path | Notes |
|---|---|---|
| GET | `/ai/status` | `{provider, model, remote, base_url}` |
| POST | `/ai/summarize` | `{memory_id?|text, max_words?}` → `{summary, keywords[], provider}`; persists onto the memory |
| POST | `/ai/categorize` | `{memory_id?|title, text}` → `{category, confidence, tags[], provider}` |
| POST | `/ai/search` | Semantic search, same shape as `/search` |
| GET | `/ai/connections/{memory_id}` | `{items: [{memory, score, shared_terms[]}], provider}` |
| GET | `/ai/forgotten-gems?older_than_days=&limit=` | Rediscovery candidates |

## Settings

| Method | Path | Notes |
|---|---|---|
| GET | `/settings` | `{theme, dynamic_color, sync_enabled, sync_wifi_only, biometric_enabled, vault_auto_lock_seconds, ai_categorisation, ai_summaries, analytics_opt_in}` |
| PATCH | `/settings` | Any subset |
| GET | `/settings/ai` | `{base_url, model, api_key_masked, has_key, status}` — the key itself is never returned |
| PATCH | `/settings/ai` | `{base_url?, model?, api_key?, clear_key?}` |
| DELETE | `/settings/ai` | 204 |

## Account & uploads

| Method | Path | Notes |
|---|---|---|
| GET | `/account/export` | Full JSON export |
| DELETE | `/account` | `{password, confirm: "DELETE"}` → 204, cascades |
| POST | `/uploads` | multipart `file`; JPEG/PNG/WEBP/GIF/PDF; ≤25 MB → `{id, url, mime_type, size_bytes}` |
| GET | `/uploads/{user_id}/{filename}` | Owner only, 404 otherwise |
