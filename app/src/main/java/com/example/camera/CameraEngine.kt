package com.example.camera

import android.graphics.SurfaceTexture
import androidx.lifecycle.LifecycleOwner
import com.example.model.CameraSettings
import com.example.model.LensCapabilities
import java.io.File

/**
 * Captured still frame abstraction supporting both YUV_420_888 computational inputs
 * and JPEG fallback buffers.
 */
data class RawCapturedFrame(
    val width: Int,
    val height: Int,
    val argbPixels: IntArray,
    val rotationDegrees: Int,
    val iso: Int,
    val shutterNs: Long,
    val avgLuma: Float,
    val isYuvSource: Boolean
)

data class LiveExposureReadout(
    val iso: Int = 100,
    val shutterNs: Long = 16_666_667L,
    val focusDistance: Float = 0f,
    val kelvinApprox: Int = 5600
)

/**
 * Common camera engine contract allowing CameraX + Camera2Interop to serve as the
 * primary engine while preserving Camera2Engine as a zero-regression fallback.
 */
interface CameraEngine {
    val engineName: String

    fun bindLifecycleOwner(owner: LifecycleOwner) = Unit

    fun openCamera(
        lens: LensCapabilities,
        surfaceTexture: SurfaceTexture,
        settings: CameraSettings
    )

    fun updateSettings(settings: CameraSettings)

    fun setCaptureModeVideo(enabled: Boolean) = Unit

    fun setZoom(zoom: Float)

    fun triggerTapToFocus(normX: Float, normY: Float)

    suspend fun captureComputationalBurst(
        frameCount: Int,
        enableManualBracket: Boolean,
        bracketEvSpan: Float,
        baseIso: Int,
        baseShutterNs: Long,
        displayRotationDegrees: Int
    ): List<RawCapturedFrame>

    fun startVideoRecording(
        outputFile: File,
        onStarted: () -> Unit,
        onPrepFailed: (String) -> Unit
    )

    fun stopVideoRecording(onFinalized: (File?) -> Unit)

    fun closeSessionAndDevice()

    fun release()
}
