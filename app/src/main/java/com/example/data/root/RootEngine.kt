package com.example.data.root

import com.example.data.model.CaptureItem
import com.example.data.model.DeviceTelemetry
import com.example.data.model.EncoderProbeItem
import com.example.data.model.ExtraUserFolder
import com.example.data.model.ExtraUserItem
import com.example.data.model.ExtraUserShare
import com.example.data.model.ExtraUsersSnapshot
import com.example.data.model.FolderListing
import com.example.data.model.LogStream
import com.example.data.model.MirrorDiagnostics
import com.example.data.model.RootInfo
import com.example.data.model.RootStatus
import com.example.data.model.RuntimeMode
import com.example.data.model.ScreenConfig
import com.example.data.model.ScriptConfig
import com.example.data.model.ServiceHealth
import com.example.data.model.UserSaveRequest
import com.example.data.model.WebAccessMode
import com.example.data.repo.ScriptRepository
import com.topjohnwu.superuser.CallbackList
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

data class ExecutionResult(
    val exitCode: Int,
    val wasCancelled: Boolean,
    val stdoutCount: Int,
    val stderrCount: Int,
)

interface RootEngine {
    suspend fun requestRootAndProbe(termuxPrefix: String, forceRetry: Boolean = false): RootInfo
    suspend fun checkScriptSyntax(scriptFile: File, termuxPrefix: String): Pair<Boolean, String>
    suspend fun deployScriptToTermux(scriptFile: File, termuxPrefix: String): Result<String>
    suspend fun pullScriptFromTermux(termuxPrefix: String): Result<String>
    suspend fun executeCommandStreaming(
        command: String,
        termuxPrefix: String,
        jobScriptFile: File,
        pidFilePath: String,
        useTermuxEnv: Boolean,
        onLine: (LogStream, String) -> Unit,
    ): ExecutionResult
    suspend fun cancelRunningProcess(pidFilePath: String): Boolean
    suspend fun probeTelemetry(config: ScriptConfig, termuxPrefix: String): DeviceTelemetry
    suspend fun setWakeLock(enable: Boolean, termuxPrefix: String): Result<String>
    suspend fun syncScreenConfig(
        config: ScreenConfig,
        termuxPrefix: String,
        applySystemToggles: Boolean = true,
    ): Result<String>
    suspend fun captureScreenSnapshot(): Result<String>
    suspend fun recordScreenClip(seconds: Int, config: ScreenConfig): Result<String>
    suspend fun listScreenCaptures(termuxPrefix: String): List<CaptureItem>
    suspend fun deleteScreenCapture(path: String): Result<Unit>
    suspend fun probeMirrorDiagnostics(termuxPrefix: String, apkPath: String): MirrorDiagnostics
    suspend fun setAdbTcpEnabled(enable: Boolean, port: Int = 5555): Result<Boolean>
    suspend fun bootstrapStandaloneRuntime(
        archiveFile: File,
        arch: String,
        termuxPrefix: String,
        onProgress: (String) -> Unit = {},
    ): Result<String>
    suspend fun syncBootAutostart(enable: Boolean, termuxPrefix: String): Result<Boolean>
    suspend fun listExtraUsers(termuxPrefix: String): Result<ExtraUsersSnapshot>
    suspend fun saveExtraUser(request: UserSaveRequest, termuxPrefix: String): Result<String>
    suspend fun toggleExtraUser(name: String, disabled: Boolean, termuxPrefix: String): Result<String>
    suspend fun deleteExtraUser(name: String, termuxPrefix: String): Result<String>
    suspend fun browseStorageFolders(path: String, termuxPrefix: String): Result<FolderListing>
    suspend fun syncExtraUsersWeb(termuxPrefix: String): Result<String>
}

/**
 * Production root execution engine powered by topjohnwu's libsu 6.0.0.
 *
 * Key hardening:
 * - Never leaves a stale cached non-root `sh` shell blocking future Magisk su prompts.
 * - Never overwrites/closes libsu's global MainShell with Shell.Builder.create().build().
 * - Runs job scripts synchronously inside the libsu shell (never detaching with `setsid`) so
 *   stdout/stderr stream in real time and exit codes are always accurate.
 * - Uses a direct synchronous Executor on CallbackList so every StreamGobbler line is delivered
 *   before Shell.Job.exec() returns (zero dropped trailing lines).
 * - Dispatches cancel signals over an isolated ProcessBuilder(suPath, "-c", ...) walking /proc
 *   descendant PIDs so cancellation never blocks behind the running MainShell task.
 */
class LibsuRootEngine : RootEngine {

    // StreamGobbler threads already run off the main thread and are joined by JobTask.exec().
    // Running callbacks directly on the gobbler thread guarantees zero async race with flushLogsNow().
    private val directExecutor = Executor { runnable -> runnable.run() }

    @Volatile
    private var cancelRequested = false

    @Volatile
    private var activeJobScriptName: String? = null

    @Volatile
    private var activeJobToken: String? = null

    @Volatile
    private var activeJobPidFile: String? = null

    @Volatile
    private var detectedSuBinary: String? = null

    private fun isStandalonePrefix(prefix: String): Boolean =
        prefix.trimEnd('/') != ScriptRepository.LEGACY_TERMUX_PREFIX

    private fun runtimeRootFor(prefix: String): String =
        File(prefix).parentFile?.absolutePath ?: ScriptRepository.STANDALONE_RUNTIME_ROOT

    private fun findSuBinary(): String {
        detectedSuBinary?.let { if (runCatching { File(it).canExecute() }.getOrDefault(false)) return it }
        val candidates = listOf(
            "/sbin/su",
            "/system/bin/su",
            "/system/xbin/su",
            "/debug_ramdisk/su",
            "/data/adb/ksu/bin/su",
            "/data/adb/ap/bin/su",
            "/su/bin/su",
            "/vendor/bin/su",
            "/magisk/.core/bin/su",
        )
        for (path in candidates) {
            if (runCatching { File(path).exists() }.getOrDefault(false)) {
                detectedSuBinary = path
                return path
            }
        }
        val pathEnv = System.getenv("PATH").orEmpty()
        for (dir in pathEnv.split(':')) {
            if (dir.isBlank()) continue
            val candidate = File(dir, "su")
            if (runCatching { candidate.exists() }.getOrDefault(false)) {
                detectedSuBinary = candidate.absolutePath
                return candidate.absolutePath
            }
        }
        return "su"
    }

    private fun resetIfNonRootShell() {
        runCatching {
            val cached = Shell.getCachedShell()
            if (cached != null && !cached.isRoot) {
                cached.close()
            }
        }
    }

    private fun obtainRootShellOrNull(forceRetry: Boolean): Shell? {
        if (forceRetry) {
            resetIfNonRootShell()
        }
        val shell = try {
            Shell.getShell()
        } catch (_: Throwable) {
            null
        }
        if (shell != null && shell.isRoot && shell.isAlive) {
            return shell
        }
        // Close dead or non-root cached shell so the next attempt genuinely asks Magisk.
        runCatching { shell?.close() }
        return null
    }

    private fun probeDirectSuFallback(): String? {
        val suBin = findSuBinary()
        return runCatching {
            val proc = ProcessBuilder(suBin, "-c", "id")
                .redirectErrorStream(true)
                .start()
            val out = proc.inputStream.bufferedReader().use { it.readText() }.trim()
            val finished = proc.waitFor(15, TimeUnit.SECONDS)
            if (!finished) {
                proc.destroyForcibly()
                return@runCatching "Timed out waiting for $suBin approval (check Magisk Superuser tab)."
            }
            if (out.contains("uid=0")) {
                null
            } else {
                "$suBin returned: ${out.ifEmpty { "exit ${proc.exitValue()}" }}"
            }
        }.getOrElse { err ->
            "Could not run $suBin: ${err.message ?: err.javaClass.simpleName}"
        }
    }

