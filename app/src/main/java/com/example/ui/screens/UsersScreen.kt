package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PersonOff
import androidx.compose.material.icons.filled.PersonOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.GroupAdd
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ExtraUserItem
import com.example.data.model.UserSaveRequest
import com.example.ui.MainUiState
import com.example.ui.components.GlowHeroSurface
import com.example.ui.components.SectionHeaderRow
import com.example.ui.components.StatusBadge
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalAppAppearance

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UsersScreen(
    state: MainUiState,
    onRequestRoot: () -> Unit,
    onRefresh: () -> Unit,
    onSyncWeb: () -> Unit,
    onSaveUser: (UserSaveRequest, (String?) -> Unit) -> Unit,
    onToggleUser: (String, Boolean) -> Unit,
    onDeleteUser: (String) -> Unit,
    onBrowseFolders: (String) -> Unit,
    onNotify: (String) -> Unit,
) {
    val context = LocalContext.current
    val snapshot = state.extraUsers
    var showEditor by remember { mutableStateOf(false) }
    var editingUser by remember { mutableStateOf<ExtraUserItem?>(null) }
    var editorError by remember { mutableStateOf<String?>(null) }
    var searchQuery by remember { mutableStateOf("") }

    val deviceIp = state.telemetry.ipAddress.takeIf { it.isNotBlank() && it != "127.0.0.1" } ?: "phone-ip"
    val backendName = snapshot.backendDisplayName
    val isMiniserve = snapshot.webBackend.equals("miniserve", ignoreCase = true)
    val filteredUsers = remember(snapshot.users, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) snapshot.users
        else snapshot.users.filter { u ->
            u.name.lowercase().contains(q) || u.folders.any { it.path.lowercase().contains(q) }
        }
    }

    fun copyText(label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        onNotify("Copied $label")
    }

    val compact = LocalAppAppearance.current.isCompact
    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("users_list"),
            contentPadding = PaddingValues(
                start = if (compact) 12.dp else 16.dp,
                end = if (compact) 12.dp else 16.dp,
                top = if (compact) 8.dp else 12.dp,
                bottom = 28.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp),
        ) {
            item(key = "users_hero") {
                GlowHeroSurface(
                    glowColor = MaterialTheme.colorScheme.primary,
                    borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.42f),
                    shape = MaterialTheme.shapes.large,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Extra Users",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = "Shared across SMB and port ${snapshot.webPort} web logins",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            StatusBadge(
                                label = "${snapshot.users.size}",
                                active = snapshot.users.isNotEmpty(),
                                accentColor = MaterialTheme.colorScheme.primary,
                            )
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            StatusBadge(
                                label = "Web: $backendName",
                                active = snapshot.webBackend.isNotBlank() && !snapshot.webOff,
                                accentColor = MaterialTheme.colorScheme.secondary,
                            )
                            if (snapshot.mainUser.isNotBlank()) {
                                StatusBadge(
                                    label = "Main: ${snapshot.mainUser}",
                                    active = true,
                                    accentColor = MaterialTheme.colorScheme.tertiary,
                                )
                            }
                            StatusBadge(
                                label = "SMB :${snapshot.smbPort}",
                                active = true,
                                accentColor = MaterialTheme.colorScheme.primary,
                            )
                        }

                        if (state.rootInfo.isGranted) {
                            val totalUsers = snapshot.users.size
                            val activeUsers = snapshot.users.count { !it.disabled }
                            val disabledUsers = totalUsers - activeUsers
                            val pendingSyncUsers = snapshot.users.count { !it.disabled && it.webHasLogin == false }
                            val webOkUsers = snapshot.users.count { !it.disabled && it.webHasLogin != false && it.webKind != "none" }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                UserKpiTile("Total", "$totalUsers", MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                                UserKpiTile("Active", "$activeUsers", MaterialTheme.colorScheme.secondary, Modifier.weight(1f))
                                UserKpiTile(
                                    "Disabled",
                                    "$disabledUsers",
                                    if (disabledUsers > 0) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    Modifier.weight(1f),
                                )
                                UserKpiTile(
                                    if (pendingSyncUsers > 0) "Sync!" else "Web OK",
                                    if (pendingSyncUsers > 0) "$pendingSyncUsers" else "$webOkUsers",
                                    if (pendingSyncUsers > 0) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                                    Modifier.weight(1f),
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Button(
                                onClick = {
                                    editingUser = null
                                    editorError = null
                                    showEditor = true
                                },
                                enabled = state.rootInfo.isGranted && !state.isSavingExtraUser,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("users_add_button"),
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Add User", maxLines = 1)
                            }
                            FilledTonalButton(
                                onClick = onSyncWeb,
                                enabled = state.rootInfo.isGranted && !state.isSyncingExtraUsersWeb,
                                contentPadding = PaddingValues(horizontal = 12.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("users_sync_web_button"),
                            ) {
                                if (state.isSyncingExtraUsersWeb) {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(16.dp),
                                    )
                                } else {
                                    Icon(Icons.Filled.Sync, contentDescription = "Sync web logins", modifier = Modifier.size(18.dp))
                                }
                                Spacer(Modifier.width(6.dp))
                                Text("Sync", maxLines = 1)
                            }
                            IconButton(
                                onClick = onRefresh,
                                enabled = state.rootInfo.isGranted && !state.isLoadingExtraUsers,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("users_refresh_button"),
                            ) {
                                if (state.isLoadingExtraUsers) {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(20.dp),
                                    )
                                } else {
                                    Icon(
                                        Icons.Filled.Refresh,
                                        contentDescription = "Refresh users",
                                    )
                                }
                            }
                        }

                        if (state.isLoadingExtraUsers || state.isSyncingExtraUsersWeb) {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(3.dp)
                                    .clip(RoundedCornerShape(999.dp)),
                            )
                        }
                    }
                }
            }

            if (!state.rootInfo.isGranted) {
                item(key = "users_root_required") {
                    NoticeCard(
                        icon = Icons.Filled.Lock,
                        title = "Root access needed",
                        body = "Grant root access to view, create, edit, or sync extra SMB and web users.",
                        containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f),
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        actionLabel = "Grant Root",
                        onAction = onRequestRoot,
                        tag = "users_grant_root_button",
                    )
                }
            }

            state.extraUsersError?.let { err ->
                item(key = "users_error") {
                    NoticeCard(
                        icon = Icons.Filled.Warning,
                        title = "Couldn't load extra users",
                        body = err,
                        containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f),
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        actionLabel = "Retry",
                        onAction = onRefresh,
                        tag = "users_retry_button",
                    )
                }
            }

            if (snapshot.lockdownReason.isNotBlank()) {
                item(key = "users_lockdown") {
                    NoticeCard(
                        icon = Icons.Filled.Warning,
                        title = "Extra users locked down",
                        body = snapshot.lockdownReason,
                        containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f),
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }

            if (snapshot.webOff) {
                item(key = "users_web_off") {
                    NoticeCard(
                        icon = Icons.Filled.Info,
                        title = "Extra web logins are turned off",
                        body = "Samba logins still work. Switch extra web logins back on from the Admin Console to enable port ${snapshot.webPort} access.",
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f),
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                }
            }

            if (isMiniserve && !snapshot.webOff) {
                item(key = "users_miniserve_info") {
                    NoticeCard(
                        icon = Icons.Filled.Info,
                        title = "Miniserve uses a shared root folder",
                        body = "Extra users can sign in on port ${snapshot.webPort} with their own username and password. Per-user folder isolation requires FileBrowser Quantum or Classic File Browser.",
                        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        tag = "users_miniserve_notice",
                    )
                }
            }

            if (state.rootInfo.isGranted && snapshot.users.isEmpty() && state.extraUsersError == null && !state.isLoadingExtraUsers) {
                item(key = "users_empty") {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("users_empty_state"),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                                modifier = Modifier.size(64.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Outlined.GroupAdd,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(30.dp),
                                    )
                                }
                            }
                            Text(
                                text = "No extra users yet",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "Create accounts for family or teammates with specific folder access. Logins sync to SMB and $backendName on port ${snapshot.webPort}.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(2.dp))
                            Button(
                                onClick = {
                                    editingUser = null
                                    editorError = null
                                    showEditor = true
                                },
                                modifier = Modifier.height(48.dp),
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Add First User")
                            }
                        }
                    }
                }
            } else if (snapshot.users.isNotEmpty()) {
                if (snapshot.users.size >= 2) {
                    item(key = "users_search") {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Filter users or folders") },
                            singleLine = true,
                            leadingIcon = {
                                Icon(
                                    Icons.Filled.Search,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            },
                            trailingIcon = {
                                if (searchQuery.isNotEmpty()) {
                                    IconButton(
                                        onClick = { searchQuery = "" },
                                        modifier = Modifier.size(48.dp),
                                    ) {
                                        Icon(
                                            Icons.Filled.Close,
                                            contentDescription = "Clear search",
                                        )
                                    }
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("users_search_input"),
                        )
                    }
                }

                item(key = "users_section_header") {
                    SectionHeaderRow(
                        title = "Accounts",
                        badge = if (searchQuery.isBlank()) "${snapshot.users.size}" else "${filteredUsers.size}/${snapshot.users.size}",
                        accentColor = MaterialTheme.colorScheme.primary,
                    )
                }

                if (filteredUsers.isEmpty()) {
                    item(key = "users_search_empty") {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            shape = MaterialTheme.shapes.large,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    Icons.Filled.Search,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(28.dp),
                                )
                                Text(
                                    text = "No matching users",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = "Try a different username or folder filter.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                } else {
                    items(filteredUsers, key = { it.name.lowercase() }) { user ->
                        ExtraUserCard(
                            user = user,
                            busy = user.name in state.extraUserBusyNames,
                            smbPort = snapshot.smbPort,
                            webPort = snapshot.webPort,
                            webBackend = snapshot.webBackend,
                            deviceIp = deviceIp,
                            onEdit = {
                                editingUser = user
                                editorError = null
                                showEditor = true
                            },
                            onToggle = { onToggleUser(user.name, !user.disabled) },
                            onDelete = { onDeleteUser(user.name) },
                            onCopy = ::copyText,
                        )
                    }
                }
            }
        }
    }

    if (showEditor) {
        ExtraUserEditorSheet(
            editingUser = editingUser,
            internalPath = snapshot.internalPath,
            sdPaths = snapshot.sdPaths,
            folderListing = state.folderListing,
            isBrowsingFolders = state.isBrowsingFolders,
            isSaving = state.isSavingExtraUser,
            errorMessage = editorError,
            webBackendName = backendName,
            isMiniserve = isMiniserve,
            onBrowseFolders = onBrowseFolders,
            onClearError = { editorError = null },
            onSave = { request ->
                onSaveUser(request) { err ->
                    if (err == null) {
                        showEditor = false
                        editorError = null
                    } else {
                        editorError = err
                    }
                }
            },
            onDismiss = {
                if (!state.isSavingExtraUser) {
                    showEditor = false
                    editorError = null
                }
            },
        )
    }
}

