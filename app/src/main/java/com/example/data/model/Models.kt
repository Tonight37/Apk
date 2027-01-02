package com.example.data.model

enum class AppTab(val label: String) {
    CONTROL("Control"),
    SCREEN("Screen"),
    USERS("Users"),
    CONFIG("Config"),
    EDITOR("Editor"),
    CONSOLE("Console"),
}

enum class RuntimeMode(val label: String) {
    STANDALONE("Standalone (No Termux)"),
    TERMUX("Legacy Termux"),
}

enum class RootStatus {
    UNKNOWN,
    CHECKING,
    GRANTED,
    DENIED,
    UNAVAILABLE,
}

data class RootInfo(
    val status: RootStatus = RootStatus.UNKNOWN,
    val uidLine: String = "",
    val suManager: String = "Unknown",
    val selinux: String = "Unknown",
    val kernel: String = "",
    val runtimeMode: RuntimeMode = RuntimeMode.STANDALONE,
    val termuxInstalled: Boolean = false,
    val termuxBashAvailable: Boolean = false,
    val standalonePackagesReady: Boolean = false,
    val ffmpegInstalled: Boolean = false,
    val termuxScriptInstalled: Boolean = false,
    val termuxScriptSizeBytes: Long = 0L,
    val termuxScriptVersion: String = "",
    val termuxScriptRev: Int = 0,
    val termuxScriptPatch: Int = 0,
    val errorMessage: String = "",
    val lastCheckedMs: Long = 0L,
) {
    val isGranted: Boolean get() = status == RootStatus.GRANTED
    val isTermuxOutdated: Boolean
        get() = termuxScriptInstalled && (
            termuxScriptVersion != BUNDLED_SCRIPT_VERSION ||
                termuxScriptRev < BUNDLED_SCRIPT_REV ||
                (termuxScriptRev == BUNDLED_SCRIPT_REV && termuxScriptPatch < BUNDLED_SCRIPT_PATCH)
            )
    val isStandaloneReady: Boolean
        get() = runtimeMode == RuntimeMode.STANDALONE && termuxInstalled && termuxBashAvailable && standalonePackagesReady

    companion object {
        const val BUNDLED_SCRIPT_VERSION = "v63"
        const val BUNDLED_SCRIPT_REV = 6300
        const val BUNDLED_SCRIPT_PATCH = 0

        private val revRegex = Regex("""(?m)^#\s*smb-rev:\s*(\d+)""")
        private val patchRegex = Regex("""(?m)^#\s*smb-patch:\s*(\d+)""")
        private val verRegex = Regex("""(?m)^#\s*A30s file server manager\s*\((v\d+)\)""")

        fun parseScriptRev(content: String): Int =
            revRegex.find(content.take(4096))?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0

        fun parseScriptPatch(content: String): Int =
            patchRegex.find(content.take(4096))?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0

        fun parseScriptVersion(content: String): String =
            verRegex.find(content.take(4096))?.groupValues?.getOrNull(1).orEmpty()
    }
}

