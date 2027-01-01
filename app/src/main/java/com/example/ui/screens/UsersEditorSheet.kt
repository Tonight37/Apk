package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ExtraUserFolder
import com.example.data.model.ExtraUserItem
import com.example.data.model.FolderListing
import com.example.data.model.UserSaveRequest
import com.example.data.model.WebAccessMode
import com.example.ui.components.PasswordStrengthBar
import java.security.SecureRandom

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ExtraUserEditorSheet(
    editingUser: ExtraUserItem?,
    internalPath: String,
    sdPaths: List<String>,
    folderListing: FolderListing,
    isBrowsingFolders: Boolean,
    isSaving: Boolean,
    errorMessage: String?,
    webBackendName: String,
    isMiniserve: Boolean,
    onBrowseFolders: (String) -> Unit,
    onClearError: () -> Unit,
    onSave: (UserSaveRequest) -> Unit,
    onDismiss: () -> Unit,
) {
    val isNew = editingUser == null
    val context = LocalContext.current
    var username by remember(editingUser) { mutableStateOf(editingUser?.name.orEmpty()) }
    var password by remember(editingUser) { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(isNew) }
    var copiedPassword by remember { mutableStateOf(false) }
    var folders by remember(editingUser) { mutableStateOf(editingUser?.folders.orEmpty()) }
    var webMode by remember(editingUser) { mutableStateOf(editingUser?.webMode ?: WebAccessMode.AUTO) }
    var showFolderPicker by remember { mutableStateOf(false) }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = Modifier.testTag("users_editor_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = if (isNew) "Add Extra User" else "Edit ${editingUser.name}",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )

            OutlinedTextField(
                value = username,
                onValueChange = {
                    username = it
                    onClearError()
                },
                label = { Text("Username") },
                placeholder = { Text("e.g. family, guest") },
                singleLine = true,
                enabled = isNew && !isSaving,
                supportingText = {
                    Text(
                        if (isNew) "1–32 letters, numbers, _ . - (start alphanumeric)"
                        else "Username cannot be changed after creation",
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("users_editor_username"),
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        onClearError()
                    },
                    label = { Text(if (isNew) "Password" else "New password (optional)") },
                    placeholder = { Text(if (isNew) "At least 4 characters" else "Leave blank to keep current") },
                    singleLine = true,
                    enabled = !isSaving,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(
                            onClick = { showPassword = !showPassword },
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                imageVector = if (showPassword) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = if (showPassword) "Hide password" else "Show password",
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("users_editor_password"),
                )
                PasswordStrengthBar(password = password)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (password.isNotEmpty()) {
                        TextButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("User Password", password))
                                copiedPassword = true
                            },
                            enabled = !isSaving,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("users_editor_copy_pw"),
                        ) {
                            Icon(
                                imageVector = if (copiedPassword) Icons.Filled.Check else Icons.Filled.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(if (copiedPassword) "Copied" else "Copy")
                        }
                    }
                    TextButton(
                        onClick = {
                            password = generatePassword(12)
                            showPassword = true
                            copiedPassword = false
                            onClearError()
                        },
                        enabled = !isSaving,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("users_editor_generate_pw"),
                    ) {
                        Icon(Icons.Filled.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Generate password")
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Folders (${folders.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    OutlinedButton(
                        onClick = {
                            showFolderPicker = true
                            onBrowseFolders(internalPath.ifBlank { "/storage/emulated/0" })
                        },
                        enabled = !isSaving,
                        contentPadding = PaddingValues(horizontal = 12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("users_editor_add_folder"),
                    ) {
                        Icon(Icons.Filled.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add folder")
                    }
                }

                if (folders.isEmpty()) {
                    Text(
                        text = if (isMiniserve) {
                            "Optional for miniserve (uses shared root folder). Add folders to give SMB share access."
                        } else {
                            "Add at least one folder to share with this user."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    folders.forEachIndexed { idx, folder ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    Icons.Filled.Folder,
                                    contentDescription = null,
                                    tint = if (folder.rw) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = folder.path,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                FilterChip(
                                    selected = folder.rw,
                                    onClick = {
                                        folders = folders.toMutableList().apply {
                                            this[idx] = folder.copy(rw = !folder.rw)
                                        }
                                    },
                                    enabled = !isSaving,
                                    label = {
                                        Text(
                                            text = if (folder.rw) "Write" else "Read",
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                        )
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize(),
                                )
                                IconButton(
                                    onClick = {
                                        folders = folders.toMutableList().apply { removeAt(idx) }
                                    },
                                    enabled = !isSaving,
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(
                                        Icons.Filled.Close,
                                        contentDescription = "Remove folder ${folder.path}",
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Web Access ($webBackendName)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    WebAccessMode.entries.forEachIndexed { index, mode ->
                        SegmentedButton(
                            selected = webMode == mode,
                            onClick = { webMode = mode },
                            enabled = !isSaving,
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = WebAccessMode.entries.size),
                            modifier = Modifier.testTag("users_editor_web_${mode.apiValue}"),
                        ) {
                            Text(mode.label, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp)
                        }
                    }
                }
                Text(
                    text = when {
                        isMiniserve -> "Miniserve allows login using this username and password against the shared root folder."
                        webMode == WebAccessMode.AUTO -> "Follows folder permissions: read & write only when all folders are writable, otherwise read-only."
                        webMode == WebAccessMode.RO -> "Can browse and download files on port 8080, without upload or delete."
                        else -> "Can browse, upload, rename, and delete inside allowed folders on port 8080."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            errorMessage?.let { err ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("users_editor_error"),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            Icons.Filled.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    enabled = !isSaving,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("users_editor_cancel"),
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        onSave(
                            UserSaveRequest(
                                name = username.trim(),
                                password = password,
                                folders = folders,
                                webMode = webMode,
                                isNew = isNew,
                            ),
                        )
                    },
                    enabled = !isSaving,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("users_editor_save"),
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(if (isNew) "Create User" else "Save Changes", maxLines = 1)
                }
            }
        }
    }

    if (showFolderPicker) {
        FolderPickerDialog(
            internalPath = internalPath,
            sdPaths = sdPaths,
            listing = folderListing,
            isLoading = isBrowsingFolders,
            selectedPaths = folders.map { it.path.trimEnd('/') }.toSet(),
            onNavigate = onBrowseFolders,
            onToggleFolder = { path ->
                val clean = path.trimEnd('/')
                folders = if (folders.any { it.path.trimEnd('/') == clean }) {
                    folders.filterNot { it.path.trimEnd('/') == clean }
                } else {
                    folders + ExtraUserFolder(path = path, rw = false)
                }
            },
            onDismiss = { showFolderPicker = false },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FolderPickerDialog(
    internalPath: String,
    sdPaths: List<String>,
    listing: FolderListing,
    isLoading: Boolean,
    selectedPaths: Set<String>,
    onNavigate: (String) -> Unit,
    onToggleFolder: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val currentPath = listing.path.ifBlank { internalPath }
    val normalizedCurrent = currentPath.trimEnd('/')
    val currentSelected = normalizedCurrent in selectedPaths
    val topBoundaries = remember { setOf("/storage", "/mnt", "/data/media", "/") }
    val canGoUp = normalizedCurrent !in topBoundaries && normalizedCurrent.contains('/')

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("Pick Folder", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    FilterChip(
                        selected = normalizedCurrent == internalPath.trimEnd('/'),
                        onClick = { onNavigate(internalPath.ifBlank { "/storage/emulated/0" }) },
                        label = { Text("Internal") },
                        modifier = Modifier.minimumInteractiveComponentSize(),
                    )
                    sdPaths.forEachIndexed { i, sd ->
                        val sdLabel = if (sdPaths.size == 1) "SD Card" else "SD ${i + 1}"
                        FilterChip(
                            selected = normalizedCurrent == sd.trimEnd('/'),
                            onClick = { onNavigate(sd) },
                            label = { Text(sdLabel) },
                            modifier = Modifier.minimumInteractiveComponentSize(),
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = {
                                val rawParent = normalizedCurrent.substringBeforeLast('/').ifEmpty { "/storage" }
                                val parent = if (rawParent == "/" || rawParent == "/data") {
                                    internalPath.ifBlank { "/storage/emulated/0" }
                                } else {
                                    rawParent
                                }
                                onNavigate(parent)
                            },
                            enabled = canGoUp && !isLoading,
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Parent folder",
                            )
                        }
                        Text(
                            text = currentPath,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                OutlinedButton(
                    onClick = { onToggleFolder(currentPath) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("folder_picker_add_current"),
                ) {
                    Icon(
                        imageVector = if (currentSelected) Icons.Filled.Check else Icons.Filled.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (currentSelected) "Added current folder" else "Add this folder")
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                when {
                    isLoading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                    listing.error.isNotBlank() -> {
                        Text(
                            text = listing.error,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    listing.dirs.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(96.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "No subfolders here.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    else -> {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 260.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            items(listing.dirs, key = { it }) { dirName ->
                                val fullPath = if (normalizedCurrent == "/") "/$dirName" else "$normalizedCurrent/$dirName"
                                val isAdded = fullPath.trimEnd('/') in selectedPaths
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .clickable { onNavigate(fullPath) }
                                        .padding(start = 6.dp, end = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        Icons.Filled.Folder,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        text = dirName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    IconButton(
                                        onClick = { onToggleFolder(fullPath) },
                                        modifier = Modifier.size(48.dp),
                                    ) {
                                        Icon(
                                            imageVector = if (isAdded) Icons.Filled.Check else Icons.Filled.Add,
                                            contentDescription = if (isAdded) "Remove $dirName" else "Add $dirName",
                                            tint = if (isAdded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                modifier = Modifier.height(48.dp),
            ) {
                Text("Done")
            }
        },
        modifier = Modifier.testTag("folder_picker_dialog"),
    )
}

private fun generatePassword(length: Int): String {
    val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789"
    val rng = SecureRandom()
    return buildString(length) {
        repeat(length) {
            append(alphabet[rng.nextInt(alphabet.length)])
        }
    }
}
