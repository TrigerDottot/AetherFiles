package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.CastConnected
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.LocalLiquidGlass
import kotlinx.coroutines.delay

enum class HelpCategory(val label: String) {
    ALL("All"),
    ENCRYPTION("Encryption & Vault"),
    SHARING("Safe Sharing"),
    CONNECT("LAN, Cloud & DLNA"),
    PICKER("Media Picker"),
    LEGAL("Legal & Ads")
}

enum class HelpTopicId {
    VAULT_ENCRYPTION,
    VAULT_DECOY_AUTOLOCK,
    SHARING_ENCRYPTED,
    LAN_E2EE,
    CLOUD_E2EE_OAUTH,
    DLNA_STREAMING,
    NATIVE_MEDIA_PICKER,
    LEGAL_AND_ADS
}

enum class HelpQuickAction(val label: String) {
    OPEN_PICKER_GUIDE("Open Interactive Picker Guide"),
    OPEN_CLOUD_TUTORIAL("Open Cloud OAuth Guide"),
    REPLAY_WELCOME("Replay Welcome Tour"),
    OPEN_LEGAL_TERMS("View EULA & Ad Terms")
}

data class HelpTopic(
    val id: HelpTopicId,
    val category: HelpCategory,
    val title: String,
    val tooltipSummary: String,
    val visualFlow: String,
    val steps: List<String>,
    val icon: ImageVector,
    val quickAction: HelpQuickAction? = null
)

