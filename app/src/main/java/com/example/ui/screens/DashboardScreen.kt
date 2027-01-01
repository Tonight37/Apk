package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Article
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CastConnected
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SystemUpdateAlt
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.ActionGroup
import com.example.data.model.LogStream
import com.example.data.model.RootInfo
import com.example.data.model.RootStatus
import com.example.data.model.ServerAction
import com.example.data.model.ServiceHealth
import com.example.ui.ExecutionTarget
import com.example.ui.MainUiState
import com.example.ui.components.GlowHeroSurface
import com.example.ui.components.KillJobPillButton
import com.example.ui.components.PulseStatusDot
import com.example.ui.components.SectionHeaderRow
import com.example.ui.components.StatusBadge
import com.example.ui.components.WindowChromeDots
import com.example.ui.components.formatBytes
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalAppAppearance
import com.example.ui.theme.TerminalBorder
import com.example.ui.theme.TerminalCanvas
import com.example.ui.theme.TerminalStderr
import com.example.ui.theme.TerminalStdout
import com.example.ui.theme.TerminalSuccess
import com.example.ui.theme.TerminalSystem
import com.example.ui.theme.TerminalWarn
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
    state: MainUiState,
    onRequestRoot: () -> Unit,
    onRefreshTelemetry: () -> Unit,
    onToggleWakeLock: () -> Unit,
    onToggleAutoStartOnBoot: () -> Unit = {},
    onSetupStandalone: (Boolean) -> Unit = {},
    onServiceControl: (String, Boolean) -> Unit,
    onRunAction: (ServerAction) -> Unit,
    onCancelProcess: () -> Unit,
    onSelectTarget: (ExecutionTarget) -> Unit,
    onToggleAutoOpenConsole: () -> Unit,
    onImportScript: () -> Unit,
    onPullFromTermux: () -> Unit,
    onDeployToTermux: () -> Unit,
    onDeployBundledUpdate: () -> Unit = onDeployToTermux,
    onOpenPrefixDialog: () -> Unit,
    onCopyMessage: (String) -> Unit,
    onGoToConsole: () -> Unit,
    onGoToScreenMirror: () -> Unit = {},
    onGoToUsers: () -> Unit = {},
) {
    val context = LocalContext.current
    var selectedActionGroup by remember { mutableStateOf<ActionGroup?>(null) }

    val groupedRows = remember(state.actions, selectedActionGroup) {
        val groups = selectedActionGroup?.let { listOf(it) } ?: ActionGroup.entries.toList()
        groups.mapNotNull { group ->
            val groupActions = state.actions.filter { it.group == group }
            if (groupActions.isEmpty()) null else group to groupActions.chunked(2)
        }
    }
    val recentPreviewLines = remember(state.consoleLogs) {
        state.consoleLogs.takeLast(5)
    }

    val compact = LocalAppAppearance.current.isCompact
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = if (compact) 12.dp else 16.dp, vertical = if (compact) 10.dp else 14.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp),
    ) {
        // Hero Root & Deployment Command Deck
        item(key = "hero_card") {
            RootHeroCard(
                state = state,
                onRequestRoot = onRequestRoot,
                onSetupStandalone = onSetupStandalone,
                onOpenPrefixDialog = onOpenPrefixDialog,
                onDeployToTermux = {
                    if (state.rootInfo.isTermuxOutdated) onDeployBundledUpdate() else onDeployToTermux()
                },
                onPullFromTermux = onPullFromTermux,
            )
        }

        // Outdated runtime script upgrade banner
        if (state.rootInfo.isGranted && state.rootInfo.isTermuxOutdated && !state.validation.isLikelyTruncated) {
            item(key = "upgrade_v61_banner") {
                val installedLabel = when {
                    state.rootInfo.termuxScriptVersion.isNotBlank() && state.rootInfo.termuxScriptRev > 0 ->
                        "${state.rootInfo.termuxScriptVersion} (rev ${state.rootInfo.termuxScriptRev})"
                    state.rootInfo.termuxScriptVersion.isNotBlank() -> state.rootInfo.termuxScriptVersion
                    state.rootInfo.termuxScriptRev > 0 -> "rev ${state.rootInfo.termuxScriptRev}"
                    else -> "older"
                }
                UpgradeTermuxBanner(
                    installedVersion = installedLabel,
                    isStandalone = state.isStandaloneMode,
                    isDeploying = state.isDeploying,
                    onDeploy = onDeployBundledUpdate,
                )
            }
        }

        // Active truncated script alert
        if (state.validation.isLikelyTruncated) {
            item(key = "truncated_banner") {
                TruncatedScriptBanner(
                    detail = state.validation.truncationDetail,
                    hasTermuxBin = state.rootInfo.termuxScriptInstalled,
                    isStandalone = state.isStandaloneMode,
                    onImport = onImportScript,
                    onPull = onPullFromTermux,
                )
            }
        }

        // Running job live strip with elapsed timer + prominent Kill button
        item(key = "running_job_strip") {
            AnimatedVisibility(visible = state.activeJob?.isRunning == true) {
                val job = state.activeJob
                if (job != null) {
                    var nowMs by remember(job.id) { mutableLongStateOf(System.currentTimeMillis()) }
                    LaunchedEffect(job.id, job.isRunning) {
                        while (job.isRunning) {
                            nowMs = System.currentTimeMillis()
                            delay(500)
                        }
                    }
                    val elapsedSec = ((nowMs - job.startedAtMs).coerceAtLeast(0L)) / 1000.0
                    GlowHeroSurface(
                        glowColor = MaterialTheme.colorScheme.secondary,
                        borderColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.62f),
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Surface(
                            onClick = onGoToConsole,
                            color = Color.Transparent,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.secondary,
                                )
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            job.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false),
                                        )
                                        StatusBadge(
                                            label = "%.1fs".format(elapsedSec),
                                            active = true,
                                            accentColor = MaterialTheme.colorScheme.secondary,
                                        )
                                    }
                                    Text(
                                        job.commandDisplay,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                KillJobPillButton(
                                    isCancelling = state.isCancellingJob,
                                    onClick = onCancelProcess,
                                    compact = true,
                                    modifier = Modifier.testTag("dashboard_stop_job_button"),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Live Service Status & Bento System Telemetry
        item(key = "service_telemetry") {
            ServiceTelemetryCard(
                state = state,
                onRefresh = onRefreshTelemetry,
                onServiceControl = onServiceControl,
                onCopy = { label, text ->
                    copyToClipboard(context, label, text)
                    onCopyMessage("Copied $label")
                },
                onOpenUrl = { url ->
                    val opened = runCatching {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                        context.startActivity(intent)
                    }.isSuccess
                    if (!opened) onCopyMessage("No browser found to open $url")
                },
            )
        }

        // Wake Lock & Keep-Alive Control
        item(key = "wakelock_card") {
            WakeLockCard(
                state = state,
                onToggle = onToggleWakeLock,
            )
        }

        // Boot Auto-Start & Magisk/KSU Service Control
        item(key = "autostart_card") {
            BootAutoStartCard(
                state = state,
                onToggle = onToggleAutoStartOnBoot,
            )
        }

        // Studio & Access Quick-Launch Pair
        item(key = "quick_launch_pair") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeaderRow(
                    title = "Studio & Access",
                    badge = if (state.extraUsers.users.isNotEmpty()) "${state.extraUsers.users.size} users" else null,
                    accentColor = MaterialTheme.colorScheme.secondary,
                )
                GlowHeroSurface(
                    glowColor = MaterialTheme.colorScheme.secondary,
                    borderColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f),
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Surface(
                        onClick = onGoToScreenMirror,
                        color = Color.Transparent,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dashboard_screen_mirror_card"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        Brush.linearGradient(
                                            colors = listOf(
                                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.24f),
                                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.10f),
                                            ),
                                        ),
                                    ),
                            ) {
                                Icon(
                                    Icons.Filled.CastConnected,
                                    contentDescription = stringResource(R.string.cd_open_screen_mirror),
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("Wireless Screen Mirroring", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "${state.screenConfig.maxSize.label} • ${state.screenConfig.fps.label} • ${state.screenConfig.bitrate.label} • ${state.screenConfig.codec.label}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            StatusBadge(
                                label = "Studio",
                                active = true,
                                accentColor = MaterialTheme.colorScheme.secondary,
                            )
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
                GlowHeroSurface(
                    glowColor = MaterialTheme.colorScheme.primary,
                    borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.40f),
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Surface(
                        onClick = onGoToUsers,
                        color = Color.Transparent,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dashboard_users_card"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        Brush.linearGradient(
                                            colors = listOf(
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.24f),
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
                                            ),
                                        ),
                                    ),
                            ) {
                                Icon(
                                    Icons.Filled.Group,
                                    contentDescription = "Manage extra users",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("Extra Users & Permissions", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    if (state.extraUsers.webBackend.isNotBlank()) {
                                        "SMB shares + ${state.extraUsers.backendDisplayName} on port ${state.extraUsers.webPort}"
                                    } else {
                                        "SMB & port ${state.extraUsers.webPort} extra logins"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            StatusBadge(
                                label = if (state.extraUsers.users.isEmpty()) "Manage" else "${state.extraUsers.users.size}",
                                active = true,
                                accentColor = MaterialTheme.colorScheme.primary,
                            )
                            Icon(
                                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }
        }

        // Execution Target Switcher
        item(key = "execution_target") {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shape = MaterialTheme.shapes.medium,
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Execution Target", style = MaterialTheme.typography.titleSmall)
                        StatusBadge(
                            label = when {
                                state.rootInfo.termuxScriptInstalled && state.isStandaloneMode ->
                                    "Runtime: ${formatBytes(state.rootInfo.termuxScriptSizeBytes)}"
                                state.rootInfo.termuxScriptInstalled ->
                                    "Termux: ${formatBytes(state.rootInfo.termuxScriptSizeBytes)}"
                                state.isStandaloneMode -> "Runtime bin missing"
                                else -> "Termux bin missing"
                            },
                            active = state.rootInfo.termuxScriptInstalled,
                        )
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = state.executionTarget == ExecutionTarget.STAGED_SCRIPT,
                            onClick = { onSelectTarget(ExecutionTarget.STAGED_SCRIPT) },
                            label = { Text("App Active Script") },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("target_staged_chip"),
                        )
                        FilterChip(
                            selected = state.executionTarget == ExecutionTarget.TERMUX_BIN,
                            onClick = { onSelectTarget(ExecutionTarget.TERMUX_BIN) },
                            label = { Text(if (state.isStandaloneMode) "Runtime /bin/smb" else "Termux /bin/smb") },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("target_termux_chip"),
                        )
                        FilterChip(
                            selected = state.autoOpenConsole,
                            onClick = onToggleAutoOpenConsole,
                            label = { Text("Auto-open Console") },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("auto_open_console_chip"),
                        )
                    }
                }
            }
        }

        // Latest Output Preview Card (so output is always visible on Dashboard too)
        if (recentPreviewLines.isNotEmpty()) {
            item(key = "latest_output_preview") {
                LatestOutputCard(
                    state = state,
                    lines = recentPreviewLines,
                    onGoToConsole = onGoToConsole,
                )
            }
        }

        // Filterable Quick Actions Header Bar
        item(key = "actions_filter_bar") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeaderRow(
                    title = "Quick Actions",
                    badge = "${state.actions.size} commands",
                    accentColor = MaterialTheme.colorScheme.primary,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = selectedActionGroup == null,
                        onClick = { selectedActionGroup = null },
                        label = { Text("All (${state.actions.size})") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                    ActionGroup.entries.forEach { group ->
                        val count = state.actions.count { it.group == group }
                        FilterChip(
                            selected = selectedActionGroup == group,
                            onClick = {
                                selectedActionGroup = if (selectedActionGroup == group) null else group
                            },
                            label = {
                                Text(
                                    when (group) {
                                        ActionGroup.CORE -> "Lifecycle ($count)"
                                        ActionGroup.MONITOR -> "Status ($count)"
                                        ActionGroup.LOGS -> "Logs ($count)"
                                        ActionGroup.MOVIES -> "Movies ($count)"
                                    }
                                )
                            },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
            }
        }

        // Quick Actions Grid
        groupedRows.forEach { (group, rows) ->
            item(key = "header_${group.name}") {
                val accent = when (group) {
                    ActionGroup.CORE -> MaterialTheme.colorScheme.primary
                    ActionGroup.MONITOR -> MaterialTheme.colorScheme.secondary
                    ActionGroup.LOGS -> MaterialTheme.colorScheme.secondary
                    ActionGroup.MOVIES -> MaterialTheme.colorScheme.tertiary
                }
                SectionHeaderRow(
                    title = group.title,
                    accentColor = accent,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            itemsIndexed(
                items = rows,
                key = { idx, _ -> "row_${group.name}_$idx" },
            ) { _, rowItems ->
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

        item(key = "bottom_spacer") { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun LatestOutputCard(
    state: MainUiState,
    lines: List<com.example.data.model.LogLine>,
    onGoToConsole: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = TerminalCanvas,
        border = BorderStroke(1.dp, TerminalBorder),
        shadowElevation = 4.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    WindowChromeDots()
                    PulseStatusDot(
                        color = if (state.activeJob?.isRunning == true) TerminalSystem else TerminalSuccess,
                        active = state.activeJob?.isRunning == true,
                        size = 7.dp,
                    )
                    Text(
                        text = state.activeJob?.let {
                            if (it.isRunning) "${it.title} • running"
                            else "${it.title} • exit ${it.exitCode}"
                        } ?: "Console Output",
                        style = MaterialTheme.typography.labelLarge,
                        color = TerminalStdout.copy(alpha = 0.92f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                TextButton(
                    onClick = onGoToConsole,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("dashboard_full_console_button"),
                ) {
                    Text("Full Console", fontSize = 12.sp)
                }
            }
            HorizontalDivider(color = TerminalBorder.copy(alpha = 0.8f), modifier = Modifier.padding(bottom = 6.dp))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                lines.forEach { line ->
                    val color = when (line.stream) {
                        LogStream.STDOUT -> TerminalStdout
                        LogStream.STDERR -> TerminalStderr
                        LogStream.SYSTEM -> TerminalSystem
                        LogStream.EXIT -> if (line.text.startsWith("✓")) TerminalSuccess else TerminalWarn
                    }
                    Text(
                        text = line.text.ifEmpty { " " },
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        color = color,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun RootHeroCard(
    state: MainUiState,
    onRequestRoot: () -> Unit,
    onSetupStandalone: (Boolean) -> Unit,
    onOpenPrefixDialog: () -> Unit,
    onDeployToTermux: () -> Unit,
    onPullFromTermux: () -> Unit,
) {
    val info = state.rootInfo
    val accent = when (info.status) {
        RootStatus.GRANTED -> MaterialTheme.colorScheme.primary
        RootStatus.DENIED, RootStatus.UNAVAILABLE -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.secondary
    }

    GlowHeroSurface(
        glowColor = accent,
        borderColor = accent.copy(alpha = if (info.isGranted) 0.45f else 0.35f),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = accent.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.32f)),
                    modifier = Modifier.size(48.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (info.status == RootStatus.CHECKING) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.5.dp,
                                color = accent,
                            )
                        } else {
                            Icon(
                                imageVector = if (info.isGranted) Icons.Filled.CheckCircle else Icons.Filled.Security,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = when (info.status) {
                            RootStatus.GRANTED -> "Root Engine Active"
                            RootStatus.CHECKING -> "Requesting Superuser…"
                            RootStatus.DENIED -> "Root Access Denied"
                            RootStatus.UNAVAILABLE -> "No su Binary Found"
                            RootStatus.UNKNOWN -> "libsu Root Engine"
                        },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = when (info.status) {
                            RootStatus.GRANTED -> "${info.suManager} • SELinux ${info.selinux}"
                            RootStatus.CHECKING -> "Tap Grant in Magisk / KernelSU / APatch"
                            RootStatus.DENIED, RootStatus.UNAVAILABLE -> info.errorMessage.ifEmpty { "Grant root to run server" }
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
                    Icon(Icons.Filled.Settings, contentDescription = "Runtime mode & prefix settings")
                }
            }

            if (info.isGranted) {
                val smbUp = state.telemetry.services.firstOrNull { it.id == "smb" }?.running == true
                val webUp = state.telemetry.services.firstOrNull { it.id == "web" }?.running == true
                val adminUp = state.telemetry.services.firstOrNull { it.id == "admin" }?.running == true
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                        "SMB" to smbUp,
                        "Web" to webUp,
                        "Admin" to adminUp,
                    ).forEach { (label, up) ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (up) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                            },
                            border = BorderStroke(
                                1.dp,
                                if (up) MaterialTheme.colorScheme.primary.copy(alpha = 0.42f)
                                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
                            ),
                            modifier = Modifier.weight(1f),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                PulseStatusDot(
                                    color = if (up) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                    active = up,
                                    size = 7.dp,
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "$label ${if (up) "ON" else "OFF"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (up) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StatusBadge(
                        label = if (state.isStandaloneMode) "Standalone Engine" else "Termux Mode",
                        active = true,
                        accentColor = MaterialTheme.colorScheme.secondary,
                    )
                    StatusBadge(
                        label = if (state.isStandaloneMode) {
                            if (info.isStandaloneReady) "Alpine + Samba OK" else "Setup Needed"
                        } else {
                            if (info.termuxInstalled) "Termux OK" else "No Termux"
                        },
                        active = if (state.isStandaloneMode) info.isStandaloneReady else info.termuxInstalled,
                    )
                    StatusBadge(
                        label = if (info.termuxBashAvailable) "bash OK" else "sh fallback",
                        active = info.termuxBashAvailable,
                        accentColor = MaterialTheme.colorScheme.secondary,
                    )
                    if (info.termuxScriptVersion.isNotBlank()) {
                        val upToDate = !info.isTermuxOutdated
                        val verLabel = if (info.termuxScriptRev > 0) {
                            "smb ${info.termuxScriptVersion} (${info.termuxScriptRev})"
                        } else {
                            "smb ${info.termuxScriptVersion}"
                        }
                        StatusBadge(
                            label = verLabel,
                            active = upToDate,
                            accentColor = if (upToDate) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error,
                        )
                    } else if (info.kernel.isNotBlank()) {
                        StatusBadge(
                            label = "Linux ${info.kernel.substringBefore("-")}",
                            active = true,
                            accentColor = MaterialTheme.colorScheme.tertiary,
                        )
                    }
                }
            }

            if (state.isBootstrappingRuntime) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text(
                            text = state.runtimeSetupStatus.ifBlank { "Installing Standalone Alpine runtime…" },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            if (info.isGranted && state.isStandaloneMode && (!info.isStandaloneReady || !info.termuxScriptInstalled)) {
                Button(
                    onClick = { onSetupStandalone(true) },
                    enabled = !state.isBootstrappingRuntime && !state.isDeploying,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("hero_setup_standalone_button"),
                ) {
                    if (state.isBootstrappingRuntime) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onSecondary,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Setting Up Standalone Runtime…")
                    } else {
                        Icon(Icons.Filled.Bolt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (!info.isStandaloneReady) "Setup Standalone Engine & Start Server" else "Deploy Script & Start Server")
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onRequestRoot,
                    enabled = info.status != RootStatus.CHECKING && !state.isBootstrappingRuntime,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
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
                        enabled = !state.isDeploying && !state.isBootstrappingRuntime,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("hero_deploy_button"),
                    ) {
                        if (state.isDeploying) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(6.dp))
                            Text("Updating…")
                        } else {
                            Icon(
                                if (info.isTermuxOutdated) Icons.Filled.SystemUpdateAlt else Icons.Filled.UploadFile,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(if (info.isTermuxOutdated) "Update" else "Deploy")
                        }
                    }
                }
            }

            if (info.isGranted && info.termuxScriptInstalled) {
                OutlinedButton(
                    onClick = onPullFromTermux,
                    enabled = !state.isPullingScript && !state.isDeploying && !state.isBootstrappingRuntime,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("pull_termux_button"),
                ) {
                    if (state.isPullingScript) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(if (state.isStandaloneMode) "Syncing from Runtime…" else "Syncing from Termux…")
                    } else {
                        Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (state.isStandaloneMode) "Sync Installed Script" else "Sync Installed Script from Termux")
                    }
                }
            }
            if (state.isSavingScript || state.isImportingScript) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        Text(
                            text = if (state.isImportingScript) "Importing script file…" else "Saving script changes…",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TruncatedScriptBanner(
    detail: String,
    hasTermuxBin: Boolean,
    isStandalone: Boolean,
    onImport: () -> Unit,
    onPull: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.72f),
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
                    "App Staged Script Cut Off at 100 KB",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
            }
            Text(
                if (hasTermuxBin) {
                    "$detail\nYour ${if (isStandalone) "Standalone" else "Termux"} /bin/smb is installed — tap Pull Script to sync the full script into the app."
                } else {
                    detail
                },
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
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("banner_import_script_button"),
                ) {
                    Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Import Full .sh")
                }
                OutlinedButton(
                    onClick = onPull,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("banner_pull_termux_button"),
                ) {
                    Text(if (isStandalone) "Pull Script" else "Pull Termux")
                }
            }
        }
    }
}

@Composable
private fun UpgradeTermuxBanner(
    installedVersion: String,
    isStandalone: Boolean,
    isDeploying: Boolean,
    onDeploy: () -> Unit,
) {
    GlowHeroSurface(
        glowColor = MaterialTheme.colorScheme.primary,
        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
        shape = MaterialTheme.shapes.medium,
    ) {
        val targetVerLabel = "${RootInfo.BUNDLED_SCRIPT_VERSION} (rev ${RootInfo.BUNDLED_SCRIPT_REV})"
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                    modifier = Modifier.size(38.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Filled.SystemUpdateAlt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        "Script Update Ready — $targetVerLabel",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        "Installed: $installedVersion  →  Bundled: $targetVerLabel",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = JetBrainsMonoFontFamily,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Text(
                "Upgrades ${if (isStandalone) "Standalone runtime" else "Termux"} to $targetVerLabel while keeping your SMB login, shares, and ports. Supports zero-Termux Alpine chroot, Magisk/KSU service.d autostart, and 'smb doctor'.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = onDeploy,
                enabled = !isDeploying,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("deploy_v26_banner_button"),
            ) {
                if (isDeploying) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Updating to ${RootInfo.BUNDLED_SCRIPT_VERSION}…")
                } else {
                    Icon(Icons.Filled.SystemUpdateAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Update to $targetVerLabel")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WakeLockCard(
    state: MainUiState,
    onToggle: () -> Unit,
) {
    val t = state.telemetry
    val appActive = state.appWakeLockHeld || t.wakeLockAppHeld
    val kernelActive = t.wakeLockKernelHeld
    val isHeld = appActive || kernelActive || t.wakeLockTermuxHeld
    val isAppOnly = isHeld && !kernelActive
    val accent = when {
        !isHeld -> MaterialTheme.colorScheme.outline
        isAppOnly -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.primary
    }
    val badgeLabel = when {
        !isHeld -> "RELEASED"
        kernelActive && appActive -> "HELD"
        kernelActive -> "KERNEL"
        else -> "APP ONLY"
    }
    val descText = when {
        kernelActive -> "CPU stays awake with screen off for uninterrupted NAS & Web transfers."
        isAppOnly && !t.wakeLockKernelWritable -> "App partial lock is active; kernel sysfs lock is unavailable on this ROM."
        isAppOnly -> "App partial lock is active, but kernel wake lock is off."
        else -> "Android Doze may pause background transfers when the screen turns off."
    }

    GlowHeroSurface(
        glowColor = if (isHeld) accent else Color.Transparent,
        borderColor = if (isHeld) accent.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.testTag("wakelock_card"),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = (if (isHeld) accent else MaterialTheme.colorScheme.surfaceVariant)
                        .copy(alpha = if (isHeld) 0.16f else 1f),
                    modifier = Modifier.size(42.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isHeld) Icons.Filled.Lock else Icons.Filled.LockOpen,
                            contentDescription = null,
                            tint = if (isHeld) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("CPU Wake Lock", style = MaterialTheme.typography.titleSmall)
                        StatusBadge(
                            label = badgeLabel,
                            active = isHeld,
                            accentColor = accent,
                        )
                    }
                    Text(
                        descText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (isHeld) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    StatusBadge("App Partial Lock", active = appActive)
                    StatusBadge(
                        if (!t.wakeLockKernelWritable && !kernelActive) "Kernel N/A" else "Kernel (a30s_smb)",
                        active = kernelActive,
                        accentColor = MaterialTheme.colorScheme.secondary,
                    )
                    if (t.wakeLockTermuxHeld) {
                        StatusBadge(
                            if (state.isStandaloneMode) "Runtime Lock" else "Termux Lock",
                            active = true,
                            accentColor = MaterialTheme.colorScheme.tertiary,
                        )
                    }
                }
            }

            Button(
                onClick = onToggle,
                enabled = !state.isTogglingWakeLock,
                colors = if (isHeld) {
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                } else {
                    ButtonDefaults.buttonColors()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("wakelock_toggle_button"),
            ) {
                if (state.isTogglingWakeLock) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("Updating Wake Lock…")
                } else {
                    Icon(
                        imageVector = if (isHeld) Icons.Filled.LockOpen else Icons.Filled.Bolt,
                        contentDescription = stringResource(R.string.cd_toggle_wakelock),
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(if (isHeld) "Release Wake Lock" else "Hold Wake Lock (App + Kernel)")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BootAutoStartCard(
    state: MainUiState,
    onToggle: () -> Unit,
) {
    val t = state.telemetry
    val enabled = state.autoStartOnBoot
    val accent = if (enabled) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outline

    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            1.dp,
            if (enabled) accent.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("autostart_card"),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = (if (enabled) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.surfaceVariant)
                        .copy(alpha = if (enabled) 0.16f else 1f),
                    modifier = Modifier.size(42.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.PowerSettingsNew,
                            contentDescription = null,
                            tint = if (enabled) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Boot Auto-Start & Keep-Alive", style = MaterialTheme.typography.titleSmall)
                        StatusBadge(
                            label = if (enabled) "ENABLED" else "OFF",
                            active = enabled,
                            accentColor = MaterialTheme.colorScheme.secondary,
                        )
                    }
                    Text(
                        if (enabled) {
                            "Automatically launches SMB, Web, Admin, and foreground keep-alive when your device boots."
                        } else {
                            "Server stays stopped on reboot until started manually from RootSMB."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                StatusBadge("App Boot Receiver", active = enabled)
                StatusBadge(
                    "Magisk/KSU service.d",
                    active = t.autostartMagisk,
                    accentColor = MaterialTheme.colorScheme.secondary,
                )
                StatusBadge(
                    "Keep-Alive Service",
                    active = state.keepAliveActive,
                    accentColor = MaterialTheme.colorScheme.tertiary,
                )
            }

            OutlinedButton(
                onClick = onToggle,
                enabled = !state.isSyncingAutostart,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("autostart_toggle_button"),
            ) {
                if (state.isSyncingAutostart) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("Updating Auto-Start…")
                } else {
                    Icon(Icons.Filled.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (enabled) "Disable Boot Auto-Start" else "Enable Boot Auto-Start")
                }
            }
        }
    }
}

@Composable
private fun ServiceTelemetryCard(
    state: MainUiState,
    onRefresh: () -> Unit,
    onServiceControl: (String, Boolean) -> Unit,
    onCopy: (String, String) -> Unit,
    onOpenUrl: (String) -> Unit,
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
    val controllableIds = remember { setOf("smb", "web", "admin") }
    val jobBusy = state.activeJob?.isRunning == true

    val onlineCount = services.count { it.id in controllableIds && it.running }
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.85f)),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
                    modifier = Modifier.size(38.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.Dns, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
                    }
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text("Services & Telemetry", style = MaterialTheme.typography.titleMedium)
                        StatusBadge(
                            label = "$onlineCount/3 UP",
                            active = onlineCount > 0,
                            accentColor = if (onlineCount == 3) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                        )
                    }
                    if (t.ipAddress.isNotEmpty()) {
                        Text(
                            "LAN $ip",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = JetBrainsMonoFontFamily,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                }
                if (state.isRefreshingTelemetry) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                }
                if (t.ipAddress.isNotEmpty()) {
                    IconButton(
                        onClick = {
                            val summary = buildString {
                                append("SMB: smb://$ip:$smbPort/${state.savedConfig.shareName}\n")
                                append("Web: http://$ip:${state.savedConfig.webPort}\n")
                                append("Admin: http://$ip:${state.savedConfig.adminPort}")
                            }
                            onCopy("All URLs", summary)
                        },
                        modifier = Modifier.testTag("copy_all_urls_button"),
                    ) {
                        Icon(
                            Icons.Filled.ContentCopy,
                            contentDescription = "Copy all server URLs",
                        )
                    }
                }
                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier.testTag("refresh_telemetry_button"),
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.cd_refresh_status))
                }
            }

            LinearProgressIndicator(
                progress = { onlineCount / 3f },
                color = if (onlineCount == 3) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(999.dp)),
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                services.forEach { svc ->
                    val controllable = svc.id in controllableIds
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (svc.running) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.46f)
                        },
                        border = BorderStroke(
                            1.dp,
                            if (svc.running) MaterialTheme.colorScheme.primary.copy(alpha = 0.34f)
                            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.58f),
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            PulseStatusDot(
                                color = when {
                                    svc.running -> MaterialTheme.colorScheme.primary
                                    svc.optional -> MaterialTheme.colorScheme.outline
                                    else -> MaterialTheme.colorScheme.error.copy(alpha = 0.75f)
                                },
                                active = svc.running,
                                size = 9.dp,
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    svc.name,
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    svc.detail,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (controllable) {
                                IconButton(
                                    onClick = { onServiceControl(svc.id, false) },
                                    enabled = !jobBusy,
                                    modifier = Modifier.testTag("svc_restart_${svc.id}"),
                                ) {
                                    Icon(
                                        imageVector = if (svc.running) Icons.Filled.Refresh else Icons.Filled.PlayArrow,
                                        contentDescription = stringResource(if (svc.running) R.string.cd_restart_service else R.string.cd_start_service),
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(19.dp),
                                    )
                                }
                                IconButton(
                                    onClick = { onServiceControl(svc.id, true) },
                                    enabled = !jobBusy && svc.running,
                                    modifier = Modifier.testTag("svc_stop_${svc.id}"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.StopCircle,
                                        contentDescription = stringResource(R.string.cd_stop_service),
                                        tint = if (svc.running) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline,
                                        modifier = Modifier.size(19.dp),
                                    )
                                }
                            } else {
                                Spacer(Modifier.height(48.dp))
                            }
                        }
                    }
                }
            }

            val storageUsedFraction = remember(t.internalFreeGb, t.internalTotalGb) {
                val free = t.internalFreeGb.toFloatOrNull()
                val total = t.internalTotalGb.toFloatOrNull()
                if (free != null && total != null && total > 0f) ((total - free) / total).coerceIn(0f, 1f) else null
            }
            val ramUsedFraction = remember(t.memFreeGb, t.memTotalGb) {
                val free = t.memFreeGb.toFloatOrNull()
                val total = t.memTotalGb.toFloatOrNull()
                if (free != null && total != null && total > 0f) ((total - free) / total).coerceIn(0f, 1f) else null
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BentoMetricCard(
                    icon = Icons.Filled.Storage,
                    title = "Storage",
                    value = if (t.internalFreeGb.isNotEmpty()) "${t.internalFreeGb} GB free" else "—",
                    subtitle = if (t.internalTotalGb.isNotEmpty()) "of ${t.internalTotalGb} GB" else if (t.sdCardPath.isNotEmpty()) "SD mounted" else "Internal",
                    progress = storageUsedFraction,
                    modifier = Modifier.weight(1f),
                )
                BentoMetricCard(
                    icon = Icons.Filled.Memory,
                    title = "Memory",
                    value = if (t.memFreeGb.isNotEmpty()) "${t.memFreeGb} GB free" else "—",
                    subtitle = if (t.memTotalGb.isNotEmpty()) "of ${t.memTotalGb} GB RAM" else "RAM usage",
                    progress = ramUsedFraction,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MetricMini(
                    icon = if (t.batteryCharging) Icons.Filled.BatteryChargingFull else Icons.Filled.BatteryStd,
                    label = t.batteryPercent?.let {
                        if (t.batteryTempC.isNotEmpty()) "$it% • ${t.batteryTempC}" else "$it%"
                    } ?: "Battery —",
                    modifier = Modifier.weight(1f),
                )
                MetricMini(
                    icon = Icons.Filled.Schedule,
                    label = t.uptimeFormatted.ifEmpty { "Up —" },
                    modifier = Modifier.weight(1f),
                )
                MetricMini(
                    icon = Icons.Filled.Group,
                    label = "${t.activeSmbClients ?: 0} client${if (t.activeSmbClients == 1) "" else "s"}",
                    modifier = Modifier.weight(1f),
                )
            }

            if (t.ipAddress.isNotEmpty()) {
                val webUrl = "http://$ip:${state.savedConfig.webPort}"
                val adminUrl = "http://$ip:${state.savedConfig.adminPort}"
                val smbUrl = if (smbPort == 445) "smb://$ip/${state.savedConfig.shareName}" else "smb://$ip:$smbPort/${state.savedConfig.shareName}"
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    EndpointRow("SMB", smbUrl, onCopy = onCopy, onOpen = null)
                    EndpointRow("Web", webUrl, onCopy = onCopy, onOpen = { onOpenUrl(webUrl) })
                    EndpointRow("Admin", adminUrl, onCopy = onCopy, onOpen = { onOpenUrl(adminUrl) })
                }
            } else {
                Text(
                    "Grant root and tap refresh to detect live Wi-Fi IP, running daemons, wake lock, battery, and storage.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun BentoMetricCard(
    icon: ImageVector,
    title: String,
    value: String,
    subtitle: String,
    progress: Float?,
    modifier: Modifier = Modifier,
) {
    val barColor = if ((progress ?: 0f) > 0.85f) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    val animatedProgress by animateFloatAsState(
        targetValue = (progress ?: 0f).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 480),
        label = "metric_bar",
    )
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.78f)),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(barColor.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(icon, contentDescription = null, modifier = Modifier.size(13.dp), tint = barColor)
                    }
                    Text(
                        text = title.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                if (progress != null) {
                    Text(
                        text = "${(progress * 100f).roundToInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = barColor,
                    )
                }
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (progress != null) {
                LinearProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    color = barColor,
                    trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                )
            }
        }
    }
}

