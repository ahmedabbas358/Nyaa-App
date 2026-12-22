# NyaaFlow / AniFlow — Platform Architecture (`ARCHITECTURE.md`)

NyaaFlow (`com.aniflow.app`) is a modular Kotlin Multi-Module Android application combining anime discovery/tracking (**MyAnimeList** + AniList enrichment), release indexing (**Nyaa.si**), remote BitTorrent control (**qBittorrent WebUI v2** / **Aria2 JSON-RPC** / **TorrServe MatriX**), local media scanning/organization, and **Media3 ExoPlayer** playback.

## 1. Module Graph & Strict Dependency Rules

```mermaid
flowchart TD
    app[":app (Composition Root / Hilt / Navigation)"]
    features[":feature:* (12 Compose UI Modules)"]
    coreui[":core:ui (Shared Design System, MAL/Media/Relay Adapters, Vault)"]
    data[":data (Repository Implementations)"]
    db[":core:database (Room v2 + MIGRATION_1_2)"]
    pcore[":provider:core (Indexer Contracts & Coordinator)"]
    pnyaa[":provider:nyaa (Nyaa HTML/RSS Adapter, CircuitBreaker)"]
    dl[":download:core / :download:torrent / :download:service"]
    domain[":domain / :domain:release-intelligence / :domain:selection (Pure JVM)"]
    common[":core:common (Pure JVM Platform Contracts, Matcher, EventBus, Security Guards)"]
    logging[":core:logging (LogRedactor & SecureLogger)"]

    app --> features
    app --> data
    app --> pnyaa
    app --> dl
    features --> coreui
    features --> domain
    coreui --> common
    coreui --> domain
    data --> db
    data --> pcore
    pnyaa --> pcore
    pcore --> domain
    db --> common
    db --> domain
    dl --> common
    domain --> common
```

Enforced automatically by `testing/src/test/java/com/aniflow/testing/ArchitectureVerificationTests.kt`:
- `:domain` and `:core:common` MUST NOT depend on Android SDK, Compose, Room, OkHttp, or provider implementations.
- `:feature:*` modules MUST NOT import Room DAOs (`com.aniflow.core.database.dao`), `AniFlowDatabase`, or `com.aniflow.provider.nyaa.*`.

## 2. Pluggable Adapter Pattern (`PlatformContracts.kt`)

Located in `core/common/src/main/java/com/aniflow/core/common/platform/PlatformContracts.kt`:
- **`CatalogProvider`**: Swappable anime metadata provider (MAL API v2 / AniList / Jikan).
- **`IndexerProvider`**: Swappable torrent release indexer with explicit `IndexerCapabilityReport` surfacing RSS vs HTML limitations.
- **`RemoteTorrentAdapter`**: Swappable BitTorrent engine controller (qBittorrent WebUI v2, Aria2 JSON-RPC).
- **`MediaLibraryProvider`**: Local storage scanning & free-space adapter.
- **`SyncProvider`**: User list bidirectional sync contract requiring explicit `userConfirmed = true` before remote deletion.

Replacing Nyaa or switching torrent engines requires implementing the corresponding contract without rewriting UI, matching, or watch tracking modules.

## 3. Unified Download → Watch → Sync Workflow

```mermaid
flowchart LR
    MAL["MyAnimeList API v2"] --> ID["UnifiedAnimeIdentity"]
    ID --> QB["AnimeNyaaQueryBuilder"]
    QB --> NYAA["Nyaa Indexer (RSS/HTML)"]
    NYAA --> PARSE["ReleaseTitleParser & Scorer"]
    PARSE --> MATCH["AnimeReleaseMatcher (Confidence Tiers)"]
    MATCH --> USER["User Review & Authorized Selection"]
    USER --> TE["Remote Torrent Engine (qBit/Aria2/TorrServe)"]
    TE --> GUARD["StorageSafetyGuard & PathSanitizer"]
    GUARD --> SCAN["LocalMediaResolver (MediaStore + Downloads)"]
    SCAN --> PLAYER["Media3 ExoPlayer (Subtitles + Audio + PiP)"]
    PLAYER --> EV["PlatformEventBus (EpisodeCompleted)"]
    EV --> CONFIRM["Optional User Confirmation"]
    CONFIRM --> SYNC["BackgroundJobQueue → MAL Sync"]
```

## 4. Event Bus & Durable Job Queue (`PlatformEventAndJobEngine.kt`)

- **`PlatformEventBus`**: Process-wide `MutableSharedFlow` emitting typed events (`AnimeSelected`, `AnimeMetadataUpdated`, `NyaaSearchRequested`, `ReleaseMatched`, `DownloadCreated`, `DownloadProgressUpdated`, `DownloadCompleted`, `MediaFileDetected`, `EpisodeMapped`, `PlaybackStarted`, `PlaybackPaused`, `EpisodeCompleted`, `MalSyncRequested`, `MalSyncCompleted`).
- **`BackgroundJobQueue`**: Mutex-protected coroutine job queue featuring:
  - **Idempotency keys** (prevents duplicate MAL pushes on retries).
  - **Exponential backoff retry** on transient errors.
  - **Dead-letter queue (DLQ)** retaining exhausted jobs for inspection/retry.
  - Bounded structured diagnostic logs.

## 5. Security Architecture

- **`SecureCredentialVault`** (`core/ui/.../security/SecureCredentialVault.kt`): Encrypts MAL `access_token`/`refresh_token`, qBittorrent password, and Aria2 RPC secret at rest using **Android Keystore AES-256-GCM**. Automatically migrates and wipes legacy plaintext preference keys on first load.
- **`PathSanitizer`** & **`StorageSafetyGuard`**: Blocks path traversal (`..`, null bytes), verifies free disk space with safety margin, ignores partial files (`.part`, `.!qB`, `.aria2`), flags executable extensions (`.exe`, `.bat`, `.apk`, `.sh`), and warns on plaintext HTTP to non-LAN hosts.
- **`LogRedactor`** (`core/logging`): Redacts bearer tokens, passwords, passkeys, and API keys from logs.
