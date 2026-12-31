package com.example.ai

import com.example.model.AdjustmentRegistry
import com.example.model.AiChangeDiff
import com.example.model.AiRecipe
import com.example.model.BuiltInPresets
import com.example.model.CameraSettings
import com.example.model.CaptureMode
import com.example.model.ColorWheelState
import com.example.model.ControlScope
import com.example.model.CurveControlPoints
import com.example.model.GuideOverlay
import com.example.model.HslChannel
import com.example.model.LensCapabilities
import com.example.model.PresetItem
import com.example.model.UiMode
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

/**
 * Validates, clamps, and diffs full-app AI recipes strictly against verified runtime
 * device capabilities (e.g., strips manual focus/flash on fixed-focus front camera,
 * clamps ISO/shutter/zoom to sensor bounds, locks unverified 4K on KL5).
 */
object RecipeValidator {

    private val hslBandLabels = listOf("Red", "Orange", "Yellow", "Green", "Cyan", "Blue", "Purple", "Magenta")

    fun validateAndDiff(
        rawRecipe: AiRecipe,
        currentSettings: CameraSettings,
        lens: LensCapabilities,
        strengthMultiplier: Float = 1.0f,
        availablePresets: List<PresetItem> = BuiltInPresets.all
    ): Pair<AiRecipe, CameraSettings> {
        val clampedParams = linkedMapOf<String, Float>()
        val extraLimitations = rawRecipe.physicalLimitations.toMutableList()
        val changes = mutableListOf<AiChangeDiff>()

        var updated = currentSettings

        // 1. Optional full reset first
        if (rawRecipe.resetFirst) {
            updated = CameraSettings(guideOverlay = currentSettings.guideOverlay)
            changes.add(AiChangeDiff("reset", "Reset to Natural", ControlScope.PREVIEW, "Custom", "Defaults"))
        }

        // 2. Optional preset blend or single preset load before fine-tuning
        val presetA = findPreset(availablePresets, rawRecipe.blendPresetAId)
        val presetB = findPreset(availablePresets, rawRecipe.blendPresetBId)
        if (presetA != null && presetB != null) {
            val factor = (rawRecipe.blendFactor ?: 0.5f).coerceIn(0f, 1f)
            val blended = presetA.settings.blendWith(presetB.settings, factor)
            updated = blended.copy(
                activePresetId = "${presetA.id}+${presetB.id}",
                presetIntensity = 1.0f,
                guideOverlay = updated.guideOverlay
            )
            changes.add(
                AiChangeDiff(
                    "preset_blend",
                    "Blend Presets",
                    ControlScope.PREVIEW,
                    currentSettings.activePresetId,
                    "${presetA.name} + ${presetB.name} (${(factor * 100).toInt()}%)"
                )
            )
        } else {
            val singlePreset = findPreset(availablePresets, rawRecipe.applyPresetId)
            if (singlePreset != null) {
                val intensity = (rawRecipe.presetIntensity ?: 1.0f).coerceIn(0f, 1.2f)
                val naturalBase = BuiltInPresets.all.first().settings
                updated = naturalBase.blendWith(singlePreset.settings, intensity).copy(
                    activePresetId = singlePreset.id,
                    presetIntensity = intensity,
                    guideOverlay = updated.guideOverlay
                )
                changes.add(
                    AiChangeDiff(
                        "preset_apply",
                        "Preset",
                        ControlScope.PREVIEW,
                        currentSettings.activePresetId,
                        "${singlePreset.name} (${(intensity * 100).toInt()}%)"
                    )
                )
            }
        }

        // 3. Individual numeric registry adjustments (all 112 controls)
        for ((key, rawVal) in rawRecipe.appliedParams) {
            val def = AdjustmentRegistry.byKey(key) ?: continue

            if (def.requiresManualFocus && !lens.supportsManualFocus) {
                extraLimitations.add("${def.label} skipped: ${lens.lensLabel} is fixed-focus.")
                continue
            }
            if (def.requiresFlash && !lens.supportsFlash) {
                extraLimitations.add("${def.label} skipped: no flash on ${lens.lensLabel}.")
                continue
            }

            val safeValue = when (key) {
                "exp_iso" -> rawVal.coerceIn(lens.isoMin.toFloat(), lens.isoMax.toFloat())
                "exp_shutter_sec" -> rawVal.coerceIn(
                    lens.exposureTimeMinNs / 1_000_000_000f,
                    lens.exposureTimeMaxNs / 1_000_000_000f
                )
                "foc_distance" -> rawVal.coerceIn(0f, lens.minFocusDistanceDiopters)
                "vid_resolution" -> if (rawVal >= 1.5f && !lens.video4kVerified) {
                    extraLimitations.add("4K/30 video is unverified on KL5 — keeping verified 1080p.")
                    1f
                } else rawVal.coerceIn(def.min, def.max)
                else -> {
                    if (strengthMultiplier != 1.0f && def.scope == ControlScope.PREVIEW) {
                        val delta = (rawVal - def.default) * strengthMultiplier
                        (def.default + delta).coerceIn(def.min, def.max)
                    } else {
                        rawVal.coerceIn(def.min, def.max)
                    }
                }
            }

            val oldVal = updated[key]
            clampedParams[key] = safeValue
            updated = updated.withParam(key, safeValue)

            if (abs(safeValue - oldVal) > 0.004f) {
                changes.add(
                    AiChangeDiff(
                        key = key,
                        label = def.label,
                        scope = def.scope,
                        oldValue = def.formatValue(oldVal),
                        newValue = def.formatValue(safeValue)
                    )
                )
            }
        }

        // 4. 3-way color wheels
        rawRecipe.shadowWheel?.let {
            val w = scaleWheel(it, strengthMultiplier)
            updated = updated.copy(shadowWheel = w)
            changes.add(AiChangeDiff("wheel_shadow", "Shadow Wheel", ControlScope.PREVIEW, "prev", formatWheel(w)))
        }
        rawRecipe.midtoneWheel?.let {
            val w = scaleWheel(it, strengthMultiplier)
            updated = updated.copy(midtoneWheel = w)
            changes.add(AiChangeDiff("wheel_mid", "Midtone Wheel", ControlScope.PREVIEW, "prev", formatWheel(w)))
        }
        rawRecipe.highlightWheel?.let {
            val w = scaleWheel(it, strengthMultiplier)
            updated = updated.copy(highlightWheel = w)
            changes.add(AiChangeDiff("wheel_high", "Highlight Wheel", ControlScope.PREVIEW, "prev", formatWheel(w)))
        }

        // 5. 8-band HSL Secondary Mix
        if (rawRecipe.hslAdjustments.isNotEmpty()) {
            val nextHsl = updated.hslChannels.toMutableList()
            for ((bandIdx, ch) in rawRecipe.hslAdjustments) {
                if (bandIdx !in 0..7) continue
                val scaled = HslChannel(
                    hue = (ch.hue * strengthMultiplier).coerceIn(-30f, 30f),
                    saturation = (ch.saturation * strengthMultiplier).coerceIn(-1f, 1f),
                    luminance = (ch.luminance * strengthMultiplier).coerceIn(-1f, 1f)
                )
                nextHsl[bandIdx] = scaled
                val bandName = hslBandLabels[bandIdx]
                changes.add(
                    AiChangeDiff(
                        "hsl_$bandIdx",
                        "HSL $bandName",
                        ControlScope.PREVIEW,
                        "—",
                        "H${scaled.hue.toInt()}° S${(scaled.saturation * 100).toInt()}% L${(scaled.luminance * 100).toInt()}%"
                    )
                )
            }
            updated = updated.copy(hslChannels = nextHsl)
        }

        // 6. Tone Curves (preset or exact custom RGB 5-point curves)
        rawRecipe.curvePreset?.let { preset ->
            val pts = when (preset.lowercase()) {
                "s_curve" -> listOf(0f, 0.21f, 0.50f, 0.80f, 0.99f)
                "matte_fade" -> listOf(0.08f, 0.26f, 0.50f, 0.74f, 0.91f)
                "high_contrast" -> listOf(0.0f, 0.16f, 0.52f, 0.85f, 1.0f)
                "soft_film" -> listOf(0.04f, 0.26f, 0.52f, 0.76f, 0.95f)
                "flat_log" -> listOf(0.10f, 0.30f, 0.50f, 0.70f, 0.88f)
                "none" -> listOf(0f, 0.25f, 0.5f, 0.75f, 1f)
                else -> null
            }
            if (pts != null) {
                updated = updated.copy(curves = updated.curves.copy(master = pts))
                changes.add(AiChangeDiff("curve_preset", "Curve Preset", ControlScope.PREVIEW, "prev", preset))
            }
        }
        rawRecipe.customCurves?.let { cc ->
            updated = updated.copy(curves = cc)
            changes.add(AiChangeDiff("custom_curves", "Custom RGB Curves", ControlScope.PREVIEW, "prev", "5-pt RGB"))
        }

        // 7. 3D LUT selection
        rawRecipe.lutName?.let { rawLut ->
            val clean = rawLut.trim()
            val nextLut = if (clean.equals("none", ignoreCase = true) || clean.isBlank()) null else clean
            updated = updated.copy(activeLutName = nextLut)
            changes.add(AiChangeDiff("lut", "3D LUT", ControlScope.PREVIEW, currentSettings.activeLutName ?: "None", nextLut ?: "None"))
        }

        // 8. Hardware toggles & locks (strictly guarded by lens capabilities)
        rawRecipe.autoExposure?.let {
            updated = updated.copy(autoExposure = it)
            changes.add(AiChangeDiff("ae_mode", "Auto Exposure", ControlScope.HARDWARE, if (currentSettings.autoExposure) "ON" else "OFF", if (it) "ON" else "OFF"))
        }
        rawRecipe.autoWhiteBalance?.let {
            updated = updated.copy(autoWhiteBalance = it)
            changes.add(AiChangeDiff("awb_mode", "Auto WB", ControlScope.HARDWARE, if (currentSettings.autoWhiteBalance) "ON" else "OFF", if (it) "ON" else "OFF"))
        }
        var safeAutoFocus = rawRecipe.autoFocus
        if (safeAutoFocus == false && !lens.supportsManualFocus) {
            extraLimitations.add("Manual focus skipped: ${lens.lensLabel} is fixed-focus.")
            safeAutoFocus = true
        }
        safeAutoFocus?.let {
            updated = updated.copy(autoFocus = it)
            changes.add(AiChangeDiff("af_mode", "Autofocus", ControlScope.HARDWARE, if (currentSettings.autoFocus) "AF" else "MF", if (it) "AF" else "MF"))
        }
        var safeAeLock = rawRecipe.aeLocked
        if (safeAeLock == true && !lens.supportsAeLock) {
            extraLimitations.add("AE Lock unsupported on ${lens.lensLabel}.")
            safeAeLock = false
        }
        safeAeLock?.let {
            updated = updated.copy(aeLocked = it)
            changes.add(AiChangeDiff("ae_lock", "AE Lock", ControlScope.HARDWARE, if (currentSettings.aeLocked) "Locked" else "Open", if (it) "Locked" else "Open"))
        }
        var safeAwbLock = rawRecipe.awbLocked
        if (safeAwbLock == true && !lens.supportsAwbLock) {
            extraLimitations.add("AWB Lock unsupported on ${lens.lensLabel}.")
            safeAwbLock = false
        }
        safeAwbLock?.let {
            updated = updated.copy(awbLocked = it)
            changes.add(AiChangeDiff("awb_lock", "AWB Lock", ControlScope.HARDWARE, if (currentSettings.awbLocked) "Locked" else "Open", if (it) "Locked" else "Open"))
        }
        var safeFlash = rawRecipe.flashEnabled
        if (safeFlash == true && !lens.supportsFlash) {
            extraLimitations.add("Flash torch skipped: no LED on ${lens.lensLabel}.")
            safeFlash = false
        }
        safeFlash?.let {
            updated = updated.copy(flashEnabled = it)
            changes.add(AiChangeDiff("flash", "Torch Fill", ControlScope.HARDWARE, if (currentSettings.flashEnabled) "ON" else "OFF", if (it) "ON" else "OFF"))
        }
        rawRecipe.eisEnabled?.let {
            updated = updated.copy(eisEnabled = it)
            changes.add(AiChangeDiff("eis", "EIS Stabilization", ControlScope.VIDEO, if (currentSettings.eisEnabled) "ON" else "OFF", if (it) "ON" else "OFF"))
        }

        // 9. Composition guides, compare split, zoom, UI mode, lens switch, save-as-preset
        rawRecipe.guideOverlay?.let {
            updated = updated.copy(guideOverlay = it)
            changes.add(AiChangeDiff("guide", "Composition Guide", ControlScope.PREVIEW, currentSettings.guideOverlay.label, it.label))
        }
        rawRecipe.showBeforeAfter?.let {
            updated = updated.copy(showBeforeAfter = it)
            changes.add(AiChangeDiff("compare", "Before/After Split", ControlScope.PREVIEW, if (currentSettings.showBeforeAfter) "ON" else "OFF", if (it) "ON" else "OFF"))
        }
        rawRecipe.splitPosition?.let {
            val sp = it.coerceIn(0.08f, 0.92f)
            updated = updated.copy(splitPosition = sp)
            changes.add(AiChangeDiff("split_pos", "Split Position", ControlScope.PREVIEW, "${(currentSettings.splitPosition * 100).toInt()}%", "${(sp * 100).toInt()}%"))
        }

        val safeZoom = rawRecipe.zoomRatio?.coerceIn(1.0f, lens.maxZoomRatio)
        safeZoom?.let {
            changes.add(AiChangeDiff("zoom", "Zoom", ControlScope.HARDWARE, "cur", String.format(java.util.Locale.US, "%.1f×", it)))
        }
        rawRecipe.cameraFacing?.let {
            changes.add(AiChangeDiff("lens_switch", "Camera Lens", ControlScope.HARDWARE, if (lens.isFront) "FRONT" else "REAR", it))
        }
        rawRecipe.uiMode?.let {
            changes.add(AiChangeDiff("ui_mode", "Interface Mode", ControlScope.PREVIEW, "cur", it.name))
        }
        rawRecipe.recommendedMode?.let {
            changes.add(AiChangeDiff("capture_mode", "Capture Mode", ControlScope.HARDWARE, "cur", it.name))
        }
        rawRecipe.saveAsPresetName?.takeIf { it.isNotBlank() }?.let {
            changes.add(AiChangeDiff("save_preset", "Saved Preset", ControlScope.POST, "—", it.trim()))
        }

        val validatedRecipe = rawRecipe.copy(
            appliedParams = clampedParams,
            autoFocus = safeAutoFocus,
            aeLocked = safeAeLock,
            awbLocked = safeAwbLock,
            flashEnabled = safeFlash,
            zoomRatio = safeZoom,
            physicalLimitations = extraLimitations.distinct(),
            changes = changes
        )
        return validatedRecipe to updated
    }