data class ScriptConfig(
    val smbUser: String = "admin",
    val smbPass: String = "admin123",
    val serverName: String = "RootSMB",
    val shareName: String = "storage",
    val sharePath: String = "/storage/emulated/0",
    val sdcardShare: String = "sdcard",
    val fallbackPort: String = "8445",
    val minProtocol: String = "SMB2_10",
    val webPort: String = "8080",
    val webTitle: String = "RootSMB",
    val webServer: String = "quantum",
    val qbVersion: String = "latest",
    val webRoot: String = "/storage",
    val adminPort: String = "8081",
) {
    fun diffCount(other: ScriptConfig): Int {
        var count = 0
        if (smbUser != other.smbUser) count++
        if (smbPass != other.smbPass) count++
        if (serverName != other.serverName) count++
        if (shareName != other.shareName) count++
        if (sharePath != other.sharePath) count++
        if (sdcardShare != other.sdcardShare) count++
        if (fallbackPort != other.fallbackPort) count++
        if (minProtocol != other.minProtocol) count++
        if (webPort != other.webPort) count++
        if (webTitle != other.webTitle) count++
        if (webServer != other.webServer) count++
        if (qbVersion != other.qbVersion) count++
        if (webRoot != other.webRoot) count++
        if (adminPort != other.adminPort) count++
        return count
    }

    fun validationErrors(): Map<String, String> {
        val errors = mutableMapOf<String, String>()
        if (!smbUser.matches(Regex("^[A-Za-z0-9][A-Za-z0-9_.-]{0,31}$"))) {
            errors["SMB_USER"] = "1–32 chars: letters, digits, _ . - (start alphanumeric)"
        }
        if (smbPass.isEmpty() || smbPass.any { it.isWhitespace() || it == '\'' || it == '%' || it.isISOControl() }) {
            errors["SMB_PASS"] = "Required; no spaces, single quote ('), or percent (%)"
        }
        if (serverName.isEmpty() || serverName.length > 15 || serverName.any { it.isWhitespace() }) {
            errors["SERVER_NAME"] = "1–15 characters, no spaces"
        }
        if (shareName.isEmpty() || shareName.any { it.isWhitespace() || it == '/' }) {
            errors["SHARE_NAME"] = "Required, no spaces or slashes"
        }
        if (!sharePath.startsWith("/")) {
            errors["SHARE_PATH"] = "Must be an absolute path starting with /"
        }
        if (!webRoot.startsWith("/")) {
            errors["WEB_ROOT"] = "Must be an absolute path starting with /"
        }
        val fb = fallbackPort.toIntOrNull()
        val wp = webPort.toIntOrNull()
        val ap = adminPort.toIntOrNull()
        if (fb !in 1..65535) {
            errors["FALLBACK_PORT"] = "Valid port 1–65535"
        } else if (fb == wp || fb == ap) {
            errors["FALLBACK_PORT"] = "Conflicts with Web/Admin port"
        }
        if (wp !in 1..65535) {
            errors["WEB_PORT"] = "Valid port 1–65535"
        }
        if (ap !in 1..65535) {
            errors["ADMIN_PORT"] = "Valid port 1–65535"
        } else if (wp != null && ap == wp) {
            errors["ADMIN_PORT"] = "Must differ from WEB_PORT ($wp)"
        }
        if (webTitle.isEmpty() || webTitle.any { it.isWhitespace() }) {
            errors["WEB_TITLE"] = "Required, no spaces"
        }
        return errors
    }
}

data class ScriptValidationResult(
    val lineCount: Int = 0,
    val byteCount: Int = 0,
    val sha256Short: String = "",
    val hasShebang: Boolean = false,
    val hasMainDispatcher: Boolean = false,
    val isLikelyTruncated: Boolean = false,
    val truncationDetail: String = "",
    val bashSyntaxOk: Boolean? = null,
    val bashSyntaxMessage: String = "",
)

data class ScriptSnapshot(
    val id: String,
    val label: String,
    val timestampMs: Long,
    val sha256Short: String,
    val byteCount: Int,
    val lineCount: Int,
    val content: String,
)

enum class LogStream {
    STDOUT,
    STDERR,
    SYSTEM,
    EXIT,
}

data class LogLine(
    val id: Long,
    val timestampMs: Long,
    val stream: LogStream,
    val text: String,
)

data class ExecutionJob(
    val id: String,
    val title: String,
    val commandDisplay: String,
    val startedAtMs: Long,
    val finishedAtMs: Long? = null,
    val exitCode: Int? = null,
    val isRunning: Boolean = true,
    val wasCancelled: Boolean = false,
) {
    val durationMs: Long
        get() = (finishedAtMs ?: System.currentTimeMillis()) - startedAtMs
}

