package com.example.ui
import android.app.Application
import android.content.Context
import android.net.Uri
import android.os.PowerManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.AppTab
import com.example.data.model.CaptureItem
import com.example.data.model.ConsoleFilter
import com.example.data.model.DeviceTelemetry
import com.example.data.model.DiffLine
import com.example.data.model.ExecutionJob
import com.example.data.model.ExtraUsersSnapshot
import com.example.data.model.FolderListing
import com.example.data.model.JobHistoryItem
import com.example.data.model.LogLine
import com.example.data.model.LogStream
import com.example.data.model.MirrorDiagnostics
import com.example.data.model.RootInfo
import com.example.data.model.RootStatus
import com.example.data.model.ScreenConfig
import com.example.data.model.ScreenMirrorSubTab
import com.example.data.model.ScreenPreset
import com.example.data.model.ScriptConfig
import com.example.data.model.ScriptSnapshot
import com.example.data.model.ScriptValidationResult
import com.example.data.model.ServerAction
import com.example.data.model.UserSaveRequest
import com.example.data.model.VideoSource
import com.example.data.repo.ScriptRepository
import com.example.data.root.LibsuRootEngine
import com.example.data.root.RootEngine
import com.example.data.script.ScriptParser
import com.example.service.RootSmbKeepAliveService
import com.example.ui.theme.AppAppearance
import com.example.ui.theme.AppThemeMode
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong

enum class ExecutionTarget(val label: String) {
    TERMUX_BIN("Runtime \$PREFIX/bin/smb"),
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
    val appearance: AppAppearance = AppAppearance(),
    val showAppearanceSheet: Boolean = false,
    val termuxPrefix: String = ScriptRepository.DEFAULT_STANDALONE_PREFIX,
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
    val autoOpenConsole: Boolean = true,
    val activeJob: ExecutionJob? = null,
    val isCancellingJob: Boolean = false,
    val consoleLogs: List<LogLine> = emptyList(),
    val consoleFilter: ConsoleFilter = ConsoleFilter.ALL,
    val consoleAutoScroll: Boolean = true,
    val consoleCommandModeIsRawRoot: Boolean = false,
    val jobHistory: List<JobHistoryItem> = emptyList(),
    val snackbarMessage: String? = null,
    val isBootstrappingRuntime: Boolean = false,
    val runtimeSetupStatus: String = "",
    val autoStartOnBoot: Boolean = true,
    val isSyncingAutostart: Boolean = false,
    val keepAliveActive: Boolean = false,
    val isDeploying: Boolean = false,
    val isSavingScript: Boolean = false,
    val isPullingScript: Boolean = false,
    val isImportingScript: Boolean = false,
    val isCheckingSyntax: Boolean = false,
    val appWakeLockHeld: Boolean = false,
    val isTogglingWakeLock: Boolean = false,
    val lastCrashReport: String? = null,
    val screenConfig: ScreenConfig = ScreenConfig(),
    val screenSubTab: ScreenMirrorSubTab = ScreenMirrorSubTab.CONFIGURATOR,
    val captures: List<CaptureItem> = emptyList(),
    val isSyncingScreenConfig: Boolean = false,
    val isRefreshingCaptures: Boolean = false,
    val isCapturingMedia: Boolean = false,
    val mirrorDiagnostics: MirrorDiagnostics? = null,
    val isRunningMirrorDiagnostics: Boolean = false,
    val isTogglingAdbTcp: Boolean = false,
    val lastDeployError: String? = null,
    val extraUsers: ExtraUsersSnapshot = ExtraUsersSnapshot(),
    val isLoadingExtraUsers: Boolean = false,
    val isSavingExtraUser: Boolean = false,
    val extraUserBusyNames: Set<String> = emptySet(),
    val extraUsersError: String? = null,
    val isSyncingExtraUsersWeb: Boolean = false,
    val folderListing: FolderListing = FolderListing(),
    val isBrowsingFolders: Boolean = false,
) {
    val hasUnsavedEditorChanges: Boolean get() = editorScript != savedScript
    val configDiffCount: Int get() = configDraft.diffCount(savedConfig)
    val hasUnsavedConfigChanges: Boolean get() = configDiffCount > 0
    val isStandaloneMode: Boolean get() = termuxPrefix.trimEnd('/') != ScriptRepository.LEGACY_TERMUX_PREFIX
}