val AetherHelpCatalog: List<HelpTopic> = listOf(
    HelpTopic(
        id = HelpTopicId.VAULT_ENCRYPTION,
        category = HelpCategory.ENCRYPTION,
        title = "How Vault Encryption & Storage Work",
        tooltipSummary = "Moving a file to the Vault encrypts it in 64 KB AES-256-GCM chunks inside private app storage (AEF1 Hardware Keystore or AEF3 PIN-wrapped key) and removes the original plaintext file.",
        visualFlow = "Plaintext File -> AES-256-GCM Stream -> Private Vault Dir -> Original Deleted",
        steps = listOf(
            "Where files live: Encrypted files are moved out of shared Downloads/Gallery folders into AetherFiles' private Vault directory so other apps and media scanners cannot see them.",
            "Device Keystore (AEF1): Without a Vault PIN, files use your phone's hardware Android Keystore AES-256 key.",
            "PIN-Wrapped Key (AEF3): Setting a Vault PIN wraps a random 256-bit Data Encryption Key (DEK) with PBKDF2-HMAC-SHA256 (120,000 rounds), locking the DEK behind your PIN or Biometric prompt.",
            "Important: Forgotten PINs cannot be reset from the cloud because keys never leave your device."
        ),
        icon = Icons.Filled.Lock
    ),
    HelpTopic(
        id = HelpTopicId.VAULT_DECOY_AUTOLOCK,
        category = HelpCategory.ENCRYPTION,
        title = "Decoy Vault, Auto-Lock & Screenshot Guard",
        tooltipSummary = "A separate Decoy PIN unlocks an isolated decoy Vault with its own encryption key. Auto-lock seals the Vault after inactivity, while Screenshot Guard sets FLAG_SECURE to block captures.",
        visualFlow = "Real PIN -> Real Vault Key  |  Decoy PIN -> Separate Decoy Vault Key",
        steps = listOf(
            "Decoy Vault: Configure a secondary Decoy PIN in Vault Security. Entering that PIN opens an entirely separate Vault scope without revealing hidden real files.",
            "Screenshot & Recording Block: Enabled by default inside unlocked Vault views, encrypted previews, and unlock sheets using Android FLAG_SECURE.",
            "Auto-Lock Timer: Choose Immediate (on tab switch or background), 30s, 1m, or 5m inactivity lock."
        ),
        icon = Icons.Filled.Shield
    ),
    HelpTopic(
        id = HelpTopicId.SHARING_ENCRYPTED,
        category = HelpCategory.SHARING,
        title = "Sharing Encrypted Files vs. Normal Files",
        tooltipSummary = "Normal files share directly in plaintext. Vault files stay device-locked until you choose: (1) a temporary decrypted copy, (2) password-locked .aethervault, or (3) universal AES-256 .zip.",
        visualFlow = "Vault File -> [Temp Decrypted Copy] OR [Password -> .aethervault / AES-256 .zip]",
        steps = listOf(
            "Temporary Decrypted Copy: Decrypts into a transient share cache only for the target app you select, so any recipient can view it immediately without a password.",
            ".aethervault (AEF2): Password-locked PBKDF2 + AES-256-GCM container that also encrypts the original filename and MIME type. Best when the recipient also uses AetherFiles.",
            "AES-256 .zip: Industry-standard WinZip AES-256 archive readable by AetherFiles, 7-Zip, WinZip, and desktop archive tools.",
            "Opening Received Files: Tap any .aethervault or encrypted .zip in Files, Vault -> Decode Container, or another app's Open With menu to unlock it in-app."
        ),
        icon = Icons.Filled.Share
    ),
    HelpTopic(
        id = HelpTopicId.LAN_E2EE,
        category = HelpCategory.CONNECT,
        title = "Plug-n-Play LAN E2EE (Match Code & QR)",
        tooltipSummary = "Both devices negotiate fresh ephemeral ECDH P-256 keys over Wi-Fi and derive a Forward-Secret AES-256-GCM key via HKDF-SHA256. Pair via QR scan or one-tap Accept with a 4-digit Match Code.",
        visualFlow = "ECDH P-256 + HKDF-SHA256 -> 4-Digit Match Code or QR -> Verified AES-256 Stream",
        steps = listOf(
            "One-Tap Peer Card: Turn on LAN E2EE on both phones on the same Wi-Fi. Tap a discovered device, select 1 or more files, and both screens display the exact same 4-digit Match Code. Tap Accept on the receiver.",
            "Instant QR Pairing: Tap Show QR on the receiver, then tap Scan QR on the sender. Scanning authenticates the receiver's ephemeral key immediately with zero manual IP or PIN typing.",
            "Integrity Check: Every received file is SHA-256 verified end-to-end before saving into Workspace/LAN_Inbox."
        ),
        icon = Icons.Filled.WifiTethering
    ),
    HelpTopic(
        id = HelpTopicId.CLOUD_E2EE_OAUTH,
        category = HelpCategory.CONNECT,
        title = "Cloud Sync & Zero-Knowledge Cloud E2EE",
        tooltipSummary = "Link Google Drive, OneDrive, iCloud WebDAV, WebDAV, or SFTP mounts. Turning on 'Encrypt before upload' seals files into .aethervault locally before sending them to the cloud.",
        visualFlow = "Local File -> Local .aethervault (Keystore Passphrase) -> Cloud Provider",
        steps = listOf(
            "Zero-Knowledge Upload: When Cloud E2EE is toggled on for a connection, files leave your phone already encrypted with your cloud passphrase.",
            "Auto-Decrypt on Download: Downloading an encrypted cloud file back into AetherFiles automatically unlocks it using your Keystore-saved passphrase.",
            "Need OAuth Token Steps? Open the interactive Cloud OAuth Guide below for Google Drive, OneDrive, iCloud App-Specific Passwords, WebDAV, and SFTP."
        ),
        icon = Icons.Filled.CloudSync,
        quickAction = HelpQuickAction.OPEN_CLOUD_TUTORIAL
    ),
    HelpTopic(
        id = HelpTopicId.DLNA_STREAMING,
        category = HelpCategory.CONNECT,
        title = "DLNA / UPnP Smart TV Streaming",
        tooltipSummary = "DLNA starts a local HTTP media server and SSDP discovery beacon so Smart TVs, consoles, and VLC on your Wi-Fi can browse and play your local videos, music, and photos.",
        visualFlow = "Local Media -> SSDP Wi-Fi Beacon + Local HTTP Stream -> Smart TV / Player",
        steps = listOf(
            "Why 'Initializing': Android binds SSDP multicast sockets, builds the media catalog, and starts a foreground notification service before advertising to TVs.",
            "Privacy Note: Standard Smart TV DLNA players do not support end-to-end encryption—DLNA streams unencrypted files only over your current Wi-Fi network and excludes Vault files."
        ),
        icon = Icons.Filled.CastConnected
    ),
    HelpTopic(
        id = HelpTopicId.NATIVE_MEDIA_PICKER,
        category = HelpCategory.PICKER,
        title = "Using AetherFiles Instead of System Photo Picker",
        tooltipSummary = "AetherFiles registers natively for Android GET_CONTENT, OPEN_DOCUMENT, and PICK intents so you can browse folders, tags, and search inside your own UI when other apps ask for files or media.",
        visualFlow = "Other App -> 'Browse...' / File Attachment -> Chooser -> AetherFiles UI",
        steps = listOf(
            "Why System Photo Picker Appears First: On Android 13+, apps calling PickVisualMedia open the OS Photo Picker directly.",
            "How to Switch to AetherFiles: Inside the OS Photo Picker, tap the top-right 3-dot menu -> Browse... -> select AetherFiles, or in chat/mail apps pick 'File / Document' instead of 'Gallery'.",
            "Try It Live: Use the Interactive Picker Guide to test Android's system chooser on your device right now."
        ),
        icon = Icons.Filled.PhotoLibrary,
        quickAction = HelpQuickAction.OPEN_PICKER_GUIDE
    ),
    HelpTopic(
        id = HelpTopicId.LEGAL_AND_ADS,
        category = HelpCategory.LEGAL,
        title = "EULA, Privacy & Ad-Free Safety Zones",
        tooltipSummary = "AetherFiles processes all files and encryption locally. Ads never appear inside Vault, Previews, Share Sheet, Theme Studio, or Media Picker modes.",
        visualFlow = "Vault / Previews / Share / Picker = 0 Ads  |  Studio -> Ad Consent (UMP)",
        steps = listOf(
            "Local Ownership: You retain full rights to your data; no Vault PIN or passphrase ever leaves your phone.",
            "Ad Consent Control: Review or adjust personalized vs. non-personalized Google AdMob UMP choices anytime from Studio."
        ),
        icon = Icons.Filled.Gavel,
        quickAction = HelpQuickAction.OPEN_LEGAL_TERMS
    )
)