data class JobHistoryItem(
    val id: String,
    val title: String,
    val commandDisplay: String,
    val startedAtMs: Long,
    val durationMs: Long,
    val exitCode: Int,
    val wasCancelled: Boolean,
    val stdoutLines: Int,
    val stderrLines: Int,
    val snippet: String,
)

data class ServiceHealth(
    val id: String,
    val name: String,
    val running: Boolean,
    val detail: String,
    val optional: Boolean = false,
)

data class DeviceTelemetry(
    val ipAddress: String = "",
    val activeSmbPort: Int? = null,
    val webBackend: String = "",
    val sdCardPath: String = "",
    val internalFreeGb: String = "",
    val internalTotalGb: String = "",
    val batteryPercent: Int? = null,
    val batteryCharging: Boolean = false,
    val batteryTempC: String = "",
    val memFreeGb: String = "",
    val memTotalGb: String = "",
    val uptimeFormatted: String = "",
    val wakeLockHeld: Boolean = false,
    val wakeLockKernelHeld: Boolean = false,
    val wakeLockTermuxHeld: Boolean = false,
    val wakeLockAppHeld: Boolean = false,
    val wakeLockKernelWritable: Boolean = true,
    val wakeLockWant: String = "",
    val wakeLockDetail: String = "",
    val autostartMagisk: Boolean = false,
    val autostartTermuxBoot: Boolean = false,
    val autostartAppBoot: Boolean = false,
    val activeSmbClients: Int? = null,
    val androidModel: String = "",
    val androidRelease: String = "",
    val androidSdk: Int = 0,
    val showTouchesEnabled: Boolean = false,
    val stayAwakeEnabled: Boolean = false,
    val services: List<ServiceHealth> = emptyList(),
    val lastUpdatedMs: Long = 0L,
)

enum class VideoSource(val apiValue: String, val label: String) {
    SCREEN("screen", "Screen"),
    CAMERA("camera", "Camera"),
    VIRTUAL("virtual", "Virtual Screen"),
    ;
    companion object {
        fun fromApi(raw: String): VideoSource = entries.firstOrNull { it.apiValue == raw.lowercase() } ?: SCREEN
    }
}

enum class MaxSize(val apiValue: String, val label: String) {
    P1080("1080", "1080p"),
    P720("720", "720p"),
    P480("480", "480p"),
    P360("360", "360p"),
    AUTO("auto", "Auto"),
    ;
    companion object {
        fun fromApi(raw: String): MaxSize = entries.firstOrNull { it.apiValue == raw.lowercase() } ?: P720
    }
}

enum class StreamFps(val fps: Int, val label: String) {
    FPS60(60, "60 FPS"),
    FPS30(30, "30 FPS"),
    FPS15(15, "15 FPS"),
    ;
    companion object {
        fun fromFps(raw: Int): StreamFps = when {
            raw >= 50 -> FPS60
            raw <= 20 -> FPS15
            else -> FPS30
        }
    }
}

enum class StreamBitrate(val bps: Int, val label: String) {
    MBPS12(12_000_000, "12 Mbps"),
    MBPS8(8_000_000, "8 Mbps"),
    MBPS4(4_000_000, "4 Mbps"),
    MBPS2(2_000_000, "2 Mbps"),
    ;
    companion object {
        fun fromBps(raw: Int): StreamBitrate = when {
            raw >= 10_000_000 -> MBPS12
            raw >= 6_000_000 -> MBPS8
            raw <= 2_800_000 -> MBPS2
            else -> MBPS4
        }
    }
}

enum class StreamCodec(val apiValue: String, val label: String) {
    AUTO("auto", "Auto (H.264)"),
    H264("h264", "H.264 HW"),
    GPU("gpu", "GPU JPEG"),
    MJPEG("mjpeg", "MJPEG"),
    ;
    companion object {
        fun fromApi(raw: String): StreamCodec = entries.firstOrNull { it.apiValue == raw.lowercase() } ?: AUTO
    }
}

