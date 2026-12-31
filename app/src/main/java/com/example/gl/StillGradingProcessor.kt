package com.example.gl

import android.graphics.Bitmap
import com.example.model.CameraSettings
import com.example.model.LutProfile
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Applies the exact same color grading parameters (curves, 3-way color wheels, split toning,
 * warmth/tint, skin protection, contrast, highlights/shadows, HSL saturation/vibrance,
 * optional 3D .cube LUT, film stock, matte fade, vignette, and grain) to captured stills
 * so saved JPEG output stays visually consistent with the live OpenGL ES preview.
 */
object StillGradingProcessor {

    fun sampleCurveLut(controlPoints: List<Float>): FloatArray {
        val pts = if (controlPoints.size >= 5) controlPoints else listOf(0f, 0.25f, 0.5f, 0.75f, 1f)
        val lut = FloatArray(256)
        val n = pts.size - 1
        for (i in 0 until 256) {
            val t = i / 255f
            val scaled = t * n
            val idx = scaled.toInt().coerceIn(0, n - 1)
            val localT = scaled - idx
            // Catmull-Rom smooth spline interpolation clamped to [0,1]
            val p0 = pts[(idx - 1).coerceAtLeast(0)]
            val p1 = pts[idx]
            val p2 = pts[(idx + 1).coerceAtMost(n)]
            val p3 = pts[(idx + 2).coerceAtMost(n)]
            val tt = localT * localT
            val ttt = tt * localT
            val value = 0.5f * (
                (2f * p1) +
                    (-p0 + p2) * localT +
                    (2f * p0 - 5f * p1 + 4f * p2 - p3) * tt +
                    (-p0 + 3f * p1 - 3f * p2 + p3) * ttt
                )
            lut[i] = value.coerceIn(0f, 1f)
        }
        return lut
    }

