package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AppTab
import com.example.ui.components.ConfirmationDialog
import com.example.ui.components.DiffSheet
import com.example.ui.components.JobHistorySheet
import com.example.ui.components.RootStatusPill
import com.example.ui.components.SnapshotsSheet
import com.example.ui.components.TermuxPrefixDialog
import com.example.ui.screens.ConfigScreen
import com.example.ui.screens.ConsoleScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.EditorScreen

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

    // Back press on secondary tabs returns to Control tab
    BackHandler(enabled = state.activeTab != AppTab.CONTROL) {
        viewModel.selectTab(AppTab.CONTROL)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                    },
                    navigationIcon = {
                        Row {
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
                            onClick = { viewModel.toggleTheme() },
                            modifier = Modifier.testTag("theme_toggle_button"),
                        ) {
                            Icon(
                                imageVector = if (state.darkTheme) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                                contentDescription = stringResource(R.string.cd_toggle_theme),
                            )
                        }
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                    ),
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = MaterialTheme.colorScheme.surface,
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = state.activeTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = tabIcon(tab, selected),
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("nav_${tab.name.lowercase()}"),
                            )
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
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        Spacer(Modifier.weight(1f))
                        AppTab.entries.forEach { tab ->
                            val selected = state.activeTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(tab) },
                                icon = {
                                    Icon(tabIcon(tab, selected), contentDescription = tab.label)
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("rail_${tab.name.lowercase()}"),
                            )
                        }
                        Spacer(Modifier.weight(1f))
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (state.activeTab) {
                        AppTab.CONTROL -> DashboardScreen(
                            state = state,
                            onRequestRoot = { viewModel.requestRootAndRefresh() },
                            onRefreshTelemetry = { viewModel.refreshTelemetry() },
                            onRunAction = { viewModel.runServerAction(it) },
                            onSelectTarget = { viewModel.setExecutionTarget(it) },
                            onImportScript = { importLauncher.launch(arrayOf("*/*")) },
                            onPullFromTermux = { viewModel.pullScriptFromTermux() },
                            onDeployToTermux = { viewModel.deployScriptToTermux() },
                            onOpenPrefixDialog = { viewModel.openPrefixDialog(true) },
                            onCopyMessage = { viewModel.showMessage(it) },
                            onGoToConsole = { viewModel.selectTab(AppTab.CONSOLE) },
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
                            onExport = { exportLauncher.launch("smb_v23.sh") },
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
}

private fun tabIcon(tab: AppTab, selected: Boolean): ImageVector = when (tab) {
    AppTab.CONTROL -> if (selected) Icons.Filled.Dashboard else Icons.Outlined.Dashboard
    AppTab.CONFIG -> if (selected) Icons.Filled.Tune else Icons.Outlined.Tune
    AppTab.EDITOR -> if (selected) Icons.Filled.Code else Icons.Outlined.Code
    AppTab.CONSOLE -> if (selected) Icons.Filled.Terminal else Icons.Outlined.Terminal
}