@Composable
fun AetherInfoTooltipButton(
    topicId: HelpTopicId,
    onOpenHelpCenter: (HelpTopicId) -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String = "How this works"
) {
    var showPopover by remember { mutableStateOf(false) }
    val topic = remember(topicId) { AetherHelpCatalog.first { it.id == topicId } }
    val glass = LocalLiquidGlass.current

    IconButton(
        onClick = { showPopover = true },
        modifier = modifier
            .minimumInteractiveComponentSize()
            .testTag("tooltip_${topicId.name.lowercase()}")
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.HelpOutline,
            contentDescription = contentDescription,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(19.dp)
        )
    }

    if (showPopover) {
        Dialog(
            onDismissRequest = { showPopover = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                shape = RoundedCornerShape(32.dp),
                color = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                tonalElevation = 10.dp,
                shadowElevation = 20.dp,
                modifier = Modifier
                    .fillMaxWidth(0.90f)
                    .widthIn(max = 440.dp)
                    .border(1.dp, glass.glassBorder, RoundedCornerShape(32.dp))
                    .testTag("tooltip_popover_${topicId.name.lowercase()}")
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(topic.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = topic.title,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { showPopover = false }) {
                            Icon(Icons.Filled.Close, contentDescription = "Dismiss tip")
                        }
                    }

                    Text(
                        text = topic.tooltipSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.08f))
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = topic.visualFlow,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = { showPopover = false }) {
                            Text("Got It")
                        }
                        Spacer(Modifier.width(6.dp))
                        PrimaryCtaButton(
                            onClick = {
                                showPopover = false
                                onOpenHelpCenter(topicId)
                            },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Text("Open Full Guide")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun HelpCenterDialog(
    initialTopicId: HelpTopicId? = null,
    onTriggerAction: (HelpQuickAction) -> Unit,
    onDismiss: () -> Unit
) {
    val glass = LocalLiquidGlass.current
    var query by remember { mutableStateOf("") }
    var debouncedQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(HelpCategory.ALL) }
    var expandedTopicId by remember(initialTopicId) { mutableStateOf(initialTopicId) }

    LaunchedEffect(query) {
        if (query.isBlank()) {
            debouncedQuery = ""
        } else {
            delay(140L)
            debouncedQuery = query
        }
    }

    val filteredTopics = remember(debouncedQuery, selectedCategory) {
        val q = debouncedQuery.trim().lowercase()
        AetherHelpCatalog.filter { topic ->
            val catOk = selectedCategory == HelpCategory.ALL || topic.category == selectedCategory
            val qOk = q.isEmpty() ||
                topic.title.lowercase().contains(q) ||
                topic.tooltipSummary.lowercase().contains(q) ||
                topic.visualFlow.lowercase().contains(q) ||
                topic.steps.any { it.lowercase().contains(q) }
            catOk && qOk
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(40.dp),
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            tonalElevation = 10.dp,
            shadowElevation = 24.dp,
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.88f)
                .widthIn(max = 600.dp)
                .border(1.dp, glass.glassBorder, RoundedCornerShape(40.dp))
                .testTag("help_center_dialog")
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Help Center & Tutorials", style = MaterialTheme.typography.headlineSmall)
                        Text(
                            text = "How encryption, sharing, LAN E2EE, DLNA & picker work",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Close Help Center")
                    }
                }

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search PIN, Decoy, QR, DLNA, Photo Picker...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Filled.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("help_center_search_input")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HelpCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat.label) }
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (filteredTopics.isEmpty()) {
                        item(key = "help_empty") {
                            ContentSurfaceCard(
                                shape = RoundedCornerShape(20.dp),
                                tonalContainer = true
                            ) {
                                Column(modifier = Modifier.padding(20.dp)) {
                                    Text("No matching tutorials", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = "Try searching 'Vault', 'QR', 'ZIP', 'DLNA', or 'Picker'.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        items(
                            items = filteredTopics,
                            key = { it.id.name },
                            contentType = { "help_topic" }
                        ) { topic ->
                            val isExpanded = expandedTopicId == topic.id
                            ContentSurfaceCard(
                                shape = RoundedCornerShape(20.dp),
                                tonalContainer = isExpanded,
                                onClick = {
                                    expandedTopicId = if (isExpanded) null else topic.id
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .animateContentSize(tween(AetherMotion.EnterDurationMs, easing = AetherMotion.EaseOut))
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(topic.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = topic.category.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Text(text = topic.title, style = MaterialTheme.typography.titleSmall)
                                        }
                                        Icon(
                                            imageVector = if (isExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                            contentDescription = if (isExpanded) "Collapse" else "Expand"
                                        )
                                    }

                                    Text(
                                        text = topic.tooltipSummary,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )

                                    AnimatedVisibility(
                                        visible = isExpanded,
                                        enter = fadeIn(tween(AetherMotion.EnterDurationMs, easing = AetherMotion.EaseOut)) +
                                            expandVertically(tween(AetherMotion.EnterDurationMs, easing = AetherMotion.EaseOut)),
                                        exit = fadeOut(tween(AetherMotion.ExitDurationMs, easing = AetherMotion.EaseIn)) +
                                            shrinkVertically(tween(AetherMotion.ExitDurationMs, easing = AetherMotion.EaseIn))
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.08f))
                                                    .padding(10.dp)
                                            ) {
                                                Text(
                                                    text = topic.visualFlow,
                                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                            topic.steps.forEachIndexed { idx, step ->
                                                Text(
                                                    text = "${idx + 1}. $step",
                                                    style = MaterialTheme.typography.bodySmall
                                                )
                                            }
                                            topic.quickAction?.let { action ->
                                                PrimaryCtaButton(
                                                    onClick = {
                                                        onDismiss()
                                                        onTriggerAction(action)
                                                    },
                                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Text(action.label)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = {
                            onDismiss()
                            onTriggerAction(HelpQuickAction.REPLAY_WELCOME)
                        }
                    ) {
                        Text("Replay Welcome Tour")
                    }
                    TextButton(onClick = onDismiss) {
                        Text("Done")
                    }
                }
            }
        }
    }
}
