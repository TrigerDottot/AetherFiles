package com.example.ui.components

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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.prefs.FolderTargetKind
import com.example.data.prefs.ProtocolFolderTarget
import com.example.data.prefs.ProtocolScopeMode
import com.example.data.prefs.TrustedLanPeer
import com.example.data.prefs.WorkspacePreferences
import com.example.ui.theme.CrystalRadii
import com.example.ui.theme.LocalLiquidGlass
import com.example.ui.theme.crystalGroupedSurface

/**
 * Reusable dialog for configuring per-protocol folder sharing scopes (`ALL`, `SELECTED_FOLDERS`,
 * `SINGLE_FOLDER`) across DLNA, SFTP/WebDAV, and LAN E2EE, including SAF reconnect alerts.
 */
@Composable
fun ProtocolFolderScopeDialog(
    title: String,
    currentMode: ProtocolScopeMode,
    selectedTargets: List<ProtocolFolderTarget>,
    candidateFolders: List<ProtocolFolderTarget>,
    brokenSafTargets: List<ProtocolFolderTarget>,
    onAddSafFolder: () -> Unit,
    onReconnectSafTarget: (ProtocolFolderTarget) -> Unit,
    onDismiss: () -> Unit,
    onSave: (ProtocolScopeMode, List<ProtocolFolderTarget>) -> Unit
) {
    val glass = LocalLiquidGlass.current
    var mode by remember(title, currentMode) { mutableStateOf(currentMode) }
    var chosenIds by remember(title, selectedTargets) {
        mutableStateOf(selectedTargets.map { it.id }.toSet())
    }
    val mergedCandidates = remember(candidateFolders, selectedTargets) {
        (candidateFolders + selectedTargets).distinctBy { it.id }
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
                .widthIn(max = 520.dp)
                .border(1.dp, glass.glassBorder, RoundedCornerShape(40.dp))
                .testTag("protocol_folder_scope_dialog")
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(title, style = MaterialTheme.typography.titleLarge)

                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ProtocolScopeMode.entries.forEach { entry ->
                        val selected = mode == entry
                        FilterChip(
                            selected = selected,
                            onClick = {
                                mode = entry
                                if (entry == ProtocolScopeMode.SINGLE_FOLDER && chosenIds.size > 1) {
                                    chosenIds = setOf(chosenIds.first())
                                }
                            },
                            shape = RoundedCornerShape(999.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = glass.pillContainer,
                                labelColor = MaterialTheme.colorScheme.onSurface,
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            label = { Text(entry.label, maxLines = 1, softWrap = false) }
                        )
                    }
                }

                if (brokenSafTargets.isNotEmpty()) {
                    SafReconnectBanner(
                        brokenTargets = brokenSafTargets,
                        onReconnect = onReconnectSafTarget
                    )
                }

                if (mode == ProtocolScopeMode.ALL) {
                    Text(
                        text = "All eligible unencrypted Workspace and mounted folders are shared by this protocol.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (mode == ProtocolScopeMode.SINGLE_FOLDER) "Pick 1 folder" else "Pick 1 or more folders",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        SecondaryOutlineButton(
                            onClick = onAddSafFolder,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("scope_add_saf_btn")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Add External Folder", maxLines = 1)
                        }
                    }

                    if (mergedCandidates.isEmpty()) {
                        Text(
                            text = "No folders indexed yet. Add an External Folder or create a Workspace folder.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 260.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(mergedCandidates, key = { it.id }) { target ->
                                val isChecked = target.id in chosenIds
                                val isBroken = brokenSafTargets.any { it.id == target.id }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(
                                            if (isChecked) MaterialTheme.colorScheme.primary.copy(alpha = 0.11f)
                                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.30f)
                                        )
                                        .clickable {
                                            chosenIds = when (mode) {
                                                ProtocolScopeMode.SINGLE_FOLDER -> setOf(target.id)
                                                ProtocolScopeMode.SELECTED_FOLDERS ->
                                                    if (isChecked) chosenIds - target.id else chosenIds + target.id
                                                ProtocolScopeMode.ALL -> chosenIds
                                            }
                                        }
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (mode == ProtocolScopeMode.SINGLE_FOLDER) {
                                        RadioButton(
                                            selected = isChecked,
                                            onClick = { chosenIds = setOf(target.id) }
                                        )
                                    } else {
                                        Checkbox(
                                            checked = isChecked,
                                            onCheckedChange = { checked ->
                                                chosenIds = if (checked) chosenIds + target.id else chosenIds - target.id
                                            }
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = target.label,
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (isBroken) "SAF grant expired — Reconnect Folder" else target.kind.name.replace('_', ' '),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isBroken) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (isBroken) {
                                        TextButton(
                                            onClick = { onReconnectSafTarget(target) },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) { Text("Reconnect") }
                                    }
                                }
                            }
                        }
                    }
                }

                val selectedList = mergedCandidates.filter { it.id in chosenIds }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Spacer(Modifier.width(8.dp))
                    PrimaryCtaButton(
                        onClick = {
                            val finalTargets = if (mode == ProtocolScopeMode.SINGLE_FOLDER) selectedList.take(1) else selectedList
                            onSave(mode, finalTargets)
                        },
                        enabled = mode == ProtocolScopeMode.ALL || selectedList.isNotEmpty(),
                        modifier = Modifier.testTag("scope_save_btn")
                    ) { Text("Apply Scope") }
                }
            }
        }
    }
}

