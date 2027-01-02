package com.example

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.CaptureItem
import com.example.data.model.DeviceTelemetry
import com.example.data.model.EncoderProbeItem
import com.example.data.model.ExtraUserFolder
import com.example.data.model.ExtraUserItem
import com.example.data.model.ExtraUsersSnapshot
import com.example.data.model.FolderListing
import com.example.data.model.LogStream
import com.example.data.model.MaxSize
import com.example.data.model.MirrorDiagnostics
import com.example.data.model.RootInfo
import com.example.data.model.UserSaveRequest
import com.example.data.model.WebAccessMode
import com.example.data.model.RootStatus
import com.example.data.model.RuntimeMode
import com.example.data.model.ScreenConfig
import com.example.data.model.ScreenPreset
import com.example.data.model.ScriptConfig
import com.example.data.model.StreamBitrate
import com.example.data.model.StreamCodec
import com.example.data.model.StreamFps
import com.example.data.model.VideoSource
import com.example.data.repo.ScriptRepository
import com.example.data.root.ExecutionResult
import com.example.data.root.LibsuRootEngine
import com.example.data.root.RootEngine
import com.example.data.script.ScriptParser
import com.example.remote.Fmp4Muxer
import com.example.remote.ScreenAgent
import java.nio.ByteBuffer
import java.nio.ByteOrder
import com.example.ui.ExecutionTarget
import com.example.ui.MainViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], application = RootSmbApp::class)
class RootSmbEngineAndViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun defaultActionsMapExactSubcommandsWithUniqueIds() {
        val actions = ScriptParser.defaultActions()
        assertEquals(actions.size, actions.map { it.id }.toSet().size)

