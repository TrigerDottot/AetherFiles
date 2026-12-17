# AetherFiles — Product Evolution & Technical Roadmap

> **Focus:** Expressive Crystal Zero-Knowledge Android File Manager  
> **Core Pillars:** Hardware-Backed Vault (`AEF1`/`AEF3` + Decoy), Portable `.aethervault` (`AEF2`) & AES-256 ZIP Sharing, Plug-n-Play LAN E2EE (`AETHER_E2EE_V2`), Self-Hosted SFTP & WebDAV Sync, and DLNA Streaming.

---

## 1. Strategic Positioning

Rather than competing as a generic file browser, AetherFiles sits at the intersection of **local zero-knowledge security** and **self-hosted/local network mobility**.

* **Primary Hook:** Hardware-backed AES-256-GCM Vault with Plausible-Deniability Decoy mode, portable `.aethervault` encrypted containers, and one-tap ECDH LAN E2EE transfers—zero cloud account required.
* **Secondary Engine:** Full-featured everyday file management with instant cold starts, SFTP/WebDAV remote mounts, DLNA media streaming, and deep APK/archive inspection.
* **Monetization Alignment:** Strictly ad-supported via Google Play Services Ads + UMP consent in general browsing surfaces (`Files`, `Connect`, `Dashboard`), preserving **strictly ad-free privacy zones** inside the Vault, Previews, Share Sheet, Theme Studio, and Onboarding.

---

## 2. Evolving the `.aethervault` & Secure Sharing Ecosystem

* **In-App Streaming Preview for `.aethervault` (`AEF2`):**
  * Extend the built-in `ACTION_VIEW` decoder to decrypt 64 KB chunks directly into memory or an app-private ephemeral buffer so users can view images, PDFs, or text inside an `.aethervault` container without extracting plain copies to shared storage.
* **Encrypted Header Metadata:**
  * Add optional authenticated metadata fields inside the `AEF2` header (e.g., sender note, original folder structure, or UI-enforced expiration hints) protected under the same AES-256-GCM integrity tag.
* **One-Tap Sensitivity Presets in `SecureShareSheet`:**
  * Group existing share modes (`.aethervault`, AES-256 `.zip`, or temporary decrypted copy) into clear intent presets—such as *"Zero-Knowledge Container (`.aethervault`)"* vs. *"Cross-Platform Compatible (AES-256 `.zip`)"*—to help non-technical recipients choose the right format.
* **Multi-File `.aethervault` Bundles:**
  * Allow batch-selected files and folders to be sealed into a single multi-entry `.aethervault` archive with internal directory preservation, mirroring the multi-file `ACTION_SEND_MULTIPLE` workflow.

---

## 3. Hardening the Vault & Decoy Architecture

* **Encrypted Vault Backup via SFTP & WebDAV:**
  * Leverage `WorkManager` and pre-upload `.aethervault` sealing to back up encrypted Vault items directly to user-controlled SFTP or WebDAV servers.
  * Ensure file names, thumbnails, and metadata remain encrypted at rest on the remote server, keeping remote storage completely zero-knowledge.
* **Instant Panic Lock & Lifecycle Hardening:**
  * Add a quick-lock action and configurable immediate lock on `ON_STOP` / screen-off events so decrypted session keys (`AEF3` DEKs) are wiped from memory immediately when switching apps.
  * Pair with `FLAG_SECURE` to prevent recent-apps thumbnail leaks alongside screenshot blocking.
* **Isolated Vault Organization (Tags & Private Folders):**
  * Extend Room tags and virtual folder organization into the Vault and `vault_decoy` scopes without leaking file names, counts, or thumbnails into `HomeScreenSnapshotCache` or system media scanners.

---

## 4. Expanding LAN E2EE, Self-Hosted Remotes & DLNA

* **LAN E2EE (`AETHER_E2EE_V2`) Drop-Box & Resume Support:**
  * Build on `LanTransferManager` (`secp256r1` ECDH + HKDF-SHA256 + 4-digit SAS / QR pairing) to support resumable chunked transfers for multi-gigabyte batches over unstable Wi-Fi connections.
  * Add a *"Receive Mode / LAN Drop"* quick tile or widget shortcut so nearby devices can initiate paired transfers with minimal navigation.
* **Power-User SFTP & WebDAV Workflows:**
  * **SSH Key Management:** Support importing or generating Ed25519/RSA key pairs stored inside Android Keystore alongside existing JSch SFTP credentials.
  * **Folder Diff & Mirroring:** Use `WorkManager` to run one-way or two-way folder sync rules against SFTP/WebDAV endpoints with conflict resolution policies (skip, overwrite, keep newer).
  * **Remote Checksum & Metadata Inspection:** Verify SHA-256/MD5 hashes and inspect file attributes before downloading large remote files.
* **DLNA Media Server (`DlnaMediaService`) Enhancements:**
  * Add media type filtering (Video, Audio, Photos) and curated folder exposure so users don't broadcast their entire storage tree over UPnP/SSDP.
  * Improve foreground notification controls with active stream status and one-tap server stop.

---

## 5. Inspection, Telemetry & Expressive Crystal Polish

* **Expanded File & APK Diagnostics:**
  * Complement `ApkMetadataHelper` with APK signature/certificate fingerprint inspection (SHA-256) and permission breakdowns before launching the native Package Installer.
  * Add a built-in hash calculator (MD5, SHA-1, SHA-256, SHA-512) in the file details sheet for verifying downloaded binaries and archives.
* **Performance & Compatibility Across API 24–36:**
  * Benchmark `Haze` real-time backdrop blur and AGSL `RuntimeShader` (Android 13+) on mid-range and low-RAM devices, automatically degrading gracefully when `reducedTransparency` or thermal throttling is active.
  * Validate adaptive layouts (`NavigationBar` vs. `NavigationRail`), Glance widgets, and `Telephoto` zoomable previews across foldables and tablets.

---

## 6. Recommended Execution Phases

| Phase | Focus Area | Key Deliverables |
| :--- | :--- | :--- |
| **Phase 1: Core Hardening** | Vault, `.aethervault` & UX Polish | In-memory `.aethervault` previewing, instant lock on backgrounding, sensitivity presets in `SecureShareSheet`, and APK SHA-256 signature inspection. |
| **Phase 2: Self-Hosted Sync** | SFTP & WebDAV Depth | Keystore-backed SSH keys for SFTP, automated encrypted Vault backups to SFTP/WebDAV via `WorkManager`, and folder sync rules. |
| **Phase 3: Local Network** | LAN E2EE & DLNA | Resumable `AETHER_E2EE_V2` chunk transfers, Trusted Peers management UI, and selective folder/media filtering in `DlnaMediaService`. |
| **Phase 4: Scale & Reach** | Store Growth & Stability | Store listing centered on Zero-Knowledge Vault + LAN E2EE, ad placement optimization outside privacy zones, and low-end device shader/blur profiling. |