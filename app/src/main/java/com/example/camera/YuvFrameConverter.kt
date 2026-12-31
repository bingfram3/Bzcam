package com.example.camera

import android.media.Image
import androidx.camera.core.ImageProxy
import java.nio.ByteBuffer
import kotlin.math.ln
import kotlin.math.pow

/**
 * Shared YUV_420_888 conversion and white-balance gain math used by both
 * CameraXEngine (ImageAnalysis) and Camera2Engine (ImageReader).
 */
internal object YuvFrameConverter {

    fun kelvinToGains(
        kelvin: Float,
        rTrim: Float,
        gTrim: Float,
        bTrim: Float
    ): Triple<Float, Float, Float> {
        val k = (kelvin / 100f).coerceIn(20f, 100f)
        val r = if (k <= 66f) 1.0f else (329.6987f * (k - 60f).pow(-0.1332f) / 255f).coerceIn(0.6f, 1.4f)
        val g = if (k <= 66f) {
            (99.4708f * ln(k.toDouble()).toFloat() - 161.1196f) / 255f
        } else {
            288.1221f * (k - 60f).pow(-0.0755f) / 255f
        }.coerceIn(0.7f, 1.2f)
        val b = if (k >= 66f) 1.0f else if (k <= 19f) 0.5f else {
            (138.5177f * ln((k - 10f).toDouble()).toFloat() - 305.0448f) / 255f
        }.coerceIn(0.55f, 1.4f)
        val invR = (1.55f / r.coerceAtLeast(0.45f)) * (rTrim / 1.55f).coerceIn(0.5f, 2f)
        val invG = (1.0f / g.coerceAtLeast(0.55f)) * gTrim.coerceIn(0.6f, 1.6f)
        val invB = (1.55f / b.coerceAtLeast(0.45f)) * (bTrim / 1.55f).coerceIn(0.5f, 2f)
        return Triple(invR.coerceIn(0.6f, 3.2f), invG.coerceIn(0.6f, 2.0f), invB.coerceIn(0.6f, 3.2f))
    }

    fun fromImage(
        image: Image,
        sensorOrient: Int,
        displayRot: Int,
        isFront: Boolean,
        iso: Int,
        shutterNs: Long
    ): RawCapturedFrame {
        val yPlane = image.planes[0]
        val uPlane = image.planes[1]
        val vPlane = image.planes[2]
        val totalRot = computeRotationDegrees(sensorOrient, displayRot, isFront)
        return convertPlanes(
            width = image.width,
            height = image.height,
            yBuf = yPlane.buffer,
            uBuf = uPlane.buffer,
            vBuf = vPlane.buffer,
            yRowStride = yPlane.rowStride,
            yPixelStride = yPlane.pixelStride,
            uvRowStride = uPlane.rowStride,
            uvPixelStride = uPlane.pixelStride,
            rotationDegrees = totalRot,
            iso = iso,
            shutterNs = shutterNs
        )
    }

    fun fromImageProxy(
        proxy: ImageProxy,
        rotationDegrees: Int,
        iso: Int,
        shutterNs: Long
    ): RawCapturedFrame {
        val yPlane = proxy.planes[0]
        val uPlane = proxy.planes[1]
        val vPlane = proxy.planes[2]
        return convertPlanes(
            width = proxy.width,
            height = proxy.height,
            yBuf = yPlane.buffer,
            uBuf = uPlane.buffer,
            vBuf = vPlane.buffer,
            yRowStride = yPlane.rowStride,
            yPixelStride = yPlane.pixelStride,
            uvRowStride = uPlane.rowStride,
            uvPixelStride = uPlane.pixelStride,
            rotationDegrees = rotationDegrees,
            iso = iso,
            shutterNs = shutterNs
        )
    }

    fun computeRotationDegrees(sensorOrient: Int, displayRot: Int, isFront: Boolean): Int {
        return if (isFront) (sensorOrient + displayRot) % 360
        else (sensorOrient - displayRot + 360) % 360
    }

    private fun convertPlanes(
        width: Int,
        height: Int,
        yBuf: ByteBuffer,
        uBuf: ByteBuffer,
        vBuf: ByteBuffer,
        yRowStride: Int,
        yPixelStride: Int,
        uvRowStride: Int,
        uvPixelStride: Int,
        rotationDegrees: Int,
        iso: Int,
        shutterNs: Long
    ): RawCapturedFrame {
        val pixels = IntArray(width * height)
        var lumaSum = 0.0

        val yDup = yBuf.duplicate()
        val uDup = uBuf.duplicate()
        val vDup = vBuf.duplicate()
        val yBase = yDup.position()
        val uBase = uDup.position()
        val vBase = vDup.position()
        val yLimit = yDup.limit()
        val uLimit = uDup.limit()
        val vLimit = vDup.limit()

        val ySpan = ((width - 1).coerceAtLeast(0) * yPixelStride + 1).coerceAtLeast(1)
        val uvWidth = (width + 1) ushr 1
        val uvSpan = ((uvWidth - 1).coerceAtLeast(0) * uvPixelStride + 1).coerceAtLeast(1)
        val yRow = ByteArray(ySpan)
        val uRow = ByteArray(uvSpan)
        val vRow = ByteArray(uvSpan)

        for (y in 0 until height) {
            val yStart = yBase + y * yRowStride
            val yAvail = (yLimit - yStart).coerceIn(0, ySpan)
            if (yAvail > 0) {
                yDup.position(yStart)
                yDup.get(yRow, 0, yAvail)
            }

            if ((y and 1) == 0) {
                val uvY = y ushr 1
                val uStart = uBase + uvY * uvRowStride
                val uAvail = (uLimit - uStart).coerceIn(0, uvSpan)
                if (uAvail > 0) {
                    uDup.position(uStart)
                    uDup.get(uRow, 0, uAvail)
                }
                val vStart = vBase + uvY * uvRowStride
                val vAvail = (vLimit - vStart).coerceIn(0, uvSpan)
                if (vAvail > 0) {
                    vDup.position(vStart)
                    vDup.get(vRow, 0, vAvail)
                }
            }

            val dstRowOff = y * width
            var yOffset = 0
            for (x in 0 until width) {
                val yVal = if (yOffset < yAvail) yRow[yOffset].toInt() and 0xFF else 0
                yOffset += yPixelStride

                val uvIdx = (x shr 1) * uvPixelStride
                val uVal = if (uvIdx < uvSpan) (uRow[uvIdx].toInt() and 0xFF) - 128 else 0
                val vVal = if (uvIdx < uvSpan) (vRow[uvIdx].toInt() and 0xFF) - 128 else 0

                val yShifted = yVal shl 10
                val r = ((yShifted + 1436 * vVal + 512) shr 10).coerceIn(0, 255)
                val g = ((yShifted - 352 * uVal - 731 * vVal + 512) shr 10).coerceIn(0, 255)
                val b = ((yShifted + 1815 * uVal + 512) shr 10).coerceIn(0, 255)
                pixels[dstRowOff + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                lumaSum += yVal
            }
        }

        return RawCapturedFrame(
            width = width,
            height = height,
            argbPixels = pixels,
            rotationDegrees = rotationDegrees,
            iso = iso,
            shutterNs = shutterNs,
            avgLuma = ((lumaSum / (width.toDouble() * height.toDouble()).coerceAtLeast(1.0)) / 255.0).toFloat(),
            isYuvSource = true
        )
    }
}
