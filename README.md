<p align="center">
  <img src="docs/images/banner.png" alt="NyaaFlow Banner" width="100%" />
</p>

<p align="center">
  <img src="docs/images/app-icon.png" alt="NyaaFlow Icon" width="88" />
</p>

# NyaaFlow (v2.0.0)

> **High-Craft Nyaa.si Browser, Interactive Live Portal & Multi-Download External Relay Broker for Android.**

[![CI](https://github.com/ahmedabbas358/Nyaa-App/actions/workflows/ci.yml/badge.svg)](https://github.com/ahmedabbas358/Nyaa-App/actions/workflows/ci.yml)
[![Release](https://github.com/ahmedabbas358/Nyaa-App/actions/workflows/release.yml/badge.svg)](https://github.com/ahmedabbas358/Nyaa-App/actions/workflows/release.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.0.21-purple.svg)](https://kotlinlang.org)
[![Android Min SDK](https://img.shields.io/badge/Min%20SDK-26%20%28Android%208.0%29-green.svg)](https://developer.android.com)

*Repository: [ahmedabbas358/Nyaa-App](https://github.com/ahmedabbas358/Nyaa-App)*  
*Application Package: `com.aniflow.app`*

---

## Overview

**NyaaFlow** brings the full power of **nyaa.si** (and mirror failover domains) into an **Obsidian + Electric Acid Lime + Soft Lavender Bento** Android experience — paired with a true **Multi-Download External Relay Broker**.

Instead of bloating your phone with a heavy internal P2P daemon, NyaaFlow lets you discover, group episodes, inspect `.torrent` file trees, deduplicate batches, and relay **single releases or 100+ selected links cleanly** to your favorite external downloader or self-hosted server:

* **Android Torrent & Download Apps**: 1DM / 1DM+, ADM, FDM, Flud, LibreTorrent, BiglyBT, μTorrent, Aria2App
* **Verified Multi-`.torrent` Bundles**: Pure Kotlin bencode verification (`TorrentMetadataParser`) rejecting DDoS-Guard HTML pages + `ACTION_SEND_MULTIPLE` handoff
* **Self-Hosted Remote Servers**: Direct **Aria2 JSON-RPC** (`system.multicall`) & **qBittorrent WebUI v2** batch relay
* **Live Interactive Nyaa Web Portal**: Full cookie-synced WebView (`NyaaSessionCookieStore`) with Obsidian skin CSS, mirror switcher, and JS-injected checkboxes directly on `nyaa.si` search tables

---

## Key Capabilities

- [x] **Full Nyaa.si Discovery & Filters**: All categories (`0_0`–`6_0`), trust filters (`No Filter`, `No Remakes`, `Trusted Only`), sorting (`Date`, `Seeders`, `Completed`, `Size` + Asc/Desc), `/user/<uploader>` browsing, and pagination.
- [x] **Live Release Details & File Tree**: Enriched scraping for release descriptions, info links, InfoHash copy, `.torrent-file-list` tree, on-demand `.torrent` bencode inspection, and `#comments`.
- [x] **Smart Season Grouping & Batch Sheet**: Groups multi-episode anime releases automatically with **Best/Ep** deduplicator, resolution pills, invert selection, and range selection.
- [x] **Global Multi-Select Relay**: Check multiple search results or Nyaa Live Portal table rows and relay all of them in one flow, stage them into the **Relay Hub**, or save verified `.torrent` files.
- [x] **Multi-Link Batch Import & Android Share Target**: Paste multiple magnets, `.torrent` URLs, `nyaa.si/view/...` links, or 40-char hex InfoHashes — or share directly from Chrome/Firefox into NyaaFlow.
- [x] **Floating White Capsule Dock & Bilingual UI**: English + Arabic (RTL) localization and Obsidian Dark / Clean Light / System themes.

---

## 📐 Architecture & Module Structure

AniFlow strictly enforces **Clean Architecture** with unidirectional data flow:
$$\text{UI / Composable} \longrightarrow \text{ViewModel} \longrightarrow \text{Use Case} \longrightarrow \text{Domain Contract} \longrightarrow \text{Repository} \longrightarrow \text{Infrastructure}$$

```text
Nyaa-App/
├── app/                  # Application composition root, Navigation & AppShell
├── build-logic/          # Gradle convention plugins (Composite build)
├── core/
│   ├── common/           # Pure utilities, typed IDs, PathSanitizer
│   ├── ui/               # AniDesignSystem, DesignTokens, Theme, and Previews
│   ├── database/         # Room Database, DAOs, Entities, TypeConverters
│   ├── logging/          # SecureLogger with automatic LogRedactor
│   ├── network/          # OkHttp, RequestLimiter, ProviderCircuitBreaker
│   └── storage/          # Scoped storage & SAF management
├── domain/               # Pure Kotlin/JVM business domain (Zero Android imports)
├── data/                 # Repository implementations & caching
├── provider/
│   ├── core/             # Provider interfaces & SearchCoordinator
│   └── nyaa/             # Nyaa adapter, HTTP client, HTML/RSS parsers
├── download/
│   ├── core/             # State machine, queue, scheduler, reservation manager
│   ├── http/             # Chunked multi-connection HTTP engine
│   ├── torrent/          # Torrent runtime engine abstraction
│   └── service/          # Android foreground execution service
├── platform/             # Scoped notifications, sharing, Media3 player
├── feature/              # Presentation modules (Home, Search, Downloads, Library, etc.)
└── testing/              # Regression, fuzz, chaos, and acceptance test suites
```

---

## 🛠️ Build & Installation Instructions

### Prerequisites
- **JDK 17** (Eclipse Temurin 17 recommended)
- **Android SDK**: Build Tools `35.0.0`, Platform SDK `35`, Min SDK `26` (Android 8.0+)
- **Gradle**: Wrapper provided (`8.9+`)

### Build Commands
```bash
# Clone the repository
git clone https://github.com/ahmedabbas358/Nyaa-App.git
cd Nyaa-App

# Run unit tests
./gradlew test                  # Linux / macOS
.\gradlew.bat test              # Windows

# Run architecture & quality gate checks
./scripts/check.sh              # Linux / macOS
.\scripts\check.ps1             # Windows

# Assemble Debug APK
./gradlew assembleDebug

# Assemble Signed Production Release
./scripts/build-release.sh      # Linux / macOS
.\scripts\build-release.ps1     # Windows
```

---

## 📦 Official Release & Verification

Production release binaries are published under [Releases](https://github.com/ahmedabbas358/Nyaa-App/releases):
* `AniFlow-v1.0.0.apk`: Standalone application installer
* `AniFlow-v1.0.0.aab`: Android App Bundle for store distribution
* `AniFlow-v1.0.0.apk.sha256`: SHA-256 integrity checksum

To verify an APK before sideloading:
```bash
sha256sum -c AniFlow-v1.0.0.apk.sha256
```

---

## 🔒 Privacy & Permissions

* **100% Local-First**: Search history, quality profiles, watch progress, and library metadata remain strictly on your device.
* **No Cloud Telemetry**: Zero analytics trackers, advertising SDKs, or background telemetry.
* **Storage Access Framework (SAF)**: AniFlow requests access only to user-selected media folders.
* **Foreground Service**: Used exclusively while downloading to prevent OS termination.

---

## ⚠️ Third-Party Provider & Content Disclaimer

* **External Provider Notice**: AniFlow is a client software tool that interfaces with user-specified third-party providers (such as Nyaa.si). The authors of AniFlow do not host, operate, control, or own any external indexing providers or torrent swarms.
* **Content Disclaimer**: AniFlow does not distribute or bundle copyrighted media. Users are solely responsible for ensuring that their downloading and media consumption activities comply with applicable laws in their jurisdiction.

---

## 🤝 Contributing

Contributions are welcome! Please read:
* [Contributing Guidelines](CONTRIBUTING.md)
* [Code of Conduct](CODE_OF_CONDUCT.md)
* [Security Policy](SECURITY.md)
* [Release Operations Guide](docs/release.md)

---

## 📄 License

AniFlow is licensed under the [MIT License](LICENSE).  
Third-party notices and licenses are documented in [THIRD-PARTY-NOTICES](THIRD-PARTY-NOTICES).

