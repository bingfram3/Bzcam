package com.example.camera

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.ImageFormat
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.hardware.camera2.params.OutputConfiguration
import android.hardware.camera2.params.RggbChannelVector
import android.hardware.camera2.params.SessionConfiguration
import android.media.Image
import android.media.ImageReader
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Log
import android.util.Range
import android.util.Size
import android.view.Surface
import com.example.model.CameraSettings
import com.example.model.LensCapabilities
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Dedicated Camera2 engine optimized for TECNO Spark 30C (KL5) and general Android 14 devices.
 * Streams preview to OpenGL ES 3.0 SurfaceTexture, applies verified manual ISO/shutter/focus/WB
 * gains, supports YUV_420_888 burst & custom manual exposure bracketing, and 1080p/30 video.
 * Retained behind [CameraEngine] as a zero-regression fallback for [CameraXEngine].
 */
class Camera2Engine(
    private val context: Context,
    private val onError: (String) -> Unit,
    private val onOpenLatency: (Long) -> Unit,
    private val onLiveReadout: (LiveExposureReadout) -> Unit,
    private val onCameraOpened: (LensCapabilities) -> Unit,
    private val onPreviewSizeReady: (width: Int, height: Int, sensorOrientation: Int) -> Unit = { _, _, _ -> }
) : CameraEngine {
    override val engineName: String = "Camera2 (Fallback)"
    private val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    private var bgThread: HandlerThread? = null
    private var bgHandler: Handler? = null
    private val sessionExecutor = Executors.newSingleThreadExecutor()

    private var cameraDevice: CameraDevice? = null
    private var captureSession: CameraCaptureSession? = null
    private var previewRequestBuilder: CaptureRequest.Builder? = null
    private var previewSurface: Surface? = null
    private var previewSurfaceTexture: SurfaceTexture? = null
    private var yuvReader: ImageReader? = null
    private var jpegReader: ImageReader? = null
    private var mediaRecorder: MediaRecorder? = null
    private var currentVideoFile: File? = null

    private var activeLens: LensCapabilities? = null
    private var activeSettings: CameraSettings = CameraSettings()
    private var sensorOrientation: Int = 90
    private var currentZoomRatio: Float = 1.0f
    private val isRecordingVideo = AtomicBoolean(false)
    private var isVideoMode: Boolean = false
    private var openStartMs: Long = 0L

    private fun ensureBackgroundThread() {
        if (bgThread == null || bgThread?.isAlive == false) {
            bgThread = HandlerThread("OptikCamera2Thread").apply { start() }
            bgHandler = Handler(bgThread!!.looper)
        }
    }

    @SuppressLint("MissingPermission")
    override fun openCamera(
        lens: LensCapabilities,
        surfaceTexture: SurfaceTexture,
        settings: CameraSettings
    ) {
        ensureBackgroundThread()
        activeLens = lens
        activeSettings = settings
        previewSurfaceTexture = surfaceTexture
        openStartMs = SystemClock.elapsedRealtime()

        closeSessionAndDevice()

        try {
            val chars = cameraManager.getCameraCharacteristics(lens.cameraId)
            sensorOrientation = chars.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90
            val streamMap = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            val previewSize = chooseOptimalPreviewSize(
                streamMap?.getOutputSizes(SurfaceTexture::class.java).orEmpty(),
                1280,
                960
            )
            surfaceTexture.setDefaultBufferSize(previewSize.width, previewSize.height)
            previewSurface = Surface(surfaceTexture)
            onPreviewSizeReady(previewSize.width, previewSize.height, sensorOrientation)

            val yuvSize = chooseComputationalSize(
                streamMap?.getOutputSizes(ImageFormat.YUV_420_888).orEmpty(),
                1920,
                1440
            )
            yuvReader = ImageReader.newInstance(
                yuvSize.width,
                yuvSize.height,
                ImageFormat.YUV_420_888,
                8
            )

            val jpegSize = Size(lens.maxJpegWidth, lens.maxJpegHeight)
            jpegReader = ImageReader.newInstance(
                jpegSize.width,
                jpegSize.height,
                ImageFormat.JPEG,
                2
            )

            cameraManager.openCamera(
                lens.cameraId,
                object : CameraDevice.StateCallback() {
                    override fun onOpened(device: CameraDevice) {
                        cameraDevice = device
                        val latency = SystemClock.elapsedRealtime() - openStartMs
                        onOpenLatency(latency)
                        onCameraOpened(lens)
                        createPreviewSession()
                    }

                    override fun onDisconnected(device: CameraDevice) {
                        device.close()
                        if (cameraDevice == device) cameraDevice = null
                    }

                    override fun onError(device: CameraDevice, error: Int) {
                        device.close()
                        if (cameraDevice == device) cameraDevice = null
                        onError("Camera2 error code $error while opening ${lens.lensLabel}")
                    }
                },
                bgHandler
            )
        } catch (e: SecurityException) {
            onError("Camera permission missing. Grant camera access to enable live preview.")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to open camera ${lens.cameraId}", e)
            onError(e.localizedMessage ?: "Failed to open Camera2 device.")
        }
    }

    private fun createPreviewSession() {
        val device = cameraDevice ?: return
        val pSurface = previewSurface ?: return
        val ySurface = yuvReader?.surface
        val jSurface = jpegReader?.surface
        val surfaces = buildList {
            add(pSurface)
            if (ySurface != null) add(ySurface)
            if (jSurface != null) add(jSurface)
        }

        try {
            val builder = device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW)
            builder.addTarget(pSurface)
            previewRequestBuilder = builder
            applySettingsToBuilder(builder, activeSettings, forStill = false)

            val callback = object : CameraCaptureSession.StateCallback() {
                override fun onConfigured(session: CameraCaptureSession) {
                    if (cameraDevice == null) return
                    captureSession = session
                    try {
                        session.setRepeatingRequest(builder.build(), repeatingCallback, bgHandler)
                    } catch (e: Exception) {
                        Log.e(TAG, "Repeating request failed", e)
                        onError("Preview stream interrupted: ${e.localizedMessage}")
                    }
                }

                override fun onConfigureFailed(session: CameraCaptureSession) {
                    onError("Camera2 session configuration failed on ${activeLens?.lensLabel}.")
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val configs = surfaces.map { OutputConfiguration(it) }
                val sessionConfig = SessionConfiguration(
                    SessionConfiguration.SESSION_REGULAR,
                    configs,
                    sessionExecutor,
                    callback
                )
                device.createCaptureSession(sessionConfig)
            } else {
                @Suppress("DEPRECATION")
                device.createCaptureSession(surfaces, callback, bgHandler)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error creating capture session", e)
            onError("Could not start Camera2 preview session.")
        }
    }

    private val repeatingCallback = object : CameraCaptureSession.CaptureCallback() {
        private var lastEmitMs = 0L

        override fun onCaptureCompleted(
            session: CameraCaptureSession,
            request: CaptureRequest,
            result: TotalCaptureResult
        ) {
            val now = SystemClock.elapsedRealtime()
            if (now - lastEmitMs < 200L) return
            lastEmitMs = now
            val iso = result.get(CaptureResult.SENSOR_SENSITIVITY) ?: return
            val expNs = result.get(CaptureResult.SENSOR_EXPOSURE_TIME) ?: 16_666_667L
            val focusDist = result.get(CaptureResult.LENS_FOCUS_DISTANCE) ?: 0f
            val gains = result.get(CaptureResult.COLOR_CORRECTION_GAINS)
            val approxK = if (gains != null && gains.blue > 0.01f) {
                (5600f * (gains.red / gains.blue)).toInt().coerceIn(2200, 9500)
            } else {
                activeSettings["wb_kelvin"].toInt()
            }
            onLiveReadout(LiveExposureReadout(iso, expNs, focusDist, approxK))
        }
    }

    override fun updateSettings(settings: CameraSettings) {
        activeSettings = settings
        val builder = previewRequestBuilder ?: return
        val session = captureSession ?: return
        if (cameraDevice == null) return
        try {
            applySettingsToBuilder(builder, settings, forStill = false)
            session.setRepeatingRequest(builder.build(), repeatingCallback, bgHandler)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to update live Camera2 params", e)
        }
    }

    override fun setCaptureModeVideo(enabled: Boolean) {
        if (isVideoMode == enabled) return
        isVideoMode = enabled
        updateSettings(activeSettings)
    }

    override fun setZoom(zoom: Float) {
        val maxZ = activeLens?.maxZoomRatio ?: 1f
        currentZoomRatio = zoom.coerceIn(1f, maxZ)
        updateSettings(activeSettings)
    }

    private fun applySettingsToBuilder(
        builder: CaptureRequest.Builder,
        settings: CameraSettings,
        forStill: Boolean
    ) {
        val lens = activeLens ?: return

        builder.set(CaptureRequest.CONTROL_MODE, CameraMetadata.CONTROL_MODE_AUTO)

        // Zoom (Android 11+ CONTROL_ZOOM_RATIO)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.set(CaptureRequest.CONTROL_ZOOM_RATIO, currentZoomRatio)
        }

        // Anti-banding
        val antiBanding = when (settings["exp_flicker_freq"].toInt()) {
            1 -> CameraMetadata.CONTROL_AE_ANTIBANDING_MODE_50HZ
            2 -> CameraMetadata.CONTROL_AE_ANTIBANDING_MODE_60HZ
            else -> CameraMetadata.CONTROL_AE_ANTIBANDING_MODE_AUTO
        }
        builder.set(CaptureRequest.CONTROL_AE_ANTIBANDING_MODE, antiBanding)

        // Exposure
        if (settings.autoExposure || !lens.supportsManualSensor) {
            builder.set(CaptureRequest.CONTROL_AE_MODE, CameraMetadata.CONTROL_AE_MODE_ON)
            builder.set(CaptureRequest.CONTROL_AE_LOCK, settings.aeLocked && lens.supportsAeLock)
            val steps = (settings["exp_ev"] / lens.aeCompStep.coerceAtLeast(0.05f)).roundToInt()
                .coerceIn(lens.aeCompMin, lens.aeCompMax)
            builder.set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION, steps)
        } else {
            builder.set(CaptureRequest.CONTROL_AE_MODE, CameraMetadata.CONTROL_AE_MODE_OFF)
            val iso = settings["exp_iso"].toInt().coerceIn(lens.isoMin, lens.isoMax)
            val shutterNs = (settings["exp_shutter_sec"] * 1_000_000_000f).toLong()
                .coerceIn(lens.exposureTimeMinNs, lens.exposureTimeMaxNs)
            builder.set(CaptureRequest.SENSOR_SENSITIVITY, iso)
            builder.set(CaptureRequest.SENSOR_EXPOSURE_TIME, shutterNs)
        }

        // Metering Mode (0=Matrix, 1=Center-weighted, 2=Spot)
        if (!forStill && settings.autoExposure) {
            val meterMode = settings["exp_metering_mode"].toInt()
            val frac = when (meterMode) {
                1 -> 0.45f
                2 -> 0.14f
                else -> 0f
            }
            if (frac > 0f) {
                val activeArray = runCatching {
                    cameraManager.getCameraCharacteristics(lens.cameraId)
                        .get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)
                }.getOrNull()
                if (activeArray != null) {
                    val w = (activeArray.width() * frac).toInt().coerceAtLeast(60)
                    val h = (activeArray.height() * frac).toInt().coerceAtLeast(60)
                    val cx = activeArray.centerX()
                    val cy = activeArray.centerY()
                    val rect = android.graphics.Rect(
                        (cx - w / 2).coerceAtLeast(activeArray.left),
                        (cy - h / 2).coerceAtLeast(activeArray.top),
                        (cx + w / 2).coerceAtMost(activeArray.right),
                        (cy + h / 2).coerceAtMost(activeArray.bottom)
                    )
                    builder.set(
                        CaptureRequest.CONTROL_AE_REGIONS,
                        arrayOf(android.hardware.camera2.params.MeteringRectangle(rect, if (meterMode == 2) 1000 else 750))
                    )
                }
            }
        }

        // Focus — NEVER send fake manual focus to fixed-focus front lens!
        if (lens.supportsManualFocus) {
            if (settings.autoFocus) {
                val afMode = when (settings["foc_mode"].toInt()) {
                    1 -> CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_VIDEO
                    2 -> CameraMetadata.CONTROL_AF_MODE_AUTO
                    3 -> CameraMetadata.CONTROL_AF_MODE_EDOF
                    else -> CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_PICTURE
                }
                builder.set(CaptureRequest.CONTROL_AF_MODE, afMode)
            } else {
                builder.set(CaptureRequest.CONTROL_AF_MODE, CameraMetadata.CONTROL_AF_MODE_OFF)
                val dist = settings["foc_distance"].coerceIn(0f, lens.minFocusDistanceDiopters)
                builder.set(CaptureRequest.LENS_FOCUS_DISTANCE, dist)
            }
        }

        // White balance & manual RGGB gains
        val wbPresetIdx = settings["wb_preset"].toInt()
        if (settings.autoWhiteBalance && wbPresetIdx == 0) {
            builder.set(CaptureRequest.CONTROL_AWB_MODE, CameraMetadata.CONTROL_AWB_MODE_AUTO)
            builder.set(CaptureRequest.CONTROL_AWB_LOCK, settings.awbLocked && lens.supportsAwbLock)
        } else if (!settings.autoWhiteBalance && lens.supportsManualWbGains) {
            builder.set(CaptureRequest.CONTROL_AWB_MODE, CameraMetadata.CONTROL_AWB_MODE_OFF)
            builder.set(CaptureRequest.COLOR_CORRECTION_MODE, CameraMetadata.COLOR_CORRECTION_MODE_TRANSFORM_MATRIX)
            val (r, g, b) = YuvFrameConverter.kelvinToGains(settings["wb_kelvin"], settings["wb_gain_r"], settings["wb_gain_g"], settings["wb_gain_b"])
            builder.set(CaptureRequest.COLOR_CORRECTION_GAINS, RggbChannelVector(r, g, g, b))
        } else {
            val awbMode = when (wbPresetIdx) {
                1 -> CameraMetadata.CONTROL_AWB_MODE_DAYLIGHT
                2 -> CameraMetadata.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT
                3 -> CameraMetadata.CONTROL_AWB_MODE_SHADE
                4 -> CameraMetadata.CONTROL_AWB_MODE_INCANDESCENT
                5 -> CameraMetadata.CONTROL_AWB_MODE_FLUORESCENT
                else -> CameraMetadata.CONTROL_AWB_MODE_AUTO
            }
            builder.set(CaptureRequest.CONTROL_AWB_MODE, awbMode)
        }

        // Optional ISP color correction transform matrix override (Flat / Log-Soft)
        val cctMode = settings["col_cct_override"].toInt()
        if (cctMode > 0 && lens.supportsManualWbGains) {
            val diag = if (cctMode == 1) 85 else 70
            val off = if (cctMode == 1) 75 else 150
            val den = 100
            val denOff = if (cctMode == 1) 1000 else 1000
            val elements = arrayOf(
                android.util.Rational(diag, den), android.util.Rational(off, denOff), android.util.Rational(off, denOff),
                android.util.Rational(off, denOff), android.util.Rational(diag, den), android.util.Rational(off, denOff),
                android.util.Rational(off, denOff), android.util.Rational(off, denOff), android.util.Rational(diag, den)
            )
            runCatching {
                builder.set(CaptureRequest.COLOR_CORRECTION_MODE, CameraMetadata.COLOR_CORRECTION_MODE_TRANSFORM_MATRIX)
                builder.set(CaptureRequest.COLOR_CORRECTION_TRANSFORM, android.hardware.camera2.params.ColorSpaceTransform(elements))
            }
        }

        // HAL edge/NR hints
        val edgeMode = when (settings["det_edge_mode"].toInt()) {
            0 -> CameraMetadata.EDGE_MODE_OFF
            2 -> if (forStill) CameraMetadata.EDGE_MODE_HIGH_QUALITY else CameraMetadata.EDGE_MODE_FAST
            else -> CameraMetadata.EDGE_MODE_FAST
        }
        builder.set(CaptureRequest.EDGE_MODE, edgeMode)

        val nrMode = when (settings["noi_hal_nr_mode"].toInt()) {
            0 -> CameraMetadata.NOISE_REDUCTION_MODE_OFF
            2 -> if (forStill) CameraMetadata.NOISE_REDUCTION_MODE_HIGH_QUALITY else CameraMetadata.NOISE_REDUCTION_MODE_FAST
            else -> CameraMetadata.NOISE_REDUCTION_MODE_FAST
        }
        builder.set(CaptureRequest.NOISE_REDUCTION_MODE, nrMode)

        val shadingMode = when (settings["det_shading_mode"].toInt()) {
            0 -> CameraMetadata.SHADING_MODE_OFF
            2 -> if (forStill) CameraMetadata.SHADING_MODE_HIGH_QUALITY else CameraMetadata.SHADING_MODE_FAST
            else -> CameraMetadata.SHADING_MODE_FAST
        }
        builder.set(CaptureRequest.SHADING_MODE, shadingMode)

        val hotPixelMode = if (settings["noi_hot_pixel"] >= 0.5f) {
            if (forStill) CameraMetadata.HOT_PIXEL_MODE_HIGH_QUALITY else CameraMetadata.HOT_PIXEL_MODE_FAST
        } else {
            CameraMetadata.HOT_PIXEL_MODE_OFF
        }
        builder.set(CaptureRequest.HOT_PIXEL_MODE, hotPixelMode)

        // EIS stabilization — Video mode only (preserve full sensor FOV for stills)
        if (lens.supportsEis) {
            val eisOn = isVideoMode && settings.eisEnabled && settings["vid_eis"] >= 0.5f
            builder.set(
                CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE,
                if (eisOn) CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_ON
                else CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_OFF
            )
        }

        // Flash/Torch
        if (lens.supportsFlash && !forStill) {
            val flashMode = if (settings.flashEnabled) CaptureRequest.FLASH_MODE_TORCH else CaptureRequest.FLASH_MODE_OFF
            builder.set(CaptureRequest.FLASH_MODE, flashMode)
        }

        // Target FPS range for smooth preview / video
        if (!forStill && isRecordingVideo.get()) {
            val fps = settings["vid_fps"].toInt().coerceIn(24, 30)
            builder.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, Range(fps, fps))
        }
    }

    /**
     * Captures a high-quality JPEG still for single non-bracketed shots, or 1..N YUV_420_888
     * computational frames using verified manual ISO/shutter brackets when [enableManualBracket] is true.
     */
    override suspend fun captureComputationalBurst(
        frameCount: Int,
        enableManualBracket: Boolean,
        bracketEvSpan: Float,
        baseIso: Int,
        baseShutterNs: Long,
        displayRotationDegrees: Int
    ): List<RawCapturedFrame> {
        val device = cameraDevice
        val session = captureSession
        val lens = activeLens
        if (device == null || session == null || lens == null) return emptyList()

        val count = frameCount.coerceIn(1, 12)
        val jReader = jpegReader
        if (count == 1 && !enableManualBracket && jReader != null) {
            val jpegFrame = captureSingleJpeg(device, session, jReader, lens, baseIso, baseShutterNs, displayRotationDegrees)
            if (jpegFrame != null) return listOf(jpegFrame)
        }

        val reader = yuvReader ?: return emptyList()
        return suspendCancellableCoroutine { cont ->
            val collected = mutableListOf<RawCapturedFrame>()
            val completed = AtomicBoolean(false)

            reader.setOnImageAvailableListener({ r ->
                var img: Image? = null
                try {
                    img = r.acquireNextImage() ?: return@setOnImageAvailableListener
                    val frame = YuvFrameConverter.fromImage(img, sensorOrientation, displayRotationDegrees, lens.isFront, baseIso, baseShutterNs)
                    synchronized(collected) {
                        collected.add(frame)
                        if (collected.size >= count && completed.compareAndSet(false, true)) {
                            r.setOnImageAvailableListener(null, null)
                            if (cont.isActive) cont.resume(collected.toList())
                        }
                    }
                } catch (t: Throwable) {
                    Log.e(TAG, "Error acquiring YUV frame", t)
                    if (completed.compareAndSet(false, true)) {
                        r.setOnImageAvailableListener(null, null)
                        val partial = synchronized(collected) { collected.toList() }
                        if (cont.isActive) cont.resume(partial)
                    }
                } finally {
                    img?.close()
                }
            }, bgHandler)

            try {
                val requests = (0 until count).map { i ->
                    val req = device.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE)
                    req.addTarget(reader.surface)
                    applySettingsToBuilder(req, activeSettings, forStill = true)

                    if (enableManualBracket && lens.supportsManualSensor && count >= 3) {
                        val offsetEv = CameraXEngine.computeBracketOffsetEv(i, count, bracketEvSpan)
                        req.set(CaptureRequest.CONTROL_AE_MODE, CameraMetadata.CONTROL_AE_MODE_OFF)
                        val mult = 2.0.pow(offsetEv.toDouble())
                        val targetShutter = (baseShutterNs * mult).toLong()
                            .coerceIn(lens.exposureTimeMinNs, minOf(lens.exposureTimeMaxNs, 250_000_000L))
                        val targetIso = if (offsetEv > 0f && targetShutter >= 250_000_000L) {
                            (baseIso * mult).toInt().coerceIn(lens.isoMin, lens.isoMax)
                        } else {
                            baseIso.coerceIn(lens.isoMin, lens.isoMax)
                        }
                        req.set(CaptureRequest.SENSOR_EXPOSURE_TIME, targetShutter)
                        req.set(CaptureRequest.SENSOR_SENSITIVITY, targetIso)
                    }
                    req.build()
                }

                session.captureBurst(
                    requests,
                    object : CameraCaptureSession.CaptureCallback() {
                        override fun onCaptureSequenceCompleted(
                            session: CameraCaptureSession,
                            sequenceId: Int,
                            frameNumber: Long
                        ) {
                            bgHandler?.postDelayed({
                                if (completed.compareAndSet(false, true)) {
                                    reader.setOnImageAvailableListener(null, null)
                                    if (cont.isActive) cont.resume(synchronized(collected) { collected.toList() })
                                }
                            }, 350L)
                        }
                    },
                    bgHandler
                )
            } catch (t: Throwable) {
                Log.e(TAG, "Burst capture failed", t)
                reader.setOnImageAvailableListener(null, null)
                if (completed.compareAndSet(false, true) && cont.isActive) cont.resume(emptyList())
            }
        }
    }

    private suspend fun captureSingleJpeg(
        device: CameraDevice,
        session: CameraCaptureSession,
        reader: ImageReader,
        lens: LensCapabilities,
        baseIso: Int,
        baseShutterNs: Long,
        displayRotationDegrees: Int
    ): RawCapturedFrame? = suspendCancellableCoroutine { cont ->
        val completed = AtomicBoolean(false)
        val timeoutRunnable = Runnable {
            if (completed.compareAndSet(false, true)) {
                reader.setOnImageAvailableListener(null, null)
                if (cont.isActive) cont.resume(null)
            }
        }
        bgHandler?.postDelayed(timeoutRunnable, 8500L)
        cont.invokeOnCancellation {
            bgHandler?.removeCallbacks(timeoutRunnable)
            reader.setOnImageAvailableListener(null, null)
        }

        reader.setOnImageAvailableListener({ r ->
            var img: Image? = null
            var decoded: RawCapturedFrame? = null
            try {
                img = r.acquireNextImage() ?: return@setOnImageAvailableListener
                val buf = img.planes[0].buffer
                val bytes = ByteArray(buf.remaining())
                buf.get(bytes)
                val rot = YuvFrameConverter.computeRotationDegrees(sensorOrientation, displayRotationDegrees, lens.isFront)
                decoded = CameraXEngine.decodeJpegBytesToRawFrame(bytes, rot, baseIso, baseShutterNs)
            } catch (t: Throwable) {
                Log.e(TAG, "Camera2 JPEG decode failed", t)
            } finally {
                img?.close()
            }
            bgHandler?.removeCallbacks(timeoutRunnable)
            reader.setOnImageAvailableListener(null, null)
            if (completed.compareAndSet(false, true) && cont.isActive) {
                cont.resume(decoded)
            }
        }, bgHandler)

        try {
            val req = device.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE)
            req.addTarget(reader.surface)
            applySettingsToBuilder(req, activeSettings, forStill = true)
            req.set(
                CaptureRequest.JPEG_QUALITY,
                activeSettings["cmp_jpeg_quality"].toInt().coerceIn(75, 100).toByte()
            )
            session.capture(req.build(), null, bgHandler)
        } catch (t: Throwable) {
            Log.e(TAG, "Camera2 JPEG capture request failed", t)
            bgHandler?.removeCallbacks(timeoutRunnable)
            reader.setOnImageAvailableListener(null, null)
            if (completed.compareAndSet(false, true) && cont.isActive) cont.resume(null)
        }
    }

    override fun startVideoRecording(outputFile: File, onStarted: () -> Unit, onPrepFailed: (String) -> Unit) {
        val device = cameraDevice ?: run {
            onPrepFailed("Camera not opened")
            return
        }
        val pSurface = previewSurface ?: run {
            onPrepFailed("Preview surface unavailable")
            return
        }
        val lens = activeLens ?: return

        val resChoice = activeSettings["vid_resolution"].toInt()
        val (width, height) = when (resChoice) {
            0 -> 1280 to 720
            2 -> 3840 to 2160
            else -> 1920 to 1080
        }
        val fps = activeSettings["vid_fps"].toInt().coerceIn(24, 30)
        val bitrate = (activeSettings["vid_bitrate_mbps"].toInt().coerceIn(8, 32)) * 1_000_000
        val useHevc = activeSettings["vid_codec"] >= 0.5f
        val muteAudio = activeSettings["vid_audio_mute"] >= 0.5f

        try {
            val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            recorder.apply {
                if (!muteAudio) {
                    setAudioSource(MediaRecorder.AudioSource.MIC)
                }
                setVideoSource(MediaRecorder.VideoSource.SURFACE)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setOutputFile(outputFile.absolutePath)
                setVideoEncodingBitRate(bitrate)
                setVideoFrameRate(fps)
                setVideoSize(width, height)
                setVideoEncoder(
                    if (useHevc && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N)
                        MediaRecorder.VideoEncoder.HEVC
                    else
                        MediaRecorder.VideoEncoder.H264
                )
                if (!muteAudio) {
                    setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                    setAudioEncodingBitRate(192_000)
                    setAudioSamplingRate(48_000)
                }
                setOrientationHint(if (lens.isFront) (sensorOrientation + 180) % 360 else sensorOrientation)
                prepare()
            }
            mediaRecorder = recorder
            currentVideoFile = outputFile
            isRecordingVideo.set(true)

            val recSurface = recorder.surface
            val builder = device.createCaptureRequest(CameraDevice.TEMPLATE_RECORD)
            builder.addTarget(pSurface)
            builder.addTarget(recSurface)
            applySettingsToBuilder(builder, activeSettings, forStill = false)
            builder.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, Range(fps, fps))

            val surfaces = listOf(pSurface, recSurface)
            val callback = object : CameraCaptureSession.StateCallback() {
                override fun onConfigured(session: CameraCaptureSession) {
                    captureSession = session
                    try {
                        session.setRepeatingRequest(builder.build(), repeatingCallback, bgHandler)
                        recorder.start()
                        onStarted()
                    } catch (e: Exception) {
                        Log.e(TAG, "Failed to start MediaRecorder", e)
                        releaseRecorder()
                        isRecordingVideo.set(false)
                        createPreviewSession()
                        onPrepFailed("Video start failed (${width}×${height}): ${e.localizedMessage}")
                    }
                }

                override fun onConfigureFailed(session: CameraCaptureSession) {
                    releaseRecorder()
                    isRecordingVideo.set(false)
                    createPreviewSession()
                    onPrepFailed("${width}×${height} recorder session rejected by HAL (use verified 1080p).")
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                device.createCaptureSession(
                    SessionConfiguration(
                        SessionConfiguration.SESSION_REGULAR,
                        surfaces.map { OutputConfiguration(it) },
                        sessionExecutor,
                        callback
                    )
                )
            } else {
                @Suppress("DEPRECATION")
                device.createCaptureSession(surfaces, callback, bgHandler)
            }
        } catch (e: Exception) {
            Log.e(TAG, "MediaRecorder prepare failed for ${width}×${height}", e)
            releaseRecorder()
            isRecordingVideo.set(false)
            onPrepFailed("${width}×${height} failed recorder preparation (verified: 1080p/30): ${e.localizedMessage}")
        }
    }

    override fun stopVideoRecording(onFinalized: (File?) -> Unit) {
        if (!isRecordingVideo.getAndSet(false)) {
            onFinalized(null)
            return
        }
        val file = currentVideoFile
        try {
            mediaRecorder?.stop()
        } catch (e: Exception) {
            Log.w(TAG, "MediaRecorder stop warning", e)
        } finally {
            releaseRecorder()
            currentVideoFile = null
            createPreviewSession()
        }
        onFinalized(file)
    }

    private fun releaseRecorder() {
        try {
            mediaRecorder?.reset()
            mediaRecorder?.release()
        } catch (_: Exception) {
        }
        mediaRecorder = null
    }

    override fun triggerTapToFocus(normX: Float, normY: Float) {
        val builder = previewRequestBuilder ?: return
        val session = captureSession ?: return
        val lens = activeLens ?: return
        if (!lens.supportsManualFocus && !lens.supportsAeLock) return
        try {
            val chars = cameraManager.getCameraCharacteristics(lens.cameraId)
            val activeArray = chars.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE) ?: return
            val cx = (normX.coerceIn(0f, 1f) * activeArray.width()).toInt()
            val cy = (normY.coerceIn(0f, 1f) * activeArray.height()).toInt()
            val half = (activeArray.width() * 0.08f).toInt().coerceAtLeast(80)
            val rect = android.graphics.Rect(
                (cx - half).coerceAtLeast(activeArray.left),
                (cy - half).coerceAtLeast(activeArray.top),
                (cx + half).coerceAtMost(activeArray.right),
                (cy + half).coerceAtMost(activeArray.bottom)
            )
            val region = android.hardware.camera2.params.MeteringRectangle(rect, 1000)
            builder.set(CaptureRequest.CONTROL_AE_REGIONS, arrayOf(region))
            if (lens.supportsManualFocus) {
                builder.set(CaptureRequest.CONTROL_AF_REGIONS, arrayOf(region))
                builder.set(CaptureRequest.CONTROL_AF_TRIGGER, CameraMetadata.CONTROL_AF_TRIGGER_START)
            }
            session.capture(builder.build(), null, bgHandler)
            builder.set(CaptureRequest.CONTROL_AF_TRIGGER, CameraMetadata.CONTROL_AF_TRIGGER_IDLE)
            session.setRepeatingRequest(builder.build(), repeatingCallback, bgHandler)
        } catch (e: Exception) {
            Log.w(TAG, "Tap focus failed", e)
        }
    }

    override fun closeSessionAndDevice() {
        isRecordingVideo.set(false)
        releaseRecorder()
        try { captureSession?.close() } catch (_: Exception) {}
        captureSession = null
        try { cameraDevice?.close() } catch (_: Exception) {}
        cameraDevice = null
        try { yuvReader?.close() } catch (_: Exception) {}
        yuvReader = null
        try { jpegReader?.close() } catch (_: Exception) {}
        jpegReader = null
        try { previewSurface?.release() } catch (_: Exception) {}
        previewSurface = null
    }

    override fun release() {
        closeSessionAndDevice()
        bgThread?.quitSafely()
        bgThread = null
        bgHandler = null
        sessionExecutor.shutdownNow()
    }

    private fun chooseOptimalPreviewSize(sizes: Array<out Size>, targetW: Int, targetH: Int): Size {
        if (sizes.isEmpty()) return Size(1280, 960)
        val candidates = sizes.filter { it.width <= 1920 && it.height <= 1440 }
        val pool = if (candidates.isNotEmpty()) candidates else sizes.toList()
        return pool.minByOrNull {
            abs(it.width - targetW) + abs(it.height - targetH)
        } ?: Size(1280, 960)
    }

    private fun chooseComputationalSize(sizes: Array<out Size>, targetW: Int, targetH: Int): Size {
        if (sizes.isEmpty()) return Size(1280, 960)
        // Prefer 4:3 computational sizes up to target to stay responsive & RAM-safe on MT6769
        val ratio43 = sizes.filter { abs(it.width.toFloat() / it.height - (4f / 3f)) < 0.08f && it.width <= targetW }
        return (if (ratio43.isNotEmpty()) ratio43 else sizes.toList())
            .maxByOrNull { it.width.toLong() * it.height.toLong() } ?: Size(1280, 960)
    }


    companion object {
        private const val TAG = "Camera2Engine"
    }
}
