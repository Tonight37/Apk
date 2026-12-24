package com.example.data.repo

import android.content.Context
import android.net.Uri
import com.example.data.model.JobHistoryItem
import com.example.data.model.ScriptSnapshot
import com.example.data.script.ScriptParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

class ScriptRepository(private val context: Context) {

    private val prefs = context.getSharedPreferences("rootsmb_prefs", Context.MODE_PRIVATE)
    private val activeScriptFile = File(context.filesDir, "smb_active.sh")
    private val originalScriptFile = File(context.filesDir, "smb_bundled_original.sh")
    private val snapshotsDir = File(context.filesDir, "snapshots").apply { mkdirs() }
    private val snapshotsMetaFile = File(context.filesDir, "snapshots_index.json")
    private val historyFile = File(context.filesDir, "job_history.json")
    val pidFile = File(context.cacheDir, "active_root_job.pid")

    var termuxPrefix: String
        get() = prefs.getString(KEY_PREFIX, DEFAULT_TERMUX_PREFIX) ?: DEFAULT_TERMUX_PREFIX
        set(value) {
            prefs.edit().putString(KEY_PREFIX, value.trim().trimEnd('/').ifEmpty { DEFAULT_TERMUX_PREFIX }).apply()
        }

    var darkTheme: Boolean
        get() = prefs.getBoolean(KEY_DARK_THEME, true)
        set(value) {
            prefs.edit().putBoolean(KEY_DARK_THEME, value).apply()
        }

    fun getActiveScriptFile(): File = activeScriptFile

    suspend fun loadOrSeedActiveScript(): String = withContext(Dispatchers.IO) {
        if (!originalScriptFile.exists()) {
            val bundled = runCatching {
                context.assets.open("smb_script.sh").bufferedReader(Charsets.UTF_8).use { it.readText() }
            }.getOrDefault("#!/data/data/com.termux/files/usr/bin/bash\n")
            originalScriptFile.writeText(bundled, Charsets.UTF_8)
        }
        if (!activeScriptFile.exists()) {
            activeScriptFile.writeText(originalScriptFile.readText(Charsets.UTF_8), Charsets.UTF_8)
            activeScriptFile.setExecutable(true, true)
        }
        activeScriptFile.readText(Charsets.UTF_8)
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
            context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                it.readText()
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
        const val DEFAULT_TERMUX_PREFIX = "/data/data/com.termux/files/usr"
        private const val KEY_PREFIX = "termux_prefix"
        private const val KEY_DARK_THEME = "dark_theme"
        private const val MAX_SNAPSHOTS = 25
        private const val MAX_HISTORY = 30
    }
}
