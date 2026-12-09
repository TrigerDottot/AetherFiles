package com.example.ui.components

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.LocalLiquidGlass

@Composable
fun NativeMediaPickerGuideDialog(
    onOpenInAppMediaPicker: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val glass = LocalLiquidGlass.current
    var testResultText by remember { mutableStateOf<String?>(null) }

    val chooserStatus = remember(context) {
        val pm = context.packageManager
        val pkg = context.packageName
        val getContentOk = pm.queryIntentActivities(
            Intent(Intent.ACTION_GET_CONTENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "image/*"
            },
            PackageManager.MATCH_DEFAULT_ONLY
        ).any { it.activityInfo?.packageName == pkg }
        val openDocOk = pm.queryIntentActivities(
            Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "*/*"
            },
            PackageManager.MATCH_DEFAULT_ONLY
        ).any { it.activityInfo?.packageName == pkg }
        val pickOk = pm.queryIntentActivities(
            Intent(Intent.ACTION_PICK).apply { type = "image/*" },
            PackageManager.MATCH_DEFAULT_ONLY
        ).any { it.activityInfo?.packageName == pkg }
        Triple(getContentOk, openDocOk, pickOk)
    }

    val chooserTestLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val data = result.data
            val clipCount = data?.clipData?.itemCount ?: 0
            val singleUri = data?.data
            testResultText = when {
                clipCount > 0 -> "Picked $clipCount item(s)! First URI: ${data?.clipData?.getItemAt(0)?.uri}"
                singleUri != null -> "Picked 1 item! URI: $singleUri"
                else -> "Picker completed with empty selection."
            }
        } else {
            testResultText = "Chooser closed without selecting a file."
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(40.dp),
            color = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            tonalElevation = 10.dp,
            shadowElevation = 24.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 540.dp)
                .border(1.dp, glass.glassBorder, RoundedCornerShape(40.dp))
                .testTag("native_media_picker_guide_dialog")
        ) {
            Column(
                modifier = Modifier
                    .padding(22.dp)
                    .heightIn(max = 620.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.PhotoLibrary, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text("Alternative Media Picker Guide", style = MaterialTheme.typography.titleLarge)
                            Text(
                                text = "Use AetherFiles folders instead of the flat Photo Picker",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = "Close guide")
                    }
                }

                // Live OS Chooser Status Pill
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.09f))
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Filled.Verified, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Text(
                        text = buildString {
                            append("System Intent Handlers: ")
                            append(if (chooserStatus.first) "GET_CONTENT ✓  " else "GET_CONTENT —  ")
                            append(if (chooserStatus.second) "OPEN_DOCUMENT ✓  " else "OPEN_DOCUMENT —  ")
                            append(if (chooserStatus.third) "PICK ✓" else "PICK —")
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "How to Open AetherFiles from Any App",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    PickerTipRow("1. From the System Photo Picker (Android 13+): Tap the top-right 3-dot menu (⋮) -> Browse..., open the menu drawer, and select AetherFiles.")
                    PickerTipRow("2. From Messaging, Mail, or Web Browsers: Choose 'File' or 'Document' instead of 'Gallery' so Android shows the System Chooser where AetherFiles appears.")
                    PickerTipRow("3. Multi-Select & Folders: Tap Source / Category chips or search to filter, long-press to select multiple photos or videos, then tap Use Media.")
                    PickerTipRow("4. Zero-Ad Protection: Picker Mode automatically hides all ads and returns temporary read-only FileProvider URIs.")
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))

                Text("Live System Chooser Test", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = "Launch a real Android chooser below and pick AetherFiles from the list to see how it behaves when another app asks for media.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SecondaryOutlineButton(
                        onClick = {
                            val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
                                addCategory(Intent.CATEGORY_OPENABLE)
                                type = "image/*"
                                putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("image/*", "video/*", "audio/*"))
                                putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                            }
                            runCatching {
                                chooserTestLauncher.launch(Intent.createChooser(intent, "Choose AetherFiles (Media)"))
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("test_get_content_chooser_btn")
                    ) {
                        Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Media Chooser", maxLines = 1)
                    }

                    SecondaryOutlineButton(
                        onClick = {
                            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                                addCategory(Intent.CATEGORY_OPENABLE)
                                type = "*/*"
                                putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                            }
                            runCatching {
                                chooserTestLauncher.launch(Intent.createChooser(intent, "Choose AetherFiles (Docs)"))
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("test_open_document_chooser_btn")
                    ) {
                        Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("File Chooser", maxLines = 1)
                    }
                }

                PrimaryCtaButton(
                    onClick = {
                        onDismiss()
                        onOpenInAppMediaPicker()
                    },
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("launch_in_app_picker_preview_btn")
                ) {
                    Icon(Icons.Filled.GridView, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Open In-App Media Picker Now")
                }

                if (testResultText != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                            .padding(12.dp)
                    ) {
                        Text(
                            text = testResultText.orEmpty(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Close")
                    }
                }
            }
        }
    }
}

@Composable
private fun PickerTipRow(text: String) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = Icons.Filled.CheckCircle,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(15.dp)
        )
        Text(text = text, style = MaterialTheme.typography.bodySmall)
    }
}
