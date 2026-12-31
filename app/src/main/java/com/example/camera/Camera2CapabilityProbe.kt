package com.example.camera

import android.content.Context
import android.graphics.ImageFormat
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraExtensionCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CameraMetadata
import android.media.CamcorderProfile
import android.media.MediaRecorder
import android.os.Build
import android.util.Log
import com.example.model.DeviceBaseline
import com.example.model.LensCapabilities

/**
 * Dynamically probes every safe, accessible Camera2 capability on the host device
 * (including read-only MediaTek / Transsion vendor tag discovery) instead of hardcoding specs.
 * Falls back cleanly to baseline diagnostics only if no Camera2 device is accessible.
 */
object Camera2CapabilityProbe {
    private const val TAG = "Camera2Probe"

    fun probeAll(context: Context): List<LensCapabilities> {
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
            ?: return listOf(DeviceBaseline.rearCamera0, DeviceBaseline.frontCamera1)

        val ids = try {
            manager.cameraIdList
        } catch (e: Exception) {
            Log.e(TAG, "Failed to list camera IDs", e)
            return listOf(DeviceBaseline.rearCamera0, DeviceBaseline.frontCamera1)
        }

        if (ids.isEmpty()) {
            return listOf(DeviceBaseline.rearCamera0, DeviceBaseline.frontCamera1)
        }

        val probed = mutableListOf<LensCapabilities>()
        for (id in ids) {
            try {
                val chars = manager.getCameraCharacteristics(id)
                val facing = chars.get(CameraCharacteristics.LENS_FACING) ?: continue
                if (facing == CameraCharacteristics.LENS_FACING_EXTERNAL) continue
                probed.add(probeCamera(manager, id, chars))
            } catch (e: Exception) {
                Log.w(TAG, "Skipping camera $id due to probe error", e)
            }
        }

        if (probed.isEmpty()) {
            return listOf(DeviceBaseline.rearCamera0, DeviceBaseline.frontCamera1)
        }

        // Prefer primary rear first, primary front second
        return probed.sortedBy { if (it.isFront) 1 else 0 }
    }

