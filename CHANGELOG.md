# Changelog

All notable changes to this project will be documented in this file.
The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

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

