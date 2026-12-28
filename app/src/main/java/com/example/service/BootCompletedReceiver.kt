package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.example.data.repo.ScriptRepository
import com.example.data.root.LibsuRootEngine
import com.example.data.script.ScriptParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class BootCompletedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }
        val repo = ScriptRepository(context.applicationContext)
        if (!repo.autoStartOnBoot) return

        val svcIntent = Intent(context.applicationContext, RootSmbKeepAliveService::class.java)
            .setAction(RootSmbKeepAliveService.ACTION_BOOT_START)
            .putExtra(RootSmbKeepAliveService.EXTRA_REASON, action)

        val startedFgs = runCatching {
            ContextCompat.startForegroundService(context.applicationContext, svcIntent)
            true
        }.getOrDefault(false)

        if (!startedFgs) {
            // Android 15+ fallback if background FGS launch was restricted: still execute root boot start directly.
            val pending = goAsync()
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                try {
                    val engine = LibsuRootEngine()
                    val prefix = repo.termuxPrefix
                    val info = engine.requestRootAndProbe(prefix, forceRetry = true)
                    if (info.isGranted) {
                        val script = repo.loadOrSeedActiveScript()
                        if (repo.isStandaloneMode(prefix) && !info.isStandaloneReady) {
                            repo.stageBundledAlpineArchive().onSuccess { (archive, arch) ->
                                engine.bootstrapStandaloneRuntime(archive, arch, prefix)
                            }
                        }
                        if (!info.termuxScriptInstalled || info.isTermuxOutdated) {
                            val file = repo.saveActiveScript(script)
                            engine.deployScriptToTermux(file, prefix)
                        }
                        val quotedPrefix = "'${prefix.replace("'", "'\"'\"'")}'"
                        val cmd = if (repo.isStandaloneMode(prefix)) {
                            "if [ -x $quotedPrefix/bin/smb-chroot ] && [ -x $quotedPrefix/bin/smb ]; then " +
                                "$quotedPrefix/bin/smb-chroot /bin/bash $quotedPrefix/bin/smb boot; " +
                                "elif [ -x $quotedPrefix/bin/smb ]; then $quotedPrefix/bin/smb boot; fi"
                        } else {
                            "if [ -x $quotedPrefix/bin/smb ]; then $quotedPrefix/bin/smb boot; fi"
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
                        engine.probeTelemetry(cfg, prefix)
                    }
                } finally {
                    pending.finish()
                }
            }
        }
    }
}
