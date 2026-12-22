# Testing Guide (`TESTING.md`)

All automated tests run locally on the JVM using mock/fixture data — no real external credentials or unauthorized media downloads are ever used in testing.

## 1. Test Suites & Commands

| Suite | Command | What It Covers |
| --- | --- | --- |
| Core Pure-JVM Engines | `./gradlew :core:common:test` | `MalAndCategoryBridgeTest`, `AnimeReleaseMatcherAndRegistryTest`, `PlatformEventBusAndJobQueueTest`, `RemoteTorrentAndMatcherTest`, `StorageSafetyGuardTest`, `AnimePlatformEnginesTest` |
| Provider Core | `./gradlew :provider:core:test` | Coordinator & category contract tests |
| Nyaa Provider | `./gradlew :provider:nyaa:test` | `NyaaCategoryRoundTripTest` (all 24 codes), HTML/RSS fixture parsing, URL builder, circuit breaker |
| Domain Modules | `./gradlew :domain:test` | Pure business logic & selection invariants |
| Architecture & Security | `./gradlew :testing:test` | `ArchitectureVerificationTests` (domain purity + UI isolation), `SecurityAndSanitizationTests`, `ParserTestSuite`, `FinalAcceptanceScenarioTest` |
| Full Debug Build | `./gradlew assembleDebug` | Compiles all 23+ modules, Room v2 KSP schema export, Hilt graph, APK packaging |
| Static Analysis | `./gradlew :app:lintDebug :core:ui:lintDebug :feature:downloads:lintDebug :feature:home:lintDebug :feature:release:lintDebug :feature:search:lintDebug :feature:settings:lintDebug :feature:library:lintDebug --continue` | Android Lint verification across modified modules |

## 2. Key Test Scenarios Verified

### MyAnimeList & Category Bridge (`MalAndCategoryBridgeTest`)
- All 24 official Nyaa categories/subcategories have AR/EN/qBittorrent labels and hierarchy helpers.
- Official MAL numeric genre/theme/demographic IDs ↔ AniList genres ↔ default Nyaa categories.
- `MalPkceHelper` strictly emits `code_challenge_method=plain` with 43–128 char verifier and parses callbacks/errors.
- `MalSyncEngine` conflict resolution (`LATEST_WINS`, `LOCAL_WINS`, `REMOTE_WINS`) and `REWATCHING` bidirectional mapping.
- `MalXmlCodec` escaping/CDATA round-tripping.

### Matching, Quality Scoring & Dynamic Registry (`AnimeReleaseMatcherAndRegistryTest`)
- Structured parsing of group, season, episode, version, year, resolution, codec, bit depth, source, audio codec, dual audio, subtitle languages, extension (absent fields stay `null`).
- `SeasonEpisodeMapper` cour offsets and manual override precedence.
- `AnimeReleaseMatcher` confidence ranking, `infoHash` deduplication, remake filtering/penalty, capped seeder bonus.
- `DynamicCategoryRegistry` runtime JSON overrides, hiding unused categories (protecting `0_0`), pinning favorites, and result counts.
- `MalApiRateLimiter` minimum interval spacing and per-minute sliding window.

### Event Bus & Durable Job Queue (`PlatformEventBusAndJobQueueTest`)
- Event emission ordering and replay buffer.
- Idempotency deduplication, transient failure exponential backoff retry, and dead-letter queue (DLQ) transition + clearing.

### Torrent Parsers, Matcher & Storage Safety (`RemoteTorrentAndMatcherTest`, `StorageSafetyGuardTest`)
- qBittorrent/Aria2/TorrServe JSON fixture parsing and URL encoding.
- Fansub episode detection without `1080p`/`x265`/year false positives.
- Sidecar subtitle stem & episode matching.
- Disk space margin enforcement, path traversal rejection, executable extension flagging, partial extension filtering, and non-LAN plaintext HTTP warnings.

### Known Pre-Existing Issue
- `:core:ui:testDebugUnitTest` currently reports 1 pre-existing failure unrelated to these platform integrations: `UiFormattersTest > testUiFormattersByteSizes` (`expected:<500[.0] KB> but was:<500[] KB>`).

## 3. Manual End-to-End Verification Checklist
1. Register a MAL API Client ID with Redirect URI `nyaaflow://mal-auth` and connect in **Settings → MyAnimeList Integration**.
2. Verify `Sync Log` populates and `Android Keystore AES-256-GCM active` displays under **Security & Legal Compliance**.
3. Configure qBittorrent/Aria2/TorrServe LAN endpoint in **Settings** and tap **Verify URL**.
4. Open an anime detail page → verify **MAL** badge strip, **Downloaded** local badge, embedded **Nyaa Torrents** filters, and TorrServe streaming.
5. Play a local episode → verify subtitle style controls (size/color/background) apply live and **Confirm before updating MAL** prompts at 85%.