enum class ScreenMirrorSubTab(val label: String) {
    CONFIGURATOR("Configurator"),
    LOGS("Logs"),
    RECORDINGS("Recordings"),
}

data class ScreenConfig(
    val source: VideoSource = VideoSource.SCREEN,
    val maxSize: MaxSize = MaxSize.P720,
    val fps: StreamFps = StreamFps.FPS60,
    val bitrate: StreamBitrate = StreamBitrate.MBPS4,
    val codec: StreamCodec = StreamCodec.AUTO,
    val screenOff: Boolean = false,
    val showTouches: Boolean = false,
    val stayAwake: Boolean = false,
)

enum class ScreenPreset(
    val id: String,
    val label: String,
    val subtitle: String,
    val maxSize: MaxSize,
    val fps: StreamFps,
    val bitrate: StreamBitrate,
    val codec: StreamCodec,
    val screenOff: Boolean,
) {
    SMOOTH("smooth", "Smooth 720p60", "720p • 60 FPS • 8 Mbps", MaxSize.P720, StreamFps.FPS60, StreamBitrate.MBPS8, StreamCodec.AUTO, false),
    CRISP("crisp", "Crisp 1080p", "1080p • 60 FPS • 12 Mbps", MaxSize.P1080, StreamFps.FPS60, StreamBitrate.MBPS12, StreamCodec.AUTO, false),
    TURBO("turbo", "Turbo 480p", "480p • 60 FPS • 4 Mbps", MaxSize.P480, StreamFps.FPS60, StreamBitrate.MBPS4, StreamCodec.AUTO, false),
    SAVER("saver", "Battery Saver", "720p • 30 FPS • 2 Mbps • Screen Off", MaxSize.P720, StreamFps.FPS30, StreamBitrate.MBPS2, StreamCodec.AUTO, true),
    ;

    fun matches(cfg: ScreenConfig): Boolean =
        cfg.maxSize == maxSize &&
            cfg.fps == fps &&
            cfg.bitrate == bitrate &&
            cfg.codec == codec &&
            cfg.screenOff == screenOff

    fun applyTo(cfg: ScreenConfig): ScreenConfig = cfg.copy(
        maxSize = maxSize,
        fps = fps,
        bitrate = bitrate,
        codec = codec,
        screenOff = screenOff,
    )
}

data class CaptureItem(
    val name: String,
    val path: String,
    val sizeBytes: Long,
    val modifiedSec: Long,
    val isVideo: Boolean,
)

data class EncoderProbeItem(
    val name: String,
    val hardware: Boolean,
)

data class MirrorDiagnostics(
    val checkedAtMs: Long = 0L,
    val agentReachable: Boolean = false,
    val abi: String = "",
    val scApiAvailable: Boolean = false,
    val dmApiAvailable: Boolean = false,
    val encoders: List<EncoderProbeItem> = emptyList(),
    val adbTcpListening: Boolean = false,
    val ffmpegInstalled: Boolean = false,
    val errorMessage: String = "",
)

data class ServerAction(
    val id: String,
    val label: String,
    val subtitle: String,
    val scriptArgs: List<String>,
    val group: ActionGroup,
    val destructive: Boolean = false,
    val confirmMessage: String? = null,
)

enum class ActionGroup(val title: String) {
    CORE("Server Lifecycle"),
    MONITOR("Status & Clients"),
    LOGS("Logs & Diagnostics"),
    MOVIES("Movies & Updates"),
}

enum class ConsoleFilter(val label: String) {
    ALL("All"),
    STDOUT("Stdout"),
    STDERR("Stderr"),
    SYSTEM("System"),
}

data class DiffLine(
    val kind: DiffKind,
    val lineNumber: Int,
    val text: String,
)

enum class DiffKind { SAME, ADDED, REMOVED }