        val byId = actions.associateBy { it.id }
        assertEquals(listOf("start"), byId.getValue("start").scriptArgs)
        assertEquals(listOf("stop"), byId.getValue("stop").scriptArgs)
        assertEquals(listOf("smb", "restart"), byId.getValue("smb_restart").scriptArgs)
        assertEquals(listOf("smb", "stop"), byId.getValue("smb_stop").scriptArgs)
        assertEquals(listOf("web"), byId.getValue("web").scriptArgs)
        assertEquals(listOf("web", "stop"), byId.getValue("web_stop").scriptArgs)
        assertEquals(listOf("admin"), byId.getValue("admin").scriptArgs)
        assertEquals(listOf("admin", "stop"), byId.getValue("admin_stop").scriptArgs)
        assertEquals(listOf("logs", "admin"), byId.getValue("logs_admin").scriptArgs)
        assertEquals(listOf("autostart", "on"), byId.getValue("autostart_on").scriptArgs)
        assertEquals(listOf("wakelock", "status"), byId.getValue("wakelock_status").scriptArgs)
        assertEquals(listOf("wakelock", "on"), byId.getValue("wakelock_on").scriptArgs)
        assertEquals(listOf("wakelock", "off"), byId.getValue("wakelock_off").scriptArgs)
    }

    @Test
    fun bundledScriptIsCompleteV26AndUntruncated() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val bundled = app.assets.open("smb_script.sh").bufferedReader().use { it.readText() }
        val validation = ScriptParser.inspectScript(bundled)
        assertTrue(validation.hasShebang)
        assertTrue(validation.hasMainDispatcher)
        assertFalse(validation.isLikelyTruncated)
        assertTrue(bundled.contains("cmd_smb()"))
        assertTrue(bundled.contains("cmd_wakelock()"))
        assertTrue(bundled.contains("/api/service"))
        assertTrue(bundled.contains("/api/wakelock"))
        assertTrue(bundled.contains("/sys/power/wake_lock"))
        assertTrue(bundled.contains("def run(cmd, inp=None, env=None, timeout=30):"))
        assertTrue(bundled.contains("STREAM_RUN_LOCK"))
        assertTrue(bundled.contains("-avioflags\", \"direct\""))
        assertTrue(bundled.contains("\"-threads\", \"2\""))
        assertTrue(bundled.contains("/api/screen/stop"))
        assertTrue(bundled.contains("stream_screen"))
        assertTrue(bundled.contains("/api/screen/info"))
        assertTrue(bundled.contains("/api/screen/stream"))
        assertTrue(bundled.contains("/api/screen/input"))
        assertTrue(bundled.contains("/api/screen/config"))
        assertTrue(bundled.contains("/api/screen/recordings"))
        assertTrue(bundled.contains("/api/screen/snapshot"))
        assertTrue(bundled.contains("screen_config.json"))
        assertTrue(bundled.contains("com.example.remote.ScreenAgent"))
        assertTrue(bundled.contains("_pop_agent_packets"))
        assertTrue(bundled.contains("_pop_latest_agent_packet"))
        assertTrue(bundled.contains("0x5411"))
        assertTrue(bundled.contains("2000000"))
        assertTrue(bundled.contains("4000000"))
        assertTrue(bundled.contains("8000000"))
        assertTrue(bundled.contains("12000000"))
        assertTrue(bundled.contains("# smb-rev: 6400"))
        assertTrue(bundled.contains("_set_adb_tcp"))
        assertTrue(bundled.contains("/api/screen/adb"))
        assertTrue(bundled.contains("hasMoofKeyframe"))
        assertTrue(bundled.contains("SCR_PRESETS"))
        assertTrue(bundled.contains("scrretryh264"))
        assertTrue(bundled.contains("def agent_bin():"))
        assertTrue(bundled.contains("def _run_screenrecord_ffmpeg("))
        assertTrue(bundled.contains("force_sys=False"))
        assertTrue(bundled.contains("let ms=null,sb=null,queue=[],initDone=false,lastVidFrames=0,rotated=false,initBuf=new Uint8Array(0),mediaBuf=new Uint8Array(0),syncedFirst=false;"))
        assertTrue(bundled.contains("const pushMediaBytes=raw=>"))
        assertTrue(bundled.contains("/api/screen/mp4"))
        assertTrue(bundled.contains("/api/screen/ws"))
        assertTrue(bundled.contains("/api/screen/ctrl"))
        assertTrue(bundled.contains("/api/screen/diag"))
        assertTrue(bundled.contains("_adb_tcp_listening"))
        assertTrue(bundled.contains("MSE_AGENT_ERR:"))
        assertTrue(bundled.contains("connect-src 'self' ws: wss:;"))
        assertTrue(bundled.contains("vid.playbackRate"))
        assertTrue(bundled.contains("stream_screen_mp4"))
        assertTrue(bundled.contains("MediaSource"))
        assertTrue(bundled.contains("262144"))
        assertTrue(bundled.contains("requestVideoFrameCallback"))
        assertTrue(bundled.contains("agent_unsupported_until"))
        assertTrue(bundled.contains("container=fmp4"))
        assertTrue(bundled.contains("scrcpy --tcpip="))
        assertTrue(bundled.contains("findFtypOffset"))
        assertTrue(bundled.contains("addScrBytes"))
        assertTrue(bundled.contains("fmtScrRate"))
        assertTrue(bundled.contains("msePlayT"))
        assertTrue(bundled.contains("\"notif\": \"83\""))
        assertTrue(bundled.contains("\"mute\": \"164\""))
        assertTrue(bundled.contains("document.addEventListener('paste'"))
        assertTrue(bundled.contains("/api/screen/vstream"))
        assertTrue(bundled.contains("_send_stream_frame"))
        assertTrue(bundled.contains("target_cg"))
        assertTrue(bundled.contains("--input"))
        assertTrue(bundled.contains("_format_agent_input_line"))
        assertTrue(bundled.contains("live_drag"))
        assertTrue(bundled.contains("protocol_version = \"HTTP/1.1\""))
        assertTrue(bundled.contains("?fast=1"))
        assertTrue(bundled.contains("paintBinaryFrame"))
        assertTrue(bundled.contains("RSM1"))
        assertTrue(bundled.contains("RSH1"))
        assertTrue(bundled.contains("VideoDecoder"))
        assertTrue(bundled.contains("img-src 'self' blob: data:"))
        assertTrue(bundled.contains("media-src 'self' blob:;"))
        assertTrue(bundled.contains("vid.onerror=failMseNow;"))
        assertTrue(bundled.contains("vid.onerror=null;vid.onloadedmetadata=null;"))
        assertTrue(bundled.contains("def _host_exec_prefix():"))
        assertTrue(bundled.contains("os.chmod(tmp_p, 0o444)"))
        assertFalse(bundled.contains("desynchronized:true"))
        assertTrue(bundled.contains("toggleScreenFull"))
        assertTrue(bundled.contains("scrfull"))
        assertTrue(bundled.contains("scrmode"))
        assertTrue(bundled.contains("wlan2"))
        assertTrue(bundled.contains("softap0"))
        assertTrue(bundled.contains("wakefulness="))
        assertTrue(bundled.contains("display power: state=doze"))
        assertTrue(bundled.contains("screenrecord"))
        assertTrue(bundled.contains("_find_apk_in_data_app"))
        assertTrue(bundled.contains("agent_unsupported"))
        assertTrue(bundled.contains("_pid1_env"))
        assertTrue(bundled.contains("const contentRect="))
        assertTrue(bundled.contains("el.getBoundingClientRect()"))
        assertTrue(bundled.contains("emulated|self|enc_emulated|obb"))
        assertTrue(bundled.contains("/mnt/media_rw/*"))
        assertTrue(bundled.contains("smb v64"))
        assertTrue(bundled.contains("is_alpine()"))
        assertTrue(bundled.contains("smb-chroot"))
        assertTrue(bundled.contains("BOOT_ROOTSMB"))
        assertTrue(bundled.contains("boot.lock"))
        assertTrue(bundled.contains("cmd_doctor()"))
        assertTrue(bundled.contains("doctor|diag)"))
    }

    @Test
    fun adminMirrorRefreshesActiveSessionsAndKeepsRetryingTransientFailures() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val bundled = app.assets.open("smb_script.sh").bufferedReader().use { it.readText() }

        val controlPing = bundled.substringAfter("if kind == \"ping\":")
            .substringBefore("res = screen_input(key, d)")
        assertTrue(controlPing.contains("term_touch(key)"))
        assertTrue(controlPing.indexOf("term_touch(key)") < controlPing.indexOf("\"seconds_left\": term_left(key)"))

        val streamHandlers = listOf(
            bundled.substringAfter("def stream_screen(handler,").substringBefore("def stream_screen_mp4("),
            bundled.substringAfter("def stream_screen_mp4(").substringBefore("def _start_ws_reader("),
            bundled.substringAfter("def ws_screen_video(").substringBefore("def _can_live_drag()"),
        )
        assertTrue(streamHandlers.all { it.contains("_tune_screen_stream_socket(handler") })
        assertTrue(bundled.contains("socket.SO_SNDTIMEO"))

        val syncStream = bundled.substringAfter("function syncStreamSrc(force){")
            .substringBefore("async function loadScreenLogs()")
        assertFalse(syncStream.contains("consecFails<5"))
        assertTrue(bundled.contains("Automatic retries will continue."))
        assertFalse(bundled.contains("if(c.consecFails<5){"))
    }

    @Test
    fun cleanTerminalLineStripsAnsiSequences() {
        val raw = "\u001B[32mPASS\u001B[0m  web page OK"
        assertEquals("PASS  web page OK", LibsuRootEngine.cleanTerminalLine(raw))
    }

    @Test
    fun adminActionRunsAdminArgAndCapturesAllOutputLines() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val fakeEngine = FakeRootEngine()
        val vm = MainViewModel.createForTest(app, fakeEngine)
        advanceUntilIdle()

        vm.requestRootAndRefresh()
        advanceUntilIdle()

        val stateAfterRoot = vm.uiState.value
        assertTrue(stateAfterRoot.rootInfo.isGranted)
        assertEquals(ExecutionTarget.TERMUX_BIN, stateAfterRoot.executionTarget)
        assertFalse(stateAfterRoot.validation.isLikelyTruncated)

        val adminAction = stateAfterRoot.actions.first { it.id == "admin" }
        vm.runServerAction(adminAction)
        advanceUntilIdle()

        val lastExec = fakeEngine.executedCalls.last()
        assertTrue("Expected admin arg in command: ${lastExec.command}", lastExec.command.contains("'admin'"))
        assertFalse("Did not expect web arg in admin command", lastExec.command.contains("'web'"))
        assertTrue(lastExec.useTermuxEnv)

        val logs = vm.uiState.value.consoleLogs.map { it.text }
        assertTrue(logs.any { it.contains("Admin panel restarted on :8081") })
        assertTrue(logs.any { it.contains("stderr check line") })
    }

    @Test
    fun rawRootModeDisablesTermuxLdLibraryPath() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val fakeEngine = FakeRootEngine()
        val vm = MainViewModel.createForTest(app, fakeEngine)
        advanceUntilIdle()

        vm.requestRootAndRefresh()
        advanceUntilIdle()

        vm.toggleRawRootMode()
        vm.executeCustomConsoleInput("id")
        advanceUntilIdle()

        val lastExec = fakeEngine.executedCalls.last()
        assertEquals("id", lastExec.command)
        assertFalse("Raw root commands should not force Termux LD_LIBRARY_PATH", lastExec.useTermuxEnv)
        assertTrue(vm.uiState.value.consoleLogs.any { it.text.contains("uid=0(root)") })
    }

    @Test
    fun toggleWakeLockCallsRootEngineAndUpdatesState() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val fakeEngine = FakeRootEngine()
        val vm = MainViewModel.createForTest(app, fakeEngine)
        advanceUntilIdle()

        vm.requestRootAndRefresh()
        advanceUntilIdle()

        vm.toggleWakeLock(true)
        advanceUntilIdle()
        assertEquals(listOf(true), fakeEngine.wakeLockCalls)
        assertTrue(vm.uiState.value.telemetry.wakeLockHeld || vm.uiState.value.appWakeLockHeld)

        vm.toggleWakeLock(false)
        advanceUntilIdle()
        assertEquals(listOf(true, false), fakeEngine.wakeLockCalls)
        assertFalse(vm.uiState.value.appWakeLockHeld)
    }

    @Test
    fun scriptRepositoryUpgradesOlderScriptToV26WhilePreservingUserConfig() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val repo = ScriptRepository(app)
        val legacyV25 = """
            #!/data/data/com.termux/files/usr/bin/bash
            # A30s file server manager (v25)
            SMB_USER="CustomUser"
            SMB_PASS="Custom_99"
            WEB_PORT=9090
            cmd_smb() { echo "old"; }
            case "$1" in
              start) echo "start" ;;
            esac
        """.trimIndent()
        repo.saveActiveScript(legacyV25)
        app.getSharedPreferences("rootsmb_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putInt("bundled_script_version", 25).commit()

        val upgraded = repo.loadOrSeedActiveScript()
        assertTrue(upgraded.contains("A30s file server manager (v64)"))
        assertTrue(upgraded.contains("cmd_wakelock()"))
        assertTrue(upgraded.contains("stream_screen"))
        assertTrue(upgraded.contains("STREAM_RUN_LOCK"))
        assertTrue(upgraded.contains("com.example.remote.ScreenAgent"))
        assertTrue(upgraded.contains("def run(cmd, inp=None, env=None, timeout=30):"))
        val parsed = ScriptParser.parseConfig(upgraded)
        assertEquals("CustomUser", parsed.smbUser)
        assertEquals("Custom_99", parsed.smbPass)
        assertEquals("9090", parsed.webPort)
        assertTrue(upgraded.contains("agent_unsupported"))
        assertTrue(upgraded.contains("el.getBoundingClientRect()"))
    }

    @Test
    fun scriptRepositoryUpgradesV2604ToV2605WhilePreservingUserConfig() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val repo = ScriptRepository(app)
        val v2604Stub = """
            #!/data/data/com.termux/files/usr/bin/bash
            # A30s file server manager (v26)
            SMB_USER="MyUser"
            SMB_PASS="MyPass_1"
            ADMIN_PORT=8091
            # STREAM_RUN_LOCK ScreenAgent
            cmd_smb() { echo "v2604"; }
            case "$1" in
              start) echo "start" ;;
            esac
        """.trimIndent()
        repo.saveActiveScript(v2604Stub)
        app.getSharedPreferences("rootsmb_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putInt("bundled_script_version", 2604).commit()

        val upgraded = repo.loadOrSeedActiveScript()
        assertTrue(upgraded.contains("# smb-rev: 6400"))
        assertTrue(upgraded.contains("/api/screen/ws"))
        assertTrue(upgraded.contains("agent_unsupported"))
        assertTrue(upgraded.contains("_find_apk_in_data_app"))
        assertTrue(upgraded.contains("el.getBoundingClientRect()"))
        val parsed = ScriptParser.parseConfig(upgraded)
        assertEquals("MyUser", parsed.smbUser)
        assertEquals("MyPass_1", parsed.smbPass)
        assertEquals("8091", parsed.adminPort)
    }

    @Test
    fun scriptRepositoryUpgradesV2605ToV2607WhilePreservingUserConfig() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val repo = ScriptRepository(app)
        val v2605Stub = """
            #!/data/data/com.termux/files/usr/bin/bash
            # A30s file server manager (v26)
            SMB_USER="UpgradeUser"
            SMB_PASS="UpPass_26"
            FALLBACK_PORT=9445
            # STREAM_RUN_LOCK ScreenAgent agent_unsupported im.getBoundingClientRect()
            cmd_smb() { echo "v2605"; }
            case "$1" in
              start) echo "start" ;;
            esac
        """.trimIndent()
        repo.saveActiveScript(v2605Stub)
        app.getSharedPreferences("rootsmb_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putInt("bundled_script_version", 2605).commit()

        val upgraded = repo.loadOrSeedActiveScript()
        assertTrue(upgraded.contains("# smb-rev: 6400"))
        assertTrue(upgraded.contains("/api/screen/vstream"))
        assertTrue(upgraded.contains("_send_stream_frame"))
        assertTrue(upgraded.contains("--input"))
        val parsed = ScriptParser.parseConfig(upgraded)
        assertEquals("UpgradeUser", parsed.smbUser)
        assertEquals("UpPass_26", parsed.smbPass)
        assertEquals("9445", parsed.fallbackPort)
    }

    @Test
    fun scriptRepositoryUpgradesV2607ToV2609WhilePreservingUserConfig() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val repo = ScriptRepository(app)
        val v2607Stub = """
            #!/data/data/com.termux/files/usr/bin/bash
            # A30s file server manager (v26)
            # smb-rev: 2607
            SMB_USER="GoldUser"
            SMB_PASS="Gold_2026"
            ADMIN_PORT=8099
            # /api/screen/vstream STREAM_RUN_LOCK ScreenAgent --input
            cmd_smb() { echo "v2607"; }
            case "$1" in
              start) echo "start" ;;
            esac
        """.trimIndent()
        repo.saveActiveScript(v2607Stub)
        app.getSharedPreferences("rootsmb_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putInt("bundled_script_version", 2607).commit()

        val upgraded = repo.loadOrSeedActiveScript()
        assertTrue(upgraded.contains("# smb-rev: 6400"))
        assertTrue(upgraded.contains("RSM1"))
        assertTrue(upgraded.contains("RSH1"))
        assertTrue(upgraded.contains("toggleScreenFull"))
        val parsed = ScriptParser.parseConfig(upgraded)
        assertEquals("GoldUser", parsed.smbUser)
        assertEquals("Gold_2026", parsed.smbPass)
        assertEquals("8099", parsed.adminPort)
    }

    @Test
    fun scriptRepositoryUpgradesV2608ToV2609WhilePreservingUserConfig() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val repo = ScriptRepository(app)
        val v2608Stub = """
            #!/data/data/com.termux/files/usr/bin/bash
            # A30s file server manager (v26)
            # smb-rev: 2608
            SMB_USER="WirelessUser"
            SMB_PASS="Scrcpy_2609"
            ADMIN_PORT=8095
            # /api/screen/vstream STREAM_RUN_LOCK ScreenAgent RSM1
            cmd_smb() { echo "v2608"; }
            case "$1" in
              start) echo "start" ;;
            esac
        """.trimIndent()
        repo.saveActiveScript(v2608Stub)
        app.getSharedPreferences("rootsmb_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putInt("bundled_script_version", 2608).commit()

        val upgraded = repo.loadOrSeedActiveScript()
        assertTrue(upgraded.contains("# smb-rev: 6400"))
        assertTrue(upgraded.contains("RSH1"))
        assertTrue(upgraded.contains("screen_config.json"))
        assertTrue(upgraded.contains("/api/screen/recordings"))
        val parsed = ScriptParser.parseConfig(upgraded)
        assertEquals("WirelessUser", parsed.smbUser)
        assertEquals("Scrcpy_2609", parsed.smbPass)
        assertEquals("8095", parsed.adminPort)
    }

    @Test
    fun scriptRepositoryUpgradesV2609ToV2610WhilePreservingUserConfig() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val repo = ScriptRepository(app)
        val v2609Stub = """
            #!/data/data/com.termux/files/usr/bin/bash
            # A30s file server manager (v26)
            # smb-rev: 2609
            SMB_USER="MseUser"
            SMB_PASS="Fmp4_2610"
            ADMIN_PORT=8097
            # /api/screen/vstream STREAM_RUN_LOCK ScreenAgent RSM1 RSH1 screen_config.json
            cmd_smb() { echo "v2609"; }
            case "$1" in
              start) echo "start" ;;
            esac
        """.trimIndent()
        repo.saveActiveScript(v2609Stub)
        app.getSharedPreferences("rootsmb_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putInt("bundled_script_version", 2609).commit()

        val upgraded = repo.loadOrSeedActiveScript()
        assertTrue(upgraded.contains("# smb-rev: 6400"))
        assertTrue(upgraded.contains("/api/screen/mp4"))
        assertTrue(upgraded.contains("stream_screen_mp4"))
        assertTrue(upgraded.contains("MediaSource"))
        val parsed = ScriptParser.parseConfig(upgraded)
        assertEquals("MseUser", parsed.smbUser)
        assertEquals("Fmp4_2610", parsed.smbPass)
        assertEquals("8097", parsed.adminPort)
    }

    @Test
    fun scriptRepositoryUpgradesV2610ToV2611WhilePreservingUserConfig() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val repo = ScriptRepository(app)
        val v2610Stub = """
            #!/data/data/com.termux/files/usr/bin/bash
            # A30s file server manager (v26)
            # smb-rev: 2610
            SMB_USER="TurboUser"
            SMB_PASS="Fmp4_2611"
            ADMIN_PORT=8098
            # /api/screen/mp4 STREAM_RUN_LOCK ScreenAgent RSM1 RSH1 screen_config.json
            cmd_smb() { echo "v2610"; }
            case "$1" in
              start) echo "start" ;;
            esac
        """.trimIndent()
        repo.saveActiveScript(v2610Stub)
        app.getSharedPreferences("rootsmb_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putInt("bundled_script_version", 2610).commit()

        val upgraded = repo.loadOrSeedActiveScript()
        assertTrue(upgraded.contains("# smb-rev: 6400"))
        assertTrue(upgraded.contains("findFtypOffset"))
        assertTrue(upgraded.contains("addScrBytes"))
        assertFalse(upgraded.contains("c.mode='mjpeg';c.codec='mjpeg';"))
        val parsed = ScriptParser.parseConfig(upgraded)
        assertEquals("TurboUser", parsed.smbUser)
        assertEquals("Fmp4_2611", parsed.smbPass)
        assertEquals("8098", parsed.adminPort)
    }

    @Test
    fun scriptRepositoryUpgradesV2611ToV2612WhilePreservingUserConfig() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val repo = ScriptRepository(app)
        val v2611Stub = """
            #!/data/data/com.termux/files/usr/bin/bash
            # A30s file server manager (v26)
            # smb-rev: 2611
            SMB_USER="Rev2612User"
            SMB_PASS="Smooth_2612"
            ADMIN_PORT=8099
            # /api/screen/mp4 findFtypOffset RSH1 screen_config.json
            cmd_smb() { echo "v2611"; }
            case "$1" in
              start) echo "start" ;;
            esac
        """.trimIndent()
        repo.saveActiveScript(v2611Stub)
        app.getSharedPreferences("rootsmb_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putInt("bundled_script_version", 2611).commit()

        val upgraded = repo.loadOrSeedActiveScript()
        assertTrue(upgraded.contains("# smb-rev: 6400"))
        assertTrue(upgraded.contains("def save_screen_cfg(raw, apply_sys=True, force_sys=False):"))
        assertTrue(upgraded.contains("if(!rotated&&S.tab==='screen'"))
        val parsed = ScriptParser.parseConfig(upgraded)
        assertEquals("Rev2612User", parsed.smbUser)
        assertEquals("Smooth_2612", parsed.smbPass)
        assertEquals("8099", parsed.adminPort)
    }

    @Test
    fun scriptRepositoryUpgradesV2612ToV2613WhilePreservingUserConfig() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val repo = ScriptRepository(app)
        val v2612Stub = """
            #!/data/data/com.termux/files/usr/bin/bash
            # A30s file server manager (v26)
            # smb-rev: 2612
            SMB_USER="WsUser"
            SMB_PASS="Scrcpy_2613"
            ADMIN_PORT=8100
            # /api/screen/mp4 findFtypOffset RSH1 screen_config.json
            cmd_smb() { echo "v2612"; }
            case "$1" in
              start) echo "start" ;;
            esac
        """.trimIndent()
        repo.saveActiveScript(v2612Stub)
        app.getSharedPreferences("rootsmb_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putInt("bundled_script_version", 2612).commit()

        val upgraded = repo.loadOrSeedActiveScript()
        assertTrue(upgraded.contains("# smb-rev: 6400"))
        assertTrue(upgraded.contains("def ws_screen_video("))
        assertTrue(upgraded.contains("def ws_screen_ctrl("))
        assertTrue(upgraded.contains("12000000"))
        val parsed = ScriptParser.parseConfig(upgraded)
        assertEquals("WsUser", parsed.smbUser)
        assertEquals("Scrcpy_2613", parsed.smbPass)
        assertEquals("8100", parsed.adminPort)
    }

    @Test
    fun scriptRepositoryUpgradesV2613ToV2614WhilePreservingUserConfig() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val repo = ScriptRepository(app)
        val v2613Stub = """
            #!/data/data/com.termux/files/usr/bin/bash
            # A30s file server manager (v26)
            # smb-rev: 2613
            SMB_USER="HighFpsUser"
            SMB_PASS="Scrcpy_2614"
            ADMIN_PORT=8101
            # /api/screen/mp4 /api/screen/ws /api/screen/ctrl findFtypOffset RSH1 screen_config.json
            cmd_smb() { echo "v2613"; }
            case "$1" in
              start) echo "start" ;;
            esac
        """.trimIndent()
        repo.saveActiveScript(v2613Stub)
        app.getSharedPreferences("rootsmb_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putInt("bundled_script_version", 2613).commit()

        val upgraded = repo.loadOrSeedActiveScript()
        assertTrue(upgraded.contains("# smb-rev: 6400"))
        assertTrue(upgraded.contains("SCR_PRESETS"))
        assertTrue(upgraded.contains("def agent_bin():"))
        assertTrue(upgraded.contains("def _run_screenrecord_ffmpeg("))
        val parsed = ScriptParser.parseConfig(upgraded)
        assertEquals("HighFpsUser", parsed.smbUser)
        assertEquals("Scrcpy_2614", parsed.smbPass)
        assertEquals("8101", parsed.adminPort)
    }

    @Test
    fun screenAgentHelpersParseInputCommandsScaleAndDetectChanges() {
        assertEquals(480 to 1040, ScreenAgent.computeScaledSize(720, 1560, 480))
        assertEquals(1040 to 480, ScreenAgent.computeScaledSize(1560, 720, 480))
        assertEquals(360 to 720, ScreenAgent.computeScaledSize(360, 720, 480))

        val hdr = ScreenAgent.encodeFrameHeader(0x123456, 1080, 2400)
        assertEquals(12, hdr.size)
        assertEquals('R'.code.toByte(), hdr[0])
        assertEquals('S'.code.toByte(), hdr[1])
        assertEquals('M'.code.toByte(), hdr[2])
        assertEquals('1'.code.toByte(), hdr[3])
        assertEquals(0x00.toByte(), hdr[4])
        assertEquals(0x12.toByte(), hdr[5])
        assertEquals(0x34.toByte(), hdr[6])
        assertEquals(0x56.toByte(), hdr[7])
        val decW = ((hdr[8].toInt() and 0xFF) shl 8) or (hdr[9].toInt() and 0xFF)
        val decH = ((hdr[10].toInt() and 0xFF) shl 8) or (hdr[11].toInt() and 0xFF)
        assertEquals(1080, decW)
        assertEquals(2400, decH)

        assertEquals(ScreenAgent.InputCmd.Ping, ScreenAgent.parseInputCommand("P"))
        assertEquals(ScreenAgent.InputCmd.Down(120f, 340f), ScreenAgent.parseInputCommand("D 120 340"))
        assertEquals(ScreenAgent.InputCmd.Move(150f, 360f), ScreenAgent.parseInputCommand("M 150 360"))
        assertEquals(ScreenAgent.InputCmd.Up(155f, 365f), ScreenAgent.parseInputCommand("U 155 365"))
        assertEquals(ScreenAgent.InputCmd.Tap(50f, 60f), ScreenAgent.parseInputCommand("C 50 60"))
        assertEquals(ScreenAgent.InputCmd.Swipe(10f, 20f, 300f, 400f, 220), ScreenAgent.parseInputCommand("S 10 20 300 400 220"))
        assertEquals(ScreenAgent.InputCmd.Key(4), ScreenAgent.parseInputCommand("K 4"))
        val helloB64 = android.util.Base64.encodeToString("Hi A@B".toByteArray(), android.util.Base64.NO_WRAP)
        assertEquals(ScreenAgent.InputCmd.Text("Hi A@B"), ScreenAgent.parseInputCommand("T $helloB64"))
        assertEquals(null, ScreenAgent.parseInputCommand("UNKNOWN 1 2"))

        val bmp = android.graphics.Bitmap.createBitmap(128, 128, android.graphics.Bitmap.Config.ARGB_8888)
        val rowBuf = IntArray(128)
        val h1 = ScreenAgent.sampleBitmapHash(bmp, 128, 128, rowBuf)
        bmp.setPixel(16, (128 * 1) / 9, android.graphics.Color.RED)
        val h2 = ScreenAgent.sampleBitmapHash(bmp, 128, 128, rowBuf)
        assertTrue(h1 != h2)
        bmp.recycle()

        val h264Hdr = ScreenAgent.encodeH264Header(4096, 720, 1560, 0x03)
        assertEquals(16, h264Hdr.size)
        assertEquals('R'.code.toByte(), h264Hdr[0])
        assertEquals('S'.code.toByte(), h264Hdr[1])
        assertEquals('H'.code.toByte(), h264Hdr[2])
        assertEquals('1'.code.toByte(), h264Hdr[3])
        assertEquals(0x03.toByte(), h264Hdr[12])

        val parsedFlags = ScreenAgent.parseArgs(
            arrayOf(
                "--size", "1080p",
                "--fps", "60",
                "--bitrate", "8m",
                "--codec", "h264",
                "--container", "fmp4",
                "--source", "virtual",
                "--bridge", "dm",
                "--screen-off",
            ),
        )
        assertEquals(1080, parsedFlags.maxShortSide)
        assertEquals(60, parsedFlags.maxFps)
        assertEquals(8_000_000, parsedFlags.bitrateBps)
        assertEquals(ScreenAgent.MirrorCodec.H264, parsedFlags.codec)
        assertEquals(ScreenAgent.StreamContainer.FMP4, parsedFlags.container)
        assertEquals(ScreenAgent.MirrorSource.VIRTUAL, parsedFlags.source)
        assertEquals(ScreenAgent.MirrorBridgePref.DISPLAY_MANAGER, parsedFlags.bridge)
        assertTrue(parsedFlags.screenOff)

        val parsedBridgeSc = ScreenAgent.parseArgs(arrayOf("--bridge", "sc"))
        assertEquals(ScreenAgent.MirrorBridgePref.SURFACE_CONTROL, parsedBridgeSc.bridge)
        val parsedBridgeAuto = ScreenAgent.parseArgs(arrayOf("--bridge", "auto"))
        assertEquals(ScreenAgent.MirrorBridgePref.AUTO, parsedBridgeAuto.bridge)

        val parsedLegacy = ScreenAgent.parseArgs(arrayOf("480", "65", "30"))
        assertEquals(480, parsedLegacy.maxShortSide)
        assertEquals(65, parsedLegacy.jpegQuality)
        assertEquals(30, parsedLegacy.maxFps)
        assertEquals(ScreenAgent.MirrorCodec.JPEG, parsedLegacy.codec)

        assertTrue(ScreenAgent.parseArgs(arrayOf("--input")).modeInput)
        assertTrue(ScreenAgent.parseArgs(arrayOf("--info")).modeInfo)
    }

    @Test
    fun fmp4MuxerBuildsValidIsoBmffInitAndFragmentBoxes() {
        val sps = byteArrayOf(0x67, 0x42, 0xE0.toByte(), 0x1F, 0xDA.toByte(), 0x02, 0x80.toByte(), 0xF6.toByte())
        val pps = byteArrayOf(0x68, 0xCE.toByte(), 0x3C, 0x80.toByte())
        val aud = byteArrayOf(0x09, 0xF0.toByte())
        val idr = byteArrayOf(0x65, 0x88.toByte(), 0x84.toByte(), 0x21, 0xA0.toByte())
        val pFrame = byteArrayOf(0x41, 0x9A.toByte(), 0x24, 0x6C)

        val annexBConfig = byteArrayOf(0, 0, 0, 1) + sps + byteArrayOf(0, 0, 1) + pps
        val split = Fmp4Muxer.splitAnnexBNals(annexBConfig)
        assertEquals(2, split.size)
        assertTrue(split[0].contentEquals(sps))
        assertTrue(split[1].contentEquals(pps))

        val muxer = Fmp4Muxer(width = 720, height = 1560, targetFps = 60)
        assertFalse(muxer.isInitialized)

        val initSeg = muxer.feedCodecConfig(annexBConfig)!!
        assertTrue(muxer.isInitialized)
        assertEquals("avc1.42E01F", muxer.codecString())

        val topInit = parseMp4Boxes(initSeg, 0, initSeg.size)
        assertEquals(listOf("ftyp", "moov"), topInit.map { it.type })
        val moovBox = topInit[1]
        val moovChildren = parseMp4Boxes(initSeg, moovBox.offset + 8, moovBox.size - 8)
        assertEquals(listOf("mvhd", "trak", "mvex"), moovChildren.map { it.type })
        val mvhd = moovChildren[0]
        assertEquals(108, mvhd.size) // 8 header + 100 body
        assertTrue(containsAscii(initSeg, moovBox.offset, moovBox.size, "avcC"))

        // Non-keyframe before first IDR must be skipped
        val skipped = muxer.feedFrame(byteArrayOf(0, 0, 0, 1) + pFrame, 16_666L, isKeyFrame = false)
        assertEquals(null, skipped)

        // First IDR fragment (with AUD + redundant SPS/PPS that must be stripped from mdat)
        val firstAu = byteArrayOf(0, 0, 0, 1) + aud +
            byteArrayOf(0, 0, 0, 1) + sps +
            byteArrayOf(0, 0, 1) + pps +
            byteArrayOf(0, 0, 0, 1) + idr
        val frag1 = muxer.feedFrame(firstAu, 100_000L, isKeyFrame = false)!! // NAL type 5 must still mark keyframe
        assertTrue(muxer.lastSampleWasKeyFrame)
        assertEquals(1, muxer.totalFragmentsEmitted)
        val f1Top = parseMp4Boxes(frag1, 0, frag1.size)
        assertEquals(listOf("moof", "mdat"), f1Top.map { it.type })
        val moof1 = f1Top[0]
        val mdat1 = f1Top[1]
        assertEquals(4 + idr.size, mdat1.size - 8) // AUD/SPS/PPS stripped, 4-byte AVCC len + IDR

        val moof1Kids = parseMp4Boxes(frag1, moof1.offset + 8, moof1.size - 8)
        assertEquals(listOf("mfhd", "traf"), moof1Kids.map { it.type })
        val traf1Kids = parseMp4Boxes(frag1, moof1Kids[1].offset + 8, moof1Kids[1].size - 8)
        assertEquals(listOf("tfhd", "tfdt", "trun"), traf1Kids.map { it.type })

        val bb1 = ByteBuffer.wrap(frag1).order(ByteOrder.BIG_ENDIAN)
        assertEquals(0L, bb1.getLong(traf1Kids[1].offset + 12)) // tfdt baseMediaDecodeTime = 0
        val dataOffset1 = bb1.getInt(traf1Kids[2].offset + 16)
        assertEquals(moof1.size + 8, dataOffset1) // exact offset from moof start to mdat payload
        val dur1 = bb1.getInt(traf1Kids[2].offset + 20)
        assertEquals(1500, dur1) // 90000 / 60

        // Second frame (delta = 20_000 us -> 1800 ticks at 90kHz)
        val frag2 = muxer.feedFrame(byteArrayOf(0, 0, 0, 1) + pFrame, 120_000L, isKeyFrame = false)!!
        assertFalse(muxer.lastSampleWasKeyFrame)
        assertEquals(2, muxer.totalFragmentsEmitted)
        val f2Top = parseMp4Boxes(frag2, 0, frag2.size)
        val moof2Kids = parseMp4Boxes(frag2, f2Top[0].offset + 8, f2Top[0].size - 8)
        val traf2Kids = parseMp4Boxes(frag2, moof2Kids[1].offset + 8, moof2Kids[1].size - 8)
        val bb2 = ByteBuffer.wrap(frag2).order(ByteOrder.BIG_ENDIAN)
        assertEquals(1500L, bb2.getLong(traf2Kids[1].offset + 12)) // monotonic tfdt
        assertEquals(1800, bb2.getInt(traf2Kids[2].offset + 20)) // 20ms * 90kHz
        assertEquals(f2Top[0].size + 8, bb2.getInt(traf2Kids[2].offset + 16))
    }

    @Test
    fun fmp4MuxerIncludesHighProfileAvcCExtensionBytes() {
        val highSps = byteArrayOf(0x67, 0x64, 0x00, 0x1F, 0xAC.toByte(), 0xD9.toByte(), 0x40, 0x50)
        val pps = byteArrayOf(0x68, 0xEE.toByte(), 0x3C, 0xB0.toByte())
        val annexB = byteArrayOf(0, 0, 0, 1) + highSps + byteArrayOf(0, 0, 1) + pps

        val muxer = Fmp4Muxer(width = 720, height = 1560, targetFps = 60)
        val init = muxer.feedCodecConfig(annexB)!!
        assertEquals("avc1.64001F", muxer.codecString())

        val avcC = "avcC".toByteArray(Charsets.US_ASCII)
        var avcCIdx = -1
        for (i in 0..(init.size - 4)) {
            if (init[i] == avcC[0] && init[i + 1] == avcC[1] && init[i + 2] == avcC[2] && init[i + 3] == avcC[3]) {
                avcCIdx = i
                break
            }
        }
        assertTrue("Expected avcC box in init segment", avcCIdx >= 4)
        val boxSize = ByteBuffer.wrap(init).order(ByteOrder.BIG_ENDIAN).getInt(avcCIdx - 4)
        val bodyEnd = (avcCIdx - 4) + boxSize
        assertEquals(0xFD.toByte(), init[bodyEnd - 4])
        assertEquals(0xF8.toByte(), init[bodyEnd - 3])
        assertEquals(0xF8.toByte(), init[bodyEnd - 2])
        assertEquals(0x00.toByte(), init[bodyEnd - 1])
    }

    private data class Mp4Box(val type: String, val offset: Int, val size: Int)

    private fun parseMp4Boxes(data: ByteArray, start: Int, length: Int): List<Mp4Box> {
        val out = mutableListOf<Mp4Box>()
        var pos = start
        val end = start + length
        val bb = ByteBuffer.wrap(data).order(ByteOrder.BIG_ENDIAN)
        while (pos + 8 <= end) {
            val size = bb.getInt(pos)
            assertTrue("Invalid MP4 box size $size at offset $pos", size >= 8 && pos + size <= end)
            val type = String(data, pos + 4, 4, Charsets.US_ASCII)
            out.add(Mp4Box(type, pos, size))
            pos += size
        }
        assertEquals("MP4 boxes must fill parent container cleanly", end, pos)
        return out
    }

    private fun containsAscii(data: ByteArray, start: Int, length: Int, needle: String): Boolean {
        val n = needle.toByteArray(Charsets.US_ASCII)
        outer@ for (i in start..(start + length - n.size)) {
            for (j in n.indices) {
                if (data[i + j] != n[j]) continue@outer
            }
            return true
        }
        return false
    }

    @Test
    fun mainViewModelSyncsScreenConfigGatesCameraOnApi30AndCaptures() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val fakeEngine = FakeRootEngine()
        val vm = MainViewModel.createForTest(app, fakeEngine)
        advanceUntilIdle()

        vm.requestRootAndRefresh()
        advanceUntilIdle()

        // Default Robolectric config is SDK 30 (Android 11) -> Camera source must remain gated
        vm.updateScreenConfig { it.copy(source = VideoSource.CAMERA) }
        advanceUntilIdle()
        assertEquals(VideoSource.SCREEN, vm.uiState.value.screenConfig.source)

        val updated = ScreenConfig(
            source = VideoSource.VIRTUAL,
            maxSize = MaxSize.P1080,
            fps = StreamFps.FPS60,
            bitrate = StreamBitrate.MBPS8,
            codec = StreamCodec.H264,
            screenOff = true,
            showTouches = true,
            stayAwake = true,
        )
        vm.updateScreenConfig { updated }
        advanceUntilIdle()
        assertEquals(updated, vm.uiState.value.screenConfig)
        assertEquals(updated, fakeEngine.syncedScreenConfigs.last())

        vm.captureSnapshot()
        advanceUntilIdle()
        val shot = vm.uiState.value.captures.firstOrNull { it.name == "shot_001.png" }
        assertTrue(shot != null)

        vm.deleteCapture(shot!!)
        advanceUntilIdle()
        assertFalse(vm.uiState.value.captures.any { it.name == "shot_001.png" })

        assertEquals(StreamBitrate.MBPS12, StreamBitrate.fromBps(12_000_000))
        assertEquals(StreamBitrate.MBPS8, StreamBitrate.fromBps(8_000_000))
        val parsed12M = ScreenAgent.parseArgs(arrayOf("--bitrate", "12m"))
        assertEquals(12_000_000, parsed12M.bitrateBps)

        vm.applyScreenPreset(ScreenPreset.SAVER)
        advanceUntilIdle()
        val saverCfg = vm.uiState.value.screenConfig
        assertTrue(ScreenPreset.SAVER.matches(saverCfg))
        assertEquals(StreamFps.FPS30, saverCfg.fps)
        assertEquals(StreamBitrate.MBPS2, saverCfg.bitrate)
        assertTrue(saverCfg.screenOff)
    }

    @Test
    fun scriptRepositoryUpgradesV2614ToV2615WhilePreservingUserConfig() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val repo = ScriptRepository(app)
        val v2614Stub = """
            #!/data/data/com.termux/files/usr/bin/bash
            # A30s file server manager (v26)
            # smb-rev: 2614
            SMB_USER="Rev2615User"
            SMB_PASS="Scrcpy_2615"
            ADMIN_PORT=8102
            # /api/screen/mp4 /api/screen/ws /api/screen/ctrl findFtypOffset RSH1 screen_config.json
            cmd_smb() { echo "v2614"; }
            case "$1" in
              start) echo "start" ;;
            esac
        """.trimIndent()
        repo.saveActiveScript(v2614Stub)
        app.getSharedPreferences("rootsmb_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putInt("bundled_script_version", 2614).commit()

        val upgraded = repo.loadOrSeedActiveScript()
        assertEquals(6400, RootInfo.BUNDLED_SCRIPT_REV)
        assertTrue(upgraded.contains("# smb-rev: 6400"))
        assertTrue(upgraded.contains("_adb_tcp_listening"))
        assertTrue(upgraded.contains("_set_adb_tcp"))
        assertTrue(upgraded.contains("MSE_AGENT_ERR:"))
        val parsed = ScriptParser.parseConfig(upgraded)
        assertEquals("Rev2615User", parsed.smbUser)
        assertEquals("Scrcpy_2615", parsed.smbPass)
        assertEquals("8102", parsed.adminPort)
    }

    @Test
    fun scriptRepositoryUpgradesV2615ToV2616WhilePreservingUserConfig() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val repo = ScriptRepository(app)
        val v2615Stub = """
            #!/data/data/com.termux/files/usr/bin/bash
            # A30s file server manager (v26)
            # smb-rev: 2615
            SMB_USER="Smooth2616"
            SMB_PASS="Vbr_2616"
            WEB_PORT=8880
            ADMIN_PORT=8881
            # /api/screen/mp4 /api/screen/ws /api/screen/ctrl findFtypOffset RSH1 screen_config.json _adb_tcp_listening
            cmd_smb() { echo "v2615"; }
            case "$1" in
              start) echo "start" ;;
            esac
        """.trimIndent()
        repo.saveActiveScript(v2615Stub)
        app.getSharedPreferences("rootsmb_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putInt("bundled_script_version", 2615).commit()

        val upgraded = repo.loadOrSeedActiveScript()
        assertTrue(upgraded.contains("# smb-rev: 6400"))
        assertTrue(upgraded.contains("_set_adb_tcp"))
        assertTrue(upgraded.contains("hasMoofKeyframe"))
        val parsed = ScriptParser.parseConfig(upgraded)
        assertEquals("Smooth2616", parsed.smbUser)
        assertEquals("Vbr_2616", parsed.smbPass)
        assertEquals("8880", parsed.webPort)
        assertEquals("8881", parsed.adminPort)
    }

    @Test
    fun actionsForConfigReflectCustomWebAndAdminPorts() {
        val customActions = ScriptParser.actionsForConfig(
            ScriptConfig(webPort = "9080", adminPort = "9081")
        ).associateBy { it.id }
        assertTrue(customActions.getValue("web").subtitle.contains(":9080"))
        assertTrue(customActions.getValue("web_stop").subtitle.contains(":9080"))
        assertTrue(customActions.getValue("admin").subtitle.contains(":9081"))
        assertTrue(customActions.getValue("admin_stop").subtitle.contains(":9081"))
    }

    @Test
    fun fmp4MuxerPreserves150MsStaticRepeatTimingWithoutClampingAt66Ms() {
        val sps = byteArrayOf(0x67, 0x42, 0xE0.toByte(), 0x1F, 0xDA.toByte(), 0x02, 0x80.toByte(), 0xF6.toByte())
        val pps = byteArrayOf(0x68, 0xCE.toByte(), 0x3C, 0x80.toByte())
        val idr = byteArrayOf(0x65, 0x88.toByte(), 0x84.toByte(), 0x21, 0xA0.toByte())
        val pFrame = byteArrayOf(0x41, 0x9A.toByte(), 0x24, 0x6C)
        val muxer = Fmp4Muxer(width = 720, height = 1560, targetFps = 60)
        muxer.feedCodecConfig(byteArrayOf(0, 0, 0, 1) + sps + byteArrayOf(0, 0, 1) + pps)

        muxer.feedFrame(byteArrayOf(0, 0, 0, 1) + idr, 100_000L, isKeyFrame = true)!!
        val frag2 = muxer.feedFrame(byteArrayOf(0, 0, 0, 1) + pFrame, 250_000L, isKeyFrame = false)!! // 150ms static repeat
        val f2Top = parseMp4Boxes(frag2, 0, frag2.size)
        val moof2Kids = parseMp4Boxes(frag2, f2Top[0].offset + 8, f2Top[0].size - 8)
        val traf2Kids = parseMp4Boxes(frag2, moof2Kids[1].offset + 8, moof2Kids[1].size - 8)
        val bb2 = ByteBuffer.wrap(frag2).order(ByteOrder.BIG_ENDIAN)
        // 150ms * 90kHz = 13500 ticks (not clamped to 6000)
        assertEquals(13_500, bb2.getInt(traf2Kids[2].offset + 20))
    }

    @Test
    fun mainViewModelRunMirrorDiagnosticsUpdatesStateAndLogsProbe() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val fakeEngine = FakeRootEngine()
        val vm = MainViewModel.createForTest(app, fakeEngine)
        advanceUntilIdle()

        vm.requestRootAndRefresh()
        advanceUntilIdle()

        vm.runMirrorDiagnostics()
        advanceUntilIdle()

        val diag = vm.uiState.value.mirrorDiagnostics
        assertTrue(diag != null && diag.agentReachable)
        assertEquals("arm64-v8a", diag!!.abi)
        assertTrue(diag.dmApiAvailable)
        assertTrue(diag.adbTcpListening)
        assertTrue(diag.encoders.any { it.hardware && it.name == "OMX.vendor.avc.encoder" })
        assertTrue(vm.uiState.value.consoleLogs.any { it.text.contains("Mirror probe OK") })

        // Toggle ADB TCP off and back on via ViewModel
        vm.toggleAdbTcp()
        advanceUntilIdle()
        assertEquals(listOf(false), fakeEngine.adbTcpCalls)
        assertFalse(vm.uiState.value.mirrorDiagnostics!!.adbTcpListening)

        vm.toggleAdbTcp()
        advanceUntilIdle()
        assertEquals(listOf(false, true), fakeEngine.adbTcpCalls)
        assertTrue(vm.uiState.value.mirrorDiagnostics!!.adbTcpListening)
    }

    private suspend fun awaitState(
        timeoutMs: Long = 3_000L,
        advance: () -> Unit,
        condition: () -> Boolean,
    ) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!condition() && System.currentTimeMillis() < deadline) {
            advance()
            if (condition()) return
            Thread.sleep(15L)
        }
        advance()
    }

    @Test
    fun deployBundledScriptToTermuxDeploysLatestBundledEvenWhenEditorIsStaleAndPreservesConfig() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val fakeEngine = FakeRootEngine()
        val vm = MainViewModel.createForTest(app, fakeEngine)
        awaitState(advance = { advanceUntilIdle() }) { vm.uiState.value.savedScript.isNotEmpty() }

        // Put a stale old script into the editor, while savedConfig holds user settings.
        val staleScript = """
            #!/data/data/com.termux/files/usr/bin/bash
            # A30s file server manager (v26)
            # smb-rev: 2610
            SMB_USER="MyCustomNas"
            SMB_PASS="Pass_2617"
            WEB_PORT=9088
            ADMIN_PORT=9089
            case "$1" in start) echo ok ;; esac
        """.trimIndent()
        vm.updateEditorText(staleScript)
        vm.saveEditorScript()
        awaitState(advance = { advanceUntilIdle() }) { vm.uiState.value.savedConfig.smbUser == "MyCustomNas" }
        assertEquals("MyCustomNas", vm.uiState.value.savedConfig.smbUser)
        assertEquals("9089", vm.uiState.value.savedConfig.adminPort)

        vm.deployBundledScriptToTermux()
        awaitState(advance = { advanceUntilIdle() }) { fakeEngine.lastDeployedScriptContent != null && !vm.uiState.value.isDeploying }

        val deployed = fakeEngine.lastDeployedScriptContent.orEmpty()
        assertTrue("Expected bundled rev 6400 to be deployed", deployed.contains("# smb-rev: 6400"))
        assertTrue("Expected user config to be preserved", deployed.contains("SMB_USER=\"MyCustomNas\""))
        assertTrue("Expected user pass to be preserved", deployed.contains("SMB_PASS=\"Pass_2617\""))
        assertTrue("Expected custom web port to be preserved", deployed.contains("WEB_PORT=9088"))
        assertTrue("Expected custom admin port to be preserved", deployed.contains("ADMIN_PORT=9089"))
        assertTrue("Expected editorScript updated after bundled update", vm.uiState.value.editorScript.contains("# smb-rev: 6400"))
        assertNull(vm.uiState.value.lastDeployError)
    }

    @Test
    fun deployFailureSurfacesActionableLastDeployErrorAndCanBeDismissed() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val fakeEngine = FakeRootEngine().apply {
            deployFailureOverride = IllegalStateException("bash -n syntax failure at line 42")
        }
        val vm = MainViewModel.createForTest(app, fakeEngine)
        awaitState(advance = { advanceUntilIdle() }) { vm.uiState.value.savedScript.isNotEmpty() }

        vm.deployBundledScriptToTermux()
        awaitState(advance = { advanceUntilIdle() }) { vm.uiState.value.lastDeployError != null && !vm.uiState.value.isDeploying }

        val err = vm.uiState.value.lastDeployError
        assertNotNull(err)
        assertTrue(err!!.contains("bash -n syntax failure"))
        assertFalse(vm.uiState.value.isDeploying)

        vm.dismissDeployError()
        assertNull(vm.uiState.value.lastDeployError)
    }

    @Test
    fun restoreSnapshotUpdatesActionsForRestoredPorts() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val fakeEngine = FakeRootEngine()
        val vm = MainViewModel.createForTest(app, fakeEngine)
        awaitState(advance = { advanceUntilIdle() }) { vm.uiState.value.savedScript.isNotEmpty() }

        val customSnapContent = """
            #!/data/data/com.termux/files/usr/bin/bash
            # A30s file server manager (v26)
            # smb-rev: 2617
            SMB_USER="SnapUser"
            SMB_PASS="Snap_123"
            WEB_PORT=9123
            ADMIN_PORT=9124
            case "$1" in start) echo ok ;; esac
        """.trimIndent()
        val repo = ScriptRepository(app)
        val snaps = repo.saveSnapshot("Custom Ports", customSnapContent)
        val target = snaps.first { it.label == "Custom Ports" }

        vm.restoreSnapshot(target)
        awaitState(advance = { advanceUntilIdle() }) { vm.uiState.value.savedConfig.webPort == "9123" }

        assertEquals("9123", vm.uiState.value.savedConfig.webPort)
        assertEquals("9124", vm.uiState.value.savedConfig.adminPort)
        val webAction = vm.uiState.value.actions.first { it.id == "web" }
        val adminAction = vm.uiState.value.actions.first { it.id == "admin" }
        assertTrue(webAction.subtitle.contains("9123"))
        assertTrue(adminAction.subtitle.contains("9124"))
    }

    @Test
    fun deployClearsIsDeployingEvenWhenPostProbeThrows() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val fakeEngine = FakeRootEngine().apply {
            throwOnPostDeployProbe = true
        }
        val vm = MainViewModel.createForTest(app, fakeEngine)
        awaitState(advance = { advanceUntilIdle() }) { vm.uiState.value.savedScript.isNotEmpty() }

        vm.deployBundledScriptToTermux()
        awaitState(advance = { advanceUntilIdle() }) {
            fakeEngine.lastDeployedScriptContent != null && !vm.uiState.value.isDeploying
        }

        assertFalse("isDeploying must always reset even if post-deploy probe throws", vm.uiState.value.isDeploying)
        assertTrue(fakeEngine.lastDeployedScriptContent.orEmpty().contains("# smb-rev: 6400"))
        assertEquals("v64", vm.uiState.value.rootInfo.termuxScriptVersion)
        assertEquals(6400, vm.uiState.value.rootInfo.termuxScriptRev)
    }

    @Test
    fun applyConfigToScriptWithDeployAfterClearsBusyFlagsAndDeploysUpdatedConfig() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val fakeEngine = FakeRootEngine()
        val vm = MainViewModel.createForTest(app, fakeEngine)
        awaitState(advance = { advanceUntilIdle() }) { vm.uiState.value.savedScript.isNotEmpty() }

        vm.updateConfigDraft { it.copy(smbUser = "NasV30", webPort = "9095") }
        vm.applyConfigToScript(deployAfter = true)
        awaitState(advance = { advanceUntilIdle() }) {
            fakeEngine.lastDeployedScriptContent != null && !vm.uiState.value.isSavingScript && !vm.uiState.value.isDeploying
        }

        assertFalse(vm.uiState.value.isSavingScript)
        assertFalse(vm.uiState.value.isDeploying)
        val deployed = fakeEngine.lastDeployedScriptContent.orEmpty()
        assertTrue("Expected updated SMB_USER in deployed script", deployed.contains("SMB_USER=\"NasV30\""))
        assertTrue("Expected updated WEB_PORT in deployed script", deployed.contains("WEB_PORT=9095"))
        assertEquals("NasV30", vm.uiState.value.savedConfig.smbUser)
    }

    @Test
    fun defaultActionsIncludeDoctorCommand() {
        val doctor = ScriptParser.defaultActions().firstOrNull { it.id == "doctor" }
        assertNotNull("Expected doctor action tile in Monitor group", doctor)
        assertEquals(listOf("doctor"), doctor!!.scriptArgs)
    }

    @Test
    fun scriptConfigValidationDetectsPortCollisions() {
        val sameWebAdmin = ScriptConfig(webPort = "8080", adminPort = "8080", fallbackPort = "8445")
        val err1 = sameWebAdmin.validationErrors()
        assertTrue("Expected ADMIN_PORT collision error", err1.containsKey("ADMIN_PORT"))

        val fallbackMatchesWeb = ScriptConfig(webPort = "8080", adminPort = "8081", fallbackPort = "8080")
        val err2 = fallbackMatchesWeb.validationErrors()
        assertTrue("Expected FALLBACK_PORT collision error with WEB_PORT", err2.containsKey("FALLBACK_PORT"))

        val fallbackMatchesAdmin = ScriptConfig(webPort = "8080", adminPort = "8081", fallbackPort = "8081")
        val err3 = fallbackMatchesAdmin.validationErrors()
        assertTrue("Expected FALLBACK_PORT collision error with ADMIN_PORT", err3.containsKey("FALLBACK_PORT"))

        val valid = ScriptConfig(webPort = "8080", adminPort = "8081", fallbackPort = "8445")
        assertTrue("Expected no errors for distinct valid ports", valid.validationErrors().isEmpty())
    }

    @Test
    fun syncScreenConfigAndRefreshCapturesResetBusyFlagsCleanly() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val fakeEngine = FakeRootEngine().apply {
            capturedItems.add(
                CaptureItem(
                    name = "cap_existing.png",
                    path = "/data/user/0/com.termux/files/home/.smb_admin/captures/cap_existing.png",
                    sizeBytes = 42_000L,
                    modifiedSec = 500L,
                    isVideo = false,
                )
            )
        }
        val vm = MainViewModel.createForTest(app, fakeEngine)
        vm.requestRootAndRefresh()
        awaitState(advance = { advanceUntilIdle() }) { vm.uiState.value.rootInfo.isGranted }

        vm.updateScreenConfig { it.copy(fps = StreamFps.FPS60) }
        vm.syncScreenConfig(showToastOnSuccess = false, debounceMs = 150L)
        vm.updateScreenConfig { it.copy(bitrate = StreamBitrate.MBPS12) }
        vm.syncScreenConfig(showToastOnSuccess = true, debounceMs = 50L)
        awaitState(advance = { advanceUntilIdle() }) {
            fakeEngine.syncedScreenConfigs.isNotEmpty() && !vm.uiState.value.isSyncingScreenConfig
        }

        assertFalse(vm.uiState.value.isSyncingScreenConfig)
        assertEquals(StreamBitrate.MBPS12, fakeEngine.syncedScreenConfigs.last().bitrate)
        assertEquals(StreamFps.FPS60, fakeEngine.syncedScreenConfigs.last().fps)

        vm.refreshCaptures(userInitiated = true)
        awaitState(advance = { advanceUntilIdle() }) {
            vm.uiState.value.captures.isNotEmpty() && !vm.uiState.value.isRefreshingCaptures
        }

        assertFalse(vm.uiState.value.isRefreshingCaptures)
        assertEquals("cap_existing.png", vm.uiState.value.captures.first().name)
        assertEquals("Found 1 capture", vm.uiState.value.snackbarMessage)
    }

    @Test
    fun refreshRootClearsTelemetryRefreshingEvenWhenProbeThrows() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val fakeEngine = FakeRootEngine()
        val vm = MainViewModel.createForTest(app, fakeEngine)
        vm.requestRootAndRefresh()
        awaitState(advance = { advanceUntilIdle() }) { vm.uiState.value.rootInfo.isGranted }

        fakeEngine.throwAlwaysOnProbe = true
        vm.requestRootAndRefresh()
        awaitState(advance = { advanceUntilIdle() }) {
            vm.uiState.value.rootInfo.status == RootStatus.UNAVAILABLE && !vm.uiState.value.isRefreshingTelemetry
        }

        assertFalse("isRefreshingTelemetry must reset when root probe fails", vm.uiState.value.isRefreshingTelemetry)
        assertEquals(RootStatus.UNAVAILABLE, vm.uiState.value.rootInfo.status)
    }

    @Test
    fun defaultPrefixIsStandaloneAndTogglesLegacyTermuxMode() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        app.getSharedPreferences("rootsmb_prefs", android.content.Context.MODE_PRIVATE).edit().clear().commit()
        val repo = ScriptRepository(app)
        assertEquals(ScriptRepository.DEFAULT_STANDALONE_PREFIX, repo.termuxPrefix)
        assertTrue(repo.isStandaloneMode())
        assertEquals(RuntimeMode.STANDALONE, repo.runtimeModeFor())

        val fakeEngine = FakeRootEngine()
        val vm = MainViewModel.createForTest(app, fakeEngine)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isStandaloneMode)

        vm.updateTermuxPrefix(ScriptRepository.LEGACY_TERMUX_PREFIX)
        advanceUntilIdle()
        assertFalse(vm.uiState.value.isStandaloneMode)
        assertEquals(ScriptRepository.LEGACY_TERMUX_PREFIX, vm.uiState.value.termuxPrefix)

        vm.updateTermuxPrefix(ScriptRepository.DEFAULT_STANDALONE_PREFIX)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.isStandaloneMode)
    }

    @Test
    fun stageBundledAlpineArchiveExtractsVerifiedGzipTarball() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val repo = ScriptRepository(app)
        val result = repo.stageBundledAlpineArchive()
        assertTrue("Expected bundled Alpine staging to succeed: ${result.exceptionOrNull()}", result.isSuccess)
        val (file, arch) = result.getOrThrow()
        assertTrue(file.exists())
        assertTrue("Expected >1 MB alpine minirootfs archive, got ${file.length()}", file.length() > 1_000_000L)
        assertTrue(arch in setOf("aarch64", "armv7", "x86_64"))
    }

    @Test
    fun setupStandaloneRuntimeBootstrapsDeploysAndSyncsBootAutostart() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        app.getSharedPreferences("rootsmb_prefs", android.content.Context.MODE_PRIVATE).edit().clear().commit()
        val fakeEngine = FakeRootEngine().apply {
            standaloneReadySimulated = false
        }
        val vm = MainViewModel.createForTest(app, fakeEngine)
        awaitState(advance = { advanceUntilIdle() }) { vm.uiState.value.savedScript.isNotEmpty() }

        vm.setupStandaloneRuntime(startServerAfter = true)
        awaitState(advance = { advanceUntilIdle() }) {
            !vm.uiState.value.isBootstrappingRuntime &&
                fakeEngine.bootstrapCalls.isNotEmpty() &&
                vm.uiState.value.activeJob?.isRunning == false
        }

        assertFalse(vm.uiState.value.isBootstrappingRuntime)
        assertTrue("Expected bootstrapStandaloneRuntime to be invoked", fakeEngine.bootstrapCalls.isNotEmpty())
        assertNotNull("Expected script deployment during standalone setup", fakeEngine.lastDeployedScriptContent)
        assertTrue("Expected Magisk boot autostart sync", fakeEngine.syncAutostartCalls.contains(true))
        assertTrue(vm.uiState.value.rootInfo.isStandaloneReady)
        assertTrue(
            "Expected start action executed via smb-chroot: ${fakeEngine.executedCalls.lastOrNull()?.command}",
            fakeEngine.executedCalls.any { it.command.contains("smb-chroot") && it.command.contains("'start'") },
        )
    }

    @Test
    fun toggleAutoStartOnBootPersistsFlagAndCallsRootEngine() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        app.getSharedPreferences("rootsmb_prefs", android.content.Context.MODE_PRIVATE).edit().clear().commit()
        val fakeEngine = FakeRootEngine()
        val vm = MainViewModel.createForTest(app, fakeEngine)
        advanceUntilIdle()
        vm.requestRootAndRefresh()
        advanceUntilIdle()

        assertTrue(vm.uiState.value.autoStartOnBoot)
        vm.toggleAutoStartOnBoot(false)
        awaitState(advance = { advanceUntilIdle() }) { !vm.uiState.value.isSyncingAutostart && fakeEngine.syncAutostartCalls.isNotEmpty() }
        assertFalse(vm.uiState.value.autoStartOnBoot)
        assertFalse(ScriptRepository(app).autoStartOnBoot)
        assertEquals(false, fakeEngine.syncAutostartCalls.last())

        vm.toggleAutoStartOnBoot(true)
        awaitState(advance = { advanceUntilIdle() }) { !vm.uiState.value.isSyncingAutostart && fakeEngine.syncAutostartCalls.lastOrNull() == true }
        assertTrue(vm.uiState.value.autoStartOnBoot)
        assertTrue(ScriptRepository(app).autoStartOnBoot)
    }

    @Test
    fun bundledScriptUsesToolBinAndFixesSdCardAndTermuxDetection() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val bundled = app.assets.open("smb_script.sh").bufferedReader().use { it.readText() }

        // Must resolve Alpine binaries cleanly and skip #!/system/bin/sh host shims
        assertTrue(bundled.contains("is_host_shim()"))
        assertTrue(bundled.contains("tool_bin()"))
        assertTrue(bundled.contains("sp_bin=$(tool_bin smbpasswd)"))
        assertTrue(bundled.contains("smbd_bin=$(tool_bin smbd)"))
        assertTrue(bundled.contains("nmbd_bin=$(tool_bin nmbd)"))
        assertTrue(bundled.contains("pybin=$(tool_bin python3)"))
        assertTrue(bundled.contains("sc_bin=$(tool_bin smbclient"))
        assertTrue(bundled.contains("pdb_bin=$(tool_bin pdbedit"))
        assertTrue(bundled.contains("st_bin=$(tool_bin smbstatus"))

        // None of the failing hardcoded host-shim invocations from device logs may remain
        assertFalse(bundled.contains("\$LDP \$PREFIX/bin/smbpasswd"))
        assertFalse(bundled.contains("\$LDP \$PREFIX/bin/smbd"))
        assertFalse(bundled.contains("\$LDP \$PREFIX/bin/nmbd"))
        assertFalse(bundled.contains("\$LDP \$ADMIN_ENV \$PREFIX/bin/python3"))
        assertFalse(bundled.contains("\$LDP \$PREFIX/bin/smbclient"))
        assertFalse(bundled.contains("\$LDP \$PREFIX/bin/pdbedit"))
        assertFalse(bundled.contains("\$LDP \$PREFIX/bin/smbstatus"))

        // Termux script path must never be hijacked by an existing Standalone install
        assertTrue(bundled.contains("/data/data/com.termux/*)"))
        assertTrue(bundled.contains("/data/local/rootsmb/*)"))

        // SD card detection must inspect mountinfo, /mnt/media_rw, and cmd_doctor must use find_sdcard
        assertTrue(bundled.contains("/proc/self/mountinfo"))
        assertTrue(bundled.contains("/mnt/media_rw/*"))
        assertFalse("cmd_doctor must not reference undefined SDCARD_PATH", bundled.contains("\$SDCARD_PATH"))
        assertTrue(bundled.contains("if sd_path=$(find_sdcard); then"))

        // smbadmin.py must also resolve native Alpine tools and scan /mnt/media_rw
        assertTrue(bundled.contains("def _is_host_shim(path):"))
        assertTrue(bundled.contains("def sd_paths():"))
    }

    @Test
    fun chrootWrapperMountsMntAndRebindsRemovableSdCard() {
        val wrapper = LibsuRootEngine.buildChrootWrapperScript(
            termuxPrefix = "/data/local/rootsmb/usr",
            runtimeRoot = "/data/local/rootsmb",
            rootfs = "/data/local/rootsmb/rootfs",
            homeDir = "/data/local/rootsmb/home",
        )
        assertTrue(wrapper.contains("awk -v p="))
        assertTrue(wrapper.contains("NEED_ISOLATE_STORAGE"))
        assertTrue(wrapper.contains("bind_dir /mnt \"\$ROOTFS/mnt\""))
        assertTrue(wrapper.contains("bind_dir /mnt/media_rw \"\$ROOTFS/mnt/media_rw\""))
        assertTrue(wrapper.contains("for hsd in /storage/* /mnt/media_rw/*; do"))
    }

    @Test
    fun stagedScriptExecutionInStandaloneCopiesIntoBindMountedPrefixTmp() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        app.getSharedPreferences("rootsmb_prefs", android.content.Context.MODE_PRIVATE).edit().clear().commit()
        val fakeEngine = FakeRootEngine()
        val vm = MainViewModel.createForTest(app, fakeEngine)
        awaitState(advance = { advanceUntilIdle() }) { vm.uiState.value.savedScript.isNotEmpty() }
        vm.requestRootAndRefresh()
        awaitState(advance = { advanceUntilIdle() }) { vm.uiState.value.rootInfo.isGranted }

        vm.setExecutionTarget(ExecutionTarget.STAGED_SCRIPT)
        vm.executeScriptArgs("Doctor", listOf("doctor"), switchToConsole = false)
        awaitState(advance = { advanceUntilIdle() }) { fakeEngine.executedCalls.isNotEmpty() }

        val cmd = fakeEngine.executedCalls.last().command
        assertTrue("Expected staged copy inside PREFIX/tmp for chroot visibility: $cmd", cmd.contains("/data/local/rootsmb/usr/tmp/rootsmb_active_run.sh"))
        assertTrue("Expected smb-chroot to invoke staged copy: $cmd", cmd.contains("smb-chroot") && cmd.contains("rootsmb_active_run.sh"))
    }

    @Test
    fun switchingRuntimeModeResyncsAutostartAndClearsStaleState() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        app.getSharedPreferences("rootsmb_prefs", android.content.Context.MODE_PRIVATE).edit().clear().commit()
        val fakeEngine = FakeRootEngine()
        val vm = MainViewModel.createForTest(app, fakeEngine)
        awaitState(advance = { advanceUntilIdle() }) { vm.uiState.value.savedScript.isNotEmpty() }
        vm.requestRootAndRefresh()
        awaitState(advance = { advanceUntilIdle() }) { vm.uiState.value.rootInfo.isGranted }

        fakeEngine.syncAutostartCalls.clear()
        vm.updateTermuxPrefix(ScriptRepository.LEGACY_TERMUX_PREFIX)
        awaitState(advance = { advanceUntilIdle() }) {
            !vm.uiState.value.isStandaloneMode && fakeEngine.syncAutostartCalls.isNotEmpty()
        }
        assertEquals(RuntimeMode.TERMUX, vm.uiState.value.rootInfo.runtimeMode)
        assertEquals(true, fakeEngine.syncAutostartCalls.last())
    }

    @Test
    fun killCommandScriptUsesPurePosixBfsWithoutAwkAndProtectsDaemons() {
        val script = LibsuRootEngine.buildKillCommandScript(
            pidFilePath = "/data/user/0/com.aistudio.rootsmb.kqvxtr/files/running.pid",
            jobScriptName = "rootsmb_job_123456.sh",
            jobToken = "rs_123456",
        )
        val executableLines = script.lineSequence()
            .filter { !it.trimStart().startsWith("#") }
            .joinToString("\n")
        assertFalse("Kill script must not invoke slow/missing awk per /proc entry", executableLines.contains("awk"))
        assertTrue("Kill script should match unique job token in /proc environ", script.contains("ROOTSMB_JOB_TOKEN="))
        assertTrue("Kill script should match job script name in /proc cmdline", script.contains("rootsmb_job_123456.sh"))
        assertTrue("Kill script should protect persistent daemons", script.contains("*smbd*") && script.contains("*nmbd*") && script.contains("*fbquantum*") && script.contains("*smbadmin.py*serve*"))
        assertTrue("Kill script should escalate TERM to KILL", script.contains("kill -TERM") && script.contains("kill -KILL"))
        assertTrue("Kill script should use iterative QUEUE BFS instead of recursive function", script.contains("QUEUE=") && !script.contains("collect_tree()"))

        // Verify syntax with host sh/bash if available
        val tmp = kotlin.io.path.createTempFile("rootsmb_kill_test_", ".sh").toFile()
        try {
            tmp.writeText(script, Charsets.UTF_8)
            val proc = ProcessBuilder("sh", "-n", tmp.absolutePath).redirectErrorStream(true).start()
            val out = proc.inputStream.bufferedReader().readText()
            assertEquals("POSIX sh -n failed: $out", 0, proc.waitFor())
        } finally {
            tmp.delete()
        }
    }

    @Test
    fun cancelActiveJobResetsFlagAndLogsDiagnosticOnFailure() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val fakeEngine = FakeRootEngine()
        fakeEngine.cancelResultOverride = false
        fakeEngine.blockGate = kotlinx.coroutines.CompletableDeferred()
        val vm = MainViewModel.createForTest(app, fakeEngine)
        awaitState(advance = { advanceUntilIdle() }) { vm.uiState.value.savedScript.isNotEmpty() }
        vm.requestRootAndRefresh()
        awaitState(advance = { advanceUntilIdle() }) { vm.uiState.value.rootInfo.isGranted }

        // While blockGate holds the streaming job open, use runCurrent() instead of advanceUntilIdle()
        // so the periodic 50ms log flusher coroutine does not advance virtual time infinitely.
        vm.executeCustomConsoleInput("sleep 60")
        awaitState(advance = { runCurrent() }) { vm.uiState.value.activeJob?.isRunning == true }

        vm.cancelActiveJob()
        awaitState(advance = { runCurrent() }) { fakeEngine.cancelCallCount == 1 && !vm.uiState.value.isCancellingJob }
        assertTrue(
            "Expected stderr diagnostic when cancel returns false while job is still running",
            vm.uiState.value.consoleLogs.any { it.stream == LogStream.STDERR && it.text.contains("Could not match an active root PID") },
        )

        // Release blocked fake job so test finishes cleanly
        fakeEngine.blockGate?.complete(Unit)
        awaitState(advance = { advanceUntilIdle() }) { vm.uiState.value.activeJob?.isRunning == false }
        assertFalse(vm.uiState.value.isCancellingJob)
    }

    @Test
    fun updateTermuxPrefixIgnoresBlankInput() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = MainViewModel.createForTest(app, FakeRootEngine())
        awaitState(advance = { advanceUntilIdle() }) { vm.uiState.value.savedScript.isNotEmpty() }
        val before = vm.uiState.value.termuxPrefix
        vm.updateTermuxPrefix("   ")
        assertEquals(before, vm.uiState.value.termuxPrefix)
        assertTrue(vm.uiState.value.snackbarMessage?.contains("cannot be empty", ignoreCase = true) == true)
    }

    @Test
    fun moviesStopDoesNotDisableKeepAliveService() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val fakeEngine = FakeRootEngine()
        val vm = MainViewModel.createForTest(app, fakeEngine)
        awaitState(advance = { advanceUntilIdle() }) { vm.uiState.value.savedScript.isNotEmpty() }
        vm.requestRootAndRefresh()
        awaitState(advance = { advanceUntilIdle() }) { vm.uiState.value.rootInfo.isGranted }

        vm.runServerAction(
            com.example.data.model.ServerAction(
                "start",
                "Start All",
                "start",
                listOf("start"),
                com.example.data.model.ActionGroup.CORE,
            )
        )
        awaitState(advance = { advanceUntilIdle() }) { vm.uiState.value.keepAliveActive }

        vm.runServerAction(
            com.example.data.model.ServerAction(
                "movies_stop",
                "Stop Movies",
                "movies stop",
                listOf("movies", "stop"),
                com.example.data.model.ActionGroup.MOVIES,
            )
        )
        awaitState(advance = { advanceUntilIdle() }) {
            fakeEngine.executedCalls.any { it.command.contains("movies") && it.command.contains("stop") } &&
                vm.uiState.value.activeJob?.isRunning == false
        }
        assertTrue("Stopping movie transcode must NOT stop server keep-alive service", vm.uiState.value.keepAliveActive)
    }

    @Test
    fun chrootWrapperDirectlyBindsInternalStorageAndApexSubmountsSafely() {
        val script = LibsuRootEngine.buildChrootWrapperScript(
            termuxPrefix = "/data/local/rootsmb/usr",
            runtimeRoot = "/data/local/rootsmb",
            rootfs = "/data/local/rootsmb/rootfs",
            homeDir = "/data/local/rootsmb/home",
        )
        assertTrue("Must attempt recursive rbind via -o rbind and busybox fallback", script.contains("mount -o rbind") && script.contains("BUSY_MOUNT"))
        assertTrue("Must isolate mount propagation before unmounting", script.contains("is_shared_mount") && script.contains("isolate_mount"))
        assertTrue("Must directly bind internal storage when empty", script.contains("/mnt/user/0/emulated/0") && script.contains("/data/media/0"))
        assertTrue("Must bind /data/dalvik-cache for app_process64", script.contains("/data/dalvik-cache"))
        assertTrue("Must bind /apex/* submounts left empty by non-recursive bind", script.contains("ROOTFS/apex/"))
        assertTrue("Must export ANDROID_ART_ROOT fallback", script.contains("ANDROID_ART_ROOT=\"/apex/com.android.art\""))

        val tmp = kotlin.io.path.createTempFile("rootsmb_chroot_test_", ".sh").toFile()
        try {
            tmp.writeText(script, Charsets.UTF_8)
            val proc = ProcessBuilder("sh", "-n", tmp.absolutePath).redirectErrorStream(true).start()
            val out = proc.inputStream.bufferedReader().readText()
            assertEquals("Chroot wrapper sh -n failed: $out", 0, proc.waitFor())
        } finally {
            tmp.delete()
        }
    }

    @Test
    fun bundledScriptHandlesInternalStorageScreenAgentAndWakeLockBugs() {
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        val bundled = ctx.assets.open("smb_script.sh").bufferedReader().use { it.readText() }
        assertTrue("Must provide effective_web_root fallback for FileBrowser/miniserve", bundled.contains("effective_web_root()"))
        assertTrue("qb_main_paths must probe internal storage fallbacks", bundled.contains("def _has_entries(path):") && bundled.contains("_has_real_internal_entries") && bundled.contains("/mnt/runtime/full/emulated/0"))
        assertTrue("Samba config must allow wide symlinks and masks for internal storage", bundled.contains("allow insecure wide links = yes") && bundled.contains("follow symlinks = yes"))
        assertTrue("Script and Python must detect Android/-only FUSE stubs", bundled.contains("has_real_storage_entries()") && bundled.contains("_best_internal_dir"))
        assertTrue("Admin remote screen must stabilize stream DOM bindings and prewarm input agent", bundled.contains("boundEl") && bundled.contains("updateScreenOverlays") && bundled.contains("_prewarm_input_agent"))
        assertTrue("Admin remote screen drag must coalesce moves via requestAnimationFrame", bundled.contains("requestAnimationFrame(flushPendingMove)"))
        assertTrue("wakelock_held_raw must skip uid=0 matching in Alpine", bundled.contains("if ! is_alpine; then") && bundled.contains("rootsmb_server"))
        assertTrue("cmd_wakelock must unlock both a30s_smb and rootsmb_server", bundled.contains("for _wl in a30s_smb rootsmb_server; do"))
        assertTrue("agent_env must populate APEX ART roots when missing", bundled.contains("(\"ANDROID_ART_ROOT\", \"/apex/com.android.art\")"))
        val screenApkStart = bundled.indexOf("def screen_apk(")
        assertTrue("def screen_apk must exist", screenApkStart >= 0)
        val screenApkBody = bundled.substring(screenApkStart, screenApkStart + 1200)
        assertTrue(
            "screen_apk must check staged APK before fail cooldown",
            screenApkBody.indexOf("staged_apk = os.path.join(DIR, \"ScreenAgent.apk\")") < screenApkBody.indexOf("apk_fail_at"),
        )
        assertTrue("screen_awake must evaluate explicit mWakefulness/wakefulness before legacy substrings", bundled.contains("m_wake = re.search(r\"\\b(?:m)?wakefulness=(awake|asleep|dozing)\\b\", low)"))
        assertTrue("screen_apk must auto-refresh ScreenAgent.apk on size/mtime change", bundled.contains("def _refresh_staged_apk(src_apk, staged_apk):"))
        assertTrue("MSE stream must require moof before committing and guard with mse_failed_until", bundled.contains("mse_failed_until") && bundled.contains("hasBoxMoof") && bundled.contains("let sawMoof=false,mseBroken=false;") && bundled.contains("const failMseNow=()=>{"))
        assertTrue("Input daemon prewarm must notify connected control WS clients", bundled.contains("def _broadcast_ctrl_state(") && bundled.contains("_CTRL_CLIENTS"))
    }

    @Test
    fun chrootWrapperIsolatesStorageWithPrivateTmpfsAndValidatesRealInternalEntries() {
        val wrapper = LibsuRootEngine.buildChrootWrapperScript(
            termuxPrefix = "/data/local/rootsmb/usr",
            runtimeRoot = "/data/local/rootsmb",
            rootfs = "/data/local/rootsmb/rootfs",
            homeDir = "/data/local/rootsmb/home",
        )
        assertTrue(wrapper.contains("has_real_int()"))
        assertTrue(wrapper.contains("pick_host_int()"))
        assertTrue(wrapper.contains("mount -t tmpfs -o mode=0755 tmpfs"))
        assertTrue(wrapper.contains("/mnt/pass_through/0/emulated/0"))
        assertTrue(wrapper.contains("/dev/binderfs"))
        assertTrue(wrapper.contains("/data/misc"))
        assertTrue(wrapper.contains("/system_dlkm"))
        assertTrue(wrapper.contains("/vendor_dlkm"))
        assertTrue(wrapper.contains("/data/resource-cache"))
        assertTrue(wrapper.contains("/mnt/vendor"))
        assertTrue(wrapper.contains("/oem"))
        assertTrue(wrapper.contains("/metadata"))
        assertTrue(wrapper.contains("/my_product"))
    }

    @Test
    fun toggleWakeLockReleaseClearsServiceWakeLockAndStaleAppFlag() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val fakeEngine = FakeRootEngine()
        val vm = MainViewModel.createForTest(app, fakeEngine)
        awaitState(advance = { advanceUntilIdle() }) { vm.uiState.value.savedScript.isNotEmpty() }
        vm.requestRootAndRefresh()
        awaitState(advance = { advanceUntilIdle() }) { vm.uiState.value.rootInfo.isGranted }

        vm.toggleWakeLock(true)
        awaitState(advance = { advanceUntilIdle() }) { !vm.uiState.value.isTogglingWakeLock && fakeEngine.wakeLockCalls.lastOrNull() == true }
        assertFalse(com.example.service.RootSmbKeepAliveService.wakeLockSuppressed)

        // When no services are running, releasing also stops the keep-alive service cleanly.
        vm.toggleWakeLock(false)
        awaitState(advance = { advanceUntilIdle() }) { !vm.uiState.value.isTogglingWakeLock && fakeEngine.wakeLockCalls.lastOrNull() == false }
        assertFalse(vm.uiState.value.appWakeLockHeld)
        assertFalse(vm.uiState.value.telemetry.wakeLockHeld)

        // Calling releaseServiceWakeLock directly keeps wakeLockSuppressed true while services stay alive.
        com.example.service.RootSmbKeepAliveService.releaseServiceWakeLock(app)
        assertTrue("Keep-alive service wake lock must stay suppressed while running", com.example.service.RootSmbKeepAliveService.wakeLockSuppressed)
        com.example.service.RootSmbKeepAliveService.stopKeepAlive(app)
    }

    @Test
    fun githubWorkflowRestoresConsistentDebugKeystoreFromBase64() {
        val wf = File("../.github/workflows/build-apk.yml").takeIf { it.exists() }
            ?: File(".github/workflows/build-apk.yml")
        assertTrue("Workflow file should exist", wf.exists())
        val content = wf.readText(Charsets.UTF_8)
        assertTrue("Must restore DEBUG_KEYSTORE_BASE64 secret when provided", content.contains("secrets.DEBUG_KEYSTORE_BASE64"))
        assertTrue("Must restore committed debug.keystore.base64 first", content.contains("debug.keystore.base64") && content.contains("base64 -d > debug.keystore"))
        assertTrue(
            "Repository debug.keystore.base64 must take precedence over stale CI secret",
            content.indexOf("if [ -f debug.keystore.base64 ]; then") < content.indexOf("elif [ -n \"\${DEBUG_KEYSTORE_BASE64:-}\" ]; then"),
        )
        assertTrue("Must include .github/signing/android-debug.txt fallback when debug.keystore* is stripped on push", content.contains(".github/signing/android-debug.txt"))
        val signingFallback = File("../.github/signing/android-debug.txt").takeIf { it.exists() }
            ?: File(".github/signing/android-debug.txt")
        assertTrue("Fallback signing payload must exist", signingFallback.exists())
        assertTrue("Fallback signing payload must be non-empty", signingFallback.readText(Charsets.UTF_8).trim().isNotEmpty())
        assertTrue("Must verify exact canonical SHA-256 certificate fingerprint", content.contains("07:1B:4A:DE:8B:14:95:C2:C2:BF:E5:31:77:93:70:5A:CC:3D:F0:19:53:3A:77:6E:C9:34:DC:FB:AB:B5:26:F7"))
        assertTrue("Must validate restored keystore alias", content.contains("keytool -list -keystore debug.keystore"))
    }

    @Test
    fun bundledScriptIncludesStreamingResilienceBatteryAndAdminGuards() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val bundled = app.assets.open("smb_script.sh").bufferedReader().use { it.readText() }
        assertTrue(bundled.contains("# smb-rev: 6400"))
        assertTrue(bundled.contains("cols[1].upper().endswith(hx) and cols[3] == \"0A\""))
        assertTrue(bundled.contains("timeout=2.0"))
        assertTrue(bundled.contains("min_fails=4 if web_alive else 2"))
        assertTrue(bundled.contains("GOGC=e.get(\"GOGC\") or \"50\""))
        assertTrue(bundled.contains("cacheDir:"))
        assertTrue(bundled.contains("def qb_trim_log(limit=8 * 1024 * 1024, keep=2 * 1024 * 1024):"))
        assertTrue(bundled.contains("function schedulePoll()"))
        assertTrue(bundled.contains("if(bg&&document.hidden)return;"))
        assertTrue(bundled.contains("if(!c||S.yesBusy)return;"))
        assertTrue(bundled.contains("if(S.loginBusy)return;"))
        assertTrue(bundled.contains("if(S.acctBusy)return;"))
        assertTrue(bundled.contains("if(S.wdBusy||!S.status||!S.status.watchdog)return;"))
        assertTrue(bundled.contains(".btn:disabled,.mini:disabled"))
    }

    @Test
    fun bundledScriptIncludesAllAppCommandShortcutsInTerminal() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val bundled = app.assets.open("smb_script.sh").bufferedReader().use { it.readText() }
        val buttonsStart = bundled.indexOf("BUTTONS = [")
        assertTrue("Expected BUTTONS list in bundled smb_script.sh", buttonsStart >= 0)
        val buttonsEnd = bundled.indexOf("\n]", startIndex = buttonsStart)
        assertTrue("Expected end of BUTTONS list", buttonsEnd > buttonsStart)
        val buttonsBlock = bundled.substring(buttonsStart, buttonsEnd)

        val requiredIds = listOf(
            "start", "restart", "stop",
            "restart-smb", "smb-stop", "restart-web", "web-stop", "restart-admin", "admin-stop",
            "status", "test", "doctor", "who", "users", "conf", "version",
            "autostart", "autostart-on", "autostart-off",
            "logs", "logs-web", "logs-admin", "logs-install",
            "webupdate", "movies-setup", "movies-check", "movies-convert", "movies-status", "movies-stop",
            "wake-on", "wake-off", "wake-check",
            "storage", "ip", "battery", "id", "ports", "procs", "reboot", "poweroff",
        )
        requiredIds.forEach { id ->
            assertTrue("Expected Terminal shortcut '$id' in BUTTONS", buttonsBlock.contains("\"$id\""))
        }
    }

    @Test
    fun bundledScriptAndScreenAgentWireAllScrcpyConfigOptions() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val bundled = app.assets.open("smb_script.sh").bufferedReader().use { it.readText() }
        assertTrue(bundled.contains("stay_on_while_plugged_in"))
        assertTrue(bundled.contains("360p"))
        assertTrue(bundled.contains("['auto','h264','gpu','mjpeg']"))
        assertTrue(bundled.contains("neg_size"))
        assertTrue(bundled.contains("SCREEN_OFF="))
        assertTrue(bundled.contains("VIRTUAL_FALLBACK=1"))
        assertTrue(bundled.contains(".tapdot.hold"))
        assertEquals("360", com.example.data.model.MaxSize.P360.apiValue)
        assertEquals(
            com.example.remote.ScreenAgent.InputCmd.SetDisplay(2),
            com.example.remote.ScreenAgent.parseInputCommand("V 2"),
        )
    }

    @Test
    fun adminLoginCenteringAndActiveWakeLockParsingAreScopedProperly() {
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        val bundled = ctx.assets.open("smb_script.sh").bufferedReader().use { it.readText() }
        assertTrue(
            "Desktop sidebar offset must be scoped to body.has-nav so login/pick/edit stay centered",
            bundled.contains("body.has-nav .wrap{max-width:1180px;margin:0 auto 0 256px") &&
                bundled.contains("document.body.classList.toggle('has-nav',!S.pick&&!S.edit)"),
        )
        assertTrue(
            "wakelock_state must check both a30s_smb and rootsmb_server and parse active Wake Locks section",
            bundled.contains("def _active_power_wakelocks():") &&
                bundled.contains("\"a30s_smb\" in held_tokens or \"rootsmb_server\" in held_tokens") &&
                bundled.contains("\"_WAKE_LOCK\" in up and \"DISABLED\" not in up"),
        )
        assertTrue(
            "acts.wakelock must sync S.info.wake and warn when kernel wake lock is unavailable",
            bundled.contains("if(S.info)S.info.wake=r") &&
                bundled.contains("r.kernel_writable===false"),
        )
    }

    @Test
    fun toggleWakeLockReportsKernelUnavailableAndSyncsRemoteRelease() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val fakeEngine = FakeRootEngine().apply {
            simulateKernelUnavailable = true
        }
        val vm = MainViewModel.createForTest(app, fakeEngine)
        awaitState(advance = { advanceUntilIdle() }) { vm.uiState.value.savedScript.isNotEmpty() }
        vm.requestRootAndRefresh()
        awaitState(advance = { advanceUntilIdle() }) { vm.uiState.value.rootInfo.isGranted }

        vm.toggleWakeLock(true)
        awaitState(advance = { advanceUntilIdle() }) { !vm.uiState.value.isTogglingWakeLock && fakeEngine.wakeLockCalls.lastOrNull() == true }
        assertFalse("Kernel must NOT falsely report held when kernel=unavailable", vm.uiState.value.telemetry.wakeLockKernelHeld)
        assertTrue("Snackbar message should clearly mention kernel sysfs unavailable", (vm.uiState.value.snackbarMessage ?: "").contains("unavailable", ignoreCase = true))

        // Simulate admin page releasing wake lock via wakelock.want with a newer timestamp.
        fakeEngine.simulatedWakeLockWant = "0 ${System.currentTimeMillis() + 60_000L}"
        vm.refreshTelemetry()
        awaitState(advance = { advanceUntilIdle() }) { !vm.uiState.value.isRefreshingTelemetry }
        assertFalse("APK appWakeLockHeld must drop to false after remote admin release", vm.uiState.value.appWakeLockHeld)
        assertTrue("Keep-alive service wake lock must be suppressed after remote release", com.example.service.RootSmbKeepAliveService.wakeLockSuppressed)
        com.example.service.RootSmbKeepAliveService.stopKeepAlive(app)
    }

    @Test
    fun explicitStartStopStreamAndTouchStreamingOptimizationsAreWired() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val bundled = app.assets.open("smb_script.sh").bufferedReader().use { it.readText() }
        // Explicit start/stop stream: stopped by default, never auto-starts on unlock/config change while stopped
        assertTrue(bundled.contains("paused:true,fit:true,full:false,hasFrame:false"))
        assertTrue(bundled.contains("if(!wasUnlocked&&r.unlocked){c.paused=true;c.hasFrame=false}"))
        assertTrue(bundled.contains("if(restart&&!c.paused)syncStreamSrc(true)"))
        assertTrue(bundled.contains("Start Stream") && bundled.contains("Stop Stream"))
        assertTrue(bundled.contains("data-lbl=short"))
        // Touch & streaming pipeline optimizations
        assertTrue(bundled.contains("getContext('2d',{alpha:false})"))
        assertFalse(bundled.contains("desynchronized:true"))
        assertTrue(bundled.contains("premultiplyAlpha:'none',colorSpaceConversion:'none'"))
        assertTrue(bundled.contains("let cachedRects=null;"))
        assertTrue(bundled.contains("translate3d("))
        assertTrue(bundled.contains("os.write(proc.stdin.fileno(), payload)"))
        assertTrue(bundled.contains("mediaBuf.subarray(off,mdatOff+sz2)"))
        assertTrue(bundled.contains("const EMPTY_U8=new Uint8Array(0);"))
        // Native fast parseInputCommand hot path preserves exact behavior
        assertEquals(
            com.example.remote.ScreenAgent.InputCmd.Move(123.5f, 456.25f),
            com.example.remote.ScreenAgent.parseInputCommand("M 123.5 456.25"),
        )
        assertEquals(
            com.example.remote.ScreenAgent.InputCmd.Down(10f, 20f),
            com.example.remote.ScreenAgent.parseInputCommand("D 10 20"),
        )
        assertEquals(
            com.example.remote.ScreenAgent.InputCmd.Up(99f, 88f),
            com.example.remote.ScreenAgent.parseInputCommand("U 99 88"),
        )
    }

    @Test
    fun publicDefaultsAndNoPrivateInfoRemain() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val bundled = app.assets.open("smb_script.sh").bufferedReader().use { it.readText() }
        val manifest = java.io.File("src/main/AndroidManifest.xml").takeIf { it.exists() }?.readText()
            ?: java.io.File("app/src/main/AndroidManifest.xml").readText()

        val defaultCfg = ScriptConfig()
        assertEquals("admin", defaultCfg.smbUser)
        assertEquals("admin123", defaultCfg.smbPass)
        assertEquals("RootSMB", defaultCfg.serverName)
        assertEquals("storage", defaultCfg.shareName)
        assertEquals("RootSMB", defaultCfg.webTitle)
        assertEquals("v64", RootInfo.BUNDLED_SCRIPT_VERSION)
        assertEquals(6400, RootInfo.BUNDLED_SCRIPT_REV)

        val parsedEmpty = ScriptParser.parseConfig("#!/usr/bin/env bash\n")
        assertEquals("admin", parsedEmpty.smbUser)
        assertEquals("admin123", parsedEmpty.smbPass)
        assertEquals("RootSMB", parsedEmpty.serverName)
        assertEquals("storage", parsedEmpty.shareName)
        assertEquals("RootSMB", parsedEmpty.webTitle)

        assertTrue(bundled.contains("SMB_USER=\"admin\""))
        assertTrue(bundled.contains("SMB_PASS=\"admin123\""))
        assertTrue(bundled.contains("SERVER_NAME=\"RootSMB\""))
        assertTrue(bundled.contains("SHARE_NAME=\"storage\""))
        assertTrue(bundled.contains("WEB_TITLE=\"RootSMB\""))
        assertTrue(bundled.contains("expand-notifications"))
        assertTrue(bundled.contains("def is_default_creds(c):"))
        assertTrue(bundled.contains("\"default_creds\": is_default_creds(c)"))
        assertTrue(bundled.contains("rootsmb-activity-log.txt"))
        assertTrue(manifest.contains("android:allowBackup=\"false\""))

        assertFalse(bundled.contains("Tony"))
        assertFalse(bundled.contains("Tony_2009"))
        assertFalse(bundled.contains("192.168.1.20"))
        assertFalse(bundled.contains("SM-A307FN"))
        assertFalse(bundled.contains("a30s-activity-log.txt"))
    }

    @Test
    fun scriptRepositoryUpgradePreservesSavedCredentialsIncludingEscapedChars() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val repo = ScriptRepository(app)
        val savedV40 = """
            #!/usr/bin/env bash
            # A30s file server manager (v40) -- Standalone Alpine + Termux
            # smb-rev: 4000
            SMB_USER="SavedOwner"
            SMB_PASS="My\${'$'}Pass\"123"
            SERVER_NAME="HomeNAS"
            SHARE_NAME="media"
            WEB_TITLE="MyNAS"
            WEB_PORT=8088
            case "$1" in
              start) echo "start" ;;
            esac
        """.trimIndent()
        repo.saveActiveScript(savedV40)
        app.getSharedPreferences("rootsmb_prefs", android.content.Context.MODE_PRIVATE)
            .edit().putInt("bundled_script_version", 4000).commit()

        val upgraded = repo.loadOrSeedActiveScript()
        assertTrue(upgraded.contains("# smb-rev: 6400"))
        val parsed = ScriptParser.parseConfig(upgraded)
        assertEquals("SavedOwner", parsed.smbUser)
        assertEquals("My\$Pass\"123", parsed.smbPass)
        assertEquals("HomeNAS", parsed.serverName)
        assertEquals("media", parsed.shareName)
        assertEquals("MyNAS", parsed.webTitle)
        assertEquals("8088", parsed.webPort)
        assertFalse(upgraded.contains("SMB_USER=\"admin\""))
        assertFalse(upgraded.contains("SMB_PASS=\"admin123\""))

        val app2 = ApplicationProvider.getApplicationContext<Application>()
        val bundled = app2.assets.open("smb_script.sh").bufferedReader().use { it.readText() }
        assertTrue(bundled.contains("saved_user = \"\""))
        assertTrue(bundled.contains("init_user = saved_user or opt(a, \"--user\")"))
        assertTrue(bundled.contains("init_pw = saved_pw or pw"))
    }

    @Test
    fun extraUsersMultiBackendSyncPresentInBundledScript() {
        val script = File("src/main/assets/smb_script.sh").readText(Charsets.UTF_8)
        val required = listOf(
            "QB_WEBPW",
            "def _save_extra_webpw(",
            "def _get_extra_webpw(",
            "def _del_extra_webpw(",
            "def _effective_root(",
            "def _qb_find(",
            "def ms_boot(",
            "def ms_reload(",
            "def ms_apply(",
            "def ms_remove(",
            "def ms_set_main(",
            "fb_api.json",
            "elif cmd == \"users-json\":",
            "elif cmd == \"user-toggle\":",
            "elif cmd == \"user-ls\":",
            "elif cmd == \"web-sync\" and fb_backend() == \"miniserve\":",
            "elif cmd == \"web-sync\" and fb_backend() == \"quantum\":",
            "if self.path == \"/api/web-sync\":",
            "ms_reload([], force=True)",
            "function pwStrength(",
        )
        required.forEach { marker ->
            assertTrue("Expected smb_script.sh to contain '$marker'", script.contains(marker))
        }
        assertFalse(
            "Miniserve red unavailable banner should be replaced with calm info notice",
            script.contains("Web page logins unavailable"),
        )
        assertTrue("Long user mutation timeout (90s) must be set", script.contains("isLong?90000:22000"))
        assertTrue("AbortError must be converted to a clear user-facing message", script.contains("Request took too long"))
        assertTrue("Backdrop must use fixed GPU-composited body::before layer", script.contains("body::before{content:\"\";position:fixed;inset:0;z-index:-1"))
        assertFalse("Avoid background-attachment:fixed scroll lag", script.contains("background-attachment:fixed"))
        assertTrue("Status dot pulse must use GPU transform/opacity animation", script.contains("@keyframes dotPing"))
        assertFalse("Avoid box-shadow pulseGlow repaint loop", script.contains("@keyframes pulseGlow"))
        assertTrue("Background poll must diff signature via S._lastAll", script.contains("sig===S._lastAll"))
        assertTrue("Delete button should show Deleting... busy state", script.contains("Deleting..."))
        assertTrue("Connected tab should provide manual refresh", script.contains("data-act=connref"))
    }

    @Test
    fun extraUsersViewModelCrudValidationAndSync() = runTest(testDispatcher) {
        val fake = FakeRootEngine()
        val vm = MainViewModel.createForTest(ApplicationProvider.getApplicationContext<Application>(), fake)
        advanceUntilIdle()

        vm.requestRootAndRefresh()
        advanceUntilIdle()

        vm.selectTab(com.example.data.model.AppTab.USERS)
        advanceUntilIdle()
        assertEquals(2, fake.listUsersCallCount)
        assertEquals("quantum", vm.uiState.value.extraUsers.webBackend)

        var validationErr: String? = null
        vm.saveExtraUser(
            UserSaveRequest(
                name = "bad user!",
                password = "12",
                folders = emptyList(),
                webMode = WebAccessMode.AUTO,
                isNew = true,
            )
        ) { validationErr = it }
        advanceUntilIdle()
        assertNotNull(validationErr)
        assertTrue(fake.savedUserRequests.isEmpty())

        var createErr: String? = "unset"
        vm.saveExtraUser(
            UserSaveRequest(
                name = "guest",
                password = "Password9",
                folders = listOf(ExtraUserFolder("/storage/emulated/0/Download", rw = true)),
                webMode = WebAccessMode.RW,
                isNew = true,
            )
        ) { createErr = it }
        advanceUntilIdle()
        assertNull(createErr)
        assertTrue(vm.uiState.value.extraUsers.users.any { it.name == "guest" && it.webMode == WebAccessMode.RW })

        vm.toggleExtraUser("guest", disabled = true)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.extraUsers.users.first { it.name == "guest" }.disabled)

        vm.browseFolders("/storage/emulated/0")
        advanceUntilIdle()
        assertEquals(listOf("DCIM", "Download"), vm.uiState.value.folderListing.dirs)

        vm.syncExtraUsersWeb()
        advanceUntilIdle()
        assertEquals(1, fake.syncWebCallCount)

        vm.requestDeleteExtraUser("guest")
        val pending = vm.uiState.value.pendingConfirmation
        assertNotNull(pending)
        pending!!.onConfirm()
        advanceUntilIdle()
        assertTrue(vm.uiState.value.extraUsers.users.none { it.name == "guest" })
    }

    @Test
    fun appearanceCustomizationPersistsAndSyncsDarkTheme() = runTest {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val repo = ScriptRepository(app)
        val custom = com.example.ui.theme.AppAppearance(
            themeMode = com.example.ui.theme.AppThemeMode.AMOLED,
            accent = com.example.ui.theme.AccentPalette.CRIMSON,
            backdropStyle = com.example.ui.theme.BackdropStyle.FLAT,
            cornerStyle = com.example.ui.theme.CornerStyle.SHARP,
            cardStyle = com.example.ui.theme.CardStyle.OUTLINED,
            density = com.example.ui.theme.LayoutDensity.COMPACT,
            reducedMotion = true,
        )
        repo.appearance = custom
        assertEquals(custom, repo.appearance)
        assertTrue(repo.darkTheme)

        val repoReloaded = ScriptRepository(app)
        assertEquals(custom, repoReloaded.appearance)

        val vm = MainViewModel.createForTest(app, FakeRootEngine())
        awaitState(advance = { advanceUntilIdle() }) { vm.uiState.value.savedScript.isNotEmpty() }
        assertEquals(custom, vm.uiState.value.appearance)
        assertTrue(vm.uiState.value.darkTheme)

        vm.openAppearanceSheet(true)
        assertTrue(vm.uiState.value.showAppearanceSheet)

        vm.updateAppearance {
            it.copy(
                themeMode = com.example.ui.theme.AppThemeMode.LIGHT,
                accent = com.example.ui.theme.AccentPalette.SAPPHIRE,
            )
        }
        assertEquals(com.example.ui.theme.AppThemeMode.LIGHT, vm.uiState.value.appearance.themeMode)
        assertEquals(com.example.ui.theme.AccentPalette.SAPPHIRE, vm.uiState.value.appearance.accent)
        assertFalse(vm.uiState.value.darkTheme)
        assertFalse(repoReloaded.darkTheme)

        vm.toggleTheme()
        assertTrue(vm.uiState.value.darkTheme)
        assertEquals(com.example.ui.theme.AppThemeMode.DARK, vm.uiState.value.appearance.themeMode)

        vm.resetAppearance()
        assertEquals(com.example.ui.theme.AppAppearance(), vm.uiState.value.appearance)
        assertEquals(com.example.ui.theme.AppAppearance(), repoReloaded.appearance)
        assertTrue(vm.uiState.value.darkTheme)

        vm.openAppearanceSheet(false)
        assertFalse(vm.uiState.value.showAppearanceSheet)
    }

    @Test
    fun adminConsoleV60CustomizationAndBugFixInvariants() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val bundled = app.assets.open("smb_script.sh").bufferedReader().use { it.readText() }

        assertTrue(bundled.contains("# smb-rev: 6400"))
        assertTrue(bundled.contains("data-theme=amoled"))
        assertTrue(bundled.contains("data-accent=red"))
        assertTrue(bundled.contains("a30s_bg"))
        assertTrue(bundled.contains("a30s_card"))
        assertTrue(bundled.contains("a30s_radius"))
        assertTrue(bundled.contains("a30s_density"))
        assertTrue(bundled.contains("a30s_font"))
        assertTrue(bundled.contains("a30s_motion"))
        assertTrue(bundled.contains("a30s_poll"))
        assertTrue(bundled.contains("a30s_start_tab"))
        assertTrue(bundled.contains("customCardHtml"))
        assertTrue(bundled.contains("prefreset"))
        assertTrue(bundled.contains("data-act=custom"))
        assertTrue(bundled.contains("ProcessLookupError"))
        assertTrue(bundled.contains("if n < 0 or n > 100000"))
        assertTrue(bundled.contains("body.has-nav .wrap{max-width:1180px;margin:0 auto 0 256px"))
        assertTrue(bundled.contains("isLong?90000:22000"))
        assertTrue(bundled.contains("Request took too long"))
        assertTrue(bundled.contains("sig===S._lastAll"))
        assertTrue(bundled.contains("Deleting..."))
        assertTrue(bundled.contains("data-act=connref"))
        assertTrue(bundled.contains("const contentRect="))
        assertTrue(bundled.contains("body::before"))

        assertFalse(bundled.contains("background-attachment:fixed"))
        assertFalse(bundled.contains("pulseGlow"))
        assertFalse(bundled.contains("desynchronized:true"))
        assertFalse(bundled.contains("Web page logins unavailable"))
    }

    @Test
    fun moviesHlsAndMaxQualityV61Invariants() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val bundled = app.assets.open("smb_script.sh").bufferedReader().use { it.readText() }

        // HLS segmented playlist + orphan fMP4 + high-quality encoding invariants
        assertTrue(bundled.contains("HLS_EXT = (\".m3u8\", \".m3u\")"))
        assertTrue(bundled.contains("def mv_hls_inspect(path, _seen=None):"))
        assertTrue(bundled.contains("def _mv_is_orphan_fmp4_dir(dirpath, files=None):"))
        assertTrue(bundled.contains("def mv_web_path(src):"))
        assertTrue(bundled.contains("\"-allowed_extensions\", \"ALL\""))
        assertTrue(bundled.contains("crf = \"16\" if q == \"highest\" else \"19\""))
        assertTrue(bundled.contains("abps = \"320k\" if q == \"highest\" else \"256k\""))
        assertTrue(bundled.contains("lvl = \"5.2\" if"))
        assertTrue(bundled.contains("yadif=0:-1:0"))
        assertTrue(bundled.contains("zscale=t=linear"))
        assertTrue(bundled.contains("a30s_mv_quality"))
        assertTrue(bundled.contains("data-act=mvqual"))
        assertTrue(bundled.contains("if(S.tab==='conn')await loadConn(false);else if(S.tab==='status')await loadStatus(false)"))
        // Never force-downscale 4K/original resolution videos to 1080p
        assertFalse(bundled.contains("scale=-2:1080"))

        // Quantum startup crash fix: never cap RLIMIT_FSIZE to 8MB in web terminal wrappers; unlimit in chroot & python
        assertFalse(bundled.contains("ulimit -f 16384"))
        assertTrue(bundled.contains("ulimit -f unlimited"))
        assertTrue(bundled.contains("def _unlimit_fsize():"))
        assertFalse(bundled.contains("preexec_fn=_unlimit_fsize"))
        assertTrue(bundled.contains("chmod 1777"))
        assertTrue(bundled.contains("methods:\", \"    password:"))
        assertTrue(bundled.contains("minLength: 4"))
        assertTrue(bundled.contains("adminUsername: %s"))
        assertTrue(bundled.contains("adminPassword: %s"))
        assertTrue(bundled.contains("speed_test_"))
        assertTrue(bundled.contains("if kind == \"none\":\n        fb_remove_rest(name)"))
        assertTrue(bundled.contains("if be in (\"filebrowser\", \"quantum\", \"miniserve\"):"))
        assertTrue(bundled.contains("if fb_backend() in (\"filebrowser\", \"quantum\", \"miniserve\"):"))
        assertTrue(bundled.contains("not hls.get(\"byterange\") and not hls.get(\"discontinuity\")"))

        // v62 upload, classic File Browser & miniserve multi-user login fixes
        assertTrue(bundled.contains("if st in (401, 403) and retry:"))
        assertTrue(bundled.contains("if \"unknown flag\" not in (out + \"\\n\" + out2):"))
        assertTrue(bundled.contains("def ms_detect_caps(s):"))
        assertTrue(bundled.contains("def ms_format_auth(user, pw, use_sha256=True):"))
        assertTrue(bundled.contains("\"--upload-files\", \"--\""))
        assertTrue(bundled.contains("if [ \"\$be\" = miniserve ]; then"))
        assertTrue(bundled.contains("data-act=webenable"))
        assertTrue(bundled.contains("if [ \$sec_bad -ne 0 ]; then"))
        assertTrue(bundled.contains("scopes.append({\"name\": n, \"scope\": \"/\", \"permissions\": dict(qb_scope_perms(k), configured=True)})"))
        assertTrue(bundled.contains("upw = _get_extra_webpw(name)"))

        // Patch marker parsing & upgrade drift detection for v64 scripts
        assertEquals(RootInfo.BUNDLED_SCRIPT_PATCH, RootInfo.parseScriptPatch(bundled))
        val oldV63Info = RootInfo(
            status = RootStatus.GRANTED,
            termuxScriptInstalled = true,
            termuxScriptVersion = "v63",
            termuxScriptRev = 6300,
            termuxScriptPatch = 0,
        )
        assertTrue(oldV63Info.isTermuxOutdated)
        val unpatchedInfo = oldV63Info.copy(
            termuxScriptVersion = "v64",
            termuxScriptRev = 6400,
            termuxScriptPatch = -1,
        )
        assertTrue(unpatchedInfo.isTermuxOutdated)
        val currentInfo = unpatchedInfo.copy(termuxScriptPatch = RootInfo.BUNDLED_SCRIPT_PATCH)
        assertFalse(currentInfo.isTermuxOutdated)

        // v64 online subtitles (exact basename sidecars, default auto-load, fix-names, lossless embed, Quantum level 2 + ffmpegPath, NO admin video player)
        assertTrue(bundled.contains("def subs_search_subdl("))
        assertTrue(bundled.contains("def subs_search_os("))
        assertTrue(bundled.contains("def subs_movie_hash("))
        assertTrue(bundled.contains("def subs_decode_bytes("))
        assertTrue(bundled.contains("def subs_extract_from_zip("))
        assertTrue(bundled.contains("def subs_exact_stem("))
        assertTrue(bundled.contains("def subs_save_pair("))
        assertTrue(bundled.contains("def subs_set_default("))
        assertTrue(bundled.contains("def subs_fix_names("))
        assertTrue(bundled.contains("def subs_embed_to_video("))
        assertTrue(bundled.contains("def qb_ffmpeg_dir("))
        assertTrue(bundled.contains("def api_subs_search("))
        assertTrue(bundled.contains("def api_subs_download("))
        assertTrue(bundled.contains("def api_subs_set_default("))
        assertTrue(bundled.contains("def api_subs_fix_names("))
        assertTrue(bundled.contains("def api_subs_embed("))
        assertTrue(bundled.contains("def api_subs_quantum_restart("))
        assertTrue(bundled.contains("extractEmbeddedSubtitles: true"))
        assertTrue(bundled.contains("ffmpegPath: %s"))
        assertTrue(bundled.contains("\"/api/subs/config\""))
        assertTrue(bundled.contains("\"/api/subs/list\""))
        assertTrue(bundled.contains("\"/api/subs/search\""))
        assertTrue(bundled.contains("\"/api/subs/download\""))
        assertTrue(bundled.contains("\"/api/subs/delete\""))
        assertTrue(bundled.contains("\"/api/subs/set-default\""))
        assertTrue(bundled.contains("\"/api/subs/fix-names\""))
        assertTrue(bundled.contains("\"/api/subs/embed\""))
        assertTrue(bundled.contains("\"/api/subs/quantum-restart\""))
        assertTrue(bundled.contains("cp1256"))
        assertTrue(bundled.contains("mode=0o600"))
        assertFalse(bundled.contains("/api/subs/stream"))
        assertFalse(bundled.contains("/api/subs/track"))
        assertFalse(bundled.contains("subSearchPlayer"))

        val chrootWrapper = LibsuRootEngine.buildChrootWrapperScript(
            termuxPrefix = "/data/local/rootsmb/usr",
            runtimeRoot = "/data/local/rootsmb",
            rootfs = "/data/local/rootsmb/rootfs",
            homeDir = "/data/local/rootsmb/home",
        )
        assertTrue(chrootWrapper.contains("ulimit -f unlimited"))
    }

    private data class RecordedCall(
        val command: String,
        val useTermuxEnv: Boolean,
    )

    private class FakeRootEngine : RootEngine {
        val executedCalls = mutableListOf<RecordedCall>()
        val wakeLockCalls = mutableListOf<Boolean>()
        val adbTcpCalls = mutableListOf<Boolean>()
        val syncedScreenConfigs = mutableListOf<ScreenConfig>()
        val syncedApplySysFlags = mutableListOf<Boolean>()
        val capturedItems = mutableListOf<CaptureItem>()
        val bootstrapCalls = mutableListOf<Pair<String, String>>()
        val syncAutostartCalls = mutableListOf<Boolean>()
        var lastDeployedScriptContent: String? = null
        var deployFailureOverride: Throwable? = null
        var reportedTermuxRev: Int = RootInfo.BUNDLED_SCRIPT_REV
        var reportedTermuxPatch: Int = RootInfo.BUNDLED_SCRIPT_PATCH
        var throwOnPostDeployProbe: Boolean = false
        var throwAlwaysOnProbe: Boolean = false
        var standaloneReadySimulated: Boolean = true
        var cancelResultOverride: Boolean = true
        var cancelCallCount: Int = 0
        var blockGate: kotlinx.coroutines.CompletableDeferred<Unit>? = null
        private var wakeLockSimulatedHeld = false
        var simulateKernelUnavailable = false
        var simulatedWakeLockWant = ""
        private var adbTcpSimulatedUp = true

        override suspend fun requestRootAndProbe(termuxPrefix: String, forceRetry: Boolean): RootInfo {
            if (throwAlwaysOnProbe || (throwOnPostDeployProbe && lastDeployedScriptContent != null)) {
                throw RuntimeException("Simulated probe failure")
            }
            val isStandalone = termuxPrefix.trimEnd('/') != ScriptRepository.LEGACY_TERMUX_PREFIX
            return RootInfo(
                status = RootStatus.GRANTED,
                uidLine = "uid=0(root)",
                suManager = "Magisk (28.0)",
                selinux = "Enforcing",
                runtimeMode = if (isStandalone) RuntimeMode.STANDALONE else RuntimeMode.TERMUX,
                termuxInstalled = if (isStandalone) standaloneReadySimulated else true,
                termuxBashAvailable = if (isStandalone) standaloneReadySimulated else true,
                standalonePackagesReady = if (isStandalone) standaloneReadySimulated else false,
                ffmpegInstalled = true,
                termuxScriptInstalled = if (isStandalone) standaloneReadySimulated else true,
                termuxScriptSizeBytes = 415_000L,
                termuxScriptVersion = "v64",
                termuxScriptRev = reportedTermuxRev,
                termuxScriptPatch = reportedTermuxPatch,
            )
        }

        override suspend fun checkScriptSyntax(scriptFile: File, termuxPrefix: String): Pair<Boolean, String> =
            true to "Syntax check passed (exit 0)."

        override suspend fun deployScriptToTermux(scriptFile: File, termuxPrefix: String): Result<String> {
            deployFailureOverride?.let { return Result.failure(it) }
            lastDeployedScriptContent = runCatching { scriptFile.readText(Charsets.UTF_8) }.getOrNull()
            return Result.success("Deployed [rev ${RootInfo.BUNDLED_SCRIPT_REV}]")
        }

        override suspend fun pullScriptFromTermux(termuxPrefix: String): Result<String> =
            Result.success(
                """
                #!/data/data/com.termux/files/usr/bin/bash
                SMB_USER="admin"
                SMB_PASS="admin123"
                case "$1" in
                  admin) echo "Admin" ;;
                esac
                """.trimIndent()
            )

        override suspend fun executeCommandStreaming(
            command: String,
            termuxPrefix: String,
            jobScriptFile: File,
            pidFilePath: String,
            useTermuxEnv: Boolean,
            onLine: (LogStream, String) -> Unit,
        ): ExecutionResult {
            executedCalls.add(RecordedCall(command, useTermuxEnv))
            blockGate?.await()
            if (command == "id") {
                onLine(LogStream.STDOUT, "uid=0(root) gid=0(root)")
                return ExecutionResult(exitCode = 0, wasCancelled = false, stdoutCount = 1, stderrCount = 0)
            }
            onLine(LogStream.STDOUT, "Admin panel restarted on :8081")
            onLine(LogStream.STDERR, "stderr check line")
            return ExecutionResult(exitCode = 0, wasCancelled = false, stdoutCount = 1, stderrCount = 1)
        }

        override suspend fun cancelRunningProcess(pidFilePath: String): Boolean {
            cancelCallCount++
            return cancelResultOverride
        }

        override suspend fun probeTelemetry(config: ScriptConfig, termuxPrefix: String): DeviceTelemetry =
            DeviceTelemetry(
                ipAddress = "192.0.2.42",
                activeSmbPort = 8445,
                wakeLockHeld = wakeLockSimulatedHeld,
                wakeLockKernelHeld = wakeLockSimulatedHeld,
                wakeLockKernelWritable = !simulateKernelUnavailable,
                wakeLockWant = simulatedWakeLockWant,
                androidModel = "AndroidDevice",
                androidRelease = "11",
                androidSdk = 30,
                lastUpdatedMs = 1L,
            )

        override suspend fun setWakeLock(enable: Boolean, termuxPrefix: String): Result<String> {
            wakeLockCalls.add(enable)
            if (simulateKernelUnavailable && enable) {
                wakeLockSimulatedHeld = false
                return Result.success("kernel=unavailable")
            }
            wakeLockSimulatedHeld = enable
            return Result.success(if (enable) "kernel=held" else "kernel=released")
        }

        override suspend fun syncScreenConfig(
            config: ScreenConfig,
            termuxPrefix: String,
            applySystemToggles: Boolean,
        ): Result<String> {
            syncedScreenConfigs.add(config)
            syncedApplySysFlags.add(applySystemToggles)
            return Result.success("synced")
        }

        override suspend fun captureScreenSnapshot(): Result<String> {
            val item = CaptureItem(
                name = "shot_001.png",
                path = "/data/user/0/com.termux/files/home/.smb_admin/captures/shot_001.png",
                sizeBytes = 64_000L,
                modifiedSec = 1000L,
                isVideo = false,
            )
            capturedItems.add(0, item)
            return Result.success(item.path)
        }

        override suspend fun recordScreenClip(
            seconds: Int,
            config: ScreenConfig,
        ): Result<String> {
            val item = CaptureItem(
                name = "clip_001.mp4",
                path = "/data/user/0/com.termux/files/home/.smb_admin/captures/clip_001.mp4",
                sizeBytes = 512_000L,
                modifiedSec = 2000L,
                isVideo = true,
            )
            capturedItems.add(0, item)
            return Result.success(item.path)
        }

        override suspend fun listScreenCaptures(termuxPrefix: String): List<CaptureItem> =
            capturedItems.toList()

        override suspend fun deleteScreenCapture(path: String): Result<Unit> {
            capturedItems.removeAll { it.path == path || it.name == path }
            return Result.success(Unit)
        }

        override suspend fun probeMirrorDiagnostics(termuxPrefix: String, apkPath: String): MirrorDiagnostics =
            MirrorDiagnostics(
                checkedAtMs = 1234L,
                agentReachable = true,
                abi = "arm64-v8a",
                scApiAvailable = true,
                dmApiAvailable = true,
                encoders = listOf(
                    EncoderProbeItem("OMX.vendor.avc.encoder", hardware = true),
                    EncoderProbeItem("c2.android.avc.encoder", hardware = false),
                ),
                adbTcpListening = adbTcpSimulatedUp,
                ffmpegInstalled = true,
            )

        override suspend fun setAdbTcpEnabled(enable: Boolean, port: Int): Result<Boolean> {
            adbTcpCalls.add(enable)
            adbTcpSimulatedUp = enable
            return Result.success(enable)
        }

        override suspend fun bootstrapStandaloneRuntime(
            archiveFile: File,
            arch: String,
            termuxPrefix: String,
            onProgress: (String) -> Unit,
        ): Result<String> {
            onProgress("Extracting Alpine $arch…")
            bootstrapCalls.add(arch to termuxPrefix)
            standaloneReadySimulated = true
            return Result.success("Standalone runtime ready ($arch)")
        }

        override suspend fun syncBootAutostart(enable: Boolean, termuxPrefix: String): Result<Boolean> {
            syncAutostartCalls.add(enable)
            return Result.success(enable)
        }

        val simulatedUsers = mutableListOf<ExtraUserItem>()
        val savedUserRequests = mutableListOf<UserSaveRequest>()
        var simulatedWebBackend = "quantum"
        var listUsersCallCount = 0
        var syncWebCallCount = 0

        override suspend fun listExtraUsers(termuxPrefix: String): Result<ExtraUsersSnapshot> {
            listUsersCallCount++
            return Result.success(
                ExtraUsersSnapshot(
                    mainUser = "admin",
                    smbPort = 8445,
                    webPort = 8080,
                    webBackend = simulatedWebBackend,
                    internalPath = "/storage/emulated/0",
                    sdPaths = emptyList(),
                    users = simulatedUsers.toList(),
                )
            )
        }

        override suspend fun saveExtraUser(request: UserSaveRequest, termuxPrefix: String): Result<String> {
            request.validationError()?.let { return Result.failure(IllegalArgumentException(it)) }
            savedUserRequests.add(request)
            val existingIdx = simulatedUsers.indexOfFirst { it.name.equals(request.name, ignoreCase = true) }
            val item = ExtraUserItem(
                name = request.name,
                folders = request.folders,
                disabled = if (existingIdx >= 0) simulatedUsers[existingIdx].disabled else false,
                webMode = request.webMode,
                webKind = when (request.webMode) {
                    WebAccessMode.RW -> "rw"
                    WebAccessMode.RO -> "ro"
                    WebAccessMode.AUTO -> when {
                        request.folders.isEmpty() -> "none"
                        request.folders.all { it.rw } -> "rw"
                        else -> "ro"
                    }
                },
                webHasLogin = true,
                hasPassword = true,
            )
            if (existingIdx >= 0) simulatedUsers[existingIdx] = item else simulatedUsers.add(item)
            return Result.success("")
        }

        override suspend fun toggleExtraUser(name: String, disabled: Boolean, termuxPrefix: String): Result<String> {
            val idx = simulatedUsers.indexOfFirst { it.name.equals(name, ignoreCase = true) }
            if (idx < 0) return Result.failure(IllegalArgumentException("User not found"))
            simulatedUsers[idx] = simulatedUsers[idx].copy(disabled = disabled)
            return Result.success("")
        }

        override suspend fun deleteExtraUser(name: String, termuxPrefix: String): Result<String> {
            simulatedUsers.removeAll { it.name.equals(name, ignoreCase = true) }
            return Result.success("")
        }

        override suspend fun browseStorageFolders(path: String, termuxPrefix: String): Result<FolderListing> =
            Result.success(FolderListing(path = path, dirs = listOf("DCIM", "Download")))

        override suspend fun syncExtraUsersWeb(termuxPrefix: String): Result<String> {
            syncWebCallCount++
            return Result.success("-> web page logins synced for ${simulatedUsers.size} extra user(s).")
        }
    }
}
