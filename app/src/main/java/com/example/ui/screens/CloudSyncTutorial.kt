package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import com.example.ui.theme.LocalLiquidGlass

private data class CloudTutorialSpec(
    val title: String,
    val endpointSummary: String,
    val steps: List<String>,
    val syncTip: String
)

private fun tutorialSpecFor(provider: CloudProvider): CloudTutorialSpec {
    return when (provider) {
        CloudProvider.GOOGLE_DRIVE -> CloudTutorialSpec(
            title = "Google Drive OAuth Token Guide",
            endpointSummary = "Endpoint: https://www.googleapis.com/drive/v3",
            steps = listOf(
                "1. Open Google OAuth 2.0 Playground (developers.google.com/oauthplayground) or your Google Cloud Console project.",
                "2. Under Drive API v3, select the scope https://www.googleapis.com/auth/drive (or drive.readonly for browse/download only).",
                "3. Click Authorize APIs and sign in with your Google account.",
                "4. Click Exchange authorization code for tokens and copy the Access token (begins with ya29.).",
                "5. Paste that token into OAuth Bearer Token here. Short-lived tokens expire after ~1 hour and can be refreshed anytime."
            ),
            syncTip = "Uploads and remote listings save downloaded items to Workspace/CloudDownloads and support periodic 15-minute WorkManager sync."
        )

        CloudProvider.ONEDRIVE -> CloudTutorialSpec(
            title = "Microsoft OneDrive OAuth Token Guide",
            endpointSummary = "Endpoint: https://graph.microsoft.com/v1.0",
            steps = listOf(
                "1. Open Microsoft Graph Explorer (developer.microsoft.com/graph/graph-explorer) and sign in with your Microsoft account.",
                "2. Click Modify permissions and consent to Files.ReadWrite (or Files.Read for read-only).",
                "3. Open the Access token tab in the request panel and copy the bearer token string.",
                "4. Paste it into OAuth Bearer Token when adding OneDrive (or issue a token via an Azure App Registration)."
            ),
            syncTip = "Your token is encrypted locally with Android Keystore AES-256 before being stored for background sync."
        )

        CloudProvider.ICLOUD -> CloudTutorialSpec(
            title = "iCloud Drive WebDAV Bridge Guide",
            endpointSummary = "Endpoint: Your personal HTTPS WebDAV bridge URL",
            steps = listOf(
                "1. Apple does not expose a direct public WebDAV API URL for iCloud Drive; point Endpoint URL to your self-hosted iCloud WebDAV bridge or NAS gateway.",
                "2. Visit account.apple.com -> Sign-In and Security -> App-Specific Passwords.",
                "3. Generate a dedicated App-Specific Password labeled AetherFiles (never enter your primary Apple ID password).",
                "4. Enter your Apple ID email in Username and paste the App-Specific Password into Password / Token."
            ),
            syncTip = "Always use HTTPS for remote bridges so directory PROPFIND listings and downloads stay encrypted in transit."
        )

        CloudProvider.WEBDAV -> CloudTutorialSpec(
            title = "WebDAV (Nextcloud / ownCloud / NAS) Guide",
            endpointSummary = "Endpoint: https://your-host/remote.php/dav/files/<user>",
            steps = listOf(
                "1. In Nextcloud or ownCloud, open Files -> Settings (bottom-left) and copy your personal WebDAV URL.",
                "2. For Synology/NAS, enable WebDAV HTTPS (typically port 5006 or 443) and use your share root URL.",
                "3. In Nextcloud Security -> Devices & sessions, create an App Password for AetherFiles.",
                "4. Fill Host/Endpoint URL, Username, and the App Password."
            ),
            syncTip = "Enable persistent background sync to automatically pull updates during WorkManager periodic runs or tap Sync anytime."
        )

        CloudProvider.SFTP -> CloudTutorialSpec(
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

@Composable
fun CloudSyncTutorialDialog(
    initialProvider: CloudProvider? = null,
    onDismiss: () -> Unit
) {
    var selectedProvider by remember(initialProvider) {
        mutableStateOf(initialProvider ?: CloudProvider.GOOGLE_DRIVE)
    }
    var showSyncOverview by remember(initialProvider) {
        mutableStateOf(initialProvider == null)
    }
    val spec = tutorialSpecFor(selectedProvider)
    val glass = LocalLiquidGlass.current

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
                Text("Cloud Sync & Token Guide", style = MaterialTheme.typography.titleLarge)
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
                            .clip(RoundedCornerShape(22.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f))
                            .border(1.dp, glass.glassBorder, RoundedCornerShape(22.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "How Cloud Sync Works",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "1. Tap Add to choose Google Drive, OneDrive, iCloud WebDAV, SFTP, or WebDAV.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = "2. Tokens and passwords are encrypted via hardware-backed AES-256 Keystore before saving.",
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
                        text = "Select a provider chip above for exact OAuth token and password steps.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f))
                            .border(1.dp, glass.glassBorder, RoundedCornerShape(22.dp))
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

@Composable
fun InlineProviderTokenHint(
    provider: CloudProvider,
    onOpenFullGuide: () -> Unit
) {
    val summary = when (provider) {
        CloudProvider.GOOGLE_DRIVE -> "Use an OAuth 2.0 Bearer Token (ya29...) from Google OAuth Playground or Cloud Console."
        CloudProvider.ONEDRIVE -> "Use a Microsoft Graph OAuth Bearer Token (Files.ReadWrite) from Graph Explorer."
        CloudProvider.ICLOUD -> "Point to your HTTPS WebDAV bridge and use an Apple App-Specific Password."
        CloudProvider.WEBDAV -> "Use your Nextcloud/NAS WebDAV endpoint + an App Password."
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
            Text("How to get ${provider.label} token", style = MaterialTheme.typography.labelSmall)
        }
    }
}
