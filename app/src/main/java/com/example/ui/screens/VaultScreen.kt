package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.ScreenLockPortrait
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.example.data.db.FileWithTags
import com.example.data.prefs.SwipeGestureAction
import com.example.data.prefs.WorkspacePreferences
import com.example.ui.components.AetherInfoTooltipButton
import com.example.ui.components.AetherSwitch
import com.example.ui.components.ContentSurfaceCard
import com.example.ui.components.CrystalAccordionSection
import com.example.ui.components.FileRowCard
import com.example.ui.components.HelpTopicId
import com.example.ui.components.HeroGlassCard
import com.example.ui.components.PrimaryCtaButton
import com.example.ui.components.SecondaryOutlineButton
import com.example.ui.components.formatBytes
import com.example.ui.components.launchVaultBiometricPrompt
import com.example.ui.components.queryBiometricCapability
import com.example.ui.theme.CrystalRadii
import com.example.ui.theme.LocalCrystalBottomInset
import com.example.ui.theme.LocalLiquidGlass
import com.example.ui.theme.crystalHazeSource

/**
 * Hardware-backed AES-256-GCM Zero-Knowledge Vault screen supporting PIN/Biometric unlock,
 * isolated Decoy Vault sessions, `FLAG_SECURE` hardening, auto-lock timers, and portable container decoding.
 */
