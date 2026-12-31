package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.MainActivity
import com.example.data.repo.ScriptRepository
import com.example.data.root.LibsuRootEngine
import com.example.data.script.ScriptParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class RootSmbKeepAliveService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeTask: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        activeInstance = this
        wakeLockSuppressed = loadSuppressed(this)
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        activeInstance = this
        val action = intent?.action ?: ACTION_KEEP_ALIVE_RUNNING
        when (action) {
            ACTION_STOP_ALL -> {
                startForegroundCompat("Stopping servers…")
                activeTask?.cancel()
                activeTask = scope.launch {
                    runCatching {
                        val repo = ScriptRepository(applicationContext)
                        val engine = LibsuRootEngine()
                        val prefix = repo.termuxPrefix
                        val info = engine.requestRootAndProbe(prefix, forceRetry = false)
                        if (info.isGranted) {
                            val qp = "'${prefix.replace("'", "'\"'\"'")}'"
                            val cmd = if (repo.isStandaloneMode(prefix)) {
                                "if [ -x $qp/bin/smb-chroot ] && [ -x $qp/bin/smb ]; then " +
                                    "$qp/bin/smb-chroot /bin/bash $qp/bin/smb stop; " +
                                    "elif [ -x $qp/bin/smb ]; then $qp/bin/smb stop; fi"
                            } else {
                                "if [ -x $qp/bin/smb ]; then $qp/bin/smb stop; fi"
                            }
                            engine.executeCommandStreaming(
                                command = cmd,
                                termuxPrefix = prefix,
                                jobScriptFile = repo.jobScriptFile,
                                pidFilePath = repo.pidFile.absolutePath,
                                useTermuxEnv = true,
                                onLine = { _, _ -> },
                            )
                        }
                    }
                    releaseWakeLock()
                    ServiceCompat.stopForeground(this@RootSmbKeepAliveService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
                return START_NOT_STICKY
            }

            ACTION_BOOT_START -> {
                acquireWakeLock()
                startForegroundCompat("Auto-starting RootSMB after reboot…")
                if (activeTask?.isActive != true) {
                    activeTask = scope.launch {
                        runBootSequence()
                    }
                }
                return START_STICKY
            }

            ACTION_RELEASE_WAKELOCK -> {
                setSuppressed(this, true)
                releaseWakeLock()
                val summary = intent?.getStringExtra(EXTRA_STATUS_TEXT)?.takeIf { it.isNotBlank() }
                if (summary != null) {
                    updateNotification(summary)
                }
                return START_STICKY
            }

            ACTION_ACQUIRE_WAKELOCK -> {
                setSuppressed(this, false)
                acquireWakeLock()
                val summary = intent?.getStringExtra(EXTRA_STATUS_TEXT)?.takeIf { it.isNotBlank() }
                if (summary != null) {
                    startForegroundCompat(summary)
                }
                return START_STICKY
            }

            else -> {
                val summary = intent?.getStringExtra(EXTRA_STATUS_TEXT)
                    ?.takeIf { it.isNotBlank() }
                    ?: "File & screen server keep-alive active"
                if (!loadSuppressed(this)) {
                    acquireWakeLock()
                }
                startForegroundCompat(summary)
                return START_STICKY
            }
        }
    }

    private suspend fun runBootSequence() {
        val repo = ScriptRepository(applicationContext)
        val engine = LibsuRootEngine()
        val prefix = repo.termuxPrefix
        val info = engine.requestRootAndProbe(prefix, forceRetry = true)
        if (!info.isGranted) {
            updateNotification("Boot auto-start waiting for root permission")
            return
        }
        val script = repo.loadOrSeedActiveScript()
        if (repo.isStandaloneMode(prefix) && !info.isStandaloneReady) {
            repo.stageBundledAlpineArchive().onSuccess { (archive, arch) ->
                engine.bootstrapStandaloneRuntime(archive, arch, prefix)
            }
        }
        val probedAfter = if (!info.termuxScriptInstalled || info.isTermuxOutdated) {
            val active = repo.saveActiveScript(script)
            engine.deployScriptToTermux(active, prefix)
            engine.requestRootAndProbe(prefix, forceRetry = false)
        } else info

        if (repo.autoStartOnBoot) {
            engine.syncBootAutostart(true, prefix)
        }

        if (probedAfter.termuxScriptInstalled) {
            val qp = "'${prefix.replace("'", "'\"'\"'")}'"
            val cmd = if (repo.isStandaloneMode(prefix)) {
                "if [ -x $qp/bin/smb-chroot ] && [ -x $qp/bin/smb ]; then " +
                    "$qp/bin/smb-chroot /bin/bash $qp/bin/smb boot; " +
                    "elif [ -x $qp/bin/smb ]; then $qp/bin/smb boot; fi"
            } else {
                "if [ -x $qp/bin/smb ]; then $qp/bin/smb boot; fi"
            }
            engine.executeCommandStreaming(
                command = cmd,
                termuxPrefix = prefix,
                jobScriptFile = repo.jobScriptFile,
                pidFilePath = repo.pidFile.absolutePath,
                useTermuxEnv = true,
                onLine = { _, _ -> },
            )
            val cfg = ScriptParser.parseConfig(script)
            val telemetry = engine.probeTelemetry(cfg, prefix)
            val ip = telemetry.ipAddress.ifBlank { "127.0.0.1" }
            val smbPort = telemetry.activeSmbPort?.toString() ?: "down"
            updateNotification("Running on $ip • SMB :$smbPort • Web :${cfg.webPort} • Admin :${cfg.adminPort}")
        } else {
            updateNotification("Root granted — open RootSMB to finish server setup")
        }
    }

    private fun startForegroundCompat(contentText: String) {
        val notif = buildNotification(contentText)
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notif, fgsType)
    }

    private fun updateNotification(contentText: String) {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        nm.notify(NOTIFICATION_ID, buildNotification(contentText))
    }

    private fun buildNotification(contentText: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            1,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stopIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, RootSmbKeepAliveService::class.java).setAction(ACTION_STOP_ALL),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_upload_done)
            .setContentTitle("RootSMB Server")
            .setContentText(contentText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(contentText))
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop All", stopIntent)
            .build()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            val existing = nm.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    "RootSMB Keep-Alive",
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = "Keeps RootSMB servers and boot auto-start active in the background."
                    setShowBadge(false)
                }
                nm.createNotificationChannel(ch)
            }
        }
    }

    @Synchronized
    @Suppress("DEPRECATION")
    private fun acquireWakeLock() {
        runCatching {
            if (wakeLock?.isHeld != true) {
                val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "RootSMB::ServerKeepAlive").apply {
                    setReferenceCounted(false)
                    acquire(12L * 60L * 60L * 1000L)
                }
            }
        }
        runCatching {
            if (wifiLock?.isHeld != true) {
                val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return
                val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                } else {
                    WifiManager.WIFI_MODE_FULL_HIGH_PERF
                }
                wifiLock = wm.createWifiLock(mode, "RootSMB::StreamWifiLock").apply {
                    setReferenceCounted(false)
                    acquire()
                }
            }
        }
    }

    @Synchronized
    private fun releaseWakeLock() {
        runCatching {
            if (wifiLock?.isHeld == true) wifiLock?.release()
            wifiLock = null
        }
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
            wakeLock = null
        }
    }

    override fun onDestroy() {
        if (activeInstance === this) {
            activeInstance = null
        }
        activeTask?.cancel()
        scope.cancel()
        releaseWakeLock()
        super.onDestroy()
    }

    companion object {
        const val ACTION_KEEP_ALIVE_RUNNING = "com.example.service.ACTION_KEEP_ALIVE_RUNNING"
        const val ACTION_BOOT_START = "com.example.service.ACTION_BOOT_START"
        const val ACTION_STOP_ALL = "com.example.service.ACTION_STOP_ALL"
        const val ACTION_RELEASE_WAKELOCK = "com.example.service.ACTION_RELEASE_WAKELOCK"
        const val ACTION_ACQUIRE_WAKELOCK = "com.example.service.ACTION_ACQUIRE_WAKELOCK"
        const val EXTRA_STATUS_TEXT = "extra_status_text"
        const val EXTRA_REASON = "extra_reason"
        private const val CHANNEL_ID = "rootsmb_keepalive"
        private const val NOTIFICATION_ID = 3101

        private const val PREFS_NAME = "rootsmb_keepalive"
        private const val KEY_SUPPRESSED = "wakelock_suppressed"

        @Volatile
        private var activeInstance: RootSmbKeepAliveService? = null

        @Volatile
        var wakeLockSuppressed: Boolean = false
            private set

        private fun loadSuppressed(context: Context): Boolean {
            val saved = runCatching {
                context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .getBoolean(KEY_SUPPRESSED, false)
            }.getOrDefault(false)
            wakeLockSuppressed = saved
            return saved
        }

        private fun setSuppressed(context: Context, suppressed: Boolean) {
            wakeLockSuppressed = suppressed
            runCatching {
                context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putBoolean(KEY_SUPPRESSED, suppressed)
                    .apply()
            }
        }

        fun isServiceWakeLockHeld(): Boolean = activeInstance?.wakeLock?.isHeld == true

        fun startKeepAlive(context: Context, statusText: String) {
            runCatching {
                val intent = Intent(context, RootSmbKeepAliveService::class.java)
                    .setAction(ACTION_KEEP_ALIVE_RUNNING)
                    .putExtra(EXTRA_STATUS_TEXT, statusText)
                androidx.core.content.ContextCompat.startForegroundService(context, intent)
            }
        }

        fun acquireServiceWakeLock(context: Context, statusText: String) {
            setSuppressed(context, false)
            activeInstance?.acquireWakeLock()
            runCatching {
                val intent = Intent(context, RootSmbKeepAliveService::class.java)
                    .setAction(ACTION_ACQUIRE_WAKELOCK)
                    .putExtra(EXTRA_STATUS_TEXT, statusText)
                androidx.core.content.ContextCompat.startForegroundService(context, intent)
            }
        }

        fun releaseServiceWakeLock(context: Context) {
            setSuppressed(context, true)
            // Release synchronously in-process so dumpsys power immediately reflects the unlocked state.
            activeInstance?.releaseWakeLock()
            runCatching {
                if (activeInstance != null) {
                    val intent = Intent(context, RootSmbKeepAliveService::class.java)
                        .setAction(ACTION_RELEASE_WAKELOCK)
                    context.startService(intent)
                }
            }
        }

        fun stopKeepAlive(context: Context) {
            activeInstance?.releaseWakeLock()
            runCatching {
                context.stopService(Intent(context, RootSmbKeepAliveService::class.java))
            }
        }
    }
}
