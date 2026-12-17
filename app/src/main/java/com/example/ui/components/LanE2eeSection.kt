package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.db.IndexedFileEntity
import com.example.data.prefs.ProtocolFolderTarget
import com.example.data.prefs.ProtocolScopeMode
import com.example.data.prefs.TrustedLanPeer
import com.example.data.prefs.WorkspacePreferences
import com.example.network.LanPeer
import com.example.network.LanQrPayload
import com.example.network.LanTransferState
import com.example.ui.lumo.components.otptextfield.OutlinedOTPTextField
import com.example.ui.lumo.components.otptextfield.rememberOtpState
import com.example.ui.theme.CrystalRadii
import com.example.ui.theme.LocalLiquidGlass
import com.example.ui.theme.crystalGroupedSurface

/**
 * Interactive Wi-Fi LAN E2EE hero card supporting one-tap mDNS peer pairing (4-digit SAS match code),
 * instant `aetherlan://v2` QR code display/scanning, trusted peer badges, and legacy OTP fallback.
 */
@Composable
fun LanE2eeSectionCard(
    lanState: LanTransferState,
    trustedPeers: List<TrustedLanPeer>,
    preferences: WorkspacePreferences = WorkspacePreferences(),
    brokenSafTargets: List<ProtocolFolderTarget> = emptyList(),
    onToggleLanServer: () -> Unit,
    onShowReceiveQr: () -> Unit,
    onOpenQrScanner: () -> Unit,
    onSelectPeerForSend: (LanPeer) -> Unit,
    onOpenManualIpSend: () -> Unit,
    onRegeneratePin: () -> Unit,
    onRemoveTrustedPeer: (String) -> Unit,
    onManageTrustedPeers: () -> Unit = {},
    onOpenLanShareScope: () -> Unit = {},
    onOpenLanInboxPicker: () -> Unit = {},
    onToggleLanAutoSeal: (Boolean) -> Unit = {},
    onToggleLanAutoAccept: (Boolean) -> Unit = {},
    onReconnectSafTarget: (ProtocolFolderTarget) -> Unit = {},
    onCancelTransfer: () -> Unit,
    onOpenHelpCenter: (HelpTopicId) -> Unit
) {
    var showManualFallback by remember { mutableStateOf(false) }
    var showLanSettings by remember { mutableStateOf(false) }

    HeroGlassCard(
        shape = RoundedCornerShape(CrystalRadii.featureCard),
        cornerRadiusHint = CrystalRadii.featureCard
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.WifiTethering, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "LAN E2EE Transfer",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = lanState.statusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AetherInfoTooltipButton(
                        topicId = HelpTopicId.LAN_E2EE,
                        onOpenHelpCenter = onOpenHelpCenter,
                        contentDescription = "How plug-n-play LAN E2EE works"
                    )
                    AetherSwitch(
                        checked = lanState.isServerRunning,
                        onCheckedChange = { onToggleLanServer() },
                        modifier = Modifier.testTag("lan_toggle_switch")
                    )
                }
            }

            // Plug-n-Play Pairing Row: Show QR & Scan QR
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SecondaryOutlineButton(
                    onClick = onShowReceiveQr,
                    enabled = lanState.isServerRunning && lanState.qrPairingUri.isNotBlank(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("lan_show_qr_btn")
                ) {
                    Icon(Icons.Filled.QrCode2, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Receive QR", maxLines = 1)
                }
                PrimaryCtaButton(
                    onClick = onOpenQrScanner,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("lan_scan_qr_btn")
                ) {
                    Icon(Icons.Filled.QrCodeScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Scan QR Send", maxLines = 1)
                }
            }

            // Live Encrypted Transfer Progress
            lanState.activeTransfer?.let { prog ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.09f))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${prog.phase} (${prog.currentFileIndex}/${prog.totalFiles})",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "${prog.currentFileName} -> ${prog.peerName}",
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        prog.matchCode?.let { code ->
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.primary)
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "Code $code",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            }
                        }
                    }
                    LinearProgressIndicator(
                        progress = { prog.fraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val speedLabel = if (prog.bytesPerSecond > 0) " (${formatBytes(prog.bytesPerSecond)}/s)" else ""
                        Text(
                            text = "${formatBytes(prog.bytesTransferred)} / ${formatBytes(prog.totalBytes)}$speedLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(onClick = onCancelTransfer, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                            Text("Cancel")
                        }
                    }
                }
            }

            // Nearby Peers or Actionable Offline Receiver Guidance
            if (lanState.discoveredPeers.isNotEmpty()) {
                Text(
                    text = "Nearby Wi-Fi peers (one-tap match code)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                lanState.discoveredPeers.forEach { peer ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .crystalGroupedSurface(shape = RoundedCornerShape(CrystalRadii.control))
                            .clickable { onSelectPeerForSend(peer) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Filled.Devices, contentDescription = null, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(peer.serviceName, style = MaterialTheme.typography.bodyMedium)
                                Text("${peer.host}:${peer.port}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        SecondaryOutlineButton(
                            onClick = { onSelectPeerForSend(peer) },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Filled.Send, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Send")
                        }
                    }
                }
            } else if (lanState.isServerRunning) {
                Text(
                    text = "Scanning local Wi-Fi for nearby AetherFiles devices... Or use Receive QR / Scan QR anytime.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .crystalGroupedSurface(shape = RoundedCornerShape(CrystalRadii.control))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Receiver is offline. Turn it on to receive encrypted Wi-Fi transfers.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    SecondaryOutlineButton(
                        onClick = onToggleLanServer,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("lan_turn_on_btn")
                    ) {
                        Text("Turn On", maxLines = 1, softWrap = false)
                    }
                }
            }

            // Trusted Devices
            if (trustedPeers.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Trusted devices",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (preferences.lanAutoAcceptTrustedPeers) {
                                Text(
                                    text = "• Auto-Accept",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        TextButton(
                            onClick = onManageTrustedPeers,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("lan_manage_peers_btn")
                        ) { Text("Manage") }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        trustedPeers.forEach { trusted ->
                            InputChip(
                                selected = true,
                                onClick = onManageTrustedPeers,
                                leadingIcon = {
                                    Icon(Icons.Filled.VerifiedUser, contentDescription = null, modifier = Modifier.size(15.dp))
                                },
                                trailingIcon = {
                                    IconButton(
                                        onClick = { onRemoveTrustedPeer(trusted.publicKeyFingerprint) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(Icons.Filled.Close, contentDescription = "Forget ${trusted.deviceName}", modifier = Modifier.size(15.dp))
                                    }
                                },
                                label = { Text("${trusted.deviceName} (${trusted.publicKeyFingerprint.take(5)})", maxLines = 1) }
                            )
                        }
                    }
                }
            }

            if (brokenSafTargets.isNotEmpty()) {
                SafReconnectBanner(brokenTargets = brokenSafTargets, onReconnect = onReconnectSafTarget)
            }

            // LAN Scope, Inbox & Auto-Seal Controls
            val lanScopeBadge = when (preferences.lanShareScopeMode) {
                ProtocolScopeMode.ALL -> "All Files"
                ProtocolScopeMode.SINGLE_FOLDER -> "1 Folder"
                ProtocolScopeMode.SELECTED_FOLDERS -> "${preferences.lanSharedFolders.size} Folders"
            }
            CrystalAccordionSection(
                title = "LAN Folders, Inbox & Vault Seal",
                badgeText = if (preferences.lanAutoSealToVault) "Auto-Seal" else lanScopeBadge,
                expanded = showLanSettings,
                onToggle = { showLanSettings = !showLanSettings },
                headerTag = "lan_settings_toggle"
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SecondaryOutlineButton(
                        onClick = onOpenLanShareScope,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("lan_share_scope_btn")
                    ) {
                        Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Share: $lanScopeBadge", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    SecondaryOutlineButton(
                        onClick = onOpenLanInboxPicker,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("lan_inbox_picker_btn")
                    ) {
                        Icon(Icons.Filled.Inbox, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = preferences.lanInboxFolder?.label?.substringAfter(": ") ?: "Inbox: Default",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto-Seal Incoming to Vault", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Encrypts incoming files immediately; promotes to PIN Vault on unlock",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    AetherSwitch(
                        checked = preferences.lanAutoSealToVault,
                        onCheckedChange = onToggleLanAutoSeal,
                        modifier = Modifier.testTag("lan_auto_seal_switch")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Auto-Accept Trusted Peers", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Skip match-code confirmation for saved ECDH peer fingerprints",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    AetherSwitch(
                        checked = preferences.lanAutoAcceptTrustedPeers,
                        onCheckedChange = onToggleLanAutoAccept,
                        modifier = Modifier.testTag("lan_auto_accept_switch")
                    )
                }
            }

            // Progressive-Disclosure Manual IP / Legacy PIN Fallback
            CrystalAccordionSection(
                title = "Manual IP & Legacy PIN Fallback",
                badgeText = if (lanState.isServerRunning) "PIN Ready" else "Offline",
                expanded = showManualFallback,
                onToggle = { showManualFallback = !showManualFallback },
                headerTag = "lan_manual_fallback_toggle"
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Endpoint: ${lanState.localIp}:${if (lanState.listenPort > 0) lanState.listenPort else "—"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Legacy PIN: ${lanState.pairingPin}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    IconButton(
                        onClick = onRegeneratePin,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Rotate legacy PIN")
                    }
                }
                SecondaryOutlineButton(
                    onClick = onOpenManualIpSend,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Send via Manual IP / Port")
                }
            }
        }
    }
}

