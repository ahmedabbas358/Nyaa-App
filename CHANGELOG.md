# Changelog

All notable changes to this project will be documented in this file.
The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

---

## [5.0.0] - 2026-12-20

### Principal Architecture Upgrade: BatchTransferEngine, ExternalLinkDispatcher, Full Lightbox Controls, Web Portal Recovery, RTL/Bidi Polish & Real Secondary Telemetry
- **Pure-Kotlin Transfer Validation & Backoff Core (`TransferLinkValidator` + `ExponentialBackoffPolicy` in `:core:common`)**: Added strict sanitization (strips control & zero-width chars, rejects unsafe schemes like `javascript:`, `file:`, `data:`, `content:`, `intent:`), BitTorrent `btih` validation (40-hex & 32-base32), mirror-aware normalization, order-preserving batch deduplication report, and exponential backoff curve with retryable HTTP status handling — covered by comprehensive JUnit tests (`TransferLinkValidatorTest`).
- **Coroutine-Backed `BatchTransferEngine` (`:core:ui`)**: Replaced one-shot batch pre-fetching with a stateful queue manager featuring configurable concurrency pool (`Semaphore`), true Pause/Resume gate, clean Cancellation, Exponential Backoff + per-request timeout, targeted **Retry Failed** & per-item **Retry**, live bytes transferred & speed estimate, deduplication summary badges, and seamless integration into `TorrentClientDispatchModal`.
- **Centralized `ExternalLinkDispatcher` (`:core:ui`)**: Unified single/batch link validation, sanitization, URI encoding, and a guaranteed 3-tier fallback chain (`Direct App / Platform Intent -> External Browser -> Auto-Clipboard Copy + Clear Guidance Toast`) returning typed `DispatchOutcome` results and recording activity automatically.
- **Full-Featured Image Lightbox (`AnimePosterImage`)**: Upgraded `ImageGalleryLightboxDialog` so single-tap toggles chrome toolbar cleanly (explicit Close & BackHandler dismiss), added **Save Image to Gallery (`MediaStore.Images`)**, **Image Info panel** (dimensions, host, index, Copy URL), loading spinner, explicit **Error Fallback with Retry & Open in Browser**, and keyboard Left/Right/Escape support for tablets/desktops.
- **Embedded Web Portal Error Recovery (`NyaaWebPortalScreen`)**: Added `onReceivedError` and `onReceivedHttpError` handling with a sleek native recovery overlay (**Retry**, **Switch Mirror**, **Open in External Browser**), safe `intent://` / non-HTTP URL handoff through `ExternalLinkDispatcher`, `overscroll-behavior-x: none` horizontal lock, and `BidiFormatter` isolation on hostnames/URLs.
- **RTL, Bidi & Design Token Architecture (`DesignTokens`, `BidiFormatter`, `AppShell`, 11 Core Screens)**: Added documented `AppZIndex` layering scale and `AppTouchTarget` tokens, expanded `BidiFormatter` (`formatUrl`, `formatSize`, `formatSwarm`, `formatHash`), migrated deprecated directional icons to `Icons.AutoMirrored.Filled.*` across core screens, and added `Role.Tab` + `zIndex` on `PrecisionDockedBottomBar`.
- **Real Telemetry & Complete Secondary Theme Sweep**: Created persistent `AppActivityLogStore` powering live `HistoryScreen` & `NotificationsScreen`, replaced hardcoded mocks in `DiagnosticsScreen` with real `StatFs` storage stats, installed client discovery, live OkHttp mirror latency ping, and redacted report export, wired real `StatFs` + `NyaaFlow` export/cache breakdown & cleanup into `StorageScreen`, wired `SearchUiEvent.SaveAsPreset` to persisted `UserCollectionsStore` presets, and swept 12 remaining hardcoded-dark secondary screens (`DownloadDetailsScreen`, `ProfileManagementScreen`, `ProfileDetailScreen`, `RuleListScreen`, `RuleBuilderScreen`, `RuleHistoryScreen`, `RuleSimulationDialog`, `CollectionsScreen`, `CollectionDetailScreen`, `WatchlistScreen`, `AutomationSettingsScreen`, `ReviewQueueScreen`) to reactive `AniFlowTheme.colors`.