    fun applyGrading(
        source: Bitmap,
        settings: CameraSettings,
        lut: LutProfile? = null
    ): Bitmap {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        val expMult = 2.0.pow(settings["exp_brightness"].toDouble()).toFloat()
        val shadowBoost = settings["exp_shadow_boost"]
        val warmth = settings["wb_warmth_preview"]
        val tint = settings["wb_tint"]
        val skinProtect = settings["wb_skin_protect"]
        val contrast = settings["tone_contrast"]
        val highlights = settings["tone_highlights"]
        val shadows = settings["tone_shadows"]
        val whites = settings["tone_whites"]
        val blacks = settings["tone_blacks"]
        val gamma = settings["tone_gamma"].coerceAtLeast(0.25f)
        val invGamma = 1f / gamma
        val midtones = settings["tone_midtones"]
        val fade = settings["tone_fade"]
        val rolloff = settings["tone_rolloff"]
        val curveStrength = settings["tone_curve_strength"]
        val logProfile = settings["tone_log_profile"]
        val dehaze = settings["det_dehaze"]
        val saturation = settings["col_saturation"]
        val vibrance = settings["col_vibrance"]
        val hueShiftDeg = settings["col_hue_shift"]
        val hasHueShift = abs(hueShiftDeg) > 0.5f
        val hueRad = Math.toRadians(hueShiftDeg.toDouble())
        val cosH = cos(hueRad).toFloat()
        val sinH = kotlin.math.sin(hueRad).toFloat()
        val monoMix = settings["col_mono_mix"]
        val bwFilter = settings["col_bw_filter"].toInt()
        val colorDensity = settings["col_density"]
        val skyBoost = settings["col_sky_boost"]
        val foliageBoost = settings["col_foliage_boost"]
        val lutIntensity = settings["col_lut_intensity"]
        val vignette = settings["fx_vignette"]
        val vigFeather = settings["fx_vignette_feather"]
        val vigRound = settings["fx_vignette_round"].coerceIn(0f, 1f)
        val grainAmt = settings["fx_grain_amount"]
        val filmStock = (settings["fx_film_stock"] + 0.5f).toInt()
        val duotone = settings["fx_duotone"]
        val posterize = settings["fx_posterize"]
        val solarize = settings["fx_solarize"]
        val thermal = settings["fx_thermal"]
        val nightVision = settings["fx_night_vision"]
        val tritone = settings["fx_tritone"]
        val halftone = settings["fx_halftone"]
        val crosshatch = settings["fx_crosshatch"]
        val rBal = settings["col_red_bal"] + settings["col_red_cyan"] * 0.5f
        val gBal = settings["col_green_bal"] + settings["col_green_magenta"] * 0.5f
        val bBal = settings["col_blue_bal"] + settings["col_blue_yellow"] * 0.5f
        val mixRG = settings["col_mix_rg"] * 0.5f
        val mixRB = settings["col_mix_rb"] * 0.5f
        val mixGR = settings["col_mix_gr"] * 0.5f
        val mixGB = settings["col_mix_gb"] * 0.5f
        val mixBR = settings["col_mix_br"] * 0.5f
        val mixBG = settings["col_mix_bg"] * 0.5f
        val hasChannelMix = mixRG != 0f || mixRB != 0f || mixGR != 0f || mixGB != 0f || mixBR != 0f || mixBG != 0f

        val mCurve = sampleCurveLut(settings.curves.master)
        val rCurve = sampleCurveLut(settings.curves.red)
        val gCurve = sampleCurveLut(settings.curves.green)
        val bCurve = sampleCurveLut(settings.curves.blue)

        val (sr, sg, sb) = hueSatToRgb(settings["col_split_shadow_hue"], settings["col_split_shadow_sat"])
        val (hr, hg, hb) = hueSatToRgb(settings["col_split_highlight_hue"], settings["col_split_highlight_sat"])
        val splitBalance = settings["col_split_balance"]

        val sw = settings.shadowWheel
        val mw = settings.midtoneWheel
        val hw = settings.highlightWheel
        val ln13 = ln(13f)
        val hasHsl = settings.hslChannels.any { it.hue != 0f || it.saturation != 0f || it.luminance != 0f }
        val hasSkyFoliage = abs(skyBoost) > 0.005f || abs(foliageBoost) > 0.005f
        val hslHue = FloatArray(8) { settings.hslChannels.getOrNull(it)?.hue ?: 0f }
        val hslSat = FloatArray(8) { settings.hslChannels.getOrNull(it)?.saturation ?: 0f }
        val hslLum = FloatArray(8) { settings.hslChannels.getOrNull(it)?.luminance ?: 0f }
        val hslCenters = floatArrayOf(0f, 0.0833f, 0.1528f, 0.3472f, 0.5139f, 0.6250f, 0.7500f, 0.8889f)

        val hasExp = abs(expMult - 1f) > 0.002f
        val hasWarmTint = abs(warmth) > 0.002f || abs(tint) > 0.002f || abs(rBal) > 0.002f || abs(gBal) > 0.002f || abs(bBal) > 0.002f
        val hasTonalShift = abs(shadows + shadowBoost) > 0.002f || abs(highlights) > 0.002f ||
            abs(midtones) > 0.002f || abs(whites) > 0.002f || abs(blacks) > 0.002f
        val hasGamma = abs(invGamma - 1f) > 0.005f
        val hasContrastRolloff = abs(contrast) > 0.002f || rolloff > 0.01f
        val hasWheels = (abs(sw.x) + abs(sw.y) + abs(sw.luminance) +
            abs(mw.x) + abs(mw.y) + abs(mw.luminance) +
            abs(hw.x) + abs(hw.y) + abs(hw.luminance)) > 0.002f
        val hasSplitTone = settings["col_split_shadow_sat"] > 0.002f || settings["col_split_highlight_sat"] > 0.002f
        val hasCurves = curveStrength > 0.001f && !settings.curves.isNeutral()
        val hasLut = lut != null && lutIntensity > 0.001f
        val hasSatVib = abs(saturation - 1f) > 0.002f || abs(vibrance) > 0.002f

        val needAnyPerPixel = hasExp || logProfile > 0.001f || abs(dehaze) > 0.001f || hasWarmTint || hasChannelMix ||
            hasTonalShift || hasGamma || hasContrastRolloff || hasWheels || hasSplitTone || hasCurves || hasLut ||
            hasSatVib || hasHueShift || hasHsl || hasSkyFoliage || abs(colorDensity) > 0.005f || filmStock != 0 ||
            monoMix > 0.001f || fade > 0.001f || duotone > 0.005f || posterize > 0.005f || solarize > 0.005f ||
            thermal > 0.005f || nightVision > 0.005f || tritone > 0.005f || halftone > 0.005f || crosshatch > 0.005f ||
            abs(vignette) > 0.001f || grainAmt > 0.001f

        val invW = 1f / w.coerceAtLeast(1)
        val invH = 1f / h.coerceAtLeast(1)

        var idx = 0
        if (needAnyPerPixel) for (y in 0 until h) {
            val ny = y * invH
            for (x in 0 until w) {
                val nx = x * invW
                val argb = pixels[idx]
                var r = ((argb ushr 16) and 0xFF) / 255f
                var g = ((argb ushr 8) and 0xFF) / 255f
                var b = (argb and 0xFF) / 255f

                if (hasExp) {
                    r *= expMult; g *= expMult; b *= expMult
                }

                // Log flatness
                if (logProfile > 0.001f) {
                    val lr = ln(maxOf(r, 0.0001f) * 12f + 1f) / ln13
                    val lg = ln(maxOf(g, 0.0001f) * 12f + 1f) / ln13
                    val lb = ln(maxOf(b, 0.0001f) * 12f + 1f) / ln13
                    r += (lr - r) * logProfile
                    g += (lg - g) * logProfile
                    b += (lb - b) * logProfile
                }

                // Dehaze
                if (abs(dehaze) > 0.001f) {
                    val k = 1f + dehaze * 0.35f
                    val off = 0.5f - dehaze * 0.04f
                    r = (r - 0.5f) * k + off
                    g = (g - 0.5f) * k + off
                    b = (b - 0.5f) * k + off
                }

                // Warmth & Tint with skin guard
                if (hasWarmTint) {
                    val skinFactor = if (skinProtect > 0.01f && r > g && g > b) {
                        ((r - b).coerceIn(0f, 0.5f) * 1.4f * skinProtect).coerceIn(0f, 0.65f)
                    } else 0f
                    val wEff = warmth * (1f - skinFactor)
                    val tEff = tint * (1f - skinFactor * 0.7f)
                    r = (r + wEff * 0.14f + tEff * 0.04f) * (1f + rBal * 0.25f)
                    g = (g - tEff * 0.10f) * (1f + gBal * 0.25f)
                    b = (b - wEff * 0.16f + tEff * 0.04f) * (1f + bBal * 0.25f)
                }
                if (hasChannelMix) {
                    val srC = r; val sgC = g; val sbC = b
                    r = srC + mixRG * sgC + mixRB * sbC
                    g = sgC + mixGR * srC + mixGB * sbC
                    b = sbC + mixBR * srC + mixBG * sgC
                }

                // Tonal regions
                val needLum = hasTonalShift || hasContrastRolloff || hasWheels || hasSplitTone
                val lum0 = if (needLum) (0.2126f * r + 0.7152f * g + 0.0722f * b).coerceIn(0f, 1f) else 0f
                val shMask = if (hasTonalShift || hasWheels) (1f - lum0) * (1f - lum0) else 0f
                val hiMask = if (hasTonalShift || hasWheels) lum0 * lum0 else 0f
                val midMask = if (hasTonalShift || hasWheels) (1f - abs(lum0 - 0.5f) * 2f).coerceIn(0f, 1f) else 0f

                if (hasTonalShift) {
                    val tShift = (shadows + shadowBoost) * 0.26f * shMask + highlights * 0.26f * hiMask + midtones * 0.18f * midMask
                    val blackLift = blacks * 0.14f * (1f - lum0)
                    r = r * (1f + whites * 0.22f) + tShift + blackLift
                    g = g * (1f + whites * 0.22f) + tShift + blackLift
                    b = b * (1f + whites * 0.22f) + tShift + blackLift
                }

                // Gamma
                if (hasGamma) {
                    r = maxOf(r, 0.0001f).pow(invGamma)
                    g = maxOf(g, 0.0001f).pow(invGamma)
                    b = maxOf(b, 0.0001f).pow(invGamma)
                }

                // Contrast & Rolloff
                if (hasContrastRolloff) {
                    val ck = 1f + contrast * 0.65f
                    r = (r - 0.5f) * ck + 0.5f
                    g = (g - 0.5f) * ck + 0.5f
                    b = (b - 0.5f) * ck + 0.5f
                    if (rolloff > 0.01f && lum0 > 0.55f) {
                        val rm = ((lum0 - 0.55f) / 0.45f).coerceIn(0f, 1f) * rolloff
                        r += ((r / (1f + r * 0.35f) * 1.35f) - r) * rm
                        g += ((g / (1f + g * 0.35f) * 1.35f) - g) * rm
                        b += ((b / (1f + b * 0.35f) * 1.35f) - b) * rm
                    }
                    r = r.coerceIn(0f, 1f); g = g.coerceIn(0f, 1f); b = b.coerceIn(0f, 1f)
                }

                // 3-Way Color Wheels
                if (hasWheels) {
                    val swW = shMask * (0.4f + 0.6f * (1f - abs(lum0 - 0.5f)))
                    val mwW = midMask * (0.4f + 0.6f * (1f - abs(lum0 - 0.5f)))
                    val hwW = hiMask * (0.4f + 0.6f * (1f - abs(lum0 - 0.5f)))
                    r += (sw.x * 0.18f + sw.y * 0.04f + sw.luminance * 0.18f) * swW +
                        (mw.x * 0.18f + mw.y * 0.04f + mw.luminance * 0.18f) * mwW +
                        (hw.x * 0.18f + hw.y * 0.04f + hw.luminance * 0.18f) * hwW
                    g += (-sw.y * 0.14f + sw.luminance * 0.18f) * swW +
                        (-mw.y * 0.14f + mw.luminance * 0.18f) * mwW +
                        (-hw.y * 0.14f + hw.luminance * 0.18f) * hwW
                    b += (-sw.x * 0.18f + sw.y * 0.04f + sw.luminance * 0.18f) * swW +
                        (-mw.x * 0.18f + mw.y * 0.04f + mw.luminance * 0.18f) * mwW +
                        (-hw.x * 0.18f + hw.y * 0.04f + hw.luminance * 0.18f) * hwW
                }

                // Split Toning
                if (hasSplitTone) {
                    val piv = (lum0 + splitBalance * 0.25f).coerceIn(0f, 1f)
                    val swMix = (1f - piv) * (1f - piv)
                    val hiMix = piv * piv
                    r += (sr * 0.22f) * swMix + (hr * 0.22f) * hiMix
                    g += (sg * 0.22f) * swMix + (hg * 0.22f) * hiMix
                    b += (sb * 0.22f) * swMix + (hb * 0.22f) * hiMix
                }

                // Curve LUT
                if (hasCurves) {
                    val ri = (r.coerceIn(0f, 1f) * 255f).toInt()
                    val gi = (g.coerceIn(0f, 1f) * 255f).toInt()
                    val bi = (b.coerceIn(0f, 1f) * 255f).toInt()
                    val cr = mCurve[(rCurve[ri] * 255f).toInt()]
                    val cg = mCurve[(gCurve[gi] * 255f).toInt()]
                    val cb = mCurve[(bCurve[bi] * 255f).toInt()]
                    r += (cr - r) * curveStrength
                    g += (cg - g) * curveStrength
                    b += (cb - b) * curveStrength
                }

                // 3D LUT trilinear sample
                if (hasLut) {
                    val (lr, lg, lb) = sampleLut3D(lut!!, r.coerceIn(0f, 1f), g.coerceIn(0f, 1f), b.coerceIn(0f, 1f))
                    r += (lr - r) * lutIntensity
                    g += (lg - g) * lutIntensity
                    b += (lb - b) * lutIntensity
                }

                // Saturation & Vibrance
                if (hasSatVib) {
                    val maxC = maxOf(r, g, b)
                    val minC = minOf(r, g, b)
                    val estSat = if (maxC > 0.001f) (maxC - minC) / maxC else 0f
                    val effSat = (saturation + vibrance * (1f - estSat) * 0.55f).coerceIn(0f, 2.5f)
                    val luma1 = 0.2126f * r + 0.7152f * g + 0.0722f * b
                    r = luma1 + (r - luma1) * effSat
                    g = luma1 + (g - luma1) * effSat
                    b = luma1 + (b - luma1) * effSat
                }

                // Global hue rotation around neutral (1,1,1) axis matching live GLSL shader
                if (hasHueShift) {
                    val k = (1f - cosH) / 3f
                    val s = sinH / sqrt(3f)
                    val rr = r; val gg = g; val bb = b
                    r = (cosH + k) * rr + (k - s) * gg + (k + s) * bb
                    g = (k + s) * rr + (cosH + k) * gg + (k - s) * bb
                    b = (k - s) * rr + (k + s) * gg + (cosH + k) * bb
                }

                // 8-band HSL Mix + Sky/Foliage boost (matches live GLSL shader)
                if (hasHsl || hasSkyFoliage) {
                    val cr = r.coerceIn(0f, 1f)
                    val cg = g.coerceIn(0f, 1f)
                    val cb = b.coerceIn(0f, 1f)
                    val cMax = maxOf(cr, cg, cb)
                    val cMin = minOf(cr, cg, cb)
                    val delta = cMax - cMin
                    val s0 = if (cMax > 0.0001f) delta / cMax else 0f
                    if (s0 > 0.04f) {
                        var h0 = when {
                            delta < 0.0001f -> 0f
                            cMax == cr -> ((cg - cb) / delta).let { if (it < 0f) it + 6f else it }
                            cMax == cg -> (cb - cr) / delta + 2f
                            else -> (cr - cg) / delta + 4f
                        } / 6f
                        val satGate = ((s0 - 0.04f) / 0.16f).coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
                        var hDiff = 0f
                        var sMul = 0f
                        var lAdd = 0f
                        if (hasHsl) {
                            for (bi in 0 until 8) {
                                var d = abs(h0 - hslCenters[bi])
                                if (d > 0.5f) d = 1f - d
                                if (d < 0.11f) {
                                    val t = ((0.11f - d) / 0.11f)
                                    val wBand = t * t * (3f - 2f * t) * satGate
                                    hDiff += hslHue[bi] * wBand
                                    sMul += hslSat[bi] * wBand
                                    lAdd += hslLum[bi] * wBand
                                }
                            }
                        }
                        var sNew = (s0 * (1f + sMul * 0.85f)).coerceIn(0f, 1f)
                        var vNew = (cMax + lAdd * 0.28f).coerceIn(0f, 1f)
                        h0 = (h0 + hDiff / 360f + 1f) % 1f
                        var changed = hDiff != 0f || sMul != 0f || lAdd != 0f
                        if (abs(skyBoost) > 0.005f && sNew > 0.06f) {
                            var dSky = abs(h0 - 0.595f)
                            if (dSky > 0.5f) dSky = 1f - dSky
                            if (dSky < 0.11f) {
                                val tSky = ((0.11f - dSky) / 0.09f).coerceIn(0f, 1f)
                                val satSky = ((sNew - 0.06f) / 0.16f).coerceIn(0f, 1f)
                                val skyW = tSky * tSky * (3f - 2f * tSky) * satSky * satSky * (3f - 2f * satSky)
                                sNew = (sNew * (1f + skyBoost * skyW * 0.65f)).coerceIn(0f, 1f)
                                vNew = (vNew * (1f - skyBoost * skyW * 0.22f)).coerceIn(0f, 1f)
                                changed = true
                            }
                        }
                        if (abs(foliageBoost) > 0.005f && sNew > 0.06f) {
                            var dFol = abs(h0 - 0.315f)
                            if (dFol > 0.5f) dFol = 1f - dFol
                            if (dFol < 0.12f) {
                                val tFol = ((0.12f - dFol) / 0.10f).coerceIn(0f, 1f)
                                val satFol = ((sNew - 0.06f) / 0.16f).coerceIn(0f, 1f)
                                val folW = tFol * tFol * (3f - 2f * tFol) * satFol * satFol * (3f - 2f * satFol)
                                sNew = (sNew * (1f + foliageBoost * folW * 0.70f)).coerceIn(0f, 1f)
                                vNew = (vNew * (1f + foliageBoost * folW * 0.14f)).coerceIn(0f, 1f)
                                changed = true
                            }
                        }
                        if (changed) {
                            val h6 = h0 * 6f
                            val sector = h6.toInt()
                            val f = h6 - sector
                            val p = vNew * (1f - sNew)
                            val q = vNew * (1f - sNew * f)
                            val t = vNew * (1f - sNew * (1f - f))
                            when (sector % 6) {
                                0 -> { r = vNew; g = t; b = p }
                                1 -> { r = q; g = vNew; b = p }
                                2 -> { r = p; g = vNew; b = t }
                                3 -> { r = p; g = q; b = vNew }
                                4 -> { r = t; g = p; b = vNew }
                                else -> { r = vNew; g = p; b = q }
                            }
                        }
                    }
                }

                // Subtractive film-dye Color Density
                if (abs(colorDensity) > 0.005f) {
                    val cMaxD = maxOf(r, g, b)
                    val cMinD = minOf(r, g, b)
                    val cSatD = if (cMaxD > 0.001f) (cMaxD - cMinD) / cMaxD else 0f
                    val multD = (1f - colorDensity * cSatD * 0.42f).coerceIn(0.35f, 1.45f)
                    r *= multD; g *= multD; b *= multD
                }

                // Film Stock hint
                when (filmStock) {
                    1 -> { r = r * 1.03f + 0.015f; g = g * 1.01f + 0.01f; b = b * 0.96f + 0.005f }
                    2 -> { r *= 0.95f; b *= 1.07f }
                    3 -> { val m = (0.299f * r + 0.587f * g + 0.114f * b).coerceIn(0f, 1f); r = m; g = m; b = m }
                    4 -> { r = (r - 0.5f) * 1.18f + 0.5f; g = (g - 0.5f) * 1.18f + 0.5f; b = (b - 0.5f) * 1.18f + 0.5f }
                }

                // Monochrome with optional B&W optical glass filter weights
                if (monoMix > 0.001f) {
                    val (wr, wg, wb) = when (bwFilter) {
                        1 -> Triple(0.75f, 0.20f, 0.05f)
                        2 -> Triple(0.58f, 0.34f, 0.08f)
                        3 -> Triple(0.45f, 0.48f, 0.07f)
                        4 -> Triple(0.14f, 0.72f, 0.14f)
                        5 -> Triple(0.08f, 0.22f, 0.70f)
                        else -> Triple(0.299f, 0.587f, 0.114f)
                    }
                    val m = (wr * r + wg * g + wb * b).coerceIn(0f, 1f)
                    r += (m - r) * monoMix
                    g += (m - g) * monoMix
                    b += (m - b) * monoMix
                }

                // Fade
                if (fade > 0.001f) {
                    r = fade * 0.85f + r * (1f - fade * 0.65f)
                    g = fade * 0.82f + g * (1f - fade * 0.65f)
                    b = fade * 0.90f + b * (1f - fade * 0.65f)
                }

                // Creative per-pixel looks matching live GLSL shader
                if (duotone > 0.005f) {
                    val dl = (0.2126f * r + 0.7152f * g + 0.0722f * b).coerceIn(0f, 1f)
                    val dr = 0.06f + (0.98f - 0.06f) * dl
                    val dg = 0.16f + (0.62f - 0.16f) * dl
                    val db = 0.38f + (0.22f - 0.38f) * dl
                    r += (dr - r) * duotone
                    g += (dg - g) * duotone
                    b += (db - b) * duotone
                }
                if (posterize > 0.005f) {
                    val lvls = 18f + (3f - 18f) * posterize
                    r = kotlin.math.floor(r.coerceIn(0f, 1f) * lvls) / lvls
                    g = kotlin.math.floor(g.coerceIn(0f, 1f) * lvls) / lvls
                    b = kotlin.math.floor(b.coerceIn(0f, 1f) * lvls) / lvls
                }
                if (solarize > 0.005f) {
                    val ir = if (r >= 0.5f) 1f - r else r
                    val ig = if (g >= 0.5f) 1f - g else g
                    val ib = if (b >= 0.5f) 1f - b else b
                    r += (ir - r) * solarize
                    g += (ig - g) * solarize
                    b += (ib - b) * solarize
                }
                if (thermal > 0.005f) {
                    val tl = (0.2126f * r + 0.7152f * g + 0.0722f * b).coerceIn(0f, 1f)
                    val (tr, tg, tb) = thermalRamp(tl)
                    r += (tr - r) * thermal
                    g += (tg - g) * thermal
                    b += (tb - b) * thermal
                }
                if (nightVision > 0.005f) {
                    val nvl = ((0.2126f * r + 0.7152f * g + 0.0722f * b) * 1.55f).coerceIn(0f, 1f)
                    r += (nvl * 0.14f - r) * nightVision
                    g += (nvl - g) * nightVision
                    b += (nvl * 0.18f - b) * nightVision
                }
                if (tritone > 0.005f) {
                    val tl = (0.2126f * r + 0.7152f * g + 0.0722f * b).coerceIn(0f, 1f)
                    val tr: Float; val tg: Float; val tb: Float
                    if (tl < 0.5f) {
                        val k = tl * 2f
                        tr = 0.08f + (0.84f - 0.08f) * k
                        tg = 0.09f + (0.44f - 0.09f) * k
                        tb = 0.28f + (0.16f - 0.28f) * k
                    } else {
                        val k = (tl - 0.5f) * 2f
                        tr = 0.84f + (0.99f - 0.84f) * k
                        tg = 0.44f + (0.94f - 0.44f) * k
                        tb = 0.16f + (0.80f - 0.16f) * k
                    }
                    r += (tr - r) * tritone
                    g += (tg - g) * tritone
                    b += (tb - b) * tritone
                }
                if (halftone > 0.005f) {
                    val cellPx = 8f
                    val px = (x % cellPx) / cellPx - 0.5f
                    val py = (y % cellPx) / cellPx - 0.5f
                    val hl = (0.2126f * r + 0.7152f * g + 0.0722f * b).coerceIn(0f, 1f)
                    val rad = sqrt((1f - hl).coerceIn(0f, 1f)) * 0.58f
                    val dist = sqrt(px * px + py * py)
                    val dotMask = ((rad + 0.06f - dist) / 0.12f).coerceIn(0f, 1f)
                    val pr = 0.97f + (0.09f - 0.97f) * dotMask
                    val pg = 0.95f + (0.09f - 0.95f) * dotMask
                    val pb = 0.90f + (0.11f - 0.90f) * dotMask
                    r += (pr - r) * halftone
                    g += (pg - g) * halftone
                    b += (pb - b) * halftone
                }
                if (crosshatch > 0.005f) {
                    val cl = (0.2126f * r + 0.7152f * g + 0.0722f * b).coerceIn(0f, 1f)
                    var ink = 1f
                    if (cl < 0.72f && ((x + y) % 9) < 2) ink = 0.25f
                    if (cl < 0.48f && ((x - y + 4096) % 9) < 2) ink = 0.15f
                    if (cl < 0.26f && (x % 7) < 2) ink = 0.06f
                    r += (ink * 0.97f - r) * crosshatch
                    g += (ink * 0.95f - g) * crosshatch
                    b += (ink * 0.90f - b) * crosshatch
                }

                // Vignette (morphs from circular ellipse to rounded rectangle via fx_vignette_round)
                if (abs(vignette) > 0.001f) {
                    val vdx = abs(nx - 0.5f)
                    val vdy = abs(ny - 0.5f)
                    val circDist = sqrt(vdx * vdx + vdy * vdy)
                    val qx = maxOf(vdx - 0.18f, 0f)
                    val qy = maxOf(vdy - 0.18f, 0f)
                    val rectDist = sqrt(qx * qx + qy * qy) + minOf(maxOf(vdx - 0.18f, vdy - 0.18f), 0f) + 0.18f
                    val dist = circDist + (rectDist - circDist) * vigRound
                    val end = 0.82f + vigFeather * 0.25f
                    val t = ((dist - 0.25f) / (end - 0.25f)).coerceIn(0f, 1f)
                    val vig = t * t * (3f - 2f * t)
                    val mult = 1f + vignette * vig * 0.72f
                    r *= mult; g *= mult; b *= mult
                }

                // Subtle organic grain
                if (grainAmt > 0.001f) {
                    val n = (((x * 374761393 + y * 668265263) xor (x * y)) and 0xFFFF) / 65535f - 0.5f
                    val gVal = n * grainAmt * 0.20f
                    r += gVal; g += gVal; b += gVal
                }

                val ri = (r.coerceIn(0f, 1f) * 255f).toInt()
                val gi = (g.coerceIn(0f, 1f) * 255f).toInt()
                val bi = (b.coerceIn(0f, 1f) * 255f).toInt()
                pixels[idx++] = (0xFF shl 24) or (ri shl 16) or (gi shl 8) or bi
            }
        }

        // Apply spatial optical & clarity effects (Clarity, Texture, Bloom, Halation, Orton Glow)
        StillSpatialEffects.applySpatialEffects(pixels, w, h, settings)

        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    internal fun sampleLut3D(lut: LutProfile, r: Float, g: Float, b: Float): Triple<Float, Float, Float> {
        val size = lut.size
        val maxI = size - 1
        val rf = r.coerceIn(0f, 1f) * maxI
        val gf = g.coerceIn(0f, 1f) * maxI
        val bf = b.coerceIn(0f, 1f) * maxI
        val r0 = rf.toInt().coerceIn(0, maxI)
        val g0 = gf.toInt().coerceIn(0, maxI)
        val b0 = bf.toInt().coerceIn(0, maxI)
        val r1 = (r0 + 1).coerceAtMost(maxI)
        val g1 = (g0 + 1).coerceAtMost(maxI)
        val b1 = (b0 + 1).coerceAtMost(maxI)
        val dr = rf - r0
        val dg = gf - g0
        val db = bf - b0

        fun fetch(ri: Int, gi: Int, bi: Int, c: Int): Float =
            lut.data[((bi * size + gi) * size + ri) * 3 + c]

        fun trilinear(c: Int): Float {
            val c000 = fetch(r0, g0, b0, c)
            val c100 = fetch(r1, g0, b0, c)
            val c010 = fetch(r0, g1, b0, c)
            val c110 = fetch(r1, g1, b0, c)
            val c001 = fetch(r0, g0, b1, c)
            val c101 = fetch(r1, g0, b1, c)
            val c011 = fetch(r0, g1, b1, c)
            val c111 = fetch(r1, g1, b1, c)
            val c00 = c000 + (c100 - c000) * dr
            val c10 = c010 + (c110 - c010) * dr
            val c01 = c001 + (c101 - c001) * dr
            val c11 = c011 + (c111 - c011) * dr
            val c0 = c00 + (c10 - c00) * dg
            val c1 = c01 + (c11 - c01) * dg
            return c0 + (c1 - c0) * db
        }

        return Triple(trilinear(0), trilinear(1), trilinear(2))
    }

    private fun thermalRamp(t: Float): Triple<Float, Float, Float> = when {
        t < 0.25f -> {
            val k = t * 4f
            Triple(0.06f + 0.49f * k, 0f, 0.25f + 0.30f * k)
        }
        t < 0.50f -> {
            val k = (t - 0.25f) * 4f
            Triple(0.55f + 0.40f * k, 0.25f * k, 0.55f - 0.50f * k)
        }
        t < 0.75f -> {
            val k = (t - 0.50f) * 4f
            Triple(0.95f + 0.05f * k, 0.25f + 0.60f * k, 0.05f + 0.07f * k)
        }
        else -> {
            val k = (t - 0.75f) * 4f
            Triple(1f, 0.85f + 0.15f * k, 0.12f + 0.84f * k)
        }
    }

    private fun hueSatToRgb(hueDeg: Float, sat: Float): Triple<Float, Float, Float> {
        val rad = Math.toRadians(hueDeg.toDouble())
        return Triple(
            ((0.5 + 0.5 * cos(rad)) * sat).toFloat(),
            ((0.5 + 0.5 * cos(rad - 2.094)) * sat).toFloat(),
            ((0.5 + 0.5 * cos(rad + 2.094)) * sat).toFloat()
        )
    }
}
