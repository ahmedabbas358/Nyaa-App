# Database Schema & Migrations (`DATABASE.md`)

NyaaFlow uses **Room (SQLite)** in `:core:database` (`AniFlowDatabase`, file `aniflow.db`, **version 2**, `exportSchema = true`, **zero destructive fallback migrations**).

Schema exports live in `core/database/schemas/com.aniflow.core.database.AniFlowDatabase/`.

## 1. Base Tables (v1 — 29 Entities)

| Domain | Tables |
| --- | --- |
| Providers & Cache | `providers`, `provider_cache`, `provider_requests`, `parser_metadata` |
| Anime Catalog | `anime`, `anime_titles`, `anime_titles_fts` (FTS4), `seasons`, `episodes` |
| Releases & Groups | `uploaders`, `release_groups`, `releases`, `releases_fts` (FTS4), `release_episodes` |
| Organization | `collections`, `collection_items`, `saved_searches`, `download_profiles`, `rules`, `favorites`, `preferences` |
| Downloads | `download_plans`, `download_plan_items`, `download_tasks`, `download_files`, `download_segments`, `download_history` |
| Local Library | `library_items`, `library_files` |

## 2. Platform Integration Tables (v2 — Added via `MIGRATION_1_2`)

| Table | Primary Key | Foreign Keys / Uniqueness | Purpose |
| --- | --- | --- | --- |
| `anime_external_ids` | `id` (auto) | FK `anime_id → anime(id)` CASCADE; UNIQUE `(source, external_id)` | Maps unified internal anime IDs to MAL, AniList, and future catalogs. |
| `episode_mappings` | `id` (auto) | FK `anime_id → anime(id)` CASCADE; UNIQUE `(anime_id, season_number, external_episode_start)` | Stores season/cour offsets, media kind, and manual override flags. |
| `mal_sync_jobs` | `job_id` | UNIQUE `idempotency_key`; INDEX `status` | Persistent idempotent MAL sync queue tracking attempts, next retry, and errors. |
| `mal_sync_logs` | `id` (auto) | INDEX `timestamp_ms`, `mal_id` | Audit log of sync operations (never stores tokens or passwords). |
| `release_matches` | `id` (auto) | UNIQUE `(release_id, anime_id)`; INDEX `info_hash`, `anime_id` | Stores candidate/verified links, confidence tier, quality score, and manual review flag. |
| `media_subtitles` | `id` (auto) | FK `library_file_id → library_files(id)` CASCADE | Tracks embedded and external `.srt`/`.ass`/`.ssa`/`.vtt` subtitles. |
| `media_audio_tracks` | `id` (auto) | FK `library_file_id → library_files(id)` CASCADE | Tracks embedded and external audio streams (language, codec, channels). |
| `watch_sessions` | `id` (auto) | INDEX `media_key`, `mal_id`, `started_at` | Playback intelligence telemetry (position, duration, completion %, device label). |
| `sync_events` | `event_id` | INDEX `status`, `created_at` | Durable event/outbox records supporting retries and dead-letter inspection. |

## 3. Data Integrity & Deduplication Guarantees

- **Non-destructive migration**: `AniFlowDatabase.MIGRATION_1_2` preserves all v1 rows and creates all v2 tables + unique/secondary indices cleanly.
- **No duplicate InfoHash matching**: `release_matches` indexes `info_hash` and enforces `(release_id, anime_id)` uniqueness; `AnimeReleaseMatcher` also deduplicates candidates by lowercase `infoHash`.
- **Secrets excluded from SQLite**: OAuth tokens and remote server passwords are NEVER written to Room tables or `mal_sync_logs`; they live exclusively in `SecureCredentialVault` (Android Keystore AES-256-GCM).
- **Personal Library Fast Store**: `UserAnimeLibraryStore` maintains a fast JSON-backed snapshot for instant offline startup and reactive UI updates alongside the Room database.