---

## [4.0.0] - 2026-12-20

### Flagship Cinema UI/UX, Full Arabic/English Localization, Animated Dock, Swipe Lightbox, Real App Icons & Full-App Theme Sweep
- **Refined Obsidian Cinema Palette & Daylight Parity (`Color.kt` + `AppBrokerPreferences` + `AniDesignSystem`)**: Deepened OLED Obsidian surfaces (`#090B12` canvas, `#121622` cards, `#181D2D` elevated, `#283049` hairline borders), replaced harsh neon hero slabs with subtle accent-tinted deep tonal hero surfaces + crisp text contrast across all 5 palettes (`MidnightIndigo` now default for fresh installs), and verified high contrast on `BentoHeroCard` badges & actions in both Obsidian Dark and Daylight modes.
- **Full Arabic & English Localization (`values/strings.xml` + `values-ar/strings.xml`)**: Localized primary headers, bottom tabs (`التحميلات` / `Relay`), Spotlight, Trending & Series, quick actions, Relay modal tabs & targets, Live Web Portal controls, and More groups cleanly for both RTL Arabic and LTR English.
- **Animated Dual-Icon Docked Bottom Bar (`ScreenRoutes` + `AppShell`)**: Added distinct Filled/Outlined tab icons, animated expanding active pill width (`56dp`), gentle icon scale animation, and crisp inset reservation with zero overlap against content or WebView footers.
- **Full-Bleed Backdrop Spotlight Pager (`HomeScreen`)**: Upgraded Home's hero into a swipeable `HorizontalPager` showcasing the top 5 seeded anime with atmospheric poster backdrops, multi-stop contrast scrims, HD `2:3` poster previews, live sync timer pill, 1-tap `Relay` / `Inspect` / `Favorite heart`, and animated pill page indicator dots.
- **Multi-Image Swipe + Pinch-Zoom Lightbox (`AnimePosterImage` + `NyaaWebPortalScreen`)**: Built `ImageGalleryLightboxDialog` using `HorizontalPager` with per-page pinch-to-zoom (`1x–4x`), pan clamping, double-tap toggle, automatic pager lock while zoomed, `1 / N` counter, and Share / Open Image buttons. Wired seamlessly from both `ReleaseDetailScreen` screenshot carousels AND Live Web Portal descriptions via `onPreviewImageGallery`, plus a **Scroll to Top** quick pill and `max-height: 460px` image containment.
- **Real App Icons & Automatic `.torrent` Pairing in Relay Hub (`TorrentClientDispatchModal` + `DownloadsViewModel` + `DownloadTaskCard`)**: Rendered real installed Android downloader app icons directly inside the Relay modal target chips (via `PackageManager.getApplicationIcon`), added a `Reset` queue button, added `2:3` anime posters and `resolveTorrentUrlOrNull` support to `DownloadTaskCard`, and derived relative `/download/<id>.torrent` URLs automatically from `releaseId` inside `DownloadsViewModel`.
- **Secondary Screen Theme Sweep**: Replaced hardcoded dark colors (`DarkBackground`, `DarkSurface`, `TextPrimary`, `AcidLime`, `InkOnAccent`) with reactive `AniFlowTheme.colors` across `DownloadHistoryScreen`, `DownloadStatisticsScreen`, `AutomationDashboardScreen`, `SearchHistoryScreen`, and `BatchDetailScreen` (and verified `DiagnosticsScreen`, `StorageScreen`, `HistoryScreen`, and `NotificationsScreen` are fully reactive).

---

## [3.1.0] - 2026-12-20

