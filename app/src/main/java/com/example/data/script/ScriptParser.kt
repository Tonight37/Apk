package com.example.data.script

import com.example.data.model.DiffKind
import com.example.data.model.DiffLine
import com.example.data.model.ScriptConfig
import com.example.data.model.ScriptValidationResult
import java.security.MessageDigest

object ScriptParser {
    private val variableRegexCache = mutableMapOf<String, Regex>()

    private fun regexFor(key: String): Regex {
        return variableRegexCache.getOrPut(key) {
            Regex("""^($key)=("([^"]*)"|'([^']*)'|([^\s#]+))(.*)$""")
        }
    }

    fun parseConfig(script: String): ScriptConfig {
        val values = mutableMapOf<String, String>()
        val targetKeys = setOf(
            "SMB_USER", "SMB_PASS", "SERVER_NAME", "SHARE_NAME", "SHARE_PATH",
            "SDCARD_SHARE", "FALLBACK_PORT", "MIN_PROTOCOL", "WEB_PORT", "WEB_TITLE",
            "WEB_SERVER", "QB_VERSION", "WEB_ROOT", "ADMIN_PORT",
        )
        for (line in script.lineSequence()) {
            val trimmed = line.trimStart()
            if (trimmed.startsWith("#") || !trimmed.contains("=")) continue
            val key = trimmed.substringBefore("=").trim()
            if (key !in targetKeys) continue
            val match = regexFor(key).matchEntire(trimmed) ?: continue
            val extracted = match.groupValues[3].ifEmpty {
                match.groupValues[4].ifEmpty { match.groupValues[5] }
            }
            if (key !in values) {
                values[key] = extracted
            }
        }
        return ScriptConfig(
            smbUser = values["SMB_USER"] ?: "Tony",
            smbPass = values["SMB_PASS"] ?: "Tony_2009",
            serverName = values["SERVER_NAME"] ?: "Tony",
            shareName = values["SHARE_NAME"] ?: "a30s",
            sharePath = values["SHARE_PATH"] ?: "/storage/emulated/0",
            sdcardShare = values["SDCARD_SHARE"] ?: "sdcard",
            fallbackPort = values["FALLBACK_PORT"] ?: "8445",
            minProtocol = values["MIN_PROTOCOL"] ?: "SMB2_10",
            webPort = values["WEB_PORT"] ?: "8080",
            webTitle = values["WEB_TITLE"] ?: "A30s-NAS",
            webServer = values["WEB_SERVER"] ?: "quantum",
            qbVersion = values["QB_VERSION"] ?: "latest",
            webRoot = values["WEB_ROOT"] ?: "/storage",
            adminPort = values["ADMIN_PORT"] ?: "8081",
        )
    }

    fun applyConfig(script: String, config: ScriptConfig): String {
        val updates = mapOf(
            "SMB_USER" to QuotedVal(config.smbUser, quoted = true),
            "SMB_PASS" to QuotedVal(config.smbPass, quoted = true),
            "SERVER_NAME" to QuotedVal(config.serverName, quoted = true),
            "SHARE_NAME" to QuotedVal(config.shareName, quoted = true),
            "SHARE_PATH" to QuotedVal(config.sharePath, quoted = true),
            "SDCARD_SHARE" to QuotedVal(config.sdcardShare, quoted = true),
            "FALLBACK_PORT" to QuotedVal(config.fallbackPort, quoted = false),
            "MIN_PROTOCOL" to QuotedVal(config.minProtocol, quoted = true),
            "WEB_PORT" to QuotedVal(config.webPort, quoted = false),
            "WEB_TITLE" to QuotedVal(config.webTitle, quoted = true),
            "WEB_SERVER" to QuotedVal(config.webServer, quoted = true),
            "QB_VERSION" to QuotedVal(config.qbVersion, quoted = true),
            "WEB_ROOT" to QuotedVal(config.webRoot, quoted = true),
            "ADMIN_PORT" to QuotedVal(config.adminPort, quoted = false),
        )
        val updatedKeys = mutableSetOf<String>()
        val lines = script.split("\n").map { line ->
            val key = line.substringBefore("=").trim()
            val target = updates[key]
            if (target != null && key !in updatedKeys && !line.trimStart().startsWith("#")) {
                val match = regexFor(key).matchEntire(line)
                if (match != null) {
                    updatedKeys.add(key)
                    val trailing = match.groupValues[6]
                    val safeValue = sanitizeAssignmentValue(target.value, target.quoted)
                    val formatted = if (target.quoted) "\"$safeValue\"" else safeValue
                    "$key=$formatted$trailing"
                } else {
                    line
                }
            } else {
                line
            }
        }
        return lines.joinToString("\n")
    }

