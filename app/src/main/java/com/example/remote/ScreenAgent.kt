package com.example.remote

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.util.Base64
import android.util.Size
import android.view.Display
import android.view.InputDevice
import android.view.InputEvent
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.Surface
import java.io.BufferedOutputStream
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.FileDescriptor
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStreamReader
import java.lang.reflect.Method
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.system.exitProcess

/**
 * High-speed scrcpy-style wireless screen mirror & zero-overhead input daemon invoked via
 * `/system/bin/app_process` as root:
 *
 * Supported invocations:
 * - Mirror mode (flags):
 *   `CLASSPATH=<apk> /system/bin/app_process / com.example.remote.ScreenAgent
 *     --size <0|480|720|1080> --fps <15|30|60> --bitrate <bps>
 *     --codec <auto|h264|jpeg> --source <screen|virtual|camera>
 *     --bridge <auto|dm|sc|virtual> --jpgq <30..95> [--screen-off]`
 * - Mirror mode (legacy positional):
 *   `CLASSPATH=<apk> /system/bin/app_process / com.example.remote.ScreenAgent <maxShort> <jpgQ> <maxFps>`
 * - Input daemon mode:
 *   `CLASSPATH=<apk> /system/bin/app_process / com.example.remote.ScreenAgent --input`
 * - Device capability JSON query:
 *   `CLASSPATH=<apk> /system/bin/app_process / com.example.remote.ScreenAgent --info`
 *
 * Binary stdout protocols:
 * - RSM1 (12-byte header + JPEG frame):
 *     [4B "RSM1"][4B BE len][2B BE logicalW][2B BE logicalH][JPEG bytes]
 * - RSH1 (16-byte header + H.264 Annex-B NAL unit(s)):
 *     [4B "RSH1"][4B BE len][2B BE logicalW][2B BE logicalH][1B flags (1=config,2=key)][3B reserved][NAL bytes]
 */
object ScreenAgent {

    internal const val FRAME_MAGIC = "RSM1"
    internal const val H264_MAGIC = "RSH1"

    internal enum class MirrorSource { SCREEN, VIRTUAL, CAMERA }
    internal enum class MirrorCodec { AUTO, H264, JPEG }
    internal enum class StreamContainer { RSH1, FMP4 }
    internal enum class MirrorBridgePref { AUTO, DISPLAY_MANAGER, SURFACE_CONTROL, VIRTUAL }

    internal data class MirrorArgs(
        val maxShortSide: Int = 720, // 0 means Auto (clamped up to 1080)
        val jpegQuality: Int = 72,
        val maxFps: Int = 30,
        val bitrateBps: Int = 4_000_000,
        val codec: MirrorCodec = MirrorCodec.AUTO,
        val source: MirrorSource = MirrorSource.SCREEN,
        val container: StreamContainer = StreamContainer.RSH1,
        val bridge: MirrorBridgePref = MirrorBridgePref.AUTO,
        val screenOff: Boolean = false,
        val modeInfo: Boolean = false,
        val modeInput: Boolean = false,
    )

    internal fun parseArgs(args: Array<String>): MirrorArgs {
        if (args.firstOrNull() == "--input") return MirrorArgs(modeInput = true)
        if (args.firstOrNull() == "--info") return MirrorArgs(modeInfo = true)

        // Legacy positional invocation: <maxShort> <jpgQ> <maxFps>
        if (args.isNotEmpty() && !args[0].startsWith("--")) {
            val scale = args.getOrNull(0)?.toIntOrNull()?.coerceIn(240, 1440) ?: 720
            val jpgQ = args.getOrNull(1)?.toIntOrNull()?.coerceIn(30, 95) ?: 70
            val fps = args.getOrNull(2)?.toIntOrNull()?.coerceIn(5, 60) ?: 30
            return MirrorArgs(
                maxShortSide = scale,
                jpegQuality = jpgQ,
                maxFps = fps,
                bitrateBps = if (scale >= 720) 4_000_000 else 2_000_000,
                codec = MirrorCodec.JPEG,
                source = MirrorSource.SCREEN,
            )
        }

        var maxShort = 720
        var jpgQ = 72
        var fps = 30
        var bitrate = 4_000_000
        var codec = MirrorCodec.AUTO
        var source = MirrorSource.SCREEN
        var container = StreamContainer.RSH1
        var bridge = MirrorBridgePref.AUTO
        var screenOff = false

        var i = 0
        while (i < args.size) {
            when (args[i]) {
                "--size" -> {
                    val v = args.getOrNull(++i)?.lowercase() ?: "720"
                    maxShort = when (v) {
                        "auto", "0" -> 0
                        "1080", "1080p" -> 1080
                        "720", "720p" -> 720
                        "480", "480p" -> 480
                        "360", "360p" -> 360
                        else -> v.toIntOrNull()?.coerceIn(240, 1440) ?: 720
                    }
                }
                "--fps" -> {
                    fps = args.getOrNull(++i)?.toIntOrNull()?.coerceIn(5, 60) ?: 30
                }
                "--bitrate" -> {
                    val raw = args.getOrNull(++i)?.lowercase() ?: "4000000"
                    bitrate = when {
                        raw.endsWith("m") -> ((raw.dropLast(1).toDoubleOrNull() ?: 4.0) * 1_000_000).toInt()
                        else -> raw.toIntOrNull() ?: 4_000_000
                    }.coerceIn(500_000, 16_000_000)
                }
                "--jpgq" -> {
                    jpgQ = args.getOrNull(++i)?.toIntOrNull()?.coerceIn(30, 95) ?: 72
                }
                "--codec" -> {
                    codec = when (args.getOrNull(++i)?.lowercase()) {
                        "h264", "avc" -> MirrorCodec.H264
                        "jpeg", "gpu", "rsm1" -> MirrorCodec.JPEG
                        else -> MirrorCodec.AUTO
                    }
                }
                "--source" -> {
                    source = when (args.getOrNull(++i)?.lowercase()) {
                        "virtual", "virtual_screen" -> MirrorSource.VIRTUAL
                        "camera" -> MirrorSource.CAMERA
                        else -> MirrorSource.SCREEN
                    }
                }
                "--container" -> {
                    container = when (args.getOrNull(++i)?.lowercase()) {
                        "fmp4", "mp4", "mse" -> StreamContainer.FMP4
                        else -> StreamContainer.RSH1
                    }
                }
                "--bridge" -> {
                    bridge = when (args.getOrNull(++i)?.lowercase()) {
                        "dm", "displaymanager", "display_manager" -> MirrorBridgePref.DISPLAY_MANAGER
                        "sc", "surfacecontrol", "surface_control" -> MirrorBridgePref.SURFACE_CONTROL
                        "virtual", "vd" -> MirrorBridgePref.VIRTUAL
                        else -> MirrorBridgePref.AUTO
                    }
                }
                "--screen-off" -> {
                    screenOff = true
                }
            }
            i++
        }
        return MirrorArgs(
            maxShortSide = maxShort,
            jpegQuality = jpgQ,
            maxFps = fps,
            bitrateBps = bitrate,
            codec = codec,
            source = source,
            container = container,
            bridge = bridge,
            screenOff = screenOff,
        )
    }

    internal fun encodeFrameHeader(jpegLen: Int, width: Int, height: Int): ByteArray =
        ByteArray(12).also { writeFrameHeader(it, jpegLen, width, height) }

    internal fun writeFrameHeader(dst: ByteArray, jpegLen: Int, width: Int, height: Int) {
        val w16 = width.coerceIn(1, 65535)
        val h16 = height.coerceIn(1, 65535)
        dst[0] = 0x52; dst[1] = 0x53; dst[2] = 0x4D; dst[3] = 0x31
        dst[4] = ((jpegLen ushr 24) and 0xFF).toByte()
        dst[5] = ((jpegLen ushr 16) and 0xFF).toByte()
        dst[6] = ((jpegLen ushr 8) and 0xFF).toByte()
        dst[7] = (jpegLen and 0xFF).toByte()
        dst[8] = ((w16 ushr 8) and 0xFF).toByte()
        dst[9] = (w16 and 0xFF).toByte()
        dst[10] = ((h16 ushr 8) and 0xFF).toByte()
        dst[11] = (h16 and 0xFF).toByte()
    }

    internal fun encodeH264Header(nalLen: Int, logicalW: Int, logicalH: Int, flags: Int): ByteArray =
        ByteArray(16).also { writeH264Header(it, nalLen, logicalW, logicalH, flags) }

    internal fun writeH264Header(dst: ByteArray, nalLen: Int, logicalW: Int, logicalH: Int, flags: Int) {
        val w16 = logicalW.coerceIn(1, 65535)
        val h16 = logicalH.coerceIn(1, 65535)
        dst[0] = 0x52; dst[1] = 0x53; dst[2] = 0x48; dst[3] = 0x31
        dst[4] = ((nalLen ushr 24) and 0xFF).toByte()
        dst[5] = ((nalLen ushr 16) and 0xFF).toByte()
        dst[6] = ((nalLen ushr 8) and 0xFF).toByte()
        dst[7] = (nalLen and 0xFF).toByte()
        dst[8] = ((w16 ushr 8) and 0xFF).toByte()
        dst[9] = (w16 and 0xFF).toByte()
        dst[10] = ((h16 ushr 8) and 0xFF).toByte()
        dst[11] = (h16 and 0xFF).toByte()
        dst[12] = (flags and 0xFF).toByte()
        dst[13] = 0; dst[14] = 0; dst[15] = 0
    }

    private val OK_BYTES = "OK\n".toByteArray(StandardCharsets.UTF_8)
    private val READY_BYTES = "READY\n".toByteArray(StandardCharsets.UTF_8)

    internal sealed class InputCmd {
        data class Down(val x: Float, val y: Float) : InputCmd()
        data class Move(val x: Float, val y: Float) : InputCmd()
        data class Up(val x: Float, val y: Float) : InputCmd()
        data class Tap(val x: Float, val y: Float) : InputCmd()
        data class Swipe(val x1: Float, val y1: Float, val x2: Float, val y2: Float, val durationMs: Int) : InputCmd()
        data class Key(val keyCode: Int) : InputCmd()
        data class Text(val value: String) : InputCmd()
        data class SetDisplay(val displayId: Int) : InputCmd()
        object Ping : InputCmd()
    }

    private data class DisplayMetricsInfo(
        val width: Int,
        val height: Int,
        val rotation: Int,
        val layerStack: Int,
    )

    private interface DisplayBridge {
        fun bridgeName(): String
        fun configureDisplay(surface: Surface, info: DisplayMetricsInfo, outW: Int, outH: Int)
        fun destroyDisplay()
    }

    private class SurfaceControlBridge : DisplayBridge {
        override fun bridgeName(): String = "SurfaceControl"
        private val scClass = Class.forName("android.view.SurfaceControl")
        private val mCreateDisplay: Method = runCatching {
            scClass.getMethod(
                "createDisplay",
                String::class.java,
                Boolean::class.javaPrimitiveType,
            )
        }.getOrElse { err ->
            throw UnsupportedOperationException(
                "SurfaceControl.createDisplay unavailable on API ${Build.VERSION.SDK_INT}",
                err,
            )
        }
        private val mDestroyDisplay: Method? = runCatching {
            scClass.getMethod("destroyDisplay", IBinder::class.java)
        }.getOrNull()

        private val mOpenTx: Method? = runCatching { scClass.getMethod("openTransaction") }.getOrNull()
        private val mCloseTx: Method? = runCatching { scClass.getMethod("closeTransaction") }.getOrNull()
        private val mSetSurfaceStatic: Method? = runCatching {
            scClass.getMethod("setDisplaySurface", IBinder::class.java, Surface::class.java)
        }.getOrNull()
        private val mSetProjectionStatic: Method? = runCatching {
            scClass.getMethod(
                "setDisplayProjection",
                IBinder::class.java,
                Int::class.javaPrimitiveType,
                Rect::class.java,
                Rect::class.java,
            )
        }.getOrNull()
        private val mSetLayerStackStatic: Method? = runCatching {
            scClass.getMethod("setDisplayLayerStack", IBinder::class.java, Int::class.javaPrimitiveType)
        }.getOrNull()

        private val txClass: Class<*>? = runCatching {
            Class.forName("android.view.SurfaceControl\$Transaction")
        }.getOrNull()
        private val txCtor = txClass?.let { runCatching { it.getDeclaredConstructor() }.getOrNull() }
        private val mTxSetSurface = txClass?.let {
            runCatching { it.getMethod("setDisplaySurface", IBinder::class.java, Surface::class.java) }.getOrNull()
        }
        private val mTxSetProjection = txClass?.let {
            runCatching {
                it.getMethod(
                    "setDisplayProjection",
                    IBinder::class.java,
                    Int::class.javaPrimitiveType,
                    Rect::class.java,
                    Rect::class.java,
                )
            }.getOrNull()
        }
        private val mTxSetLayerStack = txClass?.let {
            runCatching { it.getMethod("setDisplayLayerStack", IBinder::class.java, Int::class.javaPrimitiveType) }.getOrNull()
        }
        private val mTxApply = txClass?.let { runCatching { it.getMethod("apply") }.getOrNull() }

        private var token: IBinder?

        init {
            val hasStatic = mOpenTx != null && mCloseTx != null &&
                mSetSurfaceStatic != null && mSetProjectionStatic != null && mSetLayerStackStatic != null
            val hasTx = txCtor != null && mTxSetSurface != null &&
                mTxSetProjection != null && mTxSetLayerStack != null && mTxApply != null
            if (!hasStatic && !hasTx) {
                throw UnsupportedOperationException(
                    "SurfaceControl transaction APIs unavailable on API ${Build.VERSION.SDK_INT}"
                )
            }
            // Prefer non-secure first on some OEM Android 10/11 ROMs if secure fails, or secure first cleanly.
            token = try {
                mCreateDisplay.invoke(null, "rootsmb", true) as IBinder
            } catch (_: Throwable) {
                mCreateDisplay.invoke(null, "rootsmb", false) as IBinder
            }
        }