sealed interface LanBatchTarget {
    data class InteractivePeer(val host: String, val port: Int, val peerName: String) : LanBatchTarget
    data class QrPeer(val payload: LanQrPayload) : LanBatchTarget
}

@Composable
fun LanBatchFilePickerDialog(
    target: LanBatchTarget,
    files: List<IndexedFileEntity>,
    onDismiss: () -> Unit,
    onSendBatch: (List<IndexedFileEntity>) -> Unit
) {
    val glass = LocalLiquidGlass.current
    val localOnly = remember(files) { files.filter { !it.isEncrypted } }
    var selectedUris by remember(target) {
        mutableStateOf(localOnly.firstOrNull()?.uriString?.let { setOf(it) } ?: emptySet())
    }
    var customHost by remember(target) {
        mutableStateOf(
            when (target) {
                is LanBatchTarget.InteractivePeer -> target.host
                is LanBatchTarget.QrPeer -> target.payload.host
            }
        )
    }
    var customPort by remember(target) {
        mutableStateOf(
            when (target) {
                is LanBatchTarget.InteractivePeer -> target.port.toString()
                is LanBatchTarget.QrPeer -> target.payload.port.toString()
            }
        )
    }

    val targetLabel = when (target) {
        is LanBatchTarget.InteractivePeer -> target.peerName
        is LanBatchTarget.QrPeer -> "${target.payload.deviceName} (QR Paired)"
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(40.dp),
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            tonalElevation = 8.dp,
            shadowElevation = 24.dp,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 500.dp)
                .border(1.dp, glass.glassBorder, RoundedCornerShape(40.dp))
                .testTag("lan_batch_send_dialog")
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Send Encrypted to $targetLabel", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = if (target is LanBatchTarget.QrPeer) {
                        "QR authenticated via ECDH P-256. Pick 1 or more files to send immediately."
                    } else {
                        "Pick 1 or more files. Receiver will see a matching 4-digit code and one-tap Accept prompt."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (target is LanBatchTarget.InteractivePeer) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = customHost,
                            onValueChange = { customHost = it },
                            label = { Text("Peer IP") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = customPort,
                            onValueChange = { customPort = it },
                            label = { Text("Port") },
                            singleLine = true,
                            modifier = Modifier.width(88.dp)
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))

                if (localOnly.isEmpty()) {
                    Text("No unencrypted local workspace files available.", style = MaterialTheme.typography.bodySmall)
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(localOnly.take(30), key = { it.uriString }) { file ->
                            val checked = file.uriString in selectedUris
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(
                                        if (checked) MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
                                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.30f)
                                    )
                                    .clickable {
                                        selectedUris = if (checked) selectedUris - file.uriString else selectedUris + file.uriString
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { on ->
                                        selectedUris = if (on) selectedUris + file.uriString else selectedUris - file.uriString
                                    }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(file.displayName, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(formatBytes(file.sizeBytes), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }

                val selectedList = localOnly.filter { it.uriString in selectedUris }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Spacer(Modifier.width(8.dp))
                    PrimaryCtaButton(
                        onClick = { onSendBatch(selectedList) },
                        enabled = selectedList.isNotEmpty()
                    ) {
                        Icon(Icons.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Send ${selectedList.size} E2EE")
                    }
                }
            }
        }
    }
}

@Composable
fun LegacyLanManualPinDialog(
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
        title = { Text("Legacy PIN LAN Transfer") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = host, onValueChange = { host = it }, label = { Text("Peer IP") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = port, onValueChange = { port = it }, label = { Text("Port") }, singleLine = true, modifier = Modifier.width(88.dp))
                }
                val otpState = rememberOtpState(length = 6, initialOtp = initialPin)
                Text("Legacy 6-Digit PIN", style = MaterialTheme.typography.labelMedium)
                OutlinedOTPTextField(
                    state = otpState,
                    autoFocus = false,
                    onComplete = { pin = it },
                    modifier = Modifier.testTag("lan_legacy_otp_input")
                )
                androidx.compose.runtime.LaunchedEffect(otpState.code) {
                    val trimmed = otpState.code.filter { it.isDigit() }
                    if (trimmed.isNotEmpty()) {
                        pin = trimmed
                    }
                }
                Text("Select file", style = MaterialTheme.typography.labelMedium)
                localOnly.take(5).forEach { file ->
                    androidx.compose.material3.FilterChip(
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
            ) { Text("Send") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
