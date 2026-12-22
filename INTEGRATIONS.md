# External Integrations (`INTEGRATIONS.md`)

This document describes the concrete contracts, configuration steps, rate limits, security boundaries, and known external limitations of every integrated service.

## 1. MyAnimeList (MAL API v2)

Implementation: `MalIntegrationModels.kt` (`:core:common`) + `MalIntegrationRepository.kt` (`:core:ui`).

### Authentication
- **Official OAuth2 PKCE** using `code_challenge_method=plain` (strictly required by MAL API v2; `S256` is rejected by MAL).
- Redirect URI: `nyaaflow://mal-auth` (declared in `app/src/main/AndroidManifest.xml` and handled in `MainActivity.kt` → `AniFlowNavHost.kt`).
- State parameter verified before token exchange to prevent CSRF.
- Automatic `refresh_token` renewal before expiry.
- Zero password storage; zero scraping of authenticated user pages.

### Supported Endpoints & Capabilities
- `GET /v2/users/@me?fields=anime_statistics` — Authenticated profile stats.
- `GET /v2/users/@me/animelist` — Paginated full list fetch (`status`, `score`, `num_episodes_watched`, `is_rewatching`, `num_times_rewatched`, `comments`, `updated_at`).
- `PATCH /v2/anime/{id}/my_list_status` — Single and bulk list updates.
- `DELETE /v2/anime/{id}/my_list_status` — Guarded by explicit `userConfirmed = true`.
- `GET /v2/anime?q=...` — Official MAL catalog search (`X-MAL-CLIENT-ID` or Bearer token).
- `GET /v2/anime/{id}` — Full rich anime metadata with **30-minute TTL in-memory cache** (`main_picture`, `alternative_titles`, `synopsis`, `background`, `media_type`, `status`, `start_date`, `end_date`, `start_season`, `source`, `average_episode_duration`, `rating`, `mean`, `rank`, `popularity`, `num_list_users`, `genres`, `studios`, `related_anime`, `recommendations`).
- **Rate Limiting & Retry**: `MalApiRateLimiter` enforces `>=350ms` spacing and `<=60 req/min`, with exponential backoff on HTTP `429` and `5xx`.

### Zero-Config Alternatives
- **Public Username Import**: `https://myanimelist.net/animelist/{username}/load.json?status=7&offset=...` (pages of 300, public lists only).
- **Official MAL XML Import/Export**: `MalXmlCodec` works offline for private or public accounts.
- **AniList ID Batch Enrichment**: Resolves `MAL ID ↔ AniList ID` via AniList GraphQL in chunks of 50.
- **Live Stats Enrichment**: Fetches current MAL score/rank/members via Jikan v4.

---

## 2. Nyaa.si Indexer

Implementation: `:provider:core`, `:provider:nyaa`, `UnifiedCategoryBridge.kt`, `DynamicCategoryRegistry.kt`, `AnimeReleaseMatcher.kt`.

### Category Separation (24 Official Codes)
- All 24 Nyaa codes (`0_0` + `1_0..1_4`, `2_0..2_2`, `3_0..3_3`, `4_0..4_4`, `5_0..5_2`, `6_0..6_2`) round-trip losslessly through `ProviderCategory.fromCode` ↔ `NyaaCategory.fromProviderCategory` ↔ `NyaaUrlBuilder`.
- **Nyaa categories are strictly separate from MAL numeric Genre/Theme/Demographic IDs.** `DynamicCategoryRegistry` supports runtime JSON overrides, hiding unused categories, pinning favorites, and tracking result counts.

### Known External Limitations (Documented Honestly)
1. **No official Nyaa JSON API** exists.
2. **RSS limitations**: Public RSS (`?page=rss`) is capped to the first page (~75 items) and does not provide full server-side pagination or all sort combinations. The app automatically prefers HTML parsing where supported and falls back to RSS cleanly; it never fakes multi-page RSS pagination.
3. **No embedded MAL IDs**: Nyaa results never contain a MAL ID. `AnimeReleaseMatcher` matches via normalized title tokens, synonyms, season, year, episode offsets, and confidence tiers (`EXACT_MATCH`, `HIGH_CONFIDENCE`, `POSSIBLE_MATCH`, `UNVERIFIED_MATCH`). Low-confidence hits require manual review.
4. **Legal compliance**: Nyaa is treated solely as a release metadata indexer. Users are responsible for restricting downloads to content they are legally authorized to access. No anti-bot bypass or anonymous proxy circumvention is implemented.

---

## 3. Remote BitTorrent Engine & Streaming

Per `ADR-005`, heavy native `libtorrent` `.so` libraries are intentionally **not** bundled directly into the mobile APK (battery, thermal, OEM background limits, APK size). Instead, NyaaFlow integrates cleanly with standalone engines via `RemoteServerRelay.kt`:

### qBittorrent WebUI v2
- Cookie-based SID authentication with automatic re-login on HTTP `403`.
- Supports adding magnets/`.torrent` payloads with `category`, `savepath`, `sequentialDownload`, and `firstLastPiecePrio`.
- Live polling, pause/resume/recheck/delete (with/without files), and per-file priority (`Skip` / `Normal` / `High` / `Maximal`).

### Aria2 JSON-RPC
- Supports secret token authentication (`token:...`), `addUri`/`addTorrent`, pause/unpause/remove, live status polling, and file inspection.

### TorrServe MatriX HTTP Streaming
- Supports `/echo` connectivity check, `/stream/stat` file tree inspection, and 1-based `/stream/<fname>?link=...&index=...&play` URL generation directly into Media3 ExoPlayer.

### Local HTTP Media Base URL
- Optional base URL allowing completed files on a LAN NAS/PC (qBittorrent/Aria2) to stream directly into ExoPlayer.
- **Security**: `StorageSafetyGuard.validateRemoteServerUrl` warns on plaintext `http://` targeting non-LAN hosts; credentials should only be transmitted over LAN/VPN or HTTPS. Cleartext LAN HTTP is enabled via `app/src/main/res/xml/network_security_config.xml`.

---

## 4. Client/Backend API Boundary Note

NyaaFlow is a **client-side native Android application** with no hosted backend server. Therefore, the logical operations corresponding to `/api/anime`, `/api/mal/*`, `/api/nyaa/*`, `/api/torrents/*`, `/api/library/*`, and `/api/player/*` are exposed internally via Kotlin repositories, Hilt-injected use cases, and the pure-JVM adapter contracts in `PlatformContracts.kt`.
