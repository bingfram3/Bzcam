package com.example.model

import androidx.compose.runtime.Immutable

enum class UiMode {
    SIMPLE, PRO, EXPERT
}

enum class CaptureMode {
    PHOTO, VIDEO, HDR_PLUS, NIGHT, BURST
}

enum class ControlScope(val badge: String) {
    HARDWARE("HW"),
    PREVIEW("GL"),
    VIDEO("VID"),
    POST("POST")
}

enum class ControlCategory(val title: String) {
    EXPOSURE("Exposure"),
    FOCUS("Focus"),
    WHITE_BALANCE("White Balance"),
    COLOR_GRADING("Color Grading"),
    TONAL("Tonal"),
    DETAIL("Detail"),
    NOISE("Noise"),
    EFFECTS("Effects"),
    COMPUTATIONAL("Computational"),
    VIDEO("Video"),
    MONITORING("Monitoring")
}

enum class GuideOverlay(val label: String) {
    NONE("Off"),
    THIRDS("3×3"),
    GOLDEN("Phi"),
    SPIRAL("Spiral"),
    DIAGONALS("Diag"),
    CENTER("Cross"),
    SQUARE("1:1"),
    CINEMA_239("2.39:1"),
    SAFE_ZONES("Safe")
}

enum class PerformanceProfile(val label: String) {
    MAX_QUALITY("Max Quality"),
    BALANCED("Balanced"),
    THERMAL_SAFE("Thermal Safe")
}

enum class ReferenceMatchMode(val label: String, val strengthHint: Float) {
    MATCH_CLOSELY("Match Closely", 1.0f),
    INSPIRED("Inspired", 0.72f),
    NATURAL_REALISM("Natural Realism", 0.55f),
    ARTISTIC_GRADE("Artistic Grade", 1.15f)
}

enum class AiEngineType(val label: String) {
    GEMINI_FIREBASE("Gemini (Built-in)"),
    CUSTOM_OPENAI("Custom API")
}

enum class AiApiProtocol(val label: String) {
    OPENAI_COMPATIBLE("OpenAI-Compatible"),
    ANTHROPIC_MESSAGES("Anthropic Messages")
}

@Immutable
data class ColorWheelState(
    val x: Float = 0f, // -1..1 (cos*sat)
    val y: Float = 0f, // -1..1 (sin*sat)
    val luminance: Float = 0f // -1..1
) {
    val isNeutral: Boolean get() = x == 0f && y == 0f && luminance == 0f
}

@Immutable
data class HslChannel(
    val hue: Float = 0f,        // -30..30 deg
    val saturation: Float = 0f, // -1..1
    val luminance: Float = 0f   // -1..1
)

@Immutable
data class CurveControlPoints(
    val master: List<Float> = listOf(0f, 0.25f, 0.5f, 0.75f, 1f),
    val red: List<Float> = listOf(0f, 0.25f, 0.5f, 0.75f, 1f),
    val green: List<Float> = listOf(0f, 0.25f, 0.5f, 0.75f, 1f),
    val blue: List<Float> = listOf(0f, 0.25f, 0.5f, 0.75f, 1f)
) {
    fun isNeutral(): Boolean {
        val def = listOf(0f, 0.25f, 0.5f, 0.75f, 1f)
        fun eq(a: List<Float>) = a.size == def.size && a.indices.all { kotlin.math.abs(a[it] - def[it]) < 0.002f }
        return eq(master) && eq(red) && eq(green) && eq(blue)
    }
}

@Immutable
data class LutProfile(
    val name: String,
    val size: Int,
    val data: FloatArray, // flattened RGB triplets length = size^3 * 3
    val domainMin: FloatArray = floatArrayOf(0f, 0f, 0f),
    val domainMax: FloatArray = floatArrayOf(1f, 1f, 1f)
) {
    override fun equals(other: Any?): Boolean =
        other is LutProfile && other.name == name && other.size == size && other.data.contentEquals(data)

    override fun hashCode(): Int = 31 * name.hashCode() + size
}

