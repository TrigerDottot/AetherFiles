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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.example.network.CloudProvider
import com.example.network.DlnaServerStatus
import com.example.network.LanTransferState
import com.example.network.RemoteEntry
import com.example.ui.components.AetherMotion
import com.example.ui.components.AetherSwitch
import com.example.ui.components.GlassCard
import com.example.ui.components.PrimaryCtaButton
import com.example.ui.components.SecondaryOutlineButton
import com.example.ui.components.formatBytes
import com.example.ui.components.formatTimestamp
import com.google.android.gms.ads.nativead.NativeAd

@Composable
fun ConnectSyncScreen(
    cloudConnections: List<CloudConnectionEntity>,
    activeRemoteConn: CloudConnectionEntity?,
    remoteEntries: List<RemoteEntry>,
    isRemoteLoading: Boolean,
    localFiles: List<FileWithTags>,
    lanState: LanTransferState,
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
    onSendLanFile: (String, Int, String, IndexedFileEntity) -> Unit,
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
    var lanSendTarget by remember { mutableStateOf<Pair<String, Int>?>(null) }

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
        modifier = modifier.fillMaxSize()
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
                    text = "Cloud & Remote Mounts",
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = {
                            tutorialInitialProvider = null
                            showCloudTutorialDialog = true
                        },
                        modifier = Modifier.testTag("cloud_tutorial_btn")
                    ) {
                        Icon(Icons.Filled.HelpOutline, contentDescription = "Cloud sync & OAuth tutorial")
                    }
                    IconButton(onClick = onTriggerBackgroundSync, modifier = Modifier.testTag("sync_now_btn")) {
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
                GlassCard(shape = RoundedCornerShape(24.dp)) {
                    Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("No linked cloud or server endpoints", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Connect Google Drive, OneDrive, iCloud WebDAV, SFTP, or WebDAV servers with Keystore-encrypted credentials and periodic WorkManager sync.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(
                            onClick = {
                                tutorialInitialProvider = null
                                showCloudTutorialDialog = true
                            },
                            contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("cloud_empty_tutorial_btn")
                        ) {
                            Icon(Icons.Filled.HelpOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("View OAuth Token & Cloud Sync Tutorial")
                        }
                    }
                }
            }
        } else {
            items(cloudConnections, key = { "conn_${it.id}" }) { conn ->
                GlassCard(shape = RoundedCornerShape(24.dp)) {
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
                GlassCard(shape = RoundedCornerShape(40.dp), elevated = true) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Remote: ${activeRemoteConn.displayName}", style = MaterialTheme.typography.titleLarge)
                            TextButton(onClick = onCloseRemoteBrowser) { Text("Close") }
                        }
                        if (isRemoteLoading) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Text("Fetching remote directory...", style = MaterialTheme.typography.bodySmall)
                            }
                        } else if (remoteEntries.isEmpty()) {
                            Text("No remote files returned.", style = MaterialTheme.typography.bodySmall)
                        } else {
                            remoteEntries.take(15).forEach { entry ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(entry.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            text = (if (entry.isDirectory) "Directory" else formatBytes(entry.sizeBytes)).uppercase(),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (!entry.isDirectory) {
                                        TextButton(onClick = { onDownloadRemoteEntry(entry) }) {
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
            GlassCard(shape = RoundedCornerShape(40.dp)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Filled.WifiTethering, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text("LAN E2EE Transfer", style = MaterialTheme.typography.titleLarge)
                                Text(
                                    text = lanState.statusMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        AetherSwitch(
                            checked = lanState.isServerRunning,
                            onCheckedChange = { onToggleLanServer() },
                            modifier = Modifier.testTag("lan_toggle_switch")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "ENDPOINT: ${lanState.localIp}:${if (lanState.listenPort > 0) lanState.listenPort else "—"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "PAIRING PIN: ${lanState.pairingPin}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        IconButton(onClick = onRegenerateLanPin) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Rotate pairing PIN")
                        }
                    }

                    if (lanState.discoveredPeers.isNotEmpty()) {
                        Text("DISCOVERED LAN PEERS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        lanState.discoveredPeers.forEach { peer ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Filled.Devices, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Column {
                                        Text(peer.serviceName, style = MaterialTheme.typography.bodyMedium)
                                        Text("${peer.host}:${peer.port}", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                                SecondaryOutlineButton(onClick = { lanSendTarget = peer.host to peer.port }) {
                                    Icon(Icons.Filled.Send, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Send")
                                }
                            }
                        }
                    } else {
                        SecondaryOutlineButton(
                            onClick = { lanSendTarget = lanState.localIp to (lanState.listenPort.takeIf { it > 0 } ?: 9443) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Send File to Manual IP / Port")
                        }
                    }
                }
            }
        }

        item(key = "dlna_card") {
            GlassCard(shape = RoundedCornerShape(40.dp)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Filled.CastConnected, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text("DLNA Media Server", style = MaterialTheme.typography.titleLarge)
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
                                                ?: "Share video, audio & photos to Smart TVs on Wi-Fi"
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
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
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
                        Text(
                            text = "UPNP DESCRIPTOR: ${dlnaStatus.streamUrl}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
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
                GlassCard(shape = RoundedCornerShape(32.dp), shadowElevation = 10.dp) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Recent Sync & Transfer Activity",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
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

    lanSendTarget?.let { (initialHost, initialPort) ->
        LanSendDialog(
            initialHost = initialHost,
            initialPort = initialPort,
            initialPin = lanState.pairingPin,
            files = localFiles.map { it.file },
            onDismiss = { lanSendTarget = null },
            onSend = { host, port, pin, file ->
                onSendLanFile(host, port, pin, file)
                lanSendTarget = null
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
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CloudProvider.entries.forEach { p ->
                        FilterChip(
                            selected = provider == p,
                            onClick = {
                                provider = p
                                host = p.endpointHint
                                portText = p.defaultPort.toString()
                            },
                            label = { Text(p.name.replace("_", " ")) }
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

@Composable
private fun LanSendDialog(
    initialHost: String,
    initialPort: Int,
    initialPin: String,
    files: List<IndexedFileEntity>,
    onDismiss: () -> Unit,
    onSend: (String, Int, String, IndexedFileEntity) -> Unit
) {
    var host by remember { mutableStateOf(initialHost) }
    var port by remember { mutableStateOf(initialPort.toString()) }
    var pin by remember { mutableStateOf(initialPin) }
    val localOnly = files.filter { !it.isEncrypted }
    var selectedFile by remember { mutableStateOf(localOnly.firstOrNull()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(40.dp),
        title = { Text("Send File via LAN E2EE") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = host, onValueChange = { host = it }, label = { Text("Peer IP") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = port, onValueChange = { port = it }, label = { Text("Port") }, singleLine = true, modifier = Modifier.width(88.dp))
                }
                OutlinedTextField(value = pin, onValueChange = { pin = it }, label = { Text("6-Digit E2EE Pairing PIN") }, singleLine = true)
                Text("SELECT FILE", style = MaterialTheme.typography.labelSmall)
                localOnly.take(5).forEach { file ->
                    FilterChip(
                        selected = selectedFile?.uriString == file.uriString,
                        onClick = { selectedFile = file },
                        label = { Text(file.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    )
                }
            }
        },
        confirmButton = {
            PrimaryCtaButton(
                onClick = {
                    val target = selectedFile ?: return@PrimaryCtaButton
                    onSend(host, port.toIntOrNull() ?: 9443, pin, target)
                },
                enabled = selectedFile != null && pin.isNotBlank()
            ) { Text("Send E2EE") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
