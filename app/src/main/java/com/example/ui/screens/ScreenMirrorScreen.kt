package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.CastConnected
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.example.R
import com.example.data.model.CaptureItem
import com.example.data.model.LogStream
import com.example.data.model.MaxSize
import com.example.data.model.MirrorDiagnostics
import com.example.data.model.RootInfo
import com.example.data.model.ScreenConfig
import com.example.data.model.ScreenMirrorSubTab
import com.example.data.model.ScreenPreset
import com.example.data.model.StreamBitrate
import com.example.data.model.StreamCodec
import com.example.data.model.StreamFps
import com.example.data.model.VideoSource
import com.example.ui.MainUiState
import com.example.ui.components.GlowHeroSurface
import com.example.ui.components.PulseStatusDot
import com.example.ui.components.StatusBadge
import com.example.ui.components.formatBytes
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ScreenMirrorScreen(
    state: MainUiState,
    onSelectSubTab: (ScreenMirrorSubTab) -> Unit,
    onUpdateConfig: ((ScreenConfig) -> ScreenConfig) -> Unit,
    onApplyPreset: (ScreenPreset) -> Unit,
    onDeployScriptUpdate: () -> Unit,
    onSyncConfig: () -> Unit,
    onStartAdminServer: () -> Unit,
    onOpenWebAdmin: (String) -> Unit,
    onCaptureSnapshot: () -> Unit,
    onRecordClip: () -> Unit,
    onRefreshCaptures: () -> Unit,
    onDeleteCapture: (CaptureItem) -> Unit,
    onFetchAdminLogs: () -> Unit,
    onRunDiagnostics: () -> Unit = {},
    onToggleAdbTcp: () -> Unit = {},
    onGoToConsole: () -> Unit,
    onNotify: (String) -> Unit,
) {
    val context = LocalContext.current
    val telemetry = state.telemetry
    val adminRunning = telemetry.services.firstOrNull { it.id == "admin" }?.running == true
    val ip = telemetry.ipAddress
    val adminPort = state.savedConfig.adminPort
    val adminUrl = if (ip.isNotEmpty()) "http://$ip:$adminPort" else ""

    val model = telemetry.androidModel.ifBlank { Build.MODEL.orEmpty() }
    val rel = telemetry.androidRelease.ifBlank { Build.VERSION.RELEASE.orEmpty() }
    val sdk = telemetry.androidSdk.takeIf { it > 0 } ?: Build.VERSION.SDK_INT
    val cameraSupported = sdk >= 31

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (state.rootInfo.isGranted && state.rootInfo.isTermuxOutdated) {
            item(key = "mirror_script_update") {
                ScriptUpdateBannerCard(
                    installedRev = state.rootInfo.termuxScriptRev,
                    bundledRev = RootInfo.BUNDLED_SCRIPT_REV,
                    isDeploying = state.isDeploying,
                    onDeploy = onDeployScriptUpdate,
                )
            }
        }

        item(key = "mirror_hero") {
            MirrorHeroCard(
                adminRunning = adminRunning,
                adminUrl = adminUrl,
                model = model,
                release = rel,
                sdk = sdk,
                screenConfig = state.screenConfig,
                isSyncing = state.isSyncingScreenConfig,
                jobBusy = state.activeJob?.isRunning == true,
                onStartAdminServer = onStartAdminServer,
                onOpenWebAdmin = onOpenWebAdmin,
                onCopyUrl = { url ->
                    val cm = context.getSystemService(ClipboardManager::class.java)
                    cm?.setPrimaryClip(ClipData.newPlainText("RootSMB Viewer URL", url))
                    onNotify("Copied $url")
                },
            )
        }

        item(key = "mirror_subtabs") {
            MirrorSubTabBar(
                selected = state.screenSubTab,
                captureCount = state.captures.size,
                onSelect = onSelectSubTab,
            )
        }

        when (state.screenSubTab) {
            ScreenMirrorSubTab.CONFIGURATOR -> {
                item(key = "configurator_options") {
                    ConfiguratorOptionsCard(
                        config = state.screenConfig,
                        sdk = sdk,
                        cameraSupported = cameraSupported,
                        onApplyPreset = onApplyPreset,
                        onUpdateConfig = onUpdateConfig,
                    )
                }
                item(key = "configurator_toggles") {
                    ConfiguratorTogglesCard(
                        config = state.screenConfig,
                        isSyncing = state.isSyncingScreenConfig,
                        onUpdateConfig = onUpdateConfig,
                        onSyncConfig = onSyncConfig,
                        adminUrl = adminUrl,
                        onOpenWebAdmin = onOpenWebAdmin,
                    )
                }
                item(key = "mirror_diagnostics") {
                    MirrorDiagnosticsCard(
                        diagnostics = state.mirrorDiagnostics,
                        isRunning = state.isRunningMirrorDiagnostics,
                        rootGranted = state.rootInfo.isGranted,
                        onRunDiagnostics = onRunDiagnostics,
                    )
                }
                item(key = "desktop_scrcpy_tip") {
                    val cmd = "scrcpy --tcpip=${ip.ifBlank { "<phone-ip>" }}:5555"
                    DesktopScrcpyTipCard(
                        command = cmd,
                        adbTcpListening = state.mirrorDiagnostics?.adbTcpListening,
                        isToggling = state.isTogglingAdbTcp,
                        rootGranted = state.rootInfo.isGranted,
                        onToggleAdbTcp = onToggleAdbTcp,
                        onCopy = {
                            val cm = context.getSystemService(ClipboardManager::class.java)
                            cm?.setPrimaryClip(ClipData.newPlainText("scrcpy command", cmd))
                            onNotify("Copied $cmd")
                        },
                    )
                }
            }

            ScreenMirrorSubTab.LOGS -> {
                item(key = "mirror_logs") {
                    MirrorLogsCard(
                        state = state,
                        onFetchAdminLogs = onFetchAdminLogs,
                        onGoToConsole = onGoToConsole,
                    )
                }
            }

            ScreenMirrorSubTab.RECORDINGS -> {
                item(key = "captures_toolbar") {
                    CapturesToolbarCard(
                        isBusy = state.isCapturingMedia,
                        isRefreshing = state.isRefreshingCaptures,
                        rootGranted = state.rootInfo.isGranted,
                        onCaptureSnapshot = onCaptureSnapshot,
                        onRecordClip = onRecordClip,
                        onRefreshCaptures = onRefreshCaptures,
                    )
                }
                if (state.captures.isEmpty()) {
                    item(key = "captures_empty") {
                        Card(
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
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
                                    Icons.Filled.Movie,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(34.dp),
                                )
                                Text("No Recordings or Snapshots Yet", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Take a snapshot or record a 15-second clip above. Files are saved to Pictures/RootSMB and Movies/RootSMB.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                } else {
                    items(state.captures, key = { it.path }) { item ->
                        CaptureItemRow(
                            item = item,
                            onOpen = {
                                runCatching {
                                    val file = File(item.path)
                                    val uri: Uri = FileProvider.getUriForFile(
                                        context,
                                        "${context.packageName}.fileprovider",
                                        file,
                                    )
                                    val mime = if (item.isVideo) "video/mp4" else "image/png"
                                    val intent = Intent(Intent.ACTION_VIEW).apply {
                                        setDataAndType(uri, mime)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(intent)
                                }.onFailure {
                                    onNotify("Saved at ${item.path} (open via Files or Web Admin)")
                                }
                            },
                            onDelete = { onDeleteCapture(item) },
                        )
                    }
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun MirrorHeroCard(
    adminRunning: Boolean,
    adminUrl: String,
    model: String,
    release: String,
    sdk: Int,
    screenConfig: ScreenConfig,
    isSyncing: Boolean,
    jobBusy: Boolean,
    onStartAdminServer: () -> Unit,
    onOpenWebAdmin: (String) -> Unit,
    onCopyUrl: (String) -> Unit,
) {
    val accent = if (adminRunning) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary

    GlowHeroSurface(
        glowColor = accent,
        borderColor = accent.copy(alpha = if (adminRunning) 0.48f else 0.28f),
        modifier = Modifier.testTag("screen_hero_card"),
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
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = accent.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.34f)),
                    modifier = Modifier.size(52.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (adminRunning) Icons.Filled.CastConnected else Icons.Filled.Cast,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Wireless Screen Mirror",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        PulseStatusDot(color = accent, active = adminRunning, size = 8.dp)
                    }
                    Text(
                        text = "$model • Android ${release.ifEmpty { "?" }} (API $sdk)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                StatusBadge(
                    label = if (isSyncing) "Syncing…" else if (adminRunning) "ONLINE" else "IDLE",
                    active = adminRunning,
                    accentColor = accent,
                )
            }

            // Active Pipeline Spec Strip
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Filled.Speed, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                    Text(
                        text = "${screenConfig.maxSize.label} • ${screenConfig.fps.label} • ${screenConfig.bitrate.label} • ${screenConfig.codec.label}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    StatusBadge(
                        label = screenConfig.source.label,
                        active = true,
                        accentColor = MaterialTheme.colorScheme.secondary,
                    )
                }
            }

            if (adminUrl.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.28f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "$adminUrl  •  Screen tab",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = JetBrainsMonoFontFamily,
                        color = MaterialTheme.colorScheme.secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (adminRunning && adminUrl.isNotEmpty()) {
                    Button(
                        onClick = { onOpenWebAdmin(adminUrl) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("screen_open_viewer_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Open Wireless Display")
                    }
                    OutlinedButton(
                        onClick = { onCopyUrl(adminUrl) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("screen_copy_url_button"),
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = "Copy viewer URL", modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = onStartAdminServer,
                        enabled = !jobBusy,
                        modifier = Modifier.testTag("screen_restart_admin_button"),
                    ) {
                        Icon(
                            Icons.Filled.Refresh,
                            contentDescription = "Restart wireless admin server",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                } else {
                    Button(
                        onClick = onStartAdminServer,
                        enabled = !jobBusy,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("screen_start_admin_button"),
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (adminRunning) "Restart Admin" else "Start Wireless Admin")
                    }
                }
            }
        }
    }
}

@Composable
private fun ScriptUpdateBannerCard(
    installedRev: Int,
    bundledRev: Int,
    isDeploying: Boolean,
    onDeploy: () -> Unit,
) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.78f)),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("screen_script_update_banner"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.16f),
                    modifier = Modifier.size(36.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Filled.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Streaming Backend Update Ready",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                    Text(
                        text = "Runtime rev $installedRev  →  ${RootInfo.BUNDLED_SCRIPT_VERSION} (rev $bundledRev)",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = JetBrainsMonoFontFamily,
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                }
            }
            Text(
                text = "Upgrades server script to ${RootInfo.BUNDLED_SCRIPT_VERSION} while keeping your saved SMB settings. Supports Standalone Alpine zero-Termux mode, 'smb doctor', and smooth VBR H.264 mirroring.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
            )
            Button(
                onClick = onDeploy,
                enabled = !isDeploying,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("screen_update_script_button"),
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
                    Text("Update to ${RootInfo.BUNDLED_SCRIPT_VERSION} (rev $bundledRev)")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MirrorDiagnosticsCard(
    diagnostics: MirrorDiagnostics?,
    isRunning: Boolean,
    rootGranted: Boolean,
    onRunDiagnostics: () -> Unit,
) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("scr_diagnostics_card"),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                    modifier = Modifier.size(34.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Filled.MonitorHeart,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Mirror Pipeline Diagnostics",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Probe hardware H.264 encoders, display bridges & :5555 ADB",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (diagnostics != null) {
                if (diagnostics.errorMessage.isNotBlank()) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = diagnostics.errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(10.dp),
                        )
                    }
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StatusBadge(
                        label = if (diagnostics.agentReachable) {
                            "Agent OK${diagnostics.abi.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""}"
                        } else {
                            "Agent Failed"
                        },
                        active = diagnostics.agentReachable,
                    )
                    StatusBadge(
                        label = if (diagnostics.dmApiAvailable) "DisplayManager" else "No DM",
                        active = diagnostics.dmApiAvailable,
                    )
                    StatusBadge(
                        label = if (diagnostics.scApiAvailable) "SurfaceControl" else "No SC",
                        active = diagnostics.scApiAvailable,
                        accentColor = MaterialTheme.colorScheme.secondary,
                    )
                    StatusBadge(
                        label = if (diagnostics.adbTcpListening) "ADB :5555 UP" else "ADB :5555 OFF",
                        active = diagnostics.adbTcpListening,
                        accentColor = MaterialTheme.colorScheme.tertiary,
                    )
                    StatusBadge(
                        label = if (diagnostics.ffmpegInstalled) "ffmpeg OK" else "No ffmpeg",
                        active = diagnostics.ffmpegInstalled,
                    )
                }

                if (diagnostics.encoders.isNotEmpty()) {
                    val summary = remember(diagnostics.encoders) {
                        val hw = diagnostics.encoders.filter { it.hardware }
                        val sw = diagnostics.encoders.filter { !it.hardware }
                        buildString {
                            if (hw.isNotEmpty()) {
                                append("HW AVC: ")
                                append(hw.joinToString(", ") { it.name })
                            } else {
                                append("No HW AVC encoder reported")
                            }
                            if (sw.isNotEmpty()) {
                                append(" • SW: ")
                                append(sw.joinToString(", ") { it.name })
                            }
                        }
                    }
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = JetBrainsMonoFontFamily,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Button(
                onClick = onRunDiagnostics,
                enabled = !isRunning && rootGranted,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("scr_run_diagnostics_button"),
            ) {
                if (isRunning) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("Probing Encoders & Bridges…")
                } else {
                    Icon(
                        Icons.Filled.Refresh,
                        contentDescription = stringResource(R.string.cd_run_mirror_diagnostics),
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        when {
                            !rootGranted -> "Grant Root to Run Diagnostics"
                            diagnostics != null -> "Re-run Pipeline Diagnostics"
                            else -> "Run Pipeline Diagnostics"
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun DesktopScrcpyTipCard(
    command: String,
    adbTcpListening: Boolean? = null,
    isToggling: Boolean = false,
    rootGranted: Boolean = false,
    onToggleAdbTcp: () -> Unit = {},
    onCopy: () -> Unit,
) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Desktop scrcpy (:5555)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (adbTcpListening != null) {
                            StatusBadge(
                                label = if (adbTcpListening) "Listening" else "Closed",
                                active = adbTcpListening,
                            )
                        }
                    }
                    Text(
                        text = command,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = JetBrainsMonoFontFamily,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(
                    onClick = onCopy,
                    modifier = Modifier.testTag("scr_copy_tcpip_button"),
                ) {
                    Icon(
                        Icons.Filled.ContentCopy,
                        contentDescription = stringResource(R.string.cd_copy_scrcpy_cmd),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            OutlinedButton(
                onClick = onToggleAdbTcp,
                enabled = rootGranted && !isToggling,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 8.dp)
                    .heightIn(min = 48.dp)
                    .testTag("scr_toggle_adb_tcp_button"),
            ) {
                if (isToggling) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("Updating ADB :5555…")
                } else {
                    Text(
                        when {
                            !rootGranted -> "Grant Root to Toggle ADB :5555"
                            adbTcpListening == true -> "Disable ADB :5555 (USB only)"
                            else -> "Enable ADB :5555 (Wireless)"
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun MirrorSubTabBar(
    selected: ScreenMirrorSubTab,
    captureCount: Int,
    onSelect: (ScreenMirrorSubTab) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            ScreenMirrorSubTab.entries.forEach { tab ->
                val isSelected = selected == tab
                val label = if (tab == ScreenMirrorSubTab.RECORDINGS && captureCount > 0) {
                    "${tab.label} ($captureCount)"
                } else {
                    tab.label
                }
                Surface(
                    onClick = { onSelect(tab) },
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.surface else androidx.compose.ui.graphics.Color.Transparent,
                    border = if (isSelected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)) else null,
                    tonalElevation = if (isSelected) 2.dp else 0.dp,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("screen_subtab_${tab.name.lowercase()}"),
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConfiguratorOptionsCard(
    config: ScreenConfig,
    sdk: Int,
    cameraSupported: Boolean,
    onApplyPreset: (ScreenPreset) -> Unit,
    onUpdateConfig: ((ScreenConfig) -> ScreenConfig) -> Unit,
) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // scrcpy 2x2 Visual Preset Grid
            OptionSectionHeader("Quick Profiles", "One-tap wireless scrcpy presets tuned for Wi-Fi smoothness")
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ScreenPreset.entries.chunked(2).forEach { rowPresets ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        rowPresets.forEach { preset ->
                            val selected = preset.matches(config)
                            Surface(
                                onClick = { onApplyPreset(preset) },
                                shape = MaterialTheme.shapes.small,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.52f)
                                },
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 64.dp)
                                    .testTag("scr_preset_${preset.id}"),
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = preset.label,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        if (selected) {
                                            Icon(
                                                Icons.Filled.Check,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    }
                                    Text(
                                        text = preset.subtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontSize = 10.sp,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Video Source
            OptionSectionHeader("Video Source", "Choose screen surface, camera, or isolated virtual display")
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                VideoSource.entries.forEach { src ->
                    val enabled = src != VideoSource.CAMERA || cameraSupported
                    SegmentedOptionPill(
                        label = src.label,
                        selected = config.source == src,
                        enabled = enabled,
                        onClick = { onUpdateConfig { it.copy(source = src) } },
                        testTag = "scr_opt_source_${src.apiValue}",
                    )
                }
            }
            if (!cameraSupported) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            Icons.Filled.Warning,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Camera requires Android 12+ (API 31). Device is API $sdk.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                    }
                }
            }

            // Max Size
            OptionSectionHeader("Max Size", "Upper bound on short side for crisp low-latency scaling")
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MaxSize.entries.forEach { sz ->
                    SegmentedOptionPill(
                        label = sz.label,
                        selected = config.maxSize == sz,
                        onClick = { onUpdateConfig { it.copy(maxSize = sz) } },
                        testTag = "scr_opt_size_${sz.apiValue}",
                    )
                }
            }

            // Frame Rate
            OptionSectionHeader("Frame Rate", "Target encoder and capture cadence")
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StreamFps.entries.forEach { fps ->
                    SegmentedOptionPill(
                        label = fps.label,
                        selected = config.fps == fps,
                        onClick = { onUpdateConfig { it.copy(fps = fps) } },
                        testTag = "scr_opt_fps_${fps.fps}",
                    )
                }
            }

            // Bitrate
            OptionSectionHeader("Bitrate", "Higher bitrate sharpens text on fast Wi-Fi")
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StreamBitrate.entries.forEach { br ->
                    SegmentedOptionPill(
                        label = br.label,
                        selected = config.bitrate == br,
                        onClick = { onUpdateConfig { it.copy(bitrate = br) } },
                        testTag = "scr_opt_bitrate_${br.bps}",
                    )
                }
            }

            // Codec / Transport
            OptionSectionHeader("Codec / Transport", "Auto uses Hardware H.264 (WebCodecs / MSE fMP4) over full-duplex WebSocket with GPU JPEG fallback")
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StreamCodec.entries.forEach { cdc ->
                    SegmentedOptionPill(
                        label = cdc.label,
                        selected = config.codec == cdc,
                        onClick = { onUpdateConfig { it.copy(codec = cdc) } },
                        testTag = "scr_opt_codec_${cdc.apiValue}",
                    )
                }
            }
        }
    }
}

@Composable
private fun OptionSectionHeader(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SegmentedOptionPill(
    label: String,
    selected: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
    testTag: String,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = MaterialTheme.shapes.small,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier
            .heightIn(min = 48.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .testTag(testTag),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurface,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            )
        }
    }
}

@Composable
private fun ConfiguratorTogglesCard(
    config: ScreenConfig,
    isSyncing: Boolean,
    adminUrl: String,
    onUpdateConfig: ((ScreenConfig) -> ScreenConfig) -> Unit,
    onSyncConfig: () -> Unit,
    onOpenWebAdmin: (String) -> Unit,
) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Device Behavior", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)

            ToggleConfigRow(
                title = "Screen Off Mirror",
                subtitle = "Keep physical OLED/LCD off during Screen mirroring to save battery",
                checked = config.screenOff,
                onCheckedChange = { onUpdateConfig { cfg -> cfg.copy(screenOff = it) } },
                testTag = "scr_toggle_screen_off",
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            ToggleConfigRow(
                title = "Show Touches",
                subtitle = "Highlight taps & drags visually on the target phone",
                checked = config.showTouches,
                onCheckedChange = { onUpdateConfig { cfg -> cfg.copy(showTouches = it) } },
                testTag = "scr_toggle_show_touches",
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            ToggleConfigRow(
                title = "Stay Awake",
                subtitle = "Keep device awake while charging during wireless mirroring",
                checked = config.stayAwake,
                onCheckedChange = { onUpdateConfig { cfg -> cfg.copy(stayAwake = it) } },
                testTag = "scr_toggle_stay_awake",
            )

            Spacer(Modifier.height(4.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onSyncConfig,
                    enabled = !isSyncing,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("scr_sync_config_button"),
                ) {
                    if (isSyncing) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Syncing…")
                    } else {
                        Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Sync Config")
                    }
                }
                if (adminUrl.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { onOpenWebAdmin(adminUrl) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("scr_open_browser_button"),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Viewer")
                    }
                }
            }
        }
    }
}

