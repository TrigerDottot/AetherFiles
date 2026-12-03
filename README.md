<div align="center">

<img src="app/src/main/res/drawable/ic_aether_logo_1796207876310.jpg" alt="AetherFiles Logo" width="112" style="border-radius: 24px;" />

# AetherFiles

### *Sophisticated, Playful, Hardware-Encrypted Android File Manager*

A modern Jetpack Compose file manager blending **Liquid Glass** translucency, hardware-backed **AES-256-GCM Vault** security, incremental Room indexing, multi-source exploration, and local/cloud network sync — engineered for low-memory speed and adaptive tablets, foldables, and phones.

<p>
  <img src="https://img.shields.io/badge/Platform-Android%207.0%2B%20(API%2024--36)-ca0013?style=for-the-badge&logo=android&logoColor=white" alt="Android API 24-36" />
  <img src="https://img.shields.io/badge/Kotlin-2.4.21-171e19?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin 2.4.21" />
  <img src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-b7c6c2?style=for-the-badge&logo=jetpackcompose&logoColor=171e19" alt="Jetpack Compose M3" />
  <img src="https://img.shields.io/badge/Encryption-AES--256--GCM-ca0013?style=for-the-badge&logo=letsencrypt&logoColor=white" alt="AES-256-GCM" />
  <img src="https://img.shields.io/badge/Storage-Room%20%2B%20SAF%20%2B%20Glance-171e19?style=for-the-badge" alt="Room + SAF + Glance" />
</p>

