<div align="center">

<img src="app/src/main/res/drawable/ic_aether_monogram_mark.png" alt="AetherFiles Logo" width="104" style="border-radius: 24px;" />

# AetherFiles

### *Expressive Crystal, Zero-Knowledge Android File Manager*

A local-first, ad-free Jetpack Compose file manager styled with **Liquid Glass**, **Frosted Glass**, and **Material 3 Expressive (M3E)** physics (**Haze** real-time backdrop blur, cached AGSL `RuntimeShader` caustics, buoyant spatial springs, a floating detached pill dock, and bridged **Lumo UI** primitives). Built with hardware-backed **AES-256-GCM Vault** security (PIN-wrapped keys, Decoy mode, staged auto-seal, and portable `.aethervault` / AES-256 `.zip` sharing), independent **per-protocol folder scoping**, resumable **ECDH `AETHER_E2EE_V3` LAN transfers**, **SFTP &amp; WebDAV two-way sync** with SSH key management and zero-knowledge Vault backup, **DLNA/UPnP folder hierarchies**, and APK metadata inspection across phones, foldables, and tablets.

<p>
  <img src="https://img.shields.io/badge/Platform-Android%207.0%2B%20(API%2024--36)-235b67?style=for-the-badge&logo=android&logoColor=white" alt="Android API 24-36" />
  <img src="https://img.shields.io/badge/Kotlin-2.4.21-162429?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin 2.4.21" />
  <img src="https://img.shields.io/badge/Jetpack%20Compose-Material%203%20%2B%20Lumo%20UI-cbeae2?style=for-the-badge&logo=jetpackcompose&logoColor=162429" alt="Jetpack Compose M3 + Lumo UI" />
  <img src="https://img.shields.io/badge/Crypto-AES--256--GCM%20%2B%20ECDH%20P--256-f7a894?style=for-the-badge&logo=letsencrypt&logoColor=162429" alt="AES-256-GCM + ECDH P-256" />
  <img src="https://img.shields.io/badge/Storage-Room%20%2B%20SAF%20%2B%20Glance-e2dcfa?style=for-the-badge" alt="Room + SAF + Glance" />
  <img src="https://img.shields.io/badge/Ads%20%26%20Trackers-Zero-1f5460?style=for-the-badge" alt="Zero Ads and Trackers" />
</p>

