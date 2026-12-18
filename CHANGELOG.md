# Changelog

All notable changes to this project will be documented in this file.
The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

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

