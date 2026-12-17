package com.example.ui.components

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.AlertDialog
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
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.example.data.prefs.WorkspacePreferences

/** Available strong/weak biometric and device-credential unlock capabilities. */
data class BiometricCapability(
    val strongOrWeakBiometric: Boolean,
    val biometricOrDeviceCredential: Boolean
) {
    val anyAvailable: Boolean get() = strongOrWeakBiometric || biometricOrDeviceCredential
}

/** Queries Android [BiometricManager] for enrolled biometrics or device credential unlock support. */
fun queryBiometricCapability(context: Context): BiometricCapability {
    val bm = BiometricManager.from(context)
    val weakBio = bm.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
        BiometricManager.BIOMETRIC_SUCCESS
    val credOrBio = bm.canAuthenticate(
        BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL
    ) == BiometricManager.BIOMETRIC_SUCCESS
    return BiometricCapability(
        strongOrWeakBiometric = weakBio,
        biometricOrDeviceCredential = credOrBio
    )
}

fun launchVaultBiometricPrompt(
    activity: FragmentActivity,
    title: String,
    subtitle: String,
    useDeviceCredentialFallback: Boolean,
    negativeButtonLabel: String = "Use Vault PIN",
    onSuccess: () -> Unit,
    onError: (String) -> Unit = {}
) {
    val cap = queryBiometricCapability(activity)
    if (!cap.anyAvailable) {
        onError("Biometric or device lock is not enrolled on this device.")
        return
    }
    val executor = ContextCompat.getMainExecutor(activity)
    val prompt = BiometricPrompt(
        activity,
        executor,
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                onSuccess()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                if (errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON &&
                    errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                    errorCode != BiometricPrompt.ERROR_CANCELED
                ) {
                    onError(errString.toString())
                }
            }
        }
    )

    val builder = BiometricPrompt.PromptInfo.Builder()
        .setTitle(title)
        .setSubtitle(subtitle)

    if (useDeviceCredentialFallback && cap.biometricOrDeviceCredential) {
        builder.setAllowedAuthenticators(
            BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL
        )
    } else if (cap.strongOrWeakBiometric) {
        builder.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK)
        builder.setNegativeButtonText(negativeButtonLabel)
    } else if (cap.biometricOrDeviceCredential) {
        builder.setAllowedAuthenticators(
            BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL
        )
    } else {
        onError("Biometric authentication unavailable.")
        return
    }

    runCatching {
        prompt.authenticate(builder.build())
    }.onFailure { err ->
        onError(err.message ?: "Unable to open biometric prompt")
    }
}

@Composable
fun VaultAuthDialog(
    title: String,
    subtitle: String,
    preferences: WorkspacePreferences,
    onVerifyPin: (String) -> Boolean,
    onSetNewPin: (String) -> Unit,
    onSuccess: () -> Unit,
    onDismiss: () -> Unit,
    onSuppressNextBackgroundLock: () -> Unit = {}
) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val bioCap = remember(context) { queryBiometricCapability(context) }
    var pinInput by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    fun triggerBiometrics() {
        val act = activity ?: return
        onSuppressNextBackgroundLock()
        launchVaultBiometricPrompt(
            activity = act,
            title = title,
            subtitle = subtitle,
            useDeviceCredentialFallback = !preferences.hasVaultPin,
            negativeButtonLabel = if (preferences.hasVaultPin) "Use Vault PIN" else "Cancel",
            onSuccess = onSuccess,
            onError = { msg -> errorMessage = msg }
        )
    }

    // Automatically launch biometrics only when biometric unlock is explicitly enabled
    LaunchedEffect(Unit) {
        if (activity != null && bioCap.anyAvailable && preferences.biometricEnabled) {
            triggerBiometrics()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(40.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurface,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(title, style = MaterialTheme.typography.titleLarge)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = if (preferences.hasVaultPin) {
                        subtitle
                    } else {
                        "$subtitle. Create a 4+ digit Vault PIN or verify with device biometrics."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = pinInput,
                    onValueChange = {
                        pinInput = it
                        errorMessage = null
                    },
                    label = { Text(if (preferences.hasVaultPin) "Vault PIN" else "Create 4+ Digit Vault PIN") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    isError = errorMessage != null,
                    supportingText = errorMessage?.let { { Text(it) } },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vault_auth_dialog_pin_input")
                )

                if (bioCap.anyAvailable && preferences.biometricEnabled) {
                    SecondaryOutlineButton(
                        onClick = { triggerBiometrics() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("vault_auth_dialog_bio_btn"),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Icon(Icons.Filled.Fingerprint, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Authenticate with Biometrics")
                    }
                }
            }
        },
        confirmButton = {
            PrimaryCtaButton(
                onClick = {
                    if (preferences.hasVaultPin) {
                        if (onVerifyPin(pinInput)) {
                            onSuccess()
                        } else {
                            errorMessage = "Incorrect Vault PIN"
                        }
                    } else {
                        if (pinInput.length >= 4) {
                            onSetNewPin(pinInput)
                            onSuccess()
                        } else {
                            errorMessage = "Enter at least 4 digits"
                        }
                    }
                },
                enabled = if (preferences.hasVaultPin) pinInput.isNotEmpty() else pinInput.length >= 4,
                modifier = Modifier.testTag("vault_auth_dialog_confirm_btn")
            ) {
                Icon(Icons.Filled.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (preferences.hasVaultPin) "Verify" else "Set PIN & Proceed")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = MaterialTheme.colorScheme.onSurface)
            }
        }
    )
}
