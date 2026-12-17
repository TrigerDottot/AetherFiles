package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.db.CloudConnectionEntity
import com.example.data.prefs.FolderScopeResolver
import com.example.data.prefs.ProtocolFolderTarget
import com.example.data.prefs.ProtocolScopeMode
import com.example.data.prefs.SshAuthMode
import com.example.data.prefs.SyncConflictPolicy
import com.example.data.prefs.SyncDirection
import com.example.network.GeneratedSshKey
import com.example.network.RemoteEntryDetails
import com.example.network.SshKeyType
import com.example.ui.theme.LocalLiquidGlass

/**
 * Dialog for configuring SSH private-key authentication (`Ed25519`, `RSA 2048/4096`) or
 * importing an OpenSSH / PKCS#8 PEM key sealed inside Android Keystore.
 */
@Composable
fun SshKeySetupDialog(
    connection: CloudConnectionEntity,
    generatedKey: GeneratedSshKey?,
    onGenerateKey: (SshKeyType, String) -> Unit,
    onClearGenerated: () -> Unit,
    onSave: (SshAuthMode, String, String?) -> Unit,
    onDismiss: () -> Unit
) {
    val glass = LocalLiquidGlass.current
    val clipboard = LocalClipboardManager.current
    var authMode by remember(connection.id) {
        mutableStateOf(
            runCatching { SshAuthMode.valueOf(connection.authMode) }.getOrDefault(SshAuthMode.PASSWORD)
        )
    }
    var privateKeyPem by remember(connection.id) { mutableStateOf("") }
    var passphrase by remember(connection.id) { mutableStateOf("") }
    var showPassphrase by remember { mutableStateOf(false) }

    LaunchedEffect(generatedKey) {
        if (generatedKey != null) {
            authMode = SshAuthMode.SSH_KEY
            privateKeyPem = generatedKey.privateKeyPem
        }
    }

    val hasExistingKey = connection.encryptedSshPrivateKey.isNotBlank()

    AlertDialog(
        onDismissRequest = {
            onClearGenerated()
            onDismiss()
        },
        shape = RoundedCornerShape(40.dp),
        title = { Text("SSH Key Authentication") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SshAuthMode.entries.forEach { mode ->
                        val selected = authMode == mode
                        FilterChip(
                            selected = selected,
                            onClick = { authMode = mode },
                            shape = RoundedCornerShape(999.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = glass.pillContainer,
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer
                            ),
                            label = { Text(mode.label, maxLines = 1, softWrap = false) }
                        )
                    }
                }

                if (authMode == SshAuthMode.PASSWORD) {
                    Text(
                        text = "Uses the stored server password or token for ${connection.displayName}.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    if (connection.sshPublicKeyFingerprint.isNotBlank()) {
                        Text(
                            text = "Active Key: ${connection.sshPublicKeyFingerprint}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    Text("Generate New Key Pair", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SshKeyType.entries.forEach { keyType ->
                            SecondaryOutlineButton(
                                onClick = {
                                    val comment = "${connection.username.ifBlank { "aether" }}@aetherfiles"
                                    onGenerateKey(keyType, comment)
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("ssh_gen_${keyType.name.lowercase()}")
                            ) {
                                Icon(Icons.Filled.Key, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(keyType.label, maxLines = 1)
                            }
                        }
                    }

                    if (generatedKey != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f))
                                .padding(10.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Add to ~/.ssh/authorized_keys",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    IconButton(
                                        onClick = {
                                            clipboard.setText(AnnotatedString(generatedKey.publicKeyAuthorizedLine))
                                        },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(Icons.Filled.ContentCopy, contentDescription = "Copy SSH public key", modifier = Modifier.size(18.dp))
                                    }
                                }
                                Text(
                                    text = generatedKey.sha256Fingerprint,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace)
                                )
                                SelectionContainer {
                                    Text(
                                        text = generatedKey.publicKeyAuthorizedLine,
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                        maxLines = 3
                                    )
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = privateKeyPem,
                        onValueChange = { privateKeyPem = it },
                        label = {
                            Text(
                                if (hasExistingKey && privateKeyPem.isBlank()) {
                                    "Paste New OpenSSH / PEM Key (optional)"
                                } else {
                                    "OpenSSH / PKCS#8 Private Key"
                                }
                            )
                        },
                        minLines = 3,
                        maxLines = 5,
                        textStyle = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ssh_private_key_input")
                    )

                    OutlinedTextField(
                        value = passphrase,
                        onValueChange = { passphrase = it },
                        label = { Text("Key Passphrase (optional)") },
                        singleLine = true,
                        visualTransformation = if (showPassphrase) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPassphrase = !showPassphrase }) {
                                Icon(
                                    imageVector = if (showPassphrase) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = if (showPassphrase) "Hide passphrase" else "Show passphrase"
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            PrimaryCtaButton(
                onClick = {
                    onSave(authMode, privateKeyPem, passphrase.takeIf { it.isNotBlank() })
                    onDismiss()
                },
                enabled = authMode == SshAuthMode.PASSWORD || hasExistingKey || privateKeyPem.isNotBlank(),
                modifier = Modifier.testTag("ssh_save_btn")
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    onClearGenerated()
                    onDismiss()
                }
            ) { Text("Cancel") }
        }
    )
}