    fun parseRecipeJson(jsonString: String): AiRecipe {
        val obj = JSONObject(extractJsonObject(jsonString))
        val paramsMap = linkedMapOf<String, Float>()
        val paramsArr = obj.optJSONArray("adjustments")
        if (paramsArr != null) {
            for (i in 0 until paramsArr.length()) {
                val item = paramsArr.optJSONObject(i) ?: continue
                val key = item.optString("key")
                val value = item.optDouble("value", Double.NaN)
                if (key.isNotBlank() && value.isFinite()) {
                    paramsMap[key] = value.toFloat()
                }
            }
        }

        val hslMap = linkedMapOf<Int, HslChannel>()
        val hslArr = obj.optJSONArray("hslAdjustments")
        if (hslArr != null) {
            for (i in 0 until hslArr.length()) {
                val item = hslArr.optJSONObject(i) ?: continue
                val band = item.optInt("band", -1)
                if (band in 0..7) {
                    hslMap[band] = HslChannel(
                        hue = item.optDouble("hue", 0.0).toFloat().coerceIn(-30f, 30f),
                        saturation = item.optDouble("saturation", 0.0).toFloat().coerceIn(-1f, 1f),
                        luminance = item.optDouble("luminance", 0.0).toFloat().coerceIn(-1f, 1f)
                    )
                }
            }
        }

        val customCurves = obj.optJSONObject("customCurves")?.let { cObj ->
            val defaultPts = listOf(0f, 0.25f, 0.5f, 0.75f, 1f)
            CurveControlPoints(
                master = readCurvePoints(cObj.optJSONArray("master")) ?: defaultPts,
                red = readCurvePoints(cObj.optJSONArray("red")) ?: defaultPts,
                green = readCurvePoints(cObj.optJSONArray("green")) ?: defaultPts,
                blue = readCurvePoints(cObj.optJSONArray("blue")) ?: defaultPts
            )
        }

        val mode = when (obj.optString("recommendedMode", "").uppercase()) {
            "VIDEO" -> CaptureMode.VIDEO
            "HDR_PLUS", "HDR" -> CaptureMode.HDR_PLUS
            "NIGHT" -> CaptureMode.NIGHT
            "BURST" -> CaptureMode.BURST
            "PHOTO" -> CaptureMode.PHOTO
            else -> null
        }

        val guide = when (obj.optString("guideOverlay", "").uppercase()) {
            "NONE", "OFF" -> GuideOverlay.NONE
            "THIRDS", "3X3" -> GuideOverlay.THIRDS
            "GOLDEN", "PHI" -> GuideOverlay.GOLDEN
            "SPIRAL", "FIBONACCI" -> GuideOverlay.SPIRAL
            "DIAGONALS", "DIAG" -> GuideOverlay.DIAGONALS
            "CENTER", "CROSS" -> GuideOverlay.CENTER
            "SQUARE", "1:1" -> GuideOverlay.SQUARE
            "CINEMA_239", "2.39:1" -> GuideOverlay.CINEMA_239
            "SAFE_ZONES", "SAFE", "REELS", "TIKTOK" -> GuideOverlay.SAFE_ZONES
            else -> null
        }

        val uiMode = when (obj.optString("uiMode", "").uppercase()) {
            "SIMPLE" -> UiMode.SIMPLE
            "PRO" -> UiMode.PRO
            "EXPERT" -> UiMode.EXPERT
            else -> null
        }

        val facing = when (obj.optString("cameraFacing", "").uppercase()) {
            "FRONT", "SELFIE" -> "FRONT"
            "REAR", "BACK" -> "REAR"
            else -> null
        }

        return AiRecipe(
            title = obj.optString("title", "AI Camera Recipe"),
            summary = obj.optString("summary", ""),
            photographicStyle = obj.optString("photographicStyle", ""),
            lightingMood = obj.optString("lightingMood", ""),
            colorPalette = readStringArray(obj.optJSONArray("colorPalette")),
            appliedParams = paramsMap,
            resetFirst = obj.optBoolean("resetFirst", false),
            shadowWheel = readWheel(obj.optJSONObject("shadowWheel")),
            midtoneWheel = readWheel(obj.optJSONObject("midtoneWheel")),
            highlightWheel = readWheel(obj.optJSONObject("highlightWheel")),
            hslAdjustments = hslMap,
            curvePreset = obj.optString("curvePreset", "").ifBlank { null },
            customCurves = customCurves,
            lutName = obj.optString("lutName", "").ifBlank { null },
            applyPresetId = obj.optString("applyPresetId", "").ifBlank { null },
            presetIntensity = optFloat(obj, "presetIntensity"),
            blendPresetAId = obj.optString("blendPresetAId", "").ifBlank { null },
            blendPresetBId = obj.optString("blendPresetBId", "").ifBlank { null },
            blendFactor = optFloat(obj, "blendFactor"),
            autoExposure = optBool(obj, "autoExposure"),
            autoWhiteBalance = optBool(obj, "autoWhiteBalance"),
            autoFocus = optBool(obj, "autoFocus"),
            aeLocked = optBool(obj, "aeLocked"),
            awbLocked = optBool(obj, "awbLocked"),
            flashEnabled = optBool(obj, "flashEnabled"),
            eisEnabled = optBool(obj, "eisEnabled"),
            zoomRatio = optFloat(obj, "zoomRatio"),
            cameraFacing = facing,
            guideOverlay = guide,
            showBeforeAfter = optBool(obj, "showBeforeAfter"),
            splitPosition = optFloat(obj, "splitPosition"),
            uiMode = uiMode,
            openSheetName = obj.optString("openSheetName", "").ifBlank { null },
            saveAsPresetName = obj.optString("saveAsPresetName", "").ifBlank { null },
            recommendedMode = mode,
            physicalLimitations = readStringArray(obj.optJSONArray("physicalLimitations")),
            compositionTips = readStringArray(obj.optJSONArray("compositionTips")),
            rawReasoningNote = obj.optString("reasoningNote", "")
        )
    }

