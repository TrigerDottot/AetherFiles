package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CastConnected
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.db.CloudConnectionEntity
import com.example.data.db.FileWithTags
import com.example.data.db.IndexedFileEntity
import com.example.data.db.TransferRecordEntity
import com.example.network.CloudProvider
import com.example.network.DlnaServerStatus
import com.example.network.LanTransferState
import com.example.network.RemoteEntry
import com.example.ui.components.GlassCard
import com.example.ui.components.formatBytes
import com.example.ui.components.formatTimestamp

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
    onSaveConnection: (CloudProvider, String, String, Int, String, String, String, Boolean) -> Unit,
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
    val context = LocalContext.current
    var showAddCloudDialog by remember { mutableStateOf(false) }
    var uploadTargetConn by remember { mutableStateOf<CloudConnectionEntity?>(null) }
    var lanSendTarget by remember { mutableStateOf<Pair<String, Int>?>(null) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        onToggleDlna()
    }

    fun startOrStopDlnaSafely() {
        if (!dlnaStatus.isRunning && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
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
        item(key = "connect_hero") {
            GlassCard(shape = RoundedCornerShape(26.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(164.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_cloud_mesh_1796207877757),
                        contentDescription = "Cloud and LAN Sync Mesh",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Black.copy(alpha = 0.20f), Color(0xFF060B16).copy(alpha = 0.88f))
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Cloud, LAN & DLNA",
                            style = MaterialTheme.typography.headlineSmall,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Drive · OneDrive · iCloud · SFTP · WebDAV · E2EE LAN · UPnP",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFCBD5E1)
                        )
                    }
                }
            }
        }

        // Cloud & Remote Sync Section
        item(key = "cloud_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Cloud & Remote Mounts", style = MaterialTheme.typography.titleLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    IconButton(onClick = onTriggerBackgroundSync, modifier = Modifier.testTag("sync_now_btn")) {
                        Icon(Icons.Filled.Sync, contentDescription = "Run background sync")
                    }
                    Button(
                        onClick = { showAddCloudDialog = true },
                        modifier = Modifier.testTag("add_cloud_btn")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add")
                    }
                }
            }
        }

        if (cloudConnections.isEmpty()) {
            item(key = "cloud_empty") {
                GlassCard(shape = RoundedCornerShape(20.dp)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("No linked cloud or server endpoints", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Connect Google Drive, OneDrive, iCloud WebDAV, SFTP, or WebDAV servers with Keystore-encrypted credentials and periodic WorkManager sync.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(cloudConnections, key = { "conn_${it.id}" }) { conn ->
                GlassCard(shape = RoundedCornerShape(20.dp)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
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
                                    text = "${conn.provider} · ${conn.hostOrEndpoint}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = conn.statusMessage + if (conn.lastSyncedAt > 0) " · ${formatTimestamp(conn.lastSyncedAt)}" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(onClick = { onDeleteConnection(conn.id) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Remove connection")
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { onBrowseConnection(conn) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Browse")
                            }
                            OutlinedButton(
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

        // Active Remote Browser Panel
        if (activeRemoteConn != null) {
            item(key = "remote_browser") {
                GlassCard(shape = RoundedCornerShape(22.dp), elevated = true) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Remote: ${activeRemoteConn.displayName}", style = MaterialTheme.typography.titleMedium)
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
                                            text = if (entry.isDirectory) "Directory" else formatBytes(entry.sizeBytes),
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

        // LAN E2EE Peer-to-Peer Sharing
        item(key = "lan_e2ee_card") {
            GlassCard(shape = RoundedCornerShape(22.dp)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.WifiTethering, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text("LAN E2EE Transfer", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = lanState.statusMessage,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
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
                                text = "Endpoint: ${lanState.localIp}:${if (lanState.listenPort > 0) lanState.listenPort else "—"}",
                                style = MaterialTheme.typography.labelMedium
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.tertiary)
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "AES-256-GCM Pairing PIN: ${lanState.pairingPin}",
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
                        Text("Discovered LAN Peers", style = MaterialTheme.typography.labelLarge)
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
                                OutlinedButton(onClick = { lanSendTarget = peer.host to peer.port }) {
                                    Icon(Icons.Filled.Send, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Send")
                                }
                            }
                        }
                    } else {
                        OutlinedButton(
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

        // DLNA / UPnP Media Server
        item(key = "dlna_card") {
            GlassCard(shape = RoundedCornerShape(22.dp)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Filled.CastConnected, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text("DLNA Media Server", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = if (dlnaStatus.isRunning) {
                                        "Streaming ${dlnaStatus.sharedMediaCount} media item(s)"
                                    } else {
                                        "Share video, audio & photos to Smart TVs on Wi-Fi"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = dlnaStatus.isRunning,
                            onCheckedChange = { startOrStopDlnaSafely() },
                            modifier = Modifier.testTag("dlna_toggle_switch")
                        )
                    }
                    if (dlnaStatus.isRunning && dlnaStatus.streamUrl.isNotEmpty()) {
                        Text(
                            text = "UPnP Descriptor: ${dlnaStatus.streamUrl}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // Transfer & Sync History
        if (transferRecords.isNotEmpty()) {
            item(key = "transfer_header") {
                Text("Encrypted Transfer & Sync Log", style = MaterialTheme.typography.titleMedium)
            }
            items(transferRecords.take(8), key = { "tr_${it.id}" }) { rec ->
                GlassCard(shape = RoundedCornerShape(16.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(rec.fileName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                text = "${rec.direction} · ${rec.peerOrProvider} · ${formatTimestamp(rec.timestamp)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = rec.status,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }

    if (showAddCloudDialog) {
        AddCloudConnectionDialog(
            onDismiss = { showAddCloudDialog = false },
            onSave = { provider, name, host, port, user, secret, path, autoSync ->
                onSaveConnection(provider, name, host, port, user, secret, path, autoSync)
                showAddCloudDialog = false
            }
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
    onSave: (CloudProvider, String, String, Int, String, String, String, Boolean) -> Unit
) {
    var provider by remember { mutableStateOf(CloudProvider.WEBDAV) }
    var displayName by remember { mutableStateOf("") }
    var host by remember { mutableStateOf(provider.endpointHint) }
    var portText by remember { mutableStateOf(provider.defaultPort.toString()) }
    var username by remember { mutableStateOf("") }
    var secret by remember { mutableStateOf("") }
    var remotePath by remember { mutableStateOf("/") }
    var autoSync by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Cloud / Server Mount") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    provider,
                    displayName,
                    host,
                    portText.toIntOrNull() ?: provider.defaultPort,
                    username,
                    secret,
                    remotePath,
                    autoSync
                )
            }) { Text("Save") }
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
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val localOnly = files.filter { it.sourceType == "LOCAL_WORKSPACE" }
                if (localOnly.isEmpty()) {
                    Text("No local workspace files available.")
                } else {
                    localOnly.take(10).forEach { file ->
                        OutlinedButton(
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
    val localOnly = files.filter { it.sourceType == "LOCAL_WORKSPACE" }
    var selectedFile by remember { mutableStateOf(localOnly.firstOrNull()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Send File via LAN E2EE") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = host, onValueChange = { host = it }, label = { Text("Peer IP") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = port, onValueChange = { port = it }, label = { Text("Port") }, singleLine = true, modifier = Modifier.width(88.dp))
                }
                OutlinedTextField(value = pin, onValueChange = { pin = it }, label = { Text("6-Digit E2EE Pairing PIN") }, singleLine = true)
                Text("Select File:", style = MaterialTheme.typography.labelLarge)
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
            Button(
                onClick = {
                    val target = selectedFile ?: return@Button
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