@Immutable
data class LensCapabilities(
    val cameraId: String,
    val isFront: Boolean,
    val lensLabel: String,
    val focalLengthMm: Float,
    val aperture: Float,
    val maxJpegWidth: Int,
    val maxJpegHeight: Int,
    val maxYuvWidth: Int,
    val maxYuvHeight: Int,
    val isoMin: Int,
    val isoMax: Int,
    val exposureTimeMinNs: Long,
    val exposureTimeMaxNs: Long,
    val supportsManualSensor: Boolean,
    val supportsManualFocus: Boolean,
    val focusCalibration: String,
    val minFocusDistanceDiopters: Float,
    val supportsManualWbGains: Boolean,
    val supportsAeLock: Boolean,
    val supportsAwbLock: Boolean,
    val supportsRawDng: Boolean,
    val supportsOis: Boolean,
    val supportsEis: Boolean,
    val supportsFlash: Boolean,
    val aeCompMin: Int,
    val aeCompMax: Int,
    val aeCompStep: Float,
    val hardwareLevel: String,
    val video1080p30Verified: Boolean,
    val video4kProfileListed: Boolean,
    val video4kVerified: Boolean,
    val supportsBurstYuv: Boolean,
    val measuredBurstFps: Float,
    val maxZoomRatio: Float,
    val maxTorchStrengthLevel: Int = 1,
    val supportedExtensions: List<String> = emptyList(),
    val lensDistortionK1: Float = 0f,
    val vendorReadOnlyKeys: List<String> = emptyList(),
    val isRuntimeProbed: Boolean = false,
    val notes: List<String> = emptyList()
) {
    val megapixelsLabel: String
        get() {
            val mp = (maxJpegWidth.toLong() * maxJpegHeight.toLong()) / 1_000_000.0
            return String.format(java.util.Locale.US, "%.1f MP", mp)
        }
}

/**
 * Unified camera, color grading, computational, video, and monitoring state.
 * Every control inside [AdjustmentRegistry] maps directly to a real field or key inside [params].
 */
@Immutable
data class CameraSettings(
    val params: Map<String, Float> = AdjustmentRegistry.defaultValues(),
    val curves: CurveControlPoints = CurveControlPoints(),
    val shadowWheel: ColorWheelState = ColorWheelState(),
    val midtoneWheel: ColorWheelState = ColorWheelState(),
    val highlightWheel: ColorWheelState = ColorWheelState(),
    val hslChannels: List<HslChannel> = List(8) { HslChannel() },
    val activeLutName: String? = null,
    val guideOverlay: GuideOverlay = GuideOverlay.THIRDS,
    val aeLocked: Boolean = false,
    val awbLocked: Boolean = false,
    val afLocked: Boolean = false,
    val autoExposure: Boolean = true,
    val autoFocus: Boolean = true,
    val autoWhiteBalance: Boolean = true,
    val flashEnabled: Boolean = false,
    val eisEnabled: Boolean = true,
    val showBeforeAfter: Boolean = false,
    val splitPosition: Float = 0.5f,
    val activePresetId: String = "natural",
    val presetIntensity: Float = 1.0f
) {
    operator fun get(key: String): Float = params[key] ?: AdjustmentRegistry.defaultFor(key)

    fun withParam(key: String, value: Float): CameraSettings {
        val def = AdjustmentRegistry.byKey(key)
        val clamped = if (def != null) value.coerceIn(def.min, def.max) else value
        return copy(params = params + (key to clamped))
    }

    fun blendWith(other: CameraSettings, factor: Float): CameraSettings {
        val t = factor.coerceIn(0f, 1f)
        val blendedParams = params.toMutableMap()
        val allKeys = params.keys + other.params.keys
        for (k in allKeys) {
            val def = AdjustmentRegistry.byKey(k)
            if (def?.scope == ControlScope.HARDWARE) {
                blendedParams[k] = if (t >= 0.5f) other[k] else this[k]
            } else {
                val a = this[k]
                val b = other[k]
                blendedParams[k] = a + (b - a) * t
            }
        }
        fun lerpWheel(a: ColorWheelState, b: ColorWheelState) = ColorWheelState(
            x = a.x + (b.x - a.x) * t,
            y = a.y + (b.y - a.y) * t,
            luminance = a.luminance + (b.luminance - a.luminance) * t
        )
        fun lerpList(a: List<Float>, b: List<Float>) =
            a.zip(b) { x, y -> x + (y - x) * t }
        return copy(
            params = blendedParams,
            shadowWheel = lerpWheel(shadowWheel, other.shadowWheel),
            midtoneWheel = lerpWheel(midtoneWheel, other.midtoneWheel),
            highlightWheel = lerpWheel(highlightWheel, other.highlightWheel),
            curves = CurveControlPoints(
                master = lerpList(curves.master, other.curves.master),
                red = lerpList(curves.red, other.curves.red),
                green = lerpList(curves.green, other.curves.green),
                blue = lerpList(curves.blue, other.curves.blue)
            ),
            hslChannels = hslChannels.zip(other.hslChannels) { a, b ->
                HslChannel(
                    hue = a.hue + (b.hue - a.hue) * t,
                    saturation = a.saturation + (b.saturation - a.saturation) * t,
                    luminance = a.luminance + (b.luminance - a.luminance) * t
                )
            }
        )
    }
}

