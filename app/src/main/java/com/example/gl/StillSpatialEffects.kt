package com.example.gl

import com.example.model.CameraSettings
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Full-resolution still-capture parity for spatial grading effects that previously ran only
 * in the live GLES preview:
 * - Clarity (midtone-weighted local contrast via wide blur envelope)
 * - Texture (fine-frequency skin/shadow-safe micro-contrast)
 * - Pro-Mist Bloom (soft creamy diffusion around bright highlights)
 * - Film Halation (warm red-orange fringe bleeding off specular edges)
 * - Orton Dream Glow (soft luminous mid-high haze)
 */
internal object StillSpatialEffects {

    fun applySpatialEffects(
        pixels: IntArray,
        w: Int,
        h: Int,
        settings: CameraSettings
    ) {
        if (w < 8 || h < 8 || pixels.size < w * h) return

        val clarity = settings["det_clarity"]
        val texture = settings["det_texture"]
        val bloom = settings["fx_bloom"].coerceIn(0f, 1f)
        val halation = settings["fx_halation"].coerceIn(0f, 1f)
        val glow = settings["fx_glow"].coerceIn(0f, 1f)

        val needClarity = abs(clarity) > 0.01f
        val needTexture = abs(texture) > 0.01f
        val needDiffusion = bloom > 0.01f || halation > 0.01f || glow > 0.01f
        if (!needClarity && !needTexture && !needDiffusion) return

        // Downsampled 1/4-res buffers for fast, creamy wide-radius convolutions
        val dw = max(8, w / 4)
        val dh = max(8, h / 4)
        val dSize = dw * dh

        val blurLuma = if (needClarity) buildBlurredLuma(pixels, w, h, dw, dh) else null
        val bloomRgb = if (needDiffusion) buildDiffusionMap(pixels, w, h, dw, dh, bloom, halation, glow) else null
        val texRowUp = if (needTexture) FloatArray(w) else null
        val texRowCur = if (needTexture) FloatArray(w) else null
        val texRowDown = if (needTexture) FloatArray(w) else null
        if (needTexture) {
            for (x in 0 until w) {
                texRowUp!![x] = lumaOf(pixels[x])
                texRowCur!![x] = lumaOf(pixels[w + x])
                texRowDown!![x] = lumaOf(pixels[2 * w + x])
            }
        }

        for (y in 0 until h) {
            if (needTexture && y >= 2 && y < h - 1) {
                // Shift previous down/cur up and populate new down row (y + 1) from untouched pixels
                val tmp = texRowUp!!
                System.arraycopy(texRowCur!!, 0, tmp, 0, w)
                System.arraycopy(texRowDown!!, 0, texRowCur, 0, w)
                val nextRowOff = (y + 1) * w
                for (x in 0 until w) {
                    texRowDown[x] = lumaOf(pixels[nextRowOff + x])
                }
            }
            val gy = (y.toFloat() / h) * (dh - 1)
            val y0 = gy.toInt().coerceIn(0, dh - 1)
            val y1 = min(y0 + 1, dh - 1)
            val fy = gy - y0
            val row = y * w

            for (x in 0 until w) {
                val idx = row + x
                val px = pixels[idx]
                var r = ((px ushr 16) and 0xFF) / 255f
                var g = ((px ushr 8) and 0xFF) / 255f
                var b = (px and 0xFF) / 255f

                val gx = (x.toFloat() / w) * (dw - 1)
                val x0 = gx.toInt().coerceIn(0, dw - 1)
                val x1 = min(x0 + 1, dw - 1)
                val fx = gx - x0

                if (blurLuma != null) {
                    val env = bilerpScalar(blurLuma, dw, x0, y0, x1, y1, fx, fy)
                    val curL = 0.2126f * r + 0.7152f * g + 0.0722f * b
                    val midMask = (1f - abs(curL - 0.5f) * 2f).coerceIn(0f, 1f)
                    val delta = (curL - env) * clarity * (0.45f + 0.55f * midMask) * 0.95f
                    r += delta
                    g += delta
                    b += delta
                }

                if (needTexture && x in 1 until w - 1 && y in 1 until h - 1) {
                    val cL = 0.2126f * r + 0.7152f * g + 0.0722f * b
                    val nL = (
                        texRowCur!![x - 1] + texRowCur[x + 1] +
                            texRowUp!![x] + texRowDown!![x]
                        ) * 0.25f
                    val tDelta = ((cL - nL) * texture * 0.75f).coerceIn(-0.14f, 0.14f)
                    r += tDelta
                    g += tDelta
                    b += tDelta
                }

                if (bloomRgb != null) {
                    val br = bilerpChannel(bloomRgb, dw, x0, y0, x1, y1, fx, fy, 0)
                    val bg = bilerpChannel(bloomRgb, dw, x0, y0, x1, y1, fx, fy, 1)
                    val bb = bilerpChannel(bloomRgb, dw, x0, y0, x1, y1, fx, fy, 2)
                    // Screen blend keeps highlights glowing naturally without harsh clipping
                    r = 1f - (1f - r.coerceIn(0f, 1f)) * (1f - br.coerceIn(0f, 1f))
                    g = 1f - (1f - g.coerceIn(0f, 1f)) * (1f - bg.coerceIn(0f, 1f))
                    b = 1f - (1f - b.coerceIn(0f, 1f)) * (1f - bb.coerceIn(0f, 1f))
                }

                val ri = (r.coerceIn(0f, 1f) * 255f).toInt()
                val gi = (g.coerceIn(0f, 1f) * 255f).toInt()
                val bi = (b.coerceIn(0f, 1f) * 255f).toInt()
                pixels[idx] = (0xFF shl 24) or (ri shl 16) or (gi shl 8) or bi
            }
        }
    }