### Root-Cause Bug Fixes: Instant Posters, Crash-Free IME Search, Universal Multi-Download Relay & Cohesive Anime-First UI/UX
- **Fixed AniList Batch HTTP 404 Poster Delay (`AnimeArtworkRepository` + `AnimeTitleCleaner` + `AnimePosterImage`)**: Replaced top-level `Media(search: ...)` batch aliases (which caused AniList to HTTP-404 the entire 15-item batch when even one title missed!) with `Page(page: 1, perPage: 1) { media(...) }`, guaranteeing HTTP 200 partial hits for every batch. Unified `prefetchTitles` with `inFlight` to eliminate duplicate requests, added compact `cardPosterUrl` (`large` cover ~4× faster on cards, `extraLarge` on Detail & Lightbox), upgraded `nyaaflow_artwork_cache_v4`, stripped audio/channel tokens (`AAC2.0`, `DDP5.1`, `NF`, `SUBFRENCH`, `MULTI`), and added `extractAlternativeTitles` (Latin slash segments & parenthetical romaji fallbacks).
- **Bulletproof Search on Spacebar / IME / Bad Rows (`AndroidManifest` + `SearchViewModel` + `SearchScreen` + `NyaaProvider` + `SearchRepositoryImpl`)**: Added `android:windowSoftInputMode="adjustResize"`, decoupled `SearchScreen`'s `OutlinedTextField` into an IME-safe `localQuery` with `querySyncToken` (never fighting composing spans on spacebar), migrated `SearchViewModel` to atomic `_uiState.update { ... }` with `CoroutineExceptionHandler`, wrapped Flow collection & history calls safely, and guarded per-item DTO/domain mapping in `NyaaProvider` and `SearchRepositoryImpl` with `runCatching`.
- **Universal Multi-Download Relay Overhaul (`TorrentClientBridge` + `TorrentClientDispatchModal` + `DownloadsScreen`)**: Added `resolveTorrentUrlOrNull` so relative `/download/<id>.torrent` links work in `DownloadsScreen` batch saves and `SearchScreen` relays (fixing `"0 READY"`). Attached `clipData` directly to `Intent.createChooser` for Android 11–15 System Picker URI grants, enabled 1-tap `Send All .torrents Together` under **Any App**, added `sendMultiLinksTextToApp` (clean `ACTION_SEND` `text/plain` + clipboard + app launch fallback), auto-selected Tab 1 for clipboard batch downloaders (`1DM+`, `ADM`, `FDM`, `PikPak`, `Thunder`), and guarded `Auto-Next on Return` with `waitingForExternalReturn` + **Skip / Pause** controls.
- **Live Web Portal Semantic DOM (`NyaaWebPortalScreen`)**: Switched row enhancement to semantic cell detection (`a[href*="/view/"]`, `a[href^="magnet:"]`, category badge) with index fallback so `/user/` and mirror tables align cleanly, normalized lazy `data-src` images, and intercepted wrapped `<a><img></a>` taps directly into `ImageZoomLightboxDialog`.
- **Anime-First UI/UX & Full Cross-Screen Integration (`AniFlowNavHost` + `HomeScreen` + `SearchScreen` + `SearchResultRow` + `EpisodeBatchSelectionSheet` + `MoreScreen`)**: Streamlined Home into a cinematic **Spotlight Hero**, slim utility strip (`Search / Portal / Paste / Relay`), **Personal Shortcuts** (`Favs`, pinned uploaders, saved searches), unified **Trending & Series** 2:3 poster rail, and live **Staged ✓** / **1-tap Favorite heart** indicators across Home & Search. Added Saved Search chips & pinned uploaders inside Search, MAL rating/episodes/synopsis strip inside `EpisodeBatchSelectionSheet`, `highRes` cover rendering on `ReleaseDetailScreen`, and live counts in a streamlined 2-group `MoreScreen`.

---

## [3.0.0] - 2026-12-20

