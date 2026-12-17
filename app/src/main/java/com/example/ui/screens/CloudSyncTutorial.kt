package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.network.CloudProvider
import com.example.ui.components.PrimaryCtaButton

private data class RemoteTutorialSpec(
    val title: String,
    val endpointSummary: String,
    val steps: List<String>,
    val syncTip: String
)

private fun tutorialSpecFor(provider: CloudProvider): RemoteTutorialSpec {
    return when (provider) {
        CloudProvider.WEBDAV -> RemoteTutorialSpec(
            title = "WebDAV (Nextcloud / ownCloud / NAS) Guide",
            endpointSummary = "Endpoint: https://your-host/remote.php/dav/files/<user>",
            steps = listOf(
                "1. In Nextcloud or ownCloud, open Files -> Settings (bottom-left) and copy your personal WebDAV URL.",
                "2. For Synology or TrueNAS, enable WebDAV HTTPS (typically port 5006 or 443) and use your share root URL.",
                "3. Generate a dedicated App Password (recommended) instead of your primary account password.",
                "4. Fill Endpoint URL, Username, Port, and Password / App Password."
            ),
            syncTip = "Enable persistent background sync to automatically pull updates during WorkManager periodic runs or tap Sync anytime."
        )

        CloudProvider.SFTP -> RemoteTutorialSpec(
            title = "SFTP (SSH Server / NAS / VPS) Guide",
            endpointSummary = "Host: sftp.example.com or LAN IP / Port: 22",
            steps = listOf(
                "1. Ensure SSH/SFTP is running on your server, NAS, or Linux workstation (default TCP port 22).",
                "2. Enter the server hostname or local IP in Host / Endpoint URL (do not include sftp:// or https://).",
                "3. Enter your SSH Username and password, plus Remote Path (for example /home/alex/Documents)."
            ),
            syncTip = "Browse verifies the SSH handshake immediately and lets you upload workspace files or download remote entries."
        )
    }
}

/**
 * Interactive setup guide dialog explaining SFTP and WebDAV server configuration,
 * Android Keystore credential sealing, optional `.aethervault` E2EE, and WorkManager sync.
 */
@Composable
fun CloudSyncTutorialDialog(
    initialProvider: CloudProvider? = null,
    onDismiss: () -> Unit
) {
    var selectedProvider by remember(initialProvider) {
        mutableStateOf(initialProvider ?: CloudProvider.WEBDAV)
    }
    var showSyncOverview by remember(initialProvider) {
        mutableStateOf(initialProvider == null)
    }
    val spec = tutorialSpecFor(selectedProvider)

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(40.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.HelpOutline, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("SFTP & WebDAV Sync Guide", style = MaterialTheme.typography.titleLarge)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = showSyncOverview,
                        onClick = { showSyncOverview = true },
                        leadingIcon = { Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(15.dp)) },
                        label = { Text("Sync Basics") }
                    )
                    CloudProvider.entries.forEach { p ->
                        FilterChip(
                            selected = !showSyncOverview && selectedProvider == p,
                            onClick = {
                                showSyncOverview = false
                                selectedProvider = p
                            },
                            label = { Text(p.name.replace("_", " ")) }
                        )
                    }
                }

                if (showSyncOverview) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "How Remote Sync Works",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "1. Tap Add to configure an SFTP (SSH) or WebDAV server mount.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = "2. Credentials are sealed locally via hardware-backed AES-256 Keystore before saving.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = "3. Tap Browse to verify connectivity & download remote entries into Workspace/CloudDownloads, or Upload to send local files.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = "4. Toggle persistent background sync on any mount or tap the Sync icon in Connect to queue a WorkManager sync immediately.",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Text(
                        text = "Select SFTP or WEBDAV above for exact endpoint and authentication steps.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Filled.Key, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                            Text(spec.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                        }
                        Text(
                            text = spec.endpointSummary,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        spec.steps.forEach { step ->
                            Text(text = step, style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.09f))
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(Icons.Filled.Cloud, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = spec.syncTip,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        },
        confirmButton = {
            PrimaryCtaButton(
                onClick = onDismiss,
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                modifier = Modifier.testTag("cloud_tutorial_done_btn")
            ) {
                Text("Got It")
            }
        }
    )
}

/**
 * Compact inline setup hint displayed inside the Add Mount dialog with a shortcut to [CloudSyncTutorialDialog].
 */
@Composable
fun InlineProviderTokenHint(
    provider: CloudProvider,
    onOpenFullGuide: () -> Unit
) {
    val summary = when (provider) {
        CloudProvider.WEBDAV -> "Use your Nextcloud, ownCloud, or NAS HTTPS WebDAV endpoint + App Password."
        CloudProvider.SFTP -> "Enter hostname/IP (port 22), SSH username, and SSH password."
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = summary,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        TextButton(
            onClick = onOpenFullGuide,
            contentPadding = PaddingValues(horizontal = 0.dp, vertical = 2.dp),
            modifier = Modifier.testTag("inline_cloud_token_guide_btn")
        ) {
            Icon(Icons.Filled.HelpOutline, contentDescription = null, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(4.dp))
            Text("How to configure ${provider.label}", style = MaterialTheme.typography.labelSmall)
        }
    }
}