@Composable
fun VaultScreen(
    vaultFiles: List<FileWithTags>,
    isUnlocked: Boolean,
    isDecoySession: Boolean,
    isTabActive: Boolean,
    preferences: WorkspacePreferences,
    onUnlockWithPin: (String) -> Boolean,
    onUnlockBiometricSuccess: () -> Unit,
    onLockVault: () -> Unit,
    onSetVaultPin: (String) -> Unit,
    onClearVaultPin: () -> Unit,
    onSetDecoyPin: (String) -> Unit,
    onClearDecoyPin: () -> Unit,
    onSetAutoLockSeconds: (Int) -> Unit,
    onSetFlagSecureEnabled: (Boolean) -> Unit,
    onSetBiometricEnabled: (Boolean) -> Unit,
    onImportToVault: (Uri) -> Unit,
    onOpenEncryptedContainerUri: (Uri) -> Unit,
    onCreateEncryptedNote: (String, String) -> Unit,
    onFileTap: (FileWithTags) -> Unit,
    onDecryptToWorkspace: (String) -> Unit,
    onUserInteraction: () -> Unit = {},
    onSuppressNextBackgroundLock: () -> Unit = {},
    onOpenHelpCenter: (HelpTopicId) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    var pinInput by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf<String?>(null) }
    var showSetPinDialog by remember { mutableStateOf(false) }
    var showSetDecoyPinDialog by remember { mutableStateOf(false) }
    var showNewSecretNoteDialog by remember { mutableStateOf(false) }

    val docPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(onImportToVault) }

    val encryptedContainerPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(onOpenEncryptedContainerUri) }

    val bioCap = remember(context) { queryBiometricCapability(context) }
    val biometricAvailable = bioCap.anyAvailable
    val authRequired = preferences.isVaultAuthRequired

    fun launchBiometric() {
        val act = activity ?: return
        onSuppressNextBackgroundLock()
        launchVaultBiometricPrompt(
            activity = act,
            title = "Unlock AetherFiles Vault",
            subtitle = "Authenticate to access AES-256 encrypted documents",
            useDeviceCredentialFallback = !preferences.hasVaultPin,
            negativeButtonLabel = if (preferences.hasVaultPin) "Use Vault PIN" else "Cancel",
            onSuccess = onUnlockBiometricSuccess,
            onError = { msg -> pinError = msg }
        )
    }

    // Prompt biometrics strictly upon opening/entering the locked Vault tab when auth is enabled
    LaunchedEffect(isTabActive, authRequired) {
        if (isTabActive && authRequired && !isUnlocked && activity != null && bioCap.anyAvailable && preferences.biometricEnabled) {
            launchBiometric()
        }
    }

    val dockBottomClearance = LocalCrystalBottomInset.current
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 16.dp + dockBottomClearance),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier.fillMaxSize().crystalHazeSource(zIndex = 1f)
    ) {
        item(key = "vault_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Encrypted Vault",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = if (authRequired && !isUnlocked) {
                            "AES-256-GCM protected workspace — unlock to view items"
                        } else {
                            "${vaultFiles.size} protected files, ${formatBytes(vaultFiles.sumOf { it.file.sizeBytes })} in AES-256 Vault"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (authRequired && isUnlocked) {
                        SecondaryOutlineButton(
                            onClick = onLockVault,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("vault_lock_now_btn")
                        ) {
                            Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Lock")
                        }
                    }
                    AetherInfoTooltipButton(
                        topicId = HelpTopicId.VAULT_ENCRYPTION,
                        onOpenHelpCenter = onOpenHelpCenter,
                        contentDescription = "How Vault encryption works"
                    )
                }
            }
        }

        if (authRequired && !isUnlocked) {
            item(key = "vault_gate") {
                HeroGlassCard(
                    shape = RoundedCornerShape(CrystalRadii.featureCard),
                    cornerRadiusHint = CrystalRadii.featureCard
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = if (preferences.hasVaultPin) "Vault Locked" else "Authenticate Vault",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = if (preferences.hasVaultPin) {
                                "Enter your Vault PIN or use biometric authentication to unlock your encrypted files."
                            } else {
                                "Set a 4+ digit Vault PIN or unlock using device biometrics before viewing encrypted files."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = pinInput,
                            onValueChange = {
                                pinInput = it
                                pinError = null
                            },
                            label = { Text(if (preferences.hasVaultPin) "Vault PIN" else "Create 4+ Digit Vault PIN") },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                            isError = pinError != null,
                            supportingText = pinError?.let { { Text(it) } },
                            singleLine = true,
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("vault_pin_input")
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            PrimaryCtaButton(
                                onClick = {
                                    if (preferences.hasVaultPin) {
                                        if (onUnlockWithPin(pinInput)) {
                                            pinInput = ""
                                            pinError = null
                                        } else {
                                            pinError = "Incorrect Vault PIN"
                                        }
                                    } else {
                                        if (pinInput.length >= 4) {
                                            onSetVaultPin(pinInput)
                                            pinInput = ""
                                            pinError = null
                                        } else {
                                            pinError = "Enter at least 4 digits"
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("vault_unlock_btn")
                            ) {
                                Icon(Icons.Filled.LockOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (preferences.hasVaultPin) "Unlock" else "Set PIN & Unlock")
                            }
                            if (biometricAvailable) {
                                SecondaryOutlineButton(
                                    onClick = { launchBiometric() },
                                    modifier = Modifier.testTag("vault_bio_unlock_btn")
                                ) {
                                    Icon(Icons.Filled.Fingerprint, contentDescription = "Biometric unlock")
                                }
                            }
                        }
                    }
                }
            }
        } else {
            item(key = "vault_controls") {
                var showHardeningControls by remember(preferences.hasVaultPin) {
                    mutableStateOf(!preferences.hasVaultPin)
                }
                val securitySummary = buildList {
                    if (preferences.hasVaultPin) add("PIN")
                    if (preferences.hasDecoyPin) add("Decoy")
                    if (preferences.vaultFlagSecureEnabled) add("FLAG_SECURE")
                    if (biometricAvailable && preferences.biometricEnabled) add("Bio")
                }.joinToString(" • ").ifBlank { "Basic" }

                ContentSurfaceCard(shape = RoundedCornerShape(CrystalRadii.featureCard)) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            PrimaryCtaButton(
                                onClick = {
                                    onUserInteraction()
                                    onSuppressNextBackgroundLock()
                                    docPicker.launch(arrayOf("*/*"))
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("vault_import_btn")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Encrypt File")
                            }
                            SecondaryOutlineButton(
                                onClick = {
                                    onUserInteraction()
                                    showNewSecretNoteDialog = true
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Secret Note")
                            }
                        }

                        SecondaryOutlineButton(
                            onClick = {
                                onUserInteraction()
                                onSuppressNextBackgroundLock()
                                encryptedContainerPicker.launch(arrayOf("*/*"))
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("vault_decode_external_btn")
                        ) {
                            Icon(Icons.Filled.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Unlock Received .aethervault or Encrypted .zip")
                        }

                        CrystalAccordionSection(
                            title = "Security & Hardening",
                            subtitle = "PIN, Decoy Vault, auto-lock & capture guard",
                            badgeText = securitySummary,
                            leadingIcon = Icons.Filled.Shield,
                            expanded = showHardeningControls,
                            onToggle = { showHardeningControls = !showHardeningControls },
                            headerTag = "vault_security_accordion_toggle"
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Filled.Key, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = if (preferences.hasVaultPin) "Vault PIN Active" else "Set Vault PIN",
                                            style = MaterialTheme.typography.titleSmall
                                        )
                                        Text(
                                            text = if (preferences.hasVaultPin) {
                                                "PBKDF2 key wrapping active"
                                            } else {
                                                "Wrap Vault encryption key with a PIN"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                if (!isDecoySession) {
                                    if (preferences.hasVaultPin) {
                                        TextButton(onClick = onClearVaultPin) { Text("Clear PIN") }
                                    } else {
                                        SecondaryOutlineButton(onClick = { showSetPinDialog = true }) { Text("Set PIN") }
                                    }
                                }
                            }

                            if (!isDecoySession && preferences.hasVaultPin) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        Icon(Icons.Filled.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Spacer(Modifier.width(10.dp))
                                        Column {
                                            Text(
                                                text = if (preferences.hasDecoyPin) "Decoy Vault PIN Ready" else "Decoy Vault Mode",
                                                style = MaterialTheme.typography.titleSmall
                                            )
                                            Text(
                                                text = if (preferences.hasDecoyPin) {
                                                    "Entering the alternate PIN opens a separate isolated decoy Vault"
                                                } else {
                                                    "Add a secondary PIN that opens a separate decoy Vault space"
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        AetherInfoTooltipButton(
                                            topicId = HelpTopicId.VAULT_DECOY_AUTOLOCK,
                                            onOpenHelpCenter = onOpenHelpCenter,
                                            contentDescription = "How Decoy Vault and Auto-Lock work"
                                        )
                                        if (preferences.hasDecoyPin) {
                                            TextButton(onClick = onClearDecoyPin, modifier = Modifier.testTag("clear_decoy_pin_btn")) {
                                                Text("Clear")
                                            }
                                        } else {
                                            SecondaryOutlineButton(
                                                onClick = { showSetDecoyPinDialog = true },
                                                modifier = Modifier.testTag("set_decoy_pin_btn")
                                            ) {
                                                Text("Set Decoy")
                                            }
                                        }
                                    }
                                }
                            }

                            if (authRequired) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Filled.Timer, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Auto-Lock Timeout", style = MaterialTheme.typography.titleSmall)
                                    }
                                    val glass = LocalLiquidGlass.current
                                    val timerOptions = listOf(0 to "Immediate", 30 to "30s", 60 to "1m", 300 to "5m")
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        timerOptions.forEach { (sec, label) ->
                                            val isSelected = preferences.vaultAutoLockSeconds == sec
                                            FilterChip(
                                                selected = isSelected,
                                                onClick = { onSetAutoLockSeconds(sec) },
                                                shape = RoundedCornerShape(CrystalRadii.pill),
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
                                                label = { Text(label, maxLines = 1, softWrap = false) },
                                                modifier = Modifier.testTag("autolock_chip_$sec")
                                            )
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Filled.ScreenLockPortrait, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.width(10.dp))
                                    Column {
                                        Text("Block Screenshots", style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            text = "Enable FLAG_SECURE when Vault or encrypted previews are open",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                AetherSwitch(
                                    checked = preferences.vaultFlagSecureEnabled,
                                    onCheckedChange = onSetFlagSecureEnabled,
                                    modifier = Modifier.testTag("flag_secure_switch")
                                )
                            }

                            if (biometricAvailable) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Biometric Unlock", style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            text = "Prompt fingerprint or device credential on Vault entry & decrypt",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    AetherSwitch(
                                        checked = preferences.biometricEnabled,
                                        onCheckedChange = onSetBiometricEnabled
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (vaultFiles.isEmpty()) {
                item(key = "vault_empty") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = null,
                            modifier = Modifier.size(36.dp),
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text("Vault is empty", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = "Encrypt sensitive contracts, keys, IDs, or private notes using hardware-backed AES-256-GCM.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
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
                        onTap = {
                            onUserInteraction()
                            onFileTap(item)
                        },
                        onLongPress = {
                            onUserInteraction()
                            onDecryptToWorkspace(item.file.uriString)
                        },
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
            shape = RoundedCornerShape(40.dp),
            title = { Text("Set Vault Passcode") },
            text = {
                OutlinedTextField(
                    value = newPin,
                    onValueChange = { newPin = it },
                    label = { Text("Enter 4+ digit PIN") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp)
                )
            },
            confirmButton = {
                PrimaryCtaButton(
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

    if (showSetDecoyPinDialog) {
        var decoyPin by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSetDecoyPinDialog = false },
            shape = RoundedCornerShape(40.dp),
            title = { Text("Set Decoy Vault PIN") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "When this PIN is entered on the lock screen, AetherFiles opens an isolated Decoy Vault with its own encryption key and hidden folder.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = decoyPin,
                        onValueChange = { decoyPin = it },
                        label = { Text("Enter 4+ digit Decoy PIN") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier.testTag("decoy_pin_input")
                    )
                }
            },
            confirmButton = {
                PrimaryCtaButton(
                    onClick = {
                        if (decoyPin.length >= 4) {
                            onSetDecoyPin(decoyPin)
                            showSetDecoyPinDialog = false
                        }
                    },
                    enabled = decoyPin.length >= 4,
                    modifier = Modifier.testTag("save_decoy_pin_btn")
                ) { Text("Save Decoy PIN") }
            },
            dismissButton = {
                TextButton(onClick = { showSetDecoyPinDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showNewSecretNoteDialog) {
        var title by remember { mutableStateOf("Secret_Note.txt") }
        var body by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewSecretNoteDialog = false },
            shape = RoundedCornerShape(40.dp),
            title = { Text("New AES-256 Encrypted Note") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true)
                    OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text("Sensitive Content") }, minLines = 4)
                }
            },
            confirmButton = {
                PrimaryCtaButton(onClick = {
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