        override fun configureDisplay(surface: Surface, info: DisplayMetricsInfo, outW: Int, outH: Int) {
            val activeToken = token ?: error("Display destroyed")
            val srcRect = Rect(0, 0, info.width, info.height)
            val dstRect = Rect(0, 0, outW, outH)
            if (mOpenTx != null && mCloseTx != null &&
                mSetSurfaceStatic != null && mSetProjectionStatic != null && mSetLayerStackStatic != null
            ) {
                mOpenTx.invoke(null)
                try {
                    mSetSurfaceStatic.invoke(null, activeToken, surface)
                    mSetProjectionStatic.invoke(null, activeToken, Surface.ROTATION_0, srcRect, dstRect)
                    mSetLayerStackStatic.invoke(null, activeToken, info.layerStack)
                } finally {
                    mCloseTx.invoke(null)
                }
            } else {
                val tx = txCtor!!.newInstance()
                mTxSetSurface!!.invoke(tx, activeToken, surface)
                mTxSetProjection!!.invoke(tx, activeToken, Surface.ROTATION_0, srcRect, dstRect)
                mTxSetLayerStack!!.invoke(tx, activeToken, info.layerStack)
                mTxApply!!.invoke(tx)
            }
        }

        override fun destroyDisplay() {
            val activeToken = token ?: return
            token = null
            runCatching { mDestroyDisplay?.invoke(null, activeToken) }
        }
    }

    /**
     * DisplayManager.createVirtualDisplay bridge supporting both:
     * - autoMirror = true (mirrors the primary physical display on Android 10-15+)
     * - autoMirror = false (isolated Virtual Screen display with own content support)
     */
    private class DisplayManagerBridge(
        private val dpi: Int,
        private val isolatedVirtualScreen: Boolean = false,
    ) : DisplayBridge {
        override fun bridgeName(): String = if (isolatedVirtualScreen) "VirtualDisplay" else "DisplayManager"
        private val dm: DisplayManager =obtainSystemContext().getSystemService(DisplayManager::class.java)
            ?: error("DisplayManager service unavailable")
        private var vd: VirtualDisplay? = null

        override fun configureDisplay(surface: Surface, info: DisplayMetricsInfo, outW: Int, outH: Int) {
            val existing = vd
            if (existing != null) {
                existing.resize(outW, outH, dpi)
                existing.surface = surface
                return
            }
            val flagSets = if (isolatedVirtualScreen) {
                intArrayOf(
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_PUBLIC or
                        DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY or
                        DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_PUBLIC or DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_PUBLIC,
                    0,
                )
            } else {
                intArrayOf(
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_PUBLIC or DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_PUBLIC,
                    0,
                )
            }
            var created: VirtualDisplay? = null
            var lastErr: Throwable? = null

            val cfgBuilderClass = runCatching {
                Class.forName("android.hardware.display.VirtualDisplayConfig\$Builder")
            }.getOrNull()
            val cfgClass = runCatching {
                Class.forName("android.hardware.display.VirtualDisplayConfig")
            }.getOrNull()
            val mCreateWithConfig = if (cfgClass != null) {
                runCatching { DisplayManager::class.java.getMethod("createVirtualDisplay", cfgClass) }.getOrNull()
            } else null

            val displayName = if (isolatedVirtualScreen) "rootsmb-virtual" else "rootsmb"
            for (flags in flagSets) {
                if (cfgBuilderClass != null && mCreateWithConfig != null) {
                    val attempt = runCatching {
                        val b = cfgBuilderClass.getConstructor(
                            String::class.java,
                            Int::class.javaPrimitiveType,
                            Int::class.javaPrimitiveType,
                            Int::class.javaPrimitiveType,
                        ).newInstance(displayName, outW, outH, dpi)
                        cfgBuilderClass.getMethod("setSurface", Surface::class.java).invoke(b, surface)
                        if (flags != 0) {
                            cfgBuilderClass.getMethod("setFlags", Int::class.javaPrimitiveType).invoke(b, flags)
                        }
                        val cfgObj = cfgBuilderClass.getMethod("build").invoke(b)
                        mCreateWithConfig.invoke(dm, cfgObj) as? VirtualDisplay
                    }
                    attempt.onSuccess { if (it != null) created = it }
                    attempt.onFailure { lastErr = it }
                    if (created != null) break
                }

                @Suppress("DEPRECATION")
                val legacyAttempt = runCatching {
                    dm.createVirtualDisplay(displayName, outW, outH, dpi, surface, flags)
                }
                legacyAttempt.onSuccess { if (it != null) created = it }
                legacyAttempt.onFailure { lastErr = it }
                if (created != null) break
            }

            vd = created ?: throw UnsupportedOperationException(
                "DisplayManager.createVirtualDisplay denied on API ${Build.VERSION.SDK_INT}: " +
                    ((lastErr?.cause ?: lastErr)?.message ?: "null"),
                lastErr,
            )
            if (isolatedVirtualScreen) {
                runCatching {
                    val dispId = vd?.display?.displayId ?: -1
                    System.err.println("VIRTUAL_DISPLAY_ID=$dispId")
                }
            }
        }

        override fun destroyDisplay() {
            val active = vd ?: return
            vd = null
            runCatching { active.surface = null }
            runCatching { active.release() }
        }
    }