@Composable
fun SafReconnectBanner(
    brokenTargets: List<ProtocolFolderTarget>,
    onReconnect: (ProtocolFolderTarget) -> Unit,
    modifier: Modifier = Modifier
) {
    val firstBroken = brokenTargets.firstOrNull() ?: return
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Icon(
                Icons.Filled.WarningAmber,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "${brokenTargets.size} folder permission(s) expired",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
        }
        TextButton(
            onClick = { onReconnect(firstBroken) },
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("reconnect_saf_folder_btn")
        ) {
            Text("Reconnect Folder", maxLines = 1)
        }
    }
}

/**
 * Progressive-disclosure DLNA configuration panel inside the DLNA Media Server card.
 */
@Composable
fun DlnaSettingsAccordion(
    preferences: WorkspacePreferences,
    brokenSafTargets: List<ProtocolFolderTarget>,
    onUpdateDlnaConfig: (ProtocolScopeMode, List<ProtocolFolderTarget>, Boolean, Boolean, Boolean, String) -> Unit,
    onOpenFolderScopePicker: () -> Unit,
    onReconnectSafTarget: (ProtocolFolderTarget) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    var serverNameDraft by remember(preferences.dlnaServerName) { mutableStateOf(preferences.dlnaServerName) }
    val scopeBadge = when (preferences.dlnaScopeMode) {
        ProtocolScopeMode.ALL -> "All Media"
        ProtocolScopeMode.SINGLE_FOLDER -> "1 Folder"
        ProtocolScopeMode.SELECTED_FOLDERS -> "${preferences.dlnaSelectedFolders.size} Folders"
    }

    if (brokenSafTargets.isNotEmpty()) {
        SafReconnectBanner(brokenTargets = brokenSafTargets, onReconnect = onReconnectSafTarget)
    }

    CrystalAccordionSection(
        title = "DLNA Folders, Filters & Name",
        badgeText = scopeBadge,
        expanded = expanded,
        onToggle = { expanded = !expanded },
        headerTag = "dlna_settings_toggle"
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = serverNameDraft,
                onValueChange = { serverNameDraft = it },
                label = { Text("DLNA Server Name") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            SecondaryOutlineButton(
                onClick = {
                    onUpdateDlnaConfig(
                        preferences.dlnaScopeMode,
                        preferences.dlnaSelectedFolders,
                        preferences.dlnaAllowVideo,
                        preferences.dlnaAllowAudio,
                        preferences.dlnaAllowImages,
                        serverNameDraft.trim().ifBlank { "AetherFiles Media Server" }
                    )
                },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            ) { Text("Save") }
        }

        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = preferences.dlnaAllowVideo,
                onClick = {
                    onUpdateDlnaConfig(
                        preferences.dlnaScopeMode,
                        preferences.dlnaSelectedFolders,
                        !preferences.dlnaAllowVideo,
                        preferences.dlnaAllowAudio,
                        preferences.dlnaAllowImages,
                        preferences.dlnaServerName
                    )
                },
                label = { Text("Video") }
            )
            FilterChip(
                selected = preferences.dlnaAllowAudio,
                onClick = {
                    onUpdateDlnaConfig(
                        preferences.dlnaScopeMode,
                        preferences.dlnaSelectedFolders,
                        preferences.dlnaAllowVideo,
                        !preferences.dlnaAllowAudio,
                        preferences.dlnaAllowImages,
                        preferences.dlnaServerName
                    )
                },
                label = { Text("Audio") }
            )
            FilterChip(
                selected = preferences.dlnaAllowImages,
                onClick = {
                    onUpdateDlnaConfig(
                        preferences.dlnaScopeMode,
                        preferences.dlnaSelectedFolders,
                        preferences.dlnaAllowVideo,
                        preferences.dlnaAllowAudio,
                        !preferences.dlnaAllowImages,
                        preferences.dlnaServerName
                    )
                },
                label = { Text("Photos") }
            )
        }

        SecondaryOutlineButton(
            onClick = onOpenFolderScopePicker,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("dlna_select_folders_btn")
        ) {
            Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Shared Folders ($scopeBadge)")
        }
    }
}

