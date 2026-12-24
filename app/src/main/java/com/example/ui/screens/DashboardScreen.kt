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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SdStorage
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ActionGroup
import com.example.data.model.RootStatus
import com.example.data.model.ServerAction
import com.example.data.model.ServiceHealth
import com.example.ui.ExecutionTarget
import com.example.ui.MainUiState
import com.example.ui.components.StatusBadge
import com.example.ui.components.formatBytes
import com.example.ui.theme.JetBrainsMonoFontFamily

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
    state: MainUiState,
    onRequestRoot: () -> Unit,
    onRefreshTelemetry: () -> Unit,
    onRunAction: (ServerAction) -> Unit,
    onSelectTarget: (ExecutionTarget) -> Unit,
    onImportScript: () -> Unit,
    onPullFromTermux: () -> Unit,
    onDeployToTermux: () -> Unit,
    onOpenPrefixDialog: () -> Unit,
    onCopyMessage: (String) -> Unit,
    onGoToConsole: () -> Unit,
) {
    val context = LocalContext.current

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Hero Root Status Card
        item {
            RootHeroCard(
                state = state,
                onRequestRoot = onRequestRoot,
                onOpenPrefixDialog = onOpenPrefixDialog,
                onDeployToTermux = onDeployToTermux,
                onPullFromTermux = onPullFromTermux,
            )
        }

        // Active truncated script alert
        if (state.validation.isLikelyTruncated) {
            item {
                TruncatedScriptBanner(
                    detail = state.validation.truncationDetail,
                    onImport = onImportScript,
                    onPull = onPullFromTermux,
                )
            }
        }

        // Running job live strip
        item {
            AnimatedVisibility(visible = state.activeJob?.isRunning == true) {
                val job = state.activeJob
                if (job != null) {
                    Surface(
                        onClick = onGoToConsole,
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "Running: ${job.title}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                                Text(
                                    job.commandDisplay,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                "VIEW",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }

        // Execution Target Switcher
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = MaterialTheme.shapes.medium,
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Execution Target", style = MaterialTheme.typography.titleSmall)
                        StatusBadge(
                            label = if (state.rootInfo.termuxScriptInstalled) {
                                "Termux: ${formatBytes(state.rootInfo.termuxScriptSizeBytes.toInt())}"
                            } else {
                                "Termux bin missing"
                            },
                            active = state.rootInfo.termuxScriptInstalled,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = state.executionTarget == ExecutionTarget.STAGED_SCRIPT,
                            onClick = { onSelectTarget(ExecutionTarget.STAGED_SCRIPT) },
                            label = { Text("App Active Script") },
                            modifier = Modifier.testTag("target_staged_chip"),
                        )
                        FilterChip(
                            selected = state.executionTarget == ExecutionTarget.TERMUX_BIN,
                            onClick = { onSelectTarget(ExecutionTarget.TERMUX_BIN) },
                            label = { Text("Termux /bin/smb") },
                            modifier = Modifier.testTag("target_termux_chip"),
                        )
                    }
                }
            }
        }

        // Live Service Status & Telemetry
        item {
            ServiceTelemetryCard(
                state = state,
                onRefresh = onRefreshTelemetry,
                onCopy = { label, text ->
                    copyToClipboard(context, label, text)
                    onCopyMessage("Copied $label")
                },
            )
        }

        // Quick Actions by Group
        ActionGroup.entries.forEach { group ->
            val groupActions = state.actions.filter { it.group == group }
            if (groupActions.isNotEmpty()) {
                item(key = "group_${group.name}") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = group.title.uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                        )
                        val rows = groupActions.chunked(2)
                        rows.forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                rowItems.forEach { action ->
                                    ActionTile(
                                        action = action,
                                        enabled = state.activeJob?.isRunning != true,
                                        onClick = { onRunAction(action) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                if (rowItems.size == 1) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun RootHeroCard(
    state: MainUiState,
    onRequestRoot: () -> Unit,
    onOpenPrefixDialog: () -> Unit,
    onDeployToTermux: () -> Unit,
    onPullFromTermux: () -> Unit,
) {
    val info = state.rootInfo
    val gradientColors = when (info.status) {
        RootStatus.GRANTED -> listOf(
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
            MaterialTheme.colorScheme.surface,
        )
        RootStatus.DENIED, RootStatus.UNAVAILABLE -> listOf(
            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
            MaterialTheme.colorScheme.surface,
        )
        else -> listOf(
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.surface,
        )
    }

    Card(
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(
            1.dp,
            when (info.status) {
                RootStatus.GRANTED -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                RootStatus.DENIED, RootStatus.UNAVAILABLE -> MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
                else -> MaterialTheme.colorScheme.outline
            },
        ),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.linearGradient(gradientColors))
                .padding(18.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = when (info.status) {
                            RootStatus.GRANTED -> MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                            RootStatus.DENIED, RootStatus.UNAVAILABLE -> MaterialTheme.colorScheme.error.copy(alpha = 0.18f)
                            else -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f)
                        },
                        modifier = Modifier.size(46.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (info.status == RootStatus.CHECKING) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    strokeWidth = 2.5.dp,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            } else {
                                Icon(
                                    imageVector = if (info.isGranted) Icons.Filled.CheckCircle else Icons.Filled.Security,
                                    contentDescription = null,
                                    tint = when (info.status) {
                                        RootStatus.GRANTED -> MaterialTheme.colorScheme.primary
                                        RootStatus.DENIED, RootStatus.UNAVAILABLE -> MaterialTheme.colorScheme.error
                                        else -> MaterialTheme.colorScheme.secondary
                                    },
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = when (info.status) {
                                RootStatus.GRANTED -> "Root Shell Active"
                                RootStatus.CHECKING -> "Requesting Superuser…"
                                RootStatus.DENIED -> "Root Access Denied"
                                RootStatus.UNAVAILABLE -> "No su Binary Found"
                                RootStatus.UNKNOWN -> "libsu Root Engine"
                            },
                            style = MaterialTheme.typography.titleLarge,
                        )
                        Text(
                            text = when (info.status) {
                                RootStatus.GRANTED -> "${info.suManager} • SELinux ${info.selinux}"
                                RootStatus.CHECKING -> "Tap Grant in Magisk / KernelSU / APatch"
                                RootStatus.DENIED, RootStatus.UNAVAILABLE -> info.errorMessage.ifEmpty { "Grant root to run Termux script" }
                                RootStatus.UNKNOWN -> "Tap below to request superuser via libsu"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(
                        onClick = onOpenPrefixDialog,
                        modifier = Modifier.testTag("termux_prefix_button"),
                    ) {
                        Icon(Icons.Filled.Settings, contentDescription = "Termux prefix settings")
                    }
                }

                if (info.isGranted) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        StatusBadge(
                            label = if (info.termuxInstalled) "Termux OK" else "No Termux",
                            active = info.termuxInstalled,
                        )
                        StatusBadge(
                            label = if (info.termuxBashAvailable) "bash OK" else "sh fallback",
                            active = info.termuxBashAvailable,
                            accentColor = MaterialTheme.colorScheme.secondary,
                        )
                        if (info.kernel.isNotBlank()) {
                            StatusBadge(
                                label = "Linux ${info.kernel.substringBefore("-")}",
                                active = true,
                                accentColor = MaterialTheme.colorScheme.tertiary,
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = onRequestRoot,
                        enabled = info.status != RootStatus.CHECKING,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("grant_root_button"),
                    ) {
                        Icon(
                            if (info.isGranted) Icons.Filled.Refresh else Icons.Filled.Security,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (info.isGranted) "Re-check Root" else "Grant Root Access")
                    }
                    if (info.isGranted) {
                        OutlinedButton(
                            onClick = onDeployToTermux,
                            enabled = !state.isDeploying,
                            modifier = Modifier.testTag("hero_deploy_button"),
                        ) {
                            Icon(Icons.Filled.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (state.isDeploying) "…" else "Deploy")
                        }
                    }
                }

                if (info.isGranted && info.termuxScriptInstalled) {
                    OutlinedButton(
                        onClick = onPullFromTermux,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pull_termux_button"),
                    ) {
                        Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Load Installed Script from Termux")
                    }
                }
            }
        }
    }
}

@Composable
private fun TruncatedScriptBanner(
    detail: String,
    onImport: () -> Unit,
    onPull: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "Attached Script Cut Off at 100 KB",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
            }
            Text(
                detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onImport,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.tertiary,
                        contentColor = MaterialTheme.colorScheme.onTertiary,
                    ),
                    modifier = Modifier.testTag("banner_import_script_button"),
                ) {
                    Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Import Full .sh")
                }
                OutlinedButton(onClick = onPull, modifier = Modifier.testTag("banner_pull_termux_button")) {
                    Text("Pull Termux")
                }
            }
        }
    }
}