### Complete UI/UX, Web Portal, Poster Engine & Universal High-Speed Batch Relay Architecture
- **Docked Precision Bottom Navigation Bar & Zero-Ghosting Navigation (`AppShell` + `AniFlowNavHost`)**: Replaced the overlapping floating capsule dock with a crisp full-width docked bottom bar inside `Scaffold.bottomBar` with exact inset reservation (zero hidden footers, zero colliding selection trays), live Relay count badge on the tab icon, concise Arabic/English labels (`Portal` / `البوابة`), and `EnterTransition.None` / `ExitTransition.None` + opaque canvas eliminating WebView ghosting during tab switches.
- **Refined Multi-Theme Color Tokens & Shared Chrome (`Color.kt` + `AniDesignSystem.kt`)**: Added semantic surface/container tokens (`surfaceContainer`, `surfaceHigh`, `surfaceMuted`, `trustedContainer/onTrustedContainer`, `remakeContainer/onRemakeContainer`, `pastelCardA/B` with WCAG AA+ ink tokens across all 5 palettes in Obsidian Dark & Crisp Daylight), introduced unified `AniScreenHeader` and shimmer `AniSkeletonList` (eliminating dead black loading flashes), and replaced hardcoded dark colors across `DownloadDetailScreen` and `Components`.
- **Re-Engineered Nyaa Live Web Portal (`NyaaWebPortalScreen`)**: Switched to true mobile layout viewport (`useWideViewPort = false` + Mobile Chrome UA), slimmed header chrome to a 52dp bar + 36dp quick-filter strip (reclaiming >75dp), added `MutationObserver` + high-specificity CSS overriding Bootstrap neon-green/red trusted/remake rows cleanly, properly scaled category badges and responsive `/view/` images, wired `onPreviewImage` into our native Pinch-to-Zoom Lightbox, and prevented WebView ghosting via `View.INVISIBLE` on dispose.
- **Universal High-Speed Batch Relay Engine (`TorrentClientBridge` + `TorrentClientDispatchModal` + `AndroidManifest`)**: Expanded `<queries>` and dynamic package discovery to support ALL installed torrent and download managers (plus a virtual **Any App / System Picker** target), upgraded `.torrent` fetching with **Hedged Mirror Racing** (`1500ms` hedge across mirrors), centralized mirror-aware URL resolution (removing hardcoded `nyaa.si` fallbacks across screens), added automatic parallel pre-fetching on modal open, clean comment-free `.txt` batch stream + clipboard dispatch (`1DM+`, `ADM`, `FDM`, `PikPak`), **Auto-Next on Return** foreground relay (`LifecycleEventObserver` `ON_RESUME` + cancellable pause countdown) for single-intent torrent apps (`Flud`, `LibreTorrent`, `BiglyBT`, `μTorrent`, etc.), Watch-Folder `.torrent` saving without re-downloads, and `.zip` torrent pack export.
- **Batched Poster Engine, Dedicated Coil Cache & Pinch-to-Zoom Lightbox (`NyaaFlowImageLoader` + `AnimeArtworkRepository` + `AnimePosterImage` + `AnimeTitleCleaner`)**: Added shared `ImageLoader` (25% RAM + 120MB persistent disk cache), 65ms coalescing AniList GraphQL batching (up to 10 titles per HTTP call avoiding 429s), season-aware cover matching (`extractSeasonAwareQuery`), adaptive portrait/landscape image fitting (never cropping wide banners), interactive pinch-to-zoom (`1x–4x`) + double-tap lightbox, and horizontal `ScreenshotGalleryRow` on `ReleaseDetailScreen`.
- **Compact Above-the-Fold Home & Unified Screens**: Replaced Home's tall hero/pastel stack with a compact live status & quick-action strip so anime releases appear immediately above the fold, wired artwork prefetching on Home & Search, and docked multi-select action trays cleanly across Home, Search, and Live Portal.
- **Crash-Free Live Search & Instant Typing**: Fixed `LazyColumn` duplicate key crash between `SearchSuggestionsView` suggestions & history, re-threw `CancellationException` inside `SearchReleasesCoordinatorUseCase` and `SearchRepositoryImpl`, added safe SQLite FTS query sanitization, stopped wiping active results when typing spaces, and deduplicated results/history entries.
- **0ms Warm Poster Cache & Downsampled Coil Decoding**: Warmed cached AniList/MAL covers into RAM on `AniFlowApplication` startup (`warmUpFromDisk`), added synchronous `peekMemory` initialization in `AnimePosterImage` to eliminate shimmer flicker, accelerated parallel GraphQL prefetch batches (15 titles per POST + `20ms` window), and downsampled thumbnails to `320×480` for silky scrolling.
- **2-Tab Universal Multi-Download Relay**: Separated conflicting `EXTRA_TEXT` / `EXTRA_STREAM` intents into `copyLinksAndOpenApp` and clean comment-free `saveAndShareCleanBatchTextFile`, and added a crisp `Direct Relay (Auto)` / `All-at-Once Batch` tab switcher inside `TorrentClientDispatchModal`.
- **Anime Cloud / Slayer Spotlight & End-to-End Feature Integration**: Added **Trending Spotlight** 2:3 poster carousel on Home, persisted `UserCollectionsStore` linking Release Detail Favorites & Pinned Uploaders directly into `FavoritesScreen`, wired **Save Search** bookmarking into theme-reactive `SavedSearchScreen` with instant **Run Now** back into Search, and added quick actions to Relay Hub's empty state.

