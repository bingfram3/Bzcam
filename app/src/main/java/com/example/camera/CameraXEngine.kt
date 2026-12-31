package com.example.camera

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.hardware.camera2.params.MeteringRectangle
import android.hardware.camera2.params.RggbChannelVector
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.util.Range
import android.util.Size
import android.view.Surface
import androidx.annotation.OptIn
import androidx.camera.camera2.interop.Camera2CameraControl
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.camera2.interop.CaptureRequestOptions
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.DynamicRange
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceOrientedMeteringPointFactory
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import com.example.model.CameraSettings
import com.example.model.LensCapabilities
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.lang.ref.WeakReference
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Primary CameraX 1.5.0 engine with isolated Camera2Interop controls.
 * - Streams Preview into the existing OpenGL ES 3.2 CameraGlSurfaceView SurfaceTexture.
 * - Uses ImageCapture (MAXIMIZE_QUALITY / TEMPLATE_STILL_CAPTURE) for crisp single photos.
 * - Uses ImageAnalysis (YUV_420_888) for multi-frame burst & manual ISO/shutter HDR+ brackets.
 * - Uses VideoCapture<Recorder> for 720p/1080p/experimental-4K MP4 recording with EIS in Video mode only.
 */
@OptIn(ExperimentalCamera2Interop::class)
class CameraXEngine(
    private val context: Context,
    private val onError: (String) -> Unit,
    private val onOpenLatency: (Long) -> Unit,
    private val onLiveReadout: (LiveExposureReadout) -> Unit,
    private val onCameraOpened: (LensCapabilities) -> Unit,
    private val onPreviewSizeReady: (width: Int, height: Int, sensorOrientation: Int) -> Unit = { _, _, _ -> },
    private val onEngineUnavailable: (String) -> Unit = {}
) : CameraEngine {

    override val engineName: String = "CameraX + Camera2Interop"

    private val mainExecutor = ContextCompat.getMainExecutor(context)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val analysisExecutor = Executors.newSingleThreadExecutor()
    private val captureExecutor = Executors.newSingleThreadExecutor()

    private var lifecycleOwnerRef: WeakReference<LifecycleOwner>? = null
    private var cameraProvider: ProcessCameraProvider? = null
    private var camera: Camera? = null
    private var previewUseCase: Preview? = null
    private var imageCaptureUseCase: ImageCapture? = null
    private var imageAnalysisUseCase: ImageAnalysis? = null
    private var videoCaptureUseCase: VideoCapture<Recorder>? = null

    private var activeRecording: Recording? = null
    private var pendingVideoFile: File? = null
    private var pendingVideoFinalize: ((File?) -> Unit)? = null
    private val isRecordingVideo = AtomicBoolean(false)

    private var activeLens: LensCapabilities? = null
    private var activeSettings: CameraSettings = CameraSettings()
    private var previewSurfaceTexture: SurfaceTexture? = null
    private var lastPreviewRes: Size? = null
    private var sensorOrientation: Int = 90
    private var currentZoomRatio: Float = 1.0f
    private var openStartMs: Long = 0L
    private var isVideoMode: Boolean = false
    private var boundVideoResolution: Int = -1
    private val supportedVideoQualitiesCache = mutableMapOf<String, List<Quality>>()
    private val isReleased = AtomicBoolean(false)
    private var pendingOpenRequest: Triple<LensCapabilities, SurfaceTexture, CameraSettings>? = null

    private class BurstRequest(
        val targetCount: Int,
        val enableManualBracket: Boolean,
        val bracketEvSpan: Float,
        val baseIso: Int,
        val baseShutterNs: Long,
        val lens: LensCapabilities,
        val displayRotationDegrees: Int,
        val onComplete: (List<RawCapturedFrame>) -> Unit
    ) {
        val frames = mutableListOf<RawCapturedFrame>()
        val completed = AtomicBoolean(false)
        var settleFramesRemaining = if (enableManualBracket && lens.supportsManualSensor && targetCount >= 3) 2 else 0
    }

    private val activeBurst = AtomicReference<BurstRequest?>(null)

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

    override fun bindLifecycleOwner(owner: LifecycleOwner) {
        lifecycleOwnerRef = WeakReference(owner)
        pendingOpenRequest?.let { (lens, st, settings) ->
            if (!isReleased.get() && owner.lifecycle.currentState != Lifecycle.State.DESTROYED) {
                pendingOpenRequest = null
                openCamera(lens, st, settings)
            }
        }
    }

    override fun openCamera(
        lens: LensCapabilities,
        surfaceTexture: SurfaceTexture,
        settings: CameraSettings
    ) {
        if (isReleased.get()) return
        activeLens = lens
        activeSettings = settings
        previewSurfaceTexture = surfaceTexture
        openStartMs = SystemClock.elapsedRealtime()

        val owner = lifecycleOwnerRef?.get()
        if (owner == null || owner.lifecycle.currentState == Lifecycle.State.DESTROYED) {
            pendingOpenRequest = Triple(lens, surfaceTexture, settings)
            return
        }

        val existing = cameraProvider
        if (existing != null) {
            mainExecutor.execute { bindUseCases(existing, owner, lens, surfaceTexture, settings) }
            return
        }

        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            if (isReleased.get()) return@addListener
            try {
                val provider = future.get()
                cameraProvider = provider
                val currentOwner = lifecycleOwnerRef?.get()
                if (currentOwner == null || currentOwner.lifecycle.currentState == Lifecycle.State.DESTROYED) {
                    pendingOpenRequest = Triple(lens, surfaceTexture, settings)
                    return@addListener
                }
                bindUseCases(provider, currentOwner, lens, surfaceTexture, settings)
            } catch (e: Exception) {
                Log.e(TAG, "ProcessCameraProvider init failed — signaling fallback", e)
                onEngineUnavailable(e.localizedMessage ?: "CameraX initialization failed.")
            }
        }, mainExecutor)
    }

    private fun bindUseCases(
        provider: ProcessCameraProvider,
        owner: LifecycleOwner,
        lens: LensCapabilities,
        surfaceTexture: SurfaceTexture,
        settings: CameraSettings
    ) {
        if (isReleased.get() || owner.lifecycle.currentState == Lifecycle.State.DESTROYED) return
        stopVideoRecording {}

        val selector = buildCameraSelector(provider, lens)
        val previewResSelector = ResolutionSelector.Builder()
            .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
            .setResolutionStrategy(
                ResolutionStrategy(Size(1280, 960), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)
            )
            .build()

        val previewBuilder = Preview.Builder()
            .setResolutionSelector(previewResSelector)
        Camera2Interop.Extender(previewBuilder)
            .setSessionCaptureCallback(repeatingCallback)

        val preview = previewBuilder.build()
        preview.setSurfaceProvider(mainExecutor) { request ->
            val st = previewSurfaceTexture ?: run {
                request.willNotProvideSurface()
                return@setSurfaceProvider
            }
            val res = request.resolution
            lastPreviewRes = res
            st.setDefaultBufferSize(res.width, res.height)
            val surface = Surface(st)
            onPreviewSizeReady(res.width, res.height, sensorOrientation)
            request.provideSurface(surface, mainExecutor) {
                try {
                    surface.release()
                } catch (_: Exception) {
                }
            }
        }

        val imageCapture: ImageCapture? = if (!isVideoMode) {
            val captureResSelector = ResolutionSelector.Builder()
                .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                .setResolutionStrategy(ResolutionStrategy.HIGHEST_AVAILABLE_STRATEGY)
                .build()
            ImageCapture.Builder()
                .setResolutionSelector(captureResSelector)
                .setCaptureMode(
                    if (settings.autoExposure) ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY
                    else ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY
                )
                .setFlashMode(ImageCapture.FLASH_MODE_OFF)
                .build()
        } else {
            null
        }

        val analysisResSelector = ResolutionSelector.Builder()
            .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
            .setResolutionStrategy(
                ResolutionStrategy(Size(1920, 1440), ResolutionStrategy.FALLBACK_RULE_CLOSEST_LOWER_THEN_HIGHER)
            )
            .build()

        val analysis = ImageAnalysis.Builder()
            .setResolutionSelector(analysisResSelector)
            .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_YUV_420_888)
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()
        analysis.setAnalyzer(analysisExecutor) { proxy ->
            handleAnalysisFrame(proxy)
        }

        try {
            provider.unbindAll()

            var videoCapture: VideoCapture<Recorder>? = null
            val boundCamera: Camera = if (isVideoMode) {
                val baseCam = provider.bindToLifecycle(owner, selector, preview, analysis)
                val supported = supportedVideoQualitiesCache.getOrPut(lens.cameraId) {
                    runCatching {
                        Recorder.getVideoCapabilities(baseCam.cameraInfo)
                            .getSupportedQualities(DynamicRange.SDR)
                    }.getOrDefault(emptyList())
                }
                videoCapture = if (supported.isNotEmpty()) {
                    buildVideoCapture(settings, supported)
                } else {
                    Log.w(TAG, "No supported SDR EncoderProfiles on ${lens.lensLabel}; skipping VideoCapture bind")
                    null
                }
                val vc = videoCapture
                if (vc != null) {
                    try {
                        provider.unbindAll()
                        provider.bindToLifecycle(owner, selector, preview, analysis, vc)
                    } catch (e: IllegalArgumentException) {
                        Log.w(TAG, "3-stream video binding unsupported; retrying Preview + VideoCapture", e)
                        try {
                            provider.unbindAll()
                            provider.bindToLifecycle(owner, selector, preview, vc)
                        } catch (e2: IllegalArgumentException) {
                            Log.w(TAG, "VideoCapture unsupported; falling back to Preview + ImageAnalysis", e2)
                            provider.unbindAll()
                            provider.bindToLifecycle(owner, selector, preview, analysis)
                        }
                    }
                } else {
                    baseCam
                }
            } else if (imageCapture != null) {
                try {
                    provider.bindToLifecycle(owner, selector, preview, imageCapture, analysis)
                } catch (e: IllegalArgumentException) {
                    Log.w(TAG, "3-stream still binding unsupported; binding Preview + ImageCapture", e)
                    provider.unbindAll()
                    provider.bindToLifecycle(owner, selector, preview, imageCapture)
                }
            } else {
                provider.bindToLifecycle(owner, selector, preview, analysis)
            }

            camera = boundCamera
            previewUseCase = preview
            imageCaptureUseCase = if (imageCapture != null && provider.isBound(imageCapture)) imageCapture else null
            imageAnalysisUseCase = if (provider.isBound(analysis)) analysis else null
            videoCaptureUseCase = if (videoCapture != null && provider.isBound(videoCapture)) videoCapture else null
            boundVideoResolution = if (videoCaptureUseCase != null) settings["vid_resolution"].toInt() else -1
            sensorOrientation = boundCamera.cameraInfo.sensorRotationDegrees
            lastPreviewRes?.let { onPreviewSizeReady(it.width, it.height, sensorOrientation) }

            applyCaptureRequestOptions(settings, overrideExposure = null)
            applyZoomInternal(currentZoomRatio)

            val latency = SystemClock.elapsedRealtime() - openStartMs
            onOpenLatency(latency)
            onCameraOpened(lens)
        } catch (e: Exception) {
            Log.e(TAG, "CameraX bindToLifecycle failed", e)
            onError(e.localizedMessage ?: "Failed to bind CameraX session on ${lens.lensLabel}.")
        }
    }

    private fun buildCameraSelector(provider: ProcessCameraProvider, lens: LensCapabilities): CameraSelector {
        return CameraSelector.Builder()
            .addCameraFilter { cameraInfos ->
                val exact = cameraInfos.filter { info ->
                    runCatching { Camera2CameraInfo.from(info).cameraId == lens.cameraId }.getOrDefault(false)
                }
                if (exact.isNotEmpty()) {
                    exact
                } else {
                    val targetFacing = if (lens.isFront) CameraSelector.LENS_FACING_FRONT else CameraSelector.LENS_FACING_BACK
                    val facingMatch = cameraInfos.filter { it.lensFacing == targetFacing }
                    if (facingMatch.isNotEmpty()) facingMatch else cameraInfos
                }
            }
            .build()
    }

    private fun buildVideoCapture(
        settings: CameraSettings,
        supportedQualities: List<Quality>
    ): VideoCapture<Recorder> {
        val desiredQuality = when (settings["vid_resolution"].toInt()) {
            0 -> Quality.HD
            2 -> Quality.UHD
            else -> Quality.FHD
        }
        val selectedQuality = if (desiredQuality in supportedQualities) {
            desiredQuality
        } else if (Quality.FHD in supportedQualities) {
            Quality.FHD
        } else {
            supportedQualities.first()
        }
        val qualitySelector = QualitySelector.from(
            selectedQuality,
            FallbackStrategy.lowerQualityOrHigherThan(Quality.FHD)
        )
        val bitrate = (settings["vid_bitrate_mbps"].toInt().coerceIn(8, 32)) * 1_000_000
        val recorder = Recorder.Builder()
            .setQualitySelector(qualitySelector)
            .setTargetVideoEncodingBitRate(bitrate)
            .build()
        return VideoCapture.withOutput(recorder)
    }

    override fun setCaptureModeVideo(enabled: Boolean) {
        if (isVideoMode == enabled) return
        isVideoMode = enabled
        val provider = cameraProvider ?: return
        val owner = lifecycleOwnerRef?.get() ?: return
        val lens = activeLens ?: return
        val st = previewSurfaceTexture ?: return
        if (owner.lifecycle.currentState == Lifecycle.State.DESTROYED || isReleased.get()) return
        mainExecutor.execute {
            bindUseCases(provider, owner, lens, st, activeSettings)
        }
    }

    override fun updateSettings(settings: CameraSettings) {
        val prevRes = activeSettings["vid_resolution"].toInt()
        val nextRes = settings["vid_resolution"].toInt()
        activeSettings = settings
        if (isVideoMode && nextRes != prevRes && nextRes != boundVideoResolution) {
            val provider = cameraProvider
            val owner = lifecycleOwnerRef?.get()
            val lens = activeLens
            val st = previewSurfaceTexture
            if (provider != null && owner != null && lens != null && st != null &&
                owner.lifecycle.currentState != Lifecycle.State.DESTROYED && !isReleased.get()
            ) {
                mainExecutor.execute { bindUseCases(provider, owner, lens, st, settings) }
                return
            }
        }
        applyCaptureRequestOptions(settings, overrideExposure = null)
    }

    override fun setZoom(zoom: Float) {
        val maxZ = activeLens?.maxZoomRatio ?: 1f
        currentZoomRatio = zoom.coerceIn(1f, maxZ)
        applyZoomInternal(currentZoomRatio)
    }

    private fun applyZoomInternal(ratio: Float) {
        val cam = camera ?: return
        val zoomState = cam.cameraInfo.zoomState.value
        val clamped = if (zoomState != null) {
            ratio.coerceIn(zoomState.minZoomRatio, zoomState.maxZoomRatio)
        } else {
            ratio.coerceAtLeast(1f)
        }
        cam.cameraControl.setZoomRatio(clamped)
    }

    private fun applyCaptureRequestOptions(
        settings: CameraSettings,
        overrideExposure: Pair<Int, Long>?
    ) {
        val cam = camera ?: return
        val lens = activeLens ?: return
        val optionsBuilder = CaptureRequestOptions.Builder()
            .setCaptureRequestOption(CaptureRequest.CONTROL_MODE, CameraMetadata.CONTROL_MODE_AUTO)

        // Anti-banding
        val antiBanding = when (settings["exp_flicker_freq"].toInt()) {
            1 -> CameraMetadata.CONTROL_AE_ANTIBANDING_MODE_50HZ
            2 -> CameraMetadata.CONTROL_AE_ANTIBANDING_MODE_60HZ
            else -> CameraMetadata.CONTROL_AE_ANTIBANDING_MODE_AUTO
        }
        optionsBuilder.setCaptureRequestOption(CaptureRequest.CONTROL_AE_ANTIBANDING_MODE, antiBanding)

        // Exposure / Manual ISO + Shutter (or temporary bracket override)
        if (overrideExposure != null && lens.supportsManualSensor) {
            optionsBuilder
                .setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CameraMetadata.CONTROL_AE_MODE_OFF)
                .setCaptureRequestOption(CaptureRequest.SENSOR_SENSITIVITY, overrideExposure.first.coerceIn(lens.isoMin, lens.isoMax))
                .setCaptureRequestOption(
                    CaptureRequest.SENSOR_EXPOSURE_TIME,
                    overrideExposure.second.coerceIn(lens.exposureTimeMinNs, minOf(lens.exposureTimeMaxNs, 250_000_000L))
                )
        } else if (settings.autoExposure || !lens.supportsManualSensor) {
            optionsBuilder
                .setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CameraMetadata.CONTROL_AE_MODE_ON)
                .setCaptureRequestOption(CaptureRequest.CONTROL_AE_LOCK, settings.aeLocked && lens.supportsAeLock)
            val steps = (settings["exp_ev"] / lens.aeCompStep.coerceAtLeast(0.05f)).roundToInt()
                .coerceIn(lens.aeCompMin, lens.aeCompMax)
            optionsBuilder.setCaptureRequestOption(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION, steps)
        } else {
            val iso = settings["exp_iso"].toInt().coerceIn(lens.isoMin, lens.isoMax)
            val shutterNs = (settings["exp_shutter_sec"] * 1_000_000_000f).toLong()
                .coerceIn(lens.exposureTimeMinNs, lens.exposureTimeMaxNs)
            optionsBuilder
                .setCaptureRequestOption(CaptureRequest.CONTROL_AE_MODE, CameraMetadata.CONTROL_AE_MODE_OFF)
                .setCaptureRequestOption(CaptureRequest.SENSOR_SENSITIVITY, iso)
                .setCaptureRequestOption(CaptureRequest.SENSOR_EXPOSURE_TIME, shutterNs)
        }

        // Metering Mode (0=Matrix, 1=Center-weighted, 2=Spot) via CONTROL_AE_REGIONS
        if (overrideExposure == null && settings.autoExposure) {
            val activeArray = runCatching {
                Camera2CameraInfo.from(cam.cameraInfo)
                    .getCameraCharacteristic(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE)
            }.getOrNull()
            if (activeArray != null) {
                val meterMode = settings["exp_metering_mode"].toInt()
                val frac = when (meterMode) {
                    1 -> 0.45f // Center-weighted box
                    2 -> 0.14f // Tight spot box
                    else -> 0f // Matrix = full frame default
                }
                if (frac > 0f) {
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
                    optionsBuilder.setCaptureRequestOption(
                        CaptureRequest.CONTROL_AE_REGIONS,
                        arrayOf(MeteringRectangle(rect, if (meterMode == 2) 1000 else 750))
                    )
                }
            }
        }

        // Focus — NEVER send manual focus distance to fixed-focus front lens (KL5 safety!)
        if (lens.supportsManualFocus) {
            if (settings.autoFocus) {
                val afMode = when (settings["foc_mode"].toInt()) {
                    1 -> CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_VIDEO
                    2 -> CameraMetadata.CONTROL_AF_MODE_AUTO
                    3 -> CameraMetadata.CONTROL_AF_MODE_EDOF
                    else -> CameraMetadata.CONTROL_AF_MODE_CONTINUOUS_PICTURE
                }
                optionsBuilder.setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, afMode)
            } else {
                val dist = settings["foc_distance"].coerceIn(0f, lens.minFocusDistanceDiopters)
                optionsBuilder
                    .setCaptureRequestOption(CaptureRequest.CONTROL_AF_MODE, CameraMetadata.CONTROL_AF_MODE_OFF)
                    .setCaptureRequestOption(CaptureRequest.LENS_FOCUS_DISTANCE, dist)
            }
        }

        // White balance & manual RGGB gains
        val wbPresetIdx = settings["wb_preset"].toInt()
        if (settings.autoWhiteBalance && wbPresetIdx == 0) {
            optionsBuilder
                .setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, CameraMetadata.CONTROL_AWB_MODE_AUTO)
                .setCaptureRequestOption(CaptureRequest.CONTROL_AWB_LOCK, settings.awbLocked && lens.supportsAwbLock)
        } else if (!settings.autoWhiteBalance && lens.supportsManualWbGains) {
            val (r, g, b) = YuvFrameConverter.kelvinToGains(
                settings["wb_kelvin"], settings["wb_gain_r"], settings["wb_gain_g"], settings["wb_gain_b"]
            )
            optionsBuilder
                .setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, CameraMetadata.CONTROL_AWB_MODE_OFF)
                .setCaptureRequestOption(CaptureRequest.COLOR_CORRECTION_MODE, CameraMetadata.COLOR_CORRECTION_MODE_TRANSFORM_MATRIX)
                .setCaptureRequestOption(CaptureRequest.COLOR_CORRECTION_GAINS, RggbChannelVector(r, g, g, b))
        } else {
            val awbMode = when (wbPresetIdx) {
                1 -> CameraMetadata.CONTROL_AWB_MODE_DAYLIGHT
                2 -> CameraMetadata.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT
                3 -> CameraMetadata.CONTROL_AWB_MODE_SHADE
                4 -> CameraMetadata.CONTROL_AWB_MODE_INCANDESCENT
                5 -> CameraMetadata.CONTROL_AWB_MODE_FLUORESCENT
                else -> CameraMetadata.CONTROL_AWB_MODE_AUTO
            }
            optionsBuilder.setCaptureRequestOption(CaptureRequest.CONTROL_AWB_MODE, awbMode)
        }

        // Optional ISP color correction transform matrix override (Flat / Log-Soft)
        val cctMode = settings["col_cct_override"].toInt()
        if (cctMode > 0 && lens.supportsManualWbGains) {
            val diag = if (cctMode == 1) 85 else 70
            val off = if (cctMode == 1) 75 else 150
            val elements = arrayOf(
                android.util.Rational(diag, 100), android.util.Rational(off, 1000), android.util.Rational(off, 1000),
                android.util.Rational(off, 1000), android.util.Rational(diag, 100), android.util.Rational(off, 1000),
                android.util.Rational(off, 1000), android.util.Rational(off, 1000), android.util.Rational(diag, 100)
            )
            runCatching {
                optionsBuilder
                    .setCaptureRequestOption(CaptureRequest.COLOR_CORRECTION_MODE, CameraMetadata.COLOR_CORRECTION_MODE_TRANSFORM_MATRIX)
                    .setCaptureRequestOption(CaptureRequest.COLOR_CORRECTION_TRANSFORM, android.hardware.camera2.params.ColorSpaceTransform(elements))
            }
        }

        // Edge / HAL NR modes
        val edgeMode = when (settings["det_edge_mode"].toInt()) {
            0 -> CameraMetadata.EDGE_MODE_OFF
            else -> CameraMetadata.EDGE_MODE_FAST
        }
        optionsBuilder.setCaptureRequestOption(CaptureRequest.EDGE_MODE, edgeMode)

        val nrMode = when (settings["noi_hal_nr_mode"].toInt()) {
            0 -> CameraMetadata.NOISE_REDUCTION_MODE_OFF
            else -> CameraMetadata.NOISE_REDUCTION_MODE_FAST
        }
        optionsBuilder.setCaptureRequestOption(CaptureRequest.NOISE_REDUCTION_MODE, nrMode)

        // Lens shading correction & hot-pixel suppression
        val shadingMode = when (settings["det_shading_mode"].toInt()) {
            0 -> CameraMetadata.SHADING_MODE_OFF
            else -> CameraMetadata.SHADING_MODE_FAST
        }
        optionsBuilder.setCaptureRequestOption(CaptureRequest.SHADING_MODE, shadingMode)

        val hotPixelMode = if (settings["noi_hot_pixel"] >= 0.5f) {
            CameraMetadata.HOT_PIXEL_MODE_FAST
        } else {
            CameraMetadata.HOT_PIXEL_MODE_OFF
        }
        optionsBuilder.setCaptureRequestOption(CaptureRequest.HOT_PIXEL_MODE, hotPixelMode)

        // EIS stabilization — Video mode ONLY (still mode uses full uncropped sensor FOV!)
        if (lens.supportsEis) {
            val eisOn = isVideoMode && settings.eisEnabled && settings["vid_eis"] >= 0.5f
            optionsBuilder.setCaptureRequestOption(
                CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE,
                if (eisOn) CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_ON
                else CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_OFF
            )
        }

        // Torch/Flash (uses Android 13+ hardware strength levels when exposed by HAL)
        if (lens.supportsFlash) {
            if (settings.flashEnabled && lens.maxTorchStrengthLevel > 1 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val norm = settings["exp_flash_strength"].coerceIn(0.05f, 1f)
                val level = (norm * lens.maxTorchStrengthLevel).roundToInt().coerceIn(1, lens.maxTorchStrengthLevel)
                val cm = context.getSystemService(CameraManager::class.java)
                val ok = runCatching {
                    cm?.turnOnTorchWithStrengthLevel(lens.cameraId, level)
                    true
                }.getOrDefault(false)
                if (!ok) cam.cameraControl.enableTorch(true)
            } else {
                cam.cameraControl.enableTorch(settings.flashEnabled)
            }
        }

        // Target FPS range when recording
        if (isRecordingVideo.get()) {
            val fps = settings["vid_fps"].toInt().coerceIn(24, 30)
            optionsBuilder.setCaptureRequestOption(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, Range(fps, fps))
        }

        try {
            Camera2CameraControl.from(cam.cameraControl)
                .setCaptureRequestOptions(optionsBuilder.build())
        } catch (e: Exception) {
            Log.w(TAG, "Failed to push CaptureRequestOptions", e)
        }
    }

    override fun triggerTapToFocus(normX: Float, normY: Float) {
        val cam = camera ?: return
        val lens = activeLens ?: return
        if (!lens.supportsManualFocus && !lens.supportsAeLock) return

        val factory = SurfaceOrientedMeteringPointFactory(1f, 1f)
        val point = factory.createPoint(normX.coerceIn(0f, 1f), normY.coerceIn(0f, 1f))
        val flags = if (lens.supportsManualFocus) {
            FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE
        } else {
            FocusMeteringAction.FLAG_AE
        }
        val action = FocusMeteringAction.Builder(point, flags).build()
        cam.cameraControl.startFocusAndMetering(action)
    }

    override suspend fun captureComputationalBurst(
        frameCount: Int,
        enableManualBracket: Boolean,
        bracketEvSpan: Float,
        baseIso: Int,
        baseShutterNs: Long,
        displayRotationDegrees: Int
    ): List<RawCapturedFrame> {
        val lens = activeLens
        if (camera == null || lens == null) return emptyList()

        val count = frameCount.coerceIn(1, 12)
        val imgCap = imageCaptureUseCase
        if ((count == 1 && !enableManualBracket && imgCap != null) || (imageAnalysisUseCase == null && imgCap != null)) {
            val still = captureSingleImageCapture(imgCap, baseIso, baseShutterNs)
            if (still != null) return listOf(still)
        }

        if (imageAnalysisUseCase == null) return emptyList()

        return suspendCancellableCoroutine { cont ->
            val timeoutRunnable = Runnable {
                val req = activeBurst.getAndSet(null) ?: return@Runnable
                if (req.completed.compareAndSet(false, true)) {
                    applyCaptureRequestOptions(activeSettings, overrideExposure = null)
                    val out = synchronized(req.frames) { req.frames.toList() }
                    if (cont.isActive) cont.resume(out)
                }
            }

            val request = BurstRequest(
                targetCount = count,
                enableManualBracket = enableManualBracket,
                bracketEvSpan = bracketEvSpan,
                baseIso = baseIso,
                baseShutterNs = baseShutterNs,
                lens = lens,
                displayRotationDegrees = displayRotationDegrees,
                onComplete = { frames ->
                    mainHandler.removeCallbacks(timeoutRunnable)
                    applyCaptureRequestOptions(activeSettings, overrideExposure = null)
                    if (cont.isActive) cont.resume(frames)
                }
            )

            activeBurst.set(request)
            if (enableManualBracket && lens.supportsManualSensor && count >= 3) {
                applyBracketStep(request, stepIndex = 0)
            }
            mainHandler.postDelayed(timeoutRunnable, BURST_TIMEOUT_MS)

            cont.invokeOnCancellation {
                mainHandler.removeCallbacks(timeoutRunnable)
                if (activeBurst.compareAndSet(request, null)) {
                    applyCaptureRequestOptions(activeSettings, overrideExposure = null)
                }
            }
        }
    }

    private suspend fun captureSingleImageCapture(
        imgCap: ImageCapture,
        baseIso: Int,
        baseShutterNs: Long
    ): RawCapturedFrame? = suspendCancellableCoroutine { cont ->
        val finished = AtomicBoolean(false)
        val timeoutRunnable = Runnable {
            if (finished.compareAndSet(false, true) && cont.isActive) {
                cont.resume(null)
            }
        }
        mainHandler.postDelayed(timeoutRunnable, STILL_CAPTURE_TIMEOUT_MS)
        cont.invokeOnCancellation {
            mainHandler.removeCallbacks(timeoutRunnable)
            finished.set(true)
        }

        try {
            imgCap.takePicture(
                captureExecutor,
                object : ImageCapture.OnImageCapturedCallback() {
                    override fun onCaptureSuccess(image: ImageProxy) {
                        var decoded: RawCapturedFrame? = null
                        try {
                            val rot = image.imageInfo.rotationDegrees
                            val buf = image.planes[0].buffer
                            val bytes = ByteArray(buf.remaining())
                            buf.get(bytes)
                            decoded = decodeJpegBytesToRawFrame(bytes, rot, baseIso, baseShutterNs)
                        } catch (t: Throwable) {
                            Log.e(TAG, "ImageCapture decode failed", t)
                        } finally {
                            image.close()
                        }
                        mainHandler.removeCallbacks(timeoutRunnable)
                        if (finished.compareAndSet(false, true) && cont.isActive) {
                            cont.resume(decoded)
                        }
                    }

                    override fun onError(exception: ImageCaptureException) {
                        Log.w(TAG, "ImageCapture failed (${exception.imageCaptureError}); falling back if available", exception)
                        mainHandler.removeCallbacks(timeoutRunnable)
                        if (finished.compareAndSet(false, true) && cont.isActive) {
                            cont.resume(null)
                        }
                    }
                }
            )
        } catch (t: Throwable) {
            Log.e(TAG, "takePicture threw", t)
            mainHandler.removeCallbacks(timeoutRunnable)
            if (finished.compareAndSet(false, true) && cont.isActive) {
                cont.resume(null)
            }
        }
    }

    private fun applyBracketStep(req: BurstRequest, stepIndex: Int) {
        val offsetEv = computeBracketOffsetEv(stepIndex, req.targetCount, req.bracketEvSpan)
        val mult = 2.0.pow(offsetEv.toDouble())
        val targetShutter = (req.baseShutterNs * mult).toLong()
            .coerceIn(req.lens.exposureTimeMinNs, minOf(req.lens.exposureTimeMaxNs, 250_000_000L))
        val targetIso = if (offsetEv > 0f && targetShutter >= 250_000_000L) {
            (req.baseIso * mult).toInt().coerceIn(req.lens.isoMin, req.lens.isoMax)
        } else {
            req.baseIso.coerceIn(req.lens.isoMin, req.lens.isoMax)
        }
        applyCaptureRequestOptions(activeSettings, overrideExposure = targetIso to targetShutter)
    }

    private fun handleAnalysisFrame(proxy: ImageProxy) {
        try {
            proxy.use { image ->
                val req = activeBurst.get() ?: return
                if (req.completed.get()) return
                if (req.settleFramesRemaining > 0) {
                    req.settleFramesRemaining--
                    return
                }

                val rot = image.imageInfo.rotationDegrees
                val frame = YuvFrameConverter.fromImageProxy(image, rot, req.baseIso, req.baseShutterNs)
                val doneFrames: List<RawCapturedFrame>? = synchronized(req.frames) {
                    if (req.frames.size < req.targetCount) {
                        req.frames.add(frame)
                    }
                    if (req.frames.size >= req.targetCount) {
                        req.frames.toList()
                    } else {
                        if (req.enableManualBracket && req.lens.supportsManualSensor && req.targetCount >= 3) {
                            req.settleFramesRemaining = 1
                            val nextIdx = req.frames.size
                            mainHandler.post { applyBracketStep(req, nextIdx) }
                        }
                        null
                    }
                }

                if (doneFrames != null && req.completed.compareAndSet(false, true)) {
                    activeBurst.compareAndSet(req, null)
                    req.onComplete(doneFrames)
                }
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Analysis frame error (recovering burst safely)", t)
            val req = activeBurst.getAndSet(null)
            if (req != null && req.completed.compareAndSet(false, true)) {
                val partial = synchronized(req.frames) { req.frames.toList() }
                req.onComplete(partial)
            }
        }
    }

    @SuppressLint("MissingPermission")
    override fun startVideoRecording(
        outputFile: File,
        onStarted: () -> Unit,
        onPrepFailed: (String) -> Unit
    ) {
        val vc = videoCaptureUseCase ?: run {
            onPrepFailed("Video capture stream unavailable on this device configuration.")
            return
        }
        if (isRecordingVideo.get()) {
            onPrepFailed("Recording is already active.")
            return
        }

        val muteAudio = activeSettings["vid_audio_mute"] >= 0.5f
        val hasAudioPerm = ContextCompat.checkSelfPermission(
            context, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        var startedNotified = false

        try {
            pendingVideoFile = outputFile
            val outputOptions = FileOutputOptions.Builder(outputFile).build()
            var pending = vc.output.prepareRecording(context, outputOptions)
            if (!muteAudio && hasAudioPerm) {
                pending = pending.withAudioEnabled()
            }

            isRecordingVideo.set(true)
            applyCaptureRequestOptions(activeSettings, overrideExposure = null)

            activeRecording = pending.start(mainExecutor) { event ->
                when (event) {
                    is VideoRecordEvent.Start -> {
                        startedNotified = true
                        onStarted()
                    }
                    is VideoRecordEvent.Finalize -> {
                        isRecordingVideo.set(false)
                        activeRecording = null
                        applyCaptureRequestOptions(activeSettings, overrideExposure = null)
                        val file = pendingVideoFile
                        pendingVideoFile = null
                        val finalizeCb = pendingVideoFinalize
                        pendingVideoFinalize = null

                        if (event.hasError()) {
                            Log.w(TAG, "CameraX VideoRecordEvent error=${event.error}", event.cause)
                            if (!startedNotified) {
                                onPrepFailed("Video capture failed (error ${event.error}).")
                            }
                            finalizeCb?.invoke(null)
                        } else {
                            finalizeCb?.invoke(file)
                        }
                    }
                    else -> Unit
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "CameraX startVideoRecording failed", e)
            isRecordingVideo.set(false)
            activeRecording = null
            pendingVideoFile = null
            onPrepFailed("Video start failed: ${e.localizedMessage}")
        }
    }

    override fun stopVideoRecording(onFinalized: (File?) -> Unit) {
        val recording = activeRecording
        if (recording == null || !isRecordingVideo.get()) {
            onFinalized(null)
            return
        }
        pendingVideoFinalize = onFinalized
        try {
            recording.stop()
        } catch (e: Exception) {
            Log.w(TAG, "CameraX stopVideoRecording warning", e)
            isRecordingVideo.set(false)
            activeRecording = null
            pendingVideoFinalize = null
            onFinalized(pendingVideoFile)
            pendingVideoFile = null
        }
    }

    override fun closeSessionAndDevice() {
        val activeReq = activeBurst.getAndSet(null)
        if (activeReq != null && activeReq.completed.compareAndSet(false, true)) {
            activeReq.onComplete(emptyList())
        }
        stopVideoRecording {}
        camera = null
        previewUseCase = null
        imageCaptureUseCase = null
        imageAnalysisUseCase = null
        videoCaptureUseCase = null
        val provider = cameraProvider ?: return
        mainHandler.post {
            try {
                provider.unbindAll()
            } catch (_: Exception) {
            }
        }
    }

    override fun release() {
        if (!isReleased.compareAndSet(false, true)) return
        closeSessionAndDevice()
        analysisExecutor.shutdownNow()
        captureExecutor.shutdownNow()
    }

    companion object {
        private const val TAG = "CameraXEngine"
        private const val BURST_TIMEOUT_MS = 9500L
        private const val STILL_CAPTURE_TIMEOUT_MS = 10000L
        private const val MAX_STILL_PIXELS = 16_000_000L

        internal fun computeBracketOffsetEv(stepIndex: Int, totalFrames: Int, evSpan: Float): Float {
            if (totalFrames <= 1) return 0f
            val frac = stepIndex.toFloat() / (totalFrames - 1).toFloat()
            return (frac - 0.5f) * evSpan
        }

        internal fun decodeJpegBytesToRawFrame(
            bytes: ByteArray,
            rotationDegrees: Int,
            iso: Int,
            shutterNs: Long
        ): RawCapturedFrame? {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOpts)
            val rawW = boundsOpts.outWidth
            val rawH = boundsOpts.outHeight
            if (rawW <= 0 || rawH <= 0) return null

            var sampleSize = 1
            while ((rawW.toLong() / sampleSize) * (rawH.toLong() / sampleSize) > MAX_STILL_PIXELS) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts) ?: return null
            return try {
                val w = bmp.width
                val h = bmp.height
                val pixels = IntArray(w * h)
                bmp.getPixels(pixels, 0, w, 0, 0, w, h)
                var lumaSum = 0.0
                var lumaSamples = 0
                var i = 0
                while (i < pixels.size) {
                    val px = pixels[i]
                    val r = (px ushr 16) and 0xFF
                    val g = (px ushr 8) and 0xFF
                    val b = px and 0xFF
                    lumaSum += (0.299 * r + 0.587 * g + 0.114 * b)
                    lumaSamples++
                    i += 8
                }
                val avgLuma = ((lumaSum / lumaSamples.coerceAtLeast(1)) / 255.0).toFloat()
                RawCapturedFrame(
                    width = w,
                    height = h,
                    argbPixels = pixels,
                    rotationDegrees = rotationDegrees,
                    iso = iso,
                    shutterNs = shutterNs,
                    avgLuma = avgLuma,
                    isYuvSource = false
                )
            } finally {
                bmp.recycle()
            }
        }
    }
}