@Composable
private fun ServiceTelemetryCard(
    state: MainUiState,
    onRefresh: () -> Unit,
    onCopy: (String, String) -> Unit,
) {
    val t = state.telemetry
    val ip = t.ipAddress.ifEmpty { "—" }
    val smbPort = t.activeSmbPort ?: state.savedConfig.fallbackPort.toIntOrNull() ?: 8445
    val services = if (t.services.isNotEmpty()) {
        t.services
    } else {
        listOf(
            ServiceHealth("smb", "SMB Server", false, "port ${state.savedConfig.fallbackPort}"),
            ServiceHealth("nmbd", "NetBIOS Name", false, "optional", optional = true),
            ServiceHealth("web", "Web Browser", false, "${state.savedConfig.webServer} :${state.savedConfig.webPort}"),
            ServiceHealth("admin", "Admin Console", false, "port ${state.savedConfig.adminPort}"),
        )
    }

    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Dns, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Services & Endpoints", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                if (state.isRefreshingTelemetry) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                }
                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier.testTag("refresh_telemetry_button"),
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.cd_refresh_status))
                }
            }

            // 2x2 service status grid
            services.chunked(2).forEach { pair ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { svc ->
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            modifier = Modifier.weight(1f),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                svc.running -> MaterialTheme.colorScheme.primary
                                                svc.optional -> MaterialTheme.colorScheme.outline
                                                else -> MaterialTheme.colorScheme.error.copy(alpha = 0.7f)
                                            }
                                        )
                                )
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text(svc.name, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        svc.detail,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Hardware metrics strip
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricMini(
                    icon = Icons.Filled.Storage,
                    label = if (t.internalFreeGb.isNotEmpty()) "${t.internalFreeGb}/${t.internalTotalGb} GB" else "Internal",
                    modifier = Modifier.weight(1f),
                )
                MetricMini(
                    icon = if (t.batteryCharging) Icons.Filled.BatteryChargingFull else Icons.Filled.BatteryStd,
                    label = t.batteryPercent?.let { "$it%" } ?: "Battery —",
                    modifier = Modifier.weight(1f),
                )
                MetricMini(
                    icon = Icons.Filled.SdStorage,
                    label = if (t.sdCardPath.isNotEmpty()) "SD Mounted" else "No SD",
                    modifier = Modifier.weight(1f),
                )
            }

            if (t.ipAddress.isNotEmpty()) {
                val webUrl = "http://$ip:${state.savedConfig.webPort}"
                val adminUrl = "http://$ip:${state.savedConfig.adminPort}"
                val smbUrl = if (smbPort == 445) "smb://$ip/${state.savedConfig.shareName}" else "smb://$ip:$smbPort/${state.savedConfig.shareName}"
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    EndpointRow("SMB", smbUrl, onCopy)
                    EndpointRow("Web", webUrl, onCopy)
                    EndpointRow("Admin", adminUrl, onCopy)
                }
            } else {
                Text(
                    "Grant root and tap refresh to detect live Wi-Fi IP, running daemons, battery, and storage.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun MetricMini(icon: ImageVector, label: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.secondary)
            Spacer(Modifier.width(5.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun EndpointRow(label: String, value: String, onCopy: (String, String) -> Unit) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.width(46.dp),
            )
            Text(
                value,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            IconButton(onClick = { onCopy(label, value) }) {
                Icon(Icons.Filled.ContentCopy, contentDescription = stringResource(R.string.cd_copy), modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun ActionTile(
    action: ServerAction,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val icon = when (action.id) {
        "start" -> Icons.Filled.PlayArrow
        "stop" -> Icons.Filled.Stop
        "movies_check", "movies_status" -> Icons.Filled.Movie
        else -> Icons.Filled.Terminal
    }
    val tint = when {
        action.destructive -> MaterialTheme.colorScheme.error
        action.id == "start" -> MaterialTheme.colorScheme.primary
        action.group == ActionGroup.MOVIES -> MaterialTheme.colorScheme.tertiary
        action.group == ActionGroup.LOGS -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.primary
    }

    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, tint.copy(alpha = if (enabled) 0.35f else 0.14f)),
        modifier = modifier.testTag("action_${action.id}"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = tint.copy(alpha = 0.14f),
                modifier = Modifier.size(34.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
                }
            }
            Spacer(Modifier.width(10.dp))
            Column {
                Text(
                    action.label,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    action.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
}
