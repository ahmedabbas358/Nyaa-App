# Changelog

All notable changes to this project will be documented in this file.
The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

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

