package com.example.processing

import com.example.camera.RawCapturedFrame
import com.example.model.CameraSettings
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Memory-safe, high-speed computational enhancement suite:
 * 1. Streaming multi-scale Laplacian-pyramid Mertens HDR exposure fusion
 * 2. 3x3 isolated hot-pixel outlier suppression (rolling row buffer)
 * 3. Precomputed-LUT 5x5 edge-preserving bilateral luma & deep-shadow chroma NR (rolling ring buffer)
 * 4. Adaptive large-radius local tone mapping & subject pop
 * 5. Variable-radius halo-clamped sharpening & grain recovery
 */
internal object ImageQualityEnhancer {

    /**
     * Fuses bracketed [frames] using a multi-scale Laplacian pyramid (Mertens et al.).
     * Computes weights first and converts one exposure's RGB float buffer at a time so
     * multi-frame HDR+ stays safe within mobile heap limits.
     */
    fun fuseHdrMertensPyramid(
        frames: List<RawCapturedFrame>,
        w: Int,
        h: Int,
        hdrFusionStrength: Float,
        highlightProtect: Float
    ): IntArray {
        val valid = frames.filter { it.width == w && it.height == h }
        if (valid.isEmpty()) return IntArray(w * h)
        if (valid.size == 1) return valid[0].argbPixels.copyOf()

        val n = valid.size
        val size = w * h
        val levels = computePyramidLevels(w, h)

        val weights = Array(n) { FloatArray(size) }
        val sigma = 0.22f
        val invTwoSigmaSq = 1f / (2f * sigma * sigma)
        val exposednessPower = 0.6f + hdrFusionStrength.coerceIn(0f, 1f) * 1.2f

        // Precompute well-exposedness 256-entry LUT to avoid 3x exp() per pixel per frame
        val expLut = FloatArray(256) { v ->
            val f = v / 255f
            exp(-((f - 0.5f) * (f - 0.5f)) * invTwoSigmaSq)
        }

        // Pass 1: compute raw Mertens weights directly from ARGB pixels without holding n float RGB arrays
        for (fi in 0 until n) {
            val pxArr = valid[fi].argbPixels
            val wt = weights[fi]
            for (i in 0 until size) {
                val px = pxArr[i]
                val ri = (px ushr 16) and 0xFF
                val gi = (px ushr 8) and 0xFF
                val bi = px and 0xFF
                val r = ri / 255f
                val g = gi / 255f
                val b = bi / 255f

                val mean = (r + g + b) / 3f
                val dr = r - mean
                val dg = g - mean
                val db = b - mean
                val sat = sqrt(((dr * dr + dg * dg + db * db) / 3f).coerceAtLeast(0f))

                var wExp = expLut[ri] * expLut[gi] * expLut[bi]
                if (highlightProtect > 0.01f && mean > 0.85f) {
                    val clipPenalty = ((mean - 0.85f) / 0.15f).coerceIn(0f, 1f)
                    wExp *= (1f - highlightProtect * 0.72f * clipPenalty)
                }
                wt[i] = max(0.0005f, (wExp * exposednessPower) * (0.35f + sat * 1.4f))
            }

            // Local Laplacian contrast weighting using direct ARGB luma
            for (y in 1 until h - 1) {
                val row = y * w
                for (x in 1 until w - 1) {
                    val idx = row + x
                    val c = lumaNorm(pxArr[idx])
                    val l = lumaNorm(pxArr[idx - 1])
                    val r = lumaNorm(pxArr[idx + 1])
                    val u = lumaNorm(pxArr[idx - w])
                    val d = lumaNorm(pxArr[idx + w])
                    val lap = abs(4f * c - l - r - u - d)
                    wt[idx] *= (0.2f + lap * 2.5f)
                }
            }
        }

        // Normalize weights at every pixel so they sum to 1.0
        for (i in 0 until size) {
            var s = 0f
            for (fi in 0 until n) s += weights[fi][i]
            val inv = 1f / max(s, 0.00001f)
            for (fi in 0 until n) weights[fi][i] *= inv
        }

        // Allocate blended Laplacian pyramid levels
        val dims = Array(levels) { lv ->
            val lw = max(1, w shr lv)
            val lh = max(1, h shr lv)
            lw to lh
        }
        val blendedLap = Array(levels) { lv ->
            val (lw, lh) = dims[lv]
            FloatArray(lw * lh * 3)
        }

        // Single reusable level-0 float RGB buffer across all n exposures
        val level0Rgb = FloatArray(size * 3)
        for (fi in 0 until n) {
            val pxArr = valid[fi].argbPixels
            for (i in 0 until size) {
                val px = pxArr[i]
                val o = i * 3
                level0Rgb[o] = ((px ushr 16) and 0xFF) / 255f
                level0Rgb[o + 1] = ((px ushr 8) and 0xFF) / 255f
                level0Rgb[o + 2] = (px and 0xFF) / 255f
            }

            var curRgb = level0Rgb
            var curW = weights[fi]
            for (lv in 0 until levels) {
                val (lw, lh) = dims[lv]
                val out = blendedLap[lv]
                if (lv == levels - 1) {
                    val len = lw * lh
                    for (i in 0 until len) {
                        val wf = curW[i]
                        val o = i * 3
                        out[o] += curRgb[o] * wf
                        out[o + 1] += curRgb[o + 1] * wf
                        out[o + 2] += curRgb[o + 2] * wf
                    }
                } else {
                    val (nw, nh) = dims[lv + 1]
                    val downRgb = downsampleRgb(curRgb, lw, lh, nw, nh)
                    val upRgb = upsampleRgb(downRgb, nw, nh, lw, lh)
                    val downW = downsampleScalar(curW, lw, lh, nw, nh)
                    val len = lw * lh
                    for (i in 0 until len) {
                        val wf = curW[i]
                        val o = i * 3
                        out[o] += (curRgb[o] - upRgb[o]) * wf
                        out[o + 1] += (curRgb[o + 1] - upRgb[o + 1]) * wf
                        out[o + 2] += (curRgb[o + 2] - upRgb[o + 2]) * wf
                    }
                    curRgb = downRgb
                    curW = downW
                }
            }
        }

        // Collapse pyramid from coarsest to finest
        var reconstructed = blendedLap[levels - 1]
        for (lv in levels - 2 downTo 0) {
            val (pw, ph) = dims[lv + 1]
            val (cw, ch) = dims[lv]
            val up = upsampleRgb(reconstructed, pw, ph, cw, ch)
            val lap = blendedLap[lv]
            for (i in lap.indices) {
                up[i] += lap[i]
            }
            reconstructed = up
        }

        val result = IntArray(size)
        for (i in 0 until size) {
            val o = i * 3
            val r = (reconstructed[o] * 255f).toInt().coerceIn(0, 255)
            val g = (reconstructed[o + 1] * 255f).toInt().coerceIn(0, 255)
            val b = (reconstructed[o + 2] * 255f).toInt().coerceIn(0, 255)
            result[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        return result
    }

    /**
     * In-place/low-heap computational enhancement pass:
     * hot-pixel removal -> LUT 5x5 bilateral NR (skipped automatically on clean HAL JPEG stills
     * unless user requests aggressive NR) -> adaptive local tone map -> halo-clamped sharpen.
     */
    fun enhanceImage(
        pixels: IntArray,
        w: Int,
        h: Int,
        settings: CameraSettings,
        isYuvSource: Boolean = true
    ): IntArray {
        if (w < 6 || h < 6 || pixels.size < w * h) return pixels

        val hotPixel = settings["noi_hot_pixel"].coerceIn(0f, 1f)
        val lumaNr = settings["noi_luma_nr"].coerceIn(0f, 1f)
        val chromaNr = settings["noi_chroma_nr"].coerceIn(0f, 1f)
        val shadowDenoise = settings["noi_shadow_denoise"].coerceIn(0f, 1f)
        val detailRecover = settings["noi_detail_recover"].coerceIn(0f, 1f)
        val grainPreserve = settings["noi_grain_preserve"].coerceIn(0f, 1f)
        val toneMap = settings["cmp_tone_map"].coerceIn(0f, 1f)
        val localContrast = settings["det_local_contrast"].coerceIn(0f, 1f)
        val subjectPop = settings["cmp_subject_pop"].coerceIn(0f, 1f)
        val sharpen = settings["det_sharpen"].coerceIn(0f, 1f)
        val sharpenRadius = settings["det_sharpen_radius"].coerceIn(0.5f, 3.0f)
        val microContrast = settings["det_micro_contrast"].coerceIn(0f, 1f)
        val haloClamp = settings["det_halo_clamp"].coerceIn(0f, 1f)

        val runHotPixel = if (isYuvSource) hotPixel >= 0.45f else hotPixel >= 0.85f
        val runBilateral = if (isYuvSource) {
            lumaNr > 0.03f || chromaNr > 0.03f || shadowDenoise > 0.05f
        } else {
            // HAL JPEG still already has ISP Bayer/MFNR NR; only run extra spatial NR if cranked high
            lumaNr > 0.40f || chromaNr > 0.55f || shadowDenoise > 0.55f
        }
        val runToneMap = toneMap > 0.03f || localContrast > 0.03f || subjectPop > 0.03f
        val runSharpen = sharpen > 0.03f || microContrast > 0.03f

        if (!runHotPixel && !runBilateral && !runToneMap && !runSharpen) return pixels

        if (runHotPixel) {
            suppressHotPixelsInPlace(pixels, w, h, hotPixel)
        }

        // Compact 1-byte/px original luma snapshot (~12MB max) only when NR ran and recovery is desired
        val recoverBlend = (detailRecover * 0.42f + grainPreserve * 0.25f).coerceIn(0f, 0.7f)
        val origLumaBytes: ByteArray? = if (runBilateral && recoverBlend > 0.01f) {
            ByteArray(w * h) { idx ->
                val p = pixels[idx]
                val lum = (0.299f * ((p ushr 16) and 0xFF) +
                    0.587f * ((p ushr 8) and 0xFF) +
                    0.114f * (p and 0xFF)).toInt().coerceIn(0, 255)
                lum.toByte()
            }
        } else null

        if (runBilateral) {
            applyBilateralDenoiseInPlace(pixels, w, h, lumaNr, chromaNr, shadowDenoise)
        }

        if (runToneMap) {
            applyLocalToneMapInPlace(pixels, w, h, toneMap, localContrast, subjectPop, gentleHighlights = !isYuvSource)
        }

        if (runSharpen || (origLumaBytes != null && recoverBlend > 0.01f)) {
            applySharpenAndDetailRecoveryInPlace(
                pixels = pixels,
                origLumaBytes = origLumaBytes,
                w = w,
                h = h,
                sharpen = if (isYuvSource) sharpen else sharpen * 0.65f,
                radiusPx = sharpenRadius,
                microContrast = if (isYuvSource) microContrast else microContrast * 0.65f,
                haloClamp = haloClamp,
                recoverBlend = recoverBlend
            )
        }

        return pixels
    }

    private fun suppressHotPixelsInPlace(pixels: IntArray, w: Int, h: Int, strength: Float) {
        val threshold = 68f - strength * 28f
        // Rolling 2-row snapshot so hot-pixel checks always inspect unmutated neighbors
        val rowAbove = IntArray(w)
        val rowCur = IntArray(w)
        System.arraycopy(pixels, 0, rowAbove, 0, w)
        System.arraycopy(pixels, w, rowCur, 0, w)
        val neighbors = IntArray(8)

        for (y in 1 until h - 1) {
            val rowOff = y * w
            val nextOff = rowOff + w
            for (x in 1 until w - 1) {
                val c = rowCur[x]
                val cr = (c ushr 16) and 0xFF
                val cg = (c ushr 8) and 0xFF
                val cb = c and 0xFF
                val cLum = 0.299f * cr + 0.587f * cg + 0.114f * cb
                if (cLum < 95f) continue

                neighbors[0] = rowAbove[x - 1]
                neighbors[1] = rowAbove[x]
                neighbors[2] = rowAbove[x + 1]
                neighbors[3] = rowCur[x - 1]
                neighbors[4] = rowCur[x + 1]
                neighbors[5] = pixels[nextOff + x - 1]
                neighbors[6] = pixels[nextOff + x]
                neighbors[7] = pixels[nextOff + x + 1]

                var maxNeighbor = 0f
                var sumL = 0f
                for (k in 0 until 8) {
                    val np = neighbors[k]
                    val nl = 0.299f * ((np ushr 16) and 0xFF) + 0.587f * ((np ushr 8) and 0xFF) + 0.114f * (np and 0xFF)
                    sumL += nl
                    if (nl > maxNeighbor) maxNeighbor = nl
                }
                val avgL = sumL / 8f
                if (cLum - avgL > threshold && cLum - maxNeighbor > threshold * 0.55f) {
                    val n1 = neighbors[1]; val n3 = neighbors[3]; val n4 = neighbors[4]; val n6 = neighbors[6]
                    val sr = (((n1 ushr 16) and 0xFF) + ((n3 ushr 16) and 0xFF) + ((n4 ushr 16) and 0xFF) + ((n6 ushr 16) and 0xFF)) shr 2
                    val sg = (((n1 ushr 8) and 0xFF) + ((n3 ushr 8) and 0xFF) + ((n4 ushr 8) and 0xFF) + ((n6 ushr 8) and 0xFF)) shr 2
                    val sb = ((n1 and 0xFF) + (n3 and 0xFF) + (n4 and 0xFF) + (n6 and 0xFF)) shr 2
                    pixels[rowOff + x] = (0xFF shl 24) or (sr shl 16) or (sg shl 8) or sb
                }
            }
            System.arraycopy(rowCur, 0, rowAbove, 0, w)
            System.arraycopy(pixels, nextOff, rowCur, 0, w)
        }
    }

    /**
     * Fast LUT-accelerated 5x5 edge-preserving bilateral filter using rolling 5-row Y/U/V
     * strips (~240 KB overhead) instead of 3 full-frame float arrays (~150 MB) and 600M exp() calls.
     */
    private fun applyBilateralDenoiseInPlace(
        pixels: IntArray,
        w: Int,
        h: Int,
        lumaNr: Float,
        chromaNr: Float,
        shadowDenoise: Float
    ) {
        // Precompute 5x5 spatial Gaussian weights
        val spatialW = FloatArray(25)
        for (dy in -2..2) {
            for (dx in -2..2) {
                spatialW[(dy + 2) * 5 + (dx + 2)] = exp(-(dx * dx + dy * dy) / 4.5f)
            }
        }

        // 4 quantized shadow buckets for zero-exp inner loop
        val yLuts = Array(4) { bucket ->
            val darkBoost = (bucket / 3f) * shadowDenoise
            val sigmaY = 10f + lumaNr * 22f + darkBoost * 18f
            val invTwoSigYSq = 1f / (2f * sigmaY * sigmaY)
            FloatArray(256) { d -> exp(-(d * d) * invTwoSigYSq) }
        }
        val cLuts = Array(4) { bucket ->
            val darkBoost = (bucket / 3f) * shadowDenoise
            val sigmaC = 14f + chromaNr * 34f + darkBoost * 24f
            val invTwoSigCSq = 1f / (2f * sigmaC * sigmaC)
            FloatArray(512) { d -> exp(-(d * d * 0.45f) * invTwoSigCSq) }
        }

        // Rolling 5-row circular ring buffer of source Y/U/V (never contaminated by written outputs)
        val yRing = Array(5) { FloatArray(w) }
        val uRing = Array(5) { FloatArray(w) }
        val vRing = Array(5) { FloatArray(w) }

        fun fillRow(srcRow: Int, ringIdx: Int) {
            val rowOff = srcRow * w
            val yr = yRing[ringIdx]
            val ur = uRing[ringIdx]
            val vr = vRing[ringIdx]
            for (x in 0 until w) {
                val px = pixels[rowOff + x]
                val r = (px ushr 16) and 0xFF
                val g = (px ushr 8) and 0xFF
                val b = px and 0xFF
                yr[x] = 0.299f * r + 0.587f * g + 0.114f * b
                ur[x] = -0.168736f * r - 0.331264f * g + 0.5f * b
                vr[x] = 0.5f * r - 0.418688f * g - 0.081312f * b
            }
        }

        for (r in 0 until 5) {
            fillRow(r.coerceAtMost(h - 1), r)
        }

        val lumaBlendBase = lumaNr * 0.72f
        val chromaBlendBase = chromaNr * 0.88f

        for (y in 2 until h - 2) {
            if (y > 2) {
                // Shift ring pointers cleanly by loading row y+2 into slot (y+2)%5
                fillRow(y + 2, (y + 2) % 5)
            }
            val r0 = (y - 2) % 5
            val r1 = (y - 1) % 5
            val r2 = y % 5
            val r3 = (y + 1) % 5
            val r4 = (y + 2) % 5
            val rowSlots = intArrayOf(r0, r1, r2, r3, r4)

            val cyArr = yRing[r2]
            val cuArr = uRing[r2]
            val cvArr = vRing[r2]
            val dstRow = y * w

            for (x in 2 until w - 2) {
                val cY = cyArr[x]
                val cU = cuArr[x]
                val cV = cvArr[x]

                val darkBoost = ((56f - cY) / 56f).coerceIn(0f, 1f) * shadowDenoise
                val bucket = if (cY >= 56f) 0 else (((56f - cY) / 56f) * 3f).toInt().coerceIn(0, 3)
                val yLut = yLuts[bucket]
                val cLut = cLuts[bucket]

                var sumY = 0f; var wtY = 0f
                var sumU = 0f; var sumV = 0f; var wtC = 0f

                for (dyIdx in 0..4) {
                    val slot = rowSlots[dyIdx]
                    val nyRow = yRing[slot]
                    val nuRow = uRing[slot]
                    val nvRow = vRing[slot]
                    val sBase = dyIdx * 5
                    for (dx in -2..2) {
                        val xx = x + dx
                        val sw = spatialW[sBase + dx + 2]
                        val nY = nyRow[xx]
                        val nU = nuRow[xx]
                        val nV = nvRow[xx]

                        val dY = abs(nY - cY).toInt().coerceIn(0, 255)
                        val wY = sw * yLut[dY]
                        sumY += nY * wY
                        wtY += wY

                        val dC = (dY shr 1) + abs(nU - cU).toInt() + abs(nV - cV).toInt()
                        val wC = sw * cLut[dC.coerceIn(0, 511)]
                        sumU += nU * wC
                        sumV += nV * wC
                        wtC += wC
                    }
                }

                val bY = (lumaBlendBase + darkBoost * 0.25f).coerceIn(0f, 0.92f)
                val bC = (chromaBlendBase + darkBoost * 0.22f).coerceIn(0f, 0.96f)
                val outY = cY + ((sumY / max(wtY, 0.0001f)) - cY) * bY
                val outU = cU + ((sumU / max(wtC, 0.0001f)) - cU) * bC
                val outV = cV + ((sumV / max(wtC, 0.0001f)) - cV) * bC

                val rr = (outY + 1.402f * outV).toInt().coerceIn(0, 255)
                val gg = (outY - 0.344136f * outU - 0.714136f * outV).toInt().coerceIn(0, 255)
                val bb = (outY + 1.772f * outU).toInt().coerceIn(0, 255)
                pixels[dstRow + x] = (0xFF shl 24) or (rr shl 16) or (gg shl 8) or bb
            }
        }
    }

    /**
     * In-place illumination-based local tone mapping & subject pop using a compact 1/8 coarse map.
     */
    private fun applyLocalToneMapInPlace(
        pixels: IntArray,
        w: Int,
        h: Int,
        toneMap: Float,
        localContrast: Float,
        subjectPop: Float,
        gentleHighlights: Boolean
    ) {
        val cw = max(8, w / 8)
        val ch = max(8, h / 8)
        val coarse = FloatArray(cw * ch)
        for (cy in 0 until ch) {
            val sy = (cy * h / ch).coerceIn(0, h - 1) * w
            for (cx in 0 until cw) {
                val sx = (cx * w / cw).coerceIn(0, w - 1)
                val px = pixels[sy + sx]
                coarse[cy * cw + cx] = (0.299f * ((px ushr 16) and 0xFF) +
                    0.587f * ((px ushr 8) and 0xFF) +
                    0.114f * (px and 0xFF)) / 255f
            }
        }
        val blurred = boxBlurScalar(boxBlurScalar(coarse, cw, ch, 2), cw, ch, 2)

        val halfW = w * 0.5f
        val halfH = h * 0.5f
        val invHalfW = 1f / max(1f, halfW)
        val invHalfH = 1f / max(1f, halfH)
        val hiPullFactor = if (gentleHighlights) 0.08f else 0.18f

        for (y in 0 until h) {
            val gy = (y.toFloat() / h) * (ch - 1)
            val y0 = gy.toInt().coerceIn(0, ch - 1)
            val y1 = min(y0 + 1, ch - 1)
            val fy = gy - y0
            val dy = (y - halfH) * invHalfH
            val row = y * w
            for (x in 0 until w) {
                val gx = (x.toFloat() / w) * (cw - 1)
                val x0 = gx.toInt().coerceIn(0, cw - 1)
                val x1 = min(x0 + 1, cw - 1)
                val fx = gx - x0

                val l00 = blurred[y0 * cw + x0]
                val l10 = blurred[y0 * cw + x1]
                val l01 = blurred[y1 * cw + x0]
                val l11 = blurred[y1 * cw + x1]
                val envLum = ((l00 + (l10 - l00) * fx) * (1f - fy) + (l01 + (l11 - l01) * fx) * fy).coerceIn(0.01f, 0.99f)

                val px = pixels[row + x]
                val r = ((px ushr 16) and 0xFF) / 255f
                val g = ((px ushr 8) and 0xFF) / 255f
                val b = (px and 0xFF) / 255f
                val curLum = (0.299f * r + 0.587f * g + 0.114f * b).coerceIn(0.001f, 1f)

                var scale = 1f
                if (toneMap > 0.03f) {
                    val shadowLift = ((0.42f - envLum) / 0.42f).coerceIn(0f, 1f)
                    val highlightPull = ((envLum - 0.68f) / 0.32f).coerceIn(0f, 1f)
                    scale *= 1f + toneMap * (shadowLift * shadowLift * 0.45f - highlightPull * hiPullFactor)
                }

                val detailRatio = (curLum - envLum)
                if (localContrast > 0.03f) {
                    scale *= (1f + detailRatio * localContrast * 0.65f).coerceIn(0.75f, 1.32f)
                }

                if (subjectPop > 0.03f) {
                    val dx = (x - halfW) * invHalfW
                    val centerW = (1f - sqrt(dx * dx + dy * dy) * 0.85f).coerceIn(0f, 1f)
                    scale *= (1f + detailRatio * centerW * subjectPop * 0.55f).coerceIn(0.8f, 1.28f)
                }

                val nr = (r * scale * 255f).toInt().coerceIn(0, 255)
                val ng = (g * scale * 255f).toInt().coerceIn(0, 255)
                val nb = (b * scale * 255f).toInt().coerceIn(0, 255)
                pixels[row + x] = (0xFF shl 24) or (nr shl 16) or (ng shl 8) or nb
            }
        }
    }

    /**
     * In-place halo-clamped sharpening & detail recovery using a small (2*rInt+1)-row rolling luma ring.
     */
    private fun applySharpenAndDetailRecoveryInPlace(
        pixels: IntArray,
        origLumaBytes: ByteArray?,
        w: Int,
        h: Int,
        sharpen: Float,
        radiusPx: Float,
        microContrast: Float,
        haloClamp: Float,
        recoverBlend: Float
    ) {
        val rInt = radiusPx.toInt().coerceIn(1, 3)
        val ringCount = rInt * 2 + 1
        val ring = Array(ringCount) { FloatArray(w) }

        fun fillLumaRow(srcY: Int, slot: Int) {
            val rowOff = srcY * w
            val dst = ring[slot]
            for (x in 0 until w) {
                val p = pixels[rowOff + x]
                dst[x] = 0.299f * ((p ushr 16) and 0xFF) + 0.587f * ((p ushr 8) and 0xFF) + 0.114f * (p and 0xFF)
            }
        }

        for (y in 0 until min(ringCount, h)) {
            fillLumaRow(y, y)
        }

        val maxOvershoot = (54f * (1f - haloClamp * 0.70f)).toInt().coerceAtLeast(8)
        val sharpGain = sharpen * 0.78f + microContrast * 0.48f

        for (y in rInt until h - rInt) {
            if (y > rInt) {
                fillLumaRow(y + rInt, (y + rInt) % ringCount)
            }
            val cRow = ring[y % ringCount]
            val uRow = ring[(y - rInt) % ringCount]
            val dRow = ring[(y + rInt) % ringCount]
            val rowOff = y * w

            for (x in rInt until w - rInt) {
                val idx = rowOff + x
                val c = pixels[idx]
                val cr = (c ushr 16) and 0xFF
                val cg = (c ushr 8) and 0xFF
                val cb = c and 0xFF
                val cLum = cRow[x]

                val aLum = (
                    cRow[x - rInt] * 2f + cRow[x + rInt] * 2f +
                        uRow[x] * 2f + dRow[x] * 2f +
                        uRow[x - rInt] + uRow[x + rInt] +
                        dRow[x - rInt] + dRow[x + rInt]
                    ) / 12f

                val diff = cLum - aLum
                val hp = if (abs(diff) < 1.8f) 0f else (diff * sharpGain).coerceIn(-maxOvershoot.toFloat(), maxOvershoot.toFloat())

                var recovery = 0f
                if (origLumaBytes != null && recoverBlend > 0.01f) {
                    val oLum = (origLumaBytes[idx].toInt() and 0xFF).toFloat()
                    val fineDelta = (oLum - cLum).coerceIn(-14f, 14f)
                    recovery = fineDelta * recoverBlend
                }

                val total = (hp + recovery).toInt()
                if (total != 0) {
                    val fr = (cr + total).coerceIn(0, 255)
                    val fg = (cg + total).coerceIn(0, 255)
                    val fb = (cb + total).coerceIn(0, 255)
                    pixels[idx] = (0xFF shl 24) or (fr shl 16) or (fg shl 8) or fb
                }
            }
        }
    }

    private fun computePyramidLevels(w: Int, h: Int): Int {
        var minDim = min(w, h)
        var lv = 1
        while (lv < 4 && minDim >= 24) {
            minDim /= 2
            lv++
        }
        return lv
    }

    private fun lumaNorm(px: Int): Float =
        (0.299f * ((px ushr 16) and 0xFF) + 0.587f * ((px ushr 8) and 0xFF) + 0.114f * (px and 0xFF)) / 255f

    private fun downsampleRgb(src: FloatArray, sw: Int, sh: Int, dw: Int, dh: Int): FloatArray {
        val dst = FloatArray(dw * dh * 3)
        for (y in 0 until dh) {
            val sy0 = min(y * 2, sh - 1)
            val sy1 = min(sy0 + 1, sh - 1)
            for (x in 0 until dw) {
                val sx0 = min(x * 2, sw - 1)
                val sx1 = min(sx0 + 1, sw - 1)
                val i00 = (sy0 * sw + sx0) * 3
                val i10 = (sy0 * sw + sx1) * 3
                val i01 = (sy1 * sw + sx0) * 3
                val i11 = (sy1 * sw + sx1) * 3
                val di = (y * dw + x) * 3
                dst[di] = (src[i00] + src[i10] + src[i01] + src[i11]) * 0.25f
                dst[di + 1] = (src[i00 + 1] + src[i10 + 1] + src[i01 + 1] + src[i11 + 1]) * 0.25f
                dst[di + 2] = (src[i00 + 2] + src[i10 + 2] + src[i01 + 2] + src[i11 + 2]) * 0.25f
            }
        }
        return dst
    }

    private fun upsampleRgb(src: FloatArray, sw: Int, sh: Int, dw: Int, dh: Int): FloatArray {
        val dst = FloatArray(dw * dh * 3)
        val scaleX = if (dw > 1) (sw - 1).toFloat() / (dw - 1).toFloat() else 0f
        val scaleY = if (dh > 1) (sh - 1).toFloat() / (dh - 1).toFloat() else 0f
        for (y in 0 until dh) {
            val gy = y * scaleY
            val y0 = gy.toInt().coerceIn(0, sh - 1)
            val y1 = min(y0 + 1, sh - 1)
            val fy = gy - y0
            for (x in 0 until dw) {
                val gx = x * scaleX
                val x0 = gx.toInt().coerceIn(0, sw - 1)
                val x1 = min(x0 + 1, sw - 1)
                val fx = gx - x0
                val i00 = (y0 * sw + x0) * 3
                val i10 = (y0 * sw + x1) * 3
                val i01 = (y1 * sw + x0) * 3
                val i11 = (y1 * sw + x1) * 3
                val di = (y * dw + x) * 3
                for (c in 0..2) {
                    val top = src[i00 + c] + (src[i10 + c] - src[i00 + c]) * fx
                    val bot = src[i01 + c] + (src[i11 + c] - src[i01 + c]) * fx
                    dst[di + c] = top + (bot - top) * fy
                }
            }
        }
        return dst
    }

    private fun downsampleScalar(src: FloatArray, sw: Int, sh: Int, dw: Int, dh: Int): FloatArray {
        val dst = FloatArray(dw * dh)
        for (y in 0 until dh) {
            val sy0 = min(y * 2, sh - 1)
            val sy1 = min(sy0 + 1, sh - 1)
            for (x in 0 until dw) {
                val sx0 = min(x * 2, sw - 1)
                val sx1 = min(sx0 + 1, sw - 1)
                dst[y * dw + x] = (src[sy0 * sw + sx0] + src[sy0 * sw + sx1] +
                    src[sy1 * sw + sx0] + src[sy1 * sw + sx1]) * 0.25f
            }
        }
        return dst
    }

    private fun boxBlurScalar(src: FloatArray, w: Int, h: Int, radius: Int): FloatArray {
        val tmp = FloatArray(src.size)
        val dst = FloatArray(src.size)
        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                var sum = 0f; var cnt = 0
                for (dx in -radius..radius) {
                    val xx = (x + dx).coerceIn(0, w - 1)
                    sum += src[row + xx]; cnt++
                }
                tmp[row + x] = sum / cnt
            }
        }
        for (y in 0 until h) {
            for (x in 0 until w) {
                var sum = 0f; var cnt = 0
                for (dy in -radius..radius) {
                    val yy = (y + dy).coerceIn(0, h - 1)
                    sum += tmp[yy * w + x]; cnt++
                }
                dst[y * w + x] = sum / cnt
            }
        }
        return dst
    }
}