@Immutable
data class PresetItem(
    val id: String,
    val name: String,
    val category: String,
    val description: String,
    val isBuiltIn: Boolean,
    val isFavorite: Boolean = false,
    val settings: CameraSettings,
    val accentHex: Long = 0xFFF59E0B
)

@Immutable
data class HistogramData(
    val red: FloatArray = FloatArray(64),
    val green: FloatArray = FloatArray(64),
    val blue: FloatArray = FloatArray(64),
    val luma: FloatArray = FloatArray(64),
    val highlightClipPercent: Float = 0f,
    val shadowClipPercent: Float = 0f,
    val avgLuma: Float = 0.5f,
    val waveformGrid: FloatArray = FloatArray(32 * 16),
    val vectorscopeGrid: FloatArray = FloatArray(24 * 24),
    val flickerScore: Float = 0f
) {
    override fun equals(other: Any?): Boolean =
        other is HistogramData &&
            avgLuma == other.avgLuma &&
            highlightClipPercent == other.highlightClipPercent &&
            shadowClipPercent == other.shadowClipPercent &&
            flickerScore == other.flickerScore &&
            luma.contentEquals(other.luma) &&
            waveformGrid.contentEquals(other.waveformGrid) &&
            vectorscopeGrid.contentEquals(other.vectorscopeGrid)

    override fun hashCode(): Int {
        var result = avgLuma.hashCode()
        result = 31 * result + flickerScore.hashCode()
        result = 31 * result + luma.contentHashCode()
        result = 31 * result + waveformGrid.contentHashCode()
        result = 31 * result + vectorscopeGrid.contentHashCode()
        return result
    }
}

@Immutable
data class PerformanceTelemetry(
    val openLatencyMs: Long = 0L,
    val captureLatencyMs: Long = 0L,
    val processingDurationMs: Long = 0L,
    val previewFps: Float = 0f,
    val usedRamMb: Long = 0L,
    val totalRamMb: Long = 5857L,
    val thermalStatusLabel: String = "Nominal",
    val thermalLevel: Int = 0,
    val batteryPercent: Int = 100,
    val batteryTempC: Float = 30.0f,
    val glVersion: String = "OpenGL ES 3.2",
    val activeProfile: PerformanceProfile = PerformanceProfile.BALANCED,
    val lastCaptureResolution: String = "—",
    val lastProcessingPath: String = "Idle",
    val lastBurstFrameCount: Int = 0,
    val lastMeasuredEvSpread: Float = 0f,
    val isThermalThrottled: Boolean = false
)

@Immutable
data class AiChangeDiff(
    val key: String,
    val label: String,
    val scope: ControlScope,
    val oldValue: String,
    val newValue: String
)

@Immutable
data class AiRecipe(
    val title: String,
    val summary: String,
    val photographicStyle: String = "",
    val lightingMood: String = "",
    val colorPalette: List<String> = emptyList(),
    val appliedParams: Map<String, Float> = emptyMap(),
    val resetFirst: Boolean = false,
    val shadowWheel: ColorWheelState? = null,
    val midtoneWheel: ColorWheelState? = null,
    val highlightWheel: ColorWheelState? = null,
    val hslAdjustments: Map<Int, HslChannel> = emptyMap(),
    val curvePreset: String? = null,
    val customCurves: CurveControlPoints? = null,
    val lutName: String? = null,
    val applyPresetId: String? = null,
    val presetIntensity: Float? = null,
    val blendPresetAId: String? = null,
    val blendPresetBId: String? = null,
    val blendFactor: Float? = null,
    val autoExposure: Boolean? = null,
    val autoWhiteBalance: Boolean? = null,
    val autoFocus: Boolean? = null,
    val aeLocked: Boolean? = null,
    val awbLocked: Boolean? = null,
    val flashEnabled: Boolean? = null,
    val eisEnabled: Boolean? = null,
    val zoomRatio: Float? = null,
    val cameraFacing: String? = null,
    val guideOverlay: GuideOverlay? = null,
    val showBeforeAfter: Boolean? = null,
    val splitPosition: Float? = null,
    val uiMode: UiMode? = null,
    val openSheetName: String? = null,
    val saveAsPresetName: String? = null,
    val recommendedMode: CaptureMode? = null,
    val physicalLimitations: List<String> = emptyList(),
    val compositionTips: List<String> = emptyList(),
    val changes: List<AiChangeDiff> = emptyList(),
    val rawReasoningNote: String = ""
)