    /**
     * Android 12+ (API 31+) Camera2 source bridge routing physical camera preview straight to an
     * arbitrary encoder/ImageReader Surface cleanly.
     */
    @SuppressLint("MissingPermission")
    private class Camera2Bridge(
        private val outW: Int,
        private val outH: Int,
        private val targetFps: Int = 30,
    ) : DisplayBridge {
        override fun bridgeName(): String = "Camera2"
        private val ctx = obtainSystemContext()
        private val cm = ctx.getSystemService(CameraManager::class.java)
            ?: error("CameraManager unavailable")
        private val thread = HandlerThread("ScreenAgent-Camera").apply { start() }
        private val handler = Handler(thread.looper)
        private var device: CameraDevice? = null
        private var session: CameraCaptureSession? = null
        private var activeSurface: Surface? = null

        val chosenCameraSize: Pair<Int, Int>

        private val cameraId: String

        init {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                throw UnsupportedOperationException(
                    "CAMERA_REQUIRES_API_31: Camera streaming requires Android 12+ (API 31). Device is API ${Build.VERSION.SDK_INT}."
                )
            }
            val ids = cm.cameraIdList
            if (ids.isEmpty()) throw UnsupportedOperationException("No camera hardware available")
            cameraId = ids.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING) ==
                    CameraCharacteristics.LENS_FACING_BACK
            } ?: ids[0]

            val chars = cm.getCameraCharacteristics(cameraId)
            val map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            val choices = map?.getOutputSizes(Surface::class.java) ?: emptyArray()
            val best = pickBestCameraSize(choices, max(outW, outH))
            chosenCameraSize = best.width to best.height
        }

        private fun pickBestCameraSize(choices: Array<Size>, targetLong: Int): Size {
            if (choices.isEmpty()) return Size(1280, 720)
            val valid = choices.filter { it.width <= 1920 && it.height <= 1920 }
            val pool = valid.ifEmpty { choices.toList() }
            return pool.minByOrNull { abs(max(it.width, it.height) - targetLong) } ?: pool[0]
        }

        override fun configureDisplay(surface: Surface, info: DisplayMetricsInfo, outW: Int, outH: Int) {
            if (activeSurface === surface && device != null && session != null) return
            activeSurface = surface
            runCatching { session?.close() }
            session = null
            if (device == null) {
                val latch = CountDownLatch(1)
                val openErr = AtomicReference<Throwable?>(null)
                cm.openCamera(
                    cameraId,
                    object : CameraDevice.StateCallback() {
                        override fun onOpened(cam: CameraDevice) {
                            device = cam
                            latch.countDown()
                        }

                        override fun onDisconnected(cam: CameraDevice) {
                            runCatching { cam.close() }
                            if (device === cam) device = null
                            latch.countDown()
                        }

                        override fun onError(cam: CameraDevice, error: Int) {
                            openErr.compareAndSet(null, IllegalStateException("Camera open error $error"))
                            runCatching { cam.close() }
                            if (device === cam) device = null
                            latch.countDown()
                        }
                    },
                    handler,
                )
                latch.await(4, TimeUnit.SECONDS)
                openErr.get()?.let { throw it }
            }
            val cam = device ?: throw IllegalStateException("Camera device failed to open")
            val sessLatch = CountDownLatch(1)
            val sessErr = AtomicReference<Throwable?>(null)
            @Suppress("DEPRECATION")
            cam.createCaptureSession(
                listOf(surface),
                object : CameraCaptureSession.StateCallback() {
                    override fun onConfigured(s: CameraCaptureSession) {
                        session = s
                        runCatching {
                            val req = cam.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW)
                            req.addTarget(surface)
                            req.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO)
                            val fpsRanges = cm.getCameraCharacteristics(cameraId)
                                .get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES)
                            if (!fpsRanges.isNullOrEmpty()) {
                                val desired = targetFps.coerceIn(10, 60)
                                val bestRange = fpsRanges.minByOrNull { r ->
                                    val upperDiff = abs(r.upper - desired) * 4
                                    val spanDiff = abs(r.upper - r.lower)
                                    upperDiff + spanDiff
                                }
                                if (bestRange != null) {
                                    req.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, bestRange)
                                }
                            }
                            s.setRepeatingRequest(req.build(), null, handler)
                        }.onFailure { sessErr.compareAndSet(null, it) }
                        sessLatch.countDown()
                    }

                    override fun onConfigureFailed(s: CameraCaptureSession) {
                        sessErr.compareAndSet(null, IllegalStateException("Camera session configure failed"))
                        sessLatch.countDown()
                    }
                },
                handler,
            )
            sessLatch.await(4, TimeUnit.SECONDS)
            sessErr.get()?.let { throw it }
        }

        override fun destroyDisplay() {
            runCatching { session?.stopRepeating() }
            runCatching { session?.close() }
            session = null
            runCatching { device?.close() }
            device = null
            activeSurface = null
            runCatching { thread.quitSafely() }
        }
    }

    /**
     * Tier 1C: Android 14-15+ `android.window.ScreenCapture.captureDisplay` polling capture
     * + Android 10-13 `SurfaceControl.screenshot` initial snapshot fallback for frozen screens.
     */
    private class ScreenCaptureBridge(initialInfo: DisplayMetricsInfo) {
        private val screenCaptureClass: Class<*>? = runCatching { Class.forName("android.window.ScreenCapture") }.getOrNull()
        private val argsClass: Class<*>? = runCatching { Class.forName("android.window.ScreenCapture\$DisplayCaptureArgs") }.getOrNull()
        private val builderClass: Class<*>? = runCatching { Class.forName("android.window.ScreenCapture\$DisplayCaptureArgs\$Builder") }.getOrNull()
        private val builderCtor = builderClass?.let { runCatching { it.getConstructor(IBinder::class.java) }.getOrNull() }
        private val mCaptureDisplay1Arg: Method? = run {
            val sc = screenCaptureClass
            val ac = argsClass
            if (sc != null && ac != null) runCatching { sc.getMethod("captureDisplay", ac) }.getOrNull() else null
        }
        private val listenerBaseClass: Class<*>? = runCatching {
            Class.forName("android.window.ScreenCapture\$ScreenCaptureListener")
        }.getOrNull()
        private val mCaptureDisplay2Arg: Method? = run {
            val sc = screenCaptureClass
            val ac = argsClass
            val lc = listenerBaseClass
            if (sc != null && ac != null && lc != null) runCatching { sc.getMethod("captureDisplay", ac, lc) }.getOrNull() else null
        }
        private val mCreateSyncListener: Method? = screenCaptureClass?.let {
            runCatching { it.getMethod("createSyncCaptureListener") }.getOrNull()
        }
        private val syncListenerClass: Class<*>? = runCatching {
            Class.forName("android.window.ScreenCapture\$SynchronousScreenCaptureListener")
        }.getOrNull()
        private val mSyncGetBuffer: Method? = syncListenerClass?.let {
            runCatching { it.getMethod("getBuffer") }.getOrNull()
        }
        private val mBuild = builderClass?.let { runCatching { it.getMethod("build") }.getOrNull() }
        private val mSetSize = builderClass?.let {
            runCatching { it.getMethod("setSize", Int::class.javaPrimitiveType, Int::class.javaPrimitiveType) }.getOrNull()
        }
        private val mSetFrameScale = builderClass?.let {
            runCatching { it.getMethod("setFrameScale", Float::class.javaPrimitiveType, Float::class.javaPrimitiveType) }.getOrNull()
        }
        private val mAsBitmap: Method? = runCatching {
            Class.forName("android.window.ScreenCapture\$ScreenshotHardwareBuffer").getMethod("asBitmap")
        }.getOrNull() ?: runCatching {
            Class.forName("android.view.SurfaceControl\$ScreenshotHardwareBuffer").getMethod("asBitmap")
        }.getOrNull()

        // Android 10-13 SurfaceControl.screenshot / screenshotToBuffer legacy fallback for frozen initial frames
        private val scClass = runCatching { Class.forName("android.view.SurfaceControl") }.getOrNull()
        private val mLegacyScreenshot: Method? = scClass?.let {
            runCatching {
                it.getMethod("screenshot", Rect::class.java, Int::class.javaPrimitiveType, Int::class.javaPrimitiveType, Int::class.javaPrimitiveType)
            }.getOrNull()
        }
        private val mLegacyScreenshot2Arg: Method? = scClass?.let {
            runCatching {
                it.getMethod("screenshot", Int::class.javaPrimitiveType, Int::class.javaPrimitiveType)
            }.getOrNull()
        }

        private val displayToken: IBinder? = runCatching { resolvePrimaryDisplayToken() }.getOrNull()
        private val scalePaint = Paint(Paint.FILTER_BITMAP_FLAG)

        fun isAvailable(): Boolean =
            (displayToken != null && builderCtor != null && mBuild != null && mAsBitmap != null &&
                (mCaptureDisplay1Arg != null || (mCaptureDisplay2Arg != null && mCreateSyncListener != null && mSyncGetBuffer != null))) ||
                mLegacyScreenshot != null ||
                mLegacyScreenshot2Arg != null

        fun captureOnce(info: DisplayMetricsInfo, outW: Int, outH: Int): Bitmap? {
            val token = displayToken
            val ctor = builderCtor
            val buildM = mBuild
            val asBmpM = mAsBitmap
            val cap1 = mCaptureDisplay1Arg
            val cap2 = mCaptureDisplay2Arg
            val syncCreate = mCreateSyncListener
            val syncGet = mSyncGetBuffer
            if (token != null && ctor != null && buildM != null && asBmpM != null &&
                (cap1 != null || (cap2 != null && syncCreate != null && syncGet != null))
            ) {
                runCatching {
                    val builder = ctor.newInstance(token)
                    val setSz = mSetSize
                    val setSc = mSetFrameScale
                    if (setSz != null) {
                        runCatching { setSz.invoke(builder, outW, outH) }
                    } else if (setSc != null && info.width > 0 && info.height > 0) {
                        runCatching {
                            setSc.invoke(builder, outW.toFloat() / info.width.toFloat(), outH.toFloat() / info.height.toFloat())
                        }
                    }
                    val captureArgs = buildM.invoke(builder)
                    val hwBuf = if (cap1 != null) {
                        cap1.invoke(null, captureArgs)
                    } else {
                        val syncListener = syncCreate!!.invoke(null) ?: return@runCatching null
                        val rc = cap2!!.invoke(null, captureArgs, syncListener) as? Int
                        if (rc != null && rc != 0) return@runCatching null
                        syncGet!!.invoke(syncListener)
                    }
                    if (hwBuf != null) {
                        val raw = asBmpM.invoke(hwBuf) as? Bitmap
                        if (raw != null) {
                            return if (raw.config == Bitmap.Config.ARGB_8888) raw
                            else try {
                                raw.copy(Bitmap.Config.ARGB_8888, false)
                            } finally {
                                raw.recycle()
                            }
                        }
                    }
                    null
                }.getOrNull()?.let { return it }
            }

            val legShot = mLegacyScreenshot
            if (legShot != null) {
                val bmp = runCatching {
                    val fullCrop = Rect(0, 0, info.width.coerceAtLeast(1), info.height.coerceAtLeast(1))
                    (legShot.invoke(null, fullCrop, outW, outH, info.rotation) as? Bitmap)
                        ?: (legShot.invoke(null, Rect(), outW, outH, info.rotation) as? Bitmap)
                }.getOrNull()
                if (bmp != null) {
                    return if (bmp.config == Bitmap.Config.ARGB_8888) bmp
                    else try {
                        bmp.copy(Bitmap.Config.ARGB_8888, false)
                    } finally {
                        bmp.recycle()
                    }
                }
            }
            val leg2 = mLegacyScreenshot2Arg
            if (leg2 != null) {
                val bmp = runCatching { leg2.invoke(null, outW, outH) as? Bitmap }.getOrNull()
                if (bmp != null) {
                    return if (bmp.config == Bitmap.Config.ARGB_8888) bmp
                    else try {
                        bmp.copy(Bitmap.Config.ARGB_8888, false)
                    } finally {
                        bmp.recycle()
                    }
                }
            }
            return null
        }

        fun captureInto(info: DisplayMetricsInfo, targetBmp: Bitmap, outW: Int, outH: Int): Boolean {
            val sw = captureOnce(info, outW, outH) ?: return false
            return try {
                val canvas = Canvas(targetBmp)
                if (sw.width == outW && sw.height == outH) {
                    canvas.drawBitmap(sw, 0f, 0f, null)
                } else {
                    val src = Rect(0, 0, sw.width, sw.height)
                    val dst = Rect(0, 0, outW, outH)
                    canvas.drawBitmap(sw, src, dst, scalePaint)
                }
                true
            } finally {
                if (!sw.isRecycled) sw.recycle()
            }
        }
    }

    @JvmStatic
    fun main(args: Array<String>) {
        // Reserve raw binary stdout for protocol packets and route any accidental System.out to stderr.
        val rawOut = BufferedOutputStream(FileOutputStream(FileDescriptor.out), 262144)
        System.setOut(System.err)

        exemptHiddenApis()

        val parsed = parseArgs(args)
        if (parsed.modeInput) {
            runInputDaemon(rawOut)
            return
        }
        if (parsed.modeInfo) {
            printDeviceInfo(rawOut)
            return
        }

        val maxShortSideArg = if (parsed.maxShortSide == 0) 1080 else parsed.maxShortSide
        val jpegQuality = parsed.jpegQuality
        val maxFps = parsed.maxFps
        val bitrateBps = parsed.bitrateBps
        val minIntervalNs = 1_000_000_000L / maxFps.toLong()

        if (Looper.myLooper() == null && Looper.getMainLooper() == null) {
            @Suppress("DEPRECATION")
            Looper.prepareMainLooper()
        }
        val mainLooper = Looper.getMainLooper() ?: run {
            System.err.println("ScreenAgent init failed: Main Looper unavailable")
            exitProcess(2)
        }
        val handler = Handler(mainLooper)

        val dmgClass: Class<*>
        val dmgInstance: Any
        val mGetDisplayInfo: Method
        var curInfo: DisplayMetricsInfo
        var dpi = 320
        var displayBridge: DisplayBridge? = null
        var captureBridge: ScreenCaptureBridge? = null

        try {
            dmgClass = Class.forName("android.hardware.display.DisplayManagerGlobal")
            dmgInstance = dmgClass.getMethod("getInstance").invoke(null)
                ?: error("DisplayManagerGlobal.getInstance() returned null")
            mGetDisplayInfo = dmgClass.getMethod("getDisplayInfo", Int::class.javaPrimitiveType)
            val (info, logicalDpi) = queryDisplayInfo(dmgInstance, mGetDisplayInfo)
            curInfo = info
            dpi = logicalDpi

            when (parsed.source) {
                MirrorSource.CAMERA -> {
                    val (camW, camH) = computeScaledSize(curInfo.width, curInfo.height, maxShortSideArg, align = 16)
                    displayBridge = Camera2Bridge(camW, camH, maxFps)
                    val actual = (displayBridge as Camera2Bridge).chosenCameraSize
                    curInfo = curInfo.copy(width = actual.first, height = actual.second)
                }
                MirrorSource.VIRTUAL -> {
                    displayBridge = try {
                        DisplayManagerBridge(dpi, isolatedVirtualScreen = true)
                    } catch (t: Throwable) {
                        System.err.println("VIRTUAL_FALLBACK=1 ${(t.cause ?: t).message ?: "isolated VirtualDisplay denied"}")
                        // Fall back seamlessly to shared DisplayBridge if isolated VirtualDisplay is restricted.
                        val selected = createBestDisplayBridge(dpi, curInfo, parsed.bridge)
                        if (selected is DisplayBridge) selected else {
                            captureBridge = selected as ScreenCaptureBridge
                            null
                        }
                    }
                }
                MirrorSource.SCREEN -> {
                    val selected = createBestDisplayBridge(dpi, curInfo, parsed.bridge)
                    if (selected is DisplayBridge) {
                        displayBridge = selected
                    } else if (selected is ScreenCaptureBridge) {
                        captureBridge = selected
                    }
                }
            }
        } catch (t: Throwable) {
            val detail = (t.cause ?: t).let { "${it.javaClass.simpleName}: ${it.message}" }
            System.err.println("UNSUPPORTED_DISPLAY: $detail")
            val code = if (detail.contains("CAMERA_REQUIRES_API_31")) 4 else 2
            exitProcess(code)
        }

        val stopped = AtomicBoolean(false)
        val cleanupLock = Any()
        val outLock = Any()
        val slotLock = Object()
        val physicalPowerOffActive = AtomicBoolean(false)
        val stdinCleanupHook = AtomicReference<(() -> Unit)?>(null)

        if (parsed.screenOff && parsed.source == MirrorSource.SCREEN) {
            if (setPrimaryDisplayPower(off = true)) {
                physicalPowerOffActive.set(true)
                System.err.println("SCREEN_OFF=ok")
            } else {
                System.err.println("SCREEN_OFF=unsupported")
            }
        }

        Runtime.getRuntime().addShutdownHook(Thread {
            if (physicalPowerOffActive.compareAndSet(true, false)) {
                setPrimaryDisplayPower(off = false)
            }
        })

        // Single shared stdin EOF watcher across H.264 -> JPEG fallback transitions.
        Thread({
            try {
                while (System.`in`.read() >= 0) {
                    // Drain control bytes until EOF
                }
            } catch (_: Throwable) {
            }
            val hook = stdinCleanupHook.get()
            if (hook != null) {
                runCatching { hook.invoke() }
            } else {
                stopped.set(true)
            }
            runCatching { Thread.sleep(250) }
            if (!stopped.get()) {
                stopped.set(true)
                runCatching { stdinCleanupHook.get()?.invoke() }
            }
            exitProcess(0)
        }, "ScreenAgent-StdinWatch").apply {
            isDaemon = true
            start()
        }

        var reader: ImageReader? = null
        var mediaCodec: MediaCodec? = null
        var codecSurface: Surface? = null

        fun restorePhysicalDisplayIfNeeded() {
            if (physicalPowerOffActive.compareAndSet(true, false)) {
                setPrimaryDisplayPower(off = false)
            }
        }

        fun releaseH264CodecOnly() {
            synchronized(cleanupLock) {
                runCatching { mediaCodec?.stop() }
                runCatching { mediaCodec?.release() }
                mediaCodec = null
                runCatching { codecSurface?.release() }
                codecSurface = null
            }
        }

        fun cleanupH264Full() {
            if (!stopped.compareAndSet(false, true)) return
            restorePhysicalDisplayIfNeeded()
            releaseH264CodecOnly()
            synchronized(cleanupLock) {
                runCatching { displayBridge?.destroyDisplay() }
            }
            synchronized(outLock) {
                runCatching { rawOut.close() }
            }
            mainLooper.quitSafely()
        }

        var (outW, outH) = computeScaledSize(curInfo.width, curInfo.height, maxShortSideArg, align = 16)

        // Try Hardware H.264 MediaCodec encoder when AUTO or H264 is requested and a DisplayBridge Surface exists!
        if (displayBridge != null && parsed.codec != MirrorCodec.JPEG) {
            stdinCleanupHook.set { cleanupH264Full() }
            val h264Started = tryStartH264Stream(
                rawOut = rawOut,
                outLock = outLock,
                stopped = stopped,
                displayBridge = displayBridge,
                dmgInstance = dmgInstance,
                mGetDisplayInfo = mGetDisplayInfo,
                initialInfo = curInfo,
                maxShortSide = maxShortSideArg,
                targetFps = maxFps,
                bitrateBps = bitrateBps,
                container = parsed.container,
                initOutW = outW,
                initOutH = outH,
                onCodecCreated = { c, s ->
                    synchronized(cleanupLock) {
                        mediaCodec = c
                        codecSurface = s
                    }
                },
                onReleaseCodecOnly = { releaseH264CodecOnly() },
                onCleanup = { cleanupH264Full() },
            )
            if (h264Started) {
                return
            }
            if (parsed.container == StreamContainer.FMP4) {
                System.err.println("H264_FMP4_UNAVAILABLE on ${outW}x${outH}")
                cleanupH264Full()
                exitProcess(5)
            }
            System.err.println("H264 encoder unavailable or stalled on ${outW}x${outH}, falling back to Turbo JPEG (RSM1)")
            releaseH264CodecOnly()
        } else if (parsed.container == StreamContainer.FMP4) {
            System.err.println("H264_FMP4_UNAVAILABLE: no virtual display surface bridge for MediaCodec")
            restorePhysicalDisplayIfNeeded()
            synchronized(outLock) {
                runCatching { rawOut.close() }
            }
            exitProcess(5)
        }

        // ---- Turbo JPEG (RSM1) Mode (GPU ImageReader -> JPEG, or ScreenCapture polling) ----
        val slots = arrayOfNulls<Bitmap>(3)
        var slotW = 0
        var slotH = 0
        var pendingSlot = -1
        var encodingSlot = -1
        var pendingLogicalW = curInfo.width
        var pendingLogicalH = curInfo.height
        var forceNextEmit = true
        val hasEncodedAtLeastOnce = AtomicBoolean(false)
        val irFrames = AtomicInteger(0)

        var stageBuf: ByteBuffer? = null
        var rowTmp: ByteArray? = null

        fun recycleBitmapsLocked() {
            for (i in slots.indices) {
                runCatching {
                    val b = slots[i]
                    if (b != null && !b.isRecycled) b.recycle()
                }
                slots[i] = null
            }
            slotW = 0
            slotH = 0
        }

        val captureThread = HandlerThread("ScreenAgent-Capture", Process.THREAD_PRIORITY_URGENT_DISPLAY).apply {
            start()
        }
        val captureHandler = Handler(captureThread.looper)
        val jpegDimRef = AtomicReference(curInfo)

        fun cleanupAndQuit() {
            if (!stopped.compareAndSet(false, true)) return
            restorePhysicalDisplayIfNeeded()
            synchronized(slotLock) {
                pendingSlot = -1
                slotLock.notifyAll()
                val deadlineNs = System.nanoTime() + 400_000_000L
                while (encodingSlot >= 0) {
                    val remMs = (deadlineNs - System.nanoTime()) / 1_000_000L
                    if (remMs <= 0L) break
                    runCatching { slotLock.wait(remMs.coerceAtMost(80L)) }
                }
                recycleBitmapsLocked()
            }
            synchronized(cleanupLock) {
                runCatching { reader?.close() }
                reader = null
                runCatching { displayBridge?.destroyDisplay() }
            }
            runCatching { captureThread.quitSafely() }
            synchronized(outLock) {
                runCatching { rawOut.close() }
            }
            mainLooper.quitSafely()
        }

        stdinCleanupHook.set {
            handler.post { cleanupAndQuit() }
            runCatching { Thread.sleep(200) }
            cleanupAndQuit()
        }
        if (stopped.get()) {
            cleanupAndQuit()
            return
        }

        if (parsed.source != MirrorSource.CAMERA) {
            Thread({
                while (!stopped.get()) {
                    runCatching { Thread.sleep(450L) }
                    if (stopped.get()) break
                    val nextRes = runCatching { queryDisplayInfo(dmgInstance, mGetDisplayInfo) }.getOrNull()
                    if (nextRes != null) {
                        jpegDimRef.set(nextRes.first)
                    }
                }
            }, "ScreenAgent-JpegDimWatch").apply {
                isDaemon = true
                start()
            }
        }

        // Dedicated JPEG encoder thread
        Thread({
            runCatching {
                Thread.currentThread().priority = Thread.MAX_PRIORITY
                Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_DISPLAY)
            }
            val baos = ByteArrayOutputStream(98304)
            val rsmHdr = ByteArray(12)
            var hashRowBuf = IntArray(1080)
            var lastHash = 0L
            var lastEncodedDimKey = 0L
            var hasEncodedOnce = false

            while (!stopped.get()) {
                var idx = -1
                var bmp: Bitmap? = null
                var lw = 0
                var lh = 0
                var forceThis = false

                synchronized(slotLock) {
                    while (!stopped.get() && pendingSlot < 0) {
                        slotLock.wait(250)
                    }
                    if (stopped.get()) return@Thread
                    idx = pendingSlot
                    pendingSlot = -1
                    val candidate = slots[idx]?.takeIf { !it.isRecycled }
                    if (candidate != null) {
                        bmp = candidate
                        encodingSlot = idx
                        lw = pendingLogicalW
                        lh = pendingLogicalH
                        forceThis = forceNextEmit
                        forceNextEmit = false
                    }
                }
                val activeBmp = bmp ?: continue

                var compressed = false
                try {
                    val bw = activeBmp.width
                    val bh = activeBmp.height
                    if (bw > hashRowBuf.size) {
                        hashRowBuf = IntArray(bw)
                    }
                    val dimKey = (bw.toLong() shl 20) or bh.toLong()
                    val hash = sampleBitmapHash(activeBmp, bw, bh, hashRowBuf)
                    if (!hasEncodedOnce || forceThis || dimKey != lastEncodedDimKey || hash != lastHash) {
                        baos.reset()
                        if (activeBmp.compress(Bitmap.CompressFormat.JPEG, jpegQuality, baos) && baos.size() > 0) {
                            compressed = true
                            lastHash = hash
                            lastEncodedDimKey = dimKey
                            hasEncodedOnce = true
                            hasEncodedAtLeastOnce.set(true)
                        }
                    }
                } catch (t: Throwable) {
                    if (!stopped.get()) {
                        System.err.println("ScreenAgent encode error: ${t.message}")
                    }
                } finally {
                    synchronized(slotLock) {
                        encodingSlot = -1
                        slotLock.notifyAll()
                    }
                }

                if (compressed && !stopped.get()) {
                    try {
                        writeFrameHeader(rsmHdr, baos.size(), lw, lh)
                        synchronized(outLock) {
                            if (stopped.get()) return@Thread
                            rawOut.write(rsmHdr)
                            baos.writeTo(rawOut)
                            rawOut.flush()
                        }
                    } catch (_: IOException) {
                        cleanupAndQuit()
                        return@Thread
                    }
                }
            }
        }, "ScreenAgent-Encoder").apply {
            isDaemon = true
            start()
        }

        var lastEmitNs = 0L
        var lastDimCheckNs = System.nanoTime()

        fun ensureSlots(w: Int, h: Int) {
            synchronized(slotLock) {
                if (slotW == w && slotH == h && slots.all { it != null && !it.isRecycled }) return
                pendingSlot = -1
                forceNextEmit = true
                val deadlineNs = System.nanoTime() + 600_000_000L
                while (!stopped.get() && encodingSlot >= 0) {
                    val remMs = (deadlineNs - System.nanoTime()) / 1_000_000L
                    if (remMs <= 0L) break
                    slotLock.wait(remMs.coerceAtMost(80L))
                }
                for (i in slots.indices) {
                    runCatching {
                        val prev = slots[i]
                        if (prev != null && !prev.isRecycled) prev.recycle()
                    }
                    slots[i] = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                }
                slotW = w
                slotH = h
            }
        }

        if (captureBridge != null) {
            val scBridge = captureBridge
            System.err.println(
                "AGENT_READY codec=jpeg bridge=ScreenCapture size=${outW}x${outH} logical=${curInfo.width}x${curInfo.height} fps=${maxFps}"
            )
            Thread({
                ensureSlots(outW, outH)
                while (!stopped.get()) {
                    val loopStartNs = System.nanoTime()
                    try {
                        if (loopStartNs - lastDimCheckNs >= 550_000_000L) {
                            lastDimCheckNs = loopStartNs
                            val nextRes = runCatching { queryDisplayInfo(dmgInstance, mGetDisplayInfo) }.getOrNull()
                            if (nextRes != null) {
                                val nextInfo = nextRes.first
                                if (nextInfo.width != curInfo.width ||
                                    nextInfo.height != curInfo.height ||
                                    nextInfo.rotation != curInfo.rotation
                                ) {
                                    curInfo = nextInfo
                                    val (nw, nh) = computeScaledSize(curInfo.width, curInfo.height, maxShortSideArg, align = 16)
                                    outW = nw
                                    outH = nh
                                    ensureSlots(outW, outH)
                                }
                            }
                        }

                        var workSlot = 0
                        val targetBmp = synchronized(slotLock) {
                            for (i in 0..2) {
                                if (i != encodingSlot && i != pendingSlot) {
                                    workSlot = i
                                    break
                                }
                            }
                            slots[workSlot]?.takeIf { !it.isRecycled && it.width == outW && it.height == outH }
                        }
                        if (targetBmp != null && !stopped.get() &&
                            scBridge.captureInto(curInfo, targetBmp, outW, outH)
                        ) {
                            synchronized(slotLock) {
                                pendingSlot = workSlot
                                pendingLogicalW = curInfo.width
                                pendingLogicalH = curInfo.height
                                slotLock.notify()
                            }
                        }
                    } catch (t: Throwable) {
                        if (!stopped.get()) {
                            System.err.println("ScreenAgent Tier1C error: ${t.message}")
                        }
                    }
                    val elapsedNs = System.nanoTime() - loopStartNs
                    val sleepMs = (minIntervalNs - elapsedNs) / 1_000_000L
                    if (sleepMs > 2L && !stopped.get()) {
                        runCatching { Thread.sleep(sleepMs) }
                    }
                }
            }, "ScreenAgent-Capture1C").apply {
                isDaemon = true
                start()
            }
            Looper.loop()
            cleanupAndQuit()
            return
        }

        val activeBridge = displayBridge!!
        lateinit var listener: ImageReader.OnImageAvailableListener

        @SuppressLint("WrongConstant")
        fun installReader(w: Int, h: Int, info: DisplayMetricsInfo) {
            ensureSlots(w, h)
            synchronized(cleanupLock) {
                if (stopped.get()) return
                val nextReader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 3)
                nextReader.setOnImageAvailableListener(listener, captureHandler)
                try {
                    activeBridge.configureDisplay(nextReader.surface, info, w, h)
                } catch (t: Throwable) {
                    runCatching { nextReader.close() }
                    throw t
                }
                val prevReader = reader
                reader = nextReader
                runCatching { prevReader?.close() }
                outW = w
                outH = h
            }
        }

        fun blitPlaneToBitmap(
            buf: ByteBuffer,
            rowStride: Int,
            targetBmp: Bitmap,
            w: Int,
            h: Int,
        ): Boolean {
            val expectedRowBytes = w * 4
            buf.rewind()
            if (rowStride == expectedRowBytes && buf.remaining() >= expectedRowBytes * h) {
                targetBmp.copyPixelsFromBuffer(buf)
                return true
            }

            // Direct-to-direct packed row copy eliminates extra padded Bitmap + Canvas blit on aligned GPU strides.
            val needed = expectedRowBytes * h
            var sb = stageBuf
            if (sb == null || sb.capacity() < needed) {
                sb = ByteBuffer.allocateDirect(needed)
                stageBuf = sb
            }
            sb.clear()
            val origLimit = buf.limit()
            var directPacked = true
            try {
                for (y in 0 until h) {
                    val pos = y * rowStride
                    if (pos + expectedRowBytes > origLimit) {
                        directPacked = false
                        break
                    }
                    buf.limit(pos + expectedRowBytes)
                    buf.position(pos)
                    sb.put(buf)
                }
            } catch (_: Throwable) {
                directPacked = false
            } finally {
                runCatching { buf.limit(origLimit) }
            }
            if (directPacked && sb.position() == needed) {
                sb.flip()
                targetBmp.copyPixelsFromBuffer(sb)
                return true
            }

            // Fallback byte-array row staging
            sb.clear()
            var rb = rowTmp
            if (rb == null || rb.size < expectedRowBytes) {
                rb = ByteArray(expectedRowBytes)
                rowTmp = rb
            }
            for (y in 0 until h) {
                val pos = y * rowStride
                if (pos + expectedRowBytes > origLimit) break
                buf.position(pos)
                buf.get(rb, 0, expectedRowBytes)
                sb.put(rb, 0, expectedRowBytes)
            }
            sb.flip()
            if (sb.remaining() < needed) return false
            targetBmp.copyPixelsFromBuffer(sb)
            return true
        }

        listener = ImageReader.OnImageAvailableListener { r ->
            if (stopped.get()) return@OnImageAvailableListener
            val image = try {
                r.acquireLatestImage()
            } catch (_: Throwable) {
                null
            } ?: return@OnImageAvailableListener

            try {
                val nowNs = System.nanoTime()
                if (parsed.source != MirrorSource.CAMERA) {
                    val nextInfo = jpegDimRef.get()
                    if (nextInfo.width != curInfo.width ||
                        nextInfo.height != curInfo.height ||
                        nextInfo.rotation != curInfo.rotation
                    ) {
                        curInfo = nextInfo
                        val (nw, nh) = computeScaledSize(curInfo.width, curInfo.height, maxShortSideArg, align = 16)
                        image.close()
                        installReader(nw, nh, curInfo)
                        return@OnImageAvailableListener
                    }
                }

                if (lastEmitNs != 0L && (nowNs - lastEmitNs) < minIntervalNs) {
                    return@OnImageAvailableListener
                }

                val plane = image.planes.firstOrNull() ?: return@OnImageAvailableListener
                val buf = plane.buffer
                if (plane.pixelStride != 4) return@OnImageAvailableListener

                var workSlot = 0
                val bmp = synchronized(slotLock) {
                    for (i in 0..2) {
                        if (i != encodingSlot && i != pendingSlot) {
                            workSlot = i
                            break
                        }
                    }
                    slots[workSlot]?.takeIf { !it.isRecycled && it.width == outW && it.height == outH }
                } ?: return@OnImageAvailableListener

                val copied = blitPlaneToBitmap(buf, plane.rowStride, bmp, outW, outH)
                if (copied) {
                    irFrames.incrementAndGet()
                    lastEmitNs = nowNs
                    synchronized(slotLock) {
                        pendingSlot = workSlot
                        pendingLogicalW = curInfo.width
                        pendingLogicalH = curInfo.height
                        slotLock.notify()
                    }
                }
            } catch (t: Throwable) {
                if (!stopped.get()) {
                    System.err.println("ScreenAgent frame error: ${t.message}")
                }
            } finally {
                runCatching { image.close() }
            }
        }

        // Kick an immediate snapshot if the static display hasn't composited within 120ms
        // so the viewer sees the screen right away.
        handler.postDelayed({
            if (!stopped.get() && !hasEncodedAtLeastOnce.get() && parsed.source == MirrorSource.SCREEN) {
                Thread({
                    val snap = runCatching {
                        val b = ScreenCaptureBridge(curInfo)
                        if (b.isAvailable()) b.captureOnce(curInfo, outW, outH) else null
                    }.getOrNull()
                    if (snap != null && !stopped.get() && !hasEncodedAtLeastOnce.get()) {
                        try {
                            val baos = ByteArrayOutputStream(65536)
                            if (snap.compress(Bitmap.CompressFormat.JPEG, jpegQuality, baos) && baos.size() > 0) {
                                val hdr = encodeFrameHeader(baos.size(), curInfo.width, curInfo.height)
                                synchronized(outLock) {
                                    if (!stopped.get()) {
                                        rawOut.write(hdr)
                                        baos.writeTo(rawOut)
                                        rawOut.flush()
                                        hasEncodedAtLeastOnce.set(true)
                                    }
                                }
                            }
                        } catch (_: Throwable) {
                        } finally {
                            if (!snap.isRecycled) snap.recycle()
                        }
                    }
                }, "ScreenAgent-BootSnap").apply {
                    isDaemon = true
                    start()
                }
            }
        }, 120L)

        // Zero-frame bridge failover watchdog for Turbo JPEG: if the initial bridge produces 0 ImageReader
        // callbacks within 500ms, seamlessly switch in-place to the alternate bridge (SC <-> DM).
        handler.postDelayed({
            if (!stopped.get() && irFrames.get() == 0 && activeBridge is AdaptiveMirrorBridge && activeBridge.canFallbackBridge()) {
                synchronized(cleanupLock) {
                    if (!stopped.get() && irFrames.get() == 0) {
                        val curReader = reader
                        if (curReader != null) {
                            val wasDm = activeBridge.isUsingDisplayManager()
                            runCatching {
                                if (!activeBridge.fallbackToAlternateBridge(curReader.surface, curInfo, outW, outH)) {
                                    error("Alternate bridge unavailable")
                                }
                            }.onFailure {
                                activeBridge.restoreBridgePreference(preferDm = wasDm)
                                runCatching { activeBridge.configureDisplay(curReader.surface, curInfo, outW, outH) }
                            }
                        }
                    }
                }
            }
        }, 500L)

        // If ImageReader still gets 0 callbacks after bridge failover (e.g., static screen on strict ROMs),
        // run a lightweight ScreenCaptureBridge pump until ImageReader delivers real frames.
        if (parsed.source == MirrorSource.SCREEN) {
            handler.postDelayed({
                if (!stopped.get() && irFrames.get() == 0) {
                    Thread({
                        val scFallback = ScreenCaptureBridge(curInfo)
                        if (!scFallback.isAvailable()) return@Thread
                        val baos = ByteArrayOutputStream(65536)
                        var lastFallbackHash = 0L
                        var rowArr = IntArray(outW)
                        while (!stopped.get() && irFrames.get() == 0) {
                            val t0 = System.nanoTime()
                            val infoNow = jpegDimRef.get()
                            val snap = runCatching { scFallback.captureOnce(infoNow, outW, outH) }.getOrNull()
                            if (snap != null) {
                                try {
                                    if (snap.width > rowArr.size) rowArr = IntArray(snap.width)
                                    val hNow = sampleBitmapHash(snap, snap.width, snap.height, rowArr)
                                    if (hNow != lastFallbackHash || !hasEncodedAtLeastOnce.get()) {
                                        baos.reset()
                                        if (snap.compress(Bitmap.CompressFormat.JPEG, jpegQuality, baos) && baos.size() > 0) {
                                            val hdr = encodeFrameHeader(baos.size(), infoNow.width, infoNow.height)
                                            synchronized(outLock) {
                                                if (!stopped.get() && irFrames.get() == 0) {
                                                    rawOut.write(hdr)
                                                    baos.writeTo(rawOut)
                                                    rawOut.flush()
                                                    hasEncodedAtLeastOnce.set(true)
                                                    lastFallbackHash = hNow
                                                }
                                            }
                                        }
                                    }
                                } catch (_: Throwable) {
                                } finally {
                                    if (!snap.isRecycled) snap.recycle()
                                }
                            }
                            val dtMs = (System.nanoTime() - t0) / 1_000_000L
                            val sleepMs = ((1000L / maxFps.coerceIn(5, 30)) - dtMs).coerceIn(8L, 120L)
                            runCatching { Thread.sleep(sleepMs) }
                        }
                    }, "ScreenAgent-StaticPump").apply {
                        isDaemon = true
                        start()
                    }
                }
            }, 950L)
        }

        try {
            installReader(outW, outH, curInfo)
            System.err.println(
                "AGENT_READY codec=jpeg bridge=${activeBridge.bridgeName()} size=${outW}x${outH} logical=${curInfo.width}x${curInfo.height} fps=${maxFps} jpgq=${jpegQuality}"
            )
            Looper.loop()
        } catch (t: Throwable) {
            val detail = (t.cause ?: t).let { "${it.javaClass.simpleName}: ${it.message}" }
            System.err.println("UNSUPPORTED_DISPLAY: loop/configure failed: $detail")
            cleanupAndQuit()
            exitProcess(2)
        } finally {
            cleanupAndQuit()
        }
    }

    /**
     * Hardware MediaCodec H.264 encoder directly bound to DisplayBridge's input Surface:
     * zero CPU pixel copy, zero JPEG compression overhead, crisp 30-60 FPS at 2-8 Mbps.
     * Supports both `RSH1` (WebCodecs over HTTPS/localhost) and `FMP4` (MSE over plain HTTP LAN).
     */
    private fun tryStartH264Stream(
        rawOut: BufferedOutputStream,
        outLock: Any,
        stopped: AtomicBoolean,
        displayBridge: DisplayBridge,
        dmgInstance: Any,
        mGetDisplayInfo: Method,
        initialInfo: DisplayMetricsInfo,
        maxShortSide: Int,
        targetFps: Int,
        bitrateBps: Int,
        container: StreamContainer,
        initOutW: Int,
        initOutH: Int,
        onCodecCreated: (MediaCodec?, Surface?) -> Unit,
        onReleaseCodecOnly: () -> Unit,
        onCleanup: () -> Unit,
    ): Boolean {
        var curInfo = initialInfo
        var outW = max(256, (initOutW / 16) * 16)
        var outH = max(256, (initOutH / 16) * 16)
        var activeFps = targetFps.coerceIn(10, 60)

        fun candidateAvcEncoders(): List<MediaCodecInfo> {
            val all = runCatching {
                MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.filter { info ->
                    if (!info.isEncoder) return@filter false
                    val lower = info.name.lowercase()
                    if (lower.endsWith(".secure") || lower.contains(".secure.")) return@filter false
                    info.supportedTypes.any { it.equals(MediaFormat.MIMETYPE_VIDEO_AVC, ignoreCase = true) }
                }
            }.getOrDefault(emptyList())
            val hw = all.filter { info ->
                val lower = info.name.lowercase()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    info.isHardwareAccelerated
                } else {
                    !lower.startsWith("omx.google.") && !lower.startsWith("c2.android.")
                }
            }
            val sw = all.filterNot { it in hw }
            return hw + sw
        }

        data class NegotiatedParams(val w: Int, val h: Int, val fps: Int, val bps: Int)

        fun negotiateForCodec(info: MediaCodecInfo?, reqW: Int, reqH: Int): NegotiatedParams {
            val caps = info?.let {
                runCatching { it.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC) }.getOrNull()
            }
            val vc = caps?.videoCapabilities
            if (vc == null) {
                return NegotiatedParams(max(256, (reqW / 16) * 16), max(256, (reqH / 16) * 16), targetFps.coerceIn(10, 60), bitrateBps)
            }
            val alignW = max(16, vc.widthAlignment)
            val alignH = max(16, vc.heightAlignment)
            var w = ((reqW + alignW / 2) / alignW) * alignW
            var h = ((reqH + alignH / 2) / alignH) * alignH
            val maxW = vc.supportedWidths.upper
            val maxH = vc.supportedHeights.upper
            if (w > maxW || h > maxH) {
                val scale = min(maxW.toDouble() / max(1, w), maxH.toDouble() / max(1, h))
                w = ((w * scale).roundToInt() / alignW) * alignW
                h = ((h * scale).roundToInt() / alignH) * alignH
            }
            w = w.coerceIn(vc.supportedWidths.lower, maxW).let { max(alignW, (it / alignW) * alignW) }
            h = h.coerceIn(vc.supportedHeights.lower, maxH).let { max(alignH, (it / alignH) * alignH) }

            val fpsChoices = listOf(targetFps, 30, 24, 15).filter { it <= targetFps }.distinct()
            var chosenFps = 30
            for (cand in fpsChoices) {
                if (runCatching { vc.areSizeAndRateSupported(w, h, cand.toDouble()) }.getOrDefault(false)) {
                    chosenFps = cand
                    break
                }
            }
            if (!runCatching { vc.areSizeAndRateSupported(w, h, chosenFps.toDouble()) }.getOrDefault(true)) {
                chosenFps = vc.supportedFrameRates.upper.coerceIn(10, targetFps)
            }
            val adjBps = runCatching { vc.bitrateRange.clamp(bitrateBps) }.getOrDefault(bitrateBps)
            return NegotiatedParams(w, h, chosenFps, adjBps)
        }

        fun buildFormatsForConfigure(np: NegotiatedParams, minTier: Int = 0): List<Pair<Int, MediaFormat>> {
            val repeatUs = 100_000L
            fun base(): MediaFormat = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, np.w, np.h).apply {
                setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                setInteger(MediaFormat.KEY_BIT_RATE, np.bps)
                setInteger(MediaFormat.KEY_FRAME_RATE, np.fps)
                setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
                setLong(MediaFormat.KEY_REPEAT_PREVIOUS_FRAME_AFTER, repeatUs)
            }
            // Prefer VBR + real-time priority first: some mobile hardware AVC encoders starve under CBR/vendor low-latency keys.
            val tier0 = base().apply {
                runCatching { setInteger(MediaFormat.KEY_PRIORITY, 0) }
                runCatching { setInteger(MediaFormat.KEY_OPERATING_RATE, np.fps) }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    runCatching { setInteger(MediaFormat.KEY_MAX_B_FRAMES, 0) }
                    runCatching { setInteger("prepend-sps-pps-to-idr-frames", 1) }
                }
                runCatching { setInteger(MediaFormat.KEY_BITRATE_MODE, MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR) }
            }
            val tier1 = base().apply {
                runCatching { setInteger(MediaFormat.KEY_PRIORITY, 0) }
                runCatching { setInteger(MediaFormat.KEY_OPERATING_RATE, np.fps) }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    runCatching { setInteger(MediaFormat.KEY_LATENCY, 1) }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    runCatching { setInteger(MediaFormat.KEY_MAX_B_FRAMES, 0) }
                    runCatching { setInteger("prepend-sps-pps-to-idr-frames", 1) }
                }
                runCatching { setInteger(MediaFormat.KEY_BITRATE_MODE, MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_CBR) }
                runCatching { setInteger("vendor.rtc-ext-enc-low-latency.enable", 1) }
                runCatching { setInteger("vendor.qti-ext-enc-low-latency.enable", 1) }
                runCatching { setInteger("vendor.sec-ext-enc-low-latency.enable", 1) }
            }
            val tier2 = base().apply {
                runCatching { setInteger(MediaFormat.KEY_PRIORITY, 0) }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    runCatching { setInteger(MediaFormat.KEY_MAX_B_FRAMES, 0) }
                }
            }
            val tier3 = base()
            return listOf(0 to tier0, 1 to tier1, 2 to tier2, 3 to tier3).filter { it.first >= minTier }
        }

        data class CodecStartResult(
            val codec: MediaCodec,
            val surface: Surface,
            val params: NegotiatedParams,
            val codecName: String,
            val codecIndex: Int,
            val formatTier: Int,
        )

        fun createConfiguredCodec(
            w: Int,
            h: Int,
            startCodecIdx: Int = 0,
            startTier: Int = 0,
        ): CodecStartResult {
            var lastErr: Throwable? = null
            val candidates = candidateAvcEncoders()
            if (candidates.isEmpty()) {
                val np = negotiateForCodec(null, w, h)
                for ((tierIdx, fmt) in buildFormatsForConfigure(np, startTier)) {
                    val candidate = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
                    var surf: Surface? = null
                    var displayConfigured = false
                    try {
                        candidate.configure(fmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                        surf = candidate.createInputSurface()
                        displayBridge.configureDisplay(surf, curInfo, np.w, np.h)
                        displayConfigured = true
                        candidate.start()
                        return CodecStartResult(candidate, surf, np, "default-avc", 0, tierIdx)
                    } catch (t: Throwable) {
                        lastErr = t
                        if (displayConfigured) runCatching { displayBridge.destroyDisplay() }
                        runCatching { surf?.release() }
                        runCatching { candidate.release() }
                    }
                }
            } else {
                val safeStart = startCodecIdx.coerceIn(0, (candidates.size - 1).coerceAtLeast(0))
                for (cIdx in safeStart until candidates.size) {
                    val cInfo = candidates[cIdx]
                    val np = negotiateForCodec(cInfo, w, h)
                    val tierMin = if (cIdx == safeStart) startTier else 0
                    for ((tierIdx, fmt) in buildFormatsForConfigure(np, tierMin)) {
                        val candidate = runCatching { MediaCodec.createByCodecName(cInfo.name) }.getOrNull() ?: continue
                        var surf: Surface? = null
                        var displayConfigured = false
                        try {
                            candidate.configure(fmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                            surf = candidate.createInputSurface()
                            displayBridge.configureDisplay(surf, curInfo, np.w, np.h)
                            displayConfigured = true
                            candidate.start()
                            return CodecStartResult(candidate, surf, np, cInfo.name, cIdx, tierIdx)
                        } catch (t: Throwable) {
                            lastErr = t
                            if (displayConfigured) runCatching { displayBridge.destroyDisplay() }
                            runCatching { surf?.release() }
                            runCatching { candidate.release() }
                        }
                    }
                }
            }
            throw (lastErr ?: IllegalStateException("No AVC MediaFormat accepted"))
        }

        val initialStart = try {
            createConfiguredCodec(outW, outH)
        } catch (t: Throwable) {
            System.err.println("MediaCodec H.264 init error: ${(t.cause ?: t).message}")
            return false
        }

        var codec = initialStart.codec
        var inputSurface = initialStart.surface
        outW = initialStart.params.w
        outH = initialStart.params.h
        activeFps = initialStart.params.fps
        var activeBps = initialStart.params.bps
        var activeCodecName = initialStart.codecName
        var activeCodecIdx = initialStart.codecIndex
        var activeFormatTier = initialStart.formatTier
        var muxer = if (container == StreamContainer.FMP4) Fmp4Muxer(outW, outH, activeFps) else null
        onCodecCreated(codec, inputSurface)
        System.err.println(
            "AGENT_READY codec=h264 enc=$activeCodecName tier=$activeFormatTier bridge=${displayBridge.bridgeName()} " +
                "container=${container.name.lowercase()} size=${outW}x${outH} " +
                "logical=${curInfo.width}x${curInfo.height} fps=${activeFps} bps=${activeBps}"
        )

        val restartLock = Any()
        val dimRef = AtomicReference(curInfo)

        if (parsedSourceAllowsDimWatch(displayBridge)) {
            Thread({
                while (!stopped.get()) {
                    runCatching { Thread.sleep(400L) }
                    if (stopped.get()) break
                    val nextRes = runCatching { queryDisplayInfo(dmgInstance, mGetDisplayInfo) }.getOrNull()
                    if (nextRes != null) {
                        dimRef.set(nextRes.first)
                    }
                }
            }, "ScreenAgent-H264DimWatch").apply {
                isDaemon = true
                start()
            }
        }

        val syncFrameReq = Bundle().apply { putInt(MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME, 0) }
        val rshHdr = ByteArray(16)
        var outScratch = ByteArray(0)
        var needFlush = false

        // Request an immediate IDR so browsers start rendering on the very first frame.
        runCatching { codec.setParameters(syncFrameReq) }

        val info = MediaCodec.BufferInfo()
        var spsPps: ByteArray? = null
        var gotFirstKey = false
        var encodedSamples = 0L
        var bridgeFallbackTried = displayBridge !is AdaptiveMirrorBridge || !displayBridge.canFallbackBridge()
        var encoderEscalationCount = 0
        val streamOriginMs = SystemClock.elapsedRealtime()
        var codecStartMs = streamOriginMs
        var lastKeyMs = streamOriginMs
        var lastSyncCheckNs = System.nanoTime()
        var abortedForFallback = false
        runCatching {
            Thread.currentThread().priority = Thread.MAX_PRIORITY
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_DISPLAY)
        }

        fun emitCodecConfigBytes(cfgBytes: ByteArray) {
            if (cfgBytes.isEmpty()) return
            spsPps = cfgBytes
            val activeMuxer = muxer
            if (activeMuxer != null) {
                val initBytes = activeMuxer.feedCodecConfig(cfgBytes)
                if (initBytes != null && initBytes.isNotEmpty()) {
                    synchronized(outLock) {
                        if (!stopped.get()) {
                            rawOut.write(initBytes)
                            rawOut.flush()
                        }
                    }
                }
            } else {
                val hdr = encodeH264Header(cfgBytes.size, curInfo.width, curInfo.height, 1)
                synchronized(outLock) {
                    if (!stopped.get()) {
                        rawOut.write(hdr)
                        rawOut.write(cfgBytes)
                        rawOut.flush()
                    }
                }
            }
        }

        fun extractCsdFromFormat(fmt: MediaFormat): ByteArray? {
            val baos = ByteArrayOutputStream(128)
            for (k in arrayOf("csd-0", "csd-1")) {
                if (!fmt.containsKey(k)) continue
                val b = fmt.getByteBuffer(k) ?: continue
                val dup = b.duplicate()
                val arr = ByteArray(dup.remaining())
                dup.get(arr)
                if (arr.isNotEmpty()) {
                    if (!(arr.size >= 4 && arr[0] == 0.toByte() && arr[1] == 0.toByte() &&
                            (arr[2] == 1.toByte() || (arr[2] == 0.toByte() && arr[3] == 1.toByte())))
                    ) {
                        baos.write(byteArrayOf(0, 0, 0, 1))
                    }
                    baos.write(arr)
                }
            }
            return baos.toByteArray().takeIf { it.isNotEmpty() }
        }

        fun processOutputBuffer(outIdx: Int, flushImmediately: Boolean) {
            try {
                val buf = codec.getOutputBuffer(outIdx)
                if (buf != null && info.size > 0) {
                    val sz = info.size
                    buf.position(info.offset)
                    buf.limit(info.offset + sz)
                    val isConfig = (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0
                    val isKey = (info.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME) != 0
                    val activeMuxer = muxer
                    if (activeMuxer != null) {
                        val payload = ByteArray(sz)
                        buf.get(payload)
                        val mp4Bytes = if (isConfig) {
                            spsPps = payload
                            activeMuxer.feedCodecConfig(payload)
                        } else {
                            encodedSamples++
                            if (isKey) {
                                gotFirstKey = true
                                lastKeyMs = SystemClock.elapsedRealtime()
                            } else if (gotFirstKey && SystemClock.elapsedRealtime() - lastKeyMs >= 1500L) {
                                lastKeyMs = SystemClock.elapsedRealtime()
                                runCatching { codec.setParameters(syncFrameReq) }
                            }
                            activeMuxer.feedFrame(payload, info.presentationTimeUs, isKey)
                        }
                        if (activeMuxer.totalFragmentsEmitted > 0 && activeMuxer.lastSampleWasKeyFrame) {
                            gotFirstKey = true
                            lastKeyMs = SystemClock.elapsedRealtime()
                        }
                        if (mp4Bytes != null && mp4Bytes.isNotEmpty()) {
                            synchronized(outLock) {
                                if (!stopped.get()) {
                                    rawOut.write(mp4Bytes)
                                    if (flushImmediately || isConfig || isKey) {
                                        rawOut.flush()
                                        needFlush = false
                                    } else {
                                        needFlush = true
                                    }
                                }
                            }
                        }
                    } else if (isConfig) {
                        val payload = ByteArray(sz)
                        buf.get(payload)
                        emitCodecConfigBytes(payload)
                    } else {
                        if (outScratch.size < sz) outScratch = ByteArray(sz + (sz ushr 1))
                        buf.get(outScratch, 0, sz)
                        val prependCfg = spsPps != null && !startsWithSps(outScratch, sz) && (isKey || containsIdrNal(outScratch, sz))
                        val effectiveKey = isKey || prependCfg || containsIdrNal(outScratch, sz)
                        encodedSamples++
                        if (effectiveKey) {
                            gotFirstKey = true
                            lastKeyMs = SystemClock.elapsedRealtime()
                        } else if (gotFirstKey && SystemClock.elapsedRealtime() - lastKeyMs >= 1500L) {
                            lastKeyMs = SystemClock.elapsedRealtime()
                            runCatching { codec.setParameters(syncFrameReq) }
                        }
                        val cfgBytes = if (prependCfg) spsPps else null
                        val totalLen = (cfgBytes?.size ?: 0) + sz
                        val flagsByte = if (effectiveKey) 2 else 0
                        writeH264Header(rshHdr, totalLen, curInfo.width, curInfo.height, flagsByte)
                        synchronized(outLock) {
                            if (!stopped.get()) {
                                rawOut.write(rshHdr)
                                if (cfgBytes != null) rawOut.write(cfgBytes)
                                rawOut.write(outScratch, 0, sz)
                                if (flushImmediately || effectiveKey) {
                                    rawOut.flush()
                                    needFlush = false
                                } else {
                                    needFlush = true
                                }
                            }
                        }
                    }
                }
            } finally {
                runCatching { codec.releaseOutputBuffer(outIdx, false) }
            }
        }

        try {
            while (!stopped.get()) {
                val nowNs = System.nanoTime()
                val nextInfo = dimRef.get()
                if (nextInfo.width != curInfo.width ||
                    nextInfo.height != curInfo.height ||
                    nextInfo.rotation != curInfo.rotation
                ) {
                    curInfo = nextInfo
                    val (nw, nh) = computeScaledSize(curInfo.width, curInfo.height, maxShortSide, align = 16)
                    if (nw != outW || nh != outH) {
                        synchronized(restartLock) {
                            onReleaseCodecOnly()
                            val res = createConfiguredCodec(nw, nh, activeCodecIdx, activeFormatTier)
                            codec = res.codec
                            inputSurface = res.surface
                            outW = res.params.w
                            outH = res.params.h
                            activeFps = res.params.fps
                            activeBps = res.params.bps
                            activeCodecName = res.codecName
                            activeCodecIdx = res.codecIndex
                            activeFormatTier = res.formatTier
                            onCodecCreated(codec, inputSurface)
                            spsPps = null
                            gotFirstKey = false
                            encodedSamples = 0L
                            codecStartMs = SystemClock.elapsedRealtime()
                            muxer = if (container == StreamContainer.FMP4) Fmp4Muxer(outW, outH, activeFps) else null
                            runCatching { codec.setParameters(syncFrameReq) }
                            System.err.println(
                                "AGENT_DIM size=${outW}x${outH} logical=${curInfo.width}x${curInfo.height}"
                            )
                        }
                        continue
                    } else {
                        displayBridge.configureDisplay(inputSurface, curInfo, outW, outH)
                    }
                }

                // 3-Stage Zero-Frame Watchdog:
                // Stage 1 (~500ms): SurfaceControl -> DisplayManager AUTO_MIRROR failover.
                // Stage 2 (~500ms per attempt): Step down MediaFormat tier (drop vendor low-latency/CBR keys) & cycle candidate encoders.
                // Stage 3 (>=1800ms total or exhausted): Abort H.264 cleanly so RSH1 drops into warm Turbo JPEG in-process.
                if (encodedSamples == 0L) {
                    val elapsedSinceCodecMs = SystemClock.elapsedRealtime() - codecStartMs
                    val elapsedTotalMs = SystemClock.elapsedRealtime() - streamOriginMs
                    if (!bridgeFallbackTried &&
                        displayBridge is AdaptiveMirrorBridge &&
                        displayBridge.canFallbackBridge() &&
                        elapsedSinceCodecMs >= 380L
                    ) {
                        bridgeFallbackTried = true
                        synchronized(restartLock) {
                            val wasDm = displayBridge.isUsingDisplayManager()
                            onReleaseCodecOnly()
                            runCatching { displayBridge.destroyDisplay() }
                            val res = runCatching {
                                val candidates = candidateAvcEncoders()
                                val cInfo = candidates.getOrNull(activeCodecIdx) ?: candidates.firstOrNull()
                                val np = negotiateForCodec(cInfo, outW, outH)
                                val c = if (cInfo != null) MediaCodec.createByCodecName(cInfo.name) else MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
                                var chosenTier = activeFormatTier
                                var okFmt = false
                                for ((tierIdx, fmt) in buildFormatsForConfigure(np, activeFormatTier)) {
                                    if (runCatching { c.configure(fmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE) }.isSuccess) {
                                        chosenTier = tierIdx
                                        okFmt = true
                                        break
                                    }
                                }
                                if (!okFmt) {
                                    c.release()
                                    error("Reconfigure failed during bridge fallback")
                                }
                                var surf: Surface? = null
                                var displayConfigured = false
                                try {
                                    surf = c.createInputSurface()
                                    if (!displayBridge.fallbackToAlternateBridge(surf, curInfo, np.w, np.h)) {
                                        error("Alternate bridge unavailable")
                                    }
                                    displayConfigured = true
                                    c.start()
                                    CodecStartResult(c, surf, np, cInfo?.name ?: activeCodecName, activeCodecIdx, chosenTier)
                                } catch (t: Throwable) {
                                    if (displayConfigured) runCatching { displayBridge.destroyDisplay() }
                                    runCatching { surf?.release() }
                                    runCatching { c.release() }
                                    throw t
                                }
                            }.getOrElse {
                                // Alternate bridge was unavailable or failed to start; restore the working bridge so Stage 2 can still try other encoders.
                                displayBridge.restoreBridgePreference(preferDm = wasDm)
                                createConfiguredCodec(outW, outH, activeCodecIdx, activeFormatTier)
                            }
                            codec = res.codec
                            inputSurface = res.surface
                            outW = res.params.w
                            outH = res.params.h
                            activeFps = res.params.fps
                            activeBps = res.params.bps
                            activeCodecName = res.codecName
                            activeCodecIdx = res.codecIndex
                            activeFormatTier = res.formatTier
                            onCodecCreated(codec, inputSurface)
                            spsPps = null
                            gotFirstKey = false
                            codecStartMs = SystemClock.elapsedRealtime()
                            muxer = if (container == StreamContainer.FMP4) Fmp4Muxer(outW, outH, activeFps) else null
                            runCatching { codec.setParameters(syncFrameReq) }
                            System.err.println(
                                "AGENT_READY codec=h264 enc=$activeCodecName tier=$activeFormatTier bridge=${displayBridge.bridgeName()} " +
                                    "container=${container.name.lowercase()} size=${outW}x${outH} " +
                                    "logical=${curInfo.width}x${curInfo.height} fps=${activeFps} bps=${activeBps}"
                            )
                        }
                        continue
                    } else if (bridgeFallbackTried && elapsedTotalMs >= 1850L) {
                        System.err.println(
                            "H264_ZERO_FRAMES_ABORT container=${container.name.lowercase()} bridge=${displayBridge.bridgeName()} enc=$activeCodecName size=${outW}x${outH}"
                        )
                        abortedForFallback = true
                        break
                    } else if (bridgeFallbackTried && elapsedSinceCodecMs >= 380L && encoderEscalationCount < 2) {
                        encoderEscalationCount++
                        val allEnc = candidateAvcEncoders()
                        val nextTier: Int
                        val nextIdx: Int
                        if (activeFormatTier < 2) {
                            nextIdx = activeCodecIdx
                            nextTier = 2 // Jump straight past CBR/vendor keys to safe VBR/priority0 profile
                        } else if (activeFormatTier < 3) {
                            nextIdx = activeCodecIdx
                            nextTier = 3
                        } else {
                            nextIdx = activeCodecIdx + 1
                            nextTier = 0
                        }
                        if (allEnc.isNotEmpty() && nextIdx >= allEnc.size) {
                            System.err.println(
                                "H264_ZERO_FRAMES_ABORT container=${container.name.lowercase()} bridge=${displayBridge.bridgeName()} enc=$activeCodecName size=${outW}x${outH}"
                            )
                            abortedForFallback = true
                            break
                        }
                        val nextRes = runCatching {
                            synchronized(restartLock) {
                                onReleaseCodecOnly()
                                createConfiguredCodec(outW, outH, nextIdx, nextTier)
                            }
                        }.getOrNull()
                        if (nextRes == null) {
                            System.err.println(
                                "H264_ZERO_FRAMES_ABORT container=${container.name.lowercase()} bridge=${displayBridge.bridgeName()} enc=$activeCodecName size=${outW}x${outH}"
                            )
                            abortedForFallback = true
                            break
                        }
                        codec = nextRes.codec
                        inputSurface = nextRes.surface
                        outW = nextRes.params.w
                        outH = nextRes.params.h
                        activeFps = nextRes.params.fps
                        activeBps = nextRes.params.bps
                        activeCodecName = nextRes.codecName
                        activeCodecIdx = nextRes.codecIndex
                        activeFormatTier = nextRes.formatTier
                        onCodecCreated(codec, inputSurface)
                        spsPps = null
                        gotFirstKey = false
                        codecStartMs = SystemClock.elapsedRealtime()
                        muxer = if (container == StreamContainer.FMP4) Fmp4Muxer(outW, outH, activeFps) else null
                        runCatching { codec.setParameters(syncFrameReq) }
                        System.err.println(
                            "H264_ESCALATE step=$encoderEscalationCount enc=$activeCodecName tier=$activeFormatTier bridge=${displayBridge.bridgeName()} size=${outW}x${outH}"
                        )
                        continue
                    }
                }

                // Request a sync frame fast only while waiting for the very first keyframe.
                if (!gotFirstKey && nowNs - lastSyncCheckNs >= 250_000_000L) {
                    lastSyncCheckNs = nowNs
                    runCatching { codec.setParameters(syncFrameReq) }
                }

                var outIdx = codec.dequeueOutputBuffer(info, 4_000L)
                var drained = 0
                while (!stopped.get() && drained < 16) {
                    if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        runCatching { extractCsdFromFormat(codec.outputFormat) }.getOrNull()?.let { csd ->
                            if (spsPps == null) emitCodecConfigBytes(csd)
                        }
                        outIdx = codec.dequeueOutputBuffer(info, 0L)
                        drained++
                        continue
                    }
                    if (outIdx < 0) break
                    processOutputBuffer(outIdx, flushImmediately = false)
                    drained++
                    outIdx = codec.dequeueOutputBuffer(info, 0L)
                }
                if (needFlush && !stopped.get()) {
                    synchronized(outLock) {
                        if (needFlush && !stopped.get()) {
                            rawOut.flush()
                            needFlush = false
                        }
                    }
                }
            }
        } catch (_: IOException) {
            // Broken pipe when viewer closed
        } catch (t: Throwable) {
            System.err.println("H264 stream stopped: ${t.message}")
        } finally {
            if (abortedForFallback && container == StreamContainer.RSH1) {
                // Keep displayBridge, rawOut, and mainLooper intact so in-process Turbo JPEG starts immediately!
                onReleaseCodecOnly()
            } else {
                stopped.set(true)
                onCleanup()
            }
        }
        return !abortedForFallback
    }

    private fun parsedSourceAllowsDimWatch(bridge: DisplayBridge): Boolean = bridge !is Camera2Bridge

    private fun startsWithSps(data: ByteArray, length: Int = data.size): Boolean {
        if (length < 5) return false
        return (data[0] == 0.toByte() && data[1] == 0.toByte() && data[2] == 0.toByte() && data[3] == 1.toByte() && (data[4].toInt() and 0x1F) == 7) ||
            (data[0] == 0.toByte() && data[1] == 0.toByte() && data[2] == 1.toByte() && (data[3].toInt() and 0x1F) == 7)
    }

    private fun containsIdrNal(data: ByteArray, length: Int = data.size): Boolean {
        val lim = min(length - 4, 256)
        var i = 0
        while (i < lim) {
            if (data[i] == 0.toByte() && data[i + 1] == 0.toByte()) {
                if (data[i + 2] == 1.toByte() && (data[i + 3].toInt() and 0x1F) == 5) return true
                if (i + 4 < length && data[i + 2] == 0.toByte() && data[i + 3] == 1.toByte() && (data[i + 4].toInt() and 0x1F) == 5) return true
            }
            i++
        }
        return false
    }

    private fun setPrimaryDisplayPower(off: Boolean): Boolean {
        return runCatching {
            val token = resolvePrimaryDisplayToken()
            val mode = if (off) 0 else 2
            val sc = Class.forName("android.view.SurfaceControl")
            val mStatic = runCatching {
                sc.getMethod("setDisplayPowerMode", IBinder::class.java, Int::class.javaPrimitiveType)
            }.getOrNull()
            if (mStatic != null) {
                mStatic.invoke(null, token, mode)
                return@runCatching true
            }
            val dc = runCatching { Class.forName("com.android.server.display.DisplayControl") }.getOrNull()
            val mDc = dc?.let {
                runCatching { it.getMethod("setDisplayPowerMode", IBinder::class.java, Int::class.javaPrimitiveType) }.getOrNull()
            }
            if (mDc != null) {
                mDc.invoke(null, token, mode)
                return@runCatching true
            }
            false
        }.getOrDefault(false)
    }

    private fun printDeviceInfo(rawOut: BufferedOutputStream) {
        val model = Build.MODEL ?: "Android"
        val release = Build.VERSION.RELEASE ?: ""
        val sdk = Build.VERSION.SDK_INT
        val hasCamera = sdk >= Build.VERSION_CODES.S
        val abi = Build.SUPPORTED_ABIS?.firstOrNull() ?: "unknown"
        val scApi = runCatching {
            Class.forName("android.view.SurfaceControl")
                .getMethod("createDisplay", String::class.java, Boolean::class.javaPrimitiveType)
            true
        }.getOrDefault(false)
        val dmApi = runCatching {
            Class.forName("android.hardware.display.DisplayManager")
            true
        }.getOrDefault(false)
        val encodersJson = runCatching {
            MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
                .filter { info ->
                    info.isEncoder &&
                        !info.name.lowercase().let { it.endsWith(".secure") || it.contains(".secure.") } &&
                        info.supportedTypes.any { it.equals(MediaFormat.MIMETYPE_VIDEO_AVC, ignoreCase = true) }
                }
                .take(8)
                .joinToString(prefix = "[", postfix = "]") { info ->
                    val hw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        info.isHardwareAccelerated
                    } else {
                        val lower = info.name.lowercase()
                        !lower.startsWith("omx.google.") && !lower.startsWith("c2.android.")
                    }
                    """{"name":${jsonQuote(info.name)},"hw":$hw}"""
                }
        }.getOrDefault("[]")
        val infoJson = """{"model":${jsonQuote(model)},"release":${jsonQuote(release)},"sdk":$sdk,"camera_supported":$hasCamera,"abi":${jsonQuote(abi)},"sc_api":$scApi,"dm_api":$dmApi,"encoders":$encodersJson}"""
        rawOut.write((infoJson + "\n").toByteArray(StandardCharsets.UTF_8))
        rawOut.flush()
    }

    private fun jsonQuote(s: String): String =
        "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ") + "\""

    /**
     * Persistent sub-2ms InputManager injector reading line commands over stdin:
     *   D <x> <y> | M <x> <y> | U <x> <y> | C <x> <y> | S <x1> <y1> <x2> <y2> <ms> | K <keyCode> | T <b64>
     */
    private fun runInputDaemon(rawOut: BufferedOutputStream) {
        runCatching {
            Thread.currentThread().priority = Thread.MAX_PRIORITY
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_DISPLAY)
        }
        val imInstance: Any
        val mInject: Method
        try {
            val imClass = runCatching {
                Class.forName("android.hardware.input.InputManagerGlobal")
            }.getOrElse {
                Class.forName("android.hardware.input.InputManager")
            }
            imInstance = imClass.getMethod("getInstance").invoke(null)
                ?: error("InputManager.getInstance() returned null")
            mInject = imClass.getMethod(
                "injectInputEvent",
                InputEvent::class.java,
                Int::class.javaPrimitiveType,
            )
        } catch (t: Throwable) {
            System.err.println("INPUT_UNAVAILABLE: ${(t.cause ?: t).message}")
            exitProcess(3)
        }

        val injectAsync = 0
        val kcm = KeyCharacterMap.load(KeyCharacterMap.VIRTUAL_KEYBOARD)
        var touchDown = false
        var downTime = 0L

        var activeDisplayId = Display.DEFAULT_DISPLAY

        val mSetDisplayId = runCatching {
            MotionEvent::class.java.getMethod("setDisplayId", Int::class.javaPrimitiveType)
        }.getOrNull()
        val mKeySetDisplayId = runCatching {
            KeyEvent::class.java.getMethod("setDisplayId", Int::class.javaPrimitiveType)
        }.getOrNull()
        val pointerProps = arrayOf(
            MotionEvent.PointerProperties().apply {
                id = 0
                toolType = MotionEvent.TOOL_TYPE_FINGER
            }
        )
        val pointerCoords = arrayOf(
            MotionEvent.PointerCoords().apply {
                pressure = 1.0f
                size = 1.0f
            }
        )

        fun sendTouch(action: Int, downTs: Long, evTs: Long, x: Float, y: Float) {
            pointerCoords[0].x = x
            pointerCoords[0].y = y
            pointerCoords[0].pressure = if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) 0.0f else 1.0f
            pointerCoords[0].size = 1.0f
            val ev = MotionEvent.obtain(
                downTs,
                evTs,
                action,
                1,
                pointerProps,
                pointerCoords,
                0,
                0,
                1.0f,
                1.0f,
                0,
                0,
                InputDevice.SOURCE_TOUCHSCREEN,
                0,
            )
            if (mSetDisplayId != null && activeDisplayId != Display.DEFAULT_DISPLAY) {
                runCatching { mSetDisplayId.invoke(ev, activeDisplayId) }
            }
            try {
                mInject.invoke(imInstance, ev, injectAsync)
            } finally {
                ev.recycle()
            }
        }

        fun sendKey(keyCode: Int) {
            val now = SystemClock.uptimeMillis()
            val down = KeyEvent(
                now, now, KeyEvent.ACTION_DOWN, keyCode,
                0, 0, KeyCharacterMap.VIRTUAL_KEYBOARD, 0, 0, InputDevice.SOURCE_KEYBOARD,
            )
            val up = KeyEvent(
                now, now + 8L, KeyEvent.ACTION_UP, keyCode,
                0, 0, KeyCharacterMap.VIRTUAL_KEYBOARD, 0, 0, InputDevice.SOURCE_KEYBOARD,
            )
            if (mKeySetDisplayId != null && activeDisplayId != Display.DEFAULT_DISPLAY) {
                runCatching { mKeySetDisplayId.invoke(down, activeDisplayId) }
                runCatching { mKeySetDisplayId.invoke(up, activeDisplayId) }
            }
            mInject.invoke(imInstance, down, injectAsync)
            mInject.invoke(imInstance, up, injectAsync)
        }

        val reader = BufferedReader(InputStreamReader(System.`in`, StandardCharsets.UTF_8), 8192)
        rawOut.write(READY_BYTES)
        rawOut.flush()

        while (true) {
            val line = try {
                reader.readLine()
            } catch (_: IOException) {
                null
            } ?: break
            if (line.isBlank()) continue

            val replyBytes = try {
                when (val cmd = parseInputCommand(line)) {
                    is InputCmd.Ping -> OK_BYTES
                    is InputCmd.SetDisplay -> {
                        activeDisplayId = cmd.displayId.coerceAtLeast(Display.DEFAULT_DISPLAY)
                        OK_BYTES
                    }
                    is InputCmd.Down -> {
                        val now = SystemClock.uptimeMillis()
                        if (touchDown) {
                            sendTouch(MotionEvent.ACTION_CANCEL, downTime, now, cmd.x, cmd.y)
                        }
                        downTime = now
                        touchDown = true
                        sendTouch(MotionEvent.ACTION_DOWN, downTime, now, cmd.x, cmd.y)
                        OK_BYTES
                    }
                    is InputCmd.Move -> {
                        val now = SystemClock.uptimeMillis()
                        if (!touchDown) {
                            downTime = now
                            touchDown = true
                            sendTouch(MotionEvent.ACTION_DOWN, downTime, now, cmd.x, cmd.y)
                        } else {
                            sendTouch(MotionEvent.ACTION_MOVE, downTime, now, cmd.x, cmd.y)
                        }
                        OK_BYTES
                    }
                    is InputCmd.Up -> {
                        val now = SystemClock.uptimeMillis()
                        if (touchDown) {
                            sendTouch(MotionEvent.ACTION_UP, downTime, now, cmd.x, cmd.y)
                            touchDown = false
                        } else {
                            downTime = now
                            sendTouch(MotionEvent.ACTION_DOWN, downTime, now, cmd.x, cmd.y)
                            sendTouch(MotionEvent.ACTION_UP, downTime, now + 12L, cmd.x, cmd.y)
                        }
                        OK_BYTES
                    }
                    is InputCmd.Tap -> {
                        val now = SystemClock.uptimeMillis()
                        if (touchDown) {
                            sendTouch(MotionEvent.ACTION_CANCEL, downTime, now, cmd.x, cmd.y)
                            touchDown = false
                        }
                        sendTouch(MotionEvent.ACTION_DOWN, now, now, cmd.x, cmd.y)
                        Thread.sleep(12L)
                        sendTouch(MotionEvent.ACTION_UP, now, SystemClock.uptimeMillis(), cmd.x, cmd.y)
                        OK_BYTES
                    }
                    is InputCmd.Swipe -> {
                        val startMs = SystemClock.uptimeMillis()
                        if (touchDown) {
                            sendTouch(MotionEvent.ACTION_CANCEL, downTime, startMs, cmd.x1, cmd.y1)
                            touchDown = false
                        }
                        val ms = cmd.durationMs.coerceIn(40, 1500)
                        val steps = (ms / 8).coerceIn(5, 80)
                        val dx = cmd.x2 - cmd.x1
                        val dy = cmd.y2 - cmd.y1
                        sendTouch(MotionEvent.ACTION_DOWN, startMs, startMs, cmd.x1, cmd.y1)
                        for (s in 1..steps) {
                            val targetMs = startMs + (ms.toLong() * s) / steps
                            val waitMs = targetMs - SystemClock.uptimeMillis()
                            if (waitMs > 0L) Thread.sleep(waitMs)
                            val frac = s.toFloat() / steps.toFloat()
                            sendTouch(MotionEvent.ACTION_MOVE, startMs, SystemClock.uptimeMillis(), cmd.x1 + dx * frac, cmd.y1 + dy * frac)
                        }
                        sendTouch(MotionEvent.ACTION_UP, startMs, SystemClock.uptimeMillis(), cmd.x2, cmd.y2)
                        OK_BYTES
                    }
                    is InputCmd.Key -> {
                        sendKey(cmd.keyCode)
                        OK_BYTES
                    }
                    is InputCmd.Text -> {
                        val events = kcm.getEvents(cmd.value.toCharArray())
                        if (events == null) {
                            "ERR no_kcm\n".toByteArray(StandardCharsets.UTF_8)
                        } else {
                            for (ev in events) {
                                mInject.invoke(imInstance, ev, injectAsync)
                            }
                            OK_BYTES
                        }
                    }
                    null -> "ERR bad_cmd\n".toByteArray(StandardCharsets.UTF_8)
                }
            } catch (t: Throwable) {
                touchDown = false
                "ERR ${(t.cause ?: t).message ?: t.javaClass.simpleName}\n".toByteArray(StandardCharsets.UTF_8)
            }
            try {
                rawOut.write(replyBytes)
                rawOut.flush()
            } catch (_: IOException) {
                break
            }
        }
    }

    internal fun parseInputCommand(line: String): InputCmd? {
        val trimmed = line.trim()
        if (trimmed.isEmpty()) return null
        val len = trimmed.length
        if (len >= 5 && trimmed[1] == ' ') {
            val c0 = trimmed[0]
            if (c0 == 'M' || c0 == 'D' || c0 == 'U') {
                val sp2 = trimmed.indexOf(' ', 2)
                if (sp2 > 2 && sp2 < len - 1) {
                    val x = trimmed.substring(2, sp2).toFloatOrNull()?.coerceIn(0f, 8192f) ?: return null
                    val y = trimmed.substring(sp2 + 1).toFloatOrNull()?.coerceIn(0f, 8192f) ?: return null
                    return when (c0) {
                        'M' -> InputCmd.Move(x, y)
                        'D' -> InputCmd.Down(x, y)
                        else -> InputCmd.Up(x, y)
                    }
                }
            }
        }
        val parts = trimmed.split(' ')
        return when (parts[0]) {
            "P" -> InputCmd.Ping
            "D" -> {
                val x = parts.getOrNull(1)?.toFloatOrNull()?.coerceIn(0f, 8192f) ?: return null
                val y = parts.getOrNull(2)?.toFloatOrNull()?.coerceIn(0f, 8192f) ?: return null
                InputCmd.Down(x, y)
            }
            "M" -> {
                val x = parts.getOrNull(1)?.toFloatOrNull()?.coerceIn(0f, 8192f) ?: return null
                val y = parts.getOrNull(2)?.toFloatOrNull()?.coerceIn(0f, 8192f) ?: return null
                InputCmd.Move(x, y)
            }
            "U" -> {
                val x = parts.getOrNull(1)?.toFloatOrNull()?.coerceIn(0f, 8192f) ?: return null
                val y = parts.getOrNull(2)?.toFloatOrNull()?.coerceIn(0f, 8192f) ?: return null
                InputCmd.Up(x, y)
            }
            "C" -> {
                val x = parts.getOrNull(1)?.toFloatOrNull()?.coerceIn(0f, 8192f) ?: return null
                val y = parts.getOrNull(2)?.toFloatOrNull()?.coerceIn(0f, 8192f) ?: return null
                InputCmd.Tap(x, y)
            }
            "S" -> {
                val x1 = parts.getOrNull(1)?.toFloatOrNull()?.coerceIn(0f, 8192f) ?: return null
                val y1 = parts.getOrNull(2)?.toFloatOrNull()?.coerceIn(0f, 8192f) ?: return null
                val x2 = parts.getOrNull(3)?.toFloatOrNull()?.coerceIn(0f, 8192f) ?: return null
                val y2 = parts.getOrNull(4)?.toFloatOrNull()?.coerceIn(0f, 8192f) ?: return null
                val ms = parts.getOrNull(5)?.toIntOrNull()?.coerceIn(40, 1500) ?: 180
                InputCmd.Swipe(x1, y1, x2, y2, ms)
            }
            "K" -> {
                val code = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(1, 1024) ?: return null
                InputCmd.Key(code)
            }
            "T" -> {
                val b64 = parts.getOrNull(1) ?: return null
                val decoded = runCatching {
                    String(Base64.decode(b64, Base64.DEFAULT), StandardCharsets.UTF_8)
                }.getOrNull() ?: return null
                InputCmd.Text(decoded)
            }
            "V" -> {
                val id = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 1024) ?: return null
                InputCmd.SetDisplay(id)
            }
            else -> null
        }
    }

    /**
     * Tries preferred mirror bridge first (SurfaceControl on <=API 33, DisplayManager on API 34+);
     * seamlessly fails over bidirectionally (SC <-> DM) if configureDisplay fails or 0 frames arrive.
     */
    private class AdaptiveMirrorBridge(
        private val dpi: Int,
        initialPreferDm: Boolean = false,
    ) : DisplayBridge {
        @Volatile
        private var active: DisplayBridge? = null
        @Volatile
        private var triedSc = false
        @Volatile
        private var triedDm = false
        @Volatile
        private var preferDmNext = initialPreferDm

        override fun bridgeName(): String =
            active?.bridgeName() ?: if (preferDmNext && !triedDm) "DisplayManager" else "SurfaceControl"

        fun isUsingSurfaceControl(): Boolean = active is SurfaceControlBridge

        fun isUsingDisplayManager(): Boolean = active is DisplayManagerBridge

        fun canFallbackBridge(): Boolean =
            (isUsingSurfaceControl() && !triedDm) || (isUsingDisplayManager() && !triedSc)

        fun restoreBridgePreference(preferDm: Boolean) {
            preferDmNext = preferDm
            if (preferDm) {
                triedDm = false
            } else {
                triedSc = false
            }
        }

        fun fallbackToAlternateBridge(surface: Surface, info: DisplayMetricsInfo, outW: Int, outH: Int): Boolean {
            val fromSc = isUsingSurfaceControl() || (!isUsingDisplayManager() && !preferDmNext)
            val fromDm = isUsingDisplayManager() || (!isUsingSurfaceControl() && preferDmNext)
            runCatching { active?.destroyDisplay() }
            active = null
            return if (fromSc && !triedDm) {
                triedDm = true
                preferDmNext = true
                val dm = DisplayManagerBridge(dpi, isolatedVirtualScreen = false)
                dm.configureDisplay(surface, info, outW, outH)
                active = dm
                System.err.println("BRIDGE_FALLBACK SurfaceControl->DisplayManager")
                true
            } else if (fromDm && !triedSc) {
                triedSc = true
                preferDmNext = false
                val sc = SurfaceControlBridge()
                sc.configureDisplay(surface, info, outW, outH)
                active = sc
                System.err.println("BRIDGE_FALLBACK DisplayManager->SurfaceControl")
                true
            } else {
                false
            }
        }

        override fun configureDisplay(surface: Surface, info: DisplayMetricsInfo, outW: Int, outH: Int) {
            active?.let { cur ->
                try {
                    cur.configureDisplay(surface, info, outW, outH)
                    return
                } catch (t: Throwable) {
                    runCatching { cur.destroyDisplay() }
                    active = null
                    if (cur is SurfaceControlBridge && !triedDm) {
                        preferDmNext = true
                    } else if (cur is DisplayManagerBridge && !triedSc) {
                        preferDmNext = false
                    } else {
                        throw t
                    }
                }
            }
            val tryDmFirst = (preferDmNext && !triedDm) || (triedSc && !triedDm)
            if (tryDmFirst) {
                triedDm = true
                val dmRes = runCatching {
                    val dm = DisplayManagerBridge(dpi, isolatedVirtualScreen = false)
                    dm.configureDisplay(surface, info, outW, outH)
                    dm
                }
                dmRes.onSuccess {
                    active = it
                    return
                }
                if (!triedSc) {
                    triedSc = true
                    preferDmNext = false
                    val sc = SurfaceControlBridge()
                    sc.configureDisplay(surface, info, outW, outH)
                    active = sc
                    return
                }
                throw dmRes.exceptionOrNull()!!
            }
            if (!triedSc) {
                triedSc = true
                val scRes = runCatching {
                    val sc = SurfaceControlBridge()
                    sc.configureDisplay(surface, info, outW, outH)
                    sc
                }
                scRes.onSuccess {
                    active = it
                    return
                }
                if (!triedDm) {
                    triedDm = true
                    preferDmNext = true
                    val dm = DisplayManagerBridge(dpi, isolatedVirtualScreen = false)
                    dm.configureDisplay(surface, info, outW, outH)
                    active = dm
                    return
                }
                throw scRes.exceptionOrNull()!!
            }
            throw IllegalStateException("Both SurfaceControl and DisplayManager bridges failed")
        }

        override fun destroyDisplay() {
            runCatching { active?.destroyDisplay() }
            active = null
        }
    }

    @SuppressLint("WrongConstant")
    private fun createBestDisplayBridge(
        dpi: Int,
        initialInfo: DisplayMetricsInfo,
        bridgePref: MirrorBridgePref = MirrorBridgePref.AUTO,
    ): Any {
        if (bridgePref == MirrorBridgePref.DISPLAY_MANAGER) {
            runCatching { return DisplayManagerBridge(dpi, isolatedVirtualScreen = false) }
        }
        // Check SurfaceControl.createDisplay availability via reflection without creating/destroying a throwaway token.
        val scHasApi = runCatching {
            val sc = Class.forName("android.view.SurfaceControl")
            sc.getMethod("createDisplay", String::class.java, Boolean::class.javaPrimitiveType)
            true
        }.getOrDefault(false)
        if (scHasApi && bridgePref != MirrorBridgePref.DISPLAY_MANAGER) {
            val preferDmFirst = (bridgePref == MirrorBridgePref.VIRTUAL) ||
                (bridgePref == MirrorBridgePref.AUTO && Build.VERSION.SDK_INT >= 34)
            return AdaptiveMirrorBridge(dpi, initialPreferDm = preferDmFirst)
        }

        var dmErr: Throwable? = null
        runCatching {
            val (probeW, probeH) = computeScaledSize(initialInfo.width, initialInfo.height, 480, align = 16)
            val b = DisplayManagerBridge(dpi, isolatedVirtualScreen = false)
            val testReader = ImageReader.newInstance(probeW, probeH, PixelFormat.RGBA_8888, 1)
            try {
                b.configureDisplay(testReader.surface, initialInfo, probeW, probeH)
            } catch (t: Throwable) {
                runCatching { b.destroyDisplay() }
                runCatching { testReader.close() }
                throw t
            }
            runCatching { testReader.close() }
            return b
        }.onFailure { dmErr = it }

        val sc = ScreenCaptureBridge(initialInfo)
        if (sc.isAvailable()) {
            val probe = sc.captureOnce(initialInfo, min(360, initialInfo.width), min(640, initialInfo.height))
            if (probe != null) {
                probe.recycle()
                return sc
            }
        }
        val msg2 = (dmErr?.cause ?: dmErr)?.message ?: "DisplayManager unavailable"
        throw UnsupportedOperationException("SurfaceControl unavailable | $msg2 | ScreenCapture unavailable")
    }

    private fun obtainSystemContext(): Context {
        val atClass = Class.forName("android.app.ActivityThread")
        val curAt = runCatching { atClass.getMethod("currentActivityThread").invoke(null) }.getOrNull()
            ?: atClass.getMethod("systemMain").invoke(null)
            ?: error("ActivityThread unavailable")
        return atClass.getMethod("getSystemContext").invoke(curAt) as? Context
            ?: error("System Context unavailable")
    }

    private fun resolvePrimaryDisplayToken(): IBinder {
        val sc = Class.forName("android.view.SurfaceControl")
        runCatching {
            sc.getMethod("getInternalDisplayToken").invoke(null) as? IBinder
        }.getOrNull()?.let { return it }

        runCatching {
            sc.getMethod("getBuiltInDisplay", Int::class.javaPrimitiveType).invoke(null, 0) as? IBinder
        }.getOrNull()?.let { return it }

        runCatching {
            val ids = sc.getMethod("getPhysicalDisplayIds").invoke(null) as? LongArray
            if (ids != null && ids.isNotEmpty()) {
                return sc.getMethod("getPhysicalDisplayToken", Long::class.javaPrimitiveType)
                    .invoke(null, ids[0]) as IBinder
            }
        }

        runCatching {
            val dc = Class.forName("com.android.server.display.DisplayControl")
            val ids = dc.getMethod("getPhysicalDisplayIds").invoke(null) as? LongArray
            if (ids != null && ids.isNotEmpty()) {
                return dc.getMethod("getPhysicalDisplayToken", Long::class.javaPrimitiveType)
                    .invoke(null, ids[0]) as IBinder
            }
        }
        error("No physical display token available")
    }

    internal fun sampleBitmapHash(bmp: Bitmap, w: Int, h: Int, rowBuf: IntArray): Long {
        if (w < 8 || h < 8) return 0L
        var acc = (w.toLong() shl 32) xor h.toLong()
        val strideX = max(1, w / 32)
        for (rowIdx in 1..8) {
            val y = ((h * rowIdx) / 9).coerceIn(0, h - 1)
            bmp.getPixels(rowBuf, 0, w, 0, y, w, 1)
            var x = 0
            while (x < w) {
                acc = acc * 6364136223846793005L + rowBuf[x].toLong() + 1442695040888963407L
                x += strideX
            }
        }
        return acc
    }

    private fun exemptHiddenApis() {
        try {
            val forName = Class::class.java.getDeclaredMethod("forName", String::class.java)
            val getDeclaredMethod = Class::class.java.getDeclaredMethod(
                "getDeclaredMethod",
                String::class.java,
                emptyArray<Class<*>>().javaClass,
            )
            val vmRuntimeClass = forName.invoke(null, "dalvik.system.VMRuntime") as Class<*>
            val getRuntime = getDeclaredMethod.invoke(vmRuntimeClass, "getRuntime", null) as Method
            val setHiddenApiExemptions = getDeclaredMethod.invoke(
                vmRuntimeClass,
                "setHiddenApiExemptions",
                arrayOf<Class<*>>(emptyArray<String>().javaClass),
            ) as Method
            val vmRuntime = getRuntime.invoke(null)
            setHiddenApiExemptions.invoke(vmRuntime, arrayOf("L"))
        } catch (_: Throwable) {
        }
    }

    private fun queryDisplayInfo(dmg: Any, mGetDisplayInfo: Method): Pair<DisplayMetricsInfo, Int> {
        val info = mGetDisplayInfo.invoke(dmg, Display.DEFAULT_DISPLAY)
            ?: error("DisplayInfo(0) unavailable")
        val cls = info.javaClass
        val w = cls.getField("logicalWidth").getInt(info)
        val h = cls.getField("logicalHeight").getInt(info)
        val rot = runCatching { cls.getField("rotation").getInt(info) }.getOrDefault(0)
        val layerStack = runCatching { cls.getField("layerStack").getInt(info) }.getOrDefault(0)
        val dpi = runCatching { cls.getField("logicalDensityDpi").getInt(info) }
            .getOrDefault(320).coerceIn(120, 640)
        if (w <= 0 || h <= 0) error("Invalid logical display size ${w}x${h}")
        return DisplayMetricsInfo(w, h, rot, layerStack) to dpi
    }

    internal fun computeScaledSize(srcW: Int, srcH: Int, maxShortSide: Int, align: Int = 8): Pair<Int, Int> {
        val step = max(8, align)
        val shortSide = min(srcW, srcH)
        if (maxShortSide <= 0 || shortSide <= maxShortSide) {
            return max(16, (srcW / step) * step) to max(16, (srcH / step) * step)
        }
        val scale = maxShortSide.toDouble() / shortSide.toDouble()
        val rawW = (srcW * scale).roundToInt()
        val rawH = (srcH * scale).roundToInt()
        val half = step / 2
        val outW = max(16, ((rawW + half) / step) * step)
        val outH = max(16, ((rawH + half) / step) * step)
        return outW to outH
    }
}
