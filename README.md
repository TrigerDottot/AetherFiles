<div align="center">

<img src="app/src/main/res/drawable/ic_aether_monogram_mark.png" alt="AetherFiles Logo" width="104" style="border-radius: 24px;" />

# AetherFiles

### *Expressive Crystal, Zero-Knowledge Android File Manager*

A modern Jetpack Compose file manager styled with **High-Refraction Liquid Glass**, **Frosted Glass**, and **Material 3 Expressive (M3E)** physics (**Haze** real-time backdrop blur, AGSL `RuntimeShader` specular caustics, buoyant spatial springs, a floating detached pill dock, and bridged **Lumo UI** primitives), hardware-backed **AES-256-GCM Vault** security (PIN-wrapped keys, Decoy mode, and portable `.aethervault` / AES-256 `.zip` sharing), plug-and-play **ECDH LAN E2EE** (one-tap SAS Match Code + QR pairing), **SFTP & WebDAV** remote mounts with optional client-side E2EE, DLNA streaming, and APK metadata inspection — engineered for fast cold starts across phones, foldables, and tablets.

<p>
  <img src="https://img.shields.io/badge/Platform-Android%207.0%2B%20(API%2024--36)-235b67?style=for-the-badge&logo=android&logoColor=white" alt="Android API 24-36" />
  <img src="https://img.shields.io/badge/Kotlin-2.4.21-162429?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin 2.4.21" />
  <img src="https://img.shields.io/badge/Jetpack%20Compose-Material%203%20%2B%20Lumo%20UI-cbeae2?style=for-the-badge&logo=jetpackcompose&logoColor=162429" alt="Jetpack Compose M3 + Lumo UI" />
  <img src="https://img.shields.io/badge/Crypto-AES--256--GCM%20%2B%20ECDH%20P--256-f7a894?style=for-the-badge&logo=letsencrypt&logoColor=162429" alt="AES-256-GCM + ECDH P-256" />
  <img src="https://img.shields.io/badge/Storage-Room%20%2B%20SAF%20%2B%20Glance-e2dcfa?style=for-the-badge" alt="Room + SAF + Glance" />
</p>

