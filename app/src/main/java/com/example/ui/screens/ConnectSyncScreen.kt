package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CastConnected
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.EnhancedEncryption
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.ads.LiquidGlassNativeAdCard
import com.example.data.db.CloudConnectionEntity
import com.example.data.db.FileWithTags
import com.example.data.db.IndexedFileEntity
import com.example.data.db.TransferRecordEntity
import com.example.data.prefs.TrustedLanPeer
import com.example.network.CloudProvider
import com.example.network.DlnaServerStatus
import com.example.network.LanQrPayload
import com.example.network.LanTransferState
import com.example.network.RemoteEntry
import com.example.ui.components.AetherInfoTooltipButton
import com.example.ui.components.AetherMotion
import com.example.ui.components.AetherSwitch
import com.example.ui.components.ContentSurfaceCard
import com.example.ui.components.CrystalAccordionSection
import com.example.ui.components.HelpTopicId
import com.example.ui.components.LanBatchFilePickerDialog
import com.example.ui.components.LanBatchTarget
import com.example.ui.components.LanE2eeSectionCard
import com.example.ui.components.LanPairingQrDialog
import com.example.ui.components.LanQrScannerDialog
import com.example.ui.components.LegacyLanManualPinDialog
import com.example.ui.components.PrimaryCtaButton
import com.example.ui.components.SecondaryOutlineButton
import com.example.ui.components.formatBytes
import com.example.ui.components.formatTimestamp
import com.example.ui.theme.CrystalRadii
import com.example.ui.theme.LocalLiquidGlass
import com.example.ui.theme.crystalHazeSource
import com.example.ui.theme.crystalGroupedSurface
import com.google.android.gms.ads.nativead.NativeAd