    private fun sanitizeAssignmentValue(raw: String, quoted: Boolean): String {
        val cleaned = raw.replace("\r", "").replace("\n", "")
        return if (quoted) {
            cleaned.replace("\\", "\\\\").replace("\"", "\\\"").replace("$", "\\$").replace("`", "\\`")
        } else {
            cleaned.filter { it.isDigit() }.ifEmpty { "0" }
        }
    }

    fun inspectScript(script: String, previousSyntaxOk: Boolean? = null, previousSyntaxMsg: String = ""): ScriptValidationResult {
        val bytes = script.toByteArray(Charsets.UTF_8)
        val lines = if (script.isEmpty()) 0 else script.count { it == '\n' } + 1
        val hasShebang = script.startsWith("#!")
        val hasMainDispatcher = script.contains("case \"\$1\" in") || script.contains("case \${1")
        val hasOpenPyEof = script.contains("<<'PYEOF'") && !script.contains("\nPYEOF")
        val endsMidLine = script.isNotEmpty() && !script.endsWith("\n") &&
            (script.trimEnd().endsWith("(\"could") || script.trimEnd().endsWith("(") || hasOpenPyEof)

        val isTruncated = hasOpenPyEof || (!hasMainDispatcher && bytes.size >= 99_000) || endsMidLine
        val detail = when {
            hasOpenPyEof -> "Unclosed heredoc <<'PYEOF' detected (script cuts off at ${bytes.size / 1000} KB before main dispatcher)."
            !hasMainDispatcher && bytes.size >= 99_000 -> "Script appears truncated near 100 KB and is missing the command dispatcher (case \"\$1\" in)."
            endsMidLine -> "Script ends mid-statement; import the full script file or pull it from Termux."
            !hasMainDispatcher -> "No top-level command dispatcher found; verify this is a complete smb script."
            else -> ""
        }

        return ScriptValidationResult(
            lineCount = lines,
            byteCount = bytes.size,
            sha256Short = sha256Short(bytes),
            hasShebang = hasShebang,
            hasMainDispatcher = hasMainDispatcher,
            isLikelyTruncated = isTruncated,
            truncationDetail = detail,
            bashSyntaxOk = previousSyntaxOk,
            bashSyntaxMessage = previousSyntaxMsg,
        )
    }

    fun sha256Short(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.take(4).joinToString("") { "%02x".format(it) }
    }

    fun computeCompactDiff(original: String, modified: String, contextLines: Int = 2): List<DiffLine> {
        if (original == modified) return emptyList()
        val oldLines = original.split("\n")
        val newLines = modified.split("\n")
        val maxLen = maxOf(oldLines.size, newLines.size)
        val changedIndices = mutableListOf<Int>()
        for (i in 0 until maxLen) {
            if (oldLines.getOrNull(i) != newLines.getOrNull(i)) {
                changedIndices.add(i)
            }
        }
        val include = mutableSetOf<Int>()
        for (idx in changedIndices) {
            for (c in (idx - contextLines)..(idx + contextLines)) {
                if (c in 0 until maxLen) include.add(c)
            }
        }
        val result = mutableListOf<DiffLine>()
        val sorted = include.sorted()
        var last = -2
        for (i in sorted) {
            if (i > last + 1 && last >= 0) {
                result.add(DiffLine(DiffKind.SAME, -1, "⋯"))
            }
            val o = oldLines.getOrNull(i)
            val n = newLines.getOrNull(i)
            if (o == n && o != null) {
                result.add(DiffLine(DiffKind.SAME, i + 1, o))
            } else {
                if (o != null) result.add(DiffLine(DiffKind.REMOVED, i + 1, o))
                if (n != null) result.add(DiffLine(DiffKind.ADDED, i + 1, n))
            }
            last = i
        }
        return result.take(200)
    }

