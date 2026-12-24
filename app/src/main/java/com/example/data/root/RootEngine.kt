package com.example.data.root

import com.example.data.model.DeviceTelemetry
import com.example.data.model.LogStream
import com.example.data.model.RootInfo
import com.example.data.model.RootStatus
import com.example.data.model.ScriptConfig
import com.example.data.model.ServiceHealth
import com.topjohnwu.superuser.CallbackList
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

data class ExecutionResult(
    val exitCode: Int,
    val wasCancelled: Boolean,
    val stdoutCount: Int,
    val stderrCount: Int,
)

interface RootEngine {
    suspend fun requestRootAndProbe(termuxPrefix: String): RootInfo
    suspend fun checkScriptSyntax(scriptFile: File, termuxPrefix: String): Pair<Boolean, String>
    suspend fun deployScriptToTermux(scriptFile: File, termuxPrefix: String): Result<String>
    suspend fun pullScriptFromTermux(termuxPrefix: String): Result<String>
    suspend fun executeCommandStreaming(
        command: String,
        termuxPrefix: String,
        pidFilePath: String,
        useTermuxEnv: Boolean,
        onLine: (LogStream, String) -> Unit,
    ): ExecutionResult
    suspend fun cancelRunningProcess(pidFilePath: String): Boolean
    suspend fun probeTelemetry(config: ScriptConfig, termuxPrefix: String): DeviceTelemetry
}

/**
 * Production root execution engine powered by topjohnwu's libsu library.
 * - Uses Shell.FLAG_MOUNT_MASTER for full Android storage namespace visibility.
 * - Runs long-lived script jobs on a dedicated background Shell instance so cancellation
 *   signals can be dispatched immediately on a separate root shell.
 * - Separates stdout and stderr in real time via libsu CallbackList.
 */
class LibsuRootEngine : RootEngine {

    private val streamExecutor = Executors.newSingleThreadExecutor()

    @Volatile
    private var activeJobShell: Shell? = null

    @Volatile
    private var cancelRequested = false

