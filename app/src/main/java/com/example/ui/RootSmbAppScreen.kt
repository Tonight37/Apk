package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.CastConnected
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.Cast
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.PeopleOutline
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.model.AppTab
import com.example.data.model.RootInfo
import com.example.ui.components.AppearanceSheet
import com.example.ui.components.ConfirmationDialog
import com.example.ui.components.CrashReportDialog
import com.example.ui.components.DeployErrorDialog
import com.example.ui.components.DiffSheet
import com.example.ui.components.JobHistorySheet
import com.example.ui.components.PulseStatusDot
import com.example.ui.components.RootStatusPill
import com.example.ui.components.SnapshotsSheet
import com.example.ui.components.TermuxPrefixDialog
import com.example.ui.components.ambientDeckBackdrop
import com.example.ui.screens.ConfigScreen
import com.example.ui.screens.ConsoleScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.EditorScreen
import com.example.ui.screens.ScreenMirrorScreen
import com.example.ui.screens.UsersScreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RootSmbAppScreen(
    state: MainUiState,
    viewModel: MainViewModel,
) {
    val snackbarHostState = remember { SnackbarHostState() }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) viewModel.importScriptFromUri(uri)
    }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/x-shellscript")) { uri ->
        if (uri != null) viewModel.exportScriptToUri(uri)
    }

    LaunchedEffect(state.snackbarMessage) {
        val msg = state.snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, state.activeTab) {
        val isControl = state.activeTab == AppTab.CONTROL
        if (isControl && lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            viewModel.setControlScreenVisible(true)
        } else {
            viewModel.setControlScreenVisible(false)
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> viewModel.setControlScreenVisible(isControl)
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> viewModel.setControlScreenVisible(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.setControlScreenVisible(false)
        }
    }

    BackHandler(enabled = state.activeTab != AppTab.CONTROL) {
        viewModel.selectTab(AppTab.CONTROL)
    }

    val jobRunning = state.activeJob?.isRunning == true
    val smbUp = state.telemetry.services.firstOrNull { it.id == "smb" }?.running == true
    val webUp = state.telemetry.services.firstOrNull { it.id == "web" }?.running == true
    val adminUp = state.telemetry.services.firstOrNull { it.id == "admin" }?.running == true
    val activeServiceCount = listOf(smbUp, webUp, adminUp).count { it }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .ambientDeckBackdrop(darkTheme = state.darkTheme),
    ) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = {
                SnackbarHost(snackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        shape = MaterialTheme.shapes.medium,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        actionColor = MaterialTheme.colorScheme.primary,
                    )
                }
            },
            topBar = {
                Column {
                    CenterAlignedTopAppBar(
                        title = {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(22.dp)
                                            .clip(RoundedCornerShape(7.dp))
                                            .background(
                                                Brush.linearGradient(
                                                    colors = listOf(
                                                        MaterialTheme.colorScheme.primary,
                                                        MaterialTheme.colorScheme.secondary,
                                                    ),
                                                ),
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = "R",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onPrimary,
                                        )
                                    }
                                    Text(
                                        text = stringResource(R.string.app_name),
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.48f)),
                                    ) {
                                        Text(
                                            text = RootInfo.BUNDLED_SCRIPT_VERSION,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            letterSpacing = 0.4.sp,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 7.5.dp, vertical = 2.dp),
                                        )
                                    }
                                }
                                if (state.rootInfo.isGranted) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        PulseStatusDot(
                                            color = if (jobRunning) MaterialTheme.colorScheme.secondary
                                            else if (activeServiceCount > 0) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.outline,
                                            active = jobRunning || activeServiceCount > 0,
                                            size = 6.dp,
                                        )
                                        Text(
                                            text = when {
                                                jobRunning -> "Running command…"
                                                state.telemetry.ipAddress.isNotEmpty() ->
                                                    "${state.telemetry.ipAddress} • $activeServiceCount/3 online"
                                                else -> "$activeServiceCount/3 services online"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            fontSize = 10.sp,
                                            color = if (jobRunning) MaterialTheme.colorScheme.secondary
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        },
                        navigationIcon = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Spacer(Modifier.width(12.dp))
                                RootStatusPill(
                                    status = state.rootInfo.status,
                                    onClick = { viewModel.requestRootAndRefresh() },
                                    modifier = Modifier.testTag("topbar_root_pill"),
                                )
                            }
                        },
                        actions = {
                            IconButton(
                                onClick = { viewModel.openAppearanceSheet(true) },
                                modifier = Modifier.testTag("customize_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Palette,
                                    contentDescription = "Customize appearance",
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                            IconButton(
                                onClick = { viewModel.toggleTheme() },
                                modifier = Modifier.testTag("theme_toggle_button"),
                            ) {
                                Icon(
                                    imageVector = if (state.darkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                                    contentDescription = stringResource(R.string.cd_toggle_theme),
                                )
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                        ),
                    )
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
                    )
                }
            },
            bottomBar = {
                if (!useRail) {
                    Surface(
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                        shadowElevation = 10.dp,
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(1.5.dp)
                                    .background(
                                        Brush.horizontalGradient(
                                            colors = listOf(
                                                Color.Transparent,
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f),
                                                Color.Transparent,
                                            ),
                                        ),
                                    ),
                            )
                            NavigationBar(
                                windowInsets = WindowInsets.navigationBars,
                                containerColor = Color.Transparent,
                                tonalElevation = 0.dp,
                            ) {
                            AppTab.entries.forEach { tab ->
                                val selected = state.activeTab == tab
                                val showDot = (tab == AppTab.CONSOLE && jobRunning) ||
                                    (tab == AppTab.SCREEN && state.rootInfo.isGranted && state.rootInfo.isTermuxOutdated)
                                val showEditDot = (tab == AppTab.CONFIG && state.hasUnsavedConfigChanges) ||
                                    (tab == AppTab.EDITOR && state.hasUnsavedEditorChanges)
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { viewModel.selectTab(tab) },
                                    icon = {
                                        if (showDot || showEditDot) {
                                            BadgedBox(
                                                badge = {
                                                    Badge(
                                                        containerColor = when {
                                                            tab == AppTab.CONSOLE && jobRunning -> MaterialTheme.colorScheme.secondary
                                                            tab == AppTab.SCREEN -> MaterialTheme.colorScheme.tertiary
                                                            else -> MaterialTheme.colorScheme.primary
                                                        },
                                                        modifier = Modifier.size(7.dp),
                                                    )
                                                }
                                            ) {
                                                Icon(
                                                    imageVector = tabIcon(tab, selected),
                                                    contentDescription = tab.label,
                                                )
                                            }
                                        } else {
                                            Icon(
                                                imageVector = tabIcon(tab, selected),
                                                contentDescription = tab.label,
                                            )
                                        }
                                    },
                                    label = {
                                        Text(
                                            text = tab.label,
                                            fontSize = 10.sp,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                    modifier = Modifier.testTag("nav_${tab.name.lowercase()}"),
                                )
                            }
                        }
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f),
                        header = {
                            Box(
                                modifier = Modifier
                                    .padding(top = 12.dp, bottom = 6.dp)
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        Brush.linearGradient(
                                            colors = listOf(
                                                MaterialTheme.colorScheme.primary,
                                                MaterialTheme.colorScheme.secondary,
                                            ),
                                        ),
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "R",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                            }
                        },
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        Spacer(Modifier.weight(1f))
                        AppTab.entries.forEach { tab ->
                            val selected = state.activeTab == tab
                            val showDot = (tab == AppTab.CONSOLE && jobRunning) ||
                                (tab == AppTab.SCREEN && state.rootInfo.isGranted && state.rootInfo.isTermuxOutdated)
                            val showEditDot = (tab == AppTab.CONFIG && state.hasUnsavedConfigChanges) ||
                                (tab == AppTab.EDITOR && state.hasUnsavedEditorChanges)
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    if (showDot || showEditDot) {
                                        BadgedBox(
                                            badge = {
                                                Badge(
                                                    containerColor = when {
                                                        tab == AppTab.CONSOLE && jobRunning -> MaterialTheme.colorScheme.secondary
                                                        tab == AppTab.SCREEN -> MaterialTheme.colorScheme.tertiary
                                                        else -> MaterialTheme.colorScheme.primary
                                                    },
                                                    modifier = Modifier.size(7.dp),
                                                )
                                            }
                                        ) {
                                            Icon(tabIcon(tab, selected), contentDescription = tab.label)
                                        }
                                    } else {
                                        Icon(tabIcon(tab, selected), contentDescription = tab.label)
                                    }
                                },
                                label = {
                                    Text(
                                        text = tab.label,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    )
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                                ),
                                modifier = Modifier.testTag("rail_${tab.name.lowercase()}"),
                            )
                        }
                        Spacer(Modifier.weight(1f))
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    val ctx = LocalContext.current
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .widthIn(max = 860.dp),
                    ) {
                        AnimatedContent(
                            targetState = state.activeTab,
                            transitionSpec = {
                                if (state.appearance.reducedMotion) {
                                    fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                                } else {
                                    (fadeIn(tween(180)) + slideInVertically(tween(180)) { it / 28 }) togetherWith
                                        fadeOut(tween(100))
                                }
                            },
                            label = "tab_transition",
                        ) { tab ->
                            when (tab) {
                                AppTab.CONTROL -> DashboardScreen(
                                    state = state,
                                    onRequestRoot = { viewModel.requestRootAndRefresh() },
                                    onRefreshTelemetry = { viewModel.refreshTelemetry() },
                                    onToggleWakeLock = { viewModel.toggleWakeLock() },
                                    onToggleAutoStartOnBoot = { viewModel.toggleAutoStartOnBoot() },
                                    onSetupStandalone = { startAfter -> viewModel.setupStandaloneRuntime(startAfter) },
                                    onServiceControl = { serviceId, stop -> viewModel.controlService(serviceId, stop) },
                                    onRunAction = { viewModel.runServerAction(it) },
                                    onCancelProcess = { viewModel.cancelActiveJob() },
                                    onSelectTarget = { viewModel.setExecutionTarget(it) },
                                    onToggleAutoOpenConsole = { viewModel.toggleAutoOpenConsole() },
                                    onImportScript = { importLauncher.launch(arrayOf("*/*")) },
                                    onPullFromTermux = { viewModel.pullScriptFromTermux() },
                                    onDeployToTermux = { viewModel.deployScriptToTermux() },
                                    onDeployBundledUpdate = { viewModel.deployBundledScriptToTermux() },
                                    onOpenPrefixDialog = { viewModel.openPrefixDialog(true) },
                                    onCopyMessage = { viewModel.showMessage(it) },
                                    onGoToConsole = { viewModel.selectTab(AppTab.CONSOLE) },
                                    onGoToScreenMirror = { viewModel.selectTab(AppTab.SCREEN) },
                                    onGoToUsers = { viewModel.selectTab(AppTab.USERS) },
                                )
                                AppTab.SCREEN -> ScreenMirrorScreen(
                                    state = state,
                                    onSelectSubTab = { viewModel.selectScreenSubTab(it) },
                                    onUpdateConfig = { viewModel.updateScreenConfig(it) },
                                    onApplyPreset = { viewModel.applyScreenPreset(it) },
                                    onDeployScriptUpdate = { viewModel.deployBundledScriptToTermux() },
                                    onSyncConfig = { viewModel.syncScreenConfig(showToastOnSuccess = true) },
                                    onStartAdminServer = { viewModel.controlService("admin", stop = false) },
                                    onOpenWebAdmin = { url ->
                                        val ok = runCatching {
                                            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                        }.isSuccess
                                        if (!ok) viewModel.showMessage("No browser found to open $url")
                                    },
                                    onCaptureSnapshot = { viewModel.captureSnapshot() },
                                    onRecordClip = { viewModel.recordClip(15) },
                                    onRefreshCaptures = { viewModel.refreshCaptures(userInitiated = true) },
                                    onDeleteCapture = { viewModel.deleteCapture(it) },
                                    onFetchAdminLogs = {
                                        val logAction = state.actions.firstOrNull { it.id == "logs_admin" }
                                        if (logAction != null) viewModel.runServerAction(logAction, switchToConsole = false)
                                    },
                                    onRunDiagnostics = { viewModel.runMirrorDiagnostics() },
                                    onToggleAdbTcp = { viewModel.toggleAdbTcp() },
                                    onGoToConsole = { viewModel.selectTab(AppTab.CONSOLE) },
                                    onNotify = { viewModel.showMessage(it) },
                                )
                                AppTab.USERS -> UsersScreen(
                                    state = state,
                                    onRequestRoot = { viewModel.requestRootAndRefresh() },
                                    onRefresh = { viewModel.refreshExtraUsers(silent = false) },
                                    onSyncWeb = { viewModel.syncExtraUsersWeb() },
                                    onSaveUser = { req, onResult -> viewModel.saveExtraUser(req, onResult) },
                                    onToggleUser = { name, disabled -> viewModel.toggleExtraUser(name, disabled) },
                                    onDeleteUser = { name -> viewModel.requestDeleteExtraUser(name) },
                                    onBrowseFolders = { path -> viewModel.browseFolders(path) },
                                    onNotify = { viewModel.showMessage(it) },
                                )
                                AppTab.CONFIG -> ConfigScreen(
                                    state = state,
                                    onUpdateDraft = { viewModel.updateConfigDraft(it) },
                                    onRevert = { viewModel.revertConfigDraft() },
                                    onPreviewDiff = { viewModel.previewConfigDiff() },
                                    onSave = { viewModel.applyConfigToScript(deployAfter = false) },
                                    onSaveAndDeploy = { viewModel.applyConfigToScript(deployAfter = true) },
                                )
                                AppTab.EDITOR -> EditorScreen(
                                    state = state,
                                    onTextChange = { viewModel.updateEditorText(it) },
                                    onSave = { viewModel.saveEditorScript() },
                                    onRevert = { viewModel.revertEditorChanges() },
                                    onCheckSyntax = { viewModel.runSyntaxCheck() },
                                    onDeploy = { viewModel.deployScriptToTermux() },
                                    onImport = { importLauncher.launch(arrayOf("*/*")) },
                                    onExport = { exportLauncher.launch("smb_v62.sh") },
                                    onPullTermux = { viewModel.pullScriptFromTermux() },
                                    onOpenSnapshots = { viewModel.openSnapshotsSheet(true) },
                                    onShowDiff = { viewModel.previewEditorDiffAgainstOriginal() },
                                    onResetOriginal = { viewModel.resetToBundledOriginal() },
                                )
                                AppTab.CONSOLE -> ConsoleScreen(
                                    state = state,
                                    onSelectFilter = { viewModel.setConsoleFilter(it) },
                                    onToggleAutoScroll = { viewModel.toggleAutoScroll() },
                                    onToggleRawRoot = { viewModel.toggleRawRootMode() },
                                    onSubmitCommand = { viewModel.executeCustomConsoleInput(it) },
                                    onCancelProcess = { viewModel.cancelActiveJob() },
                                    onClearConsole = { viewModel.clearConsole() },
                                    onOpenHistory = { viewModel.openHistorySheet(true) },
                                    onCopyLogs = { viewModel.getConsoleTextForCopy() },
                                    onNotify = { viewModel.showMessage(it) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (state.showAppearanceSheet) {
        AppearanceSheet(
            appearance = state.appearance,
            onUpdate = { transform -> viewModel.updateAppearance(transform) },
            onReset = { viewModel.resetAppearance() },
            onDismiss = { viewModel.openAppearanceSheet(false) },
        )
    }

    if (state.showSnapshotsSheet) {
        SnapshotsSheet(
            snapshots = state.snapshots,
            onCreateSnapshot = { viewModel.createSnapshot(it) },
            onRestore = { viewModel.restoreSnapshot(it) },
            onDelete = { viewModel.deleteSnapshot(it) },
            onDismiss = { viewModel.openSnapshotsSheet(false) },
        )
    }

    if (state.showDiffSheet) {
        DiffSheet(
            title = state.diffTitle,
            diffLines = state.diffLines,
            onDismiss = { viewModel.openDiffSheet(false) },
        )
    }

    if (state.showHistorySheet) {
        JobHistorySheet(
            history = state.jobHistory,
            onClear = { viewModel.clearHistory() },
            onDismiss = { viewModel.openHistorySheet(false) },
        )
    }

    if (state.showPrefixDialog) {
        TermuxPrefixDialog(
            currentPrefix = state.termuxPrefix,
            onSave = { viewModel.updateTermuxPrefix(it) },
            onDismiss = { viewModel.openPrefixDialog(false) },
        )
    }

    state.pendingConfirmation?.let { pending ->
        ConfirmationDialog(pending = pending, onDismiss = { viewModel.dismissConfirmation() })
    }

    state.lastCrashReport?.let { report ->
        val ctx = LocalContext.current
        CrashReportDialog(
            report = report,
            onCopy = {
                val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("RootSMB Crash Report", report))
                viewModel.showMessage("Crash log copied")
            },
            onDismiss = { viewModel.dismissCrashReport() },
        )
    }

    state.lastDeployError?.let { deployErr ->
        val ctx = LocalContext.current
        DeployErrorDialog(
            error = deployErr,
            onCopy = {
                val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("RootSMB Deploy Error", deployErr))
                viewModel.showMessage("Error copied")
            },
            onOpenConsole = {
                viewModel.dismissDeployError()
                viewModel.selectTab(AppTab.CONSOLE)
            },
            onDismiss = { viewModel.dismissDeployError() },
        )
    }
}

private fun tabIcon(tab: AppTab, selected: Boolean): ImageVector = when (tab) {
    AppTab.CONTROL -> if (selected) Icons.Filled.Dashboard else Icons.Outlined.Dashboard
    AppTab.SCREEN -> if (selected) Icons.Filled.CastConnected else Icons.Outlined.Cast
    AppTab.USERS -> if (selected) Icons.Filled.People else Icons.Outlined.PeopleOutline
    AppTab.CONFIG -> if (selected) Icons.Filled.Tune else Icons.Outlined.Tune
    AppTab.EDITOR -> if (selected) Icons.Filled.Code else Icons.Outlined.Code
    AppTab.CONSOLE -> if (selected) Icons.Filled.Terminal else Icons.Outlined.Terminal
}
