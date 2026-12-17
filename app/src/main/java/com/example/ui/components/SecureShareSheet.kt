package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EnhancedEncryption
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.db.FileWithTags
import com.example.data.db.IndexedFileEntity
import com.example.data.repo.PortableExportFormat
import com.example.ui.theme.LocalLiquidGlass
import kotlinx.coroutines.launch

/**
 * Secure sharing sheet supporting temporary decrypted copies, password-locked `.aethervault` (`AEF2`),
 * and universal WinZip AES-256 `.zip` containers.
 */
@Composable
fun SecureShareDialog(
    item: FileWithTags,
    onPrepareDecryptedShare: suspend (IndexedFileEntity) -> Uri?,
    onPrepareEncryptedShare: suspend (String, PortableExportFormat, String) -> Result<Uri>,
    onOpenHelpCenter: (HelpTopicId) -> Unit = {},
    onSuppressNextBackgroundLock: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val glass = LocalLiquidGlass.current

    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }

    var showPasswordLockForm by remember { mutableStateOf(false) }
    var selectedFormat by remember { mutableStateOf(PortableExportFormat.AETHER_VAULT) }
    var passphrase by remember { mutableStateOf("") }
    var showPassphrase by remember { mutableStateOf(false) }
    var isWorking by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = { if (!isWorking) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(AetherMotion.EnterDurationMs, easing = AetherMotion.EaseOut)) +
                scaleIn(initialScale = 0.95f, animationSpec = tween(AetherMotion.EnterDurationMs, easing = AetherMotion.EaseOut)),
            exit = fadeOut(tween(AetherMotion.ExitDurationMs, easing = AetherMotion.EaseOut))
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
                    .animateContentSize(tween(AetherMotion.PreviewSettleMs, easing = AetherMotion.EaseInOut))
                    .border(1.dp, glass.glassBorder, RoundedCornerShape(40.dp))
                    .testTag("secure_share_dialog")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = if (item.file.isEncrypted) Icons.Filled.Shield else Icons.Filled.Share,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (item.file.isEncrypted) "Share Encrypted File" else "Share File Safely",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "${item.file.displayName} (${formatBytes(item.file.sizeBytes)})",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        AetherInfoTooltipButton(
                            topicId = HelpTopicId.SHARING_ENCRYPTED,
                            onOpenHelpCenter = onOpenHelpCenter,
                            contentDescription = "How encrypted sharing works"
                        )
                    }

                    Text(
                        text = if (item.file.isEncrypted) {
                            "Vault files are encrypted to this device. Choose whether to send a readable copy or seal it with a shared password or keyword for the recipient."
                        } else {
                            "Send this file directly or lock it with a password before sharing."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    // Option 1: Send Decrypted / Direct
                    ContentSurfaceCard(
                        shape = RoundedCornerShape(16.dp),
                        tonalContainer = true,
                        enabled = !isWorking,
                        onClick = {
                            scope.launch {
                                isWorking = true
                                errorMsg = null
                                val uri = onPrepareDecryptedShare(item.file)
                                isWorking = false
                                if (uri != null) {
                                    val share = Intent(Intent.ACTION_SEND).apply {
                                        type = item.file.mimeType
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    runCatching {
                                        onSuppressNextBackgroundLock()
                                        context.startActivity(Intent.createChooser(share, "Share ${item.file.displayName}"))
                                    }
                                    onDismiss()
                                } else {
                                    errorMsg = "Unable to prepare decrypted file for sharing"
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("share_decrypted_option")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = if (item.file.isEncrypted) Icons.Filled.LockOpen else Icons.Filled.Share,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (item.file.isEncrypted) "Send Temporary Decrypted Copy" else "Share Unencrypted File",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = if (item.file.isEncrypted) {
                                        "Recipient opens it directly without a password"
                                    } else {
                                        "Send immediately via another app"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // Option 2: Password-Lock & Share
                    ContentSurfaceCard(
                        shape = RoundedCornerShape(16.dp),
                        tonalContainer = true,
                        enabled = !isWorking,
                        onClick = { showPasswordLockForm = !showPasswordLockForm },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("share_password_locked_option")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.EnhancedEncryption,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Password-Lock & Share",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = "Protect with a password or keyword as .aethervault or AES-256 .zip",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = showPasswordLockForm,
                        enter = fadeIn(tween(AetherMotion.EnterDurationMs, easing = AetherMotion.EaseOut)) +
                            expandVertically(tween(AetherMotion.EnterDurationMs, easing = AetherMotion.EaseOut)),
                        exit = fadeOut(tween(AetherMotion.ExitDurationMs, easing = AetherMotion.EaseOut)) +
                            shrinkVertically(tween(AetherMotion.ExitDurationMs, easing = AetherMotion.EaseOut))
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))

                            Text(
                                text = "Export format",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = selectedFormat == PortableExportFormat.AETHER_VAULT,
                                    onClick = { selectedFormat = PortableExportFormat.AETHER_VAULT },
                                    leadingIcon = {
                                        Icon(Icons.Filled.Shield, contentDescription = null, modifier = Modifier.size(16.dp))
                                    },
                                    label = { Text(".aethervault", maxLines = 1) },
                                    modifier = Modifier.weight(1f).testTag("format_aethervault_chip")
                                )
                                FilterChip(
                                    selected = selectedFormat == PortableExportFormat.AES_256_ZIP,
                                    onClick = { selectedFormat = PortableExportFormat.AES_256_ZIP },
                                    leadingIcon = {
                                        Icon(Icons.Filled.FolderZip, contentDescription = null, modifier = Modifier.size(16.dp))
                                    },
                                    label = { Text("AES-256 .zip", maxLines = 1) },
                                    modifier = Modifier.weight(1f).testTag("format_aes_zip_chip")
                                )
                            }
                            Text(
                                text = if (selectedFormat == PortableExportFormat.AETHER_VAULT) {
                                    "PBKDF2-HMAC-SHA256 + AES-256-GCM with encrypted filename & metadata. Recipients open it in AetherFiles."
                                } else {
                                    "Universal WinZip AES-256 encrypted ZIP archive. Opens in AetherFiles, 7-Zip, WinZip, and macOS/desktop tools."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            OutlinedTextField(
                                value = passphrase,
                                onValueChange = {
                                    passphrase = it
                                    errorMsg = null
                                },
                                label = { Text("Shared password or keyword") },
                                supportingText = {
                                    Text(
                                        text = if (passphrase.isNotEmpty() && passphrase.length < 4) {
                                            "Use at least 4 characters (6+ recommended)"
                                        } else {
                                            "Share this keyword with the recipient separately"
                                        }
                                    )
                                },
                                visualTransformation = if (showPassphrase) VisualTransformation.None else PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                trailingIcon = {
                                    IconButton(onClick = { showPassphrase = !showPassphrase }) {
                                        Icon(
                                            imageVector = if (showPassphrase) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                            contentDescription = if (showPassphrase) "Hide password" else "Show password"
                                        )
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(24.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("share_passphrase_input")
                            )

                            PrimaryCtaButton(
                                onClick = {
                                    scope.launch {
                                        isWorking = true
                                        errorMsg = null
                                        val res = onPrepareEncryptedShare(item.file.uriString, selectedFormat, passphrase)
                                        isWorking = false
                                        res.onSuccess { shareUri ->
                                            val mime = if (selectedFormat == PortableExportFormat.AES_256_ZIP) {
                                                "application/zip"
                                            } else {
                                                "application/octet-stream"
                                            }
                                            val share = Intent(Intent.ACTION_SEND).apply {
                                                type = mime
                                                putExtra(Intent.EXTRA_STREAM, shareUri)
                                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            }
                                            runCatching {
                                                onSuppressNextBackgroundLock()
                                                context.startActivity(Intent.createChooser(share, "Share encrypted file"))
                                            }
                                            passphrase = ""
                                            onDismiss()
                                        }.onFailure { err ->
                                            errorMsg = err.message ?: "Failed creating encrypted export"
                                        }
                                    }
                                },
                                enabled = passphrase.length >= 4 && !isWorking,
                                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("share_lock_confirm_btn")
                            ) {
                                if (isWorking) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("Encrypting...")
                                } else {
                                    Icon(Icons.Filled.EnhancedEncryption, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Lock & Share")
                                }
                            }
                        }
                    }

                    if (errorMsg != null) {
                        Text(
                            text = errorMsg.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = onDismiss,
                            enabled = !isWorking
                        ) {
                            Text("Cancel")
                        }
                    }
                }
            }
        }
    }
}
