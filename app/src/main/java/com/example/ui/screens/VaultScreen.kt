package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.example.R
import com.example.data.db.FileWithTags
import com.example.data.prefs.SwipeGestureAction
import com.example.data.prefs.WorkspacePreferences
import com.example.ui.components.FileRowCard
import com.example.ui.components.GlassCard
import com.example.ui.components.formatBytes

@Composable
fun VaultScreen(
    vaultFiles: List<FileWithTags>,
    isUnlocked: Boolean,
    preferences: WorkspacePreferences,
    onUnlockWithPin: (String) -> Boolean,
    onUnlockBiometricSuccess: () -> Unit,
    onLockVault: () -> Unit,
    onSetVaultPin: (String) -> Unit,
    onClearVaultPin: () -> Unit,
    onSetBiometricEnabled: (Boolean) -> Unit,
    onImportToVault: (Uri) -> Unit,
    onCreateEncryptedNote: (String, String) -> Unit,
    onFileTap: (FileWithTags) -> Unit,
    onDecryptToWorkspace: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var pinInput by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf<String?>(null) }
    var showSetPinDialog by remember { mutableStateOf(false) }
    var showNewSecretNoteDialog by remember { mutableStateOf(false) }

    val docPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(onImportToVault) }

    val biometricAvailable = remember(context) {
        val bm = BiometricManager.from(context)
        bm.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS
    }

    fun launchBiometric() {
        val activity = context as? FragmentActivity ?: return
        val executor = ContextCompat.getMainExecutor(context)
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onUnlockBiometricSuccess()
                }
            }
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock AetherFiles Vault")
            .setSubtitle("Authenticate to access AES-256 encrypted documents")
            .setNegativeButtonText("Use PIN")
            .build()
        prompt.authenticate(info)
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier.fillMaxSize()
    ) {
        item(key = "vault_hero") {
            GlassCard(shape = RoundedCornerShape(26.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(176.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_vault_shield_1796207876747),
                        contentDescription = "Encrypted Vault Shield",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Black.copy(alpha = 0.25f),
                                        Color(0xFF060B16).copy(alpha = 0.88f)
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Shield, contentDescription = null, tint = Color(0xFF38BDF8))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Encrypted Vault",
                                style = MaterialTheme.typography.headlineSmall,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = "Android Keystore AES-256-GCM · ${vaultFiles.size} protected file(s) · ${formatBytes(vaultFiles.sumOf { it.file.sizeBytes })}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFCBD5E1)
                        )
                    }
                }
            }
        }

        if (preferences.hasVaultPin && !isUnlocked) {
            item(key = "vault_gate") {
                GlassCard(shape = RoundedCornerShape(24.dp), elevated = true) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Vault Locked", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = "Enter your vault PIN or use biometric authentication to decrypt file headers.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = pinInput,
                            onValueChange = {
                                pinInput = it
                                pinError = null
                            },
                            label = { Text("Vault PIN") },
                            visualTransformation = PasswordVisualTransformation(),
                            isError = pinError != null,
                            supportingText = pinError?.let { { Text(it) } },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("vault_pin_input")
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = {
                                    if (onUnlockWithPin(pinInput)) {
                                        pinInput = ""
                                    } else {
                                        pinError = "Incorrect Vault PIN"
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("vault_unlock_btn")
                            ) {
                                Icon(Icons.Filled.LockOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Unlock")
                            }
                            if (biometricAvailable && preferences.biometricEnabled) {
                                OutlinedButton(onClick = { launchBiometric() }) {
                                    Icon(Icons.Filled.Fingerprint, contentDescription = "Biometric unlock")
                                }
                            }
                        }
                    }
                }
            }
        } else {
            item(key = "vault_controls") {
                GlassCard(shape = RoundedCornerShape(22.dp)) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { docPicker.launch(arrayOf("*/*")) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("vault_import_btn")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Encrypt File")
                            }
                            OutlinedButton(
                                onClick = { showNewSecretNoteDialog = true },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Secret Note")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Key, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = if (preferences.hasVaultPin) "Vault PIN Active" else "Set Vault PIN",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = if (preferences.hasVaultPin) "Lock Vault or update passcode" else "Add an optional PIN lock",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Row {
                                if (preferences.hasVaultPin) {
                                    TextButton(onClick = onLockVault) { Text("Lock") }
                                    TextButton(onClick = onClearVaultPin) { Text("Clear") }
                                } else {
                                    OutlinedButton(onClick = { showSetPinDialog = true }) { Text("Enable PIN") }
                                }
                            }
                        }

                        if (biometricAvailable && preferences.hasVaultPin) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Biometric Unlock", style = MaterialTheme.typography.titleSmall)
                                Switch(
                                    checked = preferences.biometricEnabled,
                                    onCheckedChange = onSetBiometricEnabled
                                )
                            }
                        }
                    }
                }
            }

            if (vaultFiles.isEmpty()) {
                item(key = "vault_empty") {
                    GlassCard(shape = RoundedCornerShape(22.dp)) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(38.dp), tint = MaterialTheme.colorScheme.primary)
                            Text("Vault is empty", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Encrypt sensitive contracts, keys, IDs, or private notes using hardware-backed AES-256-GCM.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(vaultFiles, key = { it.file.uriString }) { item ->
                    FileRowCard(
                        item = item,
                        isSelected = false,
                        isBatchMode = false,
                        rightAction = SwipeGestureAction.NONE,
                        leftAction = SwipeGestureAction.NONE,
                        onTap = { onFileTap(item) },
                        onLongPress = { onDecryptToWorkspace(item.file.uriString) },
                        onStarToggle = {},
                        onRightGesture = {},
                        onLeftGesture = {}
                    )
                }
            }
        }
    }

    if (showSetPinDialog) {
        var newPin by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSetPinDialog = false },
            title = { Text("Set Vault Passcode") },
            text = {
                OutlinedTextField(
                    value = newPin,
                    onValueChange = { newPin = it },
                    label = { Text("Enter 4+ digit PIN") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newPin.length >= 4) {
                            onSetVaultPin(newPin)
                            showSetPinDialog = false
                        }
                    },
                    enabled = newPin.length >= 4
                ) { Text("Save PIN") }
            },
            dismissButton = {
                TextButton(onClick = { showSetPinDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showNewSecretNoteDialog) {
        var title by remember { mutableStateOf("Secret_Note.txt") }
        var body by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewSecretNoteDialog = false },
            title = { Text("New AES-256 Encrypted Note") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true)
                    OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text("Sensitive Content") }, minLines = 4)
                }
            },
            confirmButton = {
                Button(onClick = {
                    onCreateEncryptedNote(title, body)
                    showNewSecretNoteDialog = false
                }) { Text("Encrypt & Save") }
            },
            dismissButton = {
                TextButton(onClick = { showNewSecretNoteDialog = false }) { Text("Cancel") }
            }
        )
    }
}