    fun defaultActions(): List<com.example.data.model.ServerAction> = listOf(
        com.example.data.model.ServerAction(
            id = "start", label = "Start All", subtitle = "SMB + Web + Admin",
            scriptArgs = listOf("start"), group = com.example.data.model.ActionGroup.CORE,
        ),
        com.example.data.model.ServerAction(
            id = "stop", label = "Stop All", subtitle = "Halt servers",
            scriptArgs = listOf("stop"), group = com.example.data.model.ActionGroup.CORE,
            destructive = true,
            confirmMessage = "This stops SMB file sharing, the web page, and the admin panel.",
        ),
        com.example.data.model.ServerAction(
            id = "web", label = "Restart Web", subtitle = "Port 8080",
            scriptArgs = listOf("web"), group = com.example.data.model.ActionGroup.CORE,
        ),
        com.example.data.model.ServerAction(
            id = "admin", label = "Restart Admin", subtitle = "Port 8081",
            scriptArgs = listOf("admin"), group = com.example.data.model.ActionGroup.CORE,
        ),
        com.example.data.model.ServerAction(
            id = "status", label = "Status", subtitle = "Ports & addresses",
            scriptArgs = listOf("status"), group = com.example.data.model.ActionGroup.MONITOR,
        ),
        com.example.data.model.ServerAction(
            id = "test", label = "Self-Test", subtitle = "SMB & Web login",
            scriptArgs = listOf("test"), group = com.example.data.model.ActionGroup.MONITOR,
        ),
        com.example.data.model.ServerAction(
            id = "who", label = "Connected", subtitle = "Active clients",
            scriptArgs = listOf("who"), group = com.example.data.model.ActionGroup.MONITOR,
        ),
        com.example.data.model.ServerAction(
            id = "users", label = "Extra Users", subtitle = "List accounts",
            scriptArgs = listOf("users"), group = com.example.data.model.ActionGroup.MONITOR,
        ),
        com.example.data.model.ServerAction(
            id = "autostart_status", label = "Autostart", subtitle = "Check boot status",
            scriptArgs = listOf("autostart", "status"), group = com.example.data.model.ActionGroup.MONITOR,
        ),
        com.example.data.model.ServerAction(
            id = "conf", label = "Active Conf", subtitle = "Samba settings",
            scriptArgs = listOf("conf"), group = com.example.data.model.ActionGroup.MONITOR,
        ),
        com.example.data.model.ServerAction(
            id = "logs_smb", label = "SMB Log", subtitle = "Samba daemon",
            scriptArgs = listOf("logs"), group = com.example.data.model.ActionGroup.LOGS,
        ),
        com.example.data.model.ServerAction(
            id = "logs_web", label = "Web Log", subtitle = "FileBrowser",
            scriptArgs = listOf("logs", "web"), group = com.example.data.model.ActionGroup.LOGS,
        ),
        com.example.data.model.ServerAction(
            id = "logs_admin", label = "Admin Log", subtitle = "Audit trail",
            scriptArgs = listOf("logs", "admin"), group = com.example.data.model.ActionGroup.LOGS,
        ),
        com.example.data.model.ServerAction(
            id = "logs_install", label = "Install Log", subtitle = "Downloads",
            scriptArgs = listOf("logs", "install"), group = com.example.data.model.ActionGroup.LOGS,
        ),
        com.example.data.model.ServerAction(
            id = "webupdate", label = "Update Web", subtitle = "Fetch Quantum",
            scriptArgs = listOf("webupdate"), group = com.example.data.model.ActionGroup.MOVIES,
        ),
        com.example.data.model.ServerAction(
            id = "movies_check", label = "Movies Check", subtitle = "Scan codecs",
            scriptArgs = listOf("movies", "check"), group = com.example.data.model.ActionGroup.MOVIES,
        ),
        com.example.data.model.ServerAction(
            id = "movies_status", label = "Movies Status", subtitle = "Job progress",
            scriptArgs = listOf("movies", "status"), group = com.example.data.model.ActionGroup.MOVIES,
        ),
        com.example.data.model.ServerAction(
            id = "version", label = "Version", subtitle = "Script info",
            scriptArgs = listOf("version"), group = com.example.data.model.ActionGroup.MOVIES,
        ),
    )

    private data class QuotedVal(val value: String, val quoted: Boolean)
}
