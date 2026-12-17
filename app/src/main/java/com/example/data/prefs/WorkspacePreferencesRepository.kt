package com.example.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.security.CryptoManager
import com.example.ui.theme.AccentPreset
import com.example.ui.theme.GlassIntensity
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "aether_workspace_prefs")
private val prefsJson = Json { ignoreUnknownKeys = true }

const val CURRENT_LEGAL_VERSION = 1

@Serializable
data class TrustedLanPeer(
    val peerId: String,
    val deviceName: String,
    val publicKeyFingerprint: String,
    val lastPairedAtMs: Long
)

enum class WorkspaceLayoutMode(val label: String) {
    LIST("Detailed List"),
    GRID("Glass Grid")
}

enum class SwipeGestureAction(val label: String) {
    STAR("Star / Pin"),
    ENCRYPT_VAULT("Move to Vault"),
    TAG_QUICK("Quick Tag"),
    NONE("Disabled")
}

enum class CustomColorSlot(val label: String, val description: String) {
    BACKGROUND("Background", "App canvas & ambient gradient"),
    CARD_SURFACE("Glass Cards", "Frosted surfaces & containers"),
    PRIMARY_ACCENT("Accent & CTAs", "Primary buttons, tabs & highlights"),
    TEXT("Text & Ink", "Headlines, filenames & labels"),
    ICONS("Icons & Glyphs", "Toolbar, navigation & file icons"),
    BORDERS("Borders", "Card hairlines & dividers")
}

/**
 * Complete persisted workspace configuration covering Liquid Glass theme presets, custom colors,
 * layout/swipe gestures, hardened Vault security, Glance widget filters, and legal consent state.
 */
data class WorkspacePreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val accentPreset: AccentPreset = AccentPreset.EXPRESSIVE_CRYSTAL,
    val glassIntensity: GlassIntensity = GlassIntensity.CRYSTAL,
    val layoutMode: WorkspaceLayoutMode = WorkspaceLayoutMode.LIST,
    val showHiddenFiles: Boolean = false,
    val showRecentModule: Boolean = true,
    val showFoldersModule: Boolean = true,
    val showStorageBanner: Boolean = true,
    val rightSwipeAction: SwipeGestureAction = SwipeGestureAction.STAR,
    val leftSwipeAction: SwipeGestureAction = SwipeGestureAction.ENCRYPT_VAULT,
    val vaultPasscodeHash: String = "",
    val vaultPasscodeSalt: String = "",
    val biometricEnabled: Boolean = false,
    // Hardened Vault: Auto-lock, Screenshot Blocking, PIN-Wrapped DEK & Decoy Vault
    val vaultAutoLockSeconds: Int = 30, // 0 = immediate on leave/background, 30, 60, 300
    val vaultFlagSecureEnabled: Boolean = true,
    val wrappedRealDek: String = "",
    val realDekKeystoreWrapped: String = "",
    val realPinKdfSalt: String = "",
    val decoyPasscodeHash: String = "",
    val decoyPasscodeSalt: String = "",
    val wrappedDecoyDek: String = "",
    val decoyPinKdfSalt: String = "",
    // Glance Widget customization
    val widgetFolderSource: String = "All Workspace",
    val widgetMimeFilter: String = "ALL", // ALL, DOCUMENTS, IMAGES, VIDEO, AUDIO, ARCHIVES
    val widgetRecentLimit: Int = 4,
    val widgetShowStorageHealth: Boolean = true,
    val permissionRundownDismissed: Boolean = false,
    // Pagination & Instant Cold Start
    val itemsPerPage: Int = 50,
    // Live Custom Theme Colors (ARGB Long? overrides)
    val customBackgroundColor: Long? = null,
    val customCardColor: Long? = null,
    val customPrimaryColor: Long? = null,
    val customTextColor: Long? = null,
    val customIconColor: Long? = null,
    val customBorderColor: Long? = null,
    // Onboarding Rundown, Versioned Legal/Ad Gate & Trusted LAN Peers
    val onboardingCompleted: Boolean = false,
    val acceptedLegalVersion: Int = 0,
    val legalAcceptedAtEpochMs: Long = 0L,
    val adAgreementAcknowledged: Boolean = false,
    val trustedLanPeers: List<TrustedLanPeer> = emptyList(),
    val pinnedFolderOrder: List<Long> = emptyList(),
    // Independent Per-Protocol Folder Scopes & Behavior
    val dlnaScopeMode: ProtocolScopeMode = ProtocolScopeMode.ALL,
    val dlnaSelectedFolders: List<ProtocolFolderTarget> = emptyList(),
    val dlnaAllowVideo: Boolean = true,
    val dlnaAllowAudio: Boolean = true,
    val dlnaAllowImages: Boolean = true,
    val dlnaServerName: String = "AetherFiles Media Server",
    val lanShareScopeMode: ProtocolScopeMode = ProtocolScopeMode.ALL,
    val lanSharedFolders: List<ProtocolFolderTarget> = emptyList(),
    val lanInboxFolder: ProtocolFolderTarget? = null,
    val lanAutoSealToVault: Boolean = false,
    val lanAutoAcceptTrustedPeers: Boolean = false
) {
    val requiresInitialSetupGate: Boolean
        get() = !onboardingCompleted || acceptedLegalVersion < CURRENT_LEGAL_VERSION || !adAgreementAcknowledged
    val hasVaultPin: Boolean get() = vaultPasscodeHash.isNotEmpty()
    val hasDecoyPin: Boolean get() = decoyPasscodeHash.isNotEmpty()
    val isVaultAuthRequired: Boolean get() = hasVaultPin || biometricEnabled
    val hasCustomColors: Boolean
        get() = customBackgroundColor != null ||
            customCardColor != null ||
            customPrimaryColor != null ||
            customTextColor != null ||
            customIconColor != null ||
            customBorderColor != null
}

class WorkspacePreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT_PRESET = stringPreferencesKey("accent_preset")
        val GLASS_INTENSITY = stringPreferencesKey("glass_intensity")
        val LAYOUT_MODE = stringPreferencesKey("layout_mode")
        val SHOW_HIDDEN = booleanPreferencesKey("show_hidden")
        val SHOW_RECENT = booleanPreferencesKey("show_recent")
        val SHOW_FOLDERS = booleanPreferencesKey("show_folders")
        val SHOW_STORAGE_BANNER = booleanPreferencesKey("show_storage_banner")
        val RIGHT_SWIPE = stringPreferencesKey("right_swipe")
        val LEFT_SWIPE = stringPreferencesKey("left_swipe")
        val VAULT_HASH = stringPreferencesKey("vault_hash")
        val VAULT_SALT = stringPreferencesKey("vault_salt")
        val BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
        val VAULT_AUTO_LOCK_SECONDS = intPreferencesKey("vault_auto_lock_seconds")
        val VAULT_FLAG_SECURE = booleanPreferencesKey("vault_flag_secure")
        val WRAPPED_REAL_DEK = stringPreferencesKey("wrapped_real_dek")
        val REAL_DEK_KEYSTORE_WRAPPED = stringPreferencesKey("real_dek_keystore_wrapped")
        val REAL_PIN_KDF_SALT = stringPreferencesKey("real_pin_kdf_salt")
        val DECOY_HASH = stringPreferencesKey("decoy_hash")
        val DECOY_SALT = stringPreferencesKey("decoy_salt")
        val WRAPPED_DECOY_DEK = stringPreferencesKey("wrapped_decoy_dek")
        val DECOY_PIN_KDF_SALT = stringPreferencesKey("decoy_pin_kdf_salt")
        val WIDGET_SOURCE = stringPreferencesKey("widget_source")
        val WIDGET_MIME = stringPreferencesKey("widget_mime")
        val WIDGET_LIMIT = intPreferencesKey("widget_limit")
        val WIDGET_HEALTH = booleanPreferencesKey("widget_health")
        val PERMISSION_RUNDOWN_DISMISSED = booleanPreferencesKey("permission_rundown_dismissed")
        val ITEMS_PER_PAGE = intPreferencesKey("items_per_page")
        val CUSTOM_BG_COLOR = longPreferencesKey("custom_bg_color")
        val CUSTOM_CARD_COLOR = longPreferencesKey("custom_card_color")
        val CUSTOM_PRIMARY_COLOR = longPreferencesKey("custom_primary_color")
        val CUSTOM_TEXT_COLOR = longPreferencesKey("custom_text_color")
        val CUSTOM_ICON_COLOR = longPreferencesKey("custom_icon_color")
        val CUSTOM_BORDER_COLOR = longPreferencesKey("custom_border_color")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val ACCEPTED_LEGAL_VERSION = intPreferencesKey("accepted_legal_version")
        val LEGAL_ACCEPTED_AT_MS = longPreferencesKey("legal_accepted_at_ms")
        val AD_AGREEMENT_ACKNOWLEDGED = booleanPreferencesKey("ad_agreement_acknowledged")
        val TRUSTED_LAN_PEERS = stringPreferencesKey("trusted_lan_peers")
        val PINNED_FOLDER_ORDER = stringPreferencesKey("pinned_folder_order")
        val DLNA_SCOPE_MODE = stringPreferencesKey("dlna_scope_mode")
        val DLNA_SELECTED_FOLDERS = stringPreferencesKey("dlna_selected_folders")
        val DLNA_ALLOW_VIDEO = booleanPreferencesKey("dlna_allow_video")
        val DLNA_ALLOW_AUDIO = booleanPreferencesKey("dlna_allow_audio")
        val DLNA_ALLOW_IMAGES = booleanPreferencesKey("dlna_allow_images")
        val DLNA_SERVER_NAME = stringPreferencesKey("dlna_server_name")
        val LAN_SHARE_SCOPE_MODE = stringPreferencesKey("lan_share_scope_mode")
        val LAN_SHARED_FOLDERS = stringPreferencesKey("lan_shared_folders")
        val LAN_INBOX_FOLDER = stringPreferencesKey("lan_inbox_folder")
        val LAN_AUTO_SEAL_TO_VAULT = booleanPreferencesKey("lan_auto_seal_to_vault")
        val LAN_AUTO_ACCEPT_TRUSTED = booleanPreferencesKey("lan_auto_accept_trusted")
    }

    val preferences: Flow<WorkspacePreferences> = context.dataStore.data.map { prefs ->
        WorkspacePreferences(
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM,
            accentPreset = prefs[Keys.ACCENT_PRESET]?.let { runCatching { AccentPreset.valueOf(it) }.getOrNull() } ?: AccentPreset.EXPRESSIVE_CRYSTAL,
            glassIntensity = prefs[Keys.GLASS_INTENSITY]?.let { runCatching { GlassIntensity.valueOf(it) }.getOrNull() } ?: GlassIntensity.CRYSTAL,
            layoutMode = prefs[Keys.LAYOUT_MODE]?.let { runCatching { WorkspaceLayoutMode.valueOf(it) }.getOrNull() } ?: WorkspaceLayoutMode.LIST,
            showHiddenFiles = prefs[Keys.SHOW_HIDDEN] ?: false,
            showRecentModule = prefs[Keys.SHOW_RECENT] ?: true,
            showFoldersModule = prefs[Keys.SHOW_FOLDERS] ?: true,
            showStorageBanner = prefs[Keys.SHOW_STORAGE_BANNER] ?: true,
            rightSwipeAction = prefs[Keys.RIGHT_SWIPE]?.let { runCatching { SwipeGestureAction.valueOf(it) }.getOrNull() } ?: SwipeGestureAction.STAR,
            leftSwipeAction = prefs[Keys.LEFT_SWIPE]?.let { runCatching { SwipeGestureAction.valueOf(it) }.getOrNull() } ?: SwipeGestureAction.ENCRYPT_VAULT,
            vaultPasscodeHash = prefs[Keys.VAULT_HASH] ?: "",
            vaultPasscodeSalt = prefs[Keys.VAULT_SALT] ?: "",
            biometricEnabled = prefs[Keys.BIOMETRIC_ENABLED] ?: false,
            vaultAutoLockSeconds = (prefs[Keys.VAULT_AUTO_LOCK_SECONDS] ?: 30).coerceIn(0, 1800),
            vaultFlagSecureEnabled = prefs[Keys.VAULT_FLAG_SECURE] ?: true,
            wrappedRealDek = prefs[Keys.WRAPPED_REAL_DEK] ?: "",
            realDekKeystoreWrapped = prefs[Keys.REAL_DEK_KEYSTORE_WRAPPED] ?: "",
            realPinKdfSalt = prefs[Keys.REAL_PIN_KDF_SALT] ?: "",
            decoyPasscodeHash = prefs[Keys.DECOY_HASH] ?: "",
            decoyPasscodeSalt = prefs[Keys.DECOY_SALT] ?: "",
            wrappedDecoyDek = prefs[Keys.WRAPPED_DECOY_DEK] ?: "",
            decoyPinKdfSalt = prefs[Keys.DECOY_PIN_KDF_SALT] ?: "",
            widgetFolderSource = prefs[Keys.WIDGET_SOURCE] ?: "All Workspace",
            widgetMimeFilter = prefs[Keys.WIDGET_MIME] ?: "ALL",
            widgetRecentLimit = prefs[Keys.WIDGET_LIMIT] ?: 4,
            widgetShowStorageHealth = prefs[Keys.WIDGET_HEALTH] ?: true,
            permissionRundownDismissed = prefs[Keys.PERMISSION_RUNDOWN_DISMISSED] ?: false,
            itemsPerPage = (prefs[Keys.ITEMS_PER_PAGE] ?: 50).coerceIn(20, 500),
            customBackgroundColor = prefs[Keys.CUSTOM_BG_COLOR],
            customCardColor = prefs[Keys.CUSTOM_CARD_COLOR],
            customPrimaryColor = prefs[Keys.CUSTOM_PRIMARY_COLOR],
            customTextColor = prefs[Keys.CUSTOM_TEXT_COLOR],
            customIconColor = prefs[Keys.CUSTOM_ICON_COLOR],
            customBorderColor = prefs[Keys.CUSTOM_BORDER_COLOR],
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            acceptedLegalVersion = prefs[Keys.ACCEPTED_LEGAL_VERSION] ?: 0,
            legalAcceptedAtEpochMs = prefs[Keys.LEGAL_ACCEPTED_AT_MS] ?: 0L,
            adAgreementAcknowledged = prefs[Keys.AD_AGREEMENT_ACKNOWLEDGED] ?: false,
            trustedLanPeers = prefs[Keys.TRUSTED_LAN_PEERS]?.let { raw ->
                runCatching { prefsJson.decodeFromString<List<TrustedLanPeer>>(raw) }.getOrNull()
            } ?: emptyList(),
            pinnedFolderOrder = prefs[Keys.PINNED_FOLDER_ORDER]
                ?.split(',')
                ?.mapNotNull { it.trim().toLongOrNull() }
                ?.distinct()
                ?: emptyList(),
            dlnaScopeMode = prefs[Keys.DLNA_SCOPE_MODE]?.let {
                runCatching { ProtocolScopeMode.valueOf(it) }.getOrNull()
            } ?: ProtocolScopeMode.ALL,
            dlnaSelectedFolders = FolderScopeResolver.decodeTargets(prefs[Keys.DLNA_SELECTED_FOLDERS]),
            dlnaAllowVideo = prefs[Keys.DLNA_ALLOW_VIDEO] ?: true,
            dlnaAllowAudio = prefs[Keys.DLNA_ALLOW_AUDIO] ?: true,
            dlnaAllowImages = prefs[Keys.DLNA_ALLOW_IMAGES] ?: true,
            dlnaServerName = prefs[Keys.DLNA_SERVER_NAME]?.takeIf { it.isNotBlank() } ?: "AetherFiles Media Server",
            lanShareScopeMode = prefs[Keys.LAN_SHARE_SCOPE_MODE]?.let {
                runCatching { ProtocolScopeMode.valueOf(it) }.getOrNull()
            } ?: ProtocolScopeMode.ALL,
            lanSharedFolders = FolderScopeResolver.decodeTargets(prefs[Keys.LAN_SHARED_FOLDERS]),
            lanInboxFolder = prefs[Keys.LAN_INBOX_FOLDER]?.let { raw ->
                runCatching { prefsJson.decodeFromString<ProtocolFolderTarget>(raw) }.getOrNull()
            },
            lanAutoSealToVault = prefs[Keys.LAN_AUTO_SEAL_TO_VAULT] ?: false,
            lanAutoAcceptTrustedPeers = prefs[Keys.LAN_AUTO_ACCEPT_TRUSTED] ?: false
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setAccentPreset(preset: AccentPreset) {
        context.dataStore.edit { it[Keys.ACCENT_PRESET] = preset.name }
    }

    suspend fun setGlassIntensity(intensity: GlassIntensity) {
        context.dataStore.edit { it[Keys.GLASS_INTENSITY] = intensity.name }
    }

    suspend fun setLayoutMode(mode: WorkspaceLayoutMode) {
        context.dataStore.edit { it[Keys.LAYOUT_MODE] = mode.name }
    }

    suspend fun setShowHiddenFiles(show: Boolean) {
        context.dataStore.edit { it[Keys.SHOW_HIDDEN] = show }
    }

    suspend fun setItemsPerPage(count: Int) {
        context.dataStore.edit { it[Keys.ITEMS_PER_PAGE] = count.coerceIn(20, 500) }
    }

    suspend fun setCustomColor(slot: CustomColorSlot, argb: Long?) {
        val key = when (slot) {
            CustomColorSlot.BACKGROUND -> Keys.CUSTOM_BG_COLOR
            CustomColorSlot.CARD_SURFACE -> Keys.CUSTOM_CARD_COLOR
            CustomColorSlot.PRIMARY_ACCENT -> Keys.CUSTOM_PRIMARY_COLOR
            CustomColorSlot.TEXT -> Keys.CUSTOM_TEXT_COLOR
            CustomColorSlot.ICONS -> Keys.CUSTOM_ICON_COLOR
            CustomColorSlot.BORDERS -> Keys.CUSTOM_BORDER_COLOR
        }
        context.dataStore.edit { prefs ->
            if (argb == null) prefs.remove(key) else prefs[key] = argb
        }
    }

    suspend fun resetCustomColors() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.CUSTOM_BG_COLOR)
            prefs.remove(Keys.CUSTOM_CARD_COLOR)
            prefs.remove(Keys.CUSTOM_PRIMARY_COLOR)
            prefs.remove(Keys.CUSTOM_TEXT_COLOR)
            prefs.remove(Keys.CUSTOM_ICON_COLOR)
            prefs.remove(Keys.CUSTOM_BORDER_COLOR)
        }
    }

    suspend fun updateModuleVisibility(recent: Boolean, folders: Boolean, storageBanner: Boolean) {
        context.dataStore.edit {
            it[Keys.SHOW_RECENT] = recent
            it[Keys.SHOW_FOLDERS] = folders
            it[Keys.SHOW_STORAGE_BANNER] = storageBanner
        }
    }

    suspend fun setGestureActions(right: SwipeGestureAction, left: SwipeGestureAction) {
        context.dataStore.edit {
            it[Keys.RIGHT_SWIPE] = right.name
            it[Keys.LEFT_SWIPE] = left.name
        }
    }

    suspend fun setVaultPinAndWrapDek(
        pin: String,
        existingRawDek: ByteArray?
    ): ByteArray {
        val salt = CryptoManager.generateSaltHex()
        val hash = CryptoManager.hashPasscode(pin, salt)
        val rawDek = existingRawDek ?: CryptoManager.generateRandomDekBytes()
        val kdfSalt = CryptoManager.generateSaltHex()
        val wrappedWithPin = CryptoManager.wrapDekWithPassphrase(rawDek, pin, kdfSalt)
        val wrappedWithKeystore = CryptoManager.wrapDekWithMasterKey(rawDek)
        context.dataStore.edit {
            it[Keys.VAULT_SALT] = salt
            it[Keys.VAULT_HASH] = hash
            it[Keys.REAL_PIN_KDF_SALT] = kdfSalt
            it[Keys.WRAPPED_REAL_DEK] = wrappedWithPin
            it[Keys.REAL_DEK_KEYSTORE_WRAPPED] = wrappedWithKeystore
        }
        return rawDek
    }

    suspend fun setVaultPin(pin: String) {
        setVaultPinAndWrapDek(pin, existingRawDek = null)
    }

    suspend fun clearVaultPin() {
        context.dataStore.edit {
            it.remove(Keys.VAULT_SALT)
            it.remove(Keys.VAULT_HASH)
            it.remove(Keys.WRAPPED_REAL_DEK)
            it.remove(Keys.REAL_PIN_KDF_SALT)
        }
    }

    suspend fun setDecoyPinAndWrapDek(pin: String): ByteArray {
        val salt = CryptoManager.generateSaltHex()
        val hash = CryptoManager.hashPasscode(pin, salt)
        val rawDecoyDek = CryptoManager.generateRandomDekBytes()
        val kdfSalt = CryptoManager.generateSaltHex()
        val wrappedWithPin = CryptoManager.wrapDekWithPassphrase(rawDecoyDek, pin, kdfSalt)
        context.dataStore.edit {
            it[Keys.DECOY_SALT] = salt
            it[Keys.DECOY_HASH] = hash
            it[Keys.DECOY_PIN_KDF_SALT] = kdfSalt
            it[Keys.WRAPPED_DECOY_DEK] = wrappedWithPin
        }
        return rawDecoyDek
    }

    suspend fun clearDecoyPin() {
        context.dataStore.edit {
            it.remove(Keys.DECOY_SALT)
            it.remove(Keys.DECOY_HASH)
            it.remove(Keys.WRAPPED_DECOY_DEK)
            it.remove(Keys.DECOY_PIN_KDF_SALT)
        }
    }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.BIOMETRIC_ENABLED] = enabled }
    }

    suspend fun setVaultAutoLockSeconds(seconds: Int) {
        context.dataStore.edit { it[Keys.VAULT_AUTO_LOCK_SECONDS] = seconds.coerceIn(0, 1800) }
    }

    suspend fun setVaultFlagSecureEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.VAULT_FLAG_SECURE] = enabled }
    }

    suspend fun updateWidgetConfig(
        source: String,
        mimeFilter: String,
        recentLimit: Int,
        showHealth: Boolean
    ) {
        context.dataStore.edit {
            it[Keys.WIDGET_SOURCE] = source
            it[Keys.WIDGET_MIME] = mimeFilter
            it[Keys.WIDGET_LIMIT] = recentLimit.coerceIn(1, 6)
            it[Keys.WIDGET_HEALTH] = showHealth
        }
    }

    suspend fun setPermissionRundownDismissed(dismissed: Boolean) {
        context.dataStore.edit { it[Keys.PERMISSION_RUNDOWN_DISMISSED] = dismissed }
    }

    suspend fun completeOnboardingAndLegal(adAcknowledged: Boolean = true) {
        val now = System.currentTimeMillis()
        context.dataStore.edit {
            it[Keys.ONBOARDING_COMPLETED] = true
            it[Keys.ACCEPTED_LEGAL_VERSION] = CURRENT_LEGAL_VERSION
            it[Keys.LEGAL_ACCEPTED_AT_MS] = now
            it[Keys.AD_AGREEMENT_ACKNOWLEDGED] = adAcknowledged
        }
    }

    suspend fun setOnboardingCompletedForReplay(completed: Boolean) {
        context.dataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun rememberTrustedLanPeer(peer: TrustedLanPeer) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.TRUSTED_LAN_PEERS]?.let { raw ->
                runCatching { prefsJson.decodeFromString<List<TrustedLanPeer>>(raw) }.getOrNull()
            } ?: emptyList()
            val updated = (current.filterNot { it.publicKeyFingerprint == peer.publicKeyFingerprint } + peer)
                .sortedByDescending { it.lastPairedAtMs }
                .take(20)
            prefs[Keys.TRUSTED_LAN_PEERS] = prefsJson.encodeToString(updated)
        }
    }

    suspend fun removeTrustedLanPeer(fingerprint: String) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.TRUSTED_LAN_PEERS]?.let { raw ->
                runCatching { prefsJson.decodeFromString<List<TrustedLanPeer>>(raw) }.getOrNull()
            } ?: emptyList()
            val updated = current.filterNot { it.publicKeyFingerprint == fingerprint }
            prefs[Keys.TRUSTED_LAN_PEERS] = prefsJson.encodeToString(updated)
        }
    }

    suspend fun renameTrustedLanPeer(fingerprint: String, newName: String) {
        val clean = newName.trim()
        if (clean.isEmpty()) return
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.TRUSTED_LAN_PEERS]?.let { raw ->
                runCatching { prefsJson.decodeFromString<List<TrustedLanPeer>>(raw) }.getOrNull()
            } ?: emptyList()
            val updated = current.map { peer ->
                if (peer.publicKeyFingerprint == fingerprint) peer.copy(deviceName = clean) else peer
            }
            prefs[Keys.TRUSTED_LAN_PEERS] = prefsJson.encodeToString(updated)
        }
    }

    suspend fun setPinnedFolderOrder(orderedIds: List<Long>) {
        context.dataStore.edit { prefs ->
            prefs[Keys.PINNED_FOLDER_ORDER] = orderedIds.distinct().joinToString(",")
        }
    }

    suspend fun updateDlnaConfig(
        scopeMode: ProtocolScopeMode,
        selectedFolders: List<ProtocolFolderTarget>,
        allowVideo: Boolean,
        allowAudio: Boolean,
        allowImages: Boolean,
        serverName: String
    ) {
        context.dataStore.edit { prefs ->
            prefs[Keys.DLNA_SCOPE_MODE] = scopeMode.name
            prefs[Keys.DLNA_SELECTED_FOLDERS] = FolderScopeResolver.encodeTargets(selectedFolders)
            prefs[Keys.DLNA_ALLOW_VIDEO] = allowVideo
            prefs[Keys.DLNA_ALLOW_AUDIO] = allowAudio
            prefs[Keys.DLNA_ALLOW_IMAGES] = allowImages
            prefs[Keys.DLNA_SERVER_NAME] = serverName.trim().ifBlank { "AetherFiles Media Server" }
        }
    }

    suspend fun updateLanConfig(
        shareScopeMode: ProtocolScopeMode,
        sharedFolders: List<ProtocolFolderTarget>,
        inboxFolder: ProtocolFolderTarget?,
        autoSealToVault: Boolean,
        autoAcceptTrustedPeers: Boolean
    ) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAN_SHARE_SCOPE_MODE] = shareScopeMode.name
            prefs[Keys.LAN_SHARED_FOLDERS] = FolderScopeResolver.encodeTargets(sharedFolders)
            if (inboxFolder == null) {
                prefs.remove(Keys.LAN_INBOX_FOLDER)
            } else {
                prefs[Keys.LAN_INBOX_FOLDER] = prefsJson.encodeToString(inboxFolder)
            }
            prefs[Keys.LAN_AUTO_SEAL_TO_VAULT] = autoSealToVault
            prefs[Keys.LAN_AUTO_ACCEPT_TRUSTED] = autoAcceptTrustedPeers
        }
    }
}