[Highlights](#highlights) | [Encryption &amp; Protocols](#encryption--protocol-architecture) | [Design](#design-philosophy) | [Architecture](#architecture) | [Tech Stack](#tech-stack) | [Getting Started](#getting-started) | [Testing](#testing) | [Permissions](#permissions--privacy)

</div>

---

## Highlights

<table>
  <tr>
    <td width="50%" valign="top">
      <h3>Multi-Source Explorer &amp; Instant Indexing</h3>
      <ul>
        <li><b>Unified Source Picker:</b> Browse All Indexed, App Workspace, Internal Shared Memory, SAF External Drives (SD/USB OTG), and mounted SFTP / WebDAV endpoints.</li>
        <li><b>Instant Cold Start &amp; Two-Phase Scan:</b> Renders cached homescreen snapshots immediately via <code>HomeScreenSnapshotCache</code>, diffs visible items first (<code>rescanHomescreenDiff</code>), then lazily walks remaining storage in the background (<code>passiveScanRemainingStorage</code>).</li>
        <li><b>Drag-to-Reorder Custom Folder Pins:</b> Long-press and drag custom folder shortcuts in the Files hub (<code>Reorderable</code>) with order persisted via DataStore (<code>pinnedFolderOrder</code>).</li>
        <li><b>Batch Selection &amp; Multi-File Share:</b> Multi-select files in list or grid mode to share single items (via the Secure Share sheet) or multi-file batches (<code>ACTION_SEND_MULTIPLE</code>), tag, organize, compress to ZIP, or delete.</li>
        <li><b>APK Inspection &amp; Native Installer:</b> Reads package ID, label, icon, version, and SDK targets via <code>ApkMetadataHelper</code> and launches Android's native Package Installer.</li>
      </ul>
    </td>
    <td width="50%" valign="top">
      <h3>Zero-Knowledge Vault &amp; Safe Sharing</h3>
      <ul>
        <li><b>Dual-Tier Encryption:</b> Hardware Android Keystore (<code>AEF1</code>) or PIN-wrapped 256-bit DEKs via 120,000-round PBKDF2-HMAC-SHA256 (<code>AEF3</code>), unlocked by PIN or <code>BiometricPrompt</code>.</li>
        <li><b>Plausible-Deniability Decoy Mode &amp; Hardening:</b> Secondary Decoy PIN opens an isolated vault scope (<code>vault_decoy</code>), paired with <code>FLAG_SECURE</code> screenshot blocking and instant background auto-lock timers.</li>
        <li><b>Staged Auto-Seal Promotion:</b> Incoming LAN files routed to a locked PIN-protected Vault are immediately sealed using hardware Keystore (<code>AEF1</code>) and atomically promoted into the active <code>AEF3</code> scope on the next real Vault unlock (hidden in Decoy mode).</li>
        <li><b>Portable Containers &amp; Built-In Decoder:</b> Share a temporary readable copy or export password-locked <b><code>.aethervault</code></b> (<code>AEF2</code>) or <b>AES-256 <code>.zip</code></b> (Zip4j) archives, with incoming <code>ACTION_VIEW</code> decoding built in.</li>
      </ul>
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <h3>Per-Protocol Scoping, LAN E2EE V3, SFTP/WebDAV &amp; DLNA</h3>
      <ul>
        <li><b>Independent Per-Protocol Folder Scoping:</b> Assign <code>All Eligible</code>, <code>Selected Folders</code>, or <code>Single Folder</code> independently across DLNA, LAN E2EE, and every SFTP/WebDAV mount (supports Workspace, Device, Custom Folders, and persistable SAF trees with reconnect badges).</li>
        <li><b>Resumable LAN E2EE (<code>AETHER_E2EE_V3</code>):</b> Ephemeral ECDH P-256 + HKDF-SHA256 transfers with 4-digit SAS Match Code or QR pairing (<code>aetherlan://v2</code>), byte-offset resume checkpoints, configurable inbox routing, Trusted Peers management, and optional auto-seal to Vault (<code>V2</code>/<code>V1</code> backward-compatible).</li>
        <li><b>SFTP &amp; WebDAV Two-Way Sync + SSH Keys:</b> Interactive subfolder browsing, folder creation, entry details, in-app ECDSA P-256 / RSA-2048 / RSA-4096 SSH key generation &amp; validation (<code>SshKeyManager</code>), hash-first two-way sync (<code>TwoWaySyncEngine</code>) with configurable direction and conflict policy (<code>±2s</code> clock-skew tolerance), and zero-knowledge UUID Vault backup.</li>
        <li><b>DLNA / UPnP Folder Hierarchy:</b> Foreground media server (<code>DlnaMediaService</code> + <code>DlnaContentBuilder</code>) serving deterministic <code>container:&lt;hash&gt;</code> hierarchies with independent video/audio/image filters, custom server naming, and notification controls.</li>
      </ul>
    </td>
    <td width="50%" valign="top">
      <h3>Previews, Analytics, Help Center &amp; Glance Widget</h3>
      <ul>
        <li><b>Zoomable Previews &amp; Media:</b> Reactive preview sheet with <b>Telephoto</b> sub-sampled pinch/double-tap fullscreen image viewer, Audio/Video playback, PDF/DOCX/Markdown reader, APK metadata preview, and ZIP/RAR engine.</li>
        <li><b>Dashboard Telemetry &amp; Shimmer Skeletons:</b> Interactive <b>Vico (<code>compose-m3</code>)</b> dual-series Read/Write MB/s charts with touch-to-scrub tooltips, fragmentation gauge, duplicate cleaner, and window-coordinated <b>Compose Shimmer</b> loading skeletons.</li>
        <li><b>Theme-Synced Glance Widget:</b> Configurable home-screen widget adapting to the active theme preset, dark/light mode, and custom colors, opening an inline mini file-details view with thumbnail preview and quick actions.</li>
        <li><b>Onboarding, Legal Notice &amp; Help Center:</b> Swipeable walkthrough culminating in a versioned <b>EULA &amp; Privacy Notice</b> gate, plus contextual Lumo <code>?</code> tooltips and searchable Help Center.</li>
      </ul>
    </td>
  </tr>
</table>

---

## Encryption &amp; Protocol Architecture

| Mechanism | Scope | Specification |
| :--- | :--- | :--- |
| **Vault Device Key (`AEF1`)** | Vault files without PIN lock &amp; locked-Vault LAN staging | Android Keystore AES-256-GCM hardware key, 64 KB chunked stream + encrypted metadata sidecar |
| **PIN-Wrapped Vault (`AEF3`)** | PIN / Biometric &amp; Decoy Vault scopes | Random 256-bit DEK wrapped via `PBKDF2WithHmacSHA256` (120,000 rounds); Decoy PIN routes to isolated `vault_decoy` scope |
| **Portable Export (`AEF2` / ZIP)** | Password-locked shares &amp; zero-knowledge remote Vault backups | Custom `.aethervault` (`PBKDF2` + AES-256-GCM 64 KB chunks) or `Zip4j` AES-256 `.zip`; remote backups use randomized UUID filenames |
| **LAN E2EE (`AETHER_E2EE_V3`)** | Wi-Fi P2P transfers (One-Tap SAS &amp; QR Mode) | Ephemeral **ECDH `secp256r1`**, **HKDF-SHA256** (RFC 5869) transcript-bound session key, AES-256-GCM chunks, disk-rehashed SHA-256 resume checkpoints (`V2` &amp; `V1` fallback supported) |
| **SFTP / WebDAV Sync** | Remote mounts &amp; background `WorkManager` sync | JSch SSH key auth (`ECDSA P-256`, `RSA 2048/4096`) or Keystore-sealed passwords; hash-first `TwoWaySyncEngine` supporting `Two-Way`, `Upload Only`, and `Download Only` with `Keep Newer (±2s)`, `Prefer Local`, `Prefer Remote`, or `Skip Conflicts` |
| **DLNA ContentDirectory:1** | Smart TV &amp; local UPnP streaming | Deterministic `container:<hash>` ObjectIDs, independent media-type filters (`video` / `audio` / `images`), Vault exclusion, and custom server name |

> **Zero-Ad Local-First Architecture:** AetherFiles contains **no advertising SDKs, no tracking identifiers, no consent popups, and no analytics beacons**. All indexing, previews, keys, and preferences remain on your device or the servers you explicitly configure.

---

## Design Philosophy

AetherFiles pairs **Liquid Glass**, **Frosted Glass**, and **Material 3 Expressive (M3E)** typography (**Plus Jakarta Sans** headings, **Inter** body text) across 6 recalibrated light/dark presets (`Expressive Crystal`, `Sage & Charcoal`, `Slate Cobalt`, `Editorial Red`, `Terracotta Peach`, and `System Dynamic`) and 6-slot live custom color overrides, while respecting system `reducedMotion` and `reducedTransparency` preferences:

| Token | Value | Role |
| :--- | :---: | :--- |
| **Sky Mist** | `#E8F3F8` | Primary daylight canvas &amp; ambient caustic gradient |
| **Crystal Mint** | `#CBEAE2` | Primary pastel highlight &amp; caustic glow |
| **Soft Lavender** | `#E2DCFA` | Secondary chromatic accent &amp; caustic highlight |
| **Pastel Coral** | `#F7A894` | Warm highlight accent for telemetry &amp; badges |
| **Crystal Teal / Ink** | `#1F5460` / `#132025` | High-contrast interactive CTAs &amp; WCAG `>= 4.5:1` typography |

- **Two-Tier M3E Spring Physics (`ui/theme/DesignTokens.kt`):** Separates buoyant underdamped **Spatial Springs** (dock pill glide, morphing radii, drawer collapse, press scale) from critically damped **Effects Springs** (opacity, tint, specular shimmer stability), paired with `CrystalRadii`, `CrystalSpacing`, and `wcagContrastRatio`.
- **High-FPS Liquid Glass &amp; Cached AGSL Shaders (`ui/theme/Modifiers.kt` &amp; `ui/components/LiquidGlass.kt`):** Combines real-time **Haze** backdrop blur (`LocalHazeState`) with cached Android 13+ AGSL `RuntimeShader` specular highlights, shared card brushes/shapes, draw-phase animations, debounced search filtering, and fast-path timestamp/category lookups to keep list scrolling and tab transitions smooth.
- **Bridged Lumo UI (`ui/lumo/`):** Active Lumo primitives (`Accordion`, `OTPTextField`, `Slider`, `Surface`, `Switch`, `Tooltip`) are bridged directly into `AetherFilesTheme` through `ProvideCrystalLumoTokens` (`LumoCrystalBridge.kt`).
- **Adaptive Form Factors:** Switches cleanly between the floating detached pill dock on compact phones and a docked Liquid Glass `NavigationRail` on foldables and tablets (`WindowWidthSizeClass`).

---

## Architecture

Built in **100% Kotlin** using **MVVM**, **Kotlin Coroutines &amp; StateFlow**, **Room (KSP)**, and **Navigation Compose** (`@Serializable` type-safe routes):

```mermaid
flowchart LR
    UI["Jetpack Compose UI<br/>(Files / Vault / Connect / Dashboard / Studio / Onboarding)"] --> VM["AetherViewModel<br/>(StateFlow &amp; Coroutines)"]
    UI --> Lumo["Expressive Crystal + Bridged Lumo UI<br/>(Haze / Cached AGSL Shaders / Shimmer / Telephoto / Vico / Reorderable)"]
    VM --> Repo["FileRepository<br/>(Two-Phase Scan / SAF / Vault &amp; Staging Promotion / Archives)"]
    VM --> Sync["TwoWaySyncEngine &amp; CloudSyncWorker<br/>(Hash-First Sync / Vault UUID Backup)"]
    VM --> Net["Connectivity Layer<br/>(SFTP &amp; SSH Keys / WebDAV / LAN E2EE V3 / DLNA)"]
    Repo --> Room["Room + KSP<br/>(Files / Vault / Sync Ledger / Resume Checkpoints)"]
    Sync --> Room
    Sync --> Net
    Repo --> Crypto["CryptoManager<br/>(Keystore AES-256-GCM / PBKDF2 / ECDH + HKDF)"]
    Net --> Crypto
    VM --> Prefs["DataStore &amp; Snapshot Cache<br/>(Protocol Scopes / Pinned Order / Trusted Peers / Theme)"]
```

### Project Structure

```text
app/src/main/java/com/example/
├── MainActivity.kt                  # Edge-to-edge shell, LocalHazeState, floating pill dock / NavRail & APK Installer
├── AetherFilesApp.kt                # Application singleton, dependencies, LAN inbox/auto-seal router & WorkManager setup
├── data/
│   ├── archive/                     # ZIP compression/AES-ZIP (Zip4j) & RAR extraction (Junrar)
│   ├── db/                          # Room database (v5), entities, sync ledger, resume checkpoints & atomic DAO
│   ├── media/                       # Low-memory Coil thumbnail fetcher (images/video/audio/PDF)
│   ├── mime/                        # MIME resolver, category classifier & ApkMetadataHelper
│   ├── prefs/                       # DataStore prefs, ProtocolScopeConfig / FolderScopeResolver & HomeScreenSnapshotCache
│   └── repo/                        # Two-phase indexer, I/O benchmark, Vault, Decoy, staging promotion & SAF bridge
├── network/
│   ├── RemoteStorageService.kt      # SFTP (JSch) & WebDAV (OkHttp PROPFIND/PUT/GET/MKCOL) remote client
│   ├── SshKeyManager.kt             # Cross-API (24–36) ECDSA P-256 & RSA 2048/4096 SSH key generation & validation
│   ├── LanTransferManager.kt        # NSD + MulticastLock, resumable ECDH V3 (SAS & QR) & V2/V1 LAN socket engine
│   ├── DlnaContentBuilder.kt        # Deterministic UPnP ContentDirectory:1 hierarchy & DIDL-Lite XML formatter
│   └── DlnaMediaService.kt          # Foreground DLNA/SSDP home media server with media filters & controls
├── security/                        # Keystore AES-256-GCM, PBKDF2 DEK wrap, ECDH P-256 & HKDF-SHA256
├── sync/
│   ├── TwoWaySyncEngine.kt          # Hash-first two-way sync, ±2s clock-skew tolerance & UUID Vault backup engine
│   └── CloudSyncWorker.kt           # WorkManager periodic & on-demand SFTP/WebDAV background sync worker
├── ui/
│   ├── AetherViewModel.kt           # Reactive workspace state, scoping, SSH keys, Vault/Decoy & network operations
│   ├── components/                  # LiquidGlass, LoadingSkeletons, FastScrollSlider, HelpCenterAndTooltips,
│   │                                # LanE2eeSection, LanQrAndPairingComponents, ProtocolScopeDialogs,
│   │                                # SshKeyAndSyncDialogs, SecureShareSheet, EncryptedUnlockDialog,
│   │                                # VaultAuthComponents, FileComponents & MediaAndDocPreview
│   ├── lumo/                        # Active Lumo UI primitives (Accordion, OTPTextField, Slider, Surface, Switch, Tooltip)
│   ├── screens/                     # FilesDashboard, Vault, ConnectSync, Dashboard, WorkspaceSettings,
│   │                                # OnboardingAndLegalScreen, CloudSyncTutorial & ThemeCustomizerOverlay
│   └── theme/                       # Expressive Crystal Color.kt, Type.kt, DesignTokens.kt, Theme.kt & Modifiers.kt
└── widget/                          # Theme-synced Jetpack Glance widget with inline mini file-details view
```

---

## Tech Stack

| Layer | Libraries &amp; APIs |
| :--- | :--- |
| **UI, Glass &amp; Motion** | Jetpack Compose BOM `2024.09.00`, Material 3, Window Size Class, Navigation Compose `2.8.9`, Lumo UI Plugin `1.2.5` (`com.nomanr:composables:1.1.1`), Haze `1.5.4`, Compose Shimmer `1.3.2`, Reorderable `2.4.3`, Telephoto `0.14.0`, Vico `compose-m3` `2.0.1`, Coil `2.7.0` |
| **Persistence &amp; Prefs** | Room `2.7.0` (KSP), Preferences DataStore `1.1.7`, DocumentFile `1.0.1` |
| **Background &amp; Widgets** | WorkManager `2.10.0`, Jetpack Glance `1.1.1` (Material 3 AppWidget) |
| **Security &amp; Crypto** | Android Keystore (`AES/GCM/NoPadding`), ECDH (`secp256r1`), HKDF-SHA256, `PBKDF2WithHmacSHA256`, Jetpack Biometric `1.1.0` |
| **QR &amp; Camera** | CameraX `1.5.0` (`camera2`, `core`, `lifecycle`, `view`), ZXing Core `3.5.3` |
| **Networking &amp; Archives** | OkHttp `4.10.0`, JSch `0.2.21` (SFTP &amp; SSH keys), Zip4j `2.11.6`, Junrar `7.5.5` |
| **Build &amp; Testing** | AGP `9.1.1`, Kotlin `2.4.21`, KSP `2.3.14`, Kotlinx Serialization `1.8.0`, JUnit 4, Robolectric `4.16.1` |

---

## Getting Started

### Prerequisites
- **Android Studio** (AGP `9.1.1` / JDK `11`+)
- **Android SDK 36** (`minSdk 24`, `targetSdk 36`)

### Build &amp; Run

```bash
# Clone the repository
git clone https://github.com/TrigerDottot/aetherfiles.git
cd aetherfiles

# Build debug APK
./gradlew :app:assembleDebug

# Run all 14 JVM & Robolectric test suites
./gradlew :app:testDebugUnitTest
```

> **Zero-Config Build:** No external API keys, ad IDs, or cloud account credentials are required to build or run AetherFiles. To regenerate or add Lumo UI primitives, see `lumo.properties` (`./gradlew lumo --no-configuration-cache`).

---

## Testing

The project includes **54 unit and Robolectric tests across 14 suites** covering security, networking, database migrations, scoping, widget rendering, and performance benchmarks:

| Suite | Coverage |
| :--- | :--- |
| `AetherMigration4To5Test` | Room database schema migration from v4 to v5 |
| `AetherWidgetTest` | Theme-synced Glance widget configuration &amp; state |
| `FolderNavigationAndTokensTest` | Navigation routes, M3E design tokens, Lumo bridge, pins &amp; UI helpers |
| `FolderScopeResolverAndDlnaTest` | Independent folder scoping &amp; DLNA `ContentDirectory:1` hierarchy |
| `HomeSnapshotAndPerfTest` | Cold-start snapshot caching &amp; two-phase storage indexing |
| `LanE2eeAndQrProtocolTest` | ECDH P-256 / HKDF-SHA256 pairing, `aetherlan://v2` QR URIs, legal gate &amp; Trusted Peers |
| `LanTransferResumeTest` | Resumable `AETHER_E2EE_V3` transfer checkpoints &amp; EOF verification |
| `PerformanceBenchmarkAndDebugTest` | Backend indexing, scoping, DLNA catalog &amp; LAN loopback microbenchmarks |
| `SshKeyManagerTest` | Cross-API ECDSA P-256 &amp; RSA SSH key generation and PEM/OpenSSH validation |
| `TwoWaySyncEngineTest` | Hash-first two-way sync, `±2s` clock-skew tolerance &amp; conflict policies |
| `UxFrameAndLatencyBenchmarkTest` | Compose binding, formatting, search debounce &amp; frame-budget benchmarks |
| `VaultLifecycleAndPromotionTest` | Locked-Vault `AEF1` staging &amp; atomic promotion to `AEF3` on real unlock |
| `VaultSecurityAndArchiveTest` | `AEF1`/`AEF2`/`AEF3` encryption, Decoy isolation &amp; Zip4j AES-256 archives |
| `ExampleRobolectricTest` | Core Robolectric environment smoke check |

---

## Permissions &amp; Privacy

AetherFiles requests permissions transparently via an in-app rundown and just-in-time runtime prompts, with **zero advertising or tracking permissions**:

- `MANAGE_EXTERNAL_STORAGE` *(API 30+)* / `READ_EXTERNAL_STORAGE` &amp; `WRITE_EXTERNAL_STORAGE` *(API 24–29)* — Optional full-device file exploration, archive extraction, and folder picking outside the app workspace.
- `REQUEST_INSTALL_PACKAGES` — Launches Android's native Package Installer when the user explicitly taps **Install APK** inside an `.apk` preview.
- `CAMERA` *(runtime only, hardware optional `required="false"`)* — Requested only when opening the LAN QR Code Scanner for `aetherlan://v2` invite codes.
- `USE_BIOMETRIC` — Optional fingerprint/face unlock for the AES-256 Vault and Decoy Vault.
- `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`, `CHANGE_WIFI_MULTICAST_STATE` — SFTP &amp; WebDAV remote mounts, mDNS peer discovery (`MulticastLock`), LAN E2EE transfers, and DLNA SSDP discovery.
- `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC` &amp; `FOREGROUND_SERVICE_MEDIA_PLAYBACK` — Reliable background SFTP/WebDAV sync (`WorkManager`) and DLNA streaming (`DlnaMediaService`).
- `POST_NOTIFICATIONS` *(API 33+)* — Sync progress and DLNA server foreground notifications.

---

<div align="center">

Built with **Kotlin** &amp; **Jetpack Compose** for **Expressive Crystal Zero-Knowledge** Android Storage

</div>