@Composable
private fun ToggleConfigRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
        )
    }
}

@Composable
private fun MirrorLogsCard(
    state: MainUiState,
    onFetchAdminLogs: () -> Unit,
    onGoToConsole: () -> Unit,
) {
    val filtered = remember(state.consoleLogs) {
        state.consoleLogs.filter {
            it.stream == LogStream.STDERR ||
                it.text.contains("screen", ignoreCase = true) ||
                it.text.contains("admin", ignoreCase = true) ||
                it.text.contains("mirror", ignoreCase = true) ||
                it.text.contains("snapshot", ignoreCase = true) ||
                it.text.contains("record", ignoreCase = true)
        }.takeLast(40)
    }

    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Mirror & Admin Logs", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = onFetchAdminLogs, modifier = Modifier.heightIn(min = 48.dp)) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Admin Log")
                    }
                    TextButton(onClick = onGoToConsole, modifier = Modifier.heightIn(min = 48.dp)) {
                        Icon(Icons.Filled.Terminal, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Console")
                    }
                }
            }
            if (filtered.isEmpty()) {
                Text(
                    "No mirroring events logged in this session yet. Tap Admin Log to inspect the server log.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                filtered.reversed().forEach { entry ->
                    Text(
                        text = entry.text,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = JetBrainsMonoFontFamily,
                        color = if (entry.stream == LogStream.STDERR) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurface,
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                }
            }
        }
    }
}