    private fun buildBlurredLuma(pixels: IntArray, w: Int, h: Int, dw: Int, dh: Int): FloatArray {
        val map = FloatArray(dw * dh)
        for (cy in 0 until dh) {
            val sy = (cy * h / dh).coerceIn(0, h - 1) * w
            for (cx in 0 until dw) {
                val sx = (cx * w / dw).coerceIn(0, w - 1)
                map[cy * dw + cx] = lumaOf(pixels[sy + sx])
            }
        }
        return boxBlurScalar(boxBlurScalar(map, dw, dh, 2), dw, dh, 2)
    }

    private fun buildDiffusionMap(
        pixels: IntArray,
        w: Int,
        h: Int,
        dw: Int,
        dh: Int,
        bloom: Float,
        halation: Float,
        glow: Float
    ): FloatArray {
        val map = FloatArray(dw * dh * 3)
        for (cy in 0 until dh) {
            val yStart = (cy * h / dh).coerceIn(0, h - 1)
            val yEnd = (((cy + 1) * h / dh).coerceIn(yStart + 1, h))
            for (cx in 0 until dw) {
                val xStart = (cx * w / dw).coerceIn(0, w - 1)
                val xEnd = (((cx + 1) * w / dw).coerceIn(xStart + 1, w))
                var bestLum = 0f
                var br = 0f; var bg = 0f; var bb = 0f
                for (sy in yStart until yEnd) {
                    val row = sy * w
                    for (sx in xStart until xEnd) {
                        val px = pixels[row + sx]
                        val r = ((px ushr 16) and 0xFF) / 255f
                        val g = ((px ushr 8) and 0xFF) / 255f
                        val b = (px and 0xFF) / 255f
                        val lum = 0.2126f * r + 0.7152f * g + 0.0722f * b
                        if (lum >= bestLum) {
                            bestLum = lum; br = r; bg = g; bb = b
                        }
                    }
                }

                var ar = 0f; var ag = 0f; var ab = 0f
                if (bloom > 0.01f && bestLum > 0.62f) {
                    val m = ((bestLum - 0.62f) / 0.38f) * bloom * 0.55f
                    ar += br * m; ag += bg * m; ab += bb * m
                }
                if (halation > 0.01f && bestLum > 0.72f) {
                    val m = ((bestLum - 0.72f) / 0.28f) * halation * 0.85f
                    ar += m * 1.0f; ag += m * 0.26f; ab += m * 0.06f
                }
                if (glow > 0.01f && bestLum > 0.38f) {
                    val m = ((bestLum - 0.38f) / 0.62f) * glow * 0.36f
                    ar += br * m; ag += bg * m; ab += bb * m
                }
                val di = (cy * dw + cx) * 3
                map[di] = ar.coerceIn(0f, 1f)
                map[di + 1] = ag.coerceIn(0f, 1f)
                map[di + 2] = ab.coerceIn(0f, 1f)
            }
        }
        val blurRadius = min(3, max(1, min(dw, dh) / 8))
        return boxBlurRgb(boxBlurRgb(map, dw, dh, blurRadius), dw, dh, blurRadius)
    }