---

## [2.4.0] - 2026-12-19

### Full Engineering Overhaul: High-Speed Batch Relay, AniList+MAL Covers, Responsive WebView & Precision Dock
- **High-Speed Parallel Batch Relay (`TorrentClientBridge` + `TorrentClientDispatchModal` + `RemoteServerRelay`)**: Added dual-payload `RelayDispatchItem` preserving both magnet & `.torrent` links, fast mirror health caching (`fastestHealthyOrigin`), SHA-256 disk `.torrent` verification cache (`0ms` instant replay), 6x parallel pre-fetch & verification (`prepareAllTorrentsForBatch` & parallel `batchDownloadTorrentFiles`), bencode `infoHash` magnet synthesis, verified `.torrent` multipart uploads to qBittorrent WebUI & Aria2 RPC, `1DM+/ADM/FDM` smart batch+clipboard dispatch, and honest Foreground 1-Tap Stepper queue progression immune to Android 10–16 background launch drops.
- **AniList GraphQL + MyAnimeList Cover Cascade & 2:3 Poster Sizing**: Upgraded `AnimeArtworkRepository` to resolve crisp portrait posters via AniList GraphQL primary search + paced Jikan v4 fallback (never caching `429`/network transient failures to disk), refined `AnimeTitleCleaner`, added shimmer loading & tap-to-zoom full-cover lightbox in `AnimePosterImage` (`ReleaseDetailScreen`), and standardized authentic `2:3` poster proportions across Home, Search, and Detail screens.
- **Responsive Mobile Nyaa Portal Overhaul (`NyaaWebPortalScreen`)**: Dynamically injects mobile/desktop `<meta name="viewport">` tags, enforces `max-width: 100%` across images, embeds, code blocks, and nested tables, stacks `/view/` detail rows cleanly on phones, clears page footers cleanly above the floating dock, expands the search/URL input to full row width while editing, and automatically hides the dock on deep-linked portal pages.
- **Symmetric Frosted Bottom Dock & Uncluttered Headers (`AppShell` + Home + Relay Hub)**: Replaced variable-width dock tabs with a balanced 5-slot symmetric frosted capsule (`Home`, `Search`, `Nyaa`, `Relay`, `More`) with smooth pill highlights and compact badge, moved Home's mirror switcher into the clickable subtitle pill, and consolidated Relay Hub secondary tools into an overflow menu.
- **Theme Contrast & Daylight Refinement (`Color.kt` + `AniDesignSystem.kt`)**: Added dimensional linear gradients to `BentoHeroCard` and sharpened Obsidian Dark + Alabaster Daylight surface contrast across all 5 palettes.

---

## [2.3.0] - 2026-12-18

### Multi-Palette Theme Studio, MAL Poster Artwork, Adaptive Mobile Portal & GitHub Updater
- **Multi-Palette Theme Studio & True Daylight Mode**: Added 5 curated accent palettes (`ObsidianLime`, `MidnightIndigo`, `SakuraRose`, `EmeraldMint`, `CrimsonCyber`) with `System / Light / Dark` mode reactive across every screen, card, sheet, and modal, plus a quick Day/Night toggle in the Home top bar.
- **Redesigned Animated Floating Capsule Dock**: Spring-animated active pill capsule with subtle hairline border, soft elevation, and full Light/Dark harmony inside `AppShell`.
- **MyAnimeList (Jikan API v4) + Nyaa Poster Artwork & 3 Display Modes**: Added `AnimeTitleCleaner` release-title sanitizer and 2-tier cached `AnimeArtworkRepository` fetching MAL posters & synopses (with Nyaa description fallback), switchable `PosterCards`, `PosterGrid` (2-column gallery), and `CompactList` modes in Home & Search, plus an editorial poster hero and MAL synopsis card on Release Detail.
- **Adaptive Mobile Live Portal (`NyaaWebPortalScreen`)**: Live theme-matched Light/Dark + accent CSS skin, quick filter chips (`All Anime`, `Eng-Sub`, `Raw`, `Trusted`, `Top Seeded`), responsive `/view/` detail layout, and touch-friendly pagination.
- **GitHub Releases Update Checker**: Added automatic startup check and manual check in Settings & About against `ahmedabbas358/Nyaa-App` backed by `SemVerComparator`, an in-app update banner, and a release-notes dialog with direct APK download.
- **Developer Profile Section**: Added Ahmed Abbas developer profile card in About & More with GitHub avatar and direct GitHub Profile, Repository, and LinkedIn links.