/**
 * Dialog for picking a custom LAN E2EE incoming directory (Workspace, SAF tree, or default `LAN_Inbox`).
 */
@Composable
fun InboxFolderPickerDialog(
    candidateFolders: List<ProtocolFolderTarget>,
    currentInbox: ProtocolFolderTarget?,
    onAddSafFolder: () -> Unit,
    onResetDefault: () -> Unit,
    onSelectInbox: (ProtocolFolderTarget) -> Unit,
    onDismiss: () -> Unit
) {
    val validInboxTargets = remember(candidateFolders) {
        candidateFolders.filter {
            it.kind == FolderTargetKind.WORKSPACE_DIR ||
                it.kind == FolderTargetKind.DEVICE_DIR ||
                it.kind == FolderTargetKind.SAF_TREE ||
                (it.kind == FolderTargetKind.CUSTOM_FOLDER && it.pathOrUri.isNotBlank())
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(40.dp),
        title = { Text("LAN Inbox Folder") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Received files save here unless Auto-Seal to Vault is turned on.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                SecondaryOutlineButton(
                    onClick = onAddSafFolder,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Pick External SAF Folder")
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    item(key = "default_inbox") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .crystalGroupedSurface(shape = RoundedCornerShape(CrystalRadii.control))
                                .clickable {
                                    onResetDefault()
                                    onDismiss()
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = currentInbox == null, onClick = {
                                onResetDefault()
                                onDismiss()
                            })
                            Text("Default (Workspace / LAN_Inbox)", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    items(validInboxTargets, key = { it.id }) { target ->
                        val selected = currentInbox?.id == target.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .crystalGroupedSurface(shape = RoundedCornerShape(CrystalRadii.control))
                                .clickable {
                                    onSelectInbox(target)
                                    onDismiss()
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = selected, onClick = {
                                onSelectInbox(target)
                                onDismiss()
                            })
                            Icon(Icons.Filled.Folder, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(target.label, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

/**
 * Dialog for renaming or revoking persisted Trusted LAN Peers.
 */
@Composable
fun TrustedPeersManageDialog(
    trustedPeers: List<TrustedLanPeer>,
    onRenamePeer: (String, String) -> Unit,
    onRemovePeer: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var editingPeer by remember { mutableStateOf<TrustedLanPeer?>(null) }
    var renameText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(40.dp),
        title = { Text("Manage Trusted Peers") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (trustedPeers.isEmpty()) {
                    Text(
                        text = "No trusted peers saved yet. Enable 'Remember peer' when accepting a transfer.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(trustedPeers, key = { it.publicKeyFingerprint }) { peer ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .crystalGroupedSurface(shape = RoundedCornerShape(CrystalRadii.control))
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Filled.VerifiedUser,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(peer.deviceName, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(peer.publicKeyFingerprint.take(16), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton(
                                    onClick = {
                                        editingPeer = peer
                                        renameText = peer.deviceName
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Filled.Edit, contentDescription = "Rename ${peer.deviceName}", modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = { onRemovePeer(peer.publicKeyFingerprint) },
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Revoke ${peer.deviceName}", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
                editingPeer?.let { peer ->
                    HorizontalDivider()
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = renameText,
                            onValueChange = { renameText = it },
                            label = { Text("Peer Label") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        SecondaryOutlineButton(
                            onClick = {
                                if (renameText.isNotBlank()) {
                                    onRenamePeer(peer.publicKeyFingerprint, renameText.trim())
                                }
                                editingPeer = null
                            }
                        ) { Text("Save") }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Done") } }
    )
}
