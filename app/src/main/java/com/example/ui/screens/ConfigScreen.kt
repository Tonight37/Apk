package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SettingsEthernet
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ScriptConfig
import com.example.ui.MainUiState
import com.example.ui.theme.JetBrainsMonoFontFamily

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
    val draft = state.configDraft
    val errors = remember(draft) { draft.validationErrors() }
    var showPass by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Script Variables", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "Edit the configuration block at the top of the Termux SMB script with live validation before writing or deploying.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Authentication & Identity
            item {
                ConfigSectionCard(icon = Icons.Filled.Lock, title = "Login & Identity") {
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
                            IconButton(onClick = { showPass = !showPass }) {
                                Icon(
                                    if (showPass) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = stringResource(R.string.cd_show_password),
                                )
                            }
                        },
                        supportingText = {
                            Text(errors["SMB_PASS"] ?: "Avoid spaces, single quote ('), and percent (%)")
                        },
                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("config_smb_pass"),
                    )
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

            // Storage & Shares
            item {
                ConfigSectionCard(icon = Icons.Filled.Folder, title = "Storage & Shares") {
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

            // Network & SMB Protocol
            item {
                ConfigSectionCard(icon = Icons.Filled.SettingsEthernet, title = "SMB Network") {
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
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("SMB2_02", "SMB2_10", "SMB3_00", "SMB3_11").forEach { proto ->
                                FilterChip(
                                    selected = draft.minProtocol == proto,
                                    onClick = { onUpdateDraft { c -> c.copy(minProtocol = proto) } },
                                    label = { Text(proto, fontFamily = JetBrainsMonoFontFamily) },
                                )
                            }
                        }
                    }
                }
            }

            // Web & Admin Console
            item {
                ConfigSectionCard(icon = Icons.Filled.Public, title = "Web Page & Admin Panel") {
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
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("quantum", "auto", "filebrowser", "miniserve").forEach { mode ->
                                FilterChip(
                                    selected = draft.webServer == mode,
                                    onClick = { onUpdateDraft { c -> c.copy(webServer = mode) } },
                                    label = { Text(mode, fontFamily = JetBrainsMonoFontFamily) },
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

            item { Spacer(Modifier.height(12.dp)) }
        }

        // Sticky Save / Deploy Action Bar
        AnimatedVisibility(visible = state.hasUnsavedConfigChanges || errors.isNotEmpty()) {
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
                        Text(
                            text = if (errors.isNotEmpty()) {
                                "${errors.size} validation issue(s)"
                            } else {
                                "${state.configDiffCount} pending change(s)"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = if (errors.isNotEmpty()) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                        )
                        Row {
                            IconButton(onClick = onPreviewDiff, modifier = Modifier.testTag("config_diff_button")) {
                                Icon(Icons.Filled.CompareArrows, contentDescription = "Preview diff")
                            }
                            IconButton(onClick = onRevert, modifier = Modifier.testTag("config_revert_button")) {
                                Icon(Icons.Filled.Undo, contentDescription = "Revert changes")
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = onSave,
                            enabled = errors.isEmpty(),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("config_save_button"),
                        ) {
                            Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Save")
                        }
                        Button(
                            onClick = onSaveAndDeploy,
                            enabled = errors.isEmpty() && !state.isDeploying,
                            modifier = Modifier
                                .weight(1.3f)
                                .testTag("config_deploy_button"),
                        ) {
                            Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Save & Deploy")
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
    content: @Composable () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = MaterialTheme.shapes.medium,
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(title, style = MaterialTheme.typography.titleMedium)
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
        modifier = modifier
            .fillMaxWidth()
            .testTag(testTag),
    )
}