@Immutable
data class AiProviderConfig(
    val engineType: AiEngineType = AiEngineType.GEMINI_FIREBASE,
    val providerId: String = "openrouter",
    val protocol: AiApiProtocol = AiApiProtocol.OPENAI_COMPATIBLE,
    val providerName: String = "OpenRouter",
    val baseUrl: String = "https://openrouter.ai/api/v1",
    val modelName: String = "google/gemini-2.5-flash",
    val visionCapable: Boolean = true,
    val hasApiKey: Boolean = false
)

@Immutable
data class CapturedMediaItem(
    val id: String,
    val uriString: String,
    val originalUriString: String? = null,
    val title: String,
    val isVideo: Boolean,
    val timestampMs: Long,
    val width: Int,
    val height: Int,
    val processingSummary: String,
    val presetName: String,
    val iso: Int,
    val shutterLabel: String
)

sealed interface AiOperationState {
    data object Idle : AiOperationState
    data class Thinking(val status: String) : AiOperationState
    data class Success(val recipe: AiRecipe) : AiOperationState
    data class Error(val message: String) : AiOperationState
}

/**
 * Provides accurate runtime baseline capabilities derived from TECNO Spark 30C (KL5) diagnostics.
 * Always overwritten with live Camera2 probing when hardware is accessible.
 */
object DeviceBaseline {
    val rearCamera0 = LensCapabilities(
        cameraId = "0",
        isFront = false,
        lensLabel = "26mm Wide",
        focalLengthMm = 3.86f,
        aperture = 1.8f,
        maxJpegWidth = 4064,
        maxJpegHeight = 3048,
        maxYuvWidth = 4064,
        maxYuvHeight = 3048,
        isoMin = 100,
        isoMax = 16000,
        exposureTimeMinNs = 100_000L, // 1/10000s
        exposureTimeMaxNs = 30_000_000_000L, // 30s
        supportsManualSensor = true,
        supportsManualFocus = true,
        focusCalibration = "Uncalibrated",
        minFocusDistanceDiopters = 10.0f,
        supportsManualWbGains = true,
        supportsAeLock = true,
        supportsAwbLock = true,
        supportsRawDng = false,
        supportsOis = false,
        supportsEis = true,
        supportsFlash = true,
        aeCompMin = -12,
        aeCompMax = 12,
        aeCompStep = 0.25f,
        hardwareLevel = "FULL (Baseline)",
        video1080p30Verified = true,
        video4kProfileListed = true,
        video4kVerified = false,
        supportsBurstYuv = true,
        measuredBurstFps = 4.6f,
        maxZoomRatio = 4.0f,
        notes = listOf(
            "4064×3048 (12.39 MP) JPEG/YUV verified baseline (no 50 MP HAL stream).",
            "RAW/DNG and OIS unavailable; EIS exposed.",
            "HAL ignores AE bracket requests — custom manual ISO/shutter bracketing used instead.",
            "4K/30 profile enumerated but failed MediaRecorder prep — locked behind experimental warning."
        )
    )

    val frontCamera1 = LensCapabilities(
        cameraId = "1",
        isFront = true,
        lensLabel = "24mm Front",
        focalLengthMm = 2.95f,
        aperture = 2.0f,
        maxJpegWidth = 3264,
        maxJpegHeight = 2448,
        maxYuvWidth = 3264,
        maxYuvHeight = 2448,
        isoMin = 100,
        isoMax = 2400,
        exposureTimeMinNs = 100_000L,
        exposureTimeMaxNs = 200_000_000L, // 1/5s
        supportsManualSensor = true,
        supportsManualFocus = false,
        focusCalibration = "Fixed Focus",
        minFocusDistanceDiopters = 0.0f,
        supportsManualWbGains = true,
        supportsAeLock = true,
        supportsAwbLock = true,
        supportsRawDng = false,
        supportsOis = false,
        supportsEis = true,
        supportsFlash = false,
        aeCompMin = -12,
        aeCompMax = 12,
        aeCompStep = 0.25f,
        hardwareLevel = "FULL (Baseline)",
        video1080p30Verified = true,
        video4kProfileListed = false,
        video4kVerified = false,
        supportsBurstYuv = true,
        measuredBurstFps = 3.7f,
        maxZoomRatio = 2.0f,
        notes = listOf(
            "3264×2448 (~8 MP) JPEG/YUV verified baseline.",
            "Fixed-focus lens: manual focus slider disabled.",
            "Manual ISO 100–2400 and shutter up to 1/5s verified baseline.",
            "1080p/30 video verified working."
        )
    )
}
