package com.example.data.repo

import android.content.Context
import android.net.Uri
import android.os.Build
import com.example.data.model.JobHistoryItem
import com.example.data.model.RuntimeMode
import com.example.data.model.ScriptSnapshot
import com.example.data.script.ScriptParser
import com.example.ui.theme.AccentPalette
import com.example.ui.theme.AppAppearance
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.BackdropStyle
import com.example.ui.theme.CardStyle
import com.example.ui.theme.CornerStyle
import com.example.ui.theme.LayoutDensity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.UUID

class ScriptRepository(private val context: Context) {

    private val prefs = context.getSharedPreferences("rootsmb_prefs", Context.MODE_PRIVATE)
    private val activeScriptFile = File(context.filesDir, "smb_active.sh")
    private val originalScriptFile = File(context.filesDir, "smb_bundled_original.sh")
    private val snapshotsDir = File(context.filesDir, "snapshots").apply { mkdirs() }
    private val snapshotsMetaFile = File(context.filesDir, "snapshots_index.json")
    private val historyFile = File(context.filesDir, "job_history.json")
    private val crashLogFile = File(context.filesDir, com.example.RootSmbApp.CRASH_LOG_FILE)
    val pidFile = File(context.cacheDir, "active_root_job.pid")
    val jobScriptFile = File(context.cacheDir, "active_root_job.sh")
    val syntaxCheckFile = File(context.cacheDir, "syntax_check_tmp.sh")
    val alpineArchiveFile = File(context.filesDir, "alpine_minirootfs.tar.gz")

    suspend fun loadCrashReport(): String? = withContext(Dispatchers.IO) {
        if (crashLogFile.exists()) {
            runCatching { crashLogFile.readText(Charsets.UTF_8).takeIf { it.isNotBlank() } }.getOrNull()
        } else null
    }

    suspend fun clearCrashReport(): Unit = withContext(Dispatchers.IO) {
        runCatching { crashLogFile.delete() }
    }

    var termuxPrefix: String
        get() {
            val saved = prefs.getString(KEY_PREFIX, null)?.trim()?.trimEnd('/')
            val explicit = prefs.getBoolean(KEY_PREFIX_EXPLICIT, false)
            if (!explicit && (saved.isNullOrEmpty() || saved == LEGACY_TERMUX_PREFIX)) {
                return DEFAULT_STANDALONE_PREFIX
            }
            return saved?.ifEmpty { DEFAULT_STANDALONE_PREFIX } ?: DEFAULT_STANDALONE_PREFIX
        }
        set(value) {
            val clean = value.trim().trimEnd('/').ifEmpty { DEFAULT_STANDALONE_PREFIX }
            prefs.edit()
                .putString(KEY_PREFIX, clean)
                .putBoolean(KEY_PREFIX_EXPLICIT, true)
                .apply()
        }

    fun isStandaloneMode(prefix: String = termuxPrefix): Boolean =
        prefix.trimEnd('/') != LEGACY_TERMUX_PREFIX

    fun runtimeModeFor(prefix: String = termuxPrefix): RuntimeMode =
        if (isStandaloneMode(prefix)) RuntimeMode.STANDALONE else RuntimeMode.TERMUX

    var autoStartOnBoot: Boolean
        get() = prefs.getBoolean(KEY_AUTO_START_BOOT, true)
        set(value) {
            prefs.edit().putBoolean(KEY_AUTO_START_BOOT, value).apply()
        }

    var darkTheme: Boolean
        get() = prefs.getBoolean(KEY_DARK_THEME, true)
        set(value) {
            val currentMode = AppThemeMode.fromId(prefs.getString(KEY_THEME_MODE, null))
            val nextMode = if (!value) {
                AppThemeMode.LIGHT
            } else if (currentMode == AppThemeMode.AMOLED) {
                AppThemeMode.AMOLED
            } else {
                AppThemeMode.DARK
            }
            prefs.edit()
                .putBoolean(KEY_DARK_THEME, value)
                .putString(KEY_THEME_MODE, nextMode.id)
                .apply()
        }

