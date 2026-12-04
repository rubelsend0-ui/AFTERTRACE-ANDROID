# Architecture

## Layers

| Layer | Package | Rules |
|---|---|---|
| UI | `ui/` | Compose only. Reads `UiState` from ViewModels. No repository, DTO or entity types |
| Presentation | `ui/*/*ViewModel.kt` | `StateFlow` + one-shot messages. Calls use cases or repository interfaces |
| Domain | `domain/` | Pure Kotlin: models, repository interfaces, use cases. No Android imports except coroutines |
| Data | `data/` | Room, Retrofit, Keystore, AI providers, DataStore. Implements domain interfaces |
| Core | `core/` | DI modules, URL/time utilities, `UiState`, failure types |

Dependency rule: `ui → domain ← data`. Hilt binds implementations in `core/di/RepositoryModule.kt`.

## Data model

```
MemoryEntity  id (uuid, PK) · clientId (stable, sync key) · serverId
              title · description · url · domain · contentType · previewImageUrl
              contentText · category · summary · tags (JSON) · collectionId
              isPrivate · isFavorite · isDeleted · localUri · contentHash
              version · createdAt · updatedAt · serverUpdatedAt · syncedAt · pendingSync
MemoryFtsEntity   @Fts4(contentEntity = MemoryEntity)  title, description, contentText, category
TagEntity         name (PK) · createdAt · lastUsedAt
MemoryTagCrossRef memoryId + tagName (composite PK)
CollectionEntity  id · name · description · color · icon · isPrivate
SyncQueueEntity   entityType · entityId · operation · attempts · nextAttemptAt
RecentSearchEntity query (PK) · mode · usedAt
VaultEventEntity  event · at     (audit trail: never content)
```

Private rows store `v1:` + Base64(IV ‖ ciphertext) in `title`, `description`, `contentText` and `summary`. `MemoryMapper` opens them only when `VaultSession.isUnlocked()`; otherwise it returns a redacted `Memory` (`"Locked memory"`, empty body).

## Capture flow

```
Sharesheet / Capture sheet
   ↓ MemoryDraft
CaptureMemoryUseCase (rejects empty drafts)
   ↓
MemoryRepositoryImpl.capture
   1. normalise URL (scheme allow-list, strip tracking params)
   2. if no title → MetadataFetcher (12 s, 512 KB, no cookies, no auth)
   3. contentHash → duplicate check against Room
   4. infer ContentType
   5. AiService.insights → category, summary, tags   (remote if configured, else local)
   6. seal private fields with VaultCipher
   7. upsert entity + tag links
   8. enqueue SyncQueueEntity
   ↓
SyncScheduler.requestImmediateSync()   (WorkManager, network-constrained)
```

The share receiver (`ShareReceiverActivity`) runs the same path and finishes immediately — no activity is kept on screen.

## Sync flow

```
SyncWorker (every 6 h, or on demand)
   ↓
SyncRepositoryImpl.syncNow()
   1. push pending rows (client_id + updated_at + content)
        ↳ server: last-write-wins on updated_at; server wins ties
        ↳ response: accepted[] · conflicts[] (server copy) · duplicates[] · pulled[]
   2. apply conflicts: server copy overwrites local
   3. drop local rows the server flagged as duplicates
   4. upsert pulled rows, delete tombstones
   5. pull pages until has_more == false (cursor = server_updated_at)
   6. clear queue, record lastSyncAt
```

Failure handling: `IOException` → `AppFailure.Network`, `Result.retry()` with exponential backoff, capped at 5 attempts so a permanently failing row cannot spin forever. The queue survives process death because it is a Room table.

## AI design

```
AiService  ── remoteOrNull() ──> RemoteAiProvider  (OpenAI-compatible /chat/completions)
    │                                ↳ retry 3× on 429/5xx, honours Retry-After
    └──── on any failure ─────────> LocalAiProvider   (extractive + rules + hashed BoW)
```

* Summaries: sentence scoring by term density, position and length, reassembled in document order.
* Categories: keyword rule table over nine domains, confidence from hit density.
* Similarity: FNV-1a hashed bag-of-words into 256 buckets, L2-normalised, cosine. Deterministic across processes, no model download, no network.
* Stemming folds plurals and gerunds; synonyms fold "artificial intelligence" → `ai` so retrieval does not fail on vocabulary.

## Performance choices

| Concern | Choice |
|---|---|
| Startup | No eager network; DI is lazy; only the server URL and sync schedule warm up in `Application` |
| Search | FTS4 index instead of `LIKE`, candidate cap of 120 rows before scoring |
| Lists | `LazyColumn` with stable keys; cursor paging avoids offset scans |
| Images | Coil with its own disk/memory cache; previews are small and only loaded when visible |
| Battery | Periodic sync every 6 h, not a foreground service; no polling |
| Writes | Room transactions per capture; tag links synced in one batch |
| Memory | Private content is decrypted per row, never held in a global cache |