    override suspend fun requestRootAndProbe(termuxPrefix: String): RootInfo = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        try {
            val shell = Shell.getShell()
            if (!shell.isRoot) {
                return@withContext RootInfo(
                    status = RootStatus.DENIED,
                    errorMessage = "Superuser permission was denied or no root manager is installed. " +
                        "Open Magisk, KernelSU, or APatch -> Superuser and grant RootSMB.",
                    lastCheckedMs = now,
                )
            }
            val safePrefix = shellQuote(termuxPrefix)
            val probeCmd = """
                echo "UID=$(id)"
                echo "SELINUX=$(getenforce 2>/dev/null || echo Unknown)"
                echo "KERNEL=$(uname -r 2>/dev/null || echo Unknown)"
                echo "SU_VER=$(su -V 2>/dev/null || su -v 2>/dev/null | head -n1 || echo Unknown)"
                if [ -d /data/adb/ksu ]; then echo "MGR=KernelSU"
                elif [ -d /data/adb/ap ]; then echo "MGR=APatch"
                elif [ -d /data/adb/magisk ] || command -v magisk >/dev/null 2>&1; then echo "MGR=Magisk"
                else echo "MGR=Root (su)"; fi
                if [ -d $safePrefix ]; then echo "TERMUX=1"; else echo "TERMUX=0"; fi
                if [ -x $safePrefix/bin/bash ]; then echo "BASH=1"; else echo "BASH=0"; fi
                if [ -f $safePrefix/bin/smb ]; then
                  echo "SMB=1"
                  echo "SMB_SIZE=$(wc -c < $safePrefix/bin/smb 2>/dev/null | tr -d ' ')"
                else
                  echo "SMB=0"
                  echo "SMB_SIZE=0"
                fi
            """.trimIndent()
            val result = Shell.cmd(probeCmd).exec()
            val map = mutableMapOf<String, String>()
            for (line in result.out) {
                val idx = line.indexOf('=')
                if (idx > 0) {
                    map[line.substring(0, idx)] = line.substring(idx + 1)
                }
            }
            val suVer = map["SU_VER"]?.takeIf { it.isNotBlank() && it != "Unknown" }
            val mgrBase = map["MGR"] ?: "Root (su)"
            RootInfo(
                status = RootStatus.GRANTED,
                uidLine = map["UID"] ?: "uid=0(root)",
                suManager = if (suVer != null) "$mgrBase ($suVer)" else mgrBase,
                selinux = map["SELINUX"] ?: "Unknown",
                kernel = map["KERNEL"] ?: "",
                termuxInstalled = map["TERMUX"] == "1",
                termuxBashAvailable = map["BASH"] == "1",
                termuxScriptInstalled = map["SMB"] == "1",
                termuxScriptSizeBytes = map["SMB_SIZE"]?.toLongOrNull() ?: 0L,
                lastCheckedMs = now,
            )
        } catch (t: Throwable) {
            val isMissing = t.message?.contains("No such file", ignoreCase = true) == true
            RootInfo(
                status = if (isMissing) RootStatus.UNAVAILABLE else RootStatus.DENIED,
                errorMessage = t.message ?: "Failed to initialize libsu root shell.",
                lastCheckedMs = now,
            )
        }
    }

    override suspend fun checkScriptSyntax(scriptFile: File, termuxPrefix: String): Pair<Boolean, String> =
        withContext(Dispatchers.IO) {
            try {
                val shell = Shell.getShell()
                val safeScript = shellQuote(scriptFile.absolutePath)
                val safePrefix = shellQuote(termuxPrefix)
                val cmd = if (shell.isRoot) {
                    """
                        if [ -x $safePrefix/bin/bash ]; then
                          $safePrefix/bin/bash -n $safeScript
                        else
                          /system/bin/sh -n $safeScript
                        fi
                    """.trimIndent()
                } else {
                    "/system/bin/sh -n $safeScript"
                }
                val res = Shell.cmd(cmd).exec()
                val msg = (res.out + res.err).joinToString("\n").trim()
                if (res.isSuccess) {
                    true to "Syntax check passed (exit 0)."
                } else {
                    false to msg.ifEmpty { "Syntax check failed (exit ${res.code})." }
                }
            } catch (t: Throwable) {
                false to (t.message ?: "Unable to run syntax check.")
            }
        }

    override suspend fun deployScriptToTermux(scriptFile: File, termuxPrefix: String): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                val shell = Shell.getShell()
                if (!shell.isRoot) {
                    return@withContext Result.failure(IllegalStateException("Root access is required to deploy to Termux."))
                }
                val safeSrc = shellQuote(scriptFile.absolutePath)
                val safePrefix = shellQuote(termuxPrefix)
                val deployCmd = """
                    set -e
                    PREFIX=$safePrefix
                    DEST="${'$'}PREFIX/bin/smb"
                    if [ ! -d "${'$'}PREFIX/bin" ]; then
                      echo "Termux bin directory not found: ${'$'}PREFIX/bin" >&2
                      exit 2
                    fi
                    if [ -x "${'$'}PREFIX/bin/bash" ]; then
                      "${'$'}PREFIX/bin/bash" -n $safeSrc
                    fi
                    if [ -f "${'$'}DEST" ]; then
                      cp "${'$'}DEST" "${'$'}DEST.bak"
                    fi
                    cp $safeSrc "${'$'}DEST.new"
                    OWNER=$(stat -c '%u:%g' "${'$'}PREFIX" 2>/dev/null || echo "")
                    if [ -n "${'$'}OWNER" ]; then
                      chown "${'$'}OWNER" "${'$'}DEST.new" 2>/dev/null || true
                    fi
                    chmod 755 "${'$'}DEST.new"
                    mv "${'$'}DEST.new" "${'$'}DEST"
                    SIZE=$(wc -c < "${'$'}DEST" | tr -d ' ')
                    echo "Deployed ${'$'}SIZE bytes to ${'$'}DEST (backup saved at ${'$'}DEST.bak)"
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
            val shell = Shell.getShell()
            if (!shell.isRoot) {
                return@withContext Result.failure(IllegalStateException("Root access is required to read from Termux."))
            }
            val safePrefix = shellQuote(termuxPrefix)
            val res = Shell.cmd("cat $safePrefix/bin/smb").exec()
            if (res.isSuccess && res.out.isNotEmpty()) {
                Result.success(res.out.joinToString("\n"))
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
        pidFilePath: String,
        useTermuxEnv: Boolean,
        onLine: (LogStream, String) -> Unit,
    ): ExecutionResult = withContext(Dispatchers.IO) {
        cancelRequested = false
        val stdoutCount = AtomicInteger(0)
        val stderrCount = AtomicInteger(0)

        val mainShell = Shell.getShell()
        if (!mainShell.isRoot) {
            onLine(LogStream.STDERR, "Root access not granted. Tap 'Grant Root Access' first.")
            return@withContext ExecutionResult(exitCode = 126, wasCancelled = false, stdoutCount = 0, stderrCount = 1)
        }

        val safePrefix = shellQuote(termuxPrefix)
        val termuxHome = File(termuxPrefix).parentFile?.let { File(it, "home").absolutePath }
            ?: "/data/data/com.termux/files/home"
        val safeHome = shellQuote(termuxHome)
        val safePidFile = shellQuote(pidFilePath)

        val envHeader = if (useTermuxEnv) {
            """
            export PREFIX=$safePrefix
            export HOME=$safeHome
            export TMPDIR="${'$'}PREFIX/tmp"
            export LANG="en_US.UTF-8"
            export TERM="dumb"
            export PATH="${'$'}PREFIX/bin:${'$'}PREFIX/bin/applets:/system/bin:/system/xbin"
            export LD_LIBRARY_PATH="${'$'}PREFIX/lib"
            mkdir -p "${'$'}TMPDIR" 2>/dev/null || true
            """.trimIndent()
        } else {
            ""
        }

        val wrappedCommand = """
            $envHeader
            rm -f $safePidFile
            (
              echo ${'$'}${'$'} > $safePidFile
              $command
            ) &
            JOB_PID=${'$'}!
            echo ${'$'}JOB_PID > $safePidFile
            wait ${'$'}JOB_PID
            RC=${'$'}?
            rm -f $safePidFile
            exit ${'$'}RC
        """.trimIndent()

        val stdoutList = object : CallbackList<String>(streamExecutor) {
            override fun onAddElement(e: String) {
                stdoutCount.incrementAndGet()
                onLine(LogStream.STDOUT, e)
            }
        }
        val stderrList = object : CallbackList<String>(streamExecutor) {
            override fun onAddElement(e: String) {
                stderrCount.incrementAndGet()
                onLine(LogStream.STDERR, e)
            }
        }

        var jobShell: Shell? = null
        try {
            jobShell = Shell.Builder.create()
                .setFlags(Shell.FLAG_MOUNT_MASTER)
                .setTimeout(300)
                .build()
            activeJobShell = jobShell
            val result = jobShell.newJob()
                .add(wrappedCommand)
                .to(stdoutList, stderrList)
                .exec()
            ExecutionResult(
                exitCode = result.code,
                wasCancelled = cancelRequested,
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
            activeJobShell = null
            try {
                jobShell?.close()
            } catch (_: Throwable) {
            }
        }
    }

    override suspend fun cancelRunningProcess(pidFilePath: String): Boolean = withContext(Dispatchers.IO) {
        cancelRequested = true
        val safePidFile = shellQuote(pidFilePath)
        val killCmd = """
            if [ -f $safePidFile ]; then
              PID=$(cat $safePidFile 2>/dev/null | tr -d '[:space:]')
              if [ -n "${'$'}PID" ] && [ "${'$'}PID" -gt 1 ] 2>/dev/null; then
                kill -TERM -"${'$'}PID" 2>/dev/null || kill -TERM "${'$'}PID" 2>/dev/null || true
                sleep 0.5
                kill -KILL -"${'$'}PID" 2>/dev/null || kill -KILL "${'$'}PID" 2>/dev/null || true
              fi
              rm -f $safePidFile
              echo "KILLED"
            fi
        """.trimIndent()
        var killerShell: Shell? = null
        return@withContext try {
            killerShell = Shell.Builder.create()
                .setFlags(Shell.FLAG_MOUNT_MASTER)
                .setTimeout(10)
                .build()
            val res = killerShell.newJob().add(killCmd).exec()
            try {
                activeJobShell?.close()
            } catch (_: Throwable) {
            }
            res.isSuccess
        } catch (_: Throwable) {
            try {
                activeJobShell?.close()
            } catch (_: Throwable) {
            }
            false
        } finally {
            try {
                killerShell?.close()
            } catch (_: Throwable) {
            }
        }
    }

    override suspend fun probeTelemetry(config: ScriptConfig, termuxPrefix: String): DeviceTelemetry =
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val shell = try {
                Shell.getShell()
            } catch (_: Throwable) {
                return@withContext DeviceTelemetry(lastUpdatedMs = now)
            }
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
                IP=$(ip -4 addr show wlan0 2>/dev/null | awk '/inet /{print ${'$'}2}' | cut -d/ -f1 | head -n1)
                [ -z "${'$'}IP" ] && IP=$(ip -4 addr show scope global 2>/dev/null | awk '/inet /{print ${'$'}2}' | cut -d/ -f1 | grep -v '^127\.' | head -n1)
                echo "IP=${'$'}IP"
                check_port() {
                  (echo > /dev/tcp/127.0.0.1/"${'$'}1") 2>/dev/null && echo 1 || \
                  (ss -ltn 2>/dev/null | grep -q ":${'$'}1 " && echo 1 || echo 0)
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
                SD=$(grep -oE ' /storage/[A-Za-z0-9-]+ ' /proc/mounts 2>/dev/null | tr -d ' ' | grep -vx '/storage/emulated' | sort -u | head -n1)
                echo "SD=${'$'}SD"
                DF_LINE=$(df -k $safeSharePath 2>/dev/null | tail -n1)
                echo "DF=${'$'}DF_LINE"
                for d in /sys/class/power_supply/*; do
                  T=$(cat "${'$'}d/type" 2>/dev/null)
                  if [ "${'$'}T" = "Battery" ] && [ -r "${'$'}d/capacity" ]; then
                    echo "BAT=$(cat "${'$'}d/capacity" 2>/dev/null)"
                    echo "BAT_ST=$(cat "${'$'}d/status" 2>/dev/null)"
                    break
                  fi
                done
                [ -f /data/adb/service.d/a30s-smb.sh ] && echo "AUTO_MAGISK=1" || echo "AUTO_MAGISK=0"
                [ -f "${'$'}HOME_DIR/.termux/boot/a30s-smb" ] && echo "AUTO_BOOT=1" || echo "AUTO_BOOT=0"
                if [ -x "${'$'}PREFIX/bin/smbstatus" ] && [ -f "${'$'}PREFIX/etc/samba/smb.conf" ]; then
                  CLIENTS=$(LD_LIBRARY_PATH="${'$'}PREFIX/lib" "${'$'}PREFIX/bin/smbstatus" -b -s "${'$'}PREFIX/etc/samba/smb.conf" 2>/dev/null | awk '/^[0-9]+ /{c++} END{print c+0}')
                  echo "CLIENTS=${'$'}CLIENTS"
                fi
            """.trimIndent()

            val res = Shell.cmd(probe).exec()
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
            val backend = kv["BACKEND"].orEmpty()

            val dfParts = kv["DF"]?.split(Regex("\\s+")).orEmpty()
            val totalKb = dfParts.getOrNull(1)?.toDoubleOrNull()
            val availKb = dfParts.getOrNull(3)?.toDoubleOrNull()
            val totalGb = totalKb?.let { "%.1f".format(it / 1_048_576.0) }.orEmpty()
            val freeGb = availKb?.let { "%.1f".format(it / 1_048_576.0) }.orEmpty()

            val batStatus = kv["BAT_ST"].orEmpty().lowercase()
            val services = listOf(
                ServiceHealth(
                    id = "smb",
                    name = "SMB Server",
                    running = smbdUp || smbPort != null,
                    detail = smbPort?.let { "port $it" } ?: if (smbdUp) "running" else "stopped",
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
                    detail = if (webUp) "${backend.ifEmpty { config.webServer }} :$webPort" else "port $webPort",
                ),
                ServiceHealth(
                    id = "admin",
                    name = "Admin Console",
                    running = adminUp,
                    detail = if (adminUp) "port $adminPort" else "stopped",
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
                autostartMagisk = kv["AUTO_MAGISK"] == "1",
                autostartTermuxBoot = kv["AUTO_BOOT"] == "1",
                activeSmbClients = kv["CLIENTS"]?.toIntOrNull(),
                services = services,
                lastUpdatedMs = now,
            )
        }

    companion object {
        fun shellQuote(value: String): String = "'" + value.replace("'", "'\\''") + "'"
    }
}