    var appearance: AppAppearance
        get() {
            val legacyDark = prefs.getBoolean(KEY_DARK_THEME, true)
            val savedMode = prefs.getString(KEY_THEME_MODE, null)
            val themeMode = if (savedMode != null) {
                AppThemeMode.fromId(savedMode)
            } else {
                if (legacyDark) AppThemeMode.DARK else AppThemeMode.LIGHT
            }
            return AppAppearance(
                themeMode = themeMode,
                accent = AccentPalette.fromId(prefs.getString(KEY_ACCENT, null)),
                backdropStyle = BackdropStyle.fromId(prefs.getString(KEY_BACKDROP_STYLE, null)),
                cornerStyle = CornerStyle.fromId(prefs.getString(KEY_CORNER_STYLE, null)),
                cardStyle = CardStyle.fromId(prefs.getString(KEY_CARD_STYLE, null)),
                density = LayoutDensity.fromId(prefs.getString(KEY_DENSITY, null)),
                reducedMotion = prefs.getBoolean(KEY_REDUCED_MOTION, false),
            )
        }
        set(value) {
            prefs.edit()
                .putBoolean(KEY_DARK_THEME, value.isDark)
                .putString(KEY_THEME_MODE, value.themeMode.id)
                .putString(KEY_ACCENT, value.accent.id)
                .putString(KEY_BACKDROP_STYLE, value.backdropStyle.id)
                .putString(KEY_CORNER_STYLE, value.cornerStyle.id)
                .putString(KEY_CARD_STYLE, value.cardStyle.id)
                .putString(KEY_DENSITY, value.density.id)
                .putBoolean(KEY_REDUCED_MOTION, value.reducedMotion)
                .apply()
        }

    fun getActiveScriptFile(): File = activeScriptFile