    private fun findPreset(presets: List<PresetItem>, idOrName: String?): PresetItem? {
        if (idOrName.isNullOrBlank()) return null
        val q = idOrName.trim()
        return presets.firstOrNull { it.id.equals(q, ignoreCase = true) }
            ?: presets.firstOrNull { it.name.equals(q, ignoreCase = true) }
    }

    private fun scaleWheel(w: ColorWheelState, mult: Float) = ColorWheelState(
        (w.x * mult).coerceIn(-1f, 1f),
        (w.y * mult).coerceIn(-1f, 1f),
        (w.luminance * mult).coerceIn(-1f, 1f)
    )

    private fun formatWheel(w: ColorWheelState): String =
        String.format(java.util.Locale.US, "X%+.2f Y%+.2f L%+.2f", w.x, w.y, w.luminance)

    private fun optBool(obj: JSONObject, key: String): Boolean? =
        if (obj.has(key) && !obj.isNull(key)) obj.optBoolean(key) else null

    private fun optFloat(obj: JSONObject, key: String): Float? {
        if (!obj.has(key) || obj.isNull(key)) return null
        val v = obj.optDouble(key, Double.NaN)
        return if (v.isFinite()) v.toFloat() else null
    }

    private fun readCurvePoints(arr: JSONArray?): List<Float>? {
        if (arr == null || arr.length() < 5) return null
        return (0 until 5).map { idx ->
            arr.optDouble(idx, idx * 0.25).toFloat().coerceIn(0f, 1f)
        }
    }