/**
 * Dialog for configuring two-way/one-way sync rules, conflict policy, folder scope,
 * and zero-knowledge Vault remote backups (`/VaultBackup`).
 */
@Composable
fun RemoteSyncRulesDialog(
    connection: CloudConnectionEntity,
    brokenSafTargets: List<ProtocolFolderTarget>,
    onOpenScopePicker: () -> Unit,
    onReconnectSaf: (ProtocolFolderTarget) -> Unit,
    onSave: (SyncDirection, SyncConflictPolicy, ProtocolScopeMode, List<ProtocolFolderTarget>, Boolean, String?) -> Unit,
    onDismiss: () -> Unit
) {
    val glass = LocalLiquidGlass.current
    var direction by remember(connection.id) {
        mutableStateOf(
            runCatching { SyncDirection.valueOf(connection.syncDirection) }.getOrDefault(SyncDirection.TWO_WAY)
        )
    }
    var conflictPolicy by remember(connection.id) {
        mutableStateOf(
            runCatching { SyncConflictPolicy.valueOf(connection.conflictPolicy) }.getOrDefault(SyncConflictPolicy.KEEP_NEWER)
        )
    }
    val currentScopeMode = remember(connection.scopeMode) {
        runCatching { ProtocolScopeMode.valueOf(connection.scopeMode) }.getOrDefault(ProtocolScopeMode.ALL)
    }
    val currentTargets = remember(connection.scopedFoldersJson) {
        FolderScopeResolver.decodeTargets(connection.scopedFoldersJson)
    }
    var backupVault by remember(connection.id) { mutableStateOf(connection.backupVaultEnabled) }
    var vaultPassphrase by remember(connection.id) { mutableStateOf("") }
    var showPassphrase by remember { mutableStateOf(false) }
    val hasSavedE2eePass = connection.encryptedCloudPassphrase.isNotBlank()
    val scopeBadge = when (currentScopeMode) {
        ProtocolScopeMode.ALL -> "All Eligible"
        ProtocolScopeMode.SINGLE_FOLDER -> currentTargets.firstOrNull()?.label ?: "1 Folder"
        ProtocolScopeMode.SELECTED_FOLDERS -> "${currentTargets.size} Folder(s)"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(40.dp),
        title = { Text("Sync Rules & Vault Backup") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (brokenSafTargets.isNotEmpty()) {
                    SafReconnectBanner(brokenTargets = brokenSafTargets, onReconnect = onReconnectSaf)
                }

                Text("Sync Direction", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SyncDirection.entries.forEach { entry ->
                        FilterChip(
                            selected = direction == entry,
                            onClick = { direction = entry },
                            shape = RoundedCornerShape(999.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = glass.pillContainer,
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer
                            ),
                            label = { Text(entry.label, maxLines = 1, softWrap = false) }
                        )
                    }
                }

                Text("Conflict Resolution", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SyncConflictPolicy.entries.forEach { policy ->
                        FilterChip(
                            selected = conflictPolicy == policy,
                            onClick = { conflictPolicy = policy },
                            shape = RoundedCornerShape(999.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = glass.pillContainer,
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer
                            ),
                            label = { Text(policy.label, maxLines = 1, softWrap = false) }
                        )
                    }
                }

                SecondaryOutlineButton(
                    onClick = onOpenScopePicker,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sync_rules_choose_folders_btn")
                ) {
                    Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Choose Folders ($scopeBadge)")
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Backup Real Vault (/VaultBackup)", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Uploads Real Vault files as zero-knowledge UUID .aethervault blobs. Decoy Vault stays local-only.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    AetherSwitch(
                        checked = backupVault,
                        onCheckedChange = { backupVault = it },
                        modifier = Modifier.testTag("sync_rules_vault_backup_switch")
                    )
                }

                if (backupVault) {
                    OutlinedTextField(
                        value = vaultPassphrase,
                        onValueChange = { vaultPassphrase = it },
                        label = {
                            Text(
                                if (hasSavedE2eePass) "Passphrase (leave blank to reuse E2EE key)"
                                else "Vault Backup E2EE Passphrase"
                            )
                        },
                        singleLine = true,
                        visualTransformation = if (showPassphrase) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPassphrase = !showPassphrase }) {
                                Icon(
                                    imageVector = if (showPassphrase) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = if (showPassphrase) "Hide passphrase" else "Show passphrase"
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            PrimaryCtaButton(
                onClick = {
                    val passArg = vaultPassphrase.takeIf { it.isNotBlank() }
                    onSave(direction, conflictPolicy, currentScopeMode, currentTargets, backupVault, passArg)
                    onDismiss()
                },
                enabled = !backupVault || hasSavedE2eePass || vaultPassphrase.length >= 4,
                modifier = Modifier.testTag("sync_rules_save_btn")
            ) { Text("Save Rules") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun RemoteEntryDetailsDialog(
    details: RemoteEntryDetails,
    onDismiss: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(40.dp),
        title = { Text("Remote File Details") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(details.entry.name, style = MaterialTheme.typography.titleSmall)
                Text(
                    text = "Path: ${details.entry.remotePathOrId}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Size: ${formatBytes(details.entry.sizeBytes)} • Modified: ${formatTimestamp(details.entry.lastModifiedMs)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                details.sha256Hex?.let { hash ->
                    HorizontalDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("SHA-256", style = MaterialTheme.typography.labelMedium)
                        IconButton(
                            onClick = { clipboard.setText(AnnotatedString(hash)) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = "Copy SHA-256", modifier = Modifier.size(18.dp))
                        }
                    }
                    SelectionContainer {
                        Text(
                            text = hash,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace)
                        )
                    }
                }
            }
        },
        confirmButton = { PrimaryCtaButton(onClick = onDismiss) { Text("Done") } }
    )
}

@Composable
fun CreateRemoteFolderDialog(
    currentSubPath: String,
    onCreate: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var folderName by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(40.dp),
        title = { Text("New Remote Folder") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Create inside /${currentSubPath.trim('/')}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = folderName,
                    onValueChange = { folderName = it },
                    label = { Text("Folder Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            PrimaryCtaButton(
                onClick = {
                    if (folderName.isNotBlank()) {
                        onCreate(folderName.trim())
                        onDismiss()
                    }
                },
                enabled = folderName.isNotBlank()
            ) { Text("Create") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