@Composable
private fun MetricMini(icon: ImageVector, label: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f)),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.secondary)
            Spacer(Modifier.width(5.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun EndpointRow(
    label: String,
    value: String,
    onCopy: (String, String) -> Unit,
    onOpen: (() -> Unit)?,
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                value,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (onOpen != null) {
                IconButton(onClick = onOpen) {
                    Icon(
                        Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = "Open $label",
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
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
        "stop", "smb_stop", "web_stop", "admin_stop" -> Icons.Filled.StopCircle
        "smb_restart" -> Icons.Filled.Dns
        "web" -> Icons.Filled.Language
        "admin" -> Icons.Filled.AdminPanelSettings
        "status" -> Icons.Filled.MonitorHeart
        "doctor" -> Icons.Filled.HealthAndSafety
        "test" -> Icons.Filled.VerifiedUser
        "who" -> Icons.Filled.Group
        "users" -> Icons.Filled.ManageAccounts
        "conf" -> Icons.Filled.Tune
        "autostart_status", "autostart_on", "autostart_off" -> Icons.Filled.PowerSettingsNew
        "wakelock_status" -> Icons.Filled.Bolt
        "wakelock_on" -> Icons.Filled.Lock
        "wakelock_off" -> Icons.Filled.LockOpen
        "logs_smb", "logs_install" -> Icons.Filled.Description
        "logs_web", "logs_admin" -> Icons.AutoMirrored.Filled.Article
        "webupdate" -> Icons.Filled.SystemUpdateAlt
        "movies_setup" -> Icons.Filled.Build
        "movies_check", "movies_convert", "movies_status" -> Icons.Filled.Movie
        "movies_stop" -> Icons.Filled.StopCircle
        "version" -> Icons.Filled.Info
        else -> Icons.Filled.Terminal
    }
    val tint = when {
        action.destructive -> MaterialTheme.colorScheme.error
        action.id == "start" || action.id == "smb_restart" -> MaterialTheme.colorScheme.primary
        action.id == "admin" || action.id == "doctor" -> MaterialTheme.colorScheme.tertiary
        action.group == ActionGroup.MOVIES -> MaterialTheme.colorScheme.tertiary
        action.group == ActionGroup.LOGS -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.primary
    }

    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        shadowElevation = if (enabled) 3.dp else 0.dp,
        border = BorderStroke(1.dp, tint.copy(alpha = if (enabled) 0.42f else 0.14f)),
        modifier = modifier
            .heightIn(min = 66.dp)
            .alpha(if (enabled) 1f else 0.52f)
            .testTag("action_${action.id}"),
    ) {
        Row(
            modifier = Modifier
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            tint.copy(alpha = if (enabled) 0.08f else 0.02f),
                            Color.Transparent,
                        ),
                    ),
                )
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = tint.copy(alpha = 0.16f),
                border = BorderStroke(0.9.dp, tint.copy(alpha = 0.34f)),
                modifier = Modifier.size(40.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    action.label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    action.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = JetBrainsMonoFontFamily,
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
