package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SettingsEthernet
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ScriptConfig
import com.example.ui.MainUiState
import com.example.ui.components.GlowHeroSurface
import com.example.ui.components.PasswordStrengthBar
import com.example.ui.components.PulseStatusDot
import com.example.ui.components.StatusBadge
import androidx.compose.ui.platform.LocalContext
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.security.SecureRandom

private enum class ConfigCategory(val label: String) {
    ALL("All"),
    IDENTITY("Identity"),
    STORAGE("Storage"),
    NETWORK("Network & Web"),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConfigScreen(
    state: MainUiState,
    onUpdateDraft: ((ScriptConfig) -> ScriptConfig) -> Unit,
    onRevert: () -> Unit,
    onPreviewDiff: () -> Unit,
    onSave: () -> Unit,
    onSaveAndDeploy: () -> Unit,
) {
    val context = LocalContext.current
    val draft = state.configDraft
    val errors = remember(draft) { draft.validationErrors() }
    var showPass by remember { mutableStateOf(false) }
    var copiedPreview by remember { mutableStateOf(false) }
    var selectedCategory by rememberSaveable { mutableStateOf(ConfigCategory.ALL) }

    val identityErrors = listOf("SMB_USER", "SMB_PASS", "SERVER_NAME").count { errors.containsKey(it) }
    val storageErrors = listOf("SHARE_NAME", "SHARE_PATH", "WEB_ROOT").count { errors.containsKey(it) }
    val networkErrors = listOf("FALLBACK_PORT", "WEB_PORT", "ADMIN_PORT", "WEB_TITLE").count { errors.containsKey(it) }

    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                val heroAccent = if (errors.isNotEmpty()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                GlowHeroSurface(
                    glowColor = heroAccent,
                    borderColor = heroAccent.copy(alpha = if (errors.isNotEmpty()) 0.62f else 0.42f),
                    shape = MaterialTheme.shapes.large,
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(11.dp),
                                    color = heroAccent.copy(alpha = 0.16f),
                                    border = BorderStroke(1.dp, heroAccent.copy(alpha = 0.34f)),
                                    modifier = Modifier.size(38.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Filled.Tune,
                                            contentDescription = null,
                                            tint = heroAccent,
                                            modifier = Modifier.size(19.dp),
                                        )
                                    }
                                }
                                Text(
                                    "Server Variables",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (state.hasUnsavedConfigChanges) {
                                    StatusBadge(
                                        label = "${state.configDiffCount} EDIT",
                                        active = true,
                                        accentColor = MaterialTheme.colorScheme.tertiary,
                                    )
                                }
                                StatusBadge(
                                    label = if (errors.isEmpty()) "VALID" else "${errors.size} ERR",
                                    active = true,
                                    accentColor = heroAccent,
                                )
                            }
                        }