---

## [2.2.0] - 2026-12-18

### Full Edge-to-Edge, Live Portal Mobile Cards & External Relay Architecture
- **Unified Edge-to-Edge Insets (`LocalBottomBarPadding`)**: Dynamic system `navigationBars` + dock height clearance provided cleanly across `AppShell` and all top-level screens (`Home`, `Search`, `Nyaa`, `Relay`, `More`), plus matching light/dark `SystemBarStyle` edge-to-edge configuration in `MainActivity`.
- **Interactive Portal Search & CSS Mobile Cards (`NyaaWebPortalScreen`)**: Added inline expandable Search/URL bar directly inside the portal header, hid Nyaa's redundant Bootstrap navbar, and transformed Nyaa's cramped desktop table into responsive Obsidian Bento cards (`tr.success`/`tr.danger` styled cleanly, wrapping release titles, pill swarm stats, `+ Stage` & `⚡ Relay` 1-tap row buttons, and `Clear ✕` batch bar).
- **Capability-Aware Foreground External Relay (`TorrentClientBridge` + `TorrentClientDispatchModal`)**: Launches external clients from foreground `Activity` context (preventing Android 12–16 background-launch drops), inspects `PackageManager` per-app capabilities (`magnet:`, `.torrent`, `ACTION_SEND_MULTIPLE`), performs synchronous `.torrent` verification with progress feedback before dismissal, adds a `Choose Other App (System)` escape hatch excluding NyaaFlow, and uses a foreground 1-Tap Stepper fallback when apps only accept sequential links.
- **Home & Search UX Upgrade**: Removed desktop `Ctrl+K` hint and 6 interval chips from the Home hero, replaced the duplicate vertical group list with a horizontal multi-series carousel, added Home active Mirror switcher & multi-select batch relay bar, and built a dedicated comfortable Search bar with active-filter indicator dot.

---

## [2.1.0] - 2026-12-18

### Engineering Overhaul & UX Fixes
- **Header & Floating Dock Ergonomics**: Eliminated double `statusBars` insets inside `AppShell`, auto-hid the floating dock when the soft keyboard is visible, added a smooth Obsidian bottom scrim, and upgraded the selected dock item into an expanded labelled Lavender capsule (`Home`, `Search`, `Nyaa`, `Relay`, `More`).
- **Live Nyaa Portal Overhaul**: Added persistent Activity-scoped `NyaaWebViewPool` for instant tab switching without reload or black screens, eliminated white flashes via immediate `#0E0E11` surface + `onPageCommitVisible` dark CSS injection, fixed unreadable bright green/red Nyaa rows, introduced `Mobile Fit` responsive CSS wrapping + 1-tap `⚡ Relay` row buttons, and moved controls into a horizontally scrollable `LazyRow`.
- **Reliable External Client & Remote Server Relay**: Prevented self-looping in Android's chooser (`EXTRA_EXCLUDE_COMPONENTS`), added explicit `grantUriPermission` + `ClipData` for multi-`.torrent` `ACTION_SEND_MULTIPLE`, added single-intent batch text relay for 1DM/ADM/FDM, expanded client detection (TorrDroid, FrostWire, PikPak, 1DM Lite), made `TorrentClientDispatchModal` vertically scrollable with `✓ Sent` item states, and added real `aria2.getVersion` / qBittorrent `/api/v2/app/version` checks.
- **Search, Relay Hub & More Polish**: Defaulted Search to direct release cards with 1-tap `Relay` & `+ Stage` actions, skipped faux single-item season wrappers in `AnimeReleaseGrouper`, used dynamic mirror URLs, streamlined `MoreScreen`, and improved disabled button legibility in `ImportLinkScreen`.