    private fun boxBlurScalar(src: FloatArray, w: Int, h: Int, radius: Int): FloatArray {
        val tmp = FloatArray(src.size)
        val dst = FloatArray(src.size)
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                var sum = 0f; var cnt = 0
                for (dx in -radius..radius) {
                    sum += src[row + (x + dx).coerceIn(0, w - 1)]; cnt++
                }
                tmp[row + x] = sum / cnt
            }
        }
        for (y in 0 until h) {
            for (x in 0 until w) {
                var sum = 0f; var cnt = 0
                for (dy in -radius..radius) {
                    sum += tmp[(y + dy).coerceIn(0, h - 1) * w + x]; cnt++
                }
                dst[y * w + x] = sum / cnt
            }
        }
        return dst
    }

    private fun boxBlurRgb(src: FloatArray, w: Int, h: Int, radius: Int): FloatArray {
        val tmp = FloatArray(src.size)
        val dst = FloatArray(src.size)
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                var sr = 0f; var sg = 0f; var sb = 0f; var cnt = 0
                for (dx in -radius..radius) {
                    val i = (row + (x + dx).coerceIn(0, w - 1)) * 3
                    sr += src[i]; sg += src[i + 1]; sb += src[i + 2]; cnt++
                }
                val di = (row + x) * 3
                val inv = 1f / cnt
                tmp[di] = sr * inv; tmp[di + 1] = sg * inv; tmp[di + 2] = sb * inv
            }
        }
        for (y in 0 until h) {
            for (x in 0 until w) {
                var sr = 0f; var sg = 0f; var sb = 0f; var cnt = 0
                for (dy in -radius..radius) {
                    val i = ((y + dy).coerceIn(0, h - 1) * w + x) * 3
                    sr += tmp[i]; sg += tmp[i + 1]; sb += tmp[i + 2]; cnt++
                }
                val di = (y * w + x) * 3
                val inv = 1f / cnt
                dst[di] = sr * inv; dst[di + 1] = sg * inv; dst[di + 2] = sb * inv
            }
        }
        return dst
    }

    private fun lumaOf(argb: Int): Float =
        (0.2126f * ((argb ushr 16) and 0xFF) +
            0.7152f * ((argb ushr 8) and 0xFF) +
            0.0722f * (argb and 0xFF)) / 255f

    private fun bilerpScalar(arr: FloatArray, w: Int, x0: Int, y0: Int, x1: Int, y1: Int, fx: Float, fy: Float): Float {
        val v00 = arr[y0 * w + x0]
        val v10 = arr[y0 * w + x1]
        val v01 = arr[y1 * w + x0]
        val v11 = arr[y1 * w + x1]
        return (v00 + (v10 - v00) * fx) * (1f - fy) + (v01 + (v11 - v01) * fx) * fy
    }

    private fun bilerpChannel(arr: FloatArray, w: Int, x0: Int, y0: Int, x1: Int, y1: Int, fx: Float, fy: Float, c: Int): Float {
        val v00 = arr[(y0 * w + x0) * 3 + c]
        val v10 = arr[(y0 * w + x1) * 3 + c]
        val v01 = arr[(y1 * w + x0) * 3 + c]
        val v11 = arr[(y1 * w + x1) * 3 + c]
        return (v00 + (v10 - v00) * fx) * (1f - fy) + (v01 + (v11 - v01) * fx) * fy
    }
}