[Highlights](#highlights) | [Encryption &amp; Pairing](#encryption--lan-e2ee-architecture) | [Design](#design-philosophy) | [Architecture](#architecture) | [Tech Stack](#tech-stack) | [Getting Started](#getting-started) | [Permissions](#permissions--privacy)

</div>

---

## ✨ Highlights

<table>
  <tr>
    <td width="50%" valign="top">
      <h3>🗂️ Multi-Source Explorer &amp; Instant Indexing</h3>
      <ul>
        <li><b>Unified Source Picker:</b> Browse All Indexed, App Workspace, Internal Shared Memory, SAF External Drives (SD/USB OTG), and mounted SFTP / WebDAV endpoints.</li>
        <li><b>Instant Cold Start &amp; Two-Phase Scan:</b> Renders cached homescreen snapshots immediately via <code>HomeScreenSnapshotCache</code>, diffs visible items first (<code>rescanHomescreenDiff</code>), then lazily walks remaining storage in the background (<code>passiveScanRemainingStorage</code>).</li>
        <li><b>Drag-to-Reorder Custom Folder Pins:</b> Long-press and drag custom folder shortcuts in the Files hub (<code>Reorderable</code>) with order persisted across launches via DataStore (<code>pinnedFolderOrder</code>).</li>
        <li><b>Batch Selection &amp; Multi-File Share:</b> Multi-select files in list or grid mode to share single items (via the Secure Share sheet) or multi-file batches (<code>ACTION_SEND_MULTIPLE</code>), tag, organize, compress to ZIP, or delete.</li>
        <li><b>APK Inspection &amp; Native Installer:</b> Scrapes package ID, app label, icon, version, and SDK targets via <code>ApkMetadataHelper</code> and launches Android's native Package Installer.</li>
      </ul>
    </td>
    <td width="50%" valign="top">
      <h3>🔐 Zero-Knowledge Vault &amp; Safe Sharing</h3>
      <ul>
        <li><b>Dual-Tier Encryption:</b> Hardware Android Keystore (<code>AEF1</code>) or PIN-wrapped 256-bit DEKs via 120k-round PBKDF2-HMAC-SHA256 (<code>AEF3</code>), unlocked by PIN or <code>BiometricPrompt</code>.</li>
        <li><b>Plausible-Deniability Decoy Mode &amp; Hardening:</b> Secondary Decoy PIN opens an isolated vault scope (<code>vault_decoy</code>), paired with <code>FLAG_SECURE</code> screenshot blocking and configurable auto-lock timers.</li>
        <li><b>Decrypted or Password-Locked Sharing:</b> Share a temporary readable copy or export a portable <b><code>.aethervault</code></b> (<code>AEF2</code>) or <b>AES-256 <code>.zip</code></b> (Zip4j) container.</li>
        <li><b>Built-In Portable Decoder:</b> Handles incoming <code>ACTION_VIEW</code> intents and unlocks received <code>.aethervault</code> / encrypted <code>.zip</code> files directly in the app.</li>
      </ul>
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <h3>📡 Plug-n-Play LAN E2EE, SFTP/WebDAV &amp; DLNA</h3>
      <ul>
        <li><b>Ephemeral ECDH P-256 + HKDF-SHA256 LAN Transfers:</b> Pair in one tap via a <b>4-digit SAS Match Code</b> Accept prompt (with Trusted Devices memory) or by scanning a receiver <b>QR code</b> (<code>aetherlan://v2</code>), with a segmented Lumo <b>OTP PIN</b> input for legacy fallback.</li>
        <li><b>Multi-File Streaming &amp; Integrity:</b> Transfers batches in encrypted 64 KB chunks with live progress/speed telemetry, cancellation, and SHA-256 verification.</li>
        <li><b>SFTP &amp; WebDAV Mounts with Client-Side E2EE:</b> Direct SFTP (JSch) and WebDAV (Nextcloud / ownCloud / NAS) mounts with Keystore-sealed credentials, optional pre-upload <code>.aethervault</code> sealing, WorkManager background sync, and built-in setup tutorials.</li>
        <li><b>DLNA Media Server:</b> Foreground UPnP/SSDP server (<code>DlnaMediaService</code>) with initializing status feedback to stream local audio, video, and photos to Smart TVs.</li>
      </ul>
    </td>
    <td width="50%" valign="top">
      <h3>🧭 Previews, Analytics, Help Center &amp; Glance Widget</h3>
      <ul>
        <li><b>Zoomable Previews &amp; Media:</b> Reactive preview sheet with <b>Telephoto</b> sub-sampled pinch/double-tap fullscreen image viewer, Audio/Video playback, PDF/DOCX/Markdown reader, APK metadata preview, and ZIP/RAR engine.</li>
        <li><b>Dashboard Telemetry &amp; Shimmer Skeletons:</b> Interactive <b>Vico (<code>compose-m3</code>)</b> dual-series Read/Write MB/s charts with touch-to-scrub tooltips, fragmentation gauge, duplicate cleaner, and window-coordinated <b>Compose Shimmer</b> loading skeletons.</li>
        <li><b>Interactive Theme-Synced Glance Widget:</b> Configurable home-screen widget adapting dynamically to the selected theme preset, dark/light mode, and custom colors, opening an inline responsive mini file-details view with thumbnail preview and Open / Rename / Share / Delete / Encrypt actions.</li>
        <li><b>Onboarding, Legal Gate &amp; Tooltips:</b> Swipeable 4-slide walkthrough culminating in a versioned <b>EULA, Privacy Policy &amp; Ad Consent (UMP)</b> gate, plus contextual Lumo <code>?</code> tooltips and searchable Help Center.</li>
      </ul>
    </td>
  </tr>
</table>

---

## 🔒 Encryption &amp; LAN E2EE Architecture

| Mechanism | Scope | Cryptographic Spec |
| :--- | :--- | :--- |
| **Vault Device Key (`AEF1`)** | Stored Vault files without PIN lock | Android Keystore AES-256-GCM hardware key, 64 KB chunked stream + encrypted metadata sidecar |
| **PIN-Wrapped Vault (`AEF3`)** | PIN / Biometric &amp; Decoy Vault scopes | Random 256-bit DEK wrapped via `PBKDF2WithHmacSHA256` (120,000 rounds); Decoy PIN routes to isolated `vault_decoy` scope |
| **Portable Export (`AEF2` / ZIP)** | Password-locked Shares &amp; Remote E2EE uploads | Custom `.aethervault` (`PBKDF2` + AES-256-GCM 64 KB chunks) or standard `Zip4j` AES-256 encrypted `.zip` |
| **Plug-n-Play LAN (`AETHER_E2EE_V2`)** | Wi-Fi P2P transfers (One-Tap SAS &amp; QR Mode) | Ephemeral **ECDH `secp256r1`**, **HKDF-SHA256** (RFC 5869) transcript-bound session key, AES-256-GCM chunks, SHA-256 EOF check (plus legacy 6-digit OTP PIN `V1` fallback) |

> **Ad-Free Privacy Zones:** AdMob banners and native cards (consent-managed via Google UMP) appear only in general browsing screens (Files, Connect, Dashboard) and are **strictly suppressed** inside the Encrypted Vault, File Previews, Share Sheet, Theme Studio, and Welcome Tour.

---

## 🎨 Design Philosophy

AetherFiles pairs **High-Refraction Liquid Glass**, **Frosted Glass**, and **Material 3 Expressive (M3E)** typography (**Plus Jakarta Sans** headings at weight `600`, **Inter** body text at `400`/`500`) across 6 recalibrated light/dark presets (`Expressive Crystal`, `Sage & Charcoal`, `Slate Cobalt`, `Editorial Red`, `Terracotta Peach`, and `System Dynamic`) and 6-slot live custom color overrides, while respecting system `reducedMotion` and `reducedTransparency` preferences:

| Token | Value | Role |
| :--- | :---: | :--- |
| **Sky Mist** | `#E8F3F8` | Primary daylight canvas &amp; ambient caustic gradient |
| **Crystal Mint** | `#CBEAE2` | Primary pastel highlight &amp; caustic glow |
| **Soft Lavender** | `#E2DCFA` | Secondary chromatic accent &amp; caustic highlight |
| **Pastel Coral** | `#F7A894` | Warm highlight accent for telemetry &amp; badges |
| **Crystal Teal / Ink** | `#1F5460` / `#132025` | High-contrast interactive CTAs &amp; WCAG `>= 4.5:1` typography |

- **Two-Tier M3E Spring Physics (`ui/theme/DesignTokens.kt`):** Separates buoyant underdamped **Spatial Springs** (for detached dock pill sliding, morphing corner radii, drawer collapse, and press scale) from strictly critically damped **Effects Springs** (for opacity, tint, and specular shimmer stability), paired with `CrystalRadii`, `CrystalSpacing`, and `wcagContrastRatio`.
- **Liquid Glass Chrome &amp; AGSL Shaders (`ui/theme/Modifiers.kt` &amp; `ui/components/LiquidGlass.kt`):** `HeroGlassCard` and `crystalFloatingChrome` combine real-time **Haze** backdrop blur (`LocalHazeState`, `crystalHazeSource`, `crystalHazeBackdrop`) with Android 13+ AGSL `RuntimeShader` specular highlights and Fresnel glass rims, framing the floating detached pill dock above scrolling content while keeping data rows on high-contrast `ContentSurfaceCard` surfaces.
- **Bridged Lumo UI (`ui/lumo/`):** Active Lumo primitives (`Accordion`, `OTPTextField`, `Slider`, `Surface`, `Switch`, `Tooltip`) are bridged directly into `AetherFilesTheme` through `ProvideCrystalLumoTokens` (`LumoCrystalBridge.kt`).
- **Adaptive Form Factors:** Dynamically switches between the floating detached pill dock on compact phones and a docked Liquid Glass `NavigationRail` on foldables &amp; tablets (`WindowWidthSizeClass`).

---

## 🏗️ Architecture

Built in **100% Kotlin** using **MVVM**, **Kotlin Coroutines &amp; StateFlow**, **Room (KSP)**, and **Navigation Compose** (`@Serializable` type-safe routes):

```mermaid
flowchart LR
    UI["Jetpack Compose UI<br/>(Files / Vault / Connect / Dashboard / Studio / Onboarding)"] --> VM["AetherViewModel<br/>(StateFlow &amp; Coroutines)"]
    UI --> Lumo["Expressive Crystal + Bridged Lumo UI<br/>(Haze / AGSL Shaders / Shimmer / Telephoto / Vico / Reorderable)"]
    VM --> Repo["FileRepository<br/>(Homescreen Diff / Passive Scan / SAF / Archives)"]
    VM --> Net["Connectivity Layer<br/>(SFTP / WebDAV / LAN ECDH &amp; QR / DLNA)"]
    Repo --> Room["Room + KSP<br/>(Indexed Files / Vault / Tags / Folders / Sync Logs)"]
    Repo --> Crypto["CryptoManager<br/>(Keystore AES-256-GCM / PBKDF2 / ECDH + HKDF)"]
    Net --> Crypto
    VM --> Prefs["DataStore &amp; Snapshot Cache<br/>(Cold-Start Cache / Pinned Order / Trusted Peers / Theme)"]
    VM --> Ads["AdMobCoordinator<br/>(UMP Consent &amp; Ad-Free Safety Zones)"]
```

### Project Structure

```text
app/src/main/java/com/example/
├── MainActivity.kt                  # Edge-to-edge shell, LocalHazeState, floating pill dock / NavRail & APK Installer
├── AetherFilesApp.kt                # Application singleton, dependencies & WorkManager wiring
├── ads/
│   ├── AdMobCoordinator.kt          # Google UMP consent flow, AdMob initialization & native ad cache
│   └── AdComponents.kt              # Adaptive banner & Expressive Crystal native ad cards
├── data/
│   ├── archive/                     # ZIP compression/AES-ZIP (Zip4j) & RAR extraction (Junrar)
│   ├── db/                          # Room database, entities, cross-refs & atomic sync DAO
│   ├── media/                       # Low-memory Coil thumbnail fetcher (images/video/audio/PDF)
│   ├── mime/                        # MIME resolver, category classifier & ApkMetadataHelper
│   ├── prefs/                       # DataStore prefs (incl. pinnedFolderOrder), HomeScreenSnapshotCache & widget config
│   └── repo/                        # Two-phase indexer, I/O benchmark, Vault, Decoy & SAF bridge
├── network/
│   ├── RemoteStorageService.kt      # SFTP (JSch) & WebDAV (OkHttp PROPFIND/PUT/GET) remote client
│   ├── LanTransferManager.kt        # NSD + MulticastLock, ECDH V2 (SAS & QR) & V1 LAN socket engine
│   └── DlnaMediaService.kt          # Foreground DLNA/SSDP home media server with startup state
├── security/                        # Keystore AES-256-GCM, PBKDF2 DEK wrap, ECDH P-256 & HKDF-SHA256
├── sync/                            # WorkManager periodic & on-demand SFTP/WebDAV background sync worker
├── ui/
│   ├── AetherViewModel.kt           # Reactive workspace state, pin reordering, batch share, Vault/Decoy & network ops
│   ├── components/                  # LiquidGlass (HeroGlassCard), LoadingSkeletons (compose-shimmer), FastScrollSlider,
│   │                                # HelpCenterAndTooltips, LanE2eeSection, LanQrAndPairingComponents,
│   │                                # SecureShareSheet, EncryptedUnlockDialog, VaultAuthComponents,
│   │                                # MediaAndDocPreview (Telephoto zoomable viewer)
│   ├── lumo/                        # Active Lumo UI primitives (Accordion, OTPTextField, Slider, Surface, Switch, Tooltip) & LumoCrystalBridge
│   ├── screens/                     # FilesDashboard (Reorderable pins), Vault, ConnectSync, Dashboard (Vico M3 charts),
│   │                                # WorkspaceSettings, OnboardingAndLegalScreen, CloudSyncTutorial, ThemeCustomizerOverlay
│   └── theme/                       # Expressive Crystal Color.kt, Type.kt (Plus Jakarta Sans & Inter),
│                                    # DesignTokens.kt (M3E springs), Theme.kt (6 calibrated palettes) & Modifiers.kt
└── widget/                          # Theme-synced Jetpack Glance widget with inline mini file-details view
```

---

## 🛠️ Tech Stack

| Layer | Libraries &amp; APIs |
| :--- | :--- |
| **UI, Glass &amp; Motion** | Jetpack Compose BOM `2024.09.00`, Material 3, Window Size Class, Navigation Compose `2.8.9`, Lumo UI Plugin `1.2.5` (`com.nomanr:composables:1.1.1`), Haze `1.5.4`, Compose Shimmer `1.3.2`, Reorderable `2.4.3`, Telephoto `0.14.0`, Vico `compose-m3` `2.0.1`, Coil `2.7.0` |
| **Persistence &amp; Prefs** | Room `2.7.0` (KSP), Preferences DataStore `1.1.7`, DocumentFile `1.0.1` |
| **Background &amp; Widgets** | WorkManager `2.10.0`, Jetpack Glance `1.1.1` (Material 3 AppWidget) |
| **Security &amp; Crypto** | Android Keystore (`AES/GCM/NoPadding`), ECDH (`secp256r1`), HKDF-SHA256, `PBKDF2WithHmacSHA256`, Jetpack Biometric `1.1.0` |
| **QR &amp; Camera** | CameraX `1.5.0` (`camera2`, `core`, `lifecycle`, `view`), ZXing Core `3.5.3` |
| **Networking &amp; Archives** | OkHttp `4.10.0`, JSch `0.2.21` (SFTP), Zip4j `2.11.6`, Junrar `7.5.5` |
| **Monetization &amp; Consent** | Google Play Services Ads `25.5.0`, Google User Messaging Platform (`UMP`) `4.0.0` |
| **Build &amp; Testing** | AGP `9.1.1`, Kotlin `2.4.21`, KSP `2.3.14`, Kotlinx Serialization `1.8.0`, JUnit 4, Robolectric `4.16.1` |

---

## 🚀 Getting Started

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

# Run local JVM & Robolectric test suites
# (Snapshot & Two-Phase Scan, Navigation/Tokens/Lumo Bridge/Vico/Skeletons/Pins, Vault AEF2/AEF3 & Zip4j, ECDH LAN & QR, Glance Widget)
./gradlew :app:testDebugUnitTest
```

> **Configuration Note:** Configure `ADMOB_APP_ID`, `ADMOB_BANNER_UNIT_ID`, and `ADMOB_NATIVE_UNIT_ID` in `.env` (or AI Studio Secrets) based on `.env.example`. Official Google Mobile Ads test IDs are configured as safe defaults for debug builds. To regenerate or add Lumo UI primitives, see `lumo.properties` (`./gradlew lumo --no-configuration-cache`).

---

## 🔒 Permissions &amp; Privacy

AetherFiles requests permissions transparently via an in-app rundown and just-in-time runtime prompts:

- `MANAGE_EXTERNAL_STORAGE` *(API 30+)* / `READ_EXTERNAL_STORAGE` &amp; `WRITE_EXTERNAL_STORAGE` *(API 24–29)* — Optional full-device file exploration, archive extraction, and folder picking outside the app workspace.
- `REQUEST_INSTALL_PACKAGES` — Enables launching Android's native Package Installer when the user explicitly selects **Install APK** from an `.apk` preview.
- `CAMERA` *(runtime only, hardware optional `required="false"`)* — Requested only when opening the LAN QR Code Scanner to scan another device's `aetherlan://v2` invite code.
- `USE_BIOMETRIC` — Optional fingerprint/face unlock for the AES-256 Vault and Decoy Vault.
- `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`, `CHANGE_WIFI_MULTICAST_STATE` — SFTP &amp; WebDAV remote mounts, mDNS peer discovery (`MulticastLock`), LAN E2EE transfers, and DLNA SSDP discovery.
- `FOREGROUND_SERVICE_DATA_SYNC` &amp; `FOREGROUND_SERVICE_MEDIA_PLAYBACK` — Reliable background SFTP/WebDAV sync (`WorkManager`) and DLNA streaming (`DlnaMediaService`).
- `POST_NOTIFICATIONS` *(API 33+)* — Sync progress and DLNA server foreground notifications.
- `AD_ID` — Used strictly alongside Google UMP consent management (Privacy Sandbox AdServices permissions are explicitly removed from manifest merge).

---

<div align="center">

Built with **Kotlin** &amp; **Jetpack Compose** for **Expressive Crystal Zero-Knowledge** Android Storage

</div>