@Composable
fun ConnectSyncScreen(
    cloudConnections: List<CloudConnectionEntity>,
    activeRemoteConn: CloudConnectionEntity?,
    remoteEntries: List<RemoteEntry>,
    isRemoteLoading: Boolean,
    localFiles: List<FileWithTags>,
    lanState: LanTransferState,
    trustedLanPeers: List<TrustedLanPeer> = emptyList(),
    dlnaStatus: DlnaServerStatus,
    transferRecords: List<TransferRecordEntity>,
    nativeAd: NativeAd? = null,
    onRequestNativeAd: () -> Unit = {},
    onSaveConnection: (CloudProvider, String, String, Int, String, String, String, Boolean, Boolean, String) -> Unit,
    onToggleConnectionE2ee: (CloudConnectionEntity, Boolean, String?) -> Unit = { _, _, _ -> },
    onDeleteConnection: (Long) -> Unit,
    onBrowseConnection: (CloudConnectionEntity) -> Unit,
    onCloseRemoteBrowser: () -> Unit,
    onDownloadRemoteEntry: (RemoteEntry) -> Unit,
    onUploadLocalFile: (CloudConnectionEntity, IndexedFileEntity) -> Unit,
    onTriggerBackgroundSync: () -> Unit,
    onToggleLanServer: () -> Unit,
    onRegenerateLanPin: () -> Unit,
    onRegenerateLanQr: () -> Unit = {},
    onSendLanFile: (String, Int, String, IndexedFileEntity) -> Unit,
    onSendLanBatchInteractive: (String, Int, String, List<IndexedFileEntity>) -> Unit = { _, _, _, _ -> },
    onSendLanBatchQr: (LanQrPayload, List<IndexedFileEntity>) -> Unit = { _, _ -> },
    onCancelLanTransfer: () -> Unit = {},
    onRemoveTrustedLanPeer: (String) -> Unit = {},
    onOpenHelpCenter: (HelpTopicId) -> Unit = {},
    onToggleDlna: () -> Unit,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(Unit) { onRequestNativeAd() }
    val context = LocalContext.current
    var showAddCloudDialog by remember { mutableStateOf(false) }
    var showCloudTutorialDialog by remember { mutableStateOf(false) }
    var tutorialInitialProvider by remember { mutableStateOf<CloudProvider?>(null) }
    var e2eeEditConn by remember { mutableStateOf<CloudConnectionEntity?>(null) }
    var uploadTargetConn by remember { mutableStateOf<CloudConnectionEntity?>(null) }
    var showLanReceiveQr by remember { mutableStateOf(false) }
    var showLanQrScanner by remember { mutableStateOf(false) }
    var lanBatchTarget by remember { mutableStateOf<LanBatchTarget?>(null) }
    var lanManualLegacyTarget by remember { mutableStateOf<Pair<String, Int>?>(null) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        onToggleDlna()
    }

    fun startOrStopDlnaSafely() {
        if (!dlnaStatus.isRunning && !dlnaStatus.isInitializing && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }
        onToggleDlna()
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier.fillMaxSize().crystalHazeSource(zIndex = 1f)
    ) {
        item(key = "connect_header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "Cloud, LAN & DLNA",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Drive, OneDrive, iCloud, SFTP, WebDAV, LAN transfers, and UPnP streaming",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item(key = "cloud_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Cloud & Servers",
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    AetherInfoTooltipButton(
                        topicId = HelpTopicId.CLOUD_E2EE_OAUTH,
                        onOpenHelpCenter = onOpenHelpCenter,
                        contentDescription = "How Cloud Sync & E2EE works"
                    )
                    IconButton(
                        onClick = onTriggerBackgroundSync,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("sync_now_btn")
                    ) {
                        Icon(Icons.Filled.Sync, contentDescription = "Run background sync")
                    }
                    PrimaryCtaButton(
                        onClick = { showAddCloudDialog = true },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("add_cloud_btn")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add", style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
                    }
                }
            }
        }

        if (cloudConnections.isEmpty()) {
            item(key = "cloud_empty") {
                ContentSurfaceCard(
                    shape = RoundedCornerShape(CrystalRadii.card),
                    tonalContainer = true
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(CrystalRadii.badge))
                                    .background(MaterialTheme.colorScheme.primaryContainer)
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "No linked mounts",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }
                        Text(
                            text = "Connect Google Drive, OneDrive, iCloud, SFTP, or WebDAV servers. Credentials are sealed in Android Keystore for background sync.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SecondaryOutlineButton(
                                onClick = {
                                    tutorialInitialProvider = null
                                    showCloudTutorialDialog = true
                                },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("cloud_empty_tutorial_btn")
                            ) {
                                Icon(Icons.Filled.HelpOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("OAuth & Sync Guide", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        } else {
            items(cloudConnections, key = { "conn_${it.id}" }) { conn ->
                ContentSurfaceCard(shape = RoundedCornerShape(24.dp)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.Cloud, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(conn.displayName, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "${conn.provider} / ${conn.hostOrEndpoint}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = conn.statusMessage + if (conn.lastSyncedAt > 0) " / ${formatTimestamp(conn.lastSyncedAt)}" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (conn.encryptBeforeUpload) {
                                    Box(
                                        modifier = Modifier
                                            .padding(top = 4.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
                                            .padding(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = "E2EE Before Upload Active",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                            IconButton(
                                onClick = { e2eeEditConn = conn },
                                modifier = Modifier.testTag("conn_e2ee_btn_${conn.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.EnhancedEncryption,
                                    contentDescription = "Configure E2EE cloud encryption",
                                    tint = if (conn.encryptBeforeUpload) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { onDeleteConnection(conn.id) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Remove connection")
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SecondaryOutlineButton(
                                onClick = { onBrowseConnection(conn) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Browse")
                            }
                            SecondaryOutlineButton(
                                onClick = { uploadTargetConn = conn },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Upload")
                            }
                        }
                    }
                }
            }
        }

        if (activeRemoteConn != null) {
            item(key = "remote_browser") {
                ContentSurfaceCard(shape = RoundedCornerShape(CrystalRadii.featureCard)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Remote: ${activeRemoteConn.displayName}",
                                style = MaterialTheme.typography.titleLarge,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = onCloseRemoteBrowser,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) { Text("Close") }
                        }
                        if (isRemoteLoading) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .crystalGroupedSurface()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Text("Fetching remote directory...", style = MaterialTheme.typography.bodySmall)
                            }
                        } else if (remoteEntries.isEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .crystalGroupedSurface()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = activeRemoteConn.statusMessage.ifBlank {
                                        "No remote files returned. Check endpoint or credentials."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                SecondaryOutlineButton(
                                    onClick = { onBrowseConnection(activeRemoteConn) },
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                    modifier = Modifier.testTag("connect_retry_remote_btn")
                                ) {
                                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Retry Connection")
                                }
                            }
                        } else {
                            remoteEntries.take(15).forEach { entry ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(entry.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            text = if (entry.isDirectory) "Directory" else formatBytes(entry.sizeBytes),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (!entry.isDirectory) {
                                        TextButton(
                                            onClick = { onDownloadRemoteEntry(entry) },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Text("Download")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item(key = "lan_e2ee_card") {
            LanE2eeSectionCard(
                lanState = lanState,
                trustedPeers = trustedLanPeers,
                onToggleLanServer = onToggleLanServer,
                onShowReceiveQr = { showLanReceiveQr = true },
                onOpenQrScanner = { showLanQrScanner = true },
                onSelectPeerForSend = { peer ->
                    lanBatchTarget = LanBatchTarget.InteractivePeer(peer.host, peer.port, peer.serviceName)
                },
                onOpenManualIpSend = {
                    lanManualLegacyTarget = lanState.localIp to (lanState.listenPort.takeIf { it > 0 } ?: 9443)
                },
                onRegeneratePin = onRegenerateLanPin,
                onRemoveTrustedPeer = onRemoveTrustedLanPeer,
                onCancelTransfer = onCancelLanTransfer,
                onOpenHelpCenter = onOpenHelpCenter
            )
        }

        item(key = "dlna_card") {
            var showDlnaEndpoint by remember { mutableStateOf(false) }
            ContentSurfaceCard(shape = RoundedCornerShape(CrystalRadii.featureCard)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Filled.CastConnected, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "DLNA Media Server",
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                AnimatedContent(
                                    targetState = when {
                                        dlnaStatus.isInitializing -> "init"
                                        dlnaStatus.isRunning -> "running"
                                        else -> "idle"
                                    },
                                    transitionSpec = {
                                        fadeIn(tween(AetherMotion.EnterDurationMs, easing = AetherMotion.EaseOut)) togetherWith
                                            fadeOut(tween(AetherMotion.ExitDurationMs, easing = AetherMotion.EaseOut))
                                    },
                                    label = "dlna_status_transition"
                                ) { stateKey ->
                                    Text(
                                        text = when (stateKey) {
                                            "init" -> dlnaStatus.statusMessage.ifBlank { "Initializing DLNA service..." }
                                            "running" -> "Streaming ${dlnaStatus.sharedMediaCount} media item(s)"
                                            else -> dlnaStatus.statusMessage.takeIf { it.isNotBlank() }
                                                ?: "Stream video, audio & photos to Smart TVs"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (stateKey == "init") {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            AetherInfoTooltipButton(
                                topicId = HelpTopicId.DLNA_STREAMING,
                                onOpenHelpCenter = onOpenHelpCenter,
                                contentDescription = "How DLNA Smart TV streaming works"
                            )
                            if (dlnaStatus.isInitializing) {
                                CircularProgressIndicator(
                                    modifier = Modifier
                                        .size(18.dp)
                                        .testTag("dlna_initializing_spinner"),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            AetherSwitch(
                                checked = dlnaStatus.isRunning || dlnaStatus.isInitializing,
                                onCheckedChange = { startOrStopDlnaSafely() },
                                enabled = !dlnaStatus.isInitializing,
                                modifier = Modifier.testTag("dlna_toggle_switch")
                            )
                        }
                    }
                    if (dlnaStatus.isRunning && dlnaStatus.streamUrl.isNotEmpty()) {
                        CrystalAccordionSection(
                            title = "UPnP Endpoint Details",
                            badgeText = "Active",
                            expanded = showDlnaEndpoint,
                            onToggle = { showDlnaEndpoint = !showDlnaEndpoint }
                        ) {
                            Text(
                                text = "UPnP descriptor: ${dlnaStatus.streamUrl}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }

        if (nativeAd != null) {
            item(key = "connect_native_ad") {
                LiquidGlassNativeAdCard(nativeAd = nativeAd)
            }
        }

        if (transferRecords.isNotEmpty()) {
            item(key = "transfer_log_card") {
                var showTransferLog by remember { mutableStateOf(false) }
                ContentSurfaceCard(shape = RoundedCornerShape(CrystalRadii.featureCard)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp)
                    ) {
                        CrystalAccordionSection(
                            title = "Recent Sync & Transfers",
                            subtitle = "Latest: ${transferRecords.first().fileName}",
                            badgeText = "${transferRecords.size}",
                            leadingIcon = Icons.Filled.History,
                            expanded = showTransferLog,
                            onToggle = { showTransferLog = !showTransferLog },
                            headerTag = "connect_transfer_log_toggle"
                        ) {
                            val visibleRecords = transferRecords.take(8)
                            visibleRecords.forEachIndexed { idx, rec ->
                                if (idx > 0) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(rec.fileName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            text = "${rec.direction} / ${rec.peerOrProvider} / ${formatTimestamp(rec.timestamp)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = rec.status,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddCloudDialog) {
        AddCloudConnectionDialog(
            onDismiss = { showAddCloudDialog = false },
            onOpenTutorial = { p ->
                tutorialInitialProvider = p
                showCloudTutorialDialog = true
            },
            onSave = { provider, name, host, port, user, secret, path, autoSync, encryptBeforeUpload, cloudPassphrase ->
                onSaveConnection(provider, name, host, port, user, secret, path, autoSync, encryptBeforeUpload, cloudPassphrase)
                showAddCloudDialog = false
            }
        )
    }

    e2eeEditConn?.let { targetConn ->
        ConfigureCloudE2eeDialog(
            connection = targetConn,
            onDismiss = { e2eeEditConn = null },
            onSave = { enabled, passphrase ->
                onToggleConnectionE2ee(targetConn, enabled, passphrase)
                e2eeEditConn = null
            }
        )
    }

    if (showCloudTutorialDialog) {
        CloudSyncTutorialDialog(
            initialProvider = tutorialInitialProvider,
            onDismiss = { showCloudTutorialDialog = false }
        )
    }

    uploadTargetConn?.let { conn ->
        SelectLocalFileDialog(
            title = "Upload to ${conn.displayName}",
            files = localFiles.map { it.file },
            onDismiss = { uploadTargetConn = null },
            onSelect = { file ->
                onUploadLocalFile(conn, file)
                uploadTargetConn = null
            }
        )
    }

    if (showLanReceiveQr) {
        LanPairingQrDialog(
            deviceName = lanState.deviceName,
            localIp = lanState.localIp,
            listenPort = lanState.listenPort,
            fingerprint = lanState.deviceFingerprint,
            qrUri = lanState.qrPairingUri,
            onRegenerateQr = onRegenerateLanQr,
            onDismiss = { showLanReceiveQr = false }
        )
    }

    if (showLanQrScanner) {
        LanQrScannerDialog(
            onScanned = { qrPayload ->
                showLanQrScanner = false
                lanBatchTarget = LanBatchTarget.QrPeer(qrPayload)
            },
            onDismiss = { showLanQrScanner = false }
        )
    }

    lanBatchTarget?.let { target ->
        LanBatchFilePickerDialog(
            target = target,
            files = localFiles.map { it.file },
            onDismiss = { lanBatchTarget = null },
            onSendBatch = { selected ->
                when (target) {
                    is LanBatchTarget.InteractivePeer -> {
                        onSendLanBatchInteractive(target.host, target.port, target.peerName, selected)
                    }
                    is LanBatchTarget.QrPeer -> {
                        onSendLanBatchQr(target.payload, selected)
                    }
                }
                lanBatchTarget = null
            }
        )
    }

    lanManualLegacyTarget?.let { (initialHost, initialPort) ->
        LegacyLanManualPinDialog(
            initialHost = initialHost,
            initialPort = initialPort,
            initialPin = lanState.pairingPin,
            files = localFiles.map { it.file },
            onDismiss = { lanManualLegacyTarget = null },
            onSend = { host, port, pin, file ->
                onSendLanFile(host, port, pin, file)
                lanManualLegacyTarget = null
            }
        )
    }
}

@Composable
private fun AddCloudConnectionDialog(
    onDismiss: () -> Unit,
    onOpenTutorial: (CloudProvider) -> Unit,
    onSave: (CloudProvider, String, String, Int, String, String, String, Boolean, Boolean, String) -> Unit
) {
    var provider by remember { mutableStateOf(CloudProvider.WEBDAV) }
    var displayName by remember { mutableStateOf("") }
    var host by remember { mutableStateOf(provider.endpointHint) }
    var portText by remember { mutableStateOf(provider.defaultPort.toString()) }
    var username by remember { mutableStateOf("") }
    var secret by remember { mutableStateOf("") }
    var remotePath by remember { mutableStateOf("/") }
    var autoSync by remember { mutableStateOf(true) }
    var encryptBeforeUpload by remember { mutableStateOf(false) }
    var cloudPassphrase by remember { mutableStateOf("") }
    var showCloudPassphrase by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(40.dp),
        title = { Text("Add Cloud / Server Mount") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val glass = LocalLiquidGlass.current
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CloudProvider.entries.forEach { p ->
                        val isSelected = provider == p
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                provider = p
                                host = p.endpointHint
                                portText = p.defaultPort.toString()
                            },
                            shape = RoundedCornerShape(999.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = glass.pillContainer,
                                labelColor = MaterialTheme.colorScheme.onSurface,
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isSelected,
                                borderColor = glass.pillBorder,
                                selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.50f)
                            ),
                            label = { Text(p.name.replace("_", " "), maxLines = 1, softWrap = false) }
                        )
                    }
                }
                InlineProviderTokenHint(
                    provider = provider,
                    onOpenFullGuide = { onOpenTutorial(provider) }
                )
                OutlinedTextField(value = displayName, onValueChange = { displayName = it }, label = { Text("Label") }, singleLine = true)
                OutlinedTextField(value = host, onValueChange = { host = it }, label = { Text("Host / Endpoint URL") }, singleLine = true)
                if (provider == CloudProvider.SFTP || provider == CloudProvider.WEBDAV || provider == CloudProvider.ICLOUD) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = username,
                            onValueChange = { username = it },
                            label = { Text("Username") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = portText,
                            onValueChange = { portText = it },
                            label = { Text("Port") },
                            singleLine = true,
                            modifier = Modifier.width(84.dp)
                        )
                    }
                }
                OutlinedTextField(
                    value = secret,
                    onValueChange = { secret = it },
                    label = {
                        Text(
                            if (provider == CloudProvider.GOOGLE_DRIVE || provider == CloudProvider.ONEDRIVE)
                                "OAuth Bearer Token" else "Password / Token"
                        )
                    },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true
                )
                OutlinedTextField(value = remotePath, onValueChange = { remotePath = it }, label = { Text("Remote Path") }, singleLine = true)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = autoSync, onCheckedChange = { autoSync = it })
                    Text("Enable persistent background sync", style = MaterialTheme.typography.bodySmall)
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Encrypt before upload (E2EE)", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Seals uploads into password-locked .aethervault before leaving your device",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    AetherSwitch(
                        checked = encryptBeforeUpload,
                        onCheckedChange = { encryptBeforeUpload = it },
                        modifier = Modifier.testTag("cloud_e2ee_switch")
                    )
                }
                AnimatedVisibility(
                    visible = encryptBeforeUpload,
                    enter = fadeIn(tween(AetherMotion.EnterDurationMs, easing = AetherMotion.EaseOut)) +
                        expandVertically(tween(AetherMotion.EnterDurationMs, easing = AetherMotion.EaseOut)),
                    exit = fadeOut(tween(AetherMotion.ExitDurationMs, easing = AetherMotion.EaseOut)) +
                        shrinkVertically(tween(AetherMotion.ExitDurationMs, easing = AetherMotion.EaseOut))
                ) {
                    OutlinedTextField(
                        value = cloudPassphrase,
                        onValueChange = { cloudPassphrase = it },
                        label = { Text("Zero-Knowledge Sync Passphrase") },
                        supportingText = { Text("At least 4 characters. Stored locally in Keystore; never sent to cloud.") },
                        visualTransformation = if (showCloudPassphrase) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showCloudPassphrase = !showCloudPassphrase }) {
                                Icon(
                                    imageVector = if (showCloudPassphrase) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = if (showCloudPassphrase) "Hide passphrase" else "Show passphrase"
                                )
                            }
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("cloud_e2ee_passphrase_input")
                    )
                }
            }
        },
        confirmButton = {
            PrimaryCtaButton(
                onClick = {
                    onSave(
                        provider,
                        displayName,
                        host,
                        portText.toIntOrNull() ?: provider.defaultPort,
                        username,
                        secret,
                        remotePath,
                        autoSync,
                        encryptBeforeUpload,
                        cloudPassphrase
                    )
                },
                enabled = !encryptBeforeUpload || cloudPassphrase.length >= 4
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun ConfigureCloudE2eeDialog(
    connection: CloudConnectionEntity,
    onDismiss: () -> Unit,
    onSave: (Boolean, String?) -> Unit
) {
    var enabled by remember(connection.id) { mutableStateOf(connection.encryptBeforeUpload) }
    var passphrase by remember(connection.id) { mutableStateOf("") }
    var showPassphrase by remember { mutableStateOf(false) }
    val hasExistingPass = connection.encryptedCloudPassphrase.isNotBlank()

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(40.dp),
        title = { Text("Cloud Upload Encryption") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "When enabled for ${connection.displayName}, files are encrypted locally into .aethervault (AES-256-GCM) before upload and decrypted automatically upon download.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Encrypt before upload", style = MaterialTheme.typography.titleSmall)
                    AetherSwitch(checked = enabled, onCheckedChange = { enabled = it })
                }
                if (enabled) {
                    OutlinedTextField(
                        value = passphrase,
                        onValueChange = { passphrase = it },
                        label = {
                            Text(if (hasExistingPass) "New Passphrase (leave blank to keep current)" else "Encryption Passphrase")
                        },
                        visualTransformation = if (showPassphrase) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPassphrase = !showPassphrase }) {
                                Icon(
                                    imageVector = if (showPassphrase) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = if (showPassphrase) "Hide passphrase" else "Show passphrase"
                                )
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            PrimaryCtaButton(
                onClick = {
                    val passArg = if (passphrase.isNotBlank()) passphrase else null
                    onSave(enabled, passArg)
                },
                enabled = !enabled || hasExistingPass || passphrase.length >= 4
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun SelectLocalFileDialog(
    title: String,
    files: List<IndexedFileEntity>,
    onDismiss: () -> Unit,
    onSelect: (IndexedFileEntity) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(40.dp),
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val localOnly = files.filter { !it.isEncrypted }
                if (localOnly.isEmpty()) {
                    Text("No local files available.")
                } else {
                    localOnly.take(10).forEach { file ->
                        SecondaryOutlineButton(
                            onClick = { onSelect(file) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("${file.displayName} (${formatBytes(file.sizeBytes)})", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