    private fun probeCamera(manager: CameraManager, cameraId: String, chars: CameraCharacteristics): LensCapabilities {
        val isFront = chars.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_FRONT
        val base = if (isFront) DeviceBaseline.frontCamera1 else DeviceBaseline.rearCamera0

        val caps = chars.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES) ?: IntArray(0)
        val supportsManualSensor = caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR)
        val supportsManualPost = caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_POST_PROCESSING)
        val supportsRaw = caps.contains(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW)

        val streamMap = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        val maxJpeg = streamMap?.getOutputSizes(ImageFormat.JPEG)
            ?.maxByOrNull { it.width.toLong() * it.height.toLong() }
        val maxYuv = streamMap?.getOutputSizes(ImageFormat.YUV_420_888)
            ?.maxByOrNull { it.width.toLong() * it.height.toLong() }

        val isoRange = chars.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)
        val expRange = chars.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)
        val minFocusDist = chars.get(CameraCharacteristics.LENS_INFO_MINIMUM_FOCUS_DISTANCE) ?: 0f
        val afModes = chars.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES) ?: IntArray(0)
        val supportsManualFocus = minFocusDist > 0f && afModes.contains(CameraMetadata.CONTROL_AF_MODE_OFF)

        val focusCalib = when (chars.get(CameraCharacteristics.LENS_INFO_FOCUS_DISTANCE_CALIBRATION)) {
            CameraCharacteristics.LENS_INFO_FOCUS_DISTANCE_CALIBRATION_CALIBRATED -> "Calibrated"
            CameraCharacteristics.LENS_INFO_FOCUS_DISTANCE_CALIBRATION_APPROXIMATE -> "Approximate"
            CameraCharacteristics.LENS_INFO_FOCUS_DISTANCE_CALIBRATION_UNCALIBRATED -> "Uncalibrated"
            else -> if (minFocusDist <= 0f) "Fixed Focus" else "Unknown"
        }

        val awbModes = chars.get(CameraCharacteristics.CONTROL_AWB_AVAILABLE_MODES) ?: IntArray(0)
        val supportsManualWbGains = supportsManualPost && awbModes.contains(CameraMetadata.CONTROL_AWB_MODE_OFF)

        val oisModes = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION) ?: IntArray(0)
        val supportsOis = oisModes.contains(CameraMetadata.LENS_OPTICAL_STABILIZATION_MODE_ON)

        val eisModes = chars.get(CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES) ?: IntArray(0)
        val supportsEis = eisModes.contains(CameraMetadata.CONTROL_VIDEO_STABILIZATION_MODE_ON)

        val aeCompRange = chars.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE)
        val aeCompStep = chars.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_STEP)?.toFloat() ?: 0.25f

        val focalLengths = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)
        val focal = focalLengths?.firstOrNull() ?: base.focalLengthMm
        val apertures = chars.get(CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES)
        val aperture = apertures?.firstOrNull() ?: base.aperture

        val hwLevel = when (chars.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL)) {
            CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_3 -> "LEVEL_3"
            CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_FULL -> "FULL"
            CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LIMITED -> "LIMITED"
            CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_LEGACY -> "LEGACY"
            CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL_EXTERNAL -> "EXTERNAL"
            else -> "UNKNOWN"
        }

        val flashAvailable = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        val maxTorchStrength = if (flashAvailable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            chars.get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL) ?: 1
        } else {
            1
        }
        val supportsAeLock = chars.get(CameraCharacteristics.CONTROL_AE_LOCK_AVAILABLE) == true
        val supportsAwbLock = chars.get(CameraCharacteristics.CONTROL_AWB_LOCK_AVAILABLE) == true

        val maxZoom = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            chars.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE)?.upper ?: base.maxZoomRatio
        } else {
            chars.get(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM) ?: base.maxZoomRatio
        }

        val videoSizes = streamMap?.getOutputSizes(MediaRecorder::class.java).orEmpty()
        val has1080p = videoSizes.any { it.width >= 1920 && it.height >= 1080 }
        val has4k = videoSizes.any { it.width >= 3840 && it.height >= 2160 }
        val camIdInt = cameraId.toIntOrNull()
        @Suppress("DEPRECATION")
        val has1080Profile = camIdInt != null && runCatching {
            CamcorderProfile.hasProfile(camIdInt, CamcorderProfile.QUALITY_1080P)
        }.getOrDefault(has1080p)

        // Safe read-only vendor key discovery (never writes undocumented tags!)
        val vendorKeys = runCatching {
            chars.keys
                .map { it.name }
                .filter {
                    val lower = it.lowercase()
                    lower.contains("mediatek") ||
                        lower.contains("mtk") ||
                        lower.contains("transsion") ||
                        lower.contains("tecno") ||
                        lower.contains("vendor") ||
                        lower.contains("mfnr") ||
                        lower.contains("hdr") ||
                        lower.contains("nr")
                }
                .distinct()
                .sorted()
                .take(40)
        }.getOrDefault(emptyList())

        val supportedExtensions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                val extChars = manager.getCameraExtensionCharacteristics(cameraId)
                extChars.supportedExtensions.mapNotNull { ext ->
                    when (ext) {
                        CameraExtensionCharacteristics.EXTENSION_AUTOMATIC -> "Auto"
                        CameraExtensionCharacteristics.EXTENSION_HDR -> "HDR"
                        CameraExtensionCharacteristics.EXTENSION_NIGHT -> "Night"
                        CameraExtensionCharacteristics.EXTENSION_BOKEH -> "Bokeh"
                        CameraExtensionCharacteristics.EXTENSION_FACE_RETOUCH -> "Retouch"
                        else -> null
                    }
                }.distinct()
            }.getOrDefault(emptyList())
        } else {
            emptyList()
        }

        val distortionK1 = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching {
                val coeffs = chars.get(CameraCharacteristics.LENS_DISTORTION)
                coeffs?.firstOrNull()?.takeIf { it.isFinite() } ?: 0f
            }.getOrDefault(0f)
        } else {
            0f
        }

        val dynamicNotes = buildList {
            add("Runtime Camera2 probe complete: $hwLevel (${Build.MODEL}, API ${Build.VERSION.SDK_INT}).")
            if (maxJpeg != null) add("Max JPEG verified from HAL: ${maxJpeg.width}×${maxJpeg.height}.")
            if (maxYuv != null) add("Max YUV_420_888 verified from HAL: ${maxYuv.width}×${maxYuv.height}.")
            if (!supportsRaw) add("RAW/DNG capture is NOT exposed by this sensor HAL.")
            if (!supportsOis) add("OIS unavailable — electronic stabilization (EIS=${supportsEis}) used.")
            if (isFront && !supportsManualFocus) add("Fixed-focus front lens — manual focus disabled honestly.")
            if (has4k && !isFront) {
                add("4K/30 profile listed in stream map but unverified on KL5 — disabled by default for stability.")
            }
            if (supportedExtensions.isNotEmpty()) {
                add("Vendor Camera Extensions exposed: ${supportedExtensions.joinToString(", ")}.")
            } else {
                add("No vendor Camera2 Extensions (HDR/Night/Bokeh) exposed on this sensor.")
            }
            if (distortionK1 != 0f) {
                add("LENS_DISTORTION intrinsic k1=${String.format(java.util.Locale.US, "%.4f", distortionK1)} available for auto-correction.")
            }
            if (flashAvailable) {
                if (maxTorchStrength > 1) {
                    add("Multi-level torch supported ($maxTorchStrength hardware steps).")
                } else {
                    add("Single-level torch only (On/Off; brightness slider unavailable on this HAL).")
                }
            }
            if (vendorKeys.isNotEmpty()) {
                add("Discovered ${vendorKeys.size} read-only vendor keys (not written blindly).")
            }
        }

        val eqMm = if (isFront) 24 else 26
        return LensCapabilities(
            cameraId = cameraId,
            isFront = isFront,
            lensLabel = if (isFront) "${eqMm}mm Front" else "${eqMm}mm Wide",
            focalLengthMm = focal,
            aperture = aperture,
            maxJpegWidth = maxJpeg?.width ?: base.maxJpegWidth,
            maxJpegHeight = maxJpeg?.height ?: base.maxJpegHeight,
            maxYuvWidth = maxYuv?.width ?: base.maxYuvWidth,
            maxYuvHeight = maxYuv?.height ?: base.maxYuvHeight,
            isoMin = isoRange?.lower ?: base.isoMin,
            isoMax = isoRange?.upper ?: base.isoMax,
            exposureTimeMinNs = expRange?.lower ?: base.exposureTimeMinNs,
            exposureTimeMaxNs = expRange?.upper ?: base.exposureTimeMaxNs,
            supportsManualSensor = supportsManualSensor,
            supportsManualFocus = supportsManualFocus,
            focusCalibration = focusCalib,
            minFocusDistanceDiopters = minFocusDist,
            supportsManualWbGains = supportsManualWbGains,
            supportsAeLock = supportsAeLock,
            supportsAwbLock = supportsAwbLock,
            supportsRawDng = supportsRaw,
            supportsOis = supportsOis,
            supportsEis = supportsEis,
            supportsFlash = flashAvailable,
            aeCompMin = aeCompRange?.lower ?: base.aeCompMin,
            aeCompMax = aeCompRange?.upper ?: base.aeCompMax,
            aeCompStep = aeCompStep,
            hardwareLevel = hwLevel,
            video1080p30Verified = has1080p || has1080Profile,
            video4kProfileListed = has4k,
            video4kVerified = false, // Always verified only after actual MediaRecorder prepare success
            supportsBurstYuv = maxYuv != null,
            measuredBurstFps = base.measuredBurstFps,
            maxZoomRatio = maxZoom.coerceAtLeast(1f),
            maxTorchStrengthLevel = maxTorchStrength.coerceAtLeast(1),
            supportedExtensions = supportedExtensions,
            lensDistortionK1 = distortionK1,
            vendorReadOnlyKeys = vendorKeys,
            isRuntimeProbed = true,
            notes = dynamicNotes
        )
    }
}