    private fun readWheel(o: JSONObject?): ColorWheelState? {
        if (o == null) return null
        return ColorWheelState(
            x = o.optDouble("x", 0.0).toFloat().coerceIn(-1f, 1f),
            y = o.optDouble("y", 0.0).toFloat().coerceIn(-1f, 1f),
            luminance = o.optDouble("l", 0.0).toFloat().coerceIn(-1f, 1f)
        )
    }

    private fun readStringArray(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { arr.optString(it).takeIf(String::isNotBlank) }
    }

    internal fun extractJsonObject(raw: String): String {
        val trimmed = raw.trim()
        val fenceStripped = if (trimmed.startsWith("```")) {
            val withoutOpen = trimmed.removePrefix("```json").removePrefix("```JSON").removePrefix("```").trimStart()
            val closeIdx = withoutOpen.lastIndexOf("```")
            if (closeIdx >= 0) withoutOpen.substring(0, closeIdx).trim() else withoutOpen.trim()
        } else {
            trimmed
        }
        val firstBrace = fenceStripped.indexOf('{')
        val lastBrace = fenceStripped.lastIndexOf('}')
        return if (firstBrace in 0 until lastBrace) {
            fenceStripped.substring(firstBrace, lastBrace + 1)
        } else {
            fenceStripped
        }
    }
}
