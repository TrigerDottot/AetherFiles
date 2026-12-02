package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SdStorage
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.db.CustomFolderWithCount
import com.example.data.db.FileWithTags
import com.example.data.db.TagEntity
import com.example.data.mime.FileCategory
import com.example.data.prefs.SwipeGestureAction
import com.example.data.prefs.WorkspaceLayoutMode
import com.example.data.prefs.WorkspacePreferences
import com.example.data.repo.StorageHealthSummary
import com.example.ui.components.BatchActionBar
import com.example.ui.components.FileGridTile
import com.example.ui.components.FileRowCard
import com.example.ui.components.GlassCard
import com.example.ui.components.categoryVisual
import com.example.ui.components.formatBytes

@Composable
fun FilesDashboardScreen(
    files: List<FileWithTags>,
    recentFiles: List<FileWithTags>,
    tags: List<TagEntity>,
    customFolders: List<CustomFolderWithCount>,
    activeCustomFolderId: Long?,
    selectedUris: Set<String>,
    searchQuery: String,
    selectedCategory: FileCategory?,
    selectedTagId: Long?,
    preferences: WorkspacePreferences,
    storageHealth: StorageHealthSummary?,
    onSearchChange: (String) -> Unit,
    onSelectCategory: (FileCategory?) -> Unit,
    onSelectTag: (Long?) -> Unit,
    onOpenCustomFolder: (Long?) -> Unit,
    onToggleLayoutMode: () -> Unit,
    onRescan: () -> Unit,
    onFileTap: (FileWithTags) -> Unit,
    onFileLongPress: (FileWithTags) -> Unit,
    onToggleStar: (FileWithTags) -> Unit,
    onEncryptFile: (String) -> Unit,
    onImportMediaUri: (Uri) -> Unit,
    onImportDocumentUri: (Uri) -> Unit,
    onMountExternalTree: (Uri) -> Unit,
    onCreateDocument: (String, String) -> Unit,
    onCreateCustomFolder: (String, Long) -> Unit,
    onCreateTag: (String, Long) -> Unit,
    onAssignTagToFile: (String, Long) -> Unit,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onBatchTag: (Long) -> Unit,
    onBatchAddToFolder: (Long) -> Unit,
    onBatchZip: (String) -> Unit,
    onBatchEncrypt: () -> Unit,
    onBatchDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    var fabMenuOpen by remember { mutableStateOf(false) }
    var showNewDocDialog by remember { mutableStateOf(false) }
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var showNewTagDialog by remember { mutableStateOf(false) }
    var showBatchTagPicker by remember { mutableStateOf(false) }
    var showBatchFolderPicker by remember { mutableStateOf(false) }
    var showZipDialog by remember { mutableStateOf(false) }
    var quickTagTargetUri by remember { mutableStateOf<String?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> uri?.let(onImportMediaUri) }

    val docPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(onImportDocumentUri) }

    val treePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri -> uri?.let(onMountExternalTree) }

    if (activeCustomFolderId != null) {
        BackHandler { onOpenCustomFolder(null) }
    }

    val activeFolder = customFolders.firstOrNull { it.folder.id == activeCustomFolderId }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Search & Header Controls
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        if (activeFolder != null) {
                            IconButton(onClick = { onOpenCustomFolder(null) }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to all files")
                            }
                        }
                        Column {
                            Text(
                                text = activeFolder?.folder?.name ?: "AetherFiles",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${files.size} indexed items · Hidden/temp excluded",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row {
                        IconButton(onClick = onToggleLayoutMode, modifier = Modifier.testTag("toggle_layout_btn")) {
                            Icon(
                                imageVector = if (preferences.layoutMode == WorkspaceLayoutMode.LIST)
                                    Icons.Filled.GridView else Icons.AutoMirrored.Filled.ViewList,
                                contentDescription = "Switch layout mode"
                            )
                        }
                        IconButton(onClick = onRescan, modifier = Modifier.testTag("rescan_btn")) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Refresh index")
                        }
                    }
                }

                // Liquid Glass Search Bar
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    placeholder = { Text("Search files, MIME types, or tags...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchChange("") }) {
                                Icon(Icons.Filled.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("search_input")
                )

                // Category Filter Chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { onSelectCategory(null) },
                        label = { Text("All") }
                    )
                    listOf(
                        FileCategory.DOCUMENTS,
                        FileCategory.IMAGES,
                        FileCategory.VIDEO,
                        FileCategory.AUDIO,
                        FileCategory.ARCHIVES,
                        FileCategory.CODE
                    ).forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { onSelectCategory(cat) },
                            label = { Text(cat.label) }
                        )
                    }
                }

                // Tag Filter Chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    tags.forEach { tag ->
                        val color = Color(tag.colorHex)
                        FilterChip(
                            selected = selectedTagId == tag.id,
                            onClick = { onSelectTag(tag.id) },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(color)
                                )
                            },
                            label = { Text(tag.name) }
                        )
                    }
                    TextButton(onClick = { showNewTagDialog = true }) {
                        Icon(Icons.Filled.Label, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("New Tag")
                    }
                }
            }

            if (preferences.layoutMode == WorkspaceLayoutMode.GRID) {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 160.dp),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(files, key = { it.file.uriString }) { item ->
                        FileGridTile(
                            item = item,
                            isSelected = item.file.uriString in selectedUris,
                            onTap = { onFileTap(item) },
                            onLongPress = { onFileLongPress(item) }
                        )
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (activeCustomFolderId == null && searchQuery.isBlank() && selectedCategory == null && selectedTagId == null) {
                        if (preferences.showStorageBanner && storageHealth != null) {
                            item(key = "storage_ribbon") {
                                val usedRatio = if (storageHealth.totalDeviceBytes > 0) {
                                    (storageHealth.usedDeviceBytes.toFloat() / storageHealth.totalDeviceBytes).coerceIn(0f, 1f)
                                } else 0f
                                GlassCard(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 12.dp),
                                    shape = RoundedCornerShape(22.dp)
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Storage Health: ${storageHealth.healthScore}% · ${storageHealth.healthStatus}",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Text(
                                                text = "${formatBytes(storageHealth.availableDeviceBytes)} free",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        LinearProgressIndicator(
                                            progress = { usedRatio },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(6.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "${storageHealth.volumes.size} Volume(s) · Vault ${formatBytes(storageHealth.vaultBytes)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            TextButton(
                                                onClick = { treePicker.launch(null) },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                                modifier = Modifier.testTag("mount_external_btn")
                                            ) {
                                                Icon(Icons.Filled.SdStorage, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Mount SD/Drive")
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (preferences.showRecentModule && recentFiles.isNotEmpty()) {
                            item(key = "recent_module") {
                                Column(modifier = Modifier.padding(bottom = 14.dp)) {
                                    Text(
                                        text = "Recent Files",
                                        style = MaterialTheme.typography.titleMedium,
                                        modifier = Modifier.padding(bottom = 8.dp)
                                    )
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        items(recentFiles, key = { "rec_${it.file.uriString}" }) { rec ->
                                            val (icon, tint) = categoryVisual(rec.file.category)
                                            GlassCard(
                                                modifier = Modifier.width(148.dp),
                                                shape = RoundedCornerShape(18.dp),
                                                onClick = { onFileTap(rec) }
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(12.dp),
                                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    Icon(icon, contentDescription = rec.file.category, tint = tint)
                                                    Text(
                                                        text = rec.file.displayName,
                                                        style = MaterialTheme.typography.titleSmall,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = formatBytes(rec.file.sizeBytes),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (preferences.showFoldersModule) {
                            item(key = "custom_folders_module") {
                                Column(modifier = Modifier.padding(bottom = 14.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Custom Folders",
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                        TextButton(onClick = { showNewFolderDialog = true }) {
                                            Icon(Icons.Filled.CreateNewFolder, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("New Folder")
                                        }
                                    }
                                    if (customFolders.isEmpty()) {
                                        GlassCard(
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(16.dp),
                                            onClick = { showNewFolderDialog = true }
                                        ) {
                                            Text(
                                                text = "Create virtual custom folders to group files across internal, SD, and cloud storage.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(14.dp)
                                            )
                                        }
                                    } else {
                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            items(customFolders, key = { "cf_${it.folder.id}" }) { cf ->
                                                val color = Color(cf.folder.colorHex)
                                                GlassCard(
                                                    modifier = Modifier.width(156.dp),
                                                    shape = RoundedCornerShape(18.dp),
                                                    onClick = { onOpenCustomFolder(cf.folder.id) }
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(12.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Icon(Icons.Filled.Folder, contentDescription = null, tint = color)
                                                        Spacer(Modifier.width(10.dp))
                                                        Column {
                                                            Text(
                                                                text = cf.folder.name,
                                                                style = MaterialTheme.typography.titleSmall,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                            Text(
                                                                text = "${cf.itemCount} items",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (files.isEmpty()) {
                        item(key = "empty_state") {
                            GlassCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 18.dp),
                                shape = RoundedCornerShape(24.dp)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.Description,
                                        contentDescription = null,
                                        modifier = Modifier.size(44.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Text("No matching files", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = "Import photos with Photo Picker, open documents, or mount external SD/USB drives.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(onClick = {
                                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                                        }) {
                                            Text("Import Media")
                                        }
                                        Button(onClick = { docPicker.launch(arrayOf("*/*")) }) {
                                            Text("Import File")
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        item(key = "files_section_header") {
                            Text(
                                text = if (activeFolder != null) "Folder Contents" else "Workspace Files",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.padding(bottom = 6.dp)
                            )
                        }
                        items(files, key = { it.file.uriString }) { item ->
                            FileRowCard(
                                item = item,
                                isSelected = item.file.uriString in selectedUris,
                                isBatchMode = selectedUris.isNotEmpty(),
                                rightAction = preferences.rightSwipeAction,
                                leftAction = preferences.leftSwipeAction,
                                onTap = { onFileTap(item) },
                                onLongPress = { onFileLongPress(item) },
                                onStarToggle = { onToggleStar(item) },
                                onRightGesture = {
                                    when (preferences.rightSwipeAction) {
                                        SwipeGestureAction.STAR -> onToggleStar(item)
                                        SwipeGestureAction.ENCRYPT_VAULT -> onEncryptFile(item.file.uriString)
                                        SwipeGestureAction.TAG_QUICK -> quickTagTargetUri = item.file.uriString
                                        SwipeGestureAction.NONE -> {}
                                    }
                                },
                                onLeftGesture = {
                                    when (preferences.leftSwipeAction) {
                                        SwipeGestureAction.STAR -> onToggleStar(item)
                                        SwipeGestureAction.ENCRYPT_VAULT -> onEncryptFile(item.file.uriString)
                                        SwipeGestureAction.TAG_QUICK -> quickTagTargetUri = item.file.uriString
                                        SwipeGestureAction.NONE -> {}
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }

        // Floating Batch Bar + Creation FAB
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
        ) {
            BatchActionBar(
                selectedCount = selectedUris.size,
                onSelectAll = onSelectAll,
                onClear = onClearSelection,
                onTag = { showBatchTagPicker = true },
                onAddToFolder = { showBatchFolderPicker = true },
                onZip = { showZipDialog = true },
                onEncrypt = onBatchEncrypt,
                onDelete = onBatchDelete
            )
        }

        if (selectedUris.isEmpty()) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
            ) {
                FloatingActionButton(
                    onClick = { fabMenuOpen = true },
                    modifier = Modifier.testTag("add_file_fab")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "Add or import files")
                }
                DropdownMenu(
                    expanded = fabMenuOpen,
                    onDismissRequest = { fabMenuOpen = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("New Document / Note") },
                        leadingIcon = { Icon(Icons.Filled.NoteAdd, null) },
                        onClick = {
                            fabMenuOpen = false
                            showNewDocDialog = true
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Import Photos / Video") },
                        leadingIcon = { Icon(Icons.Filled.PhotoLibrary, null) },
                        onClick = {
                            fabMenuOpen = false
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Import Document") },
                        leadingIcon = { Icon(Icons.Filled.UploadFile, null) },
                        onClick = {
                            fabMenuOpen = false
                            docPicker.launch(arrayOf("*/*"))
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Mount External Storage / SD") },
                        leadingIcon = { Icon(Icons.Filled.SdStorage, null) },
                        onClick = {
                            fabMenuOpen = false
                            treePicker.launch(null)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("New Custom Folder") },
                        leadingIcon = { Icon(Icons.Filled.CreateNewFolder, null) },
                        onClick = {
                            fabMenuOpen = false
                            showNewFolderDialog = true
                        }
                    )
                }
            }
        }
    }

    if (showNewDocDialog) {
        var name by remember { mutableStateOf("Notes_${System.currentTimeMillis() % 1000}.md") }
        var body by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewDocDialog = false },
            title = { Text("Create Workspace Document") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Filename") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = body,
                        onValueChange = { body = it },
                        label = { Text("Content") },
                        minLines = 4
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onCreateDocument(name, body)
                    showNewDocDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showNewDocDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showNewFolderDialog) {
        var folderName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            title = { Text("New Custom Folder") },
            text = {
                OutlinedTextField(
                    value = folderName,
                    onValueChange = { folderName = it },
                    label = { Text("Folder Name") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    onCreateCustomFolder(folderName, 0xFF38BDF8)
                    showNewFolderDialog = false
                }) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewFolderDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showNewTagDialog) {
        var tagName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewTagDialog = false },
            title = { Text("Create Tag") },
            text = {
                OutlinedTextField(
                    value = tagName,
                    onValueChange = { tagName = it },
                    label = { Text("Tag Label") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    onCreateTag(tagName, 0xFF38BDF8)
                    showNewTagDialog = false
                }) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewTagDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showBatchTagPicker || quickTagTargetUri != null) {
        AlertDialog(
            onDismissRequest = {
                showBatchTagPicker = false
                quickTagTargetUri = null
            },
            title = { Text("Assign Tag") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    tags.forEach { tag ->
                        OutlinedButton(
                            onClick = {
                                val single = quickTagTargetUri
                                if (single != null) onAssignTagToFile(single, tag.id)
                                else onBatchTag(tag.id)
                                showBatchTagPicker = false
                                quickTagTargetUri = null
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(tag.name)
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = {
                    showBatchTagPicker = false
                    quickTagTargetUri = null
                }) { Text("Close") }
            }
        )
    }

    if (showBatchFolderPicker) {
        AlertDialog(
            onDismissRequest = { showBatchFolderPicker = false },
            title = { Text("Add to Custom Folder") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (customFolders.isEmpty()) {
                        Text("Create a custom folder first.")
                    } else {
                        customFolders.forEach { cf ->
                            OutlinedButton(
                                onClick = {
                                    onBatchAddToFolder(cf.folder.id)
                                    showBatchFolderPicker = false
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(cf.folder.name)
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showBatchFolderPicker = false }) { Text("Close") }
            }
        )
    }

    if (showZipDialog) {
        var zipName by remember { mutableStateOf("Archive_${System.currentTimeMillis() % 10000}.zip") }
        AlertDialog(
            onDismissRequest = { showZipDialog = false },
            title = { Text("Create ZIP Archive") },
            text = {
                OutlinedTextField(
                    value = zipName,
                    onValueChange = { zipName = it },
                    label = { Text("Archive Filename") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    onBatchZip(zipName)
                    showZipDialog = false
                }) { Text("Compress") }
            },
            dismissButton = {
                TextButton(onClick = { showZipDialog = false }) { Text("Cancel") }
            }
        )
    }
}