    suspend fun stageBundledAlpineArchive(): Result<Pair<File, String>> = withContext(Dispatchers.IO) {
        runCatching {
            val abis = Build.SUPPORTED_ABIS.map { it.lowercase() }
            val (arch, assetName, expectedSha) = when {
                abis.any { it.contains("arm64") || it.contains("aarch64") } -> Triple(
                    "aarch64",
                    "alpine/alpine-minirootfs-aarch64.tgz",
                    ALPINE_SHA_AARCH64,
                )
                abis.any { it.contains("armeabi") || it.contains("armv7") } -> Triple(
                    "armv7",
                    "alpine/alpine-minirootfs-armv7.tgz",
                    ALPINE_SHA_ARMV7,
                )
                abis.any { it.contains("x86_64") } -> Triple(
                    "x86_64",
                    "alpine/alpine-minirootfs-x86_64.tgz",
                    ALPINE_SHA_X86_64,
                )
                else -> Triple(
                    "aarch64",
                    "alpine/alpine-minirootfs-aarch64.tgz",
                    ALPINE_SHA_AARCH64,
                )
            }
            val tmp = File(context.filesDir, "alpine_minirootfs.tar.gz.tmp")
            val digest = MessageDigest.getInstance("SHA-256")
            context.assets.open(assetName).use { input ->
                tmp.outputStream().use { out ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        digest.update(buf, 0, read)
                        out.write(buf, 0, read)
                    }
                }
            }
            val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
            if (!actualSha.equals(expectedSha, ignoreCase = true)) {
                tmp.delete()
                error("Bundled Alpine rootfs checksum mismatch for $arch ($actualSha != $expectedSha)")
            }
            if (alpineArchiveFile.exists()) alpineArchiveFile.delete()
            if (!tmp.renameTo(alpineArchiveFile)) {
                tmp.copyTo(alpineArchiveFile, overwrite = true)
                tmp.delete()
            }
            alpineArchiveFile.setReadable(true, false)
            alpineArchiveFile to arch
        }
    }

    suspend fun loadBundledScript(): String = withContext(Dispatchers.IO) {
        runCatching {
            context.assets.open("smb_script.sh").bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrDefault("#!/bin/bash\n")
    }

    suspend fun loadOrSeedActiveScript(): String = withContext(Dispatchers.IO) {
        val bundled = loadBundledScript()

        val existingOrig = if (originalScriptFile.exists()) {
            runCatching { originalScriptFile.readText(Charsets.UTF_8) }.getOrNull()
        } else null
        val bundledChanged = existingOrig != null && existingOrig != bundled
        if (existingOrig != bundled) {
            originalScriptFile.writeText(bundled, Charsets.UTF_8)
        }

        val savedBundledVer = prefs.getInt(KEY_BUNDLED_VERSION, 0)
        val savedBundledPatch = prefs.getInt(KEY_BUNDLED_PATCH, 0)
        if (!activeScriptFile.exists()) {
            activeScriptFile.writeText(bundled, Charsets.UTF_8)
            activeScriptFile.setExecutable(true, true)
            prefs.edit()
                .putInt(KEY_BUNDLED_VERSION, CURRENT_BUNDLED_VERSION)
                .putInt(KEY_BUNDLED_PATCH, CURRENT_BUNDLED_PATCH)
                .apply()
        } else if (savedBundledVer < CURRENT_BUNDLED_VERSION || savedBundledPatch < CURRENT_BUNDLED_PATCH || bundledChanged) {
            val currentActive = runCatching { activeScriptFile.readText(Charsets.UTF_8) }.getOrDefault("")
            val currentInfo = ScriptParser.inspectScript(currentActive)
            val bundledInfo = ScriptParser.inspectScript(bundled)
            if (!bundledInfo.isLikelyTruncated && (
                    bundledChanged ||
                        currentInfo.isLikelyTruncated ||
                        !currentActive.contains("A30s file server manager (v64)") ||
                        !currentActive.contains("smb-rev: 6400") ||
                        !currentActive.contains("smb-patch: $CURRENT_BUNDLED_PATCH") ||
                        !currentActive.contains("subs_exact_stem") ||
                        !currentActive.contains("api_subs_embed") ||
                        !currentActive.contains("api_subs_search") ||
                        !currentActive.contains("extractEmbeddedSubtitles") ||
                        !currentActive.contains("ms_detect_caps") ||
                        !currentActive.contains("_unlimit_fsize") ||
                        !currentActive.contains("mv_hls_inspect") ||
                        !currentActive.contains("allow insecure wide links") ||
                        !currentActive.contains("_set_adb_tcp") ||
                        !currentActive.contains("_adb_tcp_listening") ||
                        !currentActive.contains("/api/screen/ws") ||
                        !currentActive.contains("/api/screen/ctrl") ||
                        !currentActive.contains("/api/screen/mp4") ||
                        !currentActive.contains("findFtypOffset") ||
                        !currentActive.contains("RSH1") ||
                        !currentActive.contains("screen_config.json")
                    )
            ) {
                if (currentActive.isNotBlank() && !currentInfo.isLikelyTruncated) {
                    runCatching { saveSnapshot("Before v$CURRENT_BUNDLED_VERSION upgrade", currentActive) }
                }
                val preserved = ScriptParser.applyConfig(bundled, ScriptParser.parseConfig(currentActive))
                activeScriptFile.writeText(preserved, Charsets.UTF_8)
                activeScriptFile.setExecutable(true, true)
            }
            prefs.edit()
                .putInt(KEY_BUNDLED_VERSION, CURRENT_BUNDLED_VERSION)
                .putInt(KEY_BUNDLED_PATCH, CURRENT_BUNDLED_PATCH)
                .apply()
        }
        activeScriptFile.readText(Charsets.UTF_8)
    }

    fun loadScreenConfig(): com.example.data.model.ScreenConfig {
        val src = prefs.getString("scr_source", "screen") ?: "screen"
        val sz = prefs.getString("scr_size", "720") ?: "720"
        val fps = prefs.getInt("scr_fps", 60)
        val bps = prefs.getInt("scr_bps", 4_000_000)
        val cdc = prefs.getString("scr_codec", "auto") ?: "auto"
        return com.example.data.model.ScreenConfig(
            source = com.example.data.model.VideoSource.fromApi(src),
            maxSize = com.example.data.model.MaxSize.fromApi(sz),
            fps = com.example.data.model.StreamFps.fromFps(fps),
            bitrate = com.example.data.model.StreamBitrate.fromBps(bps),
            codec = com.example.data.model.StreamCodec.fromApi(cdc),
            screenOff = prefs.getBoolean("scr_off", false),
            showTouches = prefs.getBoolean("scr_touches", false),
            stayAwake = prefs.getBoolean("scr_awake", false),
        )
    }

    fun saveScreenConfig(cfg: com.example.data.model.ScreenConfig) {
        prefs.edit()
            .putString("scr_source", cfg.source.apiValue)
            .putString("scr_size", cfg.maxSize.apiValue)
            .putInt("scr_fps", cfg.fps.fps)
            .putInt("scr_bps", cfg.bitrate.bps)
            .putString("scr_codec", cfg.codec.apiValue)
            .putBoolean("scr_off", cfg.screenOff)
            .putBoolean("scr_touches", cfg.showTouches)
            .putBoolean("scr_awake", cfg.stayAwake)
            .apply()
    }

    suspend fun loadOriginalScript(): String = withContext(Dispatchers.IO) {
        if (originalScriptFile.exists()) originalScriptFile.readText(Charsets.UTF_8) else ""
    }

    suspend fun saveActiveScript(content: String): File = withContext(Dispatchers.IO) {
        activeScriptFile.writeText(content, Charsets.UTF_8)
        activeScriptFile.setExecutable(true, true)
        activeScriptFile
    }

    suspend fun loadSnapshots(): List<ScriptSnapshot> = withContext(Dispatchers.IO) {
        if (!snapshotsMetaFile.exists()) return@withContext emptyList()
        runCatching {
            val arr = JSONArray(snapshotsMetaFile.readText(Charsets.UTF_8))
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val id = obj.getString("id")
                    val file = File(snapshotsDir, "$id.sh")
                    if (file.exists()) {
                        add(
                            ScriptSnapshot(
                                id = id,
                                label = obj.getString("label"),
                                timestampMs = obj.getLong("timestampMs"),
                                sha256Short = obj.getString("sha256Short"),
                                byteCount = obj.getInt("byteCount"),
                                lineCount = obj.getInt("lineCount"),
                                content = file.readText(Charsets.UTF_8),
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun saveSnapshot(label: String, content: String): List<ScriptSnapshot> = withContext(Dispatchers.IO) {
        val current = loadSnapshots().toMutableList()
        val id = UUID.randomUUID().toString().take(8)
        val file = File(snapshotsDir, "$id.sh")
        file.writeText(content, Charsets.UTF_8)
        val bytes = content.toByteArray(Charsets.UTF_8)
        val snap = ScriptSnapshot(
            id = id,
            label = label.trim().ifEmpty { "Snapshot" },
            timestampMs = System.currentTimeMillis(),
            sha256Short = ScriptParser.sha256Short(bytes),
            byteCount = bytes.size,
            lineCount = content.count { it == '\n' } + 1,
            content = content,
        )
        current.add(0, snap)
        val trimmed = current.take(MAX_SNAPSHOTS)
        if (current.size > MAX_SNAPSHOTS) {
            current.drop(MAX_SNAPSHOTS).forEach { File(snapshotsDir, "${it.id}.sh").delete() }
        }
        persistSnapshotsIndex(trimmed)
        trimmed
    }

    suspend fun deleteSnapshot(id: String): List<ScriptSnapshot> = withContext(Dispatchers.IO) {
        File(snapshotsDir, "$id.sh").delete()
        val updated = loadSnapshots().filterNot { it.id == id }
        persistSnapshotsIndex(updated)
        updated
    }

    private fun persistSnapshotsIndex(list: List<ScriptSnapshot>) {
        val arr = JSONArray()
        for (s in list) {
            arr.put(
                JSONObject().apply {
                    put("id", s.id)
                    put("label", s.label)
                    put("timestampMs", s.timestampMs)
                    put("sha256Short", s.sha256Short)
                    put("byteCount", s.byteCount)
                    put("lineCount", s.lineCount)
                }
            )
        }
        snapshotsMetaFile.writeText(arr.toString(), Charsets.UTF_8)
    }

    suspend fun loadHistory(): List<JobHistoryItem> = withContext(Dispatchers.IO) {
        if (!historyFile.exists()) return@withContext emptyList()
        runCatching {
            val arr = JSONArray(historyFile.readText(Charsets.UTF_8))
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        JobHistoryItem(
                            id = o.getString("id"),
                            title = o.getString("title"),
                            commandDisplay = o.getString("commandDisplay"),
                            startedAtMs = o.getLong("startedAtMs"),
                            durationMs = o.getLong("durationMs"),
                            exitCode = o.getInt("exitCode"),
                            wasCancelled = o.optBoolean("wasCancelled", false),
                            stdoutLines = o.optInt("stdoutLines", 0),
                            stderrLines = o.optInt("stderrLines", 0),
                            snippet = o.optString("snippet", ""),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun appendHistory(item: JobHistoryItem): List<JobHistoryItem> = withContext(Dispatchers.IO) {
        val updated = (listOf(item) + loadHistory()).take(MAX_HISTORY)
        val arr = JSONArray()
        for (h in updated) {
            arr.put(
                JSONObject().apply {
                    put("id", h.id)
                    put("title", h.title)
                    put("commandDisplay", h.commandDisplay)
                    put("startedAtMs", h.startedAtMs)
                    put("durationMs", h.durationMs)
                    put("exitCode", h.exitCode)
                    put("wasCancelled", h.wasCancelled)
                    put("stdoutLines", h.stdoutLines)
                    put("stderrLines", h.stderrLines)
                    put("snippet", h.snippet)
                }
            )
        }
        historyFile.writeText(arr.toString(), Charsets.UTF_8)
        updated
    }

    suspend fun clearHistory(): Unit = withContext(Dispatchers.IO) {
        historyFile.delete()
    }

    suspend fun importFromUri(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val maxBytes = 2 * 1024 * 1024
                val buf = ByteArray(16 * 1024)
                val out = java.io.ByteArrayOutputStream()
                var total = 0
                while (true) {
                    val read = stream.read(buf)
                    if (read <= 0) break
                    total += read
                    if (total > maxBytes) {
                        error("Selected file exceeds 2 MB limit; choose a .sh script file.")
                    }
                    for (i in 0 until read) {
                        if (buf[i] == 0.toByte()) {
                            error("Selected file appears to be binary, not a shell script.")
                        }
                    }
                    out.write(buf, 0, read)
                }
                out.toString(Charsets.UTF_8.name())
            } ?: error("Could not open selected file.")
        }
    }

    suspend fun exportToUri(uri: Uri, content: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use {
                it.write(content)
            } ?: error("Could not write to selected location.")
        }
    }

    companion object {
        const val STANDALONE_RUNTIME_ROOT = "/data/local/rootsmb"
        const val DEFAULT_STANDALONE_PREFIX = "/data/local/rootsmb/usr"
        const val LEGACY_TERMUX_PREFIX = "/data/data/com.termux/files/usr"
        const val DEFAULT_TERMUX_PREFIX = DEFAULT_STANDALONE_PREFIX

        const val ALPINE_SHA_AARCH64 = "ec3045bc27d4fdb0a6f4405f7f8a71058477832225c03f853f062e949d442964"
        const val ALPINE_SHA_ARMV7 = "8613f913a130001b88e2477f6c032da5c170eb7854aff9a5f3e25c6225235469"
        const val ALPINE_SHA_X86_64 = "b1382140c8e6c1b83d2aa7a1e2f1ea96d049110e9e75f79ea64af63ec0fa5a53"

        private const val KEY_PREFIX = "termux_prefix"
        private const val KEY_PREFIX_EXPLICIT = "termux_prefix_explicit"
        private const val KEY_AUTO_START_BOOT = "auto_start_boot"
        private const val KEY_DARK_THEME = "dark_theme"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_ACCENT = "accent_palette"
        private const val KEY_BACKDROP_STYLE = "backdrop_style"
        private const val KEY_CORNER_STYLE = "corner_style"
        private const val KEY_CARD_STYLE = "card_style"
        private const val KEY_DENSITY = "layout_density"
        private const val KEY_REDUCED_MOTION = "reduced_motion"
        private const val KEY_BUNDLED_VERSION = "bundled_script_version"
        private const val KEY_BUNDLED_PATCH = "bundled_script_patch"
        private const val CURRENT_BUNDLED_VERSION = 6400
        private const val CURRENT_BUNDLED_PATCH = 0
        private const val MAX_SNAPSHOTS = 25
        private const val MAX_HISTORY = 30
    }
}