@Composable
private fun NoticeCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    body: String,
    containerColor: Color,
    contentColor: Color,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    tag: String? = null,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = containerColor,
        border = BorderStroke(1.dp, contentColor.copy(alpha = 0.2f)),
        modifier = Modifier
            .fillMaxWidth()
            .then(if (tag != null) Modifier.testTag(tag) else Modifier),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(20.dp),
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = contentColor,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodySmall,
                    color = contentColor.copy(alpha = 0.9f),
                )
                if (actionLabel != null && onAction != null) {
                    TextButton(
                        onClick = onAction,
                        colors = ButtonDefaults.textButtonColors(contentColor = contentColor),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.height(48.dp),
                    ) {
                        Text(actionLabel, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExtraUserCard(
    user: ExtraUserItem,
    busy: Boolean,
    smbPort: Int,
    webPort: Int,
    webBackend: String,
    deviceIp: String,
    onEdit: () -> Unit,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
    onCopy: (String, String) -> Unit,
) {
    var expanded by remember(user.name) { mutableStateOf(false) }
    val initial = user.name.firstOrNull()?.uppercaseChar()?.toString() ?: "R"
    val webBadgeLabel = when {
        user.disabled -> "Paused"
        user.webKind == "none" -> "Web: Off"
        user.webHasLogin == false -> "Web: Sync needed"
        user.webKind == "rw" -> "Web: Read & Write"
        user.webKind == "ro" -> "Web: Read only"
        else -> "Web: ${user.webMode.shortLabel}"
    }
    val webBadgeColor = when {
        user.disabled -> MaterialTheme.colorScheme.onSurfaceVariant
        user.webHasLogin == false -> MaterialTheme.colorScheme.tertiary
        user.webKind == "none" -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.secondary
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            1.dp,
            if (user.disabled) MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
            else MaterialTheme.colorScheme.outlineVariant,
        ),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("users_card_${user.name.lowercase()}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(
                            if (user.disabled) MaterialTheme.colorScheme.surfaceVariant
                            else MaterialTheme.colorScheme.primaryContainer
                        ),
                ) {
                    Text(
                        text = initial,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (user.disabled) MaterialTheme.colorScheme.onSurfaceVariant
                        else MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = user.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        StatusBadge(
                            label = if (user.disabled) "Disabled" else "Active",
                            active = !user.disabled,
                            accentColor = MaterialTheme.colorScheme.primary,
                        )
                        StatusBadge(
                            label = webBadgeLabel,
                            active = !user.disabled && user.webKind != "none",
                            accentColor = webBadgeColor,
                        )
                        if (!user.hasPassword) {
                            StatusBadge(
                                label = "No SMB PW",
                                active = true,
                                accentColor = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
                IconButton(
                    onClick = { expanded = !expanded },
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = if (expanded) "Hide connection details" else "Show connection details",
                    )
                }
            }

            if (user.folders.isEmpty()) {
                Text(
                    text = if (webBackend.equals("miniserve", ignoreCase = true)) {
                        "No SMB folders assigned yet (uses shared root on miniserve)."
                    } else {
                        "No folders assigned yet."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    user.folders.forEach { folder ->
                        val shortName = folder.path.trimEnd('/').substringAfterLast('/').ifEmpty { folder.path }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    Icons.Filled.Folder,
                                    contentDescription = null,
                                    tint = if (folder.rw) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = shortName,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = if (folder.rw) "RW" else "RO",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (folder.rw) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    Text(
                        text = "How to connect",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val firstShare = user.shares.firstOrNull()?.name
                    val smbUrl = if (smbPort == 445) {
                        if (firstShare != null) "smb://$deviceIp/$firstShare" else "smb://$deviceIp"
                    } else {
                        if (firstShare != null) "smb://$deviceIp:$smbPort/$firstShare" else "smb://$deviceIp:$smbPort"
                    }
                    CopyDetailRow(
                        label = "SMB URL",
                        value = smbUrl,
                        onCopy = { onCopy("SMB URL", smbUrl) },
                    )
                    if (smbPort == 445) {
                        val unc = if (firstShare != null) "\\\\$deviceIp\\$firstShare" else "\\\\$deviceIp"
                        CopyDetailRow(
                            label = "Windows",
                            value = unc,
                            onCopy = { onCopy("Windows path", unc) },
                        )
                    }
                    val webUrl = "http://$deviceIp:$webPort"
                    CopyDetailRow(
                        label = "Web ($webPort)",
                        value = webUrl,
                        onCopy = { onCopy("Web URL", webUrl) },
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = onEdit,
                    enabled = !busy,
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("users_edit_${user.name.lowercase()}"),
                ) {
                    Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Edit", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onToggle,
                    enabled = !busy,
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("users_toggle_${user.name.lowercase()}"),
                ) {
                    if (busy) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    } else {
                        Icon(
                            imageVector = if (user.disabled) Icons.Filled.PersonOutline else Icons.Filled.PersonOff,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(if (user.disabled) "Enable" else "Disable", maxLines = 1)
                }
                IconButton(
                    onClick = onDelete,
                    enabled = !busy,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("users_delete_${user.name.lowercase()}"),
                ) {
                    Icon(
                        Icons.Filled.DeleteOutline,
                        contentDescription = "Remove ${user.name}",
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

@Composable
private fun CopyDetailRow(
    label: String,
    value: String,
    onCopy: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(
                onClick = onCopy,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    Icons.Filled.ContentCopy,
                    contentDescription = "Copy $label",
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun UserKpiTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.24f)),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