[Features](#-highlights) | [Design Language](#-design-philosophy) | [Architecture](#-architecture) | [Tech Stack](#-tech-stack) | [Getting Started](#-getting-started) | [Permissions](#-permissions--system-integration)

</div>

---

## Highlights

<table>
  <tr>
    <td width="50%" valign="top">
      <h3>🗂️ Multi-Source Explorer &amp; Persistent Indexing</h3>
      <ul>
        <li><b>Unified Source Picker</b> across All Indexed, App Workspace, Internal Shared Memory, SAF External Drives (SD/USB OTG), and linked Cloud endpoints.</li>
        <li><b>Incremental Room Indexing</b> skips unchanged files via timestamp + byte-size diffs and updates atomically with zero empty-list flicker.</li>
        <li><b>System File Picker Provider</b> handles <code>GET_CONTENT</code>, <code>OPEN_DOCUMENT</code>, and <code>PICK</code> intents with MIME filtering and multi-select support.</li>
        <li><b>Custom Folders &amp; Color Tags</b> supporting both virtual collections and linked device/SAF directories.</li>
      </ul>
    </td>
    <td width="50%" valign="top">
      <h3>🔐 Hardware-Backed AES-256-GCM Vault</h3>
      <ul>
        <li><b>True Move Semantics</b> encrypts files with Android Keystore keys and cleanly removes plaintexts (or restores original directory &amp; tags on decrypt).</li>
        <li><b>Biometric &amp; PIN Gate</b> via <code>androidx.biometric.BiometricPrompt</code> and salted passcode locking.</li>
        <li><b>Encrypted Metadata Sidecars</b> preserve original display names, paths, MIME types, and SHA-256 checksums off the public index.</li>
        <li><b>One-Tap Integrity Check</b> with selectable SHA-256 hashes and instant clipboard copy inside file details.</li>
      </ul>
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <h3>🎬 Built-In Media, Docs &amp; Archive Studio</h3>
      <ul>
        <li><b>Audio &amp; Video Mini Players</b> embedded directly inside the file details sheet.</li>
        <li><b>Lightweight Document Reader</b> for PDF, DOCX, Markdown, code files, and plain text.</li>
        <li><b>Full Reactive Image Viewer</b> with uncropped scaling, zoom, and low-memory Coil thumbnails.</li>
        <li><b>ZIP &amp; RAR Engine</b> with archive inspection, passwordless extraction, and configurable ZIP compression levels.</li>
      </ul>
    </td>
    <td width="50%" valign="top">
      <h3>🌐 Cloud, LAN E2EE &amp; DLNA Streaming</h3>
      <ul>
        <li><b>Remote Protocols</b> for SFTP (JSch), WebDAV, Google Drive, OneDrive, and iCloud Drive with background <code>WorkManager</code> sync.</li>
        <li><b>Peer-to-Peer LAN Transfer</b> featuring local NSD/mDNS discovery, PIN pairing, and end-to-end encrypted socket streams.</li>
        <li><b>DLNA Media Server</b> foreground service streams local music, video, and photos across your home Wi-Fi.</li>
        <li><b>Storage Health Dashboard</b> with live read/write I/O speed charts, fragmentation gauges, duplicate finder, and Glance home widgets.</li>
      </ul>
    </td>
  </tr>
</table>

---

## 🎨 Design Philosophy

AetherFiles pairs **Liquid Glass** translucent cards with a high-contrast **"Sophisticated Playful"** design system built on **Nunito** typography (weights 400–900) and full light/dark system responsiveness:

| Token | Value | Role |
| :--- | :---: | :--- |
| **Charcoal** | `#171E19` | Primary ink & deep dark-mode canvas |
| **Vibrant Red** | `#CA0013` | High-impact primary CTAs & active accents |
| **Gray-Green** | `#B7C6C2` | Hairline 1px glass borders & metadata labels |
| **Frost White** | `#F3F6FA` | Crisp frosted daylight surface background |
| **Pure White** | `#FFFFFF` | Elevated cards & light-mode contrast surfaces |

- **Geometry & Depth:** `40.dp` outer glass cards, `24.dp` nested tiles, subtle large-spread elevation shadows, and `250ms` ease-in/out screen transitions.
- **Adaptive Form Factors:** Dynamically switches between bottom `NavigationBar` on compact phones and side `NavigationRail` on foldables & tablets (`WindowWidthSizeClass`), with true edge-to-edge immersive status bar behavior.
- **Custom Gestures & Studio:** Configurable left/right swipe gestures (Star/Unstar with do/undo, Quick Tag toggle, Move to Vault), customizable accent palettes, glass intensity, module toggles, and Glance home-screen widget sources.

---

## 🏗️ Architecture

Built cleanly in **100% Kotlin** using **MVVM**, **Kotlin Coroutines & StateFlow**, **Room (KSP)**, and **Navigation Compose** (`@Serializable` type-safe routes):

```mermaid
flowchart LR
    UI["Jetpack Compose UI<br/>(Files / Vault / Connect / Dashboard / Studio)"] --> VM["AetherViewModel<br/>(StateFlow &amp; Coroutines)"]
    VM --> Repo["FileRepository<br/>(Incremental Diff / SAF / Archives / Defrag)"]
    VM --> Net["Connectivity Layer<br/>(SFTP / WebDAV / Cloud / LAN / DLNA)"]
    Repo --> Room["Room + KSP<br/>(Indexed Files / Tags / Folders / Sync Logs)"]
    Repo --> Crypto["CryptoManager<br/>(Android Keystore AES-256-GCM)"]
    VM --> Prefs["DataStore Preferences<br/>&amp; Glance Home Widget"]
```

### Project Structure

```text
app/src/main/java/com/example/
├── MainActivity.kt                  # Edge-to-edge shell, adaptive NavRail/Bar, System File Picker
├── AetherFilesApp.kt                # Application singleton & dependency wiring
├── data/
│   ├── archive/                     # ZIP compression/extraction & RAR inspection (Junrar)
│   ├── db/                          # Room database, entities, cross-refs & atomic sync DAO
│   ├── media/                       # Low-memory Coil thumbnail fetcher (images/video/audio/PDF)
│   ├── mime/                        # MIME type resolver & file category classifier
│   ├── prefs/                       # DataStore workspace, theme, gesture & widget settings
│   └── repo/                        # Incremental scanner, I/O benchmark, Vault & SAF bridge
├── network/
│   ├── RemoteStorageService.kt      # SFTP (JSch), WebDAV & cloud drive client abstractions
│   ├── LanTransferManager.kt        # NSD peer discovery & encrypted LAN socket transfer
│   └── DlnaMediaService.kt          # Foreground DLNA/SSDP home media server
├── security/                        # Hardware Keystore AES-256-GCM cipher & SHA-256 hashing
├── sync/                            # WorkManager periodic & on-demand background sync worker
├── ui/
│   ├── AetherViewModel.kt           # Central reactive state, directory browser & batch ops
│   ├── components/                  # LiquidGlass cards, swipe rows, audio/video/doc previews
│   ├── screens/                     # Files, Vault, Connect, Dashboard & Studio screens
│   └── theme/                       # Nunito typography, adaptive ColorSchemes & Glass tokens
└── widget/                          # Jetpack Glance configurable home-screen file widget
```

---

## 🛠️ Tech Stack

| Layer | Libraries &amp; APIs |
| :--- | :--- |
| **UI &amp; Navigation** | Jetpack Compose BOM `2024.09.00`, Material 3, Material3 Window Size Class, Navigation Compose `2.8.9`, Coil `2.7.0` |
| **Persistence &amp; Prefs** | Room `2.7.0` (KSP), Preferences DataStore `1.1.7`, DocumentFile `1.0.1` |
| **Background &amp; Widgets** | WorkManager `2.10.0`, Jetpack Glance `1.1.1` (Material 3 AppWidget) |
| **Security** | Android Keystore (`AES/GCM/NoPadding`), Jetpack Biometric `1.1.0` |
| **Networking &amp; Archives** | OkHttp `4.10.0`, Retrofit `2.12.0`, Moshi `1.15.2`, JSch `0.2.21` (SFTP), Junrar `7.5.5` |
| **Build Toolchain** | AGP `9.1.1`, Kotlin `2.4.21`, KSP `2.3.14`, Kotlinx Serialization `1.8.0` |

---

## 🚀 Getting Started

### Prerequisites
- **Android Studio** (AGP `9.1.1` / JDK `11`+)
- **Android SDK 36** (`minSdk 24`, `targetSdk 36`)

### Build &amp; Run

```bash
# Clone the repository
git clone https://github.com/<your-username>/aetherfiles.git
cd aetherfiles

# Build debug APK
./gradlew :app:assembleDebug

# Run local JVM & Robolectric tests
./gradlew :app:testDebugUnitTest
```

> **Note:** Configure optional API secrets in `.env` (see `.env.example`) handled by the Secrets Gradle Plugin — do not commit credentials to source control.

---

## 🔒 Permissions &amp; System Integration

AetherFiles requests permissions transparently via an in-app onboarding rundown and runtime prompts only when needed:

- `MANAGE_EXTERNAL_STORAGE` *(API 30+)* / `READ_EXTERNAL_STORAGE` &amp; `WRITE_EXTERNAL_STORAGE` *(API 24–29)* — Full-device file exploration, organization, and deletion outside app workspace.
- `USE_BIOMETRIC` — Optional fingerprint/face unlock for the AES-256 Vault.
- `INTERNET`, `ACCESS_WIFI_STATE`, `CHANGE_WIFI_MULTICAST_STATE` — Cloud sync, SFTP/WebDAV, peer-to-peer LAN transfers, and DLNA SSDP discovery.
- `FOREGROUND_SERVICE_DATA_SYNC` &amp; `FOREGROUND_SERVICE_MEDIA_PLAYBACK` — Reliable background cloud sync (`WorkManager`) and DLNA streaming (`DlnaMediaService`).
- `POST_NOTIFICATIONS` — Sync &amp; media server status notifications.

---

<div align="center">

Built with **Kotlin** &amp; **Jetpack Compose** for **Liquid Glass** Android Storage

</div>