class MainViewModel private constructor(
    application: Application,
    private val rootEngine: RootEngine,
    private val autoProbeOnInit: Boolean,
) : AndroidViewModel(application) {

    constructor(application: Application) : this(application, LibsuRootEngine(), autoProbeOnInit = true)

    private val repo = ScriptRepository(application)

    private val _uiState = MutableStateFlow(
        MainUiState(
            darkTheme = repo.appearance.isDark,
            appearance = repo.appearance,
            termuxPrefix = repo.termuxPrefix,
            autoStartOnBoot = repo.autoStartOnBoot,
            screenConfig = repo.loadScreenConfig(),
        )
    )
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private val logIdCounter = AtomicLong(1L)
    private val pendingLogBuffer = mutableListOf<LogLine>()
    private val bufferLock = Any()
    private var logFlusherJob: Job? = null
    private var runningJob: Job? = null
    private var telemetryPollingJob: Job? = null
    private var screenConfigSyncJob: Job? = null
    private val screenSyncSeq = AtomicLong(0L)
    private val captureRefreshSeq = AtomicLong(0L)
    private val usersRefreshSeq = AtomicLong(0L)
    private val folderBrowseSeq = AtomicLong(0L)
    private var pendingSysToggleSync = false
    private var userSelectedTarget = false
    private val powerManager: PowerManager? by lazy {
        runCatching {
            getApplication<Application>().getSystemService(Context.POWER_SERVICE) as? PowerManager
        }.getOrNull()
    }
    private var appWakeLock: PowerManager.WakeLock? = null
    private var lastWakeLockActionMs: Long = 0L

    private val dangerousPattern = Regex(
        """\b(rm\s+(-\S*\s+)*-\S*[rR]|rm\s+.*--recursive|mkfs\S*|fdisk|parted|wipefs|blkdiscard|dd\s+[^|;]*\bof=|reboot|shutdown|poweroff|halt|kill\s+-9\s+-1)\b"""
    )

    init {
        loadInitialData(autoProbeOnInit)
    }

    private fun loadInitialData(autoProbeOnInit: Boolean) {
        viewModelScope.launch {
            runCatching {
                val crash = repo.loadCrashReport()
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
                        actions = ScriptParser.actionsForConfig(config),
                        validation = validation,
                        snapshots = snapshots,
                        jobHistory = history,
                        lastCrashReport = crash,
                    )
                }
                appendLog(
                    LogStream.SYSTEM,
                    "RootSMB ready (libsu 6.0.0). Loaded ${validation.lineCount} lines (${validation.byteCount} bytes, sha256:${validation.sha256Short})."
                )
                if (validation.isLikelyTruncated) {
                    appendLog(LogStream.STDERR, "WARNING: ${validation.truncationDetail}")
                }
            }.onFailure { err ->
                appendLog(LogStream.STDERR, "Startup load warning: ${err.message ?: err.javaClass.simpleName}")
            }
            if (autoProbeOnInit) {
                delay(250)
                ensureRootGranted(showToast = false)
            }
        }
    }

    fun dismissCrashReport() {
        viewModelScope.launch {
            repo.clearCrashReport()
            _uiState.update { it.copy(lastCrashReport = null) }
        }
    }

    fun selectTab(tab: AppTab) {
        _uiState.update { it.copy(activeTab = tab) }
        if (tab == AppTab.SCREEN && _uiState.value.rootInfo.isGranted) {
            refreshCaptures()
        } else if (tab == AppTab.USERS && _uiState.value.rootInfo.isGranted) {
            refreshExtraUsers(silent = true)
        }
    }

    // ---- Extra Users Management (SMB + All Port 8080 Web Backends) ----

    fun refreshExtraUsers(silent: Boolean = false) {
        if (!_uiState.value.rootInfo.isGranted) {
            if (!silent) showMessage("Grant root access to manage extra users")
            return
        }
        val seq = usersRefreshSeq.incrementAndGet()
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingExtraUsers = true, extraUsersError = if (silent) it.extraUsersError else null) }
            try {
                rootEngine.listExtraUsers(_uiState.value.termuxPrefix)
                    .onSuccess { snapshot ->
                        if (usersRefreshSeq.get() == seq) {
                            _uiState.update {
                                it.copy(
                                    extraUsers = snapshot,
                                    extraUsersError = null,
                                )
                            }
                            if (!silent) {
                                showMessage("Loaded ${snapshot.users.size} extra user${if (snapshot.users.size == 1) "" else "s"}")
                            }
                        }
                    }
                    .onFailure { err ->
                        val msg = err.message ?: "Failed to load extra users."
                        if (usersRefreshSeq.get() == seq) {
                            _uiState.update { it.copy(extraUsersError = msg) }
                            if (!silent) showMessage(msg)
                        }
                    }
            } finally {
                if (usersRefreshSeq.get() == seq) {
                    _uiState.update { it.copy(isLoadingExtraUsers = false) }
                }
            }
        }
    }

    fun saveExtraUser(
        request: UserSaveRequest,
        onResult: (error: String?) -> Unit = {},
    ) {
        val validation = request.validationError()
        if (validation != null) {
            onResult(validation)
            return
        }
        if (!_uiState.value.rootInfo.isGranted) {
            onResult("Grant root access to save users.")
            return
        }
        if (_uiState.value.isSavingExtraUser) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSavingExtraUser = true, extraUsersError = null) }
            try {
                rootEngine.saveExtraUser(request, _uiState.value.termuxPrefix)
                    .onSuccess { warning ->
                        val label = if (request.isNew) "Added ${request.name.trim()}" else "Updated ${request.name.trim()}"
                        val msg = if (warning.isNotBlank()) "$label — $warning" else "$label (SMB & web synced)"
                        appendLog(LogStream.SYSTEM, msg)
                        showMessage(msg)
                        onResult(null)
                        refreshExtraUsers(silent = true)
                    }
                    .onFailure { err ->
                        val msg = err.message ?: "Could not save user."
                        appendLog(LogStream.STDERR, "User save failed (${request.name.trim()}): $msg")
                        onResult(msg)
                    }
            } finally {
                _uiState.update { it.copy(isSavingExtraUser = false) }
            }
        }
    }

    fun toggleExtraUser(name: String, disabled: Boolean) {
        val clean = name.trim()
        if (clean.isEmpty() || !_uiState.value.rootInfo.isGranted) return
        if (clean in _uiState.value.extraUserBusyNames) return
        viewModelScope.launch {
            _uiState.update { it.copy(extraUserBusyNames = it.extraUserBusyNames + clean) }
            try {
                rootEngine.toggleExtraUser(clean, disabled, _uiState.value.termuxPrefix)
                    .onSuccess { warning ->
                        val verb = if (disabled) "Disabled" else "Enabled"
                        val msg = if (warning.isNotBlank()) "$verb $clean — $warning" else "$verb $clean"
                        appendLog(LogStream.SYSTEM, msg)
                        showMessage(msg)
                        refreshExtraUsers(silent = true)
                    }
                    .onFailure { err ->
                        val msg = err.message ?: "Could not update $clean."
                        appendLog(LogStream.STDERR, "User toggle failed ($clean): $msg")
                        showMessage(msg)
                    }
            } finally {
                _uiState.update { it.copy(extraUserBusyNames = it.extraUserBusyNames - clean) }
            }
        }
    }

    fun requestDeleteExtraUser(name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        _uiState.update {
            it.copy(
                pendingConfirmation = PendingConfirmation(
                    title = "Remove $clean?",
                    message = "Removes $clean's Samba account, shares, and web login across port 8080 backends. Your files stay untouched.",
                    confirmLabel = "Remove",
                    isDestructive = true,
                    onConfirm = { deleteExtraUser(clean) },
                )
            )
        }
    }

    fun deleteExtraUser(name: String) {
        val clean = name.trim()
        if (clean.isEmpty() || !_uiState.value.rootInfo.isGranted) return
        if (clean in _uiState.value.extraUserBusyNames) return
        viewModelScope.launch {
            _uiState.update { it.copy(extraUserBusyNames = it.extraUserBusyNames + clean) }
            try {
                rootEngine.deleteExtraUser(clean, _uiState.value.termuxPrefix)
                    .onSuccess { warning ->
                        val msg = if (warning.isNotBlank()) "Removed $clean — $warning" else "Removed $clean"
                        appendLog(LogStream.SYSTEM, msg)
                        showMessage(msg)
                        refreshExtraUsers(silent = true)
                    }
                    .onFailure { err ->
                        val msg = err.message ?: "Could not remove $clean."
                        appendLog(LogStream.STDERR, "User delete failed ($clean): $msg")
                        showMessage(msg)
                    }
            } finally {
                _uiState.update { it.copy(extraUserBusyNames = it.extraUserBusyNames - clean) }
            }
        }
    }

    fun browseFolders(path: String) {
        if (!_uiState.value.rootInfo.isGranted) return
        val seq = folderBrowseSeq.incrementAndGet()
        viewModelScope.launch {
            _uiState.update { it.copy(isBrowsingFolders = true) }
            try {
                rootEngine.browseStorageFolders(path, _uiState.value.termuxPrefix)
                    .onSuccess { listing ->
                        if (folderBrowseSeq.get() == seq) {
                            _uiState.update { it.copy(folderListing = listing) }
                        }
                    }
                    .onFailure { err ->
                        if (folderBrowseSeq.get() == seq) {
                            _uiState.update {
                                it.copy(folderListing = FolderListing(path = path, dirs = emptyList(), error = err.message ?: "Could not read folders"))
                            }
                        }
                    }
            } finally {
                if (folderBrowseSeq.get() == seq) {
                    _uiState.update { it.copy(isBrowsingFolders = false) }
                }
            }
        }
    }

    fun syncExtraUsersWeb() {
        if (!_uiState.value.rootInfo.isGranted || _uiState.value.isSyncingExtraUsersWeb) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncingExtraUsersWeb = true) }
            try {
                rootEngine.syncExtraUsersWeb(_uiState.value.termuxPrefix)
                    .onSuccess { msg ->
                        appendLog(LogStream.SYSTEM, "Web login sync: $msg")
                        showMessage(msg)
                        refreshExtraUsers(silent = true)
                    }
                    .onFailure { err ->
                        val msg = err.message ?: "Web sync failed."
                        appendLog(LogStream.STDERR, "Web login sync failed: $msg")
                        showMessage(msg)
                    }
            } finally {
                _uiState.update { it.copy(isSyncingExtraUsersWeb = false) }
            }
        }
    }

    // ---- Scrcpy Wireless Screen Mirroring Configurator & Captures ----

    fun selectScreenSubTab(subTab: ScreenMirrorSubTab) {
        _uiState.update { it.copy(screenSubTab = subTab) }
        if (subTab == ScreenMirrorSubTab.RECORDINGS && _uiState.value.rootInfo.isGranted) {
            refreshCaptures()
        }
    }

    fun updateScreenConfig(transform: (ScreenConfig) -> ScreenConfig) {
        val sdk = _uiState.value.telemetry.androidSdk.takeIf { it > 0 } ?: android.os.Build.VERSION.SDK_INT
        val prev = _uiState.value.screenConfig
        val candidate = transform(prev)
        if (candidate.source == VideoSource.CAMERA && sdk < 31) {
            showMessage("Camera source requires Android 12+ (API 31). Device is API $sdk.")
            return
        }
        val sysChanged = candidate.showTouches != prev.showTouches || candidate.stayAwake != prev.stayAwake
        repo.saveScreenConfig(candidate)
        _uiState.update { it.copy(screenConfig = candidate) }
        if (_uiState.value.rootInfo.isGranted) {
            syncScreenConfig(showToastOnSuccess = false, applySystemToggles = sysChanged, debounceMs = 120L)
        }
    }

    fun applyScreenPreset(preset: ScreenPreset) {
        updateScreenConfig { preset.applyTo(it) }
    }

    fun syncScreenConfig(
        showToastOnSuccess: Boolean = true,
        applySystemToggles: Boolean = true,
        debounceMs: Long = 0L,
    ) {
        val state = _uiState.value
        if (!state.rootInfo.isGranted) {
            if (showToastOnSuccess) showMessage("Grant root access to sync mirror config")
            return
        }
        if (applySystemToggles) pendingSysToggleSync = true
        screenConfigSyncJob?.cancel()
        val seq = screenSyncSeq.incrementAndGet()
        screenConfigSyncJob = viewModelScope.launch {
            if (debounceMs > 0L) delay(debounceMs)
            _uiState.update { it.copy(isSyncingScreenConfig = true) }
            try {
                val cfg = _uiState.value.screenConfig
                val shouldApplySys = applySystemToggles || pendingSysToggleSync
                pendingSysToggleSync = false
                rootEngine.syncScreenConfig(cfg, _uiState.value.termuxPrefix, applySystemToggles = shouldApplySys)
                    .onSuccess { msg ->
                        appendLog(LogStream.SYSTEM, "Screen config synced: ${cfg.source.label}, ${cfg.maxSize.label}, ${cfg.fps.label}, ${cfg.bitrate.label}, ${cfg.codec.label}")
                        if (showToastOnSuccess) showMessage("Screen config synced ($msg)")
                    }
                    .onFailure { err ->
                        appendLog(LogStream.STDERR, "Screen config sync warning: ${err.message}")
                        if (showToastOnSuccess) showMessage("Sync failed: ${err.message}")
                    }
            } finally {
                if (screenSyncSeq.get() == seq) {
                    _uiState.update { it.copy(isSyncingScreenConfig = false) }
                }
            }
        }
    }

    fun refreshCaptures(userInitiated: Boolean = false) {
        if (!_uiState.value.rootInfo.isGranted) {
            if (userInitiated) showMessage("Grant root access to load captures")
            return
        }
        val seq = captureRefreshSeq.incrementAndGet()
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshingCaptures = true) }
            try {
                val items = rootEngine.listScreenCaptures(_uiState.value.termuxPrefix)
                if (captureRefreshSeq.get() == seq) {
                    _uiState.update { it.copy(captures = items) }
                    if (userInitiated) {
                        showMessage("Found ${items.size} capture${if (items.size == 1) "" else "s"}")
                    }
                }
            } catch (t: Throwable) {
                if (userInitiated) showMessage("Could not list captures: ${t.message}")
            } finally {
                if (captureRefreshSeq.get() == seq) {
                    _uiState.update { it.copy(isRefreshingCaptures = false) }
                }
            }
        }
    }

    fun captureSnapshot() {
        if (!_uiState.value.rootInfo.isGranted || _uiState.value.isCapturingMedia) return
        viewModelScope.launch {
            _uiState.update { it.copy(isCapturingMedia = true) }
            try {
                val res = withTimeoutOrNull(25_000L) {
                    rootEngine.captureScreenSnapshot()
                } ?: Result.failure(IllegalStateException("Snapshot timed out"))
                res
                    .onSuccess { path ->
                        appendLog(LogStream.SYSTEM, "Saved screen snapshot: $path")
                        showMessage("Snapshot saved: ${java.io.File(path).name}")
                        val items = runCatching {
                            rootEngine.listScreenCaptures(_uiState.value.termuxPrefix)
                        }.getOrDefault(_uiState.value.captures)
                        _uiState.update { it.copy(captures = items) }
                    }
                    .onFailure { err ->
                        appendLog(LogStream.STDERR, "Snapshot failed: ${err.message}")
                        showMessage("Snapshot failed: ${err.message}")
                    }
            } catch (t: Throwable) {
                appendLog(LogStream.STDERR, "Snapshot failed: ${t.message}")
                showMessage("Snapshot failed: ${t.message}")
            } finally {
                _uiState.update { it.copy(isCapturingMedia = false) }
            }
        }
    }

    fun recordClip(seconds: Int = 15) {
        if (!_uiState.value.rootInfo.isGranted || _uiState.value.isCapturingMedia) return
        viewModelScope.launch {
            _uiState.update { it.copy(isCapturingMedia = true) }
            try {
                showMessage("Recording ${seconds}s clip…")
                appendLog(LogStream.SYSTEM, "Recording ${seconds}s MP4 clip via screenrecord...")
                val timeoutMs = (seconds * 1000L) + 20_000L
                val res = withTimeoutOrNull(timeoutMs) {
                    rootEngine.recordScreenClip(seconds, _uiState.value.screenConfig)
                } ?: Result.failure(IllegalStateException("Recording timed out"))
                res
                    .onSuccess { path ->
                        appendLog(LogStream.SYSTEM, "Saved screen recording: $path")
                        showMessage("Saved ${java.io.File(path).name}")
                        val items = runCatching {
                            rootEngine.listScreenCaptures(_uiState.value.termuxPrefix)
                        }.getOrDefault(_uiState.value.captures)
                        _uiState.update { it.copy(captures = items) }
                    }
                    .onFailure { err ->
                        appendLog(LogStream.STDERR, "Recording failed: ${err.message}")
                        showMessage("Recording failed: ${err.message}")
                    }
            } catch (t: Throwable) {
                appendLog(LogStream.STDERR, "Recording failed: ${t.message}")
                showMessage("Recording failed: ${t.message}")
            } finally {
                _uiState.update { it.copy(isCapturingMedia = false) }
            }
        }
    }

    fun deleteCapture(item: CaptureItem) {
        viewModelScope.launch {
            rootEngine.deleteScreenCapture(item.path)
                .onSuccess {
                    appendLog(LogStream.SYSTEM, "Deleted capture: ${item.name}")
                    showMessage("Deleted ${item.name}")
                    val items = rootEngine.listScreenCaptures(_uiState.value.termuxPrefix)
                    _uiState.update { it.copy(captures = items) }
                }
                .onFailure { err ->
                    showMessage("Delete failed: ${err.message}")
                }
        }
    }

    fun runMirrorDiagnostics() {
        if (_uiState.value.isRunningMirrorDiagnostics) return
        viewModelScope.launch {
            if (!_uiState.value.rootInfo.isGranted && !ensureRootGranted(showToast = true)) {
                return@launch
            }
            _uiState.update { it.copy(isRunningMirrorDiagnostics = true) }
            try {
                val apkPath = getApplication<Application>().applicationInfo?.sourceDir.orEmpty()
                val diag = runCatching {
                    withTimeoutOrNull(25_000L) {
                        rootEngine.probeMirrorDiagnostics(_uiState.value.termuxPrefix, apkPath)
                    } ?: MirrorDiagnostics(
                        checkedAtMs = System.currentTimeMillis(),
                        errorMessage = "Mirror probe timed out",
                    )
                }.getOrElse { err ->
                    MirrorDiagnostics(
                        checkedAtMs = System.currentTimeMillis(),
                        errorMessage = err.message ?: err.javaClass.simpleName,
                    )
                }
                _uiState.update { it.copy(mirrorDiagnostics = diag) }
                if (diag.agentReachable) {
                    val hwCount = diag.encoders.count { it.hardware }
                    appendLog(
                        LogStream.SYSTEM,
                        "Mirror probe OK: abi=${diag.abi}, SC=${diag.scApiAvailable}, DM=${diag.dmApiAvailable}, hwEnc=$hwCount, adb5555=${diag.adbTcpListening}, ffmpeg=${diag.ffmpegInstalled}",
                    )
                    showMessage("Mirror diagnostics ready ($hwCount HW encoder${if (hwCount == 1) "" else "s"})")
                } else {
                    appendLog(LogStream.STDERR, "Mirror probe warning: ${diag.errorMessage}")
                    showMessage("Agent probe failed — see Mirror Diagnostics")
                }
            } finally {
                _uiState.update { it.copy(isRunningMirrorDiagnostics = false) }
            }
        }
    }

    fun toggleAdbTcp(enable: Boolean? = null) {
        if (_uiState.value.isTogglingAdbTcp) return
        viewModelScope.launch {
            if (!_uiState.value.rootInfo.isGranted && !ensureRootGranted(showToast = true)) {
                return@launch
            }
            val currentUp = _uiState.value.mirrorDiagnostics?.adbTcpListening == true
            val target = enable ?: !currentUp
            _uiState.update { it.copy(isTogglingAdbTcp = true) }
            try {
                val res = withTimeoutOrNull(20_000L) {
                    rootEngine.setAdbTcpEnabled(target, 5555)
                } ?: Result.failure(IllegalStateException("ADB TCP toggle timed out"))
                res
                    .onSuccess { listening ->
                        _uiState.update { state ->
                            val prevDiag = state.mirrorDiagnostics ?: MirrorDiagnostics(checkedAtMs = System.currentTimeMillis())
                            state.copy(
                                mirrorDiagnostics = prevDiag.copy(
                                    checkedAtMs = System.currentTimeMillis(),
                                    adbTcpListening = listening,
                                ),
                            )
                        }
                        appendLog(
                            LogStream.SYSTEM,
                            if (listening) "ADB over TCP (:5555) is now LISTENING" else "ADB over TCP (:5555) stopped (USB-only)",
                        )
                        showMessage(if (listening) "ADB TCP :5555 enabled" else "ADB TCP :5555 disabled")
                    }
                    .onFailure { err ->
                        appendLog(LogStream.STDERR, "ADB TCP toggle failed: ${err.message}")
                        showMessage("ADB TCP failed: ${err.message}")
                    }
            } catch (t: Throwable) {
                appendLog(LogStream.STDERR, "ADB TCP toggle failed: ${t.message}")
                showMessage("ADB TCP failed: ${t.message}")
            } finally {
                _uiState.update { it.copy(isTogglingAdbTcp = false) }
            }
        }
    }

    fun toggleTheme() {
        val current = _uiState.value.appearance
        val nextMode = if (current.isDark) AppThemeMode.LIGHT else AppThemeMode.DARK
        val next = current.copy(themeMode = nextMode)
        repo.appearance = next
        _uiState.update { it.copy(darkTheme = next.isDark, appearance = next) }
    }

    fun openAppearanceSheet(show: Boolean) {
        _uiState.update { it.copy(showAppearanceSheet = show) }
    }

    fun updateAppearance(transform: (AppAppearance) -> AppAppearance) {
        val next = transform(_uiState.value.appearance)
        repo.appearance = next
        _uiState.update { it.copy(darkTheme = next.isDark, appearance = next) }
    }

    fun resetAppearance() {
        val defaults = AppAppearance()
        repo.appearance = defaults
        _uiState.update { it.copy(darkTheme = defaults.isDark, appearance = defaults) }
        showMessage("Appearance reset to defaults")
    }

    fun toggleAutoOpenConsole() {
        _uiState.update { it.copy(autoOpenConsole = !it.autoOpenConsole) }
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
        userSelectedTarget = true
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
        val trimmed = newPrefix.trim()
        if (trimmed.isEmpty()) {
            showMessage("Runtime PREFIX cannot be empty")
            return
        }
        repo.termuxPrefix = trimmed
        val clean = repo.termuxPrefix
        val standalone = repo.isStandaloneMode(clean)
        val wasGranted = _uiState.value.rootInfo.isGranted
        userSelectedTarget = false
        _uiState.update {
            it.copy(
                termuxPrefix = clean,
                showPrefixDialog = false,
                lastDeployError = null,
                telemetry = DeviceTelemetry(),
                rootInfo = it.rootInfo.copy(
                    runtimeMode = repo.runtimeModeFor(clean),
                    termuxInstalled = false,
                    termuxBashAvailable = false,
                    standalonePackagesReady = false,
                    termuxScriptInstalled = false,
                    termuxScriptVersion = "",
                    termuxScriptRev = 0,
                ),
            )
        }
        showMessage(
            if (standalone) "Runtime switched to Standalone Engine (No Termux)"
            else "Runtime switched to Termux ($clean)"
        )
        if (wasGranted) {
            if (_uiState.value.autoStartOnBoot) {
                viewModelScope.launch {
                    runCatching { rootEngine.syncBootAutostart(true, clean) }
                }
            }
            requestRootAndRefresh()
        }
    }

    fun setupStandaloneRuntime(startServerAfter: Boolean = false) {
        if (_uiState.value.isBootstrappingRuntime || _uiState.value.isDeploying) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isBootstrappingRuntime = true,
                    runtimeSetupStatus = "Checking root access…",
                    lastDeployError = null,
                )
            }
            var ready = false
            try {
                if (!_uiState.value.rootInfo.isGranted && !ensureRootGranted(showToast = false)) {
                    _uiState.update {
                        it.copy(lastDeployError = "Root access was denied or unavailable. Grant root in Magisk/KernelSU/APatch and try again.")
                    }
                    showMessage("Root access required")
                    return@launch
                }
                if (!_uiState.value.isStandaloneMode) {
                    repo.termuxPrefix = ScriptRepository.DEFAULT_STANDALONE_PREFIX
                    _uiState.update { it.copy(termuxPrefix = repo.termuxPrefix) }
                }
                val bootRes = ensureStandaloneBootstrappedInternal(forceDeploy = true)
                bootRes.onSuccess {
                    ready = true
                    if (_uiState.value.autoStartOnBoot) {
                        rootEngine.syncBootAutostart(true, _uiState.value.termuxPrefix)
                    }
                    showMessage("Standalone runtime ready (${RootInfo.BUNDLED_SCRIPT_VERSION})")
                }.onFailure { err ->
                    val detail = err.message?.takeIf { it.isNotBlank() } ?: "Standalone setup failed."
                    appendLog(LogStream.STDERR, "Standalone setup failed: $detail")
                    _uiState.update { it.copy(lastDeployError = detail) }
                    showMessage("Standalone setup failed")
                }
            } finally {
                _uiState.update {
                    it.copy(
                        isBootstrappingRuntime = false,
                        runtimeSetupStatus = "",
                    )
                }
            }
            if (ready && startServerAfter) {
                executeScriptArgs("Start All", listOf("start", "all"))
            }
        }
    }

    private suspend fun ensureStandaloneBootstrappedInternal(forceDeploy: Boolean = false): Result<Unit> {
        val prefix = _uiState.value.termuxPrefix
        if (!repo.isStandaloneMode(prefix)) return Result.success(Unit)
        val currentInfo = _uiState.value.rootInfo
        if (!currentInfo.isStandaloneReady) {
            _uiState.update { it.copy(runtimeSetupStatus = "Staging bundled Alpine rootfs…") }
            val staged = repo.stageBundledAlpineArchive()
            val (archiveFile, arch) = staged.getOrElse { return Result.failure(it) }
            _uiState.update { it.copy(runtimeSetupStatus = "Bootstrapping Alpine ($arch) & installing Samba/Python…") }
            appendLog(LogStream.SYSTEM, "Setting up Standalone Alpine ($arch) runtime at $prefix…")
            val res = withTimeoutOrNull(420_000L) {
                rootEngine.bootstrapStandaloneRuntime(archiveFile, arch, prefix) { line ->
                    if (line.isNotBlank()) {
                        _uiState.update { it.copy(runtimeSetupStatus = line.take(80)) }
                        enqueueLog(LogStream.SYSTEM, line)
                    }
                }
            } ?: Result.failure(IllegalStateException("Standalone setup timed out. Check internet connection and retry."))
            flushLogsNow()
            if (res.isFailure) {
                return Result.failure(res.exceptionOrNull() ?: IllegalStateException("Standalone setup failed"))
            }
            res.onSuccess { msg -> appendLog(LogStream.SYSTEM, msg) }
        }

        val info = runCatching {
            rootEngine.requestRootAndProbe(prefix, forceRetry = false)
        }.getOrNull()
        if (info != null) {
            _uiState.update { it.copy(rootInfo = info) }
        }
        val effectiveInfo = info ?: _uiState.value.rootInfo
        if (forceDeploy || !effectiveInfo.termuxScriptInstalled || effectiveInfo.isTermuxOutdated) {
            _uiState.update { it.copy(runtimeSetupStatus = "Deploying ${RootInfo.BUNDLED_SCRIPT_VERSION} script…") }
            val content = _uiState.value.editorScript.ifBlank { repo.loadOrSeedActiveScript() }
            val file = repo.saveActiveScript(content)
            val dep = withTimeoutOrNull(55_000L) {
                rootEngine.deployScriptToTermux(file, prefix)
            } ?: Result.failure(IllegalStateException("Script deploy timed out after 55s"))
            if (dep.isFailure) {
                return Result.failure(dep.exceptionOrNull() ?: IllegalStateException("Script deploy failed"))
            }
            dep.onSuccess { msg -> appendLog(LogStream.SYSTEM, msg) }
            val refreshed = runCatching {
                rootEngine.requestRootAndProbe(prefix, forceRetry = false)
            }.getOrNull()
            if (refreshed != null) {
                _uiState.update {
                    it.copy(
                        rootInfo = refreshed,
                        executionTarget = ExecutionTarget.TERMUX_BIN,
                    )
                }
            }
        }
        val telemetry = runCatching {
            rootEngine.probeTelemetry(_uiState.value.savedConfig, prefix)
        }.getOrNull()
        if (telemetry != null) {
            _uiState.update { it.copy(telemetry = telemetry) }
        }
        return Result.success(Unit)
    }

    fun toggleAutoStartOnBoot(enable: Boolean? = null) {
        val target = enable ?: !_uiState.value.autoStartOnBoot
        if (_uiState.value.isSyncingAutostart) return
        repo.autoStartOnBoot = target
        _uiState.update { it.copy(autoStartOnBoot = target, isSyncingAutostart = true) }
        viewModelScope.launch {
            try {
                if (_uiState.value.rootInfo.isGranted) {
                    val res = withTimeoutOrNull(15_000L) {
                        rootEngine.syncBootAutostart(target, _uiState.value.termuxPrefix)
                    } ?: Result.failure(IllegalStateException("Autostart sync timed out"))
                    res.onSuccess {
                        appendLog(
                            LogStream.SYSTEM,
                            if (target) "Boot Auto-Start ENABLED (App Receiver + Magisk/KernelSU service.d)"
                            else "Boot Auto-Start DISABLED",
                        )
                        val telemetry = runCatching {
                            rootEngine.probeTelemetry(_uiState.value.savedConfig, _uiState.value.termuxPrefix)
                        }.getOrNull()
                        if (telemetry != null) {
                            _uiState.update { it.copy(telemetry = telemetry) }
                        }
                    }.onFailure { err ->
                        appendLog(LogStream.STDERR, "Autostart sync warning: ${err.message}")
                    }
                }
                showMessage(
                    if (target) "Boot Auto-Start enabled"
                    else "Boot Auto-Start disabled"
                )
            } finally {
                _uiState.update { it.copy(isSyncingAutostart = false) }
            }
        }
    }

    fun requestRootAndRefresh() {
        viewModelScope.launch {
            ensureRootGranted(showToast = true)
        }
    }

    private suspend fun ensureRootGranted(showToast: Boolean = true): Boolean {
        _uiState.update {
            it.copy(
                rootInfo = it.rootInfo.copy(status = RootStatus.CHECKING, errorMessage = ""),
                isRefreshingTelemetry = true,
            )
        }
        return try {
            appendLog(LogStream.SYSTEM, "Requesting superuser shell via libsu (FLAG_MOUNT_MASTER)...")
            val info = runCatching {
                rootEngine.requestRootAndProbe(_uiState.value.termuxPrefix, forceRetry = true)
            }.getOrElse { err ->
                RootInfo(
                    status = RootStatus.UNAVAILABLE,
                    errorMessage = err.message ?: err.javaClass.simpleName,
                    lastCheckedMs = System.currentTimeMillis(),
                )
            }

            _uiState.update { current ->
                val target = if (!userSelectedTarget) {
                    if (info.termuxScriptInstalled) ExecutionTarget.TERMUX_BIN else ExecutionTarget.STAGED_SCRIPT
                } else {
                    current.executionTarget
                }
                current.copy(
                    rootInfo = info,
                    executionTarget = target,
                )
            }

            if (info.isGranted) {
                appendLog(
                    LogStream.SYSTEM,
                    "Root granted: ${info.uidLine} • ${info.suManager} • SELinux: ${info.selinux}"
                )
                val current = _uiState.value
                if (info.termuxScriptInstalled && current.validation.isLikelyTruncated && !current.hasUnsavedEditorChanges) {
                    pullScriptFromTermuxInternal(silentToast = true)
                }
                val telemetry = runCatching {
                    rootEngine.probeTelemetry(_uiState.value.savedConfig, _uiState.value.termuxPrefix)
                }.getOrDefault(DeviceTelemetry(lastUpdatedMs = System.currentTimeMillis()))
                _uiState.update { it.copy(telemetry = telemetry) }
                refreshExtraUsers(silent = true)
                if (showToast) showMessage("Root granted (${info.suManager})")
                true
            } else {
                appendLog(LogStream.STDERR, "Root check failed: ${info.errorMessage}")
                if (showToast) showMessage("Root access not granted")
                false
            }
        } finally {
            _uiState.update { it.copy(isRefreshingTelemetry = false) }
        }
    }

    fun refreshTelemetry() {
        if (!_uiState.value.rootInfo.isGranted) {
            requestRootAndRefresh()
            return
        }
        viewModelScope.launch {
            refreshTelemetryInternal(showSpinner = true)
        }
    }

    fun setControlScreenVisible(visible: Boolean) {
        if (!visible || !autoProbeOnInit) {
            telemetryPollingJob?.cancel()
            telemetryPollingJob = null
            return
        }
        if (telemetryPollingJob?.isActive == true) return
        telemetryPollingJob = viewModelScope.launch {
            while (isActive) {
                delay(15_000)
                val s = _uiState.value
                if (s.rootInfo.isGranted && s.activeTab == AppTab.CONTROL &&
                    s.activeJob?.isRunning != true && !s.isRefreshingTelemetry
                ) {
                    refreshTelemetryInternal(showSpinner = false)
                }
            }
        }
    }

    private fun applyLocalAppWakeLock(enable: Boolean, ipHint: String = "LAN"): Boolean {
        var appHeld = false
        runCatching {
            if (enable) {
                val wl = appWakeLock ?: powerManager?.newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK,
                    "RootSMB:ServerWakeLock",
                )?.also {
                    it.setReferenceCounted(false)
                    appWakeLock = it
                }
                if (wl != null && !wl.isHeld) {
                    wl.acquire(12L * 60L * 60L * 1000L)
                }
                appHeld = wl?.isHeld == true
            } else {
                if (appWakeLock?.isHeld == true) {
                    appWakeLock?.release()
                }
                appHeld = false
            }
        }.onFailure { err ->
            appendLog(LogStream.STDERR, "App wake lock warning: ${err.message ?: err.javaClass.simpleName}")
        }
        if (enable) {
            RootSmbKeepAliveService.acquireServiceWakeLock(
                getApplication(),
                "Keep-alive & wake lock active ($ipHint)",
            )
        } else {
            RootSmbKeepAliveService.releaseServiceWakeLock(getApplication())
        }
        return appHeld || RootSmbKeepAliveService.isServiceWakeLockHeld()
    }

    private suspend fun refreshTelemetryInternal(showSpinner: Boolean) {
        if (showSpinner) {
            _uiState.update { it.copy(isRefreshingTelemetry = true) }
        }
        var telemetry = runCatching {
            rootEngine.probeTelemetry(_uiState.value.savedConfig, _uiState.value.termuxPrefix)
        }.getOrNull()

        // Honor newer wake-lock changes made from the :8081 admin page or CLI.
        val wantParts = telemetry?.wakeLockWant?.trim()?.split(Regex("\\s+")).orEmpty()
        val wantVal = wantParts.getOrNull(0)
        val wantTs = wantParts.getOrNull(1)?.toLongOrNull() ?: 0L
        if (telemetry != null && (wantVal == "0" || wantVal == "1") && wantTs > lastWakeLockActionMs) {
            lastWakeLockActionMs = wantTs
            val wantOn = wantVal == "1"
            val currentlyOn = (appWakeLock?.isHeld == true) || RootSmbKeepAliveService.isServiceWakeLockHeld()
            if (wantOn != currentlyOn) {
                val ip = telemetry.ipAddress.ifBlank { "LAN" }
                applyLocalAppWakeLock(wantOn, ip)
                if (!wantOn && !telemetry.services.any { it.running }) {
                    RootSmbKeepAliveService.stopKeepAlive(getApplication())
                }
                telemetry = telemetry.copy(
                    wakeLockAppHeld = wantOn && ((appWakeLock?.isHeld == true) || RootSmbKeepAliveService.isServiceWakeLockHeld()),
                    wakeLockHeld = telemetry.wakeLockKernelHeld || telemetry.wakeLockTermuxHeld || (wantOn && ((appWakeLock?.isHeld == true) || RootSmbKeepAliveService.isServiceWakeLockHeld())),
                )
            }
        }

        val effectiveAppHeld = (appWakeLock?.isHeld == true) || RootSmbKeepAliveService.isServiceWakeLockHeld()
        _uiState.update {
            val nextTelemetry = telemetry ?: it.telemetry
            it.copy(
                telemetry = nextTelemetry,
                appWakeLockHeld = effectiveAppHeld,
                isRefreshingTelemetry = if (showSpinner) false else it.isRefreshingTelemetry,
            )
        }
    }

    fun toggleWakeLock(enable: Boolean? = null) {
        val currentState = _uiState.value
        val currentlyHeld = currentState.appWakeLockHeld || currentState.telemetry.wakeLockHeld
        val target = enable ?: !currentlyHeld
        if (currentState.isTogglingWakeLock) return

        viewModelScope.launch {
            _uiState.update { it.copy(isTogglingWakeLock = true) }
            try {
                lastWakeLockActionMs = System.currentTimeMillis()
                val ipHint = currentState.telemetry.ipAddress.ifBlank { "LAN" }
                val appHeld = applyLocalAppWakeLock(target, ipHint)
                if (!target && !currentState.telemetry.services.any { it.running }) {
                    RootSmbKeepAliveService.stopKeepAlive(getApplication())
                }

                var kernelOk = false
                var kernelUnavailable = false
                var rootDiag = ""
                if (currentState.rootInfo.isGranted) {
                    val wlRes = withTimeoutOrNull(15_000L) {
                        rootEngine.setWakeLock(target, currentState.termuxPrefix)
                    } ?: Result.failure(IllegalStateException("Wake lock command timed out"))
                    wlRes
                        .onSuccess { diag ->
                            rootDiag = diag
                            kernelUnavailable = diag.contains("kernel=unavailable")
                            kernelOk = if (target) {
                                diag.contains("kernel=held")
                            } else {
                                diag.contains("kernel=released") && !diag.contains("kernel=still_held")
                            }
                            appendLog(LogStream.SYSTEM, "Wake lock ${if (target) "ON" else "OFF"} request (app=$appHeld, $diag)")
                        }
                        .onFailure { err ->
                            appendLog(LogStream.STDERR, "Kernel wake lock warning: ${err.message}")
                        }
                    delay(150L)
                    val telemetry = runCatching {
                        withTimeoutOrNull(10_000L) {
                            rootEngine.probeTelemetry(_uiState.value.savedConfig, _uiState.value.termuxPrefix)
                        }
                    }.getOrNull() ?: _uiState.value.telemetry
                    val finalAppHeld = (appWakeLock?.isHeld == true) || RootSmbKeepAliveService.isServiceWakeLockHeld()
                    val effectiveTelemetry = if (!target && !finalAppHeld) {
                        val remainingSources = telemetry.wakeLockDetail
                            .split("•", "+", ",")
                            .map { it.trim() }
                            .filter { it.isNotEmpty() && !it.equals("App", ignoreCase = true) }
                        telemetry.copy(
                            wakeLockAppHeld = false,
                            wakeLockHeld = telemetry.wakeLockKernelHeld || telemetry.wakeLockTermuxHeld,
                            wakeLockDetail = remainingSources.joinToString(" • "),
                        )
                    } else {
                        telemetry.copy(
                            wakeLockAppHeld = telemetry.wakeLockAppHeld || finalAppHeld,
                            wakeLockHeld = telemetry.wakeLockKernelHeld || telemetry.wakeLockTermuxHeld || telemetry.wakeLockAppHeld || finalAppHeld,
                        )
                    }
                    _uiState.update {
                        it.copy(
                            appWakeLockHeld = finalAppHeld,
                            keepAliveActive = target || it.telemetry.services.any { s -> s.running },
                            telemetry = effectiveTelemetry,
                        )
                    }
                } else {
                    appendLog(LogStream.SYSTEM, "App partial wake lock ${if (appHeld) "HELD" else "RELEASED"} (grant root to also lock kernel)")
                    _uiState.update { it.copy(appWakeLockHeld = appHeld) }
                }

                val st = _uiState.value
                val finalKernelHeld = st.telemetry.wakeLockKernelHeld || (target && kernelOk)
                val finalApp = st.appWakeLockHeld
                val stillHeldAfterRelease = !target && (finalApp || st.telemetry.wakeLockHeld)
                val msg = when {
                    target && finalApp && finalKernelHeld -> "Wake lock held (App + Kernel)"
                    target && finalKernelHeld -> "Kernel wake lock held"
                    target && finalApp && currentState.rootInfo.isGranted && kernelUnavailable -> "App lock held (kernel sysfs unavailable)"
                    target && finalApp && currentState.rootInfo.isGranted && !kernelOk -> "App lock held (kernel lock denied${if (rootDiag.isNotBlank()) ": $rootDiag" else ""})"
                    target && finalApp -> "App wake lock held"
                    target -> "Could not acquire wake lock"
                    !finalApp && !stillHeldAfterRelease -> "Wake lock released"
                    !finalApp -> "App lock released (kernel lock still held)"
                    else -> "Could not release app wake lock"
                }
                showMessage(msg)
            } finally {
                _uiState.update { it.copy(isTogglingWakeLock = false) }
            }
        }
    }

    fun controlService(serviceId: String, stop: Boolean) {
        val actionId = when (serviceId) {
            "smb" -> if (stop) "smb_stop" else "smb_restart"
            "web" -> if (stop) "web_stop" else "web"
            "admin" -> if (stop) "admin_stop" else "admin"
            else -> return
        }
        val action = _uiState.value.actions.firstOrNull { it.id == actionId } ?: return
        runServerAction(action, switchToConsole = false)
    }

    override fun onCleared() {
        super.onCleared()
        telemetryPollingJob?.cancel()
        telemetryPollingJob = null
        logFlusherJob?.cancel()
        logFlusherJob = null
        runningJob?.cancel()
        runningJob = null
        runCatching {
            if (appWakeLock?.isHeld == true) appWakeLock?.release()
        }
        appWakeLock = null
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
        if (_uiState.value.isSavingScript || (deployAfter && _uiState.value.isDeploying)) return
        val errors = _uiState.value.configDraft.validationErrors()
        if (errors.isNotEmpty()) {
            showMessage("Fix ${errors.size} validation error(s) first")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSavingScript = true) }
            val updated: String
            try {
                val base = _uiState.value.editorScript
                updated = ScriptParser.applyConfig(base, _uiState.value.configDraft)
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
                        actions = ScriptParser.actionsForConfig(parsed),
                        validation = validation,
                    )
                }
                appendLog(LogStream.SYSTEM, "Saved config changes to active script (sha256:${validation.sha256Short}).")
            } catch (t: Throwable) {
                appendLog(LogStream.STDERR, "Failed to save config: ${t.message}")
                showMessage("Failed to save config: ${t.message}")
                return@launch
            } finally {
                _uiState.update { it.copy(isSavingScript = false) }
            }

            if (deployAfter) {
                if (!_uiState.value.rootInfo.isGranted && !ensureRootGranted()) {
                    _uiState.update {
                        it.copy(lastDeployError = "Root access was denied or unavailable. Config was saved locally.")
                    }
                    return@launch
                }
                performDeployInternal(contentOverride = updated, isBundledUpdate = false)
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
        if (_uiState.value.isSavingScript) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSavingScript = true) }
            try {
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
                        actions = ScriptParser.actionsForConfig(parsed),
                        validation = validation,
                        snapshots = snaps,
                    )
                }
                appendLog(LogStream.SYSTEM, "Script saved (${validation.lineCount} lines, sha256:${validation.sha256Short}).")
                showMessage("Script saved")
            } catch (t: Throwable) {
                appendLog(LogStream.STDERR, "Save failed: ${t.message}")
                showMessage("Save failed: ${t.message}")
            } finally {
                _uiState.update { it.copy(isSavingScript = false) }
            }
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
        if (_uiState.value.isSavingScript) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSavingScript = true) }
            try {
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
                        actions = ScriptParser.actionsForConfig(parsed),
                        validation = validation,
                        snapshots = snaps,
                        showSnapshotsSheet = false,
                    )
                }
                showMessage("Restored \"${snapshot.label}\"")
            } catch (t: Throwable) {
                showMessage("Restore failed: ${t.message}")
            } finally {
                _uiState.update { it.copy(isSavingScript = false) }
            }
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
                            _uiState.update { it.copy(isSavingScript = true, pendingConfirmation = null) }
                            try {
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
                                        actions = ScriptParser.actionsForConfig(parsed),
                                        validation = validation,
                                        snapshots = snaps,
                                    )
                                }
                                showMessage("Reset to original bundled script (${RootInfo.BUNDLED_SCRIPT_VERSION})")
                            } catch (t: Throwable) {
                                showMessage("Reset failed: ${t.message}")
                            } finally {
                                _uiState.update { it.copy(isSavingScript = false) }
                            }
                        }
                    },
                )
            )
        }
    }

    fun importScriptFromUri(uri: Uri) {
        if (_uiState.value.isImportingScript) return
        viewModelScope.launch {
            _uiState.update { it.copy(isImportingScript = true) }
            try {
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
                                actions = ScriptParser.actionsForConfig(parsed),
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
            } catch (t: Throwable) {
                showMessage("Import failed: ${t.message}")
            } finally {
                _uiState.update { it.copy(isImportingScript = false) }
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
        if (_uiState.value.isCheckingSyntax) return
        viewModelScope.launch {
            _uiState.update { it.copy(isCheckingSyntax = true) }
            val tempFile = repo.syntaxCheckFile
            try {
                tempFile.parentFile?.mkdirs()
                tempFile.writeText(_uiState.value.editorScript, Charsets.UTF_8)
                val (ok, msg) = withTimeoutOrNull(25_000L) {
                    rootEngine.checkScriptSyntax(tempFile, _uiState.value.termuxPrefix)
                } ?: (false to "Syntax check timed out after 25s")
                val validation = ScriptParser.inspectScript(_uiState.value.editorScript, ok, msg)
                _uiState.update { it.copy(validation = validation) }
                appendLog(if (ok) LogStream.SYSTEM else LogStream.STDERR, "Syntax check: $msg")
                showMessage(if (ok) "Syntax OK" else "Syntax errors found")
            } catch (t: Throwable) {
                showMessage("Syntax check failed: ${t.message}")
            } finally {
                _uiState.update { it.copy(isCheckingSyntax = false) }
                runCatching { tempFile.delete() }
            }
        }
    }

    fun deployScriptToTermux() {
        viewModelScope.launch {
            if (!_uiState.value.rootInfo.isGranted && !ensureRootGranted()) {
                return@launch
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
            performDeploy(contentOverride = null, isBundledUpdate = false)
        }
    }

    fun dismissDeployError() {
        _uiState.update { it.copy(lastDeployError = null) }
    }

    /**
     * Always loads the latest bundled assets/smb_script.sh, preserves user config values,
     * snapshots the previous active script, deploys it to Termux, and verifies the live rev.
     */
    fun deployBundledScriptToTermux() {
        if (_uiState.value.isDeploying) return
        viewModelScope.launch {
            _uiState.update { it.copy(isDeploying = true, lastDeployError = null) }
            var handedOffToDeploy = false
            try {
                if (!_uiState.value.rootInfo.isGranted && !ensureRootGranted()) {
                    _uiState.update {
                        it.copy(lastDeployError = "Root access was denied or unavailable. Grant root in Magisk/KernelSU and tap Retry.")
                    }
                    return@launch
                }
                val bundled = repo.loadBundledScript()
                val bundledCheck = ScriptParser.inspectScript(bundled)
                if (bundledCheck.isLikelyTruncated) {
                    val msg = "Bundled script failed integrity check: ${bundledCheck.truncationDetail}"
                    appendLog(LogStream.STDERR, msg)
                    _uiState.update { it.copy(lastDeployError = msg) }
                    return@launch
                }
                val currentActive = _uiState.value.editorScript
                if (currentActive.isNotBlank() && !ScriptParser.inspectScript(currentActive).isLikelyTruncated) {
                    val snaps = repo.saveSnapshot("Before ${RootInfo.BUNDLED_SCRIPT_VERSION} (rev ${RootInfo.BUNDLED_SCRIPT_REV}) update", currentActive)
                    _uiState.update { it.copy(snapshots = snaps) }
                }
                val preservedConfig = _uiState.value.savedConfig
                val upgraded = ScriptParser.applyConfig(bundled, preservedConfig)
                handedOffToDeploy = true
                performDeployInternal(contentOverride = upgraded, isBundledUpdate = true)
            } catch (t: Throwable) {
                val msg = t.message?.takeIf { it.isNotBlank() } ?: "Unexpected error preparing bundled update."
                appendLog(LogStream.STDERR, "Deploy failed: $msg")
                _uiState.update { it.copy(lastDeployError = msg) }
                showMessage("Update failed — see details")
            } finally {
                if (!handedOffToDeploy) {
                    _uiState.update { it.copy(isDeploying = false) }
                }
            }
        }
    }

    private fun performDeploy(contentOverride: String? = null, isBundledUpdate: Boolean = false) {
        if (_uiState.value.isDeploying) return
        viewModelScope.launch {
            performDeployInternal(contentOverride, isBundledUpdate)
        }
    }

    private suspend fun performDeployInternal(contentOverride: String? = null, isBundledUpdate: Boolean = false) {
        _uiState.update { it.copy(isDeploying = true, lastDeployError = null) }
        var deploySucceeded = false
        var deployedContent = ""
        var deployMessage = ""
        try {
            val prefix = _uiState.value.termuxPrefix
            if (repo.isStandaloneMode(prefix) && !_uiState.value.rootInfo.isStandaloneReady) {
                val bootRes = ensureStandaloneBootstrappedInternal(forceDeploy = false)
                if (bootRes.isFailure) {
                    val detail = bootRes.exceptionOrNull()?.message ?: "Standalone setup failed"
                    appendLog(LogStream.STDERR, "Deploy failed: $detail")
                    _uiState.update { it.copy(lastDeployError = detail) }
                    showMessage("Deploy failed — see details")
                    return
                }
            }
            val content = contentOverride ?: _uiState.value.editorScript
            deployedContent = content
            val file = repo.saveActiveScript(content)
            val runtimeName = if (repo.isStandaloneMode(prefix)) "Standalone runtime" else "Termux"
            val label = if (isBundledUpdate) {
                "Updating $runtimeName script to bundled ${RootInfo.BUNDLED_SCRIPT_VERSION} (rev ${RootInfo.BUNDLED_SCRIPT_REV})..."
            } else {
                "Deploying script to $prefix/bin/smb via libsu..."
            }
            appendLog(LogStream.SYSTEM, label)
            val deployResult = withTimeoutOrNull(55_000L) {
                rootEngine.deployScriptToTermux(file, prefix)
            } ?: Result.failure(IllegalStateException("Deployment timed out after 55s. Check root shell or restart Admin daemon manually."))

            deployResult
                .onSuccess { msg ->
                    deploySucceeded = true
                    deployMessage = msg
                    appendLog(LogStream.SYSTEM, msg)
                    val parsed = ScriptParser.parseConfig(content)
                    val validation = ScriptParser.inspectScript(content, true, "Deployed ($msg)")
                    val deployedRev = RootInfo.parseScriptRev(content)
                    val deployedVer = RootInfo.parseScriptVersion(content)
                    userSelectedTarget = true
                    _uiState.update { state ->
                        state.copy(
                            rootInfo = state.rootInfo.copy(
                                termuxScriptInstalled = true,
                                termuxScriptSizeBytes = file.length(),
                                termuxScriptVersion = deployedVer.ifEmpty { state.rootInfo.termuxScriptVersion },
                                termuxScriptRev = if (deployedRev > 0) deployedRev else state.rootInfo.termuxScriptRev,
                            ),
                            isDeploying = false,
                            executionTarget = ExecutionTarget.TERMUX_BIN,
                            savedScript = content,
                            editorScript = if (isBundledUpdate) content else state.editorScript,
                            savedConfig = parsed,
                            configDraft = parsed,
                            actions = ScriptParser.actionsForConfig(parsed),
                            validation = validation,
                        )
                    }
                    if (_uiState.value.autoStartOnBoot) {
                        rootEngine.syncBootAutostart(true, prefix)
                    }
                    refreshExtraUsers(silent = true)
                    val toast = when {
                        msg.contains("warning:", ignoreCase = true) -> "Updated (Admin restart warning — see Console)"
                        msg.contains("restarted live Admin daemon") && isBundledUpdate -> "Updated to ${RootInfo.BUNDLED_SCRIPT_VERSION} & restarted Admin"
                        msg.contains("restarted live Admin daemon") -> "Deployed & restarted Admin"
                        isBundledUpdate -> "Updated script to ${RootInfo.BUNDLED_SCRIPT_VERSION} (rev ${RootInfo.BUNDLED_SCRIPT_REV})"
                        else -> "Deployed script"
                    }
                    showMessage(toast)
                }
                .onFailure { err ->
                    val detail = err.message?.takeIf { it.isNotBlank() } ?: "Unknown deployment error."
                    appendLog(LogStream.STDERR, "Deploy failed: $detail")
                    _uiState.update { it.copy(lastDeployError = detail) }
                    showMessage("Deploy failed — see details")
                }
        } catch (t: Throwable) {
            val detail = t.message?.takeIf { it.isNotBlank() } ?: "Unknown deployment error."
            appendLog(LogStream.STDERR, "Deploy failed: $detail")
            _uiState.update { it.copy(lastDeployError = detail) }
            showMessage("Deploy failed — see details")
        } finally {
            // Always release busy spinner immediately once the deploy call itself finishes.
            _uiState.update { it.copy(isDeploying = false) }
        }

        if (deploySucceeded) {
            refreshAfterDeployAsync(
                deployedContent = deployedContent,
                isBundledUpdate = isBundledUpdate,
                deployMessage = deployMessage,
            )
        }
    }

    private fun refreshAfterDeployAsync(
        deployedContent: String,
        isBundledUpdate: Boolean,
        deployMessage: String,
    ) {
        viewModelScope.launch {
            val prefix = _uiState.value.termuxPrefix
            val info = runCatching {
                withTimeoutOrNull(15_000L) {
                    rootEngine.requestRootAndProbe(prefix, forceRetry = false)
                }
            }.getOrNull()
            if (info != null) {
                if (isBundledUpdate && info.isTermuxOutdated) {
                    val verifyErr = "Deployed, but runtime still reports rev ${info.termuxScriptRev} (expected >= ${RootInfo.BUNDLED_SCRIPT_REV}).\n\n$deployMessage"
                    appendLog(LogStream.STDERR, verifyErr)
                    _uiState.update { it.copy(rootInfo = info, lastDeployError = verifyErr) }
                    showMessage("Update verification failed")
                } else {
                    _uiState.update { it.copy(rootInfo = info) }
                }
            }
            val parsed = ScriptParser.parseConfig(deployedContent)
            val telemetry = runCatching {
                withTimeoutOrNull(12_000L) {
                    rootEngine.probeTelemetry(parsed, prefix)
                }
            }.getOrNull()
            if (telemetry != null) {
                _uiState.update { it.copy(telemetry = telemetry) }
            }
        }
    }

    fun pullScriptFromTermux() {
        if (_uiState.value.isPullingScript) return
        viewModelScope.launch {
            _uiState.update { it.copy(isPullingScript = true) }
            try {
                if (!_uiState.value.rootInfo.isGranted && !ensureRootGranted()) {
                    return@launch
                }
                pullScriptFromTermuxInternal(silentToast = false)
            } finally {
                _uiState.update { it.copy(isPullingScript = false) }
            }
        }
    }

    private suspend fun pullScriptFromTermuxInternal(silentToast: Boolean) {
        appendLog(LogStream.SYSTEM, "Reading ${_uiState.value.termuxPrefix}/bin/smb via libsu...")
        val res = withTimeoutOrNull(25_000L) {
            rootEngine.pullScriptFromTermux(_uiState.value.termuxPrefix)
        } ?: Result.failure(IllegalStateException("Pull from runtime timed out after 25s"))
        res
            .onSuccess { content ->
                val snaps = repo.saveSnapshot("Before runtime pull", _uiState.value.editorScript)
                repo.saveActiveScript(content)
                val parsed = ScriptParser.parseConfig(content)
                val validation = ScriptParser.inspectScript(content)
                userSelectedTarget = true
                _uiState.update {
                    it.copy(
                        savedScript = content,
                        editorScript = content,
                        savedConfig = parsed,
                        configDraft = parsed,
                        actions = ScriptParser.actionsForConfig(parsed),
                        validation = validation,
                        snapshots = snaps,
                        executionTarget = ExecutionTarget.TERMUX_BIN,
                    )
                }
                appendLog(
                    LogStream.SYSTEM,
                    "Pulled installed script (${validation.lineCount} lines, ${validation.byteCount} bytes, sha256:${validation.sha256Short})."
                )
                if (!silentToast) showMessage("Pulled full installed script")
            }
            .onFailure { err ->
                appendLog(LogStream.STDERR, "Pull failed: ${err.message}")
                if (!silentToast) showMessage("Pull failed: ${err.message}")
            }
    }

    // ---- Execution Engine ----

    fun runServerAction(action: ServerAction, switchToConsole: Boolean = _uiState.value.autoOpenConsole) {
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

    fun executeScriptArgs(
        title: String,
        args: List<String>,
        switchToConsole: Boolean = _uiState.value.autoOpenConsole,
    ) {
        val state = _uiState.value
        if (state.executionTarget == ExecutionTarget.STAGED_SCRIPT && state.validation.isLikelyTruncated) {
            if (state.rootInfo.termuxScriptInstalled) {
                _uiState.update {
                    it.copy(
                        pendingConfirmation = PendingConfirmation(
                            title = "App Script Is Incomplete",
                            message = "The staged app script is truncated at 100 KB, while Termux already has the full installed script (${state.rootInfo.termuxScriptSizeBytes} bytes).\n\nSwitch target to Termux /bin/smb and run '${args.joinToString(" ")}'?",
                            confirmLabel = "Use Termux /bin/smb",
                            onConfirm = {
                                dismissConfirmation()
                                setExecutionTarget(ExecutionTarget.TERMUX_BIN)
                                executeScriptArgsInternal(title, args, useTermuxBin = true, switchToConsole = switchToConsole)
                            },
                        )
                    )
                }
            } else {
                appendLog(LogStream.STDERR, "Blocked running truncated staged script ($title). Import the full .sh file first.")
                showMessage("Import full .sh script first (current script is truncated at 100 KB)")
            }
            return
        }
        executeScriptArgsInternal(
            title = title,
            args = args,
            useTermuxBin = state.executionTarget == ExecutionTarget.TERMUX_BIN,
            switchToConsole = switchToConsole,
        )
    }

    private fun executeScriptArgsInternal(
        title: String,
        args: List<String>,
        useTermuxBin: Boolean,
        switchToConsole: Boolean,
    ) {
        val state = _uiState.value
        val prefix = state.termuxPrefix
        val isStandalone = repo.isStandaloneMode(prefix)
        val scriptPath = if (useTermuxBin) {
            "$prefix/bin/smb"
        } else {
            repo.getActiveScriptFile().absolutePath
        }
        val quotedArgs = args.joinToString(" ") { LibsuRootEngine.shellQuote(it) }
        val command = if (useTermuxBin) {
            if (isStandalone) {
                "if [ -x ${LibsuRootEngine.shellQuote("$prefix/bin/smb-chroot")} ]; then " +
                    "${LibsuRootEngine.shellQuote("$prefix/bin/smb-chroot")} /bin/bash ${LibsuRootEngine.shellQuote(scriptPath)} $quotedArgs; " +
                    "else ${LibsuRootEngine.shellQuote(scriptPath)} $quotedArgs; fi"
            } else {
                "${LibsuRootEngine.shellQuote(scriptPath)} $quotedArgs"
            }
        } else {
            if (isStandalone) {
                val stagedInPrefix = "$prefix/tmp/rootsmb_active_run.sh"
                val qSrc = LibsuRootEngine.shellQuote(scriptPath)
                val qStaged = LibsuRootEngine.shellQuote(stagedInPrefix)
                val qTmpDir = LibsuRootEngine.shellQuote("$prefix/tmp")
                val qChroot = LibsuRootEngine.shellQuote("$prefix/bin/smb-chroot")
                val qBash = LibsuRootEngine.shellQuote("$prefix/bin/bash")
                "if [ -x $qChroot ]; then " +
                    "mkdir -p $qTmpDir 2>/dev/null || true; " +
                    "cp -f $qSrc $qStaged && chmod 755 $qStaged; " +
                    "$qChroot /bin/bash $qStaged $quotedArgs; " +
                    "RC=${'$'}?; rm -f $qStaged 2>/dev/null || true; exit ${'$'}RC; " +
                    "elif [ -x $qBash ]; then " +
                    "$qBash $qSrc $quotedArgs; " +
                    "else /system/bin/sh $qSrc $quotedArgs; fi"
            } else {
                "if [ -x ${LibsuRootEngine.shellQuote("$prefix/bin/bash")} ]; then " +
                    "${LibsuRootEngine.shellQuote("$prefix/bin/bash")} ${LibsuRootEngine.shellQuote(scriptPath)} $quotedArgs; " +
                    "else /system/bin/sh ${LibsuRootEngine.shellQuote(scriptPath)} $quotedArgs; fi"
            }
        }
        val display = if (useTermuxBin) {
            "smb ${args.joinToString(" ")}"
        } else {
            "smb_active.sh ${args.joinToString(" ")}"
        }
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
                                launchRootJob("Root Command", trimmed, "# $trimmed", useTermuxEnv = false, switchToConsole = false)
                            },
                        )
                    )
                }
                return
            }
            launchRootJob("Root Command", trimmed, "# $trimmed", useTermuxEnv = false, switchToConsole = false)
        } else {
            val cleaned = if (trimmed.startsWith("smb ")) trimmed.removePrefix("smb ").trim() else trimmed
            val args = splitShellArgs(cleaned)
            if (args.isNotEmpty()) {
                executeScriptArgs("smb ${args.joinToString(" ")}", args, switchToConsole = false)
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
                val ok = ensureRootGranted(showToast = false)
                if (!ok) {
                    showMessage("Root access required")
                    return@launch
                }
            }
            if (useTermuxEnv && repo.isStandaloneMode(_uiState.value.termuxPrefix) && !_uiState.value.rootInfo.isStandaloneReady) {
                _uiState.update {
                    it.copy(
                        isBootstrappingRuntime = true,
                        runtimeSetupStatus = "Setting up Standalone Alpine runtime…",
                    )
                }
                val bootRes = try {
                    ensureStandaloneBootstrappedInternal(forceDeploy = true)
                } finally {
                    _uiState.update { it.copy(isBootstrappingRuntime = false, runtimeSetupStatus = "") }
                }
                if (bootRes.isFailure) {
                    val errMsg = bootRes.exceptionOrNull()?.message ?: "Standalone setup failed"
                    appendLog(LogStream.STDERR, "✗ $errMsg")
                    _uiState.update { it.copy(lastDeployError = errMsg) }
                    showMessage("Standalone runtime setup failed")
                    return@launch
                }
            }
            if (_uiState.value.executionTarget == ExecutionTarget.STAGED_SCRIPT) {
                runCatching { repo.saveActiveScript(_uiState.value.editorScript) }
                    .onFailure { err ->
                        appendLog(LogStream.STDERR, "Failed to stage script: ${err.message}")
                        showMessage("Failed to stage script")
                        return@launch
                    }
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
            var completedJob: ExecutionJob = job.copy(isRunning = false, exitCode = -1)
            var resultSummary: com.example.data.root.ExecutionResult? = null
            try {
                val result = rootEngine.executeCommandStreaming(
                    command = command,
                    termuxPrefix = _uiState.value.termuxPrefix,
                    jobScriptFile = repo.jobScriptFile,
                    pidFilePath = repo.pidFile.absolutePath,
                    useTermuxEnv = useTermuxEnv,
                    onLine = { stream, line ->
                        synchronized(snippetBuilder) {
                            if (snippetBuilder.length < 180 && line.isNotBlank()) {
                                if (snippetBuilder.isNotEmpty()) snippetBuilder.append(" | ")
                                snippetBuilder.append(line.take(80))
                            }
                        }
                        enqueueLog(stream, line)
                    },
                )
                resultSummary = result
                val finished = System.currentTimeMillis()
                completedJob = job.copy(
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
                    snippet = synchronized(snippetBuilder) { snippetBuilder.toString() },
                )
                val history = runCatching { repo.appendHistory(historyItem) }.getOrDefault(_uiState.value.jobHistory)
                _uiState.update { it.copy(activeJob = completedJob, jobHistory = history) }
            } catch (t: Throwable) {
                val finished = System.currentTimeMillis()
                completedJob = job.copy(
                    finishedAtMs = finished,
                    exitCode = -1,
                    isRunning = false,
                )
                appendLog(LogStream.STDERR, "✗ Execution error: ${t.message ?: t.javaClass.simpleName}")
                _uiState.update { it.copy(activeJob = completedJob) }
            } finally {
                logFlusherJob?.cancel()
                flushLogsNow()
                _uiState.update { state ->
                    if (state.activeJob?.id == jobId && state.activeJob.isRunning) {
                        state.copy(activeJob = completedJob)
                    } else {
                        state
                    }
                }
            }

            if (resultSummary != null) {
                val isStopAll = commandDisplay.trimEnd().endsWith("stop") &&
                    !commandDisplay.contains("smb stop") &&
                    !commandDisplay.contains("web stop") &&
                    !commandDisplay.contains("admin stop") &&
                    !commandDisplay.contains("movies stop")
                if (isStopAll && resultSummary.exitCode == 0 && !resultSummary.wasCancelled) {
                    RootSmbKeepAliveService.stopKeepAlive(getApplication())
                    _uiState.update { it.copy(keepAliveActive = false) }
                } else if (resultSummary.exitCode == 0 && !resultSummary.wasCancelled &&
                    (commandDisplay.contains(" start") || commandDisplay.contains(" restart"))
                ) {
                    val ip = _uiState.value.telemetry.ipAddress.ifBlank { "LAN" }
                    val cfg = _uiState.value.savedConfig
                    RootSmbKeepAliveService.startKeepAlive(
                        getApplication(),
                        "Running on $ip • Web :${cfg.webPort} • Admin :${cfg.adminPort}",
                    )
                    if (_uiState.value.autoStartOnBoot) {
                        rootEngine.syncBootAutostart(true, _uiState.value.termuxPrefix)
                    }
                    _uiState.update { it.copy(keepAliveActive = true) }
                }

                val shouldRefreshTelemetry = title.contains("Start", true) ||
                    title.contains("Stop", true) ||
                    title.contains("Restart", true) ||
                    title.contains("Autostart", true) ||
                    title.contains("Update", true) ||
                    title.contains("Wake", true) ||
                    commandDisplay.contains("smb start") ||
                    commandDisplay.contains("smb restart") ||
                    commandDisplay.contains("smb stop") ||
                    commandDisplay.contains("smb smb") ||
                    commandDisplay.contains("smb web") ||
                    commandDisplay.contains("smb admin") ||
                    commandDisplay.contains("wakelock")
                if (shouldRefreshTelemetry) {
                    delay(350)
                    refreshTelemetry()
                }
            }
        }
    }

    fun cancelActiveJob() {
        val current = _uiState.value
        if (current.isCancellingJob) return
        if (current.activeJob?.isRunning != true) return
        _uiState.update { it.copy(isCancellingJob = true) }
        viewModelScope.launch {
            try {
                appendLog(LogStream.SYSTEM, "Sending SIGTERM/SIGKILL to running command process tree…")
                val killed = rootEngine.cancelRunningProcess(repo.pidFile.absolutePath)
                if (killed) {
                    appendLog(LogStream.SYSTEM, "Kill signal sent — waiting for command stream to close…")
                } else if (_uiState.value.activeJob?.isRunning == true) {
                    appendLog(
                        LogStream.STDERR,
                        "Could not match an active root PID (check su access or wait for exit).",
                    )
                    showMessage("Kill signal could not find active process — check root access")
                }
            } catch (t: Throwable) {
                appendLog(LogStream.STDERR, "Kill failed: ${t.message ?: t.javaClass.simpleName}")
                showMessage("Failed to kill command: ${t.message ?: "unknown error"}")
            } finally {
                _uiState.update { it.copy(isCancellingJob = false) }
            }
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
                delay(50)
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

        fun splitShellArgs(input: String): List<String> {
            val args = mutableListOf<String>()
            val current = StringBuilder()
            var inSingle = false
            var inDouble = false
            var escaped = false
            for (ch in input) {
                when {
                    escaped -> {
                        current.append(ch)
                        escaped = false
                    }
                    ch == '\\' && !inSingle -> escaped = true
                    ch == '\'' && !inDouble -> inSingle = !inSingle
                    ch == '"' && !inSingle -> inDouble = !inDouble
                    ch.isWhitespace() && !inSingle && !inDouble -> {
                        if (current.isNotEmpty()) {
                            args.add(current.toString())
                            current.clear()
                        }
                    }
                    else -> current.append(ch)
                }
            }
            if (current.isNotEmpty()) args.add(current.toString())
            return args
        }

        fun createForTest(application: Application, rootEngine: RootEngine): MainViewModel =
            MainViewModel(application, rootEngine, autoProbeOnInit = false)
    }
}
