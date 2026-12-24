package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.AppTab
import com.example.data.model.ConsoleFilter
import com.example.data.model.DeviceTelemetry
import com.example.data.model.DiffLine
import com.example.data.model.ExecutionJob
import com.example.data.model.JobHistoryItem
import com.example.data.model.LogLine
import com.example.data.model.LogStream
import com.example.data.model.RootInfo
import com.example.data.model.RootStatus
import com.example.data.model.ScriptConfig
import com.example.data.model.ScriptSnapshot
import com.example.data.model.ScriptValidationResult
import com.example.data.model.ServerAction
import com.example.data.repo.ScriptRepository
import com.example.data.root.LibsuRootEngine
import com.example.data.root.RootEngine
import com.example.data.script.ScriptParser
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong

enum class ExecutionTarget(val label: String) {
    TERMUX_BIN("Termux \$PREFIX/bin/smb"),
    STAGED_SCRIPT("App Active Script"),
}

data class PendingConfirmation(
    val title: String,
    val message: String,
    val confirmLabel: String,
    val isDestructive: Boolean = false,
    val onConfirm: () -> Unit,
)

data class MainUiState(
    val activeTab: AppTab = AppTab.CONTROL,
    val darkTheme: Boolean = true,
    val termuxPrefix: String = ScriptRepository.DEFAULT_TERMUX_PREFIX,
    val rootInfo: RootInfo = RootInfo(),
    val telemetry: DeviceTelemetry = DeviceTelemetry(),
    val isRefreshingTelemetry: Boolean = false,
    val savedScript: String = "",
    val editorScript: String = "",
    val configDraft: ScriptConfig = ScriptConfig(),
    val savedConfig: ScriptConfig = ScriptConfig(),
    val validation: ScriptValidationResult = ScriptValidationResult(),
    val snapshots: List<ScriptSnapshot> = emptyList(),
    val diffLines: List<DiffLine> = emptyList(),
    val diffTitle: String = "",
    val showDiffSheet: Boolean = false,
    val showSnapshotsSheet: Boolean = false,
    val showHistorySheet: Boolean = false,
    val showPrefixDialog: Boolean = false,
    val pendingConfirmation: PendingConfirmation? = null,
    val actions: List<ServerAction> = ScriptParser.defaultActions(),
    val executionTarget: ExecutionTarget = ExecutionTarget.STAGED_SCRIPT,
    val activeJob: ExecutionJob? = null,
    val consoleLogs: List<LogLine> = emptyList(),
    val consoleFilter: ConsoleFilter = ConsoleFilter.ALL,
    val consoleAutoScroll: Boolean = true,
    val consoleCommandModeIsRawRoot: Boolean = false,
    val jobHistory: List<JobHistoryItem> = emptyList(),
    val snackbarMessage: String? = null,
    val isDeploying: Boolean = false,
    val isCheckingSyntax: Boolean = false,
) {
    val hasUnsavedEditorChanges: Boolean get() = editorScript != savedScript
    val configDiffCount: Int get() = configDraft.diffCount(savedConfig)
    val hasUnsavedConfigChanges: Boolean get() = configDiffCount > 0
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = ScriptRepository(application)
    private val rootEngine: RootEngine = LibsuRootEngine()

    private val _uiState = MutableStateFlow(
        MainUiState(
            darkTheme = repo.darkTheme,
            termuxPrefix = repo.termuxPrefix,
        )
    )
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private val logIdCounter = AtomicLong(1L)
    private val pendingLogBuffer = mutableListOf<LogLine>()
    private val bufferLock = Any()
    private var logFlusherJob: Job? = null
    private var runningJob: Job? = null

    private val dangerousPattern = Regex(
        """\b(rm\s+(-\S*\s+)*-\S*[rR]|rm\s+.*--recursive|mkfs\S*|fdisk|parted|wipefs|blkdiscard|dd\s+[^|;]*\bof=|reboot|shutdown|poweroff|halt|kill\s+-9\s+-1)\b"""
    )

    init {
        loadInitialData()
    }

    private fun loadInitialData() {
        viewModelScope.launch {
            val script = repo.loadOrSeedActiveScript()
            val config = ScriptParser.parseConfig(script)
            val validation = ScriptParser.inspectScript(script)
            val snapshots = repo.loadSnapshots()
            val history = repo.loadHistory()
            _uiState.update {
                it.copy(
                    savedScript = script,
                    editorScript = script,
                    savedConfig = config,
                    configDraft = config,
                    validation = validation,
                    snapshots = snapshots,
                    jobHistory = history,
                )
            }
            appendLog(
                LogStream.SYSTEM,
                "RootSMB ready (libsu 6.0.0). Loaded ${validation.lineCount} lines (${validation.byteCount} bytes, sha256:${validation.sha256Short})."
            )
            if (validation.isLikelyTruncated) {
                appendLog(
                    LogStream.STDERR,
                    "WARNING: ${validation.truncationDetail}"
                )
            }
        }
    }

    fun selectTab(tab: AppTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun toggleTheme() {
        val next = !_uiState.value.darkTheme
        repo.darkTheme = next
        _uiState.update { it.copy(darkTheme = next) }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun showMessage(msg: String) {
        _uiState.update { it.copy(snackbarMessage = msg) }
    }

    fun dismissConfirmation() {
        _uiState.update { it.copy(pendingConfirmation = null) }
    }

    fun setExecutionTarget(target: ExecutionTarget) {
        _uiState.update { it.copy(executionTarget = target) }
    }

    fun setConsoleFilter(filter: ConsoleFilter) {
        _uiState.update { it.copy(consoleFilter = filter) }
    }

    fun toggleAutoScroll() {
        _uiState.update { it.copy(consoleAutoScroll = !it.consoleAutoScroll) }
    }

    fun toggleRawRootMode() {
        _uiState.update { it.copy(consoleCommandModeIsRawRoot = !it.consoleCommandModeIsRawRoot) }
    }

    fun openSnapshotsSheet(show: Boolean) {
        _uiState.update { it.copy(showSnapshotsSheet = show) }
    }

    fun openHistorySheet(show: Boolean) {
        _uiState.update { it.copy(showHistorySheet = show) }
    }

    fun openDiffSheet(show: Boolean) {
        _uiState.update { it.copy(showDiffSheet = show) }
    }

    fun openPrefixDialog(show: Boolean) {
        _uiState.update { it.copy(showPrefixDialog = show) }
    }

    fun updateTermuxPrefix(newPrefix: String) {
        repo.termuxPrefix = newPrefix
        val clean = repo.termuxPrefix
        _uiState.update { it.copy(termuxPrefix = clean, showPrefixDialog = false) }
        showMessage("Termux prefix set to $clean")
        if (_uiState.value.rootInfo.isGranted) {
            requestRootAndRefresh()
        }
    }

    fun requestRootAndRefresh() {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    rootInfo = it.rootInfo.copy(status = RootStatus.CHECKING, errorMessage = ""),
                    isRefreshingTelemetry = true,
                )
            }
            appendLog(LogStream.SYSTEM, "Requesting superuser shell via libsu (FLAG_MOUNT_MASTER)...")
            val info = rootEngine.requestRootAndProbe(_uiState.value.termuxPrefix)
            val suggestedTarget = if (info.termuxScriptInstalled) {
                ExecutionTarget.TERMUX_BIN
            } else {
                ExecutionTarget.STAGED_SCRIPT
            }
            _uiState.update {
                it.copy(
                    rootInfo = info,
                    executionTarget = suggestedTarget,
                )
            }
            if (info.isGranted) {
                appendLog(
                    LogStream.SYSTEM,
                    "Root granted: ${info.uidLine} • ${info.suManager} • SELinux: ${info.selinux}"
                )
                val telemetry = rootEngine.probeTelemetry(_uiState.value.savedConfig, _uiState.value.termuxPrefix)
                _uiState.update { it.copy(telemetry = telemetry, isRefreshingTelemetry = false) }
                showMessage("Root granted (${info.suManager})")
            } else {
                appendLog(LogStream.STDERR, "Root check failed: ${info.errorMessage}")
                _uiState.update { it.copy(isRefreshingTelemetry = false) }
                showMessage("Root access not available")
            }
        }
    }

    fun refreshTelemetry() {
        if (!_uiState.value.rootInfo.isGranted) {
            requestRootAndRefresh()
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshingTelemetry = true) }
            val telemetry = rootEngine.probeTelemetry(_uiState.value.savedConfig, _uiState.value.termuxPrefix)
            _uiState.update { it.copy(telemetry = telemetry, isRefreshingTelemetry = false) }
        }
    }

    // ---- Config editing ----

    fun updateConfigDraft(transform: (ScriptConfig) -> ScriptConfig) {
        _uiState.update { it.copy(configDraft = transform(it.configDraft)) }
    }

    fun revertConfigDraft() {
        _uiState.update { it.copy(configDraft = it.savedConfig) }
        showMessage("Config changes discarded")
    }

    fun applyConfigToScript(deployAfter: Boolean) {
        val errors = _uiState.value.configDraft.validationErrors()
        if (errors.isNotEmpty()) {
            showMessage("Fix ${errors.size} validation error(s) first")
            return
        }
        viewModelScope.launch {
            val base = _uiState.value.editorScript
            val updated = ScriptParser.applyConfig(base, _uiState.value.configDraft)
            if (base != updated) {
                val snaps = repo.saveSnapshot("Before config update", base)
                _uiState.update { it.copy(snapshots = snaps) }
            }
            repo.saveActiveScript(updated)
            val parsed = ScriptParser.parseConfig(updated)
            val validation = ScriptParser.inspectScript(updated)
            _uiState.update {
                it.copy(
                    savedScript = updated,
                    editorScript = updated,
                    savedConfig = parsed,
                    configDraft = parsed,
                    validation = validation,
                )
            }
            appendLog(LogStream.SYSTEM, "Saved config changes to active script (sha256:${validation.sha256Short}).")
            if (deployAfter) {
                deployScriptToTermux()
            } else {
                showMessage("Config saved to active script")
            }
        }
    }

    fun previewConfigDiff() {
        val updated = ScriptParser.applyConfig(_uiState.value.editorScript, _uiState.value.configDraft)
        val diff = ScriptParser.computeCompactDiff(_uiState.value.editorScript, updated)
        _uiState.update {
            it.copy(
                diffTitle = "Config Changes Preview",
                diffLines = diff,
                showDiffSheet = true,
            )
        }
    }

    // ---- Raw script editor ----

    fun updateEditorText(newText: String) {
        _uiState.update { it.copy(editorScript = newText) }
    }

    fun saveEditorScript(snapshotLabel: String = "Manual save") {
        viewModelScope.launch {
            val prev = _uiState.value.savedScript
            val next = _uiState.value.editorScript
            val snaps = if (prev != next) {
                repo.saveSnapshot(snapshotLabel, prev)
            } else {
                _uiState.value.snapshots
            }
            repo.saveActiveScript(next)
            val parsed = ScriptParser.parseConfig(next)
            val validation = ScriptParser.inspectScript(next)
            _uiState.update {
                it.copy(
                    savedScript = next,
                    savedConfig = parsed,
                    configDraft = parsed,
                    validation = validation,
                    snapshots = snaps,
                )
            }
            appendLog(LogStream.SYSTEM, "Script saved (${validation.lineCount} lines, sha256:${validation.sha256Short}).")
            showMessage("Script saved")
        }
    }

    fun revertEditorChanges() {
        _uiState.update { it.copy(editorScript = it.savedScript) }
        showMessage("Reverted unsaved editor changes")
    }

    fun previewEditorDiffAgainstOriginal() {
        viewModelScope.launch {
            val original = repo.loadOriginalScript()
            val diff = ScriptParser.computeCompactDiff(original, _uiState.value.editorScript)
            _uiState.update {
                it.copy(
                    diffTitle = "Diff vs Bundled Original",
                    diffLines = diff,
                    showDiffSheet = true,
                )
            }
        }
    }

    fun createSnapshot(label: String) {
        viewModelScope.launch {
            val snaps = repo.saveSnapshot(label, _uiState.value.editorScript)
            _uiState.update { it.copy(snapshots = snaps) }
            showMessage("Snapshot \"$label\" saved")
        }
    }

    fun restoreSnapshot(snapshot: ScriptSnapshot) {
        viewModelScope.launch {
            val current = _uiState.value.editorScript
            val snaps = repo.saveSnapshot("Before restore (${snapshot.label})", current)
            repo.saveActiveScript(snapshot.content)
            val parsed = ScriptParser.parseConfig(snapshot.content)
            val validation = ScriptParser.inspectScript(snapshot.content)
            _uiState.update {
                it.copy(
                    savedScript = snapshot.content,
                    editorScript = snapshot.content,
                    savedConfig = parsed,
                    configDraft = parsed,
                    validation = validation,
                    snapshots = snaps,
                    showSnapshotsSheet = false,
                )
            }
            showMessage("Restored \"${snapshot.label}\"")
        }
    }

    fun deleteSnapshot(id: String) {
        viewModelScope.launch {
            val snaps = repo.deleteSnapshot(id)
            _uiState.update { it.copy(snapshots = snaps) }
        }
    }

    fun resetToBundledOriginal() {
        _uiState.update {
            it.copy(
                pendingConfirmation = PendingConfirmation(
                    title = "Reset to Bundled Script?",
                    message = "Your current active script will be backed up to Snapshots before restoring the original bundled copy.",
                    confirmLabel = "Reset Script",
                    isDestructive = true,
                    onConfirm = {
                        viewModelScope.launch {
                            val current = _uiState.value.editorScript
                            val snaps = repo.saveSnapshot("Before reset to original", current)
                            val orig = repo.loadOriginalScript()
                            repo.saveActiveScript(orig)
                            val parsed = ScriptParser.parseConfig(orig)
                            val validation = ScriptParser.inspectScript(orig)
                            _uiState.update {
                                it.copy(
                                    savedScript = orig,
                                    editorScript = orig,
                                    savedConfig = parsed,
                                    configDraft = parsed,
                                    validation = validation,
                                    snapshots = snaps,
                                    pendingConfirmation = null,
                                )
                            }
                            showMessage("Reset to original bundled script")
                        }
                    },
                )
            )
        }
    }

    fun importScriptFromUri(uri: Uri) {
        viewModelScope.launch {
            repo.importFromUri(uri)
                .onSuccess { content ->
                    val snaps = repo.saveSnapshot("Before file import", _uiState.value.editorScript)
                    repo.saveActiveScript(content)
                    val parsed = ScriptParser.parseConfig(content)
                    val validation = ScriptParser.inspectScript(content)
                    _uiState.update {
                        it.copy(
                            savedScript = content,
                            editorScript = content,
                            savedConfig = parsed,
                            configDraft = parsed,
                            validation = validation,
                            snapshots = snaps,
                        )
                    }
                    appendLog(
                        LogStream.SYSTEM,
                        "Imported script (${validation.lineCount} lines, ${validation.byteCount} bytes, sha256:${validation.sha256Short})."
                    )
                    if (validation.isLikelyTruncated) {
                        appendLog(LogStream.STDERR, "WARNING: ${validation.truncationDetail}")
                        showMessage("Imported script (warning: looks incomplete)")
                    } else {
                        showMessage("Full script imported successfully")
                    }
                }
                .onFailure { err ->
                    showMessage("Import failed: ${err.message}")
                }
        }
    }

    fun exportScriptToUri(uri: Uri) {
        viewModelScope.launch {
            repo.exportToUri(uri, _uiState.value.editorScript)
                .onSuccess { showMessage("Script exported") }
                .onFailure { err -> showMessage("Export failed: ${err.message}") }
        }
    }

    fun runSyntaxCheck() {
        viewModelScope.launch {
            _uiState.update { it.copy(isCheckingSyntax = true) }
            val file = repo.saveActiveScript(_uiState.value.editorScript)
            val (ok, msg) = rootEngine.checkScriptSyntax(file, _uiState.value.termuxPrefix)
            val validation = ScriptParser.inspectScript(_uiState.value.editorScript, ok, msg)
            _uiState.update { it.copy(validation = validation, isCheckingSyntax = false) }
            appendLog(if (ok) LogStream.SYSTEM else LogStream.STDERR, "Syntax check: $msg")
            showMessage(if (ok) "Syntax OK" else "Syntax errors found")
        }
    }

    fun deployScriptToTermux() {
        viewModelScope.launch {
            if (!_uiState.value.rootInfo.isGranted) {
                requestRootAndRefresh()
                if (!_uiState.value.rootInfo.isGranted) return@launch
            }
            val currentText = _uiState.value.editorScript
            val check = ScriptParser.inspectScript(currentText)
            if (check.isLikelyTruncated) {
                _uiState.update {
                    it.copy(
                        pendingConfirmation = PendingConfirmation(
                            title = "Script Looks Incomplete",
                            message = "${check.truncationDetail}\nDeploying an incomplete script will fail bash syntax check. Import the full .sh file or pull from Termux instead.",
                            confirmLabel = "Try Deploy Anyway",
                            isDestructive = true,
                            onConfirm = {
                                dismissConfirmation()
                                performDeploy()
                            },
                        )
                    )
                }
                return@launch
            }
            performDeploy()
        }
    }

    private fun performDeploy() {
        viewModelScope.launch {
            _uiState.update { it.copy(isDeploying = true) }
            val file = repo.saveActiveScript(_uiState.value.editorScript)
            appendLog(LogStream.SYSTEM, "Deploying script to ${_uiState.value.termuxPrefix}/bin/smb via libsu...")
            rootEngine.deployScriptToTermux(file, _uiState.value.termuxPrefix)
                .onSuccess { msg ->
                    appendLog(LogStream.SYSTEM, msg)
                    val info = rootEngine.requestRootAndProbe(_uiState.value.termuxPrefix)
                    _uiState.update {
                        it.copy(
                            rootInfo = info,
                            isDeploying = false,
                            executionTarget = ExecutionTarget.TERMUX_BIN,
                            savedScript = it.editorScript,
                            savedConfig = ScriptParser.parseConfig(it.editorScript),
                        )
                    }
                    showMessage("Deployed to Termux")
                }
                .onFailure { err ->
                    appendLog(LogStream.STDERR, "Deploy failed: ${err.message}")
                    _uiState.update { it.copy(isDeploying = false) }
                    showMessage("Deploy failed — see Console")
                }
        }
    }

    fun pullScriptFromTermux() {
        viewModelScope.launch {
            if (!_uiState.value.rootInfo.isGranted) {
                requestRootAndRefresh()
                if (!_uiState.value.rootInfo.isGranted) return@launch
            }
            appendLog(LogStream.SYSTEM, "Reading ${_uiState.value.termuxPrefix}/bin/smb via libsu...")
            rootEngine.pullScriptFromTermux(_uiState.value.termuxPrefix)
                .onSuccess { content ->
                    val snaps = repo.saveSnapshot("Before Termux pull", _uiState.value.editorScript)
                    repo.saveActiveScript(content)
                    val parsed = ScriptParser.parseConfig(content)
                    val validation = ScriptParser.inspectScript(content)
                    _uiState.update {
                        it.copy(
                            savedScript = content,
                            editorScript = content,
                            savedConfig = parsed,
                            configDraft = parsed,
                            validation = validation,
                            snapshots = snaps,
                            executionTarget = ExecutionTarget.TERMUX_BIN,
                        )
                    }
                    appendLog(
                        LogStream.SYSTEM,
                        "Pulled Termux script (${validation.lineCount} lines, ${validation.byteCount} bytes)."
                    )
                    showMessage("Pulled full script from Termux")
                }
                .onFailure { err ->
                    appendLog(LogStream.STDERR, "Pull failed: ${err.message}")
                    showMessage("Pull failed: ${err.message}")
                }
        }
    }

    // ---- Execution Engine ----

    fun runServerAction(action: ServerAction, switchToConsole: Boolean = true) {
        if (action.destructive && action.confirmMessage != null) {
            _uiState.update {
                it.copy(
                    pendingConfirmation = PendingConfirmation(
                        title = "${action.label}?",
                        message = action.confirmMessage,
                        confirmLabel = action.label,
                        isDestructive = true,
                        onConfirm = {
                            dismissConfirmation()
                            executeScriptArgs(action.label, action.scriptArgs, switchToConsole)
                        },
                    )
                )
            }
            return
        }
        executeScriptArgs(action.label, action.scriptArgs, switchToConsole)
    }

    fun executeScriptArgs(title: String, args: List<String>, switchToConsole: Boolean = true) {
        val state = _uiState.value
        val useTermuxBin = state.executionTarget == ExecutionTarget.TERMUX_BIN
        val scriptPath = if (useTermuxBin) {
            "${state.termuxPrefix}/bin/smb"
        } else {
            repo.getActiveScriptFile().absolutePath
        }
        val quotedArgs = args.joinToString(" ") { LibsuRootEngine.shellQuote(it) }
        val command = if (useTermuxBin) {
            "${LibsuRootEngine.shellQuote(scriptPath)} $quotedArgs"
        } else {
            val prefix = state.termuxPrefix
            "if [ -x ${LibsuRootEngine.shellQuote("$prefix/bin/bash")} ]; then " +
                "${LibsuRootEngine.shellQuote("$prefix/bin/bash")} ${LibsuRootEngine.shellQuote(scriptPath)} $quotedArgs; " +
                "else /system/bin/sh ${LibsuRootEngine.shellQuote(scriptPath)} $quotedArgs; fi"
        }
        val display = "smb ${args.joinToString(" ")}"
        launchRootJob(
            title = title,
            command = command,
            commandDisplay = display,
            useTermuxEnv = true,
            switchToConsole = switchToConsole,
        )
    }

    fun executeCustomConsoleInput(rawInput: String) {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return
        val state = _uiState.value
        if (state.consoleCommandModeIsRawRoot) {
            if (dangerousPattern.containsMatchIn(trimmed)) {
                _uiState.update {
                    it.copy(
                        pendingConfirmation = PendingConfirmation(
                            title = "Confirm Sensitive Root Command",
                            message = "This command may erase data, kill processes, or reboot the device:\n\n$trimmed",
                            confirmLabel = "Execute as Root",
                            isDestructive = true,
                            onConfirm = {
                                dismissConfirmation()
                                launchRootJob("Root Command", trimmed, "# $trimmed", useTermuxEnv = true, switchToConsole = false)
                            },
                        )
                    )
                }
                return
            }
            launchRootJob("Root Command", trimmed, "# $trimmed", useTermuxEnv = true, switchToConsole = false)
        } else {
            val args = trimmed.removePrefix("smb ").trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (args.isNotEmpty()) {
                executeScriptArgs("smb ${args.first()}", args, switchToConsole = false)
            }
        }
    }

    private fun launchRootJob(
        title: String,
        command: String,
        commandDisplay: String,
        useTermuxEnv: Boolean,
        switchToConsole: Boolean,
    ) {
        if (_uiState.value.activeJob?.isRunning == true) {
            showMessage("A root process is already running — stop it first")
            return
        }
        if (switchToConsole) {
            _uiState.update { it.copy(activeTab = AppTab.CONSOLE) }
        }
        runningJob = viewModelScope.launch {
            if (!_uiState.value.rootInfo.isGranted) {
                val info = rootEngine.requestRootAndProbe(_uiState.value.termuxPrefix)
                _uiState.update { it.copy(rootInfo = info) }
                if (!info.isGranted) {
                    appendLog(LogStream.STDERR, "Root access denied: ${info.errorMessage}")
                    showMessage("Root access required")
                    return@launch
                }
            }
            // Ensure active staged script file is up to date on disk before execution
            if (_uiState.value.executionTarget == ExecutionTarget.STAGED_SCRIPT) {
                repo.saveActiveScript(_uiState.value.editorScript)
            }

            val jobId = UUID.randomUUID().toString().take(8)
            val started = System.currentTimeMillis()
            val job = ExecutionJob(
                id = jobId,
                title = title,
                commandDisplay = commandDisplay,
                startedAtMs = started,
                isRunning = true,
            )
            _uiState.update { it.copy(activeJob = job) }
            appendLog(LogStream.SYSTEM, "▶ [$title] $commandDisplay")

            startLogFlusher()
            val snippetBuilder = StringBuilder()
            val result = rootEngine.executeCommandStreaming(
                command = command,
                termuxPrefix = _uiState.value.termuxPrefix,
                pidFilePath = repo.pidFile.absolutePath,
                useTermuxEnv = useTermuxEnv,
                onLine = { stream, line ->
                    if (snippetBuilder.length < 180) {
                        if (snippetBuilder.isNotEmpty()) snippetBuilder.append(" | ")
                        snippetBuilder.append(line.take(80))
                    }
                    enqueueLog(stream, line)
                },
            )
            flushLogsNow()
            logFlusherJob?.cancel()

            val finished = System.currentTimeMillis()
            val completedJob = job.copy(
                finishedAtMs = finished,
                exitCode = result.exitCode,
                isRunning = false,
                wasCancelled = result.wasCancelled,
            )
            val exitMsg = when {
                result.wasCancelled -> "■ Process cancelled (exit ${result.exitCode}) after ${completedJob.durationMs}ms"
                result.exitCode == 0 -> "✓ Exited 0 in ${completedJob.durationMs}ms (${result.stdoutCount} out / ${result.stderrCount} err)"
                else -> "✗ Exited ${result.exitCode} in ${completedJob.durationMs}ms (${result.stdoutCount} out / ${result.stderrCount} err)"
            }
            appendLog(LogStream.EXIT, exitMsg)

            val historyItem = JobHistoryItem(
                id = jobId,
                title = title,
                commandDisplay = commandDisplay,
                startedAtMs = started,
                durationMs = completedJob.durationMs,
                exitCode = result.exitCode,
                wasCancelled = result.wasCancelled,
                stdoutLines = result.stdoutCount,
                stderrLines = result.stderrCount,
                snippet = snippetBuilder.toString(),
            )
            val history = repo.appendHistory(historyItem)
            _uiState.update { it.copy(activeJob = completedJob, jobHistory = history) }

            // Refresh service status after lifecycle actions
            if (title.contains("Start", true) || title.contains("Stop", true) || title.contains("Restart", true)) {
                delay(400)
                refreshTelemetry()
            }
        }
    }

    fun cancelActiveJob() {
        viewModelScope.launch {
            appendLog(LogStream.SYSTEM, "Sending SIGTERM/SIGKILL to background root process group...")
            rootEngine.cancelRunningProcess(repo.pidFile.absolutePath)
        }
    }

    fun clearConsole() {
        synchronized(bufferLock) { pendingLogBuffer.clear() }
        _uiState.update { it.copy(consoleLogs = emptyList()) }
    }

    fun clearHistory() {
        viewModelScope.launch {
            repo.clearHistory()
            _uiState.update { it.copy(jobHistory = emptyList()) }
        }
    }

    fun getConsoleTextForCopy(): String {
        val filter = _uiState.value.consoleFilter
        return _uiState.value.consoleLogs
            .filter { filter == ConsoleFilter.ALL || it.stream.name == filter.name }
            .joinToString("\n") { "[${it.stream.name}] ${it.text}" }
    }

    private fun enqueueLog(stream: LogStream, text: String) {
        val entry = LogLine(
            id = logIdCounter.getAndIncrement(),
            timestampMs = System.currentTimeMillis(),
            stream = stream,
            text = text,
        )
        synchronized(bufferLock) {
            pendingLogBuffer.add(entry)
        }
    }

    private fun appendLog(stream: LogStream, text: String) {
        val entry = LogLine(
            id = logIdCounter.getAndIncrement(),
            timestampMs = System.currentTimeMillis(),
            stream = stream,
            text = text,
        )
        _uiState.update { state ->
            val combined = (state.consoleLogs + entry).takeLast(MAX_LOG_LINES)
            state.copy(consoleLogs = combined)
        }
    }

    private fun startLogFlusher() {
        logFlusherJob?.cancel()
        logFlusherJob = viewModelScope.launch {
            while (isActive) {
                delay(65)
                flushLogsNow()
            }
        }
    }

    private fun flushLogsNow() {
        val batch = synchronized(bufferLock) {
            if (pendingLogBuffer.isEmpty()) return@synchronized emptyList()
            val copy = pendingLogBuffer.toList()
            pendingLogBuffer.clear()
            copy
        }
        if (batch.isNotEmpty()) {
            _uiState.update { state ->
                val combined = (state.consoleLogs + batch).takeLast(MAX_LOG_LINES)
                state.copy(consoleLogs = combined)
            }
        }
    }

    companion object {
        private const val MAX_LOG_LINES = 2000
    }
}
