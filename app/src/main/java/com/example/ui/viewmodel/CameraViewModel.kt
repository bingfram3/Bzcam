package com.example.ui.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.SurfaceTexture
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import android.view.Display
import android.view.Surface
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.viewModelScope
import com.example.ai.AiAppContext
import com.example.ai.AiCameraOperator
import com.example.ai.RecipeValidator
import com.example.camera.Camera2CapabilityProbe
import com.example.camera.Camera2Engine
import com.example.camera.CameraEngine
import com.example.camera.CameraXEngine
import com.example.camera.LiveExposureReadout
import com.example.data.CameraRepository
import com.example.diagnostics.DiagnosticsMonitor
import com.example.gl.CubeLutParser
import com.example.gl.StillGradingProcessor
import com.example.model.AiOperationState
import com.example.model.AiProviderConfig
import com.example.model.AiRecipe
import com.example.model.BuiltInPresets
import com.example.model.CameraSettings
import com.example.model.CaptureMode
import com.example.model.CapturedMediaItem
import com.example.model.ColorWheelState
import com.example.model.CurveControlPoints
import com.example.model.DeviceBaseline
import com.example.model.GuideOverlay
import com.example.model.HistogramData
import com.example.model.HslChannel
import com.example.model.LensCapabilities
import com.example.model.LutProfile
import com.example.model.PerformanceTelemetry
import com.example.model.PresetItem
import com.example.model.ReferenceMatchMode
import com.example.model.UiMode
import com.example.processing.ComputationalPhotoPipeline
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.math.atan2

enum class ActiveSheet {
    NONE, AI_OPERATOR, REFERENCE_MATCH, COLOR_GRADE, PRESETS, REGISTRY, DIAGNOSTICS, GALLERY
}

data class CameraUiState(
    val uiMode: UiMode = UiMode.PRO,
    val captureMode: CaptureMode = CaptureMode.PHOTO,
    val activeSheet: ActiveSheet = ActiveSheet.NONE,
    val availableLenses: List<LensCapabilities> = listOf(DeviceBaseline.rearCamera0, DeviceBaseline.frontCamera1),
    val activeLens: LensCapabilities = DeviceBaseline.rearCamera0,
    val settings: CameraSettings = CameraSettings(),
    val liveReadout: LiveExposureReadout = LiveExposureReadout(),
    val histogram: HistogramData = HistogramData(),
    val telemetry: PerformanceTelemetry = PerformanceTelemetry(),
    val activeLut: LutProfile? = null,
    val builtInLuts: List<LutProfile> = emptyList(),
    val isCameraReady: Boolean = false,
    val isCapturing: Boolean = false,
    val isRecording: Boolean = false,
    val recordingSeconds: Int = 0,
    val cameraError: String? = null,
    val toastMessage: String? = null,
    val zoomRatio: Float = 1.0f,
    val rollAngleDeg: Float = 0f,
    val previewBufferSize: Triple<Int, Int, Int>? = null,
    val audioMeterDb: Float = 0.25f,
    val captures: List<CapturedMediaItem> = emptyList(),
    val lastOriginalBitmap: Bitmap? = null,
    val lastGradedBitmap: Bitmap? = null,
    val canUndo: Boolean = false,
    val lastAppliedRecipe: AiRecipe? = null,
    val aiState: AiOperationState = AiOperationState.Idle,
    val aiConfig: AiProviderConfig = AiProviderConfig(),
    val connectionTestStatus: String? = null,
    val fetchedAiModels: List<String> = emptyList(),
    val isFetchingAiModels: Boolean = false,
    val referenceBitmap: Bitmap? = null,
    val referenceMatchMode: ReferenceMatchMode = ReferenceMatchMode.MATCH_CLOSELY,
    val referenceStrength: Float = 1.0f,
    val activeDialKey: String? = null,
    val focusPoint: Pair<Float, Float>? = null,
    val shutterFlashAlpha: Float = 0f,
    val blendBasePreset: PresetItem? = null,
    val blendFactor: Float = 0.5f,
    val experimental4kUnlocked: Boolean = false,
    val flatLayX: Float = 0f,
    val flatLayY: Float = 0f,
    val isFlatLayMode: Boolean = false,
    val cleanViewfinder: Boolean = false,
    val ghostOverlayEnabled: Boolean = false,
    val ghostOverlayOpacity: Float = 0.35f,
    val grayCardWbMode: Boolean = false,
    val selfTimerSeconds: Int = 0,
    val countdownRemaining: Int = 0,
    val pitchAngleDeg: Float = 0f,
    val panoramaYawDeg: Float = 0f
)

class CameraViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = CameraRepository(application)
    private val diagnostics = DiagnosticsMonitor(application)
    private val aiOperator = AiCameraOperator()
    private val sensorManager = application.getSystemService(SensorManager::class.java)
    private val displayManager = application.getSystemService(DisplayManager::class.java)

    private val _uiState = MutableStateFlow(
        CameraUiState(
            builtInLuts = listOf(
                CubeLutParser.createBuiltInLut("Teal & Orange", "teal_orange"),
                CubeLutParser.createBuiltInLut("Kodak 2383", "kodak_2383"),
                CubeLutParser.createBuiltInLut("Fuji Eterna", "fuji_eterna"),
                CubeLutParser.createBuiltInLut("Noir Silver", "noir_silver")
            ),
            aiConfig = repo.loadAiConfig()
        )
    )
    val uiState: StateFlow<CameraUiState> = _uiState.asStateFlow()

    val allPresets: StateFlow<List<PresetItem>> = combine(
        repo.customPresetsFlow,
        MutableStateFlow(BuiltInPresets.all)
    ) { custom, builtIn ->
        custom + builtIn
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), BuiltInPresets.all)

    private val undoStack = ArrayDeque<CameraSettings>()
    private var lastSurfaceTexture: SurfaceTexture? = null
    private var recTimerJob: Job? = null
    private var countdownJob: Job? = null
    private var pendingRefRawRecipe: AiRecipe? = null
    private var pendingRefBaseSettings: CameraSettings? = null
    private var lastBlendedSettings: CameraSettings? = null
    private var lastGlVersion: String = "OpenGL ES 3.2"

    private var usingFallbackEngine = false

    private val onCameraError: (String) -> Unit = { msg ->
        _uiState.update { it.copy(cameraError = msg, isCameraReady = false) }
    }
    private val onCameraOpenLatency: (Long) -> Unit = { ms ->
        _uiState.update { it.copy(telemetry = it.telemetry.copy(openLatencyMs = ms)) }
    }
    private var lastGyroTsNs: Long = 0L
    private var lastPriorityAdjustMs: Long = 0L

    private val onCameraLiveReadout: (LiveExposureReadout) -> Unit = { readout ->
        _uiState.update { it.copy(liveReadout = readout) }
        applyExposurePriorityLoop(readout)
    }
    private val onCameraOpenedCallback: (LensCapabilities) -> Unit = { lens ->
        _uiState.update { it.copy(isCameraReady = true, cameraError = null, activeLens = lens) }
    }
    private val onPreviewSizeReadyCallback: (Int, Int, Int) -> Unit = { w, h, orient ->
        _uiState.update { it.copy(previewBufferSize = Triple(w, h, orient)) }
    }

    private var cameraEngine: CameraEngine = CameraXEngine(
        context = application,
        onError = onCameraError,
        onOpenLatency = onCameraOpenLatency,
        onLiveReadout = onCameraLiveReadout,
        onCameraOpened = onCameraOpenedCallback,
        onPreviewSizeReady = onPreviewSizeReadyCallback,
        onEngineUnavailable = { reason ->
            fallbackToCamera2(reason)
        }
    )

    private fun fallbackToCamera2(reason: String) {
        if (usingFallbackEngine) return
        usingFallbackEngine = true
        Log.w(TAG, "Falling back to Camera2Engine: $reason")
        cameraEngine.release()
        cameraEngine = Camera2Engine(
            context = getApplication(),
            onError = onCameraError,
            onOpenLatency = onCameraOpenLatency,
            onLiveReadout = onCameraLiveReadout,
            onCameraOpened = onCameraOpenedCallback,
            onPreviewSizeReady = onPreviewSizeReadyCallback
        )
        showToast("Switched to Camera2 compatibility mode")
        openActiveCamera()
    }

    private val sensorListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            if (event.sensor.type == Sensor.TYPE_ACCELEROMETER) {
                val ax = event.values[0]
                val ay = event.values[1]
                val az = event.values[2]
                val deg = Math.toDegrees(atan2(ax.toDouble(), ay.toDouble())).toFloat()
                val cur = _uiState.value
                val smoothed = cur.rollAngleDeg * 0.85f + deg * 0.15f
                val isFlat = kotlin.math.abs(az) > 8.2f
                val smX = cur.flatLayX * 0.8f + (ax / 9.81f).coerceIn(-1f, 1f) * 0.2f
                val smY = cur.flatLayY * 0.8f + (ay / 9.81f).coerceIn(-1f, 1f) * 0.2f
                val horiz = kotlin.math.hypot(ax.toDouble(), ay.toDouble())
                val rawPitch = Math.toDegrees(atan2(az.toDouble(), horiz.coerceAtLeast(0.001))).toFloat()
                val smPitch = cur.pitchAngleDeg * 0.82f + rawPitch * 0.18f
                _uiState.update {
                    it.copy(
                        rollAngleDeg = smoothed,
                        pitchAngleDeg = smPitch,
                        isFlatLayMode = isFlat,
                        flatLayX = smX,
                        flatLayY = smY
                    )
                }
            } else if (event.sensor.type == Sensor.TYPE_GYROSCOPE) {
                val cur = _uiState.value
                if (cur.settings["mon_panorama_guide"] >= 0.5f) {
                    if (lastGyroTsNs != 0L) {
                        val dt = ((event.timestamp - lastGyroTsNs) * 1e-9f).coerceIn(0f, 0.25f)
                        val yawDeltaDeg = Math.toDegrees((kotlin.math.abs(event.values[1]) * dt).toDouble()).toFloat()
                        if (yawDeltaDeg > 0.08f) {
                            _uiState.update { it.copy(panoramaYawDeg = (it.panoramaYawDeg + yawDeltaDeg).coerceIn(0f, 180f)) }
                        }
                    }
                    lastGyroTsNs = event.timestamp
                } else if (cur.panoramaYawDeg != 0f) {
                    lastGyroTsNs = 0L
                    _uiState.update { it.copy(panoramaYawDeg = 0f) }
                }
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    init {
        probeHardwareCapabilities()
        startTelemetryPolling()
        registerSensors()
    }

    private fun probeHardwareCapabilities() {
        viewModelScope.launch(Dispatchers.Default) {
            val lenses = Camera2CapabilityProbe.probeAll(getApplication())
            _uiState.update { state ->
                val active = lenses.firstOrNull { it.cameraId == state.activeLens.cameraId } ?: lenses.first()
                state.copy(availableLenses = lenses, activeLens = active)
            }
        }
    }

    private fun startTelemetryPolling() {
        viewModelScope.launch(Dispatchers.Default) {
            while (true) {
                val snap = diagnostics.snapshot(_uiState.value.telemetry, lastGlVersion)
                _uiState.update { it.copy(telemetry = snap) }
                delay(2500L)
            }
        }
    }

    private fun registerSensors() {
        val accel = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (accel != null) {
            sensorManager.registerListener(sensorListener, accel, SensorManager.SENSOR_DELAY_UI)
        }
        val gyro = sensorManager?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
        if (gyro != null) {
            sensorManager.registerListener(sensorListener, gyro, SensorManager.SENSOR_DELAY_UI)
        }
    }

    private fun applyExposurePriorityLoop(readout: LiveExposureReadout) {
        val state = _uiState.value
        val pri = state.settings["exp_priority_mode"].toInt()
        if (pri == 0 || !state.activeLens.supportsManualSensor) return
        val now = SystemClock.elapsedRealtime()
        if (now - lastPriorityAdjustMs < 260L) return
        lastPriorityAdjustMs = now

        val target = computeExposurePriorityUpdate(
            mode = pri,
            liveIso = readout.iso,
            liveShutterNs = readout.shutterNs,
            lockedIso = state.settings["exp_iso"],
            lockedShutterSec = state.settings["exp_shutter_sec"],
            lens = state.activeLens
        ) ?: return
        val updated = state.settings.withParam(target.first, target.second).copy(autoExposure = false)
        _uiState.update { it.copy(settings = updated) }
        cameraEngine.updateSettings(updated)
    }

    fun onGlVersionDetected(version: String) {
        lastGlVersion = version
        _uiState.update { it.copy(telemetry = it.telemetry.copy(glVersion = version)) }
    }

    fun onFpsMeasured(fps: Float) {
        _uiState.update { it.copy(telemetry = it.telemetry.copy(previewFps = fps)) }
    }

    fun onHistogramUpdated(hist: HistogramData) {
        _uiState.update { it.copy(histogram = hist) }
    }

    fun bindLifecycleOwner(owner: LifecycleOwner) {
        cameraEngine.bindLifecycleOwner(owner)
    }

    fun onSurfaceTextureReady(surfaceTexture: SurfaceTexture, hasCameraPermission: Boolean) {
        lastSurfaceTexture = surfaceTexture
        if (hasCameraPermission) {
            openActiveCamera()
        }
    }

    fun openActiveCamera() {
        val st = lastSurfaceTexture ?: return
        val s = _uiState.value
        cameraEngine.openCamera(s.activeLens, st, s.settings)
    }

    fun pauseCamera() {
        if (_uiState.value.isRecording) {
            stopVideo()
        }
        cameraEngine.closeSessionAndDevice()
        _uiState.update { it.copy(isCameraReady = false) }
    }

    fun resumeCamera(hasCameraPermission: Boolean) {
        if (hasCameraPermission && lastSurfaceTexture != null && !_uiState.value.isCameraReady) {
            openActiveCamera()
        }
    }

    fun switchCamera() {
        val lenses = _uiState.value.availableLenses
        if (lenses.size < 2) {
            showToast("Only 1 camera detected on this device.")
            return
        }
        val currentIdx = lenses.indexOfFirst { it.cameraId == _uiState.value.activeLens.cameraId }
        val next = lenses[(currentIdx + 1) % lenses.size]
        val nextSettings = if (!next.supportsManualFocus) {
            _uiState.value.settings.copy(autoFocus = true)
        } else _uiState.value.settings

        _uiState.update {
            it.copy(
                activeLens = next,
                settings = nextSettings,
                zoomRatio = 1f,
                isCameraReady = false
            )
        }
        cameraEngine.setZoom(1f)
        lastSurfaceTexture?.let { cameraEngine.openCamera(next, it, nextSettings) }
    }

    fun setZoom(zoom: Float) {
        val clamped = zoom.coerceIn(1f, _uiState.value.activeLens.maxZoomRatio)
        _uiState.update { it.copy(zoomRatio = clamped) }
        cameraEngine.setZoom(clamped)
    }

    fun setUiMode(mode: UiMode) {
        _uiState.update { it.copy(uiMode = mode, activeDialKey = null) }
    }

    fun setCaptureMode(mode: CaptureMode) {
        _uiState.update { state ->
            val updatedSettings = when (mode) {
                CaptureMode.PHOTO -> state.settings.withParam("cmp_stack_frames", 1f)
                CaptureMode.NIGHT -> state.settings.withParam("cmp_stack_frames", 6f)
                CaptureMode.HDR_PLUS -> state.settings.withParam("cmp_stack_frames", 3f)
                CaptureMode.BURST -> state.settings.withParam("cmp_stack_frames", 5f)
                else -> state.settings
            }
            state.copy(captureMode = mode, settings = updatedSettings)
        }
        cameraEngine.setCaptureModeVideo(mode == CaptureMode.VIDEO)
        cameraEngine.updateSettings(_uiState.value.settings)
    }

    fun openSheet(sheet: ActiveSheet) {
        _uiState.update { it.copy(activeSheet = if (it.activeSheet == sheet) ActiveSheet.NONE else sheet) }
    }

    fun closeSheet() {
        _uiState.update { it.copy(activeSheet = ActiveSheet.NONE) }
    }

    fun selectDial(key: String?) {
        _uiState.update { it.copy(activeDialKey = if (it.activeDialKey == key) null else key) }
    }

    fun updateParam(key: String, value: Float, recordUndo: Boolean = false) {
        if (recordUndo) pushUndo()
        val updated = _uiState.value.settings.withParam(key, value).let { s ->
            when (key) {
                "exp_iso", "exp_shutter_sec" -> s.copy(autoExposure = false)
                "foc_distance" -> if (_uiState.value.activeLens.supportsManualFocus) s.copy(autoFocus = false) else s
                "wb_kelvin", "wb_gain_r", "wb_gain_g", "wb_gain_b" -> s.copy(autoWhiteBalance = false)
                else -> s
            }
        }
        _uiState.update { it.copy(settings = updated, canUndo = undoStack.isNotEmpty()) }
        cameraEngine.updateSettings(updated)
    }

    fun toggleAutoExposure() {
        pushUndo()
        val next = !_uiState.value.settings.autoExposure
        val updated = _uiState.value.settings.copy(autoExposure = next)
        _uiState.update { it.copy(settings = updated, canUndo = undoStack.isNotEmpty()) }
        cameraEngine.updateSettings(updated)
    }

    fun toggleAutoFocus() {
        if (!_uiState.value.activeLens.supportsManualFocus) {
            showToast("Fixed-focus lens — manual focus unavailable.")
            return
        }
        pushUndo()
        val next = !_uiState.value.settings.autoFocus
        val updated = _uiState.value.settings.copy(autoFocus = next)
        _uiState.update { it.copy(settings = updated, canUndo = undoStack.isNotEmpty()) }
        cameraEngine.updateSettings(updated)
    }

    fun toggleAutoWhiteBalance() {
        pushUndo()
        val next = !_uiState.value.settings.autoWhiteBalance
        val updated = _uiState.value.settings.copy(autoWhiteBalance = next)
        _uiState.update { it.copy(settings = updated, canUndo = undoStack.isNotEmpty()) }
        cameraEngine.updateSettings(updated)
    }

    fun toggleAeLock() {
        if (!_uiState.value.activeLens.supportsAeLock) {
            showToast("AE Lock unavailable on ${_uiState.value.activeLens.lensLabel}.")
            return
        }
        val updated = _uiState.value.settings.copy(aeLocked = !_uiState.value.settings.aeLocked)
        _uiState.update { it.copy(settings = updated) }
        cameraEngine.updateSettings(updated)
    }

    fun toggleAwbLock() {
        if (!_uiState.value.activeLens.supportsAwbLock) {
            showToast("AWB Lock unavailable on ${_uiState.value.activeLens.lensLabel}.")
            return
        }
        val updated = _uiState.value.settings.copy(awbLocked = !_uiState.value.settings.awbLocked)
        _uiState.update { it.copy(settings = updated) }
        cameraEngine.updateSettings(updated)
    }

    fun toggleFlash() {
        if (!_uiState.value.activeLens.supportsFlash) {
            showToast("No flash LED on ${_uiState.value.activeLens.lensLabel}.")
            return
        }
        val updated = _uiState.value.settings.copy(flashEnabled = !_uiState.value.settings.flashEnabled)
        _uiState.update { it.copy(settings = updated) }
        cameraEngine.updateSettings(updated)
    }

    fun cycleGuideOverlay() {
        val all = GuideOverlay.entries
        val next = all[(all.indexOf(_uiState.value.settings.guideOverlay) + 1) % all.size]
        _uiState.update { it.copy(settings = it.settings.copy(guideOverlay = next)) }
    }

    fun toggleBeforeAfter() {
        _uiState.update { it.copy(settings = it.settings.copy(showBeforeAfter = !it.settings.showBeforeAfter)) }
    }

    fun setSplitPosition(pos: Float) {
        _uiState.update { it.copy(settings = it.settings.copy(splitPosition = pos.coerceIn(0.08f, 0.92f))) }
    }

    fun toggleCleanViewfinder() {
        _uiState.update { it.copy(cleanViewfinder = !it.cleanViewfinder) }
    }

    fun setCleanViewfinder(enabled: Boolean) {
        _uiState.update { it.copy(cleanViewfinder = enabled) }
    }

    fun toggleGhostOverlay() {
        val state = _uiState.value
        if (state.referenceBitmap == null && !state.ghostOverlayEnabled) {
            showToast("Load a reference photo first to enable Ghost overlay.")
            return
        }
        _uiState.update { it.copy(ghostOverlayEnabled = !it.ghostOverlayEnabled) }
    }

    fun setGhostOverlayOpacity(opacity: Float) {
        _uiState.update { it.copy(ghostOverlayOpacity = opacity.coerceIn(0.08f, 0.85f)) }
    }

    fun toggleGrayCardWbMode() {
        val next = !_uiState.value.grayCardWbMode
        _uiState.update { it.copy(grayCardWbMode = next) }
        if (next) {
            showToast("Tap a neutral gray or white surface to lock WB.")
        }
    }

    fun setGrayCardWbMode(enabled: Boolean) {
        _uiState.update { it.copy(grayCardWbMode = enabled) }
    }

    fun cycleSelfTimer() {
        val next = when (_uiState.value.selfTimerSeconds) {
            0 -> 3
            3 -> 10
            else -> 0
        }
        cancelCountdown()
        _uiState.update { it.copy(selfTimerSeconds = next) }
        showToast(if (next == 0) "Self-timer: Off" else "Self-timer: ${next}s")
    }

    fun cancelCountdown() {
        countdownJob?.cancel()
        countdownJob = null
        if (_uiState.value.countdownRemaining != 0) {
            _uiState.update { it.copy(countdownRemaining = 0) }
        }
    }

    fun cycleFlickerFreq() {
        val cur = _uiState.value.settings["exp_flicker_freq"].toInt()
        val next = (cur + 1) % 3
        val label = when (next) {
            1 -> "50Hz"
            2 -> "60Hz"
            else -> "Auto"
        }
        updateParam("exp_flicker_freq", next.toFloat(), recordUndo = false)
        showToast("Anti-banding: $label")
    }

    fun applySampledWhiteBalance(kelvin: Float, tint: Float, rGain: Float, bGain: Float) {
        pushUndo()
        val kClamped = kelvin.coerceIn(2000f, 10000f)
        val tClamped = tint.coerceIn(-1f, 1f)
        val rClamped = rGain.coerceIn(0.5f, 3.0f)
        val bClamped = bGain.coerceIn(0.5f, 3.0f)
        val updated = _uiState.value.settings
            .withParam("wb_kelvin", kClamped)
            .withParam("wb_tint", tClamped)
            .withParam("wb_gain_r", rClamped)
            .withParam("wb_gain_g", 1.0f)
            .withParam("wb_gain_b", bClamped)
            .copy(autoWhiteBalance = false)
        _uiState.update {
            it.copy(
                settings = updated,
                grayCardWbMode = false,
                canUndo = undoStack.isNotEmpty()
            )
        }
        cameraEngine.updateSettings(updated)
        showToast("WB locked: ${kClamped.toInt()}K")
    }

    fun updateColorWheel(region: Int, wheel: ColorWheelState) {
        val s = _uiState.value.settings
        val updated = when (region) {
            0 -> s.copy(shadowWheel = wheel)
            1 -> s.copy(midtoneWheel = wheel)
            else -> s.copy(highlightWheel = wheel)
        }
        _uiState.update { it.copy(settings = updated) }
    }

    fun updateCurve(channel: Int, points: List<Float>) {
        val c = _uiState.value.settings.curves
        val clamped = points.map { it.coerceIn(0f, 1f) }
        val updated = when (channel) {
            0 -> c.copy(master = clamped)
            1 -> c.copy(red = clamped)
            2 -> c.copy(green = clamped)
            else -> c.copy(blue = clamped)
        }
        _uiState.update { it.copy(settings = it.settings.copy(curves = updated)) }
    }

    fun updateHslChannel(index: Int, channel: HslChannel) {
        if (index !in 0..7) return
        val list = _uiState.value.settings.hslChannels.toMutableList()
        list[index] = channel
        _uiState.update { it.copy(settings = it.settings.copy(hslChannels = list)) }
    }

    fun selectLut(lut: LutProfile?) {
        _uiState.update {
            it.copy(
                activeLut = lut,
                settings = it.settings.copy(activeLutName = lut?.name)
            )
        }
    }

    fun importCubeLut(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val stream = getApplication<Application>().contentResolver.openInputStream(uri)
            if (stream == null) {
                showToast("Could not open LUT file.")
                return@launch
            }
            val parsed = stream.use { CubeLutParser.parse(it, uri.lastPathSegment ?: "Imported LUT") }
            parsed.onSuccess { lut ->
                _uiState.update {
                    it.copy(
                        activeLut = lut,
                        builtInLuts = it.builtInLuts + lut,
                        settings = it.settings.copy(activeLutName = lut.name)
                    )
                }
                showToast("Imported LUT: ${lut.name} (${lut.size}³)")
            }.onFailure { err ->
                showToast("LUT error: ${err.localizedMessage}")
            }
        }
    }

    fun applyPreset(preset: PresetItem, intensity: Float = 1.0f) {
        pushUndo()
        lastBlendedSettings = null
        val naturalBase = BuiltInPresets.all.first().settings
        val blended = naturalBase.blendWith(preset.settings, intensity)
            .copy(
                activePresetId = preset.id,
                presetIntensity = intensity,
                guideOverlay = _uiState.value.settings.guideOverlay
            )
        _uiState.update {
            it.copy(
                settings = blended,
                canUndo = undoStack.isNotEmpty(),
                blendBasePreset = null
            )
        }
        cameraEngine.updateSettings(blended)
        showToast("Applied ${preset.name}")
    }

    fun setPresetIntensity(intensity: Float) {
        val id = _uiState.value.settings.activePresetId
        val targetSettings = allPresets.value.firstOrNull { it.id == id }?.settings
            ?: lastBlendedSettings
            ?: return
        val naturalBase = BuiltInPresets.all.first().settings
        val blended = naturalBase.blendWith(targetSettings, intensity)
            .copy(
                activePresetId = id,
                presetIntensity = intensity,
                guideOverlay = _uiState.value.settings.guideOverlay
            )
        _uiState.update { it.copy(settings = blended) }
        cameraEngine.updateSettings(blended)
    }

    fun blendTwoPresets(presetA: PresetItem, presetB: PresetItem, factor: Float) {
        val rawBlend = presetA.settings.blendWith(presetB.settings, factor)
        lastBlendedSettings = rawBlend
        val blended = rawBlend.copy(
            activePresetId = "${presetA.id}+${presetB.id}",
            presetIntensity = 1.0f,
            guideOverlay = _uiState.value.settings.guideOverlay
        )
        _uiState.update {
            it.copy(
                settings = blended,
                blendBasePreset = presetA,
                blendFactor = factor
            )
        }
        cameraEngine.updateSettings(blended)
    }

    fun onPresetJsonCopied() {
        showToast("Copied preset JSON to clipboard")
    }

    fun saveCurrentAsPreset(name: String, category: String = "Custom", description: String = "Custom Optik Studio recipe") {
        viewModelScope.launch {
            val saved = repo.saveCustomPreset(name, category, description, _uiState.value.settings)
            _uiState.update { it.copy(settings = it.settings.copy(activePresetId = saved.id)) }
            showToast("Saved '${saved.name}' to Presets ($category)")
        }
    }

    fun renamePreset(id: String, newName: String) {
        viewModelScope.launch {
            repo.renameCustomPreset(id, newName)
            showToast("Renamed preset")
        }
    }

    fun duplicatePreset(preset: PresetItem) {
        viewModelScope.launch {
            val dup = repo.duplicatePreset(preset)
            showToast("Created ${dup.name}")
        }
    }

    fun deletePreset(id: String) {
        viewModelScope.launch {
            repo.deleteCustomPreset(id)
            showToast("Deleted custom preset")
        }
    }

    fun exportPresetJson(preset: PresetItem): String = repo.exportPresetJson(preset)

    fun importPresetJson(raw: String) {
        viewModelScope.launch {
            repo.importPresetJson(raw)
                .onSuccess { showToast("Imported preset: ${it.name}") }
                .onFailure { showToast("Import failed: ${it.localizedMessage}") }
        }
    }

    fun importPresetQrFromUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                val bmp = getApplication<Application>().contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream)
                } ?: error("Could not decode image")
                val payload = com.example.data.PresetQrCodec.decodeQrFromBitmap(bmp).getOrThrow()
                repo.importPresetJson(payload).getOrThrow()
            }.onSuccess { preset ->
                showToast("Imported QR preset: ${preset.name}")
            }.onFailure { err ->
                showToast("QR import failed: ${err.localizedMessage ?: "No valid Optik QR found"}")
            }
        }
    }

    fun undo() {
        val prev = undoStack.removeLastOrNull() ?: return
        _uiState.update { state ->
            val restoredLut = prev.activeLutName?.let { name ->
                state.builtInLuts.firstOrNull { it.name.equals(name, ignoreCase = true) }
            }
            state.copy(
                settings = prev,
                activeLut = restoredLut,
                canUndo = undoStack.isNotEmpty()
            )
        }
        cameraEngine.updateSettings(prev)
        showToast("Reverted last change")
    }

    fun resetAllSettings() {
        pushUndo()
        val clean = CameraSettings()
        _uiState.update {
            it.copy(
                settings = clean,
                activeLut = null,
                lastAppliedRecipe = null,
                canUndo = undoStack.isNotEmpty()
            )
        }
        cameraEngine.updateSettings(clean)
        showToast("Reset to Natural defaults")
    }

    private fun pushUndo() {
        if (undoStack.size >= 25) undoStack.removeFirst()
        undoStack.addLast(_uiState.value.settings)
    }

    fun onTapFocus(normX: Float, normY: Float, reticleX: Float = normX, reticleY: Float = normY) {
        _uiState.update { it.copy(focusPoint = reticleX to reticleY) }
        cameraEngine.triggerTapToFocus(normX, normY)
        viewModelScope.launch {
            delay(1400L)
            _uiState.update { it.copy(focusPoint = null) }
        }
    }

    fun captureShutter() {
        val state = _uiState.value
        if (state.captureMode == CaptureMode.VIDEO) {
            if (state.isRecording) stopVideo() else startVideo()
            return
        }
        if (state.countdownRemaining > 0) {
            cancelCountdown()
            showToast("Timer canceled")
            return
        }
        if (state.isCapturing) return
        if (!state.isCameraReady) {
            showToast("Camera preview is not active — connect a Camera2 device to shoot.")
            return
        }
        if (state.selfTimerSeconds > 0) {
            countdownJob?.cancel()
            countdownJob = viewModelScope.launch {
                for (sec in state.selfTimerSeconds downTo 1) {
                    _uiState.update { it.copy(countdownRemaining = sec) }
                    delay(1000L)
                }
                _uiState.update { it.copy(countdownRemaining = 0) }
                countdownJob = null
                executeStillCapture()
            }
            return
        }
        executeStillCapture()
    }

    private fun executeStillCapture() {
        val state = _uiState.value
        if (state.isCapturing || !state.isCameraReady) return
        viewModelScope.launch {
            _uiState.update { it.copy(isCapturing = true, shutterFlashAlpha = 0.85f) }
            val tStart = SystemClock.elapsedRealtime()
            val maxQualityOverride = state.settings["cmp_max_quality_override"] >= 0.5f
            val stackSetting = state.settings["cmp_stack_frames"].toInt()
            val requestedFrames = when (state.captureMode) {
                CaptureMode.NIGHT -> if (maxQualityOverride) stackSetting.coerceAtLeast(8) else stackSetting.coerceAtLeast(6)
                CaptureMode.HDR_PLUS -> if (maxQualityOverride) stackSetting.coerceAtLeast(4) else stackSetting.coerceIn(3, 4)
                CaptureMode.BURST -> if (maxQualityOverride) stackSetting.coerceAtLeast(6) else 5
                else -> stackSetting.coerceAtLeast(1)
            }
            val safeThermal = diagnostics.safeBurstFrames(requestedFrames, state.telemetry, maxQualityOverride)
            val safeFrames = if (requestedFrames <= 1) 1 else diagnostics.maxSafeHeapBurstFrames(1920, 1440, safeThermal)
            val rotDeg = currentDisplayRotationDegrees()
            val isHdr = state.captureMode == CaptureMode.HDR_PLUS

            try {
                val rawFrames = withContext(Dispatchers.IO) {
                    cameraEngine.captureComputationalBurst(
                        frameCount = safeFrames,
                        enableManualBracket = isHdr,
                        bracketEvSpan = state.settings["cmp_bracket_ev_span"],
                        baseIso = state.liveReadout.iso,
                        baseShutterNs = state.liveReadout.shutterNs,
                        displayRotationDegrees = rotDeg
                    )
                }
                val captureMs = SystemClock.elapsedRealtime() - tStart
                if (rawFrames.isEmpty()) {
                    showToast("Camera frame timed out — try again.")
                    return@launch
                }

                val processed = withContext(Dispatchers.Default) {
                    val comp = ComputationalPhotoPipeline.processBurst(rawFrames, state.settings, isHdr)
                    val graded = StillGradingProcessor.applyGrading(comp.mergedBitmap, state.settings, state.activeLut)
                    Triple(comp, graded, comp.originalBitmap)
                }
                val (compResult, gradedBmp, origBmp) = processed
                val fullW = gradedBmp.width
                val fullH = gradedBmp.height
                val quality = state.settings["cmp_jpeg_quality"].toInt().coerceIn(75, 100)

                val savedUri = repo.saveBitmapToGallery(gradedBmp, quality, state.captureMode.name.lowercase())

                // Downsample before retaining in UI state so repeated captures never exhaust heap (~5 MB vs ~99 MB)
                val previewOrig = withContext(Dispatchers.Default) { downsampleForPreview(origBmp, 1440) }
                val previewGraded = withContext(Dispatchers.Default) { downsampleForPreview(gradedBmp, 1440) }
                if (origBmp !== previewOrig && !origBmp.isRecycled) origBmp.recycle()
                if (compResult.mergedBitmap !== gradedBmp && compResult.mergedBitmap !== previewGraded && !compResult.mergedBitmap.isRecycled) {
                    compResult.mergedBitmap.recycle()
                }
                if (gradedBmp !== previewGraded && !gradedBmp.isRecycled) gradedBmp.recycle()

                val presetName = allPresets.value.firstOrNull { it.id == state.settings.activePresetId }?.name ?: "Custom"
                val shutterStr = if (state.liveReadout.shutterNs >= 1_000_000_000L) {
                    "${state.liveReadout.shutterNs / 1_000_000_000f}s"
                } else {
                    "1/${(1_000_000_000L / state.liveReadout.shutterNs.coerceAtLeast(100_000L))}"
                }

                val mediaItem = CapturedMediaItem(
                    id = UUID.randomUUID().toString(),
                    uriString = savedUri?.toString().orEmpty(),
                    originalUriString = null,
                    title = "${state.captureMode.name} · ${fullW}×${fullH}",
                    isVideo = false,
                    timestampMs = System.currentTimeMillis(),
                    width = fullW,
                    height = fullH,
                    processingSummary = compResult.summary,
                    presetName = presetName,
                    iso = state.liveReadout.iso,
                    shutterLabel = shutterStr
                )

                _uiState.update {
                    it.copy(
                        captures = listOf(mediaItem) + it.captures.take(29),
                        lastOriginalBitmap = previewOrig,
                        lastGradedBitmap = previewGraded,
                        telemetry = it.telemetry.copy(
                            captureLatencyMs = captureMs,
                            processingDurationMs = compResult.durationMs,
                            lastCaptureResolution = "${fullW}×${fullH}",
                            lastProcessingPath = compResult.summary,
                            lastBurstFrameCount = compResult.framesUsed,
                            lastMeasuredEvSpread = compResult.measuredEvSpread
                        )
                    )
                }
                if (savedUri != null) {
                    showToast("Saved to Gallery · ${compResult.summary}")
                } else {
                    showToast("Could not save photo to phone gallery — check storage permission.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                Log.e(TAG, "Capture failed", t)
                showToast("Capture failed: ${t.localizedMessage ?: t.javaClass.simpleName}")
            } finally {
                _uiState.update { it.copy(isCapturing = false, shutterFlashAlpha = 0f) }
            }
        }
    }

    private fun startVideo() {
        val state = _uiState.value
        val resChoice = state.settings["vid_resolution"].toInt()
        if (resChoice == 2 && !state.experimental4kUnlocked) {
            showToast("4K/30 failed recorder prep on KL5 baseline — unlock in Diagnostics to retry, or use verified 1080p.")
            return
        }
        val outFile = File(getApplication<Application>().cacheDir, "optik_vid_${System.currentTimeMillis()}.mp4")
        cameraEngine.startVideoRecording(
            outputFile = outFile,
            onStarted = {
                _uiState.update { it.copy(isRecording = true, recordingSeconds = 0) }
                recTimerJob?.cancel()
                recTimerJob = viewModelScope.launch {
                    while (true) {
                        delay(1000L)
                        _uiState.update { it.copy(recordingSeconds = it.recordingSeconds + 1) }
                    }
                }
                showToast("Recording started")
            },
            onPrepFailed = { msg ->
                _uiState.update { it.copy(isRecording = false) }
                showToast(msg)
            }
        )
    }

    private fun stopVideo() {
        recTimerJob?.cancel()
        _uiState.update { it.copy(isRecording = false, recordingSeconds = 0) }
        val activeEngineName = cameraEngine.engineName
        cameraEngine.stopVideoRecording { file ->
            if (file != null) {
                viewModelScope.launch {
                    val uri = repo.saveVideoToGallery(file)
                    if (uri != null) {
                        val resLabel = when (_uiState.value.settings["vid_resolution"].toInt()) {
                            0 -> "720p"
                            2 -> "4K"
                            else -> "1080p"
                        }
                        val (vw, vh) = when (_uiState.value.settings["vid_resolution"].toInt()) {
                            0 -> 1280 to 720
                            2 -> 3840 to 2160
                            else -> 1920 to 1080
                        }
                        val item = CapturedMediaItem(
                            id = UUID.randomUUID().toString(),
                            uriString = uri.toString(),
                            title = "Video $resLabel",
                            isVideo = true,
                            timestampMs = System.currentTimeMillis(),
                            width = vw,
                            height = vh,
                            processingSummary = "$activeEngineName MP4",
                            presetName = _uiState.value.settings.activePresetId,
                            iso = _uiState.value.liveReadout.iso,
                            shutterLabel = "1/${(_uiState.value.settings["vid_fps"].toInt() * 2)}"
                        )
                        _uiState.update { it.copy(captures = listOf(item) + it.captures.take(29)) }
                        showToast("Video saved to DCIM/OptikStudio")
                    }
                }
            }
        }
    }

    private fun buildAiAppContext(): AiAppContext {
        val state = _uiState.value
        val presets = allPresets.value.ifEmpty { BuiltInPresets.all }
        return AiAppContext(
            settings = state.settings,
            uiMode = state.uiMode,
            captureMode = state.captureMode,
            zoomRatio = state.zoomRatio,
            activeLutName = state.activeLut?.name,
            availableLuts = state.builtInLuts.map { it.name },
            availablePresets = presets,
            availableLensLabels = state.availableLenses.map { it.lensLabel }
        )
    }

    private fun applyValidatedAiRecipe(
        rawRecipe: AiRecipe,
        baseSettings: CameraSettings,
        strengthMultiplier: Float = 1.0f,
        isInitialApply: Boolean = true
    ) {
        val state = _uiState.value
        var targetLens = state.activeLens
        var switchedLens = false
        var lensNote: String? = null

        val requestedFacing = rawRecipe.cameraFacing?.uppercase()
        if (isInitialApply && requestedFacing != null) {
            val wantFront = requestedFacing == "FRONT"
            val match = state.availableLenses.firstOrNull { it.isFront == wantFront }
            if (match != null && match.cameraId != state.activeLens.cameraId) {
                targetLens = match
                switchedLens = true
            } else if (match == null) {
                lensNote = "No ${requestedFacing.lowercase()} camera detected on this device."
            }
        }

        val presets = allPresets.value.ifEmpty { BuiltInPresets.all }
        val (validatedRaw, validatedSettings) = RecipeValidator.validateAndDiff(
            rawRecipe = rawRecipe,
            currentSettings = baseSettings,
            lens = targetLens,
            strengthMultiplier = strengthMultiplier,
            availablePresets = presets
        )

        var newSettings = validatedSettings
        val extraLimitations = validatedRaw.physicalLimitations.toMutableList()
        if (lensNote != null) extraLimitations.add(lensNote)

        var nextLut = state.activeLut
        if (rawRecipe.lutName != null) {
            val desiredName = validatedSettings.activeLutName
            if (desiredName == null) {
                nextLut = null
                newSettings = newSettings.copy(activeLutName = null)
            } else {
                val matchLut = state.builtInLuts.firstOrNull {
                    it.name.equals(desiredName, ignoreCase = true) ||
                        it.name.contains(desiredName, ignoreCase = true)
                }
                if (matchLut != null) {
                    nextLut = matchLut
                    newSettings = newSettings.copy(activeLutName = matchLut.name)
                } else {
                    extraLimitations.add("LUT '$desiredName' is not loaded — keeping previous LUT.")
                    newSettings = newSettings.copy(activeLutName = state.activeLut?.name)
                }
            }
        }

        val targetMode = validatedRaw.recommendedMode ?: state.captureMode
        val modeChanged = targetMode != state.captureMode
        val targetZoom = validatedRaw.zoomRatio ?: if (switchedLens) 1.0f else state.zoomRatio
        val targetUiMode = if (isInitialApply) validatedRaw.uiMode ?: state.uiMode else state.uiMode
        val targetSheet = if (isInitialApply && validatedRaw.openSheetName != null) {
            runCatching { ActiveSheet.valueOf(validatedRaw.openSheetName.uppercase()) }
                .getOrNull() ?: state.activeSheet
        } else {
            state.activeSheet
        }

        val validated = validatedRaw.copy(physicalLimitations = extraLimitations.distinct())

        _uiState.update {
            it.copy(
                activeLens = targetLens,
                settings = newSettings,
                activeLut = nextLut,
                captureMode = targetMode,
                zoomRatio = targetZoom,
                uiMode = targetUiMode,
                activeSheet = targetSheet,
                isCameraReady = if (switchedLens) false else it.isCameraReady,
                lastAppliedRecipe = validated,
                aiState = if (isInitialApply) AiOperationState.Success(validated) else it.aiState,
                canUndo = undoStack.isNotEmpty()
            )
        }

        if (switchedLens) {
            lastSurfaceTexture?.let { cameraEngine.openCamera(targetLens, it, newSettings) }
        }
        if (modeChanged) {
            cameraEngine.setCaptureModeVideo(targetMode == CaptureMode.VIDEO)
        }
        cameraEngine.updateSettings(newSettings)
        if (validatedRaw.zoomRatio != null || switchedLens) {
            cameraEngine.setZoom(targetZoom)
        }

        if (isInitialApply && !validated.saveAsPresetName.isNullOrBlank()) {
            val presetTitle = validated.saveAsPresetName.trim()
            val presetDesc = validated.summary.ifBlank { "Saved via AI Operator" }
            viewModelScope.launch {
                val saved = repo.saveCustomPreset(presetTitle, "AI Custom", presetDesc, newSettings)
                _uiState.update { it.copy(settings = it.settings.copy(activePresetId = saved.id)) }
                showToast("AI saved preset: ${saved.name}")
            }
        }
    }

    fun submitAiPrompt(prompt: String) {
        if (prompt.isBlank()) return
        val state = _uiState.value
        viewModelScope.launch {
            _uiState.update { it.copy(aiState = AiOperationState.Thinking("Initializing AI operator...")) }
            try {
                val rawRecipe = aiOperator.generateRecipe(
                    prompt = prompt.trim(),
                    lens = state.activeLens,
                    config = state.aiConfig,
                    customApiKey = repo.readDecryptedCustomApiKey(),
                    referenceBitmap = null,
                    appContext = buildAiAppContext(),
                    onStatus = { status ->
                        _uiState.update { it.copy(aiState = AiOperationState.Thinking(status)) }
                    }
                )
                pushUndo()
                applyValidatedAiRecipe(
                    rawRecipe = rawRecipe,
                    baseSettings = state.settings,
                    strengthMultiplier = 1.0f,
                    isInitialApply = true
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI Operator error", e)
                _uiState.update {
                    it.copy(aiState = AiOperationState.Error(e.localizedMessage ?: "AI request failed."))
                }
            }
        }
    }

    fun setReferencePhotoFromUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                getApplication<Application>().contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream)
                }
            }.onSuccess { bmp ->
                if (bmp != null) {
                    _uiState.update { it.copy(referenceBitmap = bmp, aiState = AiOperationState.Idle) }
                } else {
                    showToast("Unable to decode selected image.")
                }
            }.onFailure {
                showToast("Could not load reference photo.")
            }
        }
    }

    fun useLastCaptureAsReference() {
        val last = _uiState.value.lastGradedBitmap
        if (last != null) {
            _uiState.update { it.copy(referenceBitmap = last, aiState = AiOperationState.Idle) }
        } else {
            showToast("Capture a photo first or pick one from gallery.")
        }
    }

    fun setReferenceMatchMode(mode: ReferenceMatchMode) {
        _uiState.update { it.copy(referenceMatchMode = mode, referenceStrength = mode.strengthHint) }
        reapplyPendingReferenceWithStrength(mode.strengthHint)
    }

    fun setReferenceStrength(strength: Float) {
        val clamped = strength.coerceIn(0f, 1.5f)
        _uiState.update { it.copy(referenceStrength = clamped) }
        reapplyPendingReferenceWithStrength(clamped)
    }

    private fun reapplyPendingReferenceWithStrength(strength: Float) {
        val recipe = pendingRefRawRecipe ?: return
        val base = pendingRefBaseSettings ?: return
        applyValidatedAiRecipe(
            rawRecipe = recipe,
            baseSettings = base,
            strengthMultiplier = strength,
            isInitialApply = false
        )
    }

    fun analyzeReferencePhoto(userNote: String) {
        val state = _uiState.value
        val ref = state.referenceBitmap ?: run {
            showToast("Pick a reference image first.")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(aiState = AiOperationState.Thinking("Analyzing reference palette & tone...")) }
            try {
                val prompt = userNote.ifBlank { "Make my camera take photos that look like this reference photograph." }
                val rawRecipe = aiOperator.generateRecipe(
                    prompt = prompt,
                    lens = state.activeLens,
                    config = state.aiConfig,
                    customApiKey = repo.readDecryptedCustomApiKey(),
                    referenceBitmap = ref,
                    matchMode = state.referenceMatchMode,
                    appContext = buildAiAppContext(),
                    onStatus = { status ->
                        _uiState.update { it.copy(aiState = AiOperationState.Thinking(status)) }
                    }
                )
                pendingRefRawRecipe = rawRecipe
                pendingRefBaseSettings = state.settings
                pushUndo()
                applyValidatedAiRecipe(
                    rawRecipe = rawRecipe,
                    baseSettings = state.settings,
                    strengthMultiplier = state.referenceStrength,
                    isInitialApply = true
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Reference photo analysis failed", e)
                _uiState.update {
                    it.copy(aiState = AiOperationState.Error(e.localizedMessage ?: "Reference analysis failed."))
                }
            }
        }
    }

    fun saveAiConfig(config: AiProviderConfig, newApiKey: String?) {
        repo.saveAiConfig(config, newApiKey)
        val refreshed = repo.loadAiConfig()
        _uiState.update { it.copy(aiConfig = refreshed, connectionTestStatus = null) }
        showToast("AI provider settings saved securely")
    }

    fun testAiConnection(
        draftConfig: AiProviderConfig = _uiState.value.aiConfig,
        draftApiKey: String? = null
    ) {
        val key = draftApiKey?.takeIf { it.isNotBlank() } ?: repo.readDecryptedCustomApiKey()
        viewModelScope.launch {
            _uiState.update { it.copy(connectionTestStatus = "Testing connection to ${draftConfig.providerName}...") }
            aiOperator.testCustomConnection(draftConfig, key)
                .onSuccess { msg -> _uiState.update { it.copy(connectionTestStatus = msg) } }
                .onFailure { err -> _uiState.update { it.copy(connectionTestStatus = "Failed: ${err.localizedMessage}") } }
        }
    }

    fun fetchAiModels(draftConfig: AiProviderConfig, draftApiKey: String?) {
        val key = draftApiKey?.takeIf { it.isNotBlank() } ?: repo.readDecryptedCustomApiKey()
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isFetchingAiModels = true,
                    connectionTestStatus = "Fetching models from ${draftConfig.providerName}..."
                )
            }
            aiOperator.fetchAvailableModels(draftConfig, key)
                .onSuccess { models ->
                    _uiState.update {
                        it.copy(
                            isFetchingAiModels = false,
                            fetchedAiModels = models,
                            connectionTestStatus = "Loaded ${models.size} models from ${draftConfig.providerName}"
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isFetchingAiModels = false,
                            connectionTestStatus = "Failed: ${err.localizedMessage}"
                        )
                    }
                }
        }
    }

    fun setExperimental4kUnlocked(unlocked: Boolean) {
        _uiState.update { it.copy(experimental4kUnlocked = unlocked) }
        showToast(if (unlocked) "Experimental 4K unlocked (may fail HAL prep)" else "Experimental 4K locked")
    }

    fun runDiagnosticBenchmark() {
        viewModelScope.launch(Dispatchers.Default) {
            val snap = diagnostics.snapshot(_uiState.value.telemetry, lastGlVersion)
            _uiState.update { it.copy(telemetry = snap) }
            probeHardwareCapabilities()
            showToast("Diagnostics refreshed (${snap.activeProfile.label})")
        }
    }

    fun clearToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    private fun showToast(msg: String) {
        _uiState.update { it.copy(toastMessage = msg) }
    }

    private fun currentDisplayRotationDegrees(): Int {
        val rot = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: Surface.ROTATION_0
        return when (rot) {
            Surface.ROTATION_90 -> 90
            Surface.ROTATION_180 -> 180
            Surface.ROTATION_270 -> 270
            else -> 0
        }
    }

    override fun onCleared() {
        super.onCleared()
        recTimerJob?.cancel()
        sensorManager?.unregisterListener(sensorListener)
        cameraEngine.release()
    }

    companion object {
        private const val TAG = "CameraViewModel"

        internal fun downsampleForPreview(bmp: Bitmap, maxEdge: Int = 1440): Bitmap {
            val w = bmp.width
            val h = bmp.height
            val longest = maxOf(w, h)
            if (longest <= maxEdge || maxEdge <= 0) return bmp
            val scale = maxEdge.toFloat() / longest.toFloat()
            val nw = (w * scale).toInt().coerceAtLeast(1)
            val nh = (h * scale).toInt().coerceAtLeast(1)
            return Bitmap.createScaledBitmap(bmp, nw, nh, true)
        }

        /**
         * Computes the complementary ISO (mode=1, Shutter Priority) or shutter seconds
         * (mode=2, ISO Priority) preserving live scene exposure value within hardware limits.
         */
        internal fun computeExposurePriorityUpdate(
            mode: Int,
            liveIso: Int,
            liveShutterNs: Long,
            lockedIso: Float,
            lockedShutterSec: Float,
            lens: LensCapabilities
        ): Pair<String, Float>? {
            if (liveIso <= 0 || liveShutterNs <= 0L) return null
            val liveEvProduct = liveIso.toDouble() * (liveShutterNs / 1_000_000_000.0)
            return when (mode) {
                1 -> { // Shutter Priority: hold lockedShutterSec, solve ISO
                    val sh = lockedShutterSec.coerceIn(
                        lens.exposureTimeMinNs / 1_000_000_000f,
                        lens.exposureTimeMaxNs / 1_000_000_000f
                    )
                    val newIso = (liveEvProduct / sh.coerceAtLeast(0.0001f)).toFloat()
                        .coerceIn(lens.isoMin.toFloat(), lens.isoMax.toFloat())
                    "exp_iso" to newIso
                }
                2 -> { // ISO Priority: hold lockedIso, solve shutter seconds
                    val iso = lockedIso.coerceIn(lens.isoMin.toFloat(), lens.isoMax.toFloat())
                    val newShutter = (liveEvProduct / iso.coerceAtLeast(50f)).toFloat()
                        .coerceIn(lens.exposureTimeMinNs / 1_000_000_000f, lens.exposureTimeMaxNs / 1_000_000_000f)
                    "exp_shutter_sec" to newShutter
                }
                else -> null
            }
        }
    }
}