@Composable
private fun CapturesToolbarCard(
    isBusy: Boolean,
    isRefreshing: Boolean,
    rootGranted: Boolean,
    onCaptureSnapshot: () -> Unit,
    onRecordClip: () -> Unit,
    onRefreshCaptures: () -> Unit,
) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Device Captures", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                IconButton(
                    onClick = onRefreshCaptures,
                    enabled = !isBusy && !isRefreshing,
                    modifier = Modifier.testTag("scr_refresh_captures_button"),
                ) {
                    if (isRefreshing) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.cd_refresh_status))
                    }
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onCaptureSnapshot,
                    enabled = rootGranted && !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("scr_capture_snapshot_button"),
                ) {
                    Icon(Icons.Filled.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isBusy) "Working…" else "Snapshot")
                }
                OutlinedButton(
                    onClick = onRecordClip,
                    enabled = rootGranted && !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("scr_record_clip_button"),
                ) {
                    Icon(Icons.Filled.Videocam, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Record 15s")
                }
            }
        }
    }
}

@Composable
private fun CaptureItemRow(
    item: CaptureItem,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
) {
    val stamp = remember(item.modifiedSec) {
        SimpleDateFormat("MMM dd, HH:mm", Locale.US).format(Date(item.modifiedSec * 1000L))
    }
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = (if (item.isVideo) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary)
                    .copy(alpha = 0.16f),
                modifier = Modifier.size(40.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (item.isVideo) Icons.Filled.Videocam else Icons.Filled.Image,
                        contentDescription = null,
                        tint = if (item.isVideo) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    item.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${formatBytes(item.sizeBytes)} • $stamp",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(
                onClick = onOpen,
                modifier = Modifier.testTag("capture_open_${item.name}"),
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = stringResource(R.string.cd_open_capture),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("capture_delete_${item.name}"),
            ) {
                Icon(
                    Icons.Filled.DeleteOutline,
                    contentDescription = stringResource(R.string.cd_delete_capture),
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}