---

## [2.0.0] - 2026-12-18

### Added & Changed
- **NyaaFlow Rebrand & Brand Assets**: New Obsidian + Acid Lime + Soft Lavender app icon and banner under `docs/images/`.
- **Multi-Download External Relay Broker**: Removed synthetic/fake internal torrent transfer simulation; built `TorrentClientDispatchModal`, `TorrentClientBridge`, and `RemoteServerRelay` for dispatching single & multi-episode batches to **1DM/1DM+**, **ADM**, **FDM**, **Flud**, **LibreTorrent**, **BiglyBT**, **Aria2App**, **Aria2 JSON-RPC**, and **qBittorrent WebUI v2**.
- **Pure Kotlin Bencode Metadata Parser**: Added `TorrentMetadataParser` & `MagnetBuilder` to verify `.torrent` payloads (rejecting DDoS-Guard HTML pages), inspect file trees, and enrich magnet URIs.
- **Interactive Cookie-Synced Live Nyaa Portal**: Built `NyaaWebPortalScreen` with `NyaaSessionCookieStore` syncing DDoS-Guard cookies between WebView and OkHttp, Obsidian dark skin toggle, mirror switcher (`nyaa.si`, `nyaa.land`, `nyaa.iss.one`), JS-injected multi-select checkboxes + floating Acid-Lime `"Relay All"` bar.
- **Full Nyaa.si Search, `/user/<name>` & Enriched Release View**: Wired all Nyaa categories (`0_0`–`6_0`), trust filters (`No Filter`, `No Remakes`, `Trusted`), sorts (`Date`, `Seeders`, `Completed`, `Size` + Asc/Desc), pagination, pairwise HTML detail parsing (fixing shared `File size:` + `Completed:` row), `.torrent-file-list` parsing, and `#comments`.
- **Bento Obsidian + Acid Lime + Soft Lavender UI Overhaul**: Redesigned `AppShell` with the **Floating White Capsule Bottom Navigation Dock**, Acid-Lime hero Bento cards, pastel quick-action cards, pure-white active filter pills, and multi-select batch relay bars across Search, Season Batch Picker, and Relay Hub.
- **Release Bug Fixes**: Fixed Room foreign-key crashes during release save & queue staging, eliminated ViewModel recreation on navigation recomposition (`remember(releaseId)`), fixed duplicate collector leak in `HomeViewModel`, fixed `rel-` URL prefix 404s, registered missing `DownloadStatistics`/`DownloadHistory` routes, and fixed unreadable white text on Acid-Lime controls.

---

## [1.0.0] - 2026-10-03

### Added
- **Core Architecture**: Full Clean Architecture multi-module foundation across `:domain`, `:core:*`, `:provider:*`, `:download:*`, and `:feature:*`.
- **Nyaa Discovery Engine**: Real-time anime discovery, AST query compilation, category filtering, and sorting.
- **Release Intelligence**: Smart release title parsing, confidence scoring, season/episode mapping, and release grouping.
- **Smart Selection**: User download profiles, audio/subtitle preferences, resolution/codec ranking, and automatic tie-breaking.
- **Download Planner & Orchestrator**: Atomic storage space reservation, duplicate prevention, and download task scheduling.
- **Dual Runtime Engines**: HTTP chunked multi-connection engine and BitTorrent runtime abstraction.
- **Storage & Library Engine**: Automatic folder routing, atomic file moving, media verification, and metadata indexing.
- **Control Plane & Automation**: Declarative boolean rule engine, automation loop protection, and cooldown management.
- **Full Localization**: English and Arabic (RTL) support with bidirectional Unicode formatting isolation.
- **Production Hardening**: Path traversal prevention, log redactor for secrets, circuit breaker for network reliability, and crash recovery.
- **Release Engineering**: Automated GitHub Actions CI/CD workflows, release signing configuration, and artifact validation scripts.
- **Zero Fake Data & Truthful Integration**: Completely eliminated synthetic anime entries, mock uploaders, static storage/progress figures, and dead-end buttons. Built pure empty state recovery (`AniEmptyState`) throughout the UI.