    override suspend fun requestRootAndProbe(termuxPrefix: String, forceRetry: Boolean): RootInfo =
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val suPath = findSuBinary()
            try {
                val shell = obtainRootShellOrNull(forceRetry = true)
                if (shell == null || !shell.isRoot) {
                    val directDiag = probeDirectSuFallback()
                    val msg = if (directDiag == null) {
                        val retryShell = obtainRootShellOrNull(forceRetry = true)
                        if (retryShell != null && retryShell.isRoot) {
                            return@withContext runEnvironmentProbe(termuxPrefix, now, suPath)
                        }
                        "Direct $suPath succeeded, but libsu could not open a root session. " +
                            "Check Magisk -> Superuser -> RootSMB and restart the app."
                    } else {
                        "Superuser access was not granted.\n" +
                            "• Magisk: open Magisk -> Superuser -> enable RootSMB\n" +
                            "• KernelSU / APatch: allow RootSMB in Superuser\n" +
                            "• Details: $directDiag"
                    }
                    return@withContext RootInfo(
                        status = RootStatus.DENIED,
                        errorMessage = msg,
                        lastCheckedMs = now,
                    )
                }
                runEnvironmentProbe(termuxPrefix, now, suPath)
            } catch (t: Throwable) {
                RootInfo(
                    status = RootStatus.UNAVAILABLE,
                    errorMessage = "Root init error ($suPath): ${t.message ?: t.javaClass.simpleName}",
                    lastCheckedMs = now,
                )
            }
        }

    private fun runEnvironmentProbe(termuxPrefix: String, now: Long, suPath: String): RootInfo {
        val standalone = isStandalonePrefix(termuxPrefix)
        val runtimeRoot = runtimeRootFor(termuxPrefix)
        val rootfsDir = "$runtimeRoot/rootfs"
        val safePrefix = shellQuote(termuxPrefix)
        val safeRootfs = shellQuote(rootfsDir)
        val probeCmd = if (standalone) {
            """
            echo "UID=$(id 2>/dev/null)"
            echo "SELINUX=$(getenforce 2>/dev/null || echo Unknown)"
            echo "KERNEL=$(uname -r 2>/dev/null || echo Unknown)"
            echo "SU_VER=$(su -V 2>/dev/null || su -v 2>/dev/null | head -n1 || echo Unknown)"
            if [ -d /data/adb/ksu ]; then echo "MGR=KernelSU"
            elif [ -d /data/adb/ap ]; then echo "MGR=APatch"
            elif [ -d /data/adb/magisk ] || command -v magisk >/dev/null 2>&1; then echo "MGR=Magisk"
            else echo "MGR=Root (su)"; fi
            if [ -f $safeRootfs/etc/alpine-release ]; then echo "TERMUX=1"; else echo "TERMUX=0"; fi
            if [ -x $safeRootfs/bin/bash ] && [ -x $safePrefix/bin/smb-chroot ]; then echo "BASH=1"; else echo "BASH=0"; fi
            if [ -x $safeRootfs/bin/bash ] && [ -x $safeRootfs/usr/sbin/smbd ] && [ -x $safeRootfs/usr/bin/smbpasswd ] && [ -x $safeRootfs/usr/bin/python3 ] && [ -x $safeRootfs/usr/bin/curl ]; then
              echo "PKGS=1"
            else
              echo "PKGS=0"
            fi
            if [ -x $safeRootfs/usr/bin/ffmpeg ] || [ -x $safePrefix/bin/ffmpeg ]; then echo "FFMPEG=1"; else echo "FFMPEG=0"; fi
            if [ -f $safePrefix/bin/smb ]; then
              echo "SMB=1"
              echo "SMB_SIZE=$(wc -c < $safePrefix/bin/smb 2>/dev/null | tr -d ' ')"
              SMB_VER=$(grep -oE 'A30s file server manager \(v[0-9]+\)' $safePrefix/bin/smb 2>/dev/null | grep -oE 'v[0-9]+' | head -n1)
              [ -z "${'$'}SMB_VER" ] && SMB_VER=$(grep -oE 'echo "smb v[0-9]+"' $safePrefix/bin/smb 2>/dev/null | grep -oE 'v[0-9]+' | head -n1)
              SMB_REV=$(grep -oE '# smb-rev: [0-9]+' $safePrefix/bin/smb 2>/dev/null | grep -oE '[0-9]+' | head -n1)
              SMB_PATCH=$(grep -oE '# smb-patch: [0-9]+' $safePrefix/bin/smb 2>/dev/null | grep -oE '[0-9]+' | head -n1)
              echo "SMB_VER=${'$'}SMB_VER"
              echo "SMB_REV=${'$'}{SMB_REV:-0}"
              echo "SMB_PATCH=${'$'}{SMB_PATCH:-0}"
            else
              echo "SMB=0"
              echo "SMB_SIZE=0"
              echo "SMB_VER="
              echo "SMB_REV=0"
              echo "SMB_PATCH=0"
            fi
            """.trimIndent()
        } else {
            """
            echo "UID=$(id 2>/dev/null)"
            echo "SELINUX=$(getenforce 2>/dev/null || echo Unknown)"
            echo "KERNEL=$(uname -r 2>/dev/null || echo Unknown)"
            echo "SU_VER=$(su -V 2>/dev/null || su -v 2>/dev/null | head -n1 || echo Unknown)"
            if [ -d /data/adb/ksu ]; then echo "MGR=KernelSU"
            elif [ -d /data/adb/ap ]; then echo "MGR=APatch"
            elif [ -d /data/adb/magisk ] || command -v magisk >/dev/null 2>&1; then echo "MGR=Magisk"
            else echo "MGR=Root (su)"; fi
            if [ -d $safePrefix ]; then echo "TERMUX=1"; else echo "TERMUX=0"; fi
            if [ -x $safePrefix/bin/bash ]; then echo "BASH=1"; else echo "BASH=0"; fi
            if [ -x $safePrefix/bin/smbd ] && [ -x $safePrefix/bin/python3 ]; then echo "PKGS=1"; else echo "PKGS=0"; fi
            if [ -x $safePrefix/bin/ffmpeg ]; then echo "FFMPEG=1"; else echo "FFMPEG=0"; fi
            if [ -f $safePrefix/bin/smb ]; then
              echo "SMB=1"
              echo "SMB_SIZE=$(wc -c < $safePrefix/bin/smb 2>/dev/null | tr -d ' ')"
              SMB_VER=$(grep -oE 'A30s file server manager \(v[0-9]+\)' $safePrefix/bin/smb 2>/dev/null | grep -oE 'v[0-9]+' | head -n1)
              [ -z "${'$'}SMB_VER" ] && SMB_VER=$(grep -oE 'echo "smb v[0-9]+"' $safePrefix/bin/smb 2>/dev/null | grep -oE 'v[0-9]+' | head -n1)
              SMB_REV=$(grep -oE '# smb-rev: [0-9]+' $safePrefix/bin/smb 2>/dev/null | grep -oE '[0-9]+' | head -n1)
              SMB_PATCH=$(grep -oE '# smb-patch: [0-9]+' $safePrefix/bin/smb 2>/dev/null | grep -oE '[0-9]+' | head -n1)
              echo "SMB_VER=${'$'}SMB_VER"
              echo "SMB_REV=${'$'}{SMB_REV:-0}"
              echo "SMB_PATCH=${'$'}{SMB_PATCH:-0}"
            else
              echo "SMB=0"
              echo "SMB_SIZE=0"
              echo "SMB_VER="
              echo "SMB_REV=0"
              echo "SMB_PATCH=0"
            fi
            """.trimIndent()
        }
        val result = Shell.cmd(probeCmd).exec()
        val map = mutableMapOf<String, String>()
        for (line in result.out) {
            val idx = line.indexOf('=')
            if (idx > 0) {
                map[line.substring(0, idx)] = line.substring(idx + 1).trim()
            }
        }
        val suVer = map["SU_VER"]?.takeIf { it.isNotBlank() && it != "Unknown" }
        val mgrBase = map["MGR"] ?: "Root ($suPath)"
        return RootInfo(
            status = RootStatus.GRANTED,
            uidLine = map["UID"] ?: "uid=0(root)",
            suManager = if (suVer != null) "$mgrBase ($suVer)" else mgrBase,
            selinux = map["SELINUX"] ?: "Unknown",
            kernel = map["KERNEL"] ?: "",
            runtimeMode = if (standalone) RuntimeMode.STANDALONE else RuntimeMode.TERMUX,
            termuxInstalled = map["TERMUX"] == "1",
            termuxBashAvailable = map["BASH"] == "1",
            standalonePackagesReady = map["PKGS"] == "1",
            ffmpegInstalled = map["FFMPEG"] == "1",
            termuxScriptInstalled = map["SMB"] == "1",
            termuxScriptSizeBytes = map["SMB_SIZE"]?.toLongOrNull() ?: 0L,
            termuxScriptVersion = map["SMB_VER"].orEmpty(),
            termuxScriptRev = map["SMB_REV"]?.toIntOrNull() ?: 0,
            termuxScriptPatch = map["SMB_PATCH"]?.toIntOrNull() ?: 0,
            lastCheckedMs = now,
        )
    }

    override suspend fun checkScriptSyntax(scriptFile: File, termuxPrefix: String): Pair<Boolean, String> =
        withContext(Dispatchers.IO) {
            try {
                if (!scriptFile.exists() || scriptFile.length() == 0L) {
                    return@withContext false to "Script file is missing or empty."
                }
                val safeScript = shellQuote(scriptFile.absolutePath)
                val safePrefix = shellQuote(termuxPrefix)
                val standalone = isStandalonePrefix(termuxPrefix)
                val shell = obtainRootShellOrNull(forceRetry = false)
                if (shell != null && shell.isRoot) {
                    val cmd = if (standalone) {
                        val safeRootfs = shellQuote("${runtimeRootFor(termuxPrefix)}/rootfs")
                        val safePrefix = shellQuote(termuxPrefix)
                        """
                        run_to() { if command -v timeout >/dev/null 2>&1; then timeout "${'$'}@"; else shift; "${'$'}@"; fi; }
                        if [ -x $safePrefix/bin/smb-chroot ] && [ -x $safeRootfs/bin/bash ]; then
                          mkdir -p $safePrefix/tmp 2>/dev/null || true
                          SYNTAX_TMP="$termuxPrefix/tmp/smb_syntax_${'$'}${'$'}.sh"
                          cp -f $safeScript "${'$'}SYNTAX_TMP" 2>/dev/null || true
                          run_to 20 $safePrefix/bin/smb-chroot /bin/bash -n "${'$'}SYNTAX_TMP"
                          RC=${'$'}?
                          rm -f "${'$'}SYNTAX_TMP" 2>/dev/null || true
                          exit ${'$'}RC
                        elif [ -x /system/bin/sh ]; then
                          run_to 15 /system/bin/sh -n $safeScript
                        fi
                        """.trimIndent()
                    } else {
                        """
                        run_to() { if command -v timeout >/dev/null 2>&1; then timeout "${'$'}@"; else shift; "${'$'}@"; fi; }
                        if [ -x $safePrefix/bin/bash ]; then
                          LD_LIBRARY_PATH=$safePrefix/lib run_to 15 $safePrefix/bin/bash -n $safeScript
                        else
                          run_to 15 /system/bin/sh -n $safeScript
                        fi
                        """.trimIndent()
                    }
                    val res = Shell.cmd(cmd).exec()
                    val msg = (res.out + res.err).joinToString("\n").trim()
                    if (res.isSuccess) true to "Syntax check passed (exit 0)."
                    else false to msg.ifEmpty { "Syntax check failed (exit ${res.code})." }
                } else {
                    val proc = ProcessBuilder("/system/bin/sh", "-n", scriptFile.absolutePath)
                        .redirectErrorStream(true)
                        .start()
                    val out = proc.inputStream.bufferedReader().use { it.readText() }.trim()
                    val code = proc.waitFor()
                    if (code == 0) true to "sh -n syntax check passed (grant root for full bash -n)."
                    else false to out.ifEmpty { "Syntax check failed (exit $code)." }
                }
            } catch (t: Throwable) {
                false to (t.message ?: "Unable to run syntax check.")
            }
        }

    override suspend fun deployScriptToTermux(scriptFile: File, termuxPrefix: String): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                if (!scriptFile.exists() || scriptFile.length() == 0L) {
                    return@withContext Result.failure(IllegalStateException("Staged script file is missing or empty."))
                }
                val shell = obtainRootShellOrNull(forceRetry = true)
                    ?: return@withContext Result.failure(IllegalStateException("Root access is required to deploy server script."))
                if (!shell.isRoot) {
                    return@withContext Result.failure(IllegalStateException("Root access is required to deploy server script."))
                }
                val standalone = isStandalonePrefix(termuxPrefix)
                val safeSrc = shellQuote(scriptFile.absolutePath)
                val safePrefix = shellQuote(termuxPrefix)
                val runtimeRoot = runtimeRootFor(termuxPrefix)
                val safeRootfs = shellQuote("$runtimeRoot/rootfs")
                val safeHome = shellQuote("$runtimeRoot/home")
                val deployCmd = """
                    set -e
                    run_to() { if command -v timeout >/dev/null 2>&1; then timeout "${'$'}@"; else shift; "${'$'}@"; fi; }
                    PREFIX=$safePrefix
                    DEST="${'$'}PREFIX/bin/smb"
                    if [ ! -r $safeSrc ] || [ ! -s $safeSrc ]; then
                      echo "Source script is unreadable or empty: $safeSrc" >&2
                      exit 3
                    fi
                    ${if (standalone) {
                        val safeChrootScript = shellQuote(buildChrootWrapperScript(termuxPrefix, runtimeRoot, "$runtimeRoot/rootfs", "$runtimeRoot/home"))
                        """
                    mkdir -p "${'$'}PREFIX/bin" "${'$'}PREFIX/tmp" "${'$'}PREFIX/var/lib/a30s-admin" $safeHome
                    if [ -f $safeRootfs/etc/alpine-release ]; then
                      printf '%s\n' $safeChrootScript > "${'$'}PREFIX/bin/smb-chroot.new"
                      chmod 755 "${'$'}PREFIX/bin/smb-chroot.new"
                      mv -f "${'$'}PREFIX/bin/smb-chroot.new" "${'$'}PREFIX/bin/smb-chroot"
                    fi
                    if [ -x "${'$'}PREFIX/bin/smb-chroot" ] && [ -x $safeRootfs/bin/bash ]; then
                      cp -f $safeSrc "${'$'}PREFIX/tmp/smb.syntax.sh"
                      run_to 20 "${'$'}PREFIX/bin/smb-chroot" /bin/bash -n "${'$'}PREFIX/tmp/smb.syntax.sh"
                      rm -f "${'$'}PREFIX/tmp/smb.syntax.sh"
                    fi
                    """
                    } else """
                    if [ ! -d "${'$'}PREFIX/bin" ]; then
                      echo "Termux bin directory not found: ${'$'}PREFIX/bin" >&2
                      exit 2
                    fi
                    if [ -x "${'$'}PREFIX/bin/bash" ]; then
                      LD_LIBRARY_PATH="${'$'}PREFIX/lib" run_to 15 "${'$'}PREFIX/bin/bash" -n $safeSrc
                    fi
                    """}
                    OWNER=$(stat -c '%u:%g' "${'$'}PREFIX" 2>/dev/null || echo "")
                    if [ -f "${'$'}DEST" ]; then
                      cp -f "${'$'}DEST" "${'$'}DEST.bak"
                      if [ -n "${'$'}OWNER" ] && [ "${if (standalone) "0" else "1"}" = "1" ]; then
                        chown "${'$'}OWNER" "${'$'}DEST.bak" 2>/dev/null || true
                      fi
                      chmod 755 "${'$'}DEST.bak" 2>/dev/null || true
                    fi
                    cp -f $safeSrc "${'$'}DEST.new"
                    if [ -n "${'$'}OWNER" ] && [ "${if (standalone) "0" else "1"}" = "1" ]; then
                      chown "${'$'}OWNER" "${'$'}DEST.new" 2>/dev/null || true
                    fi
                    chmod 755 "${'$'}DEST.new"
                    mv -f "${'$'}DEST.new" "${'$'}DEST"
                    if [ ! -s "${'$'}DEST" ]; then
                      echo "Installed script is missing or empty after move: ${'$'}DEST" >&2
                      exit 4
                    fi
                    SIZE=$(wc -c < "${'$'}DEST" | tr -d '[:space:]')
                    REV=$(head -n 20 "${'$'}DEST" | sed -n 's/^# smb-rev: *\([0-9][0-9]*\).*/\1/p' | head -n1)
                    REV_NOTE=""
                    if [ -n "${'$'}REV" ]; then
                      REV_NOTE=" [rev ${'$'}REV]"
                    fi
                    STAGED_APK="${'$'}PREFIX/var/lib/a30s-admin/ScreenAgent.apk"
                    APK_SRC=""
                    for _cand in /data/app/com.aistudio.rootsmb.kqvxtr*/base.apk /data/app/~~*/com.aistudio.rootsmb.kqvxtr*/base.apk; do
                      if [ -f "${'$'}_cand" ] && [ -s "${'$'}_cand" ]; then
                        APK_SRC="${'$'}_cand"
                        break
                      fi
                    done
                    if [ -z "${'$'}APK_SRC" ]; then
                      APK_SRC=$(/system/bin/pm path com.aistudio.rootsmb.kqvxtr 2>/dev/null | head -n1 | cut -d: -f2 | tr -d '[:space:]')
                    fi
                    if [ -n "${'$'}APK_SRC" ] && [ -f "${'$'}APK_SRC" ] && [ -s "${'$'}APK_SRC" ]; then
                      SRC_SZ=$(stat -c '%s' "${'$'}APK_SRC" 2>/dev/null || wc -c < "${'$'}APK_SRC" 2>/dev/null || echo 0)
                      DST_SZ=$(stat -c '%s' "${'$'}STAGED_APK" 2>/dev/null || wc -c < "${'$'}STAGED_APK" 2>/dev/null || echo 0)
                      if [ ! -f "${'$'}STAGED_APK" ] || [ "${'$'}APK_SRC" -nt "${'$'}STAGED_APK" ] || [ "${'$'}SRC_SZ" != "${'$'}DST_SZ" ]; then
                        mkdir -p "${'$'}PREFIX/var/lib/a30s-admin" 2>/dev/null || true
                        cp -f "${'$'}APK_SRC" "${'$'}STAGED_APK.tmp" 2>/dev/null && \
                          chmod 444 "${'$'}STAGED_APK.tmp" 2>/dev/null && \
                          mv -f "${'$'}STAGED_APK.tmp" "${'$'}STAGED_APK" 2>/dev/null || true
                      else
                        chmod 444 "${'$'}STAGED_APK" 2>/dev/null || true
                      fi
                    fi
                    ADMIN_NOTE=""
                    ADMIN_PID_FILE="${'$'}PREFIX/var/lib/a30s-admin/admin.pid"
                    ADMIN_ALIVE=0
                    if [ -f "${'$'}ADMIN_PID_FILE" ]; then
                      APID=$(cat "${'$'}ADMIN_PID_FILE" 2>/dev/null | tr -d '[:space:]')
                      if [ -n "${'$'}APID" ] && kill -0 "${'$'}APID" 2>/dev/null; then
                        ADMIN_ALIVE=1
                      fi
                    fi
                    if [ "${'$'}ADMIN_ALIVE" = "0" ] && pgrep -f '[s]mbadmin\.py serve' >/dev/null 2>&1; then
                      ADMIN_ALIVE=1
                    fi
                    if [ "${'$'}ADMIN_ALIVE" = "1" ] && ( ${if (standalone) "[ -x \"${'$'}PREFIX/bin/smb-chroot\" ] && [ -x $safeRootfs/bin/bash ]" else "[ -x \"${'$'}PREFIX/bin/bash\" ]"} ); then
                      export PREFIX=$safePrefix HOME=$safeHome TMPDIR="${'$'}PREFIX/tmp" LANG="en_US.UTF-8" TERM="dumb"
                      ${if (standalone) """
                      unset LD_LIBRARY_PATH
                      export PATH="${'$'}PREFIX/bin:/system/bin:/system/xbin:/vendor/bin"
                      RST_LOG="${'$'}PREFIX/tmp/rootsmb_admin_restart.log"
                      : > "${'$'}RST_LOG" 2>/dev/null || true
                      if [ -x "${'$'}PREFIX/bin/smb-chroot" ] && [ -x $safeRootfs/bin/bash ]; then
                        run_to 25 "${'$'}PREFIX/bin/smb-chroot" /bin/bash "${'$'}DEST" admin restart </dev/null >"${'$'}RST_LOG" 2>&1
                        ADMIN_RC=$?
                      else
                        run_to 25 "${'$'}PREFIX/bin/bash" "${'$'}DEST" admin restart </dev/null >"${'$'}RST_LOG" 2>&1
                        ADMIN_RC=$?
                      fi
                      """ else """
                      export PATH="${'$'}PREFIX/bin:${'$'}PREFIX/bin/applets:/system/bin:/system/xbin:/vendor/bin"
                      export LD_LIBRARY_PATH="${'$'}PREFIX/lib"
                      mkdir -p "${'$'}PREFIX/tmp" 2>/dev/null || true
                      RST_LOG="${'$'}PREFIX/tmp/rootsmb_admin_restart.log"
                      : > "${'$'}RST_LOG" 2>/dev/null || true
                      if command -v setsid >/dev/null 2>&1; then
                        run_to 25 setsid "${'$'}PREFIX/bin/bash" "${'$'}DEST" admin restart </dev/null >"${'$'}RST_LOG" 2>&1
                        ADMIN_RC=$?
                      else
                        run_to 25 "${'$'}PREFIX/bin/bash" "${'$'}DEST" admin restart </dev/null >"${'$'}RST_LOG" 2>&1
                        ADMIN_RC=$?
                      fi
                      """}
                      if [ "${'$'}ADMIN_RC" -eq 0 ]; then
                        ADMIN_NOTE=" and restarted live Admin daemon"
                      else
                        SHORT_ERR=$(head -n 4 "${'$'}RST_LOG" 2>/dev/null | tr '\n' ' ' | cut -c1-140)
                        ADMIN_NOTE=" (warning: Admin restart exited ${'$'}ADMIN_RC: ${'$'}SHORT_ERR)"
                      fi
                      rm -f "${'$'}RST_LOG" 2>/dev/null || true
                    fi
                    echo "Deployed ${'$'}SIZE bytes${'$'}REV_NOTE to ${'$'}DEST (backup saved at ${'$'}DEST.bak)${'$'}ADMIN_NOTE"
                """.trimIndent()
                val res = Shell.cmd(deployCmd).exec()
                val out = res.out.joinToString("\n").trim()
                val err = res.err.joinToString("\n").trim()
                if (res.isSuccess) {
                    Result.success(out.ifEmpty { "Deployed to $termuxPrefix/bin/smb" })
                } else {
                    Result.failure(IllegalStateException(err.ifEmpty { out.ifEmpty { "Deploy failed (exit ${res.code})" } }))
                }
            } catch (t: Throwable) {
                Result.failure(t)
            }
        }

    override suspend fun pullScriptFromTermux(termuxPrefix: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val shell = obtainRootShellOrNull(forceRetry = true)
                ?: return@withContext Result.failure(IllegalStateException("Root access is required to read from Termux."))
            if (!shell.isRoot) {
                return@withContext Result.failure(IllegalStateException("Root access is required to read from Termux."))
            }
            val safePrefix = shellQuote(termuxPrefix)
            val res = Shell.cmd("cat $safePrefix/bin/smb").exec()
            if (res.isSuccess && res.out.isNotEmpty()) {
                Result.success(res.out.joinToString("\n") + "\n")
            } else {
                val msg = res.err.joinToString("\n").trim()
                Result.failure(IllegalStateException(msg.ifEmpty { "$termuxPrefix/bin/smb not found or empty." }))
            }
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    override suspend fun executeCommandStreaming(
        command: String,
        termuxPrefix: String,
        jobScriptFile: File,
        pidFilePath: String,
        useTermuxEnv: Boolean,
        onLine: (LogStream, String) -> Unit,
    ): ExecutionResult = withContext(Dispatchers.IO) {
        cancelRequested = false
        val stdoutCount = AtomicInteger(0)
        val stderrCount = AtomicInteger(0)

        val shell = obtainRootShellOrNull(forceRetry = true)
        if (shell == null || !shell.isRoot) {
            onLine(LogStream.STDERR, "Root access not granted. Tap 'Grant Root Access' and approve in Magisk.")
            return@withContext ExecutionResult(exitCode = 126, wasCancelled = false, stdoutCount = 0, stderrCount = 1)
        }

        val safePrefix = shellQuote(termuxPrefix)
        val termuxHome = File(termuxPrefix).parentFile?.let { File(it, "home").absolutePath }
            ?: (termuxPrefix.substringBeforeLast("/usr") + "/home")
        val safeHome = shellQuote(termuxHome)
        val safePidFile = shellQuote(pidFilePath)

        // Use a dedicated temp script file + unique token per execution so rapid runs never collide
        // and cancellation can reliably match the job and all descendant/chroot processes.
        val jobNonce = "${System.nanoTime()}"
        val jobToken = "rs_$jobNonce"
        val uniqueJobFile = File(
            jobScriptFile.parentFile ?: jobScriptFile.absoluteFile.parentFile,
            "rootsmb_job_${jobNonce}.sh",
        )
        activeJobScriptName = uniqueJobFile.name
        activeJobToken = jobToken
        activeJobPidFile = pidFilePath

        val standalone = isStandalonePrefix(termuxPrefix)
        val envHeader = if (useTermuxEnv && standalone) {
            """
            export PREFIX=$safePrefix
            export HOME=$safeHome
            export TMPDIR="${'$'}PREFIX/tmp"
            export LANG="C.UTF-8"
            export TERM="dumb"
            export PATH="${'$'}PREFIX/bin:/system/bin:/system/xbin:/vendor/bin"
            unset LD_LIBRARY_PATH
            mkdir -p "${'$'}TMPDIR" 2>/dev/null || true
            """.trimIndent()
        } else if (useTermuxEnv) {
            """
            export PREFIX=$safePrefix
            export HOME=$safeHome
            export TMPDIR="${'$'}PREFIX/tmp"
            export LANG="en_US.UTF-8"
            export TERM="dumb"
            export PATH="${'$'}PREFIX/bin:${'$'}PREFIX/bin/applets:/system/bin:/system/xbin:/vendor/bin"
            export LD_LIBRARY_PATH="${'$'}PREFIX/lib"
            mkdir -p "${'$'}TMPDIR" 2>/dev/null || true
            """.trimIndent()
        } else {
            """
            export PREFIX=$safePrefix
            export HOME=$safeHome
            export TERM="dumb"
            export PATH="/system/bin:/system/xbin:/vendor/bin:${'$'}PREFIX/bin:${'$'}PREFIX/bin/applets"
            unset LD_LIBRARY_PATH
            """.trimIndent()
        }

        val safeJobToken = shellQuote(jobToken)
        val scriptBody = buildString {
            appendLine("#!/system/bin/sh")
            appendLine("echo \$\$ > $safePidFile")
            appendLine("export ROOTSMB_JOB_TOKEN=$safeJobToken")
            appendLine(envHeader)
            appendLine(command)
            appendLine("RC=\$?")
            appendLine("rm -f $safePidFile")
            appendLine("exit \$RC")
        }

        try {
            uniqueJobFile.parentFile?.mkdirs()
            uniqueJobFile.writeText(scriptBody, Charsets.UTF_8)
            uniqueJobFile.setExecutable(true, true)
        } catch (t: Throwable) {
            onLine(LogStream.STDERR, "Could not stage job script: ${t.message}")
            return@withContext ExecutionResult(exitCode = 1, wasCancelled = false, stdoutCount = 0, stderrCount = 1)
        }

        val emitNormalized: (LogStream, AtomicInteger, String) -> Unit = { stream, counter, raw ->
            val cleaned = cleanTerminalLine(raw)
            // Split carriage-return progress updates cleanly into separate readable lines if non-blank.
            val parts = if (cleaned.contains('\r')) {
                cleaned.split('\r').map { it.trimEnd() }.filter { it.isNotEmpty() }.ifEmpty { listOf("") }
            } else {
                listOf(cleaned)
            }
            for (part in parts) {
                counter.incrementAndGet()
                onLine(stream, part)
            }
        }

        val stdoutList = object : CallbackList<String>(directExecutor) {
            override fun onAddElement(e: String) {
                emitNormalized(LogStream.STDOUT, stdoutCount, e)
            }
        }
        val stderrList = object : CallbackList<String>(directExecutor) {
            override fun onAddElement(e: String) {
                emitNormalized(LogStream.STDERR, stderrCount, e)
            }
        }

        val safeJobPath = shellQuote(uniqueJobFile.absolutePath)
        // Execute directly inside libsu's root shell (NO `setsid`, which detaches and drops output!).
        val runCmd = "/system/bin/sh $safeJobPath"

        try {
            val result = shell.newJob()
                .add(runCmd)
                .to(stdoutList, stderrList)
                .exec()
            val wasCancelled = cancelRequested
            ExecutionResult(
                exitCode = if (wasCancelled && (result.code == 0 || result.code == -1)) 130 else result.code,
                wasCancelled = wasCancelled,
                stdoutCount = stdoutCount.get(),
                stderrCount = stderrCount.get(),
            )
        } catch (t: Throwable) {
            if (!cancelRequested) {
                stderrCount.incrementAndGet()
                onLine(LogStream.STDERR, "libsu execution error: ${t.message ?: t.javaClass.simpleName}")
            }
            ExecutionResult(
                exitCode = if (cancelRequested) 130 else -1,
                wasCancelled = cancelRequested,
                stdoutCount = stdoutCount.get(),
                stderrCount = stderrCount.get(),
            )
        } finally {
            if (activeJobToken == jobToken) {
                activeJobScriptName = null
                activeJobToken = null
                activeJobPidFile = null
            }
            runCatching { File(pidFilePath).delete() }
            runCatching { uniqueJobFile.delete() }
        }
    }

    override suspend fun cancelRunningProcess(pidFilePath: String): Boolean = withContext(Dispatchers.IO) {
        cancelRequested = true
        val effectivePidFile = pidFilePath.ifBlank { activeJobPidFile.orEmpty() }
        val scriptName = activeJobScriptName
        val jobToken = activeJobToken
        val killScript = buildKillCommandScript(
            pidFilePath = effectivePidFile,
            jobScriptName = scriptName,
            jobToken = jobToken,
        )

        val parentDir = File(effectivePidFile).parentFile
            ?: File(System.getProperty("java.io.tmpdir") ?: "/data/local/tmp")
        val killerFile = File(parentDir, "rootsmb_kill_${System.nanoTime()}.sh")
        val stagedOk = runCatching {
            parentDir.mkdirs()
            killerFile.writeText(killScript, Charsets.UTF_8)
            killerFile.setExecutable(true, true)
            true
        }.getOrDefault(false)

        val suCmd = if (stagedOk) {
            "/system/bin/sh ${shellQuote(killerFile.absolutePath)}"
        } else {
            killScript
        }

        val suCandidates = linkedSetOf(
            findSuBinary(),
            "/sbin/su",
            "/system/bin/su",
            "/system/xbin/su",
            "/debug_ramdisk/su",
            "/data/adb/ksu/bin/su",
            "/data/adb/ap/bin/su",
            "su",
        )

        try {
            for (suBin in suCandidates) {
                if (suBin != "su" && !runCatching { File(suBin).exists() }.getOrDefault(false)) {
                    continue
                }
                val proc = try {
                    ProcessBuilder(suBin, "-c", suCmd)
                        .redirectErrorStream(true)
                        .start()
                } catch (_: Throwable) {
                    continue
                }
                val outputBuf = StringBuilder()
                val readerThread = Thread {
                    runCatching {
                        proc.inputStream.bufferedReader().useLines { lines ->
                            for (line in lines) {
                                if (outputBuf.length < 4096) {
                                    outputBuf.appendLine(line)
                                }
                            }
                        }
                    }
                }.apply { isDaemon = true; start() }

                val done = proc.waitFor(8, TimeUnit.SECONDS)
                if (!done) {
                    proc.destroyForcibly()
                    runCatching { readerThread.join(300) }
                    continue
                }
                runCatching { readerThread.join(500) }
                val out = outputBuf.toString()
                val exit = runCatching { proc.exitValue() }.getOrDefault(-1)
                if (exit == 0) {
                    detectedSuBinary = suBin
                    return@withContext out.contains("KILLED:") && !out.contains("KILLED:0")
                }
            }
            false
        } finally {
            if (stagedOk) {
                runCatching { killerFile.delete() }
            }
        }
    }

    override suspend fun probeTelemetry(config: ScriptConfig, termuxPrefix: String): DeviceTelemetry =
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val shell = obtainRootShellOrNull(forceRetry = false)
                ?: return@withContext DeviceTelemetry(lastUpdatedMs = now)
            if (!shell.isRoot) {
                return@withContext DeviceTelemetry(lastUpdatedMs = now)
            }
            val safePrefix = shellQuote(termuxPrefix)
            val safeSharePath = shellQuote(config.sharePath)
            val fallbackPort = config.fallbackPort.toIntOrNull() ?: 8445
            val webPort = config.webPort.toIntOrNull() ?: 8080
            val adminPort = config.adminPort.toIntOrNull() ?: 8081

            val probe = """
                PREFIX=$safePrefix
                HOME_DIR="${'$'}(dirname "${'$'}PREFIX")/home"
                IP=""
                for _if in wlan0 wlan1 wlan2 swlan0 ap0 softap0 rndis0 usb0 eth0; do
                  IP=$(ip -4 addr show "${'$'}_if" 2>/dev/null | awk '/inet /{print ${'$'}2}' | cut -d/ -f1 | grep -v '^127\.' | head -n1)
                  [ -n "${'$'}IP" ] && break
                done
                [ -z "${'$'}IP" ] && IP=$(ip -4 addr show scope global 2>/dev/null | awk '!/ (rmnet|ccmni|pdp|dummy|tun|lo)/ && /inet /{print ${'$'}2}' | cut -d/ -f1 | grep -v '^127\.' | head -n1)
                [ -z "${'$'}IP" ] && IP=$(ip -4 addr show scope global 2>/dev/null | awk '/inet /{print ${'$'}2}' | cut -d/ -f1 | grep -v '^127\.' | head -n1)
                echo "IP=${'$'}IP"
                check_port() {
                  [ -n "${'$'}1" ] || { echo 0; return; }
                  HEX=$(printf '%04X' "${'$'}1" 2>/dev/null || echo "")
                  [ -n "${'$'}HEX" ] || { echo 0; return; }
                  if grep -qiE ":${'$'}HEX [0-9A-F]+:[0-9A-F]+ 0A " /proc/net/tcp /proc/net/tcp6 2>/dev/null; then
                    echo 1
                  else
                    echo 0
                  fi
                }
                if pidof smbd >/dev/null 2>&1 || pgrep -x smbd >/dev/null 2>&1; then echo "SMBD=1"; else echo "SMBD=0"; fi
                if pidof nmbd >/dev/null 2>&1 || pgrep -x nmbd >/dev/null 2>&1; then echo "NMBD=1"; else echo "NMBD=0"; fi
                echo "P445=$(check_port 445)"
                echo "PFB=$(check_port $fallbackPort)"
                echo "PWEB=$(check_port $webPort)"
                echo "PADMIN=$(check_port $adminPort)"
                if [ -r "${'$'}PREFIX/var/lib/a30s-web/backend" ]; then
                  echo "BACKEND=$(cat "${'$'}PREFIX/var/lib/a30s-web/backend" 2>/dev/null | tr -d '[:space:]')"
                fi
                SD=""
                for p in $( { awk '$2 ~ /^\/storage\/[^\/]+$/ {print $2}' /proc/mounts 2>/dev/null; awk '$5 ~ /^\/storage\/[^\/]+$/ {print $5}' /proc/self/mountinfo 2>/dev/null; } | sort -u ); do
                  b=${'$'}{p##*/}
                  case "${'$'}b" in ''|emulated|self|enc_emulated|obb|.*) continue ;; esac
                  if [ -d "${'$'}p" ]; then SD="${'$'}p"; break; fi
                done
                if [ -z "${'$'}SD" ]; then
                  for d in /storage/*; do
                    [ -d "${'$'}d" ] || continue
                    b=${'$'}{d##*/}
                    case "${'$'}b" in emulated|self|enc_emulated|obb|.*) continue ;; esac
                    if [ -n "$(ls -A "${'$'}d" 2>/dev/null | head -n1)" ]; then SD="${'$'}d"; break; fi
                  done
                fi
                if [ -z "${'$'}SD" ]; then
                  for d in /mnt/media_rw/*; do
                    [ -d "${'$'}d" ] || continue
                    b=${'$'}{d##*/}
                    case "${'$'}b" in emulated|self|enc_emulated|obb|.*) continue ;; esac
                    if [ -d "/storage/${'$'}b" ]; then SD="/storage/${'$'}b"; else SD="${'$'}d"; fi
                    break
                  done
                fi
                if [ -z "${'$'}SD" ]; then
                  for d in /storage/*; do
                    [ -d "${'$'}d" ] || continue
                    b=${'$'}{d##*/}
                    case "${'$'}b" in emulated|self|enc_emulated|obb|.*) continue ;; esac
                    SD="${'$'}d"; break
                  done
                fi
                echo "SD=${'$'}SD"
                DF_TARGET=$safeSharePath
                [ -e "${'$'}DF_TARGET" ] || DF_TARGET="/storage/emulated/0"
                DF_LINE=$(df -Pk "${'$'}DF_TARGET" 2>/dev/null | tail -n1)
                [ -z "${'$'}DF_LINE" ] && DF_LINE=$(df -k "${'$'}DF_TARGET" 2>/dev/null | tail -n1)
                echo "DF=${'$'}DF_LINE"
                BAT_FOUND=0
                for d in /sys/class/power_supply/*; do
                  T=$(cat "${'$'}d/type" 2>/dev/null | tr '[:upper:]' '[:lower:]')
                  if [ "${'$'}T" = "battery" ] && [ -r "${'$'}d/capacity" ]; then
                    echo "BAT=$(cat "${'$'}d/capacity" 2>/dev/null)"
                    echo "BAT_ST=$(cat "${'$'}d/status" 2>/dev/null)"
                    [ -r "${'$'}d/temp" ] && echo "BAT_TEMP=$(cat "${'$'}d/temp" 2>/dev/null)"
                    BAT_FOUND=1
                    break
                  fi
                done
                if [ "${'$'}BAT_FOUND" = "0" ] && [ -r /sys/class/power_supply/battery/capacity ]; then
                  echo "BAT=$(cat /sys/class/power_supply/battery/capacity 2>/dev/null)"
                  echo "BAT_ST=$(cat /sys/class/power_supply/battery/status 2>/dev/null)"
                  [ -r /sys/class/power_supply/battery/temp ] && echo "BAT_TEMP=$(cat /sys/class/power_supply/battery/temp 2>/dev/null)"
                fi
                MEM_T=$(awk '/^MemTotal:/{print ${'$'}2}' /proc/meminfo 2>/dev/null)
                MEM_A=$(awk '/^MemAvailable:/{print ${'$'}2}' /proc/meminfo 2>/dev/null)
                [ -z "${'$'}MEM_A" ] && MEM_A=$(awk '/^MemFree:/{print ${'$'}2}' /proc/meminfo 2>/dev/null)
                echo "MEM_TOTAL=${'$'}{MEM_T:-0}"
                echo "MEM_AVAIL=${'$'}{MEM_A:-0}"
                echo "UPTIME_S=$(cut -d. -f1 /proc/uptime 2>/dev/null || echo 0)"
                [ -w /sys/power/wake_lock ] && echo "WK_KW=1" || echo "WK_KW=0"
                grep -qwE 'a30s_smb|rootsmb_server' /sys/power/wake_lock 2>/dev/null && echo "WK_KERNEL=1" || echo "WK_KERNEL=0"
                echo "WK_WANT=$(cat "${'$'}PREFIX/var/lib/a30s-admin/wakelock.want" 2>/dev/null | tr -d '\r\n' || true)"
                TUID=$(stat -c '%u' "${'$'}PREFIX" 2>/dev/null || echo "")
                run_to() { if command -v timeout >/dev/null 2>&1; then timeout "${'$'}@"; else shift; "${'$'}@"; fi; }
                WK_DUMPS=$(run_to 3 /system/bin/dumpsys power 2>/dev/null | awk '/^Wake Locks:/{inwl=1;next} inwl && (/^[A-Za-z]/ || /^[[:space:]]*$/){inwl=0} inwl && /^[[:space:]]+[A-Z_]+_WAKE_LOCK/ && !/DISABLED/{print}' || true)
                ${if (isStandalonePrefix(termuxPrefix)) {
                    """echo "WK_TERMUX=0""""
                } else {
                    """if [ -n "${'$'}TUID" ] && [ "${'$'}TUID" -gt 0 ] 2>/dev/null; then
                  echo "${'$'}WK_DUMPS" | grep -qiE "termux|uid=${'$'}TUID([ )]|$)" && echo "WK_TERMUX=1" || echo "WK_TERMUX=0"
                else
                  echo "${'$'}WK_DUMPS" | grep -qi 'termux' && echo "WK_TERMUX=1" || echo "WK_TERMUX=0"
                fi"""
                }}
                echo "${'$'}WK_DUMPS" | grep -qi 'RootSMB' && echo "WK_APP=1" || echo "WK_APP=0"
                if [ -f /data/adb/service.d/rootsmb-autostart.sh ] || [ -f /data/adb/service.d/a30s-smb.sh ]; then
                  echo "AUTO_MAGISK=1"
                else
                  echo "AUTO_MAGISK=0"
                fi
                [ -f "${'$'}HOME_DIR/.termux/boot/a30s-smb" ] && echo "AUTO_BOOT=1" || echo "AUTO_BOOT=0"
                [ -f "${'$'}PREFIX/var/lib/a30s-admin/stopped.smb" ] && echo "STOP_SMB=1" || echo "STOP_SMB=0"
                [ -f "${'$'}PREFIX/var/lib/a30s-admin/stopped.web" ] && echo "STOP_WEB=1" || echo "STOP_WEB=0"
                [ -f "${'$'}PREFIX/var/lib/a30s-admin/stopped.admin" ] && echo "STOP_ADMIN=1" || echo "STOP_ADMIN=0"
                if [ -x "${'$'}PREFIX/bin/smb-chroot" ] && [ -f "${'$'}PREFIX/etc/samba/smb.conf" ]; then
                  CLIENTS=$(run_to 4 "${'$'}PREFIX/bin/smb-chroot" /usr/bin/smbstatus -b -s "${'$'}PREFIX/etc/samba/smb.conf" 2>/dev/null | awk '/^[0-9]+ /{c++} END{print c+0}')
                  echo "CLIENTS=${'$'}CLIENTS"
                elif [ -x "${'$'}PREFIX/bin/smbstatus" ] && [ -f "${'$'}PREFIX/etc/samba/smb.conf" ]; then
                  CLIENTS=$(LD_LIBRARY_PATH="${'$'}PREFIX/lib" run_to 3 "${'$'}PREFIX/bin/smbstatus" -b -s "${'$'}PREFIX/etc/samba/smb.conf" 2>/dev/null | awk '/^[0-9]+ /{c++} END{print c+0}')
                  echo "CLIENTS=${'$'}CLIENTS"
                fi
                echo "MODEL=$(/system/bin/getprop ro.product.model 2>/dev/null)"
                echo "REL=$(/system/bin/getprop ro.build.version.release 2>/dev/null)"
                echo "SDK=$(/system/bin/getprop ro.build.version.sdk 2>/dev/null)"
                echo "SHOW_TOUCHES=$(/system/bin/settings get system show_touches 2>/dev/null | tr -d '[:space:]')"
                echo "STAY_ON=$(/system/bin/settings get global stay_on_while_plugged_in 2>/dev/null | tr -d '[:space:]')"
            """.trimIndent()

            val res = try {
                Shell.cmd(probe).exec()
            } catch (_: Throwable) {
                return@withContext DeviceTelemetry(lastUpdatedMs = now)
            }
            val kv = mutableMapOf<String, String>()
            for (line in res.out) {
                val idx = line.indexOf('=')
                if (idx > 0) kv[line.substring(0, idx)] = line.substring(idx + 1).trim()
            }
            val smbdUp = kv["SMBD"] == "1"
            val nmbdUp = kv["NMBD"] == "1"
            val smbPort = when {
                kv["P445"] == "1" -> 445
                kv["PFB"] == "1" -> fallbackPort
                else -> null
            }
            val webUp = kv["PWEB"] == "1"
            val adminUp = kv["PADMIN"] == "1"
            val smbStopped = kv["STOP_SMB"] == "1"
            val webStopped = kv["STOP_WEB"] == "1"
            val adminStopped = kv["STOP_ADMIN"] == "1"
            val backend = kv["BACKEND"].orEmpty()

            val dfParts = kv["DF"]?.split(Regex("\\s+")).orEmpty()
            val totalKb = dfParts.getOrNull(1)?.toDoubleOrNull()
            val availKb = dfParts.getOrNull(3)?.toDoubleOrNull()
            val totalGb = totalKb?.let { "%.1f".format(it / 1_048_576.0) }.orEmpty()
            val freeGb = availKb?.let { "%.1f".format(it / 1_048_576.0) }.orEmpty()

            val memTotalKb = kv["MEM_TOTAL"]?.toDoubleOrNull()?.takeIf { it > 0.0 }
            val memAvailKb = kv["MEM_AVAIL"]?.toDoubleOrNull()?.takeIf { it >= 0.0 }
            val memTotalGb = memTotalKb?.let { "%.1f".format(it / 1_048_576.0) }.orEmpty()
            val memFreeGb = memAvailKb?.let { "%.1f".format(it / 1_048_576.0) }.orEmpty()

            val uptimeSecs = kv["UPTIME_S"]?.toLongOrNull() ?: 0L
            val uptimeFormatted = when {
                uptimeSecs <= 0L -> ""
                uptimeSecs >= 86400L -> "${uptimeSecs / 86400}d ${(uptimeSecs % 86400) / 3600}h"
                uptimeSecs >= 3600L -> "${uptimeSecs / 3600}h ${(uptimeSecs % 3600) / 60}m"
                else -> "${(uptimeSecs / 60).coerceAtLeast(1)}m"
            }

            val batTempTenths = kv["BAT_TEMP"]?.toDoubleOrNull()?.takeIf { it > 0.0 }
            val batTempC = batTempTenths?.let { "%.1f°C".format(it / 10.0) }.orEmpty()

            val wkKernel = kv["WK_KERNEL"] == "1"
            val wkTermux = kv["WK_TERMUX"] == "1"
            val wkApp = kv["WK_APP"] == "1"
            val wkKw = kv["WK_KW"] != "0"
            val wkWant = kv["WK_WANT"].orEmpty()
            val wkSources = buildList {
                if (wkKernel) add("Kernel (a30s_smb)")
                if (wkTermux) add("Termux")
                if (wkApp) add("App")
            }

            val batStatus = kv["BAT_ST"].orEmpty().lowercase()
            val services = listOf(
                ServiceHealth(
                    id = "smb",
                    name = "SMB Server",
                    running = smbdUp || smbPort != null,
                    detail = smbPort?.let { "port $it" } ?: if (smbdUp) "running" else if (smbStopped) "stopped" else "down",
                    optional = !(smbdUp || smbPort != null) && smbStopped,
                ),
                ServiceHealth(
                    id = "nmbd",
                    name = "NetBIOS Name",
                    running = nmbdUp,
                    detail = if (nmbdUp) config.serverName else "optional",
                    optional = true,
                ),
                ServiceHealth(
                    id = "web",
                    name = "Web Browser",
                    running = webUp,
                    detail = if (webUp) "${backend.ifEmpty { config.webServer }} :$webPort" else if (webStopped) "stopped :$webPort" else "down :$webPort",
                    optional = !webUp && webStopped,
                ),
                ServiceHealth(
                    id = "admin",
                    name = "Admin Console",
                    running = adminUp,
                    detail = if (adminUp) "port $adminPort" else if (adminStopped) "stopped :$adminPort" else "down :$adminPort",
                    optional = !adminUp && adminStopped,
                ),
            )

            DeviceTelemetry(
                ipAddress = kv["IP"].orEmpty(),
                activeSmbPort = smbPort,
                webBackend = backend,
                sdCardPath = kv["SD"].orEmpty(),
                internalFreeGb = freeGb,
                internalTotalGb = totalGb,
                batteryPercent = kv["BAT"]?.toIntOrNull(),
                batteryCharging = batStatus == "charging" || batStatus == "full",
                batteryTempC = batTempC,
                memFreeGb = memFreeGb,
                memTotalGb = memTotalGb,
                uptimeFormatted = uptimeFormatted,
                wakeLockHeld = wkKernel || wkTermux || wkApp,
                wakeLockKernelHeld = wkKernel,
                wakeLockTermuxHeld = wkTermux,
                wakeLockAppHeld = wkApp,
                wakeLockKernelWritable = wkKw,
                wakeLockWant = wkWant,
                wakeLockDetail = wkSources.joinToString(" • "),
                autostartMagisk = kv["AUTO_MAGISK"] == "1",
                autostartTermuxBoot = kv["AUTO_BOOT"] == "1",
                activeSmbClients = kv["CLIENTS"]?.toIntOrNull(),
                androidModel = kv["MODEL"].orEmpty(),
                androidRelease = kv["REL"].orEmpty(),
                androidSdk = kv["SDK"]?.toIntOrNull() ?: 0,
                showTouchesEnabled = kv["SHOW_TOUCHES"] == "1",
                stayAwakeEnabled = (kv["STAY_ON"]?.toIntOrNull() ?: 0) > 0,
                services = services,
                lastUpdatedMs = now,
            )
        }

    override suspend fun setWakeLock(enable: Boolean, termuxPrefix: String): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                val shell = obtainRootShellOrNull(forceRetry = true)
                    ?: return@withContext Result.failure(IllegalStateException("Root access required to toggle kernel/Termux wake lock."))
                if (!shell.isRoot) {
                    return@withContext Result.failure(IllegalStateException("Root access required to toggle kernel/Termux wake lock."))
                }
                val safePrefix = shellQuote(termuxPrefix)
                val standalone = isStandalonePrefix(termuxPrefix)
                val act = if (enable) "com.termux.service_wake_lock" else "com.termux.service_wake_unlock"
                val sysFile = if (enable) "/sys/power/wake_lock" else "/sys/power/wake_unlock"
                val wantVal = if (enable) 1 else 0
                val wantTs = System.currentTimeMillis()
                val cmd = """
                    PREFIX=$safePrefix
                    mkdir -p "${'$'}PREFIX/var/lib/a30s-admin" 2>/dev/null || true
                    printf '%s %s\n' '$wantVal' '$wantTs' > "${'$'}PREFIX/var/lib/a30s-admin/wakelock.want" 2>/dev/null || true
                    KW=0
                    if [ -w $sysFile ]; then
                      KW=1
                      ${if (enable) {
                          """printf 'a30s_smb' > $sysFile 2>/dev/null || printf 'a30s_smb\n' > $sysFile 2>/dev/null || true"""
                      } else {
                          """for _wl in a30s_smb rootsmb_server; do
                        printf '%s' "${'$'}_wl" > $sysFile 2>/dev/null || printf '%s\n' "${'$'}_wl" > $sysFile 2>/dev/null || true
                      done"""
                      }}
                    fi
                    ${if (!standalone) """
                    PK=$(basename "${'$'}(dirname "${'$'}(dirname "${'$'}PREFIX")")")
                    case "${'$'}PK" in ""|*[!A-Za-z0-9._]*) PK="com.termux" ;; esac
                    if [ -d "${'$'}PREFIX" ]; then
                      /system/bin/am startservice --user 0 -n "${'$'}PK/com.termux.app.TermuxService" -a $act >/dev/null 2>&1 || true
                    fi
                    """ else ""}
                    if grep -qwE 'a30s_smb|rootsmb_server' /sys/power/wake_lock 2>/dev/null; then
                      echo "${if (enable) "kernel=held" else "kernel=still_held"}"
                    else
                      if [ "${'$'}KW" = "0" ]; then
                        echo "${if (enable) "kernel=unavailable" else "kernel=released"}"
                      else
                        echo "${if (enable) "kernel=failed" else "kernel=released"}"
                      fi
                    fi
                """.trimIndent()
                val res = Shell.cmd(cmd).exec()
                val out = res.out.joinToString(" ").trim()
                if (res.isSuccess) {
                    Result.success(out.ifEmpty { if (enable) "kernel=unavailable" else "kernel=released" })
                } else {
                    Result.failure(IllegalStateException(res.err.joinToString("\n").ifEmpty { "Wake lock command failed (exit ${res.code})" }))
                }
            } catch (t: Throwable) {
                Result.failure(t)
            }
        }

    override suspend fun syncScreenConfig(
        config: ScreenConfig,
        termuxPrefix: String,
        applySystemToggles: Boolean,
    ): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                val shell = obtainRootShellOrNull(forceRetry = false)
                    ?: return@withContext Result.failure(IllegalStateException("Root access required to sync screen config."))
                if (!shell.isRoot) {
                    return@withContext Result.failure(IllegalStateException("Root access required to sync screen config."))
                }
                val json = JSONObject().apply {
                    put("source", config.source.apiValue)
                    put("size", config.maxSize.apiValue)
                    put("fps", config.fps.fps)
                    put("bitrate", config.bitrate.bps)
                    put("codec", config.codec.apiValue)
                    put("screen_off", config.screenOff)
                    put("show_touches", config.showTouches)
                    put("stay_awake", config.stayAwake)
                }.toString()
                val safePrefix = shellQuote(termuxPrefix)
                val safeJson = shellQuote(json)
                val sysBlock = if (applySystemToggles) {
                    val touchesVal = if (config.showTouches) "1" else "0"
                    val stayVal = if (config.stayAwake) "true" else "false"
                    val stayPlug = if (config.stayAwake) "7" else "0"
                    "\n/system/bin/settings put system show_touches $touchesVal 2>/dev/null || true\n" +
                        "/system/bin/settings put global stay_on_while_plugged_in $stayPlug 2>/dev/null || true\n" +
                        "/system/bin/svc power stayon $stayVal 2>/dev/null || true"
                } else {
                    ""
                }
                val cmd = """
                    set -e
                    DIR=$safePrefix/var/lib/a30s-admin
                    mkdir -p "${'$'}DIR"
                    printf '%s\n' $safeJson > "${'$'}DIR/screen_config.json.tmp"
                    chmod 644 "${'$'}DIR/screen_config.json.tmp"
                    mv "${'$'}DIR/screen_config.json.tmp" "${'$'}DIR/screen_config.json"$sysBlock
                    echo "Synced screen_config.json"
                """.trimIndent()
                val res = Shell.cmd(cmd).exec()
                if (res.isSuccess) Result.success(res.out.joinToString(" ").ifEmpty { "Synced screen config" })
                else Result.failure(IllegalStateException(res.err.joinToString("\n").ifEmpty { "Config sync failed (${res.code})" }))
            } catch (t: Throwable) {
                Result.failure(t)
            }
        }

    override suspend fun captureScreenSnapshot(): Result<String> = withContext(Dispatchers.IO) {
        try {
            val shell = obtainRootShellOrNull(forceRetry = false)
                ?: return@withContext Result.failure(IllegalStateException("Root access required to capture snapshot."))
            if (!shell.isRoot) return@withContext Result.failure(IllegalStateException("Root access required."))
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val outPath = "/storage/emulated/0/Pictures/RootSMB/RootSMB_$stamp.png"
            val safeOut = shellQuote(outPath)
            val cmd = """
                set -e
                mkdir -p /storage/emulated/0/Pictures/RootSMB
                /system/bin/screencap -p $safeOut
                chmod 644 $safeOut 2>/dev/null || true
                echo $safeOut
            """.trimIndent()
            val res = Shell.cmd(cmd).exec()
            if (res.isSuccess) Result.success(outPath)
            else Result.failure(IllegalStateException(res.err.joinToString("\n").ifEmpty { "screencap failed (${res.code})" }))
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    override suspend fun recordScreenClip(seconds: Int, config: ScreenConfig): Result<String> = withContext(Dispatchers.IO) {
        try {
            val shell = obtainRootShellOrNull(forceRetry = false)
                ?: return@withContext Result.failure(IllegalStateException("Root access required to record screen."))
            if (!shell.isRoot) return@withContext Result.failure(IllegalStateException("Root access required."))
            val dur = seconds.coerceIn(3, 60)
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val outPath = "/storage/emulated/0/Movies/RootSMB/RootSMB_$stamp.mp4"
            val safeOut = shellQuote(outPath)
            val maxShort = when (config.maxSize) {
                com.example.data.model.MaxSize.P1080 -> 1080
                com.example.data.model.MaxSize.P720 -> 720
                com.example.data.model.MaxSize.P480 -> 480
                com.example.data.model.MaxSize.P360 -> 360
                com.example.data.model.MaxSize.AUTO -> 0
            }
            val cmd = """
                set -e
                mkdir -p /storage/emulated/0/Movies/RootSMB
                SIZE_FLAG=""
                if [ $maxShort -gt 0 ]; then
                  WH=$(/system/bin/wm size 2>/dev/null | grep -oE '[0-9]+x[0-9]+' | tail -n1)
                  W=${'$'}{WH%x*}
                  H=${'$'}{WH#*x}
                  if [ -n "${'$'}W" ] && [ -n "${'$'}H" ] && [ "${'$'}W" -gt 0 ] && [ "${'$'}H" -gt 0 ]; then
                    if [ "${'$'}W" -le "${'$'}H" ]; then S=${'$'}W; else S=${'$'}H; fi
                    if [ "${'$'}S" -gt $maxShort ]; then
                      NW=${'$'}(( (((W * $maxShort) / S + 8) / 16) * 16 ))
                      NH=${'$'}(( (((H * $maxShort) / S + 8) / 16) * 16 ))
                      [ "${'$'}NW" -lt 256 ] && NW=256
                      [ "${'$'}NH" -lt 256 ] && NH=256
                      SIZE_FLAG="--size ${'$'}{NW}x${'$'}{NH}"
                    fi
                  fi
                fi
                run_to() { if command -v timeout >/dev/null 2>&1; then timeout "${'$'}@"; else shift; "${'$'}@"; fi; }
                REC_OK=0
                if run_to ${dur + 12} /system/bin/screenrecord --time-limit $dur --bit-rate ${config.bitrate.bps} ${'$'}SIZE_FLAG $safeOut && [ -s $safeOut ]; then
                  REC_OK=1
                elif [ -n "${'$'}SIZE_FLAG" ]; then
                  rm -f $safeOut 2>/dev/null || true
                  if run_to ${dur + 12} /system/bin/screenrecord --time-limit $dur --bit-rate ${config.bitrate.bps} $safeOut && [ -s $safeOut ]; then
                    REC_OK=1
                  fi
                fi
                chmod 644 $safeOut 2>/dev/null || true
                if [ "${'$'}REC_OK" != "1" ] || [ ! -s $safeOut ]; then
                  echo "Recording produced an empty or missing file" >&2
                  exit 5
                fi
                echo $safeOut
            """.trimIndent()
            val res = Shell.cmd(cmd).exec()
            if (res.isSuccess) Result.success(outPath)
            else Result.failure(IllegalStateException(res.err.joinToString("\n").ifEmpty { "screenrecord failed (${res.code})" }))
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    override suspend fun listScreenCaptures(termuxPrefix: String): List<CaptureItem> = withContext(Dispatchers.IO) {
        val shell = obtainRootShellOrNull(forceRetry = false) ?: return@withContext emptyList()
        if (!shell.isRoot) return@withContext emptyList()
        val safePrefix = shellQuote(termuxPrefix)
        val cmd = """
            for dir in /storage/emulated/0/Pictures/RootSMB /storage/emulated/0/Movies/RootSMB $safePrefix/var/lib/a30s-admin/captures; do
              [ -d "${'$'}dir" ] || continue
              for f in "${'$'}dir"/*.png "${'$'}dir"/*.jpg "${'$'}dir"/*.jpeg "${'$'}dir"/*.mp4 "${'$'}dir"/*.webm; do
                [ -f "${'$'}f" ] || continue
                stat -c '%Y|%s|%n' "${'$'}f" 2>/dev/null || true
              done
            done
        """.trimIndent()
        val res = runCatching { Shell.cmd(cmd).exec() }.getOrNull() ?: return@withContext emptyList()
        res.out.mapNotNull { line ->
            val parts = line.split('|', limit = 3)
            if (parts.size != 3) return@mapNotNull null
            val mtime = parts[0].toLongOrNull() ?: 0L
            val size = parts[1].toLongOrNull() ?: 0L
            val path = parts[2].trim()
            if (size <= 0L || path.isEmpty()) return@mapNotNull null
            val name = File(path).name
            val low = name.lowercase()
            CaptureItem(
                name = name,
                path = path,
                sizeBytes = size,
                modifiedSec = mtime,
                isVideo = low.endsWith(".mp4") || low.endsWith(".webm"),
            )
        }.sortedByDescending { it.modifiedSec }.take(50)
    }

    override suspend fun deleteScreenCapture(path: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val allowed = path.startsWith("/storage/emulated/0/Pictures/RootSMB/") ||
                path.startsWith("/storage/emulated/0/Movies/RootSMB/") ||
                path.contains("/a30s-admin/captures/")
            if (!allowed || path.contains("..")) {
                return@withContext Result.failure(IllegalArgumentException("Unsupported capture path"))
            }
            val shell = obtainRootShellOrNull(forceRetry = false)
                ?: return@withContext Result.failure(IllegalStateException("Root access required."))
            val res = Shell.cmd("rm -f ${shellQuote(path)}").exec()
            if (res.isSuccess) Result.success(Unit)
            else Result.failure(IllegalStateException(res.err.joinToString("\n").ifEmpty { "Delete failed" }))
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    override suspend fun probeMirrorDiagnostics(termuxPrefix: String, apkPath: String): MirrorDiagnostics =
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val shell = obtainRootShellOrNull(forceRetry = false)
            if (shell == null || !shell.isRoot) {
                return@withContext MirrorDiagnostics(
                    checkedAtMs = now,
                    errorMessage = "Root access is required to probe device mirroring encoders and ADB port.",
                )
            }
            val safePrefix = shellQuote(termuxPrefix)
            val safeApk = shellQuote(apkPath)
            val cmd = """
                PREFIX=$safePrefix
                ADB5555=0
                if grep -qiE ':15B3 [0-9A-F]+:[0-9A-F]+ 0A ' /proc/net/tcp /proc/net/tcp6 2>/dev/null; then
                  ADB5555=1
                fi
                echo "ADB5555=${'$'}ADB5555"
                FFMPEG=0
                ROOTFS=${shellQuote("${runtimeRootFor(termuxPrefix)}/rootfs")}
                if [ -x "${'$'}PREFIX/bin/ffmpeg" ] || [ -x "${'$'}ROOTFS/usr/bin/ffmpeg" ] || command -v ffmpeg >/dev/null 2>&1; then
                  FFMPEG=1
                fi
                echo "FFMPEG=${'$'}FFMPEG"
                APK_PATH=$safeApk
                if [ -f "${'$'}APK_PATH" ]; then
                  mkdir -p "${'$'}PREFIX/var/lib/a30s-admin" 2>/dev/null || true
                  cp -f "${'$'}APK_PATH" "${'$'}PREFIX/var/lib/a30s-admin/ScreenAgent.apk.tmp" 2>/dev/null && \
                    chmod 444 "${'$'}PREFIX/var/lib/a30s-admin/ScreenAgent.apk.tmp" 2>/dev/null && \
                    mv -f "${'$'}PREFIX/var/lib/a30s-admin/ScreenAgent.apk.tmp" "${'$'}PREFIX/var/lib/a30s-admin/ScreenAgent.apk" 2>/dev/null || true
                fi
                if [ ! -f "${'$'}APK_PATH" ]; then
                  APK_PATH=$(pm path com.aistudio.rootsmb.kqvxtr 2>/dev/null | head -n1 | cut -d: -f2 | tr -d '[:space:]')
                fi
                if [ ! -f "${'$'}APK_PATH" ]; then
                  echo "AGENT_ERR=APK path not found"
                  exit 0
                fi
                for rc in /init.environ.rc /system/etc/init/hw/init.environ.rc /vendor/etc/init/hw/init.environ.rc; do
                  [ -f "${'$'}rc" ] || continue
                  while IFS= read -r ln; do
                    case "${'$'}ln" in
                      export\ BOOTCLASSPATH\ *|export\ DEX2OATBOOTCLASSPATH\ *|export\ SYSTEMSERVERCLASSPATH\ *|export\ ANDROID_ROOT\ *|export\ ANDROID_ART_ROOT\ *|export\ ANDROID_I18N_ROOT\ *|export\ ANDROID_TZDATA_ROOT\ *|export\ ANDROID_RUNTIME_ROOT\ *)
                        eval "${'$'}ln" 2>/dev/null || true
                        ;;
                    esac
                  done < "${'$'}rc"
                done
                if [ -z "${'$'}BOOTCLASSPATH" ] && [ -r /proc/1/environ ]; then
                  for kv in $(tr '\0' '\n' < /proc/1/environ 2>/dev/null); do
                    case "${'$'}kv" in
                      BOOTCLASSPATH=*|ANDROID_ROOT=*|ANDROID_ART_ROOT=*|ANDROID_I18N_ROOT=*|ANDROID_TZDATA_ROOT=*|ANDROID_RUNTIME_ROOT=*)
                        export "${'$'}kv" 2>/dev/null || true
                        ;;
                    esac
                  done
                fi
                APP_PROC=""
                for b in /system/bin/app_process64 /system/bin/app_process32 /system/bin/app_process; do
                  if [ -x "${'$'}b" ]; then APP_PROC="${'$'}b"; break; fi
                done
                if [ -z "${'$'}APP_PROC" ]; then
                  echo "AGENT_ERR=app_process binary missing"
                  exit 0
                fi
                unset LD_LIBRARY_PATH LD_PRELOAD
                run_to() { if command -v timeout >/dev/null 2>&1; then timeout "${'$'}@"; else shift; "${'$'}@"; fi; }
                INFO_OUT=$(CLASSPATH="${'$'}APK_PATH" run_to 10 "${'$'}APP_PROC" / com.example.remote.ScreenAgent --info 2>&1 || true)
                INFO_LINE=$(printf '%s\n' "${'$'}INFO_OUT" | grep -E '^\{.*\}$' | tail -n1)
                if [ -n "${'$'}INFO_LINE" ]; then
                  echo "INFO_JSON=${'$'}INFO_LINE"
                else
                  echo "AGENT_ERR=${'$'}(printf '%s' "${'$'}INFO_OUT" | tr '\n' ' ' | cut -c1-220)"
                fi
            """.trimIndent()

            val res = runCatching { Shell.cmd(cmd).exec() }.getOrNull()
                ?: return@withContext MirrorDiagnostics(
                    checkedAtMs = now,
                    errorMessage = "Root diagnostic shell failed.",
                )
            val kv = mutableMapOf<String, String>()
            for (line in res.out) {
                val idx = line.indexOf('=')
                if (idx > 0) kv[line.substring(0, idx)] = line.substring(idx + 1).trim()
            }
            val adbTcp = kv["ADB5555"] == "1"
            val ffmpeg = kv["FFMPEG"] == "1"
            val infoRaw = kv["INFO_JSON"].orEmpty()
            val agentErr = kv["AGENT_ERR"].orEmpty()
            if (infoRaw.isEmpty()) {
                return@withContext MirrorDiagnostics(
                    checkedAtMs = now,
                    agentReachable = false,
                    adbTcpListening = adbTcp,
                    ffmpegInstalled = ffmpeg,
                    errorMessage = agentErr.ifEmpty { "ScreenAgent --info produced no JSON output." },
                )
            }
            runCatching {
                val obj = JSONObject(infoRaw)
                val encArr = obj.optJSONArray("encoders")
                val encList = buildList {
                    if (encArr != null) {
                        for (i in 0 until encArr.length()) {
                            val item = encArr.optJSONObject(i) ?: continue
                            val name = item.optString("name").trim()
                            if (name.isNotEmpty()) {
                                add(EncoderProbeItem(name = name, hardware = item.optBoolean("hw", false)))
                            }
                        }
                    }
                }
                MirrorDiagnostics(
                    checkedAtMs = now,
                    agentReachable = true,
                    abi = obj.optString("abi", ""),
                    scApiAvailable = obj.optBoolean("sc_api", false),
                    dmApiAvailable = obj.optBoolean("dm_api", false),
                    encoders = encList,
                    adbTcpListening = adbTcp,
                    ffmpegInstalled = ffmpeg,
                    errorMessage = "",
                )
            }.getOrElse { parseErr ->
                MirrorDiagnostics(
                    checkedAtMs = now,
                    agentReachable = false,
                    adbTcpListening = adbTcp,
                    ffmpegInstalled = ffmpeg,
                    errorMessage = "Invalid ScreenAgent info JSON: ${parseErr.message}",
                )
            }
        }

    override suspend fun setAdbTcpEnabled(enable: Boolean, port: Int): Result<Boolean> =
        withContext(Dispatchers.IO) {
            try {
                val shell = obtainRootShellOrNull(forceRetry = false)
                    ?: return@withContext Result.failure(IllegalStateException("Root access required to toggle ADB TCP/IP."))
                if (!shell.isRoot) {
                    return@withContext Result.failure(IllegalStateException("Root access required."))
                }
                val safePort = port.coerceIn(1024, 65535)
                val targetVal = if (enable) safePort.toString() else "-1"
                val hexPort = "%04X".format(Locale.US, safePort)
                val wantUp = if (enable) 1 else 0
                val cmd = """
                    setprop service.adb.tcp.port $targetVal
                    setprop ctl.restart adbd 2>/dev/null || { stop adbd 2>/dev/null || true; sleep 0.2; start adbd 2>/dev/null || true; }
                    ADB_UP=0
                    for _i in 1 2 3 4 5 6 7 8 9 10; do
                      if grep -qiE ':$hexPort [0-9A-F]+:[0-9A-F]+ 0A ' /proc/net/tcp /proc/net/tcp6 2>/dev/null; then
                        ADB_UP=1
                      else
                        ADB_UP=0
                      fi
                      if [ "${'$'}ADB_UP" -eq $wantUp ]; then
                        break
                      fi
                      sleep 0.2
                    done
                    echo "ADB_UP=${'$'}ADB_UP"
                """.trimIndent()
                val res = Shell.cmd(cmd).exec()
                if (!res.isSuccess) {
                    return@withContext Result.failure(
                        IllegalStateException(res.err.joinToString("\n").ifEmpty { "ADB TCP toggle failed (exit ${res.code})" })
                    )
                }
                val up = res.out.any { it.trim() == "ADB_UP=1" }
                Result.success(up)
            } catch (t: Throwable) {
                Result.failure(t)
            }
        }

    override suspend fun bootstrapStandaloneRuntime(
        archiveFile: File,
        arch: String,
        termuxPrefix: String,
        onProgress: (String) -> Unit,
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            if (!archiveFile.exists() || archiveFile.length() == 0L) {
                return@withContext Result.failure(IllegalStateException("Staged Alpine archive is missing or empty."))
            }
            val shell = obtainRootShellOrNull(forceRetry = true)
                ?: return@withContext Result.failure(IllegalStateException("Root access is required to install Standalone runtime."))
            if (!shell.isRoot) {
                return@withContext Result.failure(IllegalStateException("Root access is required."))
            }

            val runtimeRoot = runtimeRootFor(termuxPrefix)
            val rootfs = "$runtimeRoot/rootfs"
            val homeDir = "$runtimeRoot/home"
            val safeRoot = shellQuote(runtimeRoot)
            val safeRootfs = shellQuote(rootfs)
            val safePrefix = shellQuote(termuxPrefix)
            val safeHome = shellQuote(homeDir)
            val safeArchive = shellQuote(archiveFile.absolutePath)

            // Build all Samba POOL accounts so musl /etc/passwd natively resolves every extra SMB user.
            val poolPasswdLines = buildString {
                val fixedPool = listOf(
                    "shell" to 2000,
                    "radio" to 1001,
                    "bluetooth" to 1002,
                    "wifi" to 1010,
                    "nfc" to 1027,
                    "gps" to 1021,
                    "mtp" to 1024,
                    "drm" to 1019,
                    "dhcp" to 1014,
                    "mdnsr" to 1020,
                    "usb" to 1018,
                    "keystore" to 1017,
                    "log" to 1007,
                    "input" to 1004,
                    "audio" to 1005,
                    "camera" to 1006,
                    "compass" to 1008,
                    "vpn" to 1016,
                )
                for ((name, uid) in fixedPool) {
                    appendLine("$name:x:$uid:$uid::/:/sbin/nologin")
                }
                for (n in 900..959) {
                    val uid = 10000 + n
                    appendLine("u0_a$n:x:$uid:$uid::/:/sbin/nologin")
                }
            }
            val safePoolPasswd = shellQuote(poolPasswdLines.trimEnd())

            val chrootScript = buildChrootWrapperScript(termuxPrefix, runtimeRoot, rootfs, homeDir)
            val safeChrootScript = shellQuote(chrootScript)

            val setupCmd = """
                set -e
                RUNTIME_ROOT=$safeRoot
                ROOTFS=$safeRootfs
                PREFIX=$safePrefix
                HOME_DIR=$safeHome
                mkdir -p "${'$'}RUNTIME_ROOT" "${'$'}ROOTFS" "${'$'}PREFIX/bin" "${'$'}PREFIX/tmp" "${'$'}PREFIX/var/lib/a30s-admin" "${'$'}PREFIX/var/lib/a30s-web" "${'$'}HOME_DIR"
                chmod 755 "${'$'}RUNTIME_ROOT" "${'$'}PREFIX" "${'$'}PREFIX/bin" "${'$'}HOME_DIR" 2>/dev/null || true
                chmod 1777 "${'$'}PREFIX/tmp" 2>/dev/null || true

                if [ ! -f "${'$'}ROOTFS/etc/alpine-release" ]; then
                  echo "-> Extracting Alpine 3.25 ($arch) minirootfs to ${'$'}ROOTFS..."
                  # Clean up any partial previous mounts before re-extracting
                  for m in $(awk -v p="${'$'}ROOTFS/" 'index($2, p)==1 {print $2}' /proc/mounts 2>/dev/null | sort -r); do
                    umount -l "${'$'}m" 2>/dev/null || true
                  done
                  if ! tar -xzf $safeArchive -C "${'$'}ROOTFS" --numeric-owner 2>/dev/null; then
                    tar -xzf $safeArchive -C "${'$'}ROOTFS"
                  fi
                else
                  echo "-> Alpine rootfs already present ($(cat "${'$'}ROOTFS/etc/alpine-release" 2>/dev/null))."
                fi

                mkdir -p "${'$'}ROOTFS/etc/apk" "${'$'}ROOTFS/tmp" "${'$'}ROOTFS/var/lib/samba/private" "${'$'}ROOTFS/var/cache/samba" "${'$'}ROOTFS/var/log/samba" "${'$'}ROOTFS/run/samba" "${'$'}ROOTFS/var/lock/samba"
                chmod 1777 "${'$'}ROOTFS/tmp" 2>/dev/null || true
                chmod 700 "${'$'}ROOTFS/var/lib/samba/private" 2>/dev/null || true

                printf 'nameserver 1.1.1.1\nnameserver 8.8.8.8\nnameserver 9.9.9.9\n' > "${'$'}ROOTFS/etc/resolv.conf"
                if ! grep -q '127.0.0.1' "${'$'}ROOTFS/etc/hosts" 2>/dev/null; then
                  printf '127.0.0.1 localhost localhost.localdomain\n::1 localhost ip6-localhost\n' > "${'$'}ROOTFS/etc/hosts"
                fi
                cat > "${'$'}ROOTFS/etc/apk/repositories" <<'REPOS'
http://dl-cdn.alpinelinux.org/alpine/v3.25/main
http://dl-cdn.alpinelinux.org/alpine/v3.25/community
REPOS

                # Ensure Android network GIDs and Samba extra-user account POOL exist inside musl /etc/passwd & /etc/group
                grep -q '^aid_inet:' "${'$'}ROOTFS/etc/group" 2>/dev/null || echo 'aid_inet:x:3003:root' >> "${'$'}ROOTFS/etc/group"
                grep -q '^aid_net_raw:' "${'$'}ROOTFS/etc/group" 2>/dev/null || echo 'aid_net_raw:x:3004:root' >> "${'$'}ROOTFS/etc/group"
                printf '%s\n' $safePoolPasswd | while IFS= read -r pline; do
                  [ -n "${'$'}pline" ] || continue
                  uname_p=${'$'}{pline%%:*}
                  if ! grep -q "^${'$'}{uname_p}:" "${'$'}ROOTFS/etc/passwd" 2>/dev/null; then
                    echo "${'$'}pline" >> "${'$'}ROOTFS/etc/passwd"
                  fi
                done

                printf '%s\n' $safeChrootScript > "${'$'}PREFIX/bin/smb-chroot.new"
                chmod 755 "${'$'}PREFIX/bin/smb-chroot.new"
                mv -f "${'$'}PREFIX/bin/smb-chroot.new" "${'$'}PREFIX/bin/smb-chroot"

                NEED_PKGS=0
                for req_bin in "${'$'}ROOTFS/bin/bash" "${'$'}ROOTFS/usr/sbin/smbd" "${'$'}ROOTFS/usr/sbin/nmbd" "${'$'}ROOTFS/usr/bin/smbpasswd" "${'$'}ROOTFS/usr/bin/smbclient" "${'$'}ROOTFS/usr/bin/smbstatus" "${'$'}ROOTFS/usr/bin/pdbedit" "${'$'}ROOTFS/usr/bin/testparm" "${'$'}ROOTFS/usr/bin/python3" "${'$'}ROOTFS/usr/bin/curl" "${'$'}ROOTFS/usr/bin/setsid"; do
                  if [ ! -x "${'$'}req_bin" ]; then
                    NEED_PKGS=1
                    break
                  fi
                done

                if [ "${'$'}NEED_PKGS" = "1" ]; then
                  echo "-> Installing Samba, Python 3, Bash, Curl & Miniserve inside Standalone Alpine..."
                  PKGS="bash samba samba-server samba-common-tools samba-client python3 curl ca-certificates tzdata procps-ng util-linux-misc miniserve"
                  INSTALL_OK=0
                  for m in http://dl-cdn.alpinelinux.org/alpine/v3.25 http://cdn.alpinelinux.org/v3.25 https://cdn.alpinelinux.org/v3.25 http://mirror.leaseweb.com/alpine/v3.25 http://mirrors.edge.kernel.org/alpine/v3.25 https://dl-cdn.alpinelinux.org/alpine/v3.25; do
                    printf '%s/main\n%s/community\n' "${'$'}m" "${'$'}m" > "${'$'}ROOTFS/etc/apk/repositories"
                    if "${'$'}PREFIX/bin/smb-chroot" /sbin/apk update && "${'$'}PREFIX/bin/smb-chroot" /sbin/apk add --no-cache ${'$'}PKGS; then
                      INSTALL_OK=1
                      break
                    fi
                    echo "-> Mirror ${'$'}m failed, trying next mirror..."
                  done
                  if [ "${'$'}INSTALL_OK" != "1" ]; then
                    echo "ERROR: Could not download Alpine packages (check Wi-Fi/mobile data)." >&2
                    exit 5
                  fi
                  # Best-effort glibc compatibility shim for static/semi-dynamic Go binaries
                  "${'$'}PREFIX/bin/smb-chroot" /sbin/apk add --no-cache gcompat >/dev/null 2>&1 || true
                  # Switch to HTTPS mirrors now that ca-certificates is installed
                  printf 'https://cdn.alpinelinux.org/v3.25/main\nhttps://cdn.alpinelinux.org/v3.25/community\nhttps://dl-cdn.alpinelinux.org/alpine/v3.25/main\nhttps://dl-cdn.alpinelinux.org/alpine/v3.25/community\n' > "${'$'}ROOTFS/etc/apk/repositories"
                else
                  echo "-> Standalone packages (Samba, Python3, Bash, Curl) already installed."
                fi

                # Verify core binaries exist
                [ -x "${'$'}ROOTFS/bin/bash" ] || { echo "ERROR: bash missing after apk install" >&2; exit 6; }
                [ -x "${'$'}ROOTFS/usr/sbin/smbd" ] || { echo "ERROR: smbd missing after apk install" >&2; exit 6; }
                [ -x "${'$'}ROOTFS/usr/bin/python3" ] || { echo "ERROR: python3 missing after apk install" >&2; exit 6; }

                # Create host wrapper shims in PREFIX/bin so external calls seamlessly enter smb-chroot
                mk_shim() {
                  name="${'$'}1"; target="${'$'}2"
                  cat > "${'$'}PREFIX/bin/${'$'}name.new" <<SHIM
#!/system/bin/sh
if [ -f /etc/alpine-release ]; then
  exec ${'$'}target "\${'$'}@"
fi
exec "$termuxPrefix/bin/smb-chroot" ${'$'}target "\${'$'}@"
SHIM
                  chmod 755 "${'$'}PREFIX/bin/${'$'}name.new"
                  mv -f "${'$'}PREFIX/bin/${'$'}name.new" "${'$'}PREFIX/bin/${'$'}name"
                }
                mk_shim bash /bin/bash
                mk_shim python3 /usr/bin/python3
                mk_shim smbd /usr/sbin/smbd
                mk_shim nmbd /usr/sbin/nmbd
                mk_shim smbpasswd /usr/bin/smbpasswd
                mk_shim smbclient /usr/bin/smbclient
                mk_shim smbstatus /usr/bin/smbstatus
                mk_shim pdbedit /usr/bin/pdbedit
                mk_shim testparm /usr/bin/testparm
                mk_shim smbcontrol /usr/bin/smbcontrol
                mk_shim curl /usr/bin/curl
                mk_shim nohup /usr/bin/nohup
                [ -x "${'$'}ROOTFS/usr/bin/miniserve" ] && mk_shim miniserve /usr/bin/miniserve || true
                [ -x "${'$'}ROOTFS/usr/bin/ffmpeg" ] && mk_shim ffmpeg /usr/bin/ffmpeg || true
                [ -x "${'$'}ROOTFS/usr/bin/ffprobe" ] && mk_shim ffprobe /usr/bin/ffprobe || true
                [ -e "${'$'}ROOTFS/usr/bin/bash" ] || ln -sf /bin/bash "${'$'}ROOTFS/usr/bin/bash" 2>/dev/null || true

                echo "STANDALONE_READY ($arch)"
            """.trimIndent()

            val stdoutList = object : CallbackList<String>(directExecutor) {
                override fun onAddElement(e: String) {
                    onProgress(cleanTerminalLine(e))
                }
            }
            val errLines = mutableListOf<String>()
            val stderrList = object : CallbackList<String>(directExecutor) {
                override fun onAddElement(e: String) {
                    val cleaned = cleanTerminalLine(e)
                    errLines.add(cleaned)
                    onProgress(cleaned)
                }
            }

            val res = shell.newJob()
                .add(setupCmd)
                .to(stdoutList, stderrList)
                .exec()

            if (res.isSuccess) {
                Result.success("Standalone Alpine ($arch) ready at $termuxPrefix")
            } else {
                val msg = errLines.takeLast(6).joinToString("\n").ifBlank { "Standalone setup failed (exit ${res.code})" }
                Result.failure(IllegalStateException(msg))
            }
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    override suspend fun syncBootAutostart(enable: Boolean, termuxPrefix: String): Result<Boolean> =
        withContext(Dispatchers.IO) {
            try {
                val shell = obtainRootShellOrNull(forceRetry = false)
                    ?: return@withContext Result.failure(IllegalStateException("Root access required to configure boot auto-start."))
                if (!shell.isRoot) {
                    return@withContext Result.failure(IllegalStateException("Root access required."))
                }
                val safePrefix = shellQuote(termuxPrefix)
                val runtimeRoot = runtimeRootFor(termuxPrefix)
                val safeHome = shellQuote("$runtimeRoot/home")
                val safeLog = shellQuote("$runtimeRoot/home/a30s-boot.log")
                val standalone = isStandalonePrefix(termuxPrefix)
                val magiskScript = """
                    #!/system/bin/sh
                    # Written by RootSMB App (Boot Auto-Start)
                    export PREFIX="$termuxPrefix"
                    export HOME="$runtimeRoot/home"
                    export TMPDIR="$termuxPrefix/tmp"
                    export PATH="$termuxPrefix/bin:/system/bin:/system/xbin:/vendor/bin"
                    (
                      until [ "$(getprop sys.boot_completed)" = "1" ] && [ -d /storage/emulated/0/Android ] && [ -x "$termuxPrefix/bin/smb" ]; do
                        sleep 5
                      done
                      sleep 3
                      ${if (standalone) """
                      if [ -x "$termuxPrefix/bin/smb-chroot" ]; then
                        exec "$termuxPrefix/bin/smb-chroot" /bin/bash "$termuxPrefix/bin/smb" boot >> "$runtimeRoot/home/a30s-boot.log" 2>&1
                      fi
                      """ else """
                      if [ -x "$termuxPrefix/bin/bash" ]; then
                        exec "$termuxPrefix/bin/bash" "$termuxPrefix/bin/smb" boot >> "$runtimeRoot/home/a30s-boot.log" 2>&1
                      fi
                      """}
                    ) >/dev/null 2>&1 &
                """.trimIndent()
                val safeMagiskScript = shellQuote(magiskScript)
                val cmd = if (enable) {
                    """
                    dumpsys deviceidle whitelist +com.aistudio.rootsmb.kqvxtr >/dev/null 2>&1 || true
                    cmd appops set com.aistudio.rootsmb.kqvxtr RUN_IN_BACKGROUND allow >/dev/null 2>&1 || true
                    cmd appops set com.aistudio.rootsmb.kqvxtr RUN_ANY_IN_BACKGROUND allow >/dev/null 2>&1 || true
                    if [ -d /data/adb/service.d ]; then
                      mkdir -p $safeHome 2>/dev/null || true
                      rm -f /data/adb/service.d/a30s-smb.sh 2>/dev/null || true
                      ${if (standalone) "rm -f /data/data/com.termux/files/home/.termux/boot/a30s-smb 2>/dev/null || true" else ""}
                      printf '%s\n' $safeMagiskScript > /data/adb/service.d/rootsmb-autostart.sh
                      chmod 755 /data/adb/service.d/rootsmb-autostart.sh
                      echo "BOOT=MAGISK"
                    else
                      echo "BOOT=APP_RECEIVER"
                    fi
                    """.trimIndent()
                } else {
                    """
                    rm -f /data/adb/service.d/rootsmb-autostart.sh /data/adb/service.d/a30s-smb.sh 2>/dev/null || true
                    rm -f $safeHome/.termux/boot/a30s-smb /data/data/com.termux/files/home/.termux/boot/a30s-smb 2>/dev/null || true
                    echo "BOOT=OFF"
                    """.trimIndent()
                }
                val res = Shell.cmd(cmd).exec()
                if (res.isSuccess) Result.success(enable)
                else Result.failure(IllegalStateException(res.err.joinToString("\n").ifEmpty { "Autostart sync failed (exit ${res.code})" }))
            } catch (t: Throwable) {
                Result.failure(t)
            }
        }

    private suspend fun runAdminPy(
        termuxPrefix: String,
        args: List<String>,
        stdinLine: String? = null,
        timeoutSec: Int = 45,
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val shell = obtainRootShellOrNull(forceRetry = false)
                ?: return@withContext Result.failure(IllegalStateException("Root access is required to manage extra users."))
            if (!shell.isRoot) {
                return@withContext Result.failure(IllegalStateException("Root access is required to manage extra users."))
            }
            val safePrefix = shellQuote(termuxPrefix)
            val safeArgs = args.joinToString(" ") { shellQuote(it) }
            val standalone = isStandalonePrefix(termuxPrefix)
            val stdinPipe = if (stdinLine != null) "printf '%s\\n' ${shellQuote(stdinLine)} | " else ""
            val runBlock = if (standalone) {
                """
                if [ ! -x "${'$'}PREFIX/bin/smb-chroot" ]; then
                  echo "Standalone runtime not set up yet. Install it from Control first." >&2
                  exit 4
                fi
                ${stdinPipe}run_to $timeoutSec "${'$'}PREFIX/bin/smb-chroot" /usr/bin/env HOME="${'$'}ADMIN_DIR" TMPDIR="${'$'}PREFIX/tmp" PYTHONDONTWRITEBYTECODE=1 PYTHONUNBUFFERED=1 /usr/bin/python3 "${'$'}ADMIN_PY" $safeArgs
                """.trimIndent()
            } else {
                """
                PYBIN=""
                for _p in "${'$'}PREFIX/bin/python3" "${'$'}PREFIX/bin/python"; do
                  if [ -x "${'$'}_p" ]; then PYBIN="${'$'}_p"; break; fi
                done
                if [ -z "${'$'}PYBIN" ]; then
                  echo "python3 is missing. Start the admin console once or install python." >&2
                  exit 4
                fi
                ${stdinPipe}run_to $timeoutSec env HOME="${'$'}ADMIN_DIR" TMPDIR="${'$'}PREFIX/tmp" LD_LIBRARY_PATH="${'$'}PREFIX/lib" PATH="${'$'}PREFIX/bin:/system/bin:/system/xbin:/vendor/bin" PYTHONDONTWRITEBYTECODE=1 PYTHONUNBUFFERED=1 "${'$'}PYBIN" "${'$'}ADMIN_PY" $safeArgs
                """.trimIndent()
            }
            val cmd = """
                run_to() { if command -v timeout >/dev/null 2>&1; then timeout "${'$'}@"; else shift; "${'$'}@"; fi; }
                ulimit -f unlimited 2>/dev/null || true
                PREFIX=$safePrefix
                ADMIN_DIR="${'$'}PREFIX/var/lib/a30s-admin"
                ADMIN_PY="${'$'}ADMIN_DIR/smbadmin.py"
                if [ ! -f "${'$'}ADMIN_PY" ] || [ ! -f "${'$'}ADMIN_DIR/admin.json" ]; then
                  echo "Deploy script v62 and start the Admin Console once before managing users." >&2
                  exit 3
                fi
                $runBlock
            """.trimIndent()
            val res = Shell.cmd(cmd).exec()
            val out = res.out.joinToString("\n").trim()
            val err = res.err.joinToString("\n").trim()
            if (res.isSuccess) {
                Result.success(out)
            } else {
                // smbadmin.py --json prints {"ok": false, "error": "..."} to stdout on handled errors.
                val jsonErr = extractJsonObject(out)?.optString("error")?.takeIf { it.isNotBlank() }
                val message = jsonErr ?: err.ifBlank { out.ifBlank { "Command failed (exit ${res.code})" } }
                Result.failure(IllegalStateException(message))
            }
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    override suspend fun listExtraUsers(termuxPrefix: String): Result<ExtraUsersSnapshot> =
        runAdminPy(termuxPrefix, listOf("users-json"), timeoutSec = 30).mapCatching { out ->
            val root = extractJsonObject(out)
                ?: throw IllegalStateException("Unexpected response from server. Redeploy v62 and restart the Admin Console.")
            val sdArr = root.optJSONArray("sd") ?: JSONArray()
            val sdPaths = buildList {
                for (i in 0 until sdArr.length()) {
                    sdArr.optString(i).takeIf { it.isNotBlank() }?.let(::add)
                }
            }
            val usersArr = root.optJSONArray("users") ?: JSONArray()
            val users = buildList {
                for (i in 0 until usersArr.length()) {
                    val u = usersArr.optJSONObject(i) ?: continue
                    val foldersArr = u.optJSONArray("folders") ?: JSONArray()
                    val folders = buildList {
                        for (j in 0 until foldersArr.length()) {
                            val f = foldersArr.optJSONObject(j) ?: continue
                            val path = f.optString("path").trim()
                            if (path.isNotEmpty()) {
                                add(ExtraUserFolder(path = path, rw = f.optBoolean("rw", false)))
                            }
                        }
                    }
                    val sharesArr = u.optJSONArray("shares") ?: JSONArray()
                    val shares = buildList {
                        for (j in 0 until sharesArr.length()) {
                            val s = sharesArr.optJSONObject(j) ?: continue
                            val sName = s.optString("name").trim()
                            if (sName.isNotEmpty()) {
                                add(
                                    ExtraUserShare(
                                        name = sName,
                                        path = s.optString("path"),
                                        rw = s.optBoolean("rw", false),
                                    )
                                )
                            }
                        }
                    }
                    val webObj = u.optJSONObject("web")
                    val hasWebLogin = if (webObj == null || !webObj.has("has") || webObj.isNull("has")) {
                        null
                    } else {
                        webObj.optBoolean("has")
                    }
                    add(
                        ExtraUserItem(
                            name = u.optString("name"),
                            folders = folders,
                            disabled = u.optBoolean("disabled", false),
                            webMode = WebAccessMode.fromApi(webObj?.optString("mode")),
                            webKind = webObj?.optString("kind").orEmpty().ifBlank { "none" },
                            webHasLogin = hasWebLogin,
                            hasPassword = u.optBoolean("has_pw", true),
                            shares = shares,
                        )
                    )
                }
            }
            ExtraUsersSnapshot(
                mainUser = root.optString("main"),
                smbPort = root.optInt("smb_port", 445).takeIf { it > 0 } ?: 445,
                webPort = root.optInt("web_port", 8080).takeIf { it > 0 } ?: 8080,
                webBackend = root.optString("web_backend"),
                webOff = root.optBoolean("web_off", false),
                lockdownReason = root.optString("lockdown"),
                internalPath = root.optString("internal").ifBlank { "/storage/emulated/0" },
                sdPaths = sdPaths,
                users = users,
            )
        }

    override suspend fun saveExtraUser(request: UserSaveRequest, termuxPrefix: String): Result<String> {
        request.validationError()?.let { return Result.failure(IllegalArgumentException(it)) }
        val args = mutableListOf("user-set", request.name.trim())
        request.folders.forEach { folder ->
            val cleanPath = folder.path.trim()
            if (cleanPath.isNotEmpty()) {
                args.add("--folder")
                args.add(if (folder.rw) "$cleanPath:rw" else cleanPath)
            }
        }
        args.add("--web")
        args.add(request.webMode.apiValue)
        args.add("--json")
        return runAdminPy(termuxPrefix, args, stdinLine = request.password, timeoutSec = 90).mapCatching { out ->
            val obj = extractJsonObject(out)
            if (obj != null && !obj.optBoolean("ok", true)) {
                throw IllegalStateException(obj.optString("error").ifBlank { "Could not save user." })
            }
            obj?.optString("warning").orEmpty().trim()
        }
    }

    override suspend fun toggleExtraUser(name: String, disabled: Boolean, termuxPrefix: String): Result<String> =
        runAdminPy(
            termuxPrefix,
            listOf("user-toggle", name.trim(), if (disabled) "off" else "on", "--json"),
            timeoutSec = 90,
        ).mapCatching { out ->
            val obj = extractJsonObject(out)
            if (obj != null && !obj.optBoolean("ok", true)) {
                throw IllegalStateException(obj.optString("error").ifBlank { "Could not update user." })
            }
            obj?.optString("warning").orEmpty().trim()
        }

    override suspend fun deleteExtraUser(name: String, termuxPrefix: String): Result<String> =
        runAdminPy(
            termuxPrefix,
            listOf("user-del", name.trim(), "--json"),
            timeoutSec = 90,
        ).mapCatching { out ->
            val obj = extractJsonObject(out)
            if (obj != null && !obj.optBoolean("ok", true)) {
                throw IllegalStateException(obj.optString("error").ifBlank { "Could not remove user." })
            }
            obj?.optString("warning").orEmpty().trim()
        }

    override suspend fun browseStorageFolders(path: String, termuxPrefix: String): Result<FolderListing> {
        val target = path.trim().ifEmpty { "/storage" }
        return runAdminPy(termuxPrefix, listOf("user-ls", target), timeoutSec = 25).mapCatching { out ->
            val obj = extractJsonObject(out)
                ?: throw IllegalStateException("Could not read folder listing.")
            val dirsArr = obj.optJSONArray("dirs") ?: JSONArray()
            val dirs = buildList {
                for (i in 0 until dirsArr.length()) {
                    dirsArr.optString(i).takeIf { it.isNotBlank() }?.let(::add)
                }
            }
            FolderListing(
                path = obj.optString("path").ifBlank { target },
                dirs = dirs,
                error = obj.optString("error"),
            )
        }
    }

    override suspend fun syncExtraUsersWeb(termuxPrefix: String): Result<String> =
        runAdminPy(termuxPrefix, listOf("web", "on"), timeoutSec = 90).map { out ->
            out.lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .joinToString(" ")
                .ifBlank { "Web logins synced" }
        }

    private fun extractJsonObject(raw: String): JSONObject? {
        val start = raw.indexOf('{')
        val end = raw.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        return runCatching { JSONObject(raw.substring(start, end + 1)) }.getOrNull()
    }

    companion object {
        private val ansiRegex = Regex("""\u001B\[[0-9;?]*[ -/]*[@-~]""")

        fun cleanTerminalLine(raw: String): String =
            raw.replace(ansiRegex, "").replace("\u0000", "")

        fun shellQuote(value: String): String = "'" + value.replace("'", "'\\''") + "'"

        /**
         * Builds a pure-POSIX `/system/bin/sh` cancellation script with zero per-PID external forks.
         * It snapshots `/proc/[0-9]` PPIDs once, matches by pidfile + unique job token in environ
         * (1 grep total) + unique job script filename in cmdline, skips persistent NAS daemons,
         * sends TERM to children-first, waits briefly, then sends KILL to any stubborn survivors.
         */
        internal fun buildKillCommandScript(
            pidFilePath: String,
            jobScriptName: String? = null,
            jobToken: String? = null,
        ): String {
            val safePidFile = shellQuote(pidFilePath)
            val safeScriptName = shellQuote(jobScriptName.orEmpty())
            val safeToken = shellQuote(jobToken.orEmpty())
            return """
                #!/system/bin/sh
                PID_FILE=$safePidFile
                JOB_SCRIPT=$safeScriptName
                JOB_TOKEN=$safeToken
                SELF_PID="${'$'}${'$'}"
                CALLER_PPID="${'$'}{PPID:-0}"

                is_daemon_cmd() {
                  case "${'$'}1" in
                    *smbd*|*nmbd*|*fbquantum*|*filebrowser*|*miniserve*|*smbadmin.py*serve*|*rootsmb_kill_*) return 0 ;;
                    *) return 1 ;;
                  esac
                }

                SEEN=" "
                ROOT_PIDS=""
                add_root() {
                  _r="${'$'}1"
                  case "${'$'}_r" in ''|*[!0-9]*) return ;; esac
                  [ "${'$'}_r" -le 1 ] 2>/dev/null && return
                  [ "${'$'}_r" = "${'$'}SELF_PID" ] && return
                  [ "${'$'}_r" = "${'$'}CALLER_PPID" ] && return
                  case "${'$'}SEEN" in *" ${'$'}_r "*) return ;; esac
                  if [ -r "/proc/${'$'}_r/cmdline" ]; then
                    _cmd=$(tr '\0' ' ' < "/proc/${'$'}_r/cmdline" 2>/dev/null || true)
                    if is_daemon_cmd "${'$'}_cmd"; then return; fi
                  fi
                  SEEN="${'$'}SEEN${'$'}_r "
                  ROOT_PIDS="${'$'}ROOT_PIDS ${'$'}_r"
                }

                if [ -f "${'$'}PID_FILE" ]; then
                  read -r _pf_pid < "${'$'}PID_FILE" 2>/dev/null || _pf_pid=""
                  _pf_pid="${'$'}{_pf_pid%%[!0-9]*}"
                  [ -n "${'$'}_pf_pid" ] && add_root "${'$'}_pf_pid"
                fi

                if [ -n "${'$'}JOB_TOKEN" ]; then
                  _tok_hits=$(grep -laF "ROOTSMB_JOB_TOKEN=${'$'}JOB_TOKEN" /proc/[0-9]*/environ 2>/dev/null || grep -lF "ROOTSMB_JOB_TOKEN=${'$'}JOB_TOKEN" /proc/[0-9]*/environ 2>/dev/null || true)
                  for _ef in ${'$'}_tok_hits; do
                    _ep="${'$'}{_ef#/proc/}"
                    _ep="${'$'}{_ep%/environ}"
                    add_root "${'$'}_ep"
                  done
                fi

                if [ -n "${'$'}JOB_SCRIPT" ]; then
                  _cmd_hits=$(grep -laF "${'$'}JOB_SCRIPT" /proc/[0-9]*/cmdline 2>/dev/null || grep -lF "${'$'}JOB_SCRIPT" /proc/[0-9]*/cmdline 2>/dev/null || true)
                  for _cf in ${'$'}_cmd_hits; do
                    _cp="${'$'}{_cf#/proc/}"
                    _cp="${'$'}{_cp%/cmdline}"
                    add_root "${'$'}_cp"
                  done
                fi

                # Pure-POSIX single-pass snapshot of pid:ppid across /proc (zero external forks!)
                PROC_MAP=""
                for _d in /proc/[0-9]*; do
                  [ -r "${'$'}_d/stat" ] || continue
                  _pid="${'$'}{_d#/proc/}"
                  read -r _stat < "${'$'}_d/stat" 2>/dev/null || continue
                  _rest="${'$'}{_stat#*) }"
                  set -- ${'$'}_rest
                  _ppid="${'$'}2"
                  case "${'$'}_ppid" in ''|*[!0-9]*) continue ;; esac
                  PROC_MAP="${'$'}PROC_MAP ${'$'}_pid:${'$'}_ppid"
                done

                # Iterative BFS (no recursion / no `local` keyword needed in strict POSIX sh)
                TARGETS=""
                QUEUE="${'$'}ROOT_PIDS"
                while [ -n "${'$'}QUEUE" ]; do
                  set -- ${'$'}QUEUE
                  _parent="${'$'}1"
                  shift
                  QUEUE="${'$'}*"
                  [ -z "${'$'}_parent" ] && continue
                  case " ${'$'}TARGETS " in *" ${'$'}_parent "*) continue ;; esac
                  # Prepend so deepest children are signalled before their parent
                  TARGETS="${'$'}_parent ${'$'}TARGETS"
                  for _pair in ${'$'}PROC_MAP; do
                    _c="${'$'}{_pair%%:*}"
                    _pp="${'$'}{_pair#*:}"
                    if [ "${'$'}_pp" = "${'$'}_parent" ]; then
                      case " ${'$'}TARGETS ${'$'}QUEUE " in
                        *" ${'$'}_c "*) ;;
                        *)
                          if [ -r "/proc/${'$'}_c/cmdline" ]; then
                            _ccmd=$(tr '\0' ' ' < "/proc/${'$'}_c/cmdline" 2>/dev/null || true)
                            if is_daemon_cmd "${'$'}_ccmd"; then continue; fi
                          fi
                          QUEUE="${'$'}QUEUE ${'$'}_c"
                          ;;
                      esac
                    fi
                  done
                done

                COUNT=0
                for _t in ${'$'}TARGETS; do
                  [ -z "${'$'}_t" ] && continue
                  [ "${'$'}_t" -le 1 ] 2>/dev/null && continue
                  [ "${'$'}_t" = "${'$'}SELF_PID" ] && continue
                  [ "${'$'}_t" = "${'$'}CALLER_PPID" ] && continue
                  if kill -TERM "${'$'}_t" 2>/dev/null; then
                    COUNT=$((COUNT + 1))
                  fi
                done

                STILL_ALIVE=0
                for _t in ${'$'}TARGETS; do
                  [ -n "${'$'}_t" ] && kill -0 "${'$'}_t" 2>/dev/null && STILL_ALIVE=1 && break
                done

                if [ "${'$'}STILL_ALIVE" = "1" ]; then
                  sleep 0.35 2>/dev/null || sleep 1
                  for _t in ${'$'}TARGETS; do
                    [ -z "${'$'}_t" ] && continue
                    [ "${'$'}_t" -le 1 ] 2>/dev/null && continue
                    [ "${'$'}_t" = "${'$'}SELF_PID" ] && continue
                    [ "${'$'}_t" = "${'$'}CALLER_PPID" ] && continue
                    if kill -0 "${'$'}_t" 2>/dev/null; then
                      kill -KILL "${'$'}_t" 2>/dev/null && COUNT=$((COUNT + 1))
                    fi
                  done
                fi

                rm -f "${'$'}PID_FILE" 2>/dev/null || true
                if [ "${'$'}COUNT" -gt 0 ]; then
                  echo "KILLED:${'$'}COUNT"
                else
                  echo "NONE"
                fi
            """.trimIndent()
        }

        internal fun buildChrootWrapperScript(
            termuxPrefix: String,
            runtimeRoot: String,
            rootfs: String,
            homeDir: String,
        ): String = """
            #!/system/bin/sh
            ulimit -f unlimited 2>/dev/null || true
            if [ -f /etc/alpine-release ]; then
              exec "${'$'}@"
            fi
            ROOT="$runtimeRoot"
            ROOTFS="$rootfs"
            PREFIX="$termuxPrefix"
            HOME_DIR="$homeDir"
            mkdir -p "${'$'}PREFIX/bin" "${'$'}PREFIX/tmp" "${'$'}PREFIX/var/lib/a30s-admin" "${'$'}HOME_DIR" 2>/dev/null || true

            BUSY_MOUNT=""
            for _bb in /data/adb/magisk/busybox /data/adb/ksu/bin/busybox /data/adb/ap/bin/busybox; do
              if [ -x "${'$'}_bb" ]; then BUSY_MOUNT="${'$'}_bb mount"; break; fi
            done
            is_mounted() {
              awk -v p="${'$'}1" '${'$'}2 == p {found=1} END {exit !found}' /proc/mounts 2>/dev/null
            }
            is_shared_mount() {
              awk -v p="${'$'}1" '${'$'}5 == p {for(i=7;i<=NF;i++){if(${'$'}i=="-"){break} if(${'$'}i~/^shared:/){f=1}}} END{exit !f}' /proc/self/mountinfo 2>/dev/null
            }
            isolate_mount() {
              _mp="${'$'}1"
              mount --make-rslave "${'$'}_mp" 2>/dev/null && return 0
              mount --make-rprivate "${'$'}_mp" 2>/dev/null && return 0
              mount -o rslave "${'$'}_mp" 2>/dev/null && return 0
              mount -o rprivate "${'$'}_mp" 2>/dev/null && return 0
              if [ -n "${'$'}BUSY_MOUNT" ]; then
                ${'$'}BUSY_MOUNT --make-rslave "${'$'}_mp" 2>/dev/null && return 0
                ${'$'}BUSY_MOUNT --make-rprivate "${'$'}_mp" 2>/dev/null && return 0
              fi
              return 1
            }
            bind_dir() {
              src="${'$'}1"; dst="${'$'}2"
              [ -d "${'$'}src" ] || return 0
              mkdir -p "${'$'}dst" 2>/dev/null || return 0
              if is_mounted "${'$'}dst"; then return 0; fi
              if mount --rbind "${'$'}src" "${'$'}dst" 2>/dev/null; then
                isolate_mount "${'$'}dst" || true
                return 0
              fi
              if mount -o rbind "${'$'}src" "${'$'}dst" 2>/dev/null; then
                isolate_mount "${'$'}dst" || true
                return 0
              fi
              if [ -n "${'$'}BUSY_MOUNT" ] && ${'$'}BUSY_MOUNT --rbind "${'$'}src" "${'$'}dst" 2>/dev/null; then
                isolate_mount "${'$'}dst" || true
                return 0
              fi
              if mount -o bind "${'$'}src" "${'$'}dst" 2>/dev/null; then
                isolate_mount "${'$'}dst" || true
              fi
            }

            if ! is_mounted "${'$'}ROOTFS/proc"; then
              mkdir -p "${'$'}ROOTFS/proc" 2>/dev/null || true
              mount -t proc proc "${'$'}ROOTFS/proc" 2>/dev/null || bind_dir /proc "${'$'}ROOTFS/proc"
            fi
            if ! is_mounted "${'$'}ROOTFS/sys"; then
              mkdir -p "${'$'}ROOTFS/sys" 2>/dev/null || true
              mount -t sysfs sysfs "${'$'}ROOTFS/sys" 2>/dev/null || bind_dir /sys "${'$'}ROOTFS/sys"
            fi
            bind_dir /dev "${'$'}ROOTFS/dev"
            if [ -d /dev/binderfs ] && ! is_mounted "${'$'}ROOTFS/dev/binderfs"; then
              bind_dir /dev/binderfs "${'$'}ROOTFS/dev/binderfs"
            fi
            if [ -d /dev/pts ] && ! is_mounted "${'$'}ROOTFS/dev/pts"; then
              mkdir -p "${'$'}ROOTFS/dev/pts" 2>/dev/null || true
              mount -t devpts devpts "${'$'}ROOTFS/dev/pts" -o gid=5,mode=620 2>/dev/null || bind_dir /dev/pts "${'$'}ROOTFS/dev/pts"
            fi
            mkdir -p "${'$'}ROOTFS/dev/shm" "${'$'}ROOTFS/tmp" 2>/dev/null || true
            chmod 1777 "${'$'}ROOTFS/dev/shm" "${'$'}ROOTFS/tmp" "${'$'}PREFIX/tmp" 2>/dev/null || true

            # Ensure /storage and /mnt include real internal storage AND any removable SD card (bypass FUSE stubs/0711 restrictions).
            has_real_int() {
              _dir="${'$'}1"
              [ -d "${'$'}_dir" ] || return 1
              for _e in "${'$'}_dir"/* "${'$'}_dir"/.*; do
                _bn=${'$'}{_e##*/}
                case "${'$'}_bn" in ""|.|..|Android|obb|.nomedia) continue ;; esac
                [ -e "${'$'}_e" ] && return 0
              done
              return 1
            }
            pick_host_int() {
              _fallback=""
              for _ih in /storage/emulated/0 /mnt/pass_through/0/emulated/0 /mnt/user/0/emulated/0 /mnt/runtime/full/emulated/0 /mnt/runtime/write/emulated/0 /data/media/0; do
                [ -d "${'$'}_ih" ] || continue
                if has_real_int "${'$'}_ih"; then
                  echo "${'$'}_ih"
                  return 0
                fi
                if [ -z "${'$'}_fallback" ] && { [ -d "${'$'}_ih/Android" ] || [ -n "${'$'}(ls -A "${'$'}_ih" 2>/dev/null | head -n 1)" ]; }; then
                  _fallback="${'$'}_ih"
                fi
              done
              [ -n "${'$'}_fallback" ] && echo "${'$'}_fallback"
            }

            HOST_INT="${'$'}(pick_host_int)"
            NEED_ISOLATE_STORAGE=0
            if [ -n "${'$'}HOST_INT" ]; then
              if ! has_real_int "${'$'}ROOTFS/storage/emulated/0" && has_real_int "${'$'}HOST_INT"; then
                NEED_ISOLATE_STORAGE=1
              elif [ ! -r "${'$'}ROOTFS/storage/emulated" ] || [ ! -x "${'$'}ROOTFS/storage/emulated" ]; then
                NEED_ISOLATE_STORAGE=1
              elif [ ! -d "${'$'}ROOTFS/storage/emulated/0/Android" ] && [ -z "${'$'}(ls -A "${'$'}ROOTFS/storage/emulated/0" 2>/dev/null | head -n 1)" ]; then
                NEED_ISOLATE_STORAGE=1
              fi
            fi
            if [ "${'$'}NEED_ISOLATE_STORAGE" = "0" ]; then
              for hsd in /storage/* /mnt/media_rw/*; do
                [ -d "${'$'}hsd" ] || continue
                base=${'$'}{hsd##*/}
                case "${'$'}base" in emulated|self|enc_emulated|obb|.*) continue ;; esac
                if [ -n "${'$'}(ls -A "${'$'}hsd" 2>/dev/null | head -n 1)" ] && [ -z "${'$'}(ls -A "${'$'}ROOTFS/storage/${'$'}base" 2>/dev/null | head -n 1)" ]; then
                  NEED_ISOLATE_STORAGE=1
                  break
                fi
              done
            fi

            if [ "${'$'}NEED_ISOLATE_STORAGE" = "1" ]; then
              if is_mounted "${'$'}ROOTFS/storage"; then
                isolate_mount "${'$'}ROOTFS/storage" || true
                if ! is_shared_mount "${'$'}ROOTFS/storage"; then
                  umount -l "${'$'}ROOTFS/storage" 2>/dev/null || true
                fi
              fi
              if is_mounted "${'$'}ROOTFS/storage" && is_shared_mount "${'$'}ROOTFS/storage"; then
                # Mount an independent private tmpfs over /storage inside chroot so host mounts aren't touched.
                mount -t tmpfs -o mode=0755 tmpfs "${'$'}ROOTFS/storage" 2>/dev/null || true
                isolate_mount "${'$'}ROOTFS/storage" || true
              fi
            fi

            if ! is_mounted "${'$'}ROOTFS/storage"; then
              bind_dir /storage "${'$'}ROOTFS/storage"
              if [ -n "${'$'}HOST_INT" ] && ! has_real_int "${'$'}ROOTFS/storage/emulated/0" && has_real_int "${'$'}HOST_INT"; then
                isolate_mount "${'$'}ROOTFS/storage" || true
                mount -t tmpfs -o mode=0755 tmpfs "${'$'}ROOTFS/storage" 2>/dev/null || true
                isolate_mount "${'$'}ROOTFS/storage" || true
              fi
            fi

            bind_dir /mnt "${'$'}ROOTFS/mnt"
            [ -d /mnt/media_rw ] && bind_dir /mnt/media_rw "${'$'}ROOTFS/mnt/media_rw"

            # Directly populate or bind internal storage and SD cards when tmpfs or missing/FUSE-stubbed.
            if [ -n "${'$'}HOST_INT" ]; then
              _CUR_INT_REAL=0
              has_real_int "${'$'}ROOTFS/storage/emulated/0" && _CUR_INT_REAL=1
              _HOST_INT_REAL=0
              has_real_int "${'$'}HOST_INT" && _HOST_INT_REAL=1
              if [ "${'$'}_CUR_INT_REAL" = "0" ] && { [ "${'$'}_HOST_INT_REAL" = "1" ] || [ -z "${'$'}(ls -A "${'$'}ROOTFS/storage/emulated/0" 2>/dev/null | head -n 1)" ]; }; then
                if ! is_shared_mount "${'$'}ROOTFS/storage"; then
                  mkdir -p "${'$'}ROOTFS/storage/emulated/0" 2>/dev/null || true
                  chmod 0755 "${'$'}ROOTFS/storage/emulated" 2>/dev/null || true
                  is_mounted "${'$'}ROOTFS/storage/emulated/0" && umount -l "${'$'}ROOTFS/storage/emulated/0" 2>/dev/null || true
                  bind_dir "${'$'}HOST_INT" "${'$'}ROOTFS/storage/emulated/0"
                fi
              fi
            fi
            if [ ! -e "${'$'}ROOTFS/storage/self/primary" ] && ! is_shared_mount "${'$'}ROOTFS/storage"; then
              mkdir -p "${'$'}ROOTFS/storage/self" 2>/dev/null || true
              ln -sf /storage/emulated/0 "${'$'}ROOTFS/storage/self/primary" 2>/dev/null || true
            fi
            # Directly bind any removable SD card that still isn't visible under ROOTFS/storage/<id>.
            for hsd in /storage/* /mnt/media_rw/*; do
              [ -d "${'$'}hsd" ] || continue
              base=${'$'}{hsd##*/}
              case "${'$'}base" in emulated|self|enc_emulated|obb|.*) continue ;; esac
              if [ -z "${'$'}(ls -A "${'$'}ROOTFS/storage/${'$'}base" 2>/dev/null | head -n 1)" ] && [ -n "${'$'}(ls -A "${'$'}hsd" 2>/dev/null | head -n 1)" ]; then
                if ! is_shared_mount "${'$'}ROOTFS/storage"; then
                  mkdir -p "${'$'}ROOTFS/storage/${'$'}base" 2>/dev/null || true
                  bind_dir "${'$'}hsd" "${'$'}ROOTFS/storage/${'$'}base"
                fi
              fi
            done
            for android_dir in /system /vendor /apex /linkerconfig /product /system_ext /odm /system_dlkm /vendor_dlkm /vendor_overlay /oem /metadata /my_product /mnt/vendor /data/app /data/dalvik-cache /data/resource-cache /data/misc /data/local/tmp /data/adb /data/media; do
              bind_dir "${'$'}android_dir" "${'$'}ROOTFS${'$'}android_dir"
            done
            chmod 1777 "${'$'}ROOTFS/data/local/tmp" 2>/dev/null || true
            # Directly bind any /apex/* submounts (com.android.art, runtime, i18n, tzdata, sharedlibs) left empty by non-recursive bind.
            if [ -d /apex ] && ! is_shared_mount "${'$'}ROOTFS/apex"; then
              for _ax in /apex/*; do
                [ -d "${'$'}_ax" ] || continue
                _an=${'$'}{_ax##*/}
                case "${'$'}_an" in ""|.|..) continue ;; esac
                if [ -n "${'$'}(ls -A "${'$'}_ax" 2>/dev/null | head -n 1)" ] && [ -z "${'$'}(ls -A "${'$'}ROOTFS/apex/${'$'}_an" 2>/dev/null | head -n 1)" ]; then
                  bind_dir "${'$'}_ax" "${'$'}ROOTFS/apex/${'$'}_an"
                fi
              done
            fi
            if [ -d /linkerconfig ] && ! is_shared_mount "${'$'}ROOTFS/linkerconfig"; then
              for _lx in /linkerconfig/*; do
                [ -d "${'$'}_lx" ] || continue
                _ln=${'$'}{_lx##*/}
                case "${'$'}_ln" in ""|.|..) continue ;; esac
                if [ -n "${'$'}(ls -A "${'$'}_lx" 2>/dev/null | head -n 1)" ] && [ -z "${'$'}(ls -A "${'$'}ROOTFS/linkerconfig/${'$'}_ln" 2>/dev/null | head -n 1)" ]; then
                  bind_dir "${'$'}_lx" "${'$'}ROOTFS/linkerconfig/${'$'}_ln"
                fi
              done
            fi
            bind_dir "${'$'}PREFIX" "${'$'}ROOTFS${'$'}PREFIX"
            bind_dir "${'$'}HOME_DIR" "${'$'}ROOTFS${'$'}HOME_DIR"
            [ -e "${'$'}ROOTFS/sdcard" ] || ln -sf /storage/emulated/0 "${'$'}ROOTFS/sdcard" 2>/dev/null || true
            if [ ! -s "${'$'}ROOTFS/etc/resolv.conf" ]; then
              printf 'nameserver 1.1.1.1\nnameserver 8.8.8.8\nnameserver 9.9.9.9\n' > "${'$'}ROOTFS/etc/resolv.conf" 2>/dev/null || true
            fi
            for cf in /system/etc/public.libraries.txt /system/etc/ld.config.txt; do
              if [ -f "${'$'}cf" ] && [ ! -e "${'$'}ROOTFS/etc/${'$'}(basename "${'$'}cf")" ]; then
                ln -sf "${'$'}cf" "${'$'}ROOTFS/etc/${'$'}(basename "${'$'}cf")" 2>/dev/null || true
              fi
            done

            CHROOT_BIN=""
            for b in /system/bin/chroot /system/xbin/chroot /sbin/chroot /vendor/bin/chroot chroot; do
              if command -v "${'$'}b" >/dev/null 2>&1; then CHROOT_BIN="${'$'}b"; break; fi
            done
            if [ -z "${'$'}CHROOT_BIN" ] && /system/bin/toybox chroot --help >/dev/null 2>&1; then
              CHROOT_BIN="/system/bin/toybox chroot"
            fi
            if [ -z "${'$'}CHROOT_BIN" ] && [ -x /data/adb/magisk/busybox ]; then
              CHROOT_BIN="/data/adb/magisk/busybox chroot"
            fi
            if [ -z "${'$'}CHROOT_BIN" ] && [ -x /data/adb/ksu/bin/busybox ]; then
              CHROOT_BIN="/data/adb/ksu/bin/busybox chroot"
            fi
            if [ -z "${'$'}CHROOT_BIN" ] && [ -x /data/adb/ap/bin/busybox ]; then
              CHROOT_BIN="/data/adb/ap/bin/busybox chroot"
            fi
            [ -n "${'$'}CHROOT_BIN" ] || { echo "ERROR: no chroot binary found on device" >&2; exit 127; }

            if [ -z "${'$'}{BOOTCLASSPATH:-}" ]; then
              for rc in /init.environ.rc /system/etc/init/hw/init.environ.rc /vendor/etc/init/hw/init.environ.rc; do
                [ -f "${'$'}rc" ] || continue
                while IFS= read -r ln; do
                  case "${'$'}ln" in
                    export\ BOOTCLASSPATH\ *|export\ DEX2OATBOOTCLASSPATH\ *|export\ SYSTEMSERVERCLASSPATH\ *|export\ ANDROID_ROOT\ *|export\ ANDROID_ART_ROOT\ *|export\ ANDROID_I18N_ROOT\ *|export\ ANDROID_TZDATA_ROOT\ *|export\ ANDROID_RUNTIME_ROOT\ *)
                      eval "${'$'}ln" 2>/dev/null || true ;;
                  esac
                done < "${'$'}rc"
              done
            fi
            if [ -z "${'$'}{BOOTCLASSPATH:-}" ] && [ -r /proc/1/environ ]; then
              for _kv in $(tr '\0' '\n' < /proc/1/environ 2>/dev/null); do
                case "${'$'}_kv" in
                  BOOTCLASSPATH=*|DEX2OATBOOTCLASSPATH=*|SYSTEMSERVERCLASSPATH=*|ANDROID_ROOT=*|ANDROID_ART_ROOT=*|ANDROID_I18N_ROOT=*|ANDROID_TZDATA_ROOT=*|ANDROID_RUNTIME_ROOT=*)
                    export "${'$'}_kv" 2>/dev/null || true ;;
                esac
              done
            fi
            if [ -z "${'$'}{BOOTCLASSPATH:-}" ]; then
              for _zp in /proc/[0-9]*; do
                [ -r "${'$'}_zp/comm" ] || continue
                read -r _zc < "${'$'}_zp/comm" 2>/dev/null || continue
                case "${'$'}_zc" in zygote64|zygote|system_server) ;; *) continue ;; esac
                if [ -r "${'$'}_zp/environ" ]; then
                  for _kv in $(tr '\0' '\n' < "${'$'}_zp/environ" 2>/dev/null); do
                    case "${'$'}_kv" in
                      BOOTCLASSPATH=*|DEX2OATBOOTCLASSPATH=*|SYSTEMSERVERCLASSPATH=*|ANDROID_ROOT=*|ANDROID_ART_ROOT=*|ANDROID_I18N_ROOT=*|ANDROID_TZDATA_ROOT=*|ANDROID_RUNTIME_ROOT=*)
                        export "${'$'}_kv" 2>/dev/null || true ;;
                    esac
                  done
                fi
                [ -n "${'$'}{BOOTCLASSPATH:-}" ] && break
              done
            fi
            [ -z "${'$'}{ANDROID_ART_ROOT:-}" ] && [ -d /apex/com.android.art ] && export ANDROID_ART_ROOT="/apex/com.android.art"
            [ -z "${'$'}{ANDROID_RUNTIME_ROOT:-}" ] && [ -d /apex/com.android.runtime ] && export ANDROID_RUNTIME_ROOT="/apex/com.android.runtime"
            [ -z "${'$'}{ANDROID_I18N_ROOT:-}" ] && [ -d /apex/com.android.i18n ] && export ANDROID_I18N_ROOT="/apex/com.android.i18n"
            [ -z "${'$'}{ANDROID_TZDATA_ROOT:-}" ] && [ -d /apex/com.android.tzdata ] && export ANDROID_TZDATA_ROOT="/apex/com.android.tzdata"

            unset LD_LIBRARY_PATH LD_PRELOAD
            export PREFIX="${'$'}PREFIX"
            export HOME="${'$'}HOME_DIR"
            export TMPDIR="/tmp"
            export TERM="${'$'}{TERM:-dumb}"
            export LANG="C.UTF-8"
            export ANDROID_ROOT="${'$'}{ANDROID_ROOT:-/system}"
            export ANDROID_DATA="${'$'}{ANDROID_DATA:-/data}"
            export ANDROID_STORAGE="${'$'}{ANDROID_STORAGE:-/storage}"
            export EXTERNAL_STORAGE="${'$'}{EXTERNAL_STORAGE:-/sdcard}"
            export PATH="/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin:${'$'}PREFIX/bin:/system/bin:/system/xbin:/vendor/bin"

            if [ ${'$'}# -eq 0 ]; then set -- /bin/sh; fi
            exec ${'$'}CHROOT_BIN "${'$'}ROOTFS" "${'$'}@"
        """.trimIndent()
    }
}