                        val host = state.telemetry.ipAddress.ifBlank { "device-ip" }
                        val previewUrl = "smb://${draft.smbUser.ifBlank { "user" }}@$host/${draft.shareName.ifBlank { "share" }}"
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = "$previewUrl • :${draft.webPort}/:${draft.adminPort} (${draft.webServer})",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = JetBrainsMonoFontFamily,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("SMB URL", previewUrl))
                                    copiedPreview = true
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("config_copy_preview"),
                            ) {
                                Icon(
                                    Icons.Filled.ContentCopy,
                                    contentDescription = if (copiedPreview) "Copied SMB URL" else "Copy SMB URL",
                                    tint = if (copiedPreview) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ConfigCategory.entries.forEach { category ->
                        val catErrors = when (category) {
                            ConfigCategory.ALL -> errors.size
                            ConfigCategory.IDENTITY -> identityErrors
                            ConfigCategory.STORAGE -> storageErrors
                            ConfigCategory.NETWORK -> networkErrors
                        }
                        val labelText = if (catErrors > 0 && category != ConfigCategory.ALL) {
                            "${category.label} ($catErrors)"
                        } else {
                            category.label
                        }
                        FilterChip(
                            selected = selectedCategory == category,
                            onClick = { selectedCategory = category },
                            label = { Text(labelText) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
            }

            // Authentication & Identity
            if (selectedCategory == ConfigCategory.ALL || selectedCategory == ConfigCategory.IDENTITY) {
                item {
                    ConfigSectionCard(
                        icon = Icons.Filled.Lock,
                        title = "Login & Identity",
                        subtitle = "Credentials & NetBIOS hostname",
                        accentColor = MaterialTheme.colorScheme.primary,
                        errorCount = identityErrors,
                    ) {
                        ConfigField(
                            label = "SMB_USER",
                            value = draft.smbUser,
                            onValueChange = { onUpdateDraft { c -> c.copy(smbUser = it) } },
                            supporting = errors["SMB_USER"] ?: "Main login for SMB, web page, and admin page",
                            isError = errors.containsKey("SMB_USER"),
                            testTag = "config_smb_user",
                        )
                        OutlinedTextField(
                            value = draft.smbPass,
                            onValueChange = { onUpdateDraft { c -> c.copy(smbPass = it) } },
                            label = { Text("SMB_PASS") },
                            singleLine = true,
                            isError = errors.containsKey("SMB_PASS"),
                            visualTransformation = if (showPass) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = {
                                            val pw = generateStrongSmbPassword(12)
                                            showPass = true
                                            onUpdateDraft { c -> c.copy(smbPass = pw) }
                                        },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("config_generate_pass"),
                                    ) {
                                        Icon(
                                            Icons.Filled.Key,
                                            contentDescription = "Generate strong password",
                                        )
                                    }
                                    IconButton(
                                        onClick = { showPass = !showPass },
                                        modifier = Modifier.size(48.dp),
                                    ) {
                                        Icon(
                                            if (showPass) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                            contentDescription = stringResource(R.string.cd_show_password),
                                        )
                                    }
                                }
                            },
                            supportingText = {
                                Text(errors["SMB_PASS"] ?: "Avoid spaces, single quote ('), and percent (%)")
                            },
                            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("config_smb_pass"),
                        )
                        if (draft.smbUser == "admin" && draft.smbPass == "admin123") {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("default_creds_warning"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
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
                                        text = "Still using the default login (admin / admin123). Change it before sharing on a network.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onErrorContainer,
                                    )
                                }
                            }
                        }
                        PasswordStrengthBar(password = draft.smbPass)
                        ConfigField(
                            label = "SERVER_NAME",
                            value = draft.serverName,
                            onValueChange = { onUpdateDraft { c -> c.copy(serverName = it) } },
                            supporting = errors["SERVER_NAME"] ?: "NetBIOS name (max 15 chars, no spaces)",
                            isError = errors.containsKey("SERVER_NAME"),
                            testTag = "config_server_name",
                        )
                    }
                }
            }

            // Storage & Shares
            if (selectedCategory == ConfigCategory.ALL || selectedCategory == ConfigCategory.STORAGE) {
                item {
                    ConfigSectionCard(
                        icon = Icons.Filled.Folder,
                        title = "Storage & Shares",
                        subtitle = "SMB & HTTP exposed directories",
                        accentColor = MaterialTheme.colorScheme.secondary,
                        errorCount = storageErrors,
                    ) {
                        ConfigField(
                            label = "SHARE_NAME",
                            value = draft.shareName,
                            onValueChange = { onUpdateDraft { c -> c.copy(shareName = it) } },
                            supporting = errors["SHARE_NAME"] ?: "Primary internal storage SMB share name",
                            isError = errors.containsKey("SHARE_NAME"),
                            testTag = "config_share_name",
                        )
                        ConfigField(
                            label = "SHARE_PATH",
                            value = draft.sharePath,
                            onValueChange = { onUpdateDraft { c -> c.copy(sharePath = it) } },
                            supporting = errors["SHARE_PATH"] ?: "Default: /storage/emulated/0",
                            isError = errors.containsKey("SHARE_PATH"),
                            testTag = "config_share_path",
                        )
                        ConfigField(
                            label = "SDCARD_SHARE",
                            value = draft.sdcardShare,
                            onValueChange = { onUpdateDraft { c -> c.copy(sdcardShare = it) } },
                            supporting = "Share name for removable SD card if inserted",
                            isError = false,
                            testTag = "config_sdcard_share",
                        )
                        ConfigField(
                            label = "WEB_ROOT",
                            value = draft.webRoot,
                            onValueChange = { onUpdateDraft { c -> c.copy(webRoot = it) } },
                            supporting = errors["WEB_ROOT"] ?: "/storage exposes internal + SD card",
                            isError = errors.containsKey("WEB_ROOT"),
                            testTag = "config_web_root",
                        )
                    }
                }
            }

            // Network & SMB Protocol + Web & Admin Console
            if (selectedCategory == ConfigCategory.ALL || selectedCategory == ConfigCategory.NETWORK) {
                item {
                    ConfigSectionCard(
                        icon = Icons.Filled.SettingsEthernet,
                        title = "SMB Network",
                        subtitle = "Fallback port & minimum protocol",
                        accentColor = MaterialTheme.colorScheme.tertiary,
                        errorCount = if (errors.containsKey("FALLBACK_PORT")) 1 else 0,
                    ) {
                        ConfigField(
                            label = "FALLBACK_PORT",
                            value = draft.fallbackPort,
                            onValueChange = { onUpdateDraft { c -> c.copy(fallbackPort = it.filter(Char::isDigit)) } },
                            supporting = errors["FALLBACK_PORT"] ?: "Used when Android blocks port 445",
                            isError = errors.containsKey("FALLBACK_PORT"),
                            keyboardType = KeyboardType.Number,
                            testTag = "config_fallback_port",
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                "MIN_PROTOCOL",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                listOf("SMB2_02", "SMB2_10", "SMB3_00", "SMB3_11").forEach { proto ->
                                    FilterChip(
                                        selected = draft.minProtocol == proto,
                                        onClick = { onUpdateDraft { c -> c.copy(minProtocol = proto) } },
                                        label = { Text(proto, fontFamily = JetBrainsMonoFontFamily) },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("config_proto_${proto.lowercase()}"),
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    ConfigSectionCard(
                        icon = Icons.Filled.Public,
                        title = "Web Page & Admin Panel",
                        subtitle = "HTTP file server & remote dashboard",
                        accentColor = MaterialTheme.colorScheme.primary,
                        errorCount = listOf("WEB_PORT", "ADMIN_PORT", "WEB_TITLE").count { errors.containsKey(it) },
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            ConfigField(
                                label = "WEB_PORT",
                                value = draft.webPort,
                                onValueChange = { onUpdateDraft { c -> c.copy(webPort = it.filter(Char::isDigit)) } },
                                supporting = errors["WEB_PORT"] ?: "Default 8080",
                                isError = errors.containsKey("WEB_PORT"),
                                keyboardType = KeyboardType.Number,
                                modifier = Modifier.weight(1f),
                                testTag = "config_web_port",
                            )
                            ConfigField(
                                label = "ADMIN_PORT",
                                value = draft.adminPort,
                                onValueChange = { onUpdateDraft { c -> c.copy(adminPort = it.filter(Char::isDigit)) } },
                                supporting = errors["ADMIN_PORT"] ?: "Default 8081",
                                isError = errors.containsKey("ADMIN_PORT"),
                                keyboardType = KeyboardType.Number,
                                modifier = Modifier.weight(1f),
                                testTag = "config_admin_port",
                            )
                        }
                        ConfigField(
                            label = "WEB_TITLE",
                            value = draft.webTitle,
                            onValueChange = { onUpdateDraft { c -> c.copy(webTitle = it) } },
                            supporting = errors["WEB_TITLE"] ?: "Shown at top of web page (no spaces)",
                            isError = errors.containsKey("WEB_TITLE"),
                            testTag = "config_web_title",
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                "WEB_SERVER",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                listOf("quantum", "auto", "filebrowser", "miniserve").forEach { mode ->
                                    FilterChip(
                                        selected = draft.webServer == mode,
                                        onClick = { onUpdateDraft { c -> c.copy(webServer = mode) } },
                                        label = { Text(mode, fontFamily = JetBrainsMonoFontFamily) },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("config_web_$mode"),
                                    )
                                }
                            }
                        }
                        ConfigField(
                            label = "QB_VERSION",
                            value = draft.qbVersion,
                            onValueChange = { onUpdateDraft { c -> c.copy(qbVersion = it) } },
                            supporting = "latest or pinned release tag (e.g. v2.0.2-stable)",
                            isError = false,
                            testTag = "config_qb_version",
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(12.dp)) }
        }

        // Sticky Save / Deploy Action Bar
        AnimatedVisibility(visible = state.hasUnsavedConfigChanges || errors.isNotEmpty() || state.rootInfo.isGranted) {
            Surface(
                tonalElevation = 6.dp,
                shadowElevation = 8.dp,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        val statusColor = when {
                            errors.isNotEmpty() -> MaterialTheme.colorScheme.error
                            state.hasUnsavedConfigChanges -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            PulseStatusDot(
                                color = statusColor,
                                active = state.hasUnsavedConfigChanges || errors.isNotEmpty(),
                                size = 8.dp,
                            )
                            Text(
                                text = when {
                                    errors.isNotEmpty() -> "${errors.size} validation issue(s)"
                                    state.hasUnsavedConfigChanges -> "${state.configDiffCount} pending change(s)"
                                    else -> "Config synced locally"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = statusColor,
                            )
                        }
                        if (state.hasUnsavedConfigChanges) {
                            Row {
                                IconButton(onClick = onPreviewDiff, modifier = Modifier.testTag("config_diff_button")) {
                                    Icon(Icons.AutoMirrored.Filled.CompareArrows, contentDescription = "Preview diff")
                                }
                                IconButton(onClick = onRevert, modifier = Modifier.testTag("config_revert_button")) {
                                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Revert changes")
                                }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (state.hasUnsavedConfigChanges) {
                            OutlinedButton(
                                onClick = onSave,
                                enabled = errors.isEmpty() && !state.isSavingScript && !state.isDeploying,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("config_save_button"),
                            ) {
                                if (state.isSavingScript && !state.isDeploying) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Saving…")
                                } else {
                                    Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Save")
                                }
                            }
                        }
                        Button(
                            onClick = onSaveAndDeploy,
                            enabled = errors.isEmpty() && !state.isDeploying && !state.isSavingScript,
                            modifier = Modifier
                                .weight(1.3f)
                                .heightIn(min = 48.dp)
                                .testTag("config_deploy_button"),
                        ) {
                            if (state.isDeploying || state.isSavingScript) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                            } else {
                                Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                            Text(
                                when {
                                    state.isDeploying -> "Deploying…"
                                    state.isSavingScript -> "Saving…"
                                    state.hasUnsavedConfigChanges -> "Save & Deploy"
                                    else -> if (state.isStandaloneMode) "Deploy Script" else "Deploy to Termux"
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConfigSectionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accentColor: Color,
    errorCount: Int = 0,
    content: @Composable () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            1.dp,
            if (errorCount > 0) MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.outlineVariant,
        ),
        shape = MaterialTheme.shapes.medium,
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = accentColor.copy(alpha = 0.14f),
                        border = BorderStroke(0.75.dp, accentColor.copy(alpha = 0.30f)),
                        modifier = Modifier.size(36.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                icon,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    Column {
                        Text(
                            title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (errorCount > 0) {
                    StatusBadge(
                        label = "$errorCount ERR",
                        active = true,
                        accentColor = MaterialTheme.colorScheme.error,
                    )
                }
            }
            content()
        }
    }
}

@Composable
private fun ConfigField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    supporting: String,
    isError: Boolean,
    testTag: String,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        isError = isError,
        supportingText = { Text(supporting) },
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag(testTag),
    )
}

private fun generateStrongSmbPassword(length: Int): String {
    val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789"
    val rng = SecureRandom()
    return buildString(length) {
        repeat(length) {
            append(alphabet[rng.nextInt(alphabet.length)])
        }
    }
}

