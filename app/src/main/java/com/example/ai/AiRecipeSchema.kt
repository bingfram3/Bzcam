package com.example.ai

import com.example.model.AdjustmentRegistry
import com.example.model.BuiltInPresets
import com.example.model.CameraSettings
import com.example.model.CaptureMode
import com.example.model.GuideOverlay
import com.example.model.LensCapabilities
import com.example.model.PresetItem
import com.example.model.ReferenceMatchMode
import com.example.model.UiMode
import com.google.firebase.ai.type.Schema
import kotlin.math.abs

/**
 * Snapshot of live app state sent to the AI so natural-language prompts like
 * "make it warmer", "turn off the grid", "switch to selfie camera", or
 * "apply Fuji Eterna LUT" act accurately on the user's current session.
 */
data class AiAppContext(
    val settings: CameraSettings,
    val uiMode: UiMode,
    val captureMode: CaptureMode,
    val zoomRatio: Float,
    val activeLutName: String?,
    val availableLuts: List<String>,
    val availablePresets: List<PresetItem>,
    val availableLensLabels: List<String>
)

/**
 * Centralized JSON schema and prompt builder granting the AI Operator access to every
 * adjustable camera, grading, curve, HSL, LUT, preset, UI, guide, and app action in Optik Studio.
 */
internal object AiRecipeSchema {

    private val hslBandNames = listOf(
        "0=Red", "1=Orange", "2=Yellow", "3=Green",
        "4=Cyan", "5=Blue", "6=Purple", "7=Magenta"
    )

    private val wheelSchema = Schema.obj(
        properties = mapOf(
            "x" to Schema.double(description = "Horizontal color wheel offset -1.0 to 1.0"),
            "y" to Schema.double(description = "Vertical color wheel offset -1.0 to 1.0"),
            "l" to Schema.double(description = "Luminance lift -1.0 to 1.0")
        )
    )

    private val hslItemSchema = Schema.obj(
        properties = mapOf(
            "band" to Schema.integer(description = "HSL band index 0..7 (0=Red,1=Orange,2=Yellow,3=Green,4=Cyan,5=Blue,6=Purple,7=Magenta)"),
            "hue" to Schema.double(description = "Hue shift -30 to 30 degrees"),
            "saturation" to Schema.double(description = "Saturation shift -1.0 to 1.0"),
            "luminance" to Schema.double(description = "Luminance shift -1.0 to 1.0")
        )
    )

    private val customCurvesSchema = Schema.obj(
        properties = mapOf(
            "master" to Schema.array(Schema.double(), description = "5 control points 0.0..1.0 for Master curve"),
            "red" to Schema.array(Schema.double(), description = "5 control points 0.0..1.0 for Red curve"),
            "green" to Schema.array(Schema.double(), description = "5 control points 0.0..1.0 for Green curve"),
            "blue" to Schema.array(Schema.double(), description = "5 control points 0.0..1.0 for Blue curve")
        ),
        optionalProperties = listOf("master", "red", "green", "blue")
    )

    val recipeSchema: Schema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Short camera recipe title"),
            "summary" to Schema.string(description = "Concise explanation of the look, settings, and app actions applied"),
            "photographicStyle" to Schema.string(description = "Style tag e.g. Tokyo Night, Portra Film, Editorial"),
            "lightingMood" to Schema.string(description = "Description of the lighting mood"),
            "colorPalette" to Schema.array(Schema.string(), description = "3 to 5 hex color swatches matching the look"),
            "resetFirst" to Schema.boolean(description = "True only if user explicitly asks to reset/start fresh"),
            "recommendedMode" to Schema.enumeration(listOf("PHOTO", "VIDEO", "HDR_PLUS", "NIGHT", "BURST")),
            "applyPresetId" to Schema.string(description = "Optional preset ID or exact name from available presets"),
            "presetIntensity" to Schema.double(description = "Optional preset intensity 0.0 to 1.2"),
            "blendPresetAId" to Schema.string(description = "Optional first preset ID to combine"),
            "blendPresetBId" to Schema.string(description = "Optional second preset ID to combine"),
            "blendFactor" to Schema.double(description = "0.0=all A, 1.0=all B"),
            "lutName" to Schema.string(description = "Optional 3D LUT name from available LUTs, or 'none' to clear"),
            "curvePreset" to Schema.enumeration(listOf("none", "s_curve", "matte_fade", "high_contrast", "soft_film", "flat_log")),
            "customCurves" to customCurvesSchema,
            "hslAdjustments" to Schema.array(hslItemSchema, description = "Optional per-band HSL mix edits (0..7)"),
            "shadowWheel" to wheelSchema,
            "midtoneWheel" to wheelSchema,
            "highlightWheel" to wheelSchema,
            "autoExposure" to Schema.boolean(),
            "autoWhiteBalance" to Schema.boolean(),
            "autoFocus" to Schema.boolean(description = "False switches to manual focus (only when lens supports it)"),
            "aeLocked" to Schema.boolean(),
            "awbLocked" to Schema.boolean(),
            "flashEnabled" to Schema.boolean(description = "Continuous LED torch fill (only when lens has flash)"),
            "eisEnabled" to Schema.boolean(description = "Electronic image stabilization"),
            "zoomRatio" to Schema.double(description = "Camera zoom ratio clamped to active lens maxZoomRatio"),
            "cameraFacing" to Schema.enumeration(listOf("REAR", "FRONT")),
            "guideOverlay" to Schema.enumeration(listOf("NONE", "THIRDS", "GOLDEN", "SPIRAL", "DIAGONALS", "CENTER", "SQUARE", "CINEMA_239", "SAFE_ZONES")),
            "showBeforeAfter" to Schema.boolean(),
            "splitPosition" to Schema.double(description = "Before/after split divider 0.08 to 0.92"),
            "uiMode" to Schema.enumeration(listOf("SIMPLE", "PRO", "EXPERT")),
            "openSheetName" to Schema.enumeration(listOf("NONE", "COLOR_GRADE", "PRESETS", "REGISTRY", "DIAGNOSTICS", "GALLERY", "REFERENCE_MATCH")),
            "saveAsPresetName" to Schema.string(description = "Optional custom preset name if user asks to save this look"),
            "adjustments" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "key" to Schema.string(description = "Exact AdjustmentRegistry key"),
                        "value" to Schema.double(description = "Clamped numeric value for that key")
                    )
                ),
                description = "Concrete adjustment key/value pairs from the Optik Studio registry"
            ),
            "physicalLimitations" to Schema.array(
                Schema.string(),
                description = "Honest notes on what software cannot fake (lens aperture, optical bokeh, physical lighting, RAW, 4K, OIS)"
            ),
            "compositionTips" to Schema.array(
                Schema.string(),
                description = "Practical shooting, angle, and lighting advice"
            ),
            "reasoningNote" to Schema.string(description = "Brief note summarizing key tradeoffs")
        ),
        optionalProperties = listOf(
            "resetFirst", "applyPresetId", "presetIntensity",
            "blendPresetAId", "blendPresetBId", "blendFactor", "lutName",
            "curvePreset", "customCurves", "hslAdjustments",
            "shadowWheel", "midtoneWheel", "highlightWheel",
            "autoExposure", "autoWhiteBalance", "autoFocus",
            "aeLocked", "awbLocked", "flashEnabled", "eisEnabled",
            "zoomRatio", "cameraFacing", "guideOverlay",
            "showBeforeAfter", "splitPosition", "uiMode",
            "openSheetName", "saveAsPresetName", "reasoningNote"
        )
    )

    fun buildSystemPrompt(): String {
        val registrySummary = AdjustmentRegistry.all.joinToString("\n") {
            "${it.key}: ${it.label} [${it.scope.badge}] range=[${it.min}..${it.max}] default=${it.default}"
        }
        val builtInPresetIds = BuiltInPresets.all.joinToString(", ") { "${it.id} (${it.name})" }
        return """
            You are Optik Studio's full-control AI Camera Operator and senior director of photography for the TECNO Spark 30C (KL5, Android 14, MediaTek MT6769).
            You have complete access to customize every control in the app from the user's natural-language prompt:
            - All 112 camera, exposure, focus, WB, color grading, tonal, detail, noise, effects, computational, video, and monitoring controls via `adjustments`
            - 3-way color wheels (`shadowWheel`, `midtoneWheel`, `highlightWheel`)
            - 8-band HSL secondary mix (`hslAdjustments`: ${hslBandNames.joinToString(", ")})
            - Tone curve presets (`curvePreset`: none, s_curve, matte_fade, high_contrast, soft_film, flat_log) OR exact 5-point `customCurves` (`master`, `red`, `green`, `blue`)
            - 3D LUT selection (`lutName` from available LUTs, or "none")
            - Preset loading (`applyPresetId` + optional `presetIntensity`) or combining two presets (`blendPresetAId`, `blendPresetBId`, `blendFactor`)
            - Camera toggles: `autoExposure`, `autoWhiteBalance`, `autoFocus`, `aeLocked`, `awbLocked`, `flashEnabled`, `eisEnabled`
            - Hardware lens/zoom actions: `cameraFacing` ("REAR" or "FRONT"), `zoomRatio`
            - Composition & HUD: `guideOverlay` (NONE, THIRDS, GOLDEN, CENTER, SQUARE, CINEMA_239), `showBeforeAfter`, `splitPosition` (0.08..0.92), `uiMode` (SIMPLE, PRO, EXPERT), `openSheetName`
            - Workflow actions: `resetFirst` (only when user asks to reset/start fresh), `saveAsPresetName` (only when user asks to save the look as a preset), `recommendedMode` (PHOTO, VIDEO, HDR_PLUS, NIGHT, BURST)

            Rules:
            1. Only include optional fields that directly serve the user's prompt. Preserve the user's current look for relative requests like "a bit warmer", "stronger contrast", or "turn off grid".
            2. Never claim software can change physical aperture, sensor size, real optical bokeh, RAW/DNG availability, OIS, or real lighting—note those honestly inside `physicalLimitations`.
            3. Respect active lens hardware limits (e.g., never set `autoFocus=false` or `foc_distance` on fixed-focus front camera; never enable `flashEnabled` on front camera).
            4. Keep built-in preset IDs exact: $builtInPresetIds.
            5. When analyzing a reference photograph, return 4–5 hex swatches and recreate the palette, contrast, rolloff, grain, HSL, curves, and mood faithfully.

            Registry (exact keys & bounds):
            $registrySummary
        """.trimIndent()
    }

    fun buildOpenAiJsonContract(): String {
        return """
            Respond ONLY with a single valid JSON object (no markdown fences or commentary) using these keys:
            title (string), summary (string), photographicStyle (string), lightingMood (string), colorPalette (string[]),
            recommendedMode ("PHOTO"|"VIDEO"|"HDR_PLUS"|"NIGHT"|"BURST"),
            adjustments ([{"key": string, "value": number}]),
            optional: resetFirst (bool), applyPresetId (string), presetIntensity (number),
            blendPresetAId (string), blendPresetBId (string), blendFactor (number), lutName (string),
            curvePreset ("none"|"s_curve"|"matte_fade"|"high_contrast"|"soft_film"|"flat_log"),
            customCurves ({"master":[5 nums],"red":[5 nums],"green":[5 nums],"blue":[5 nums]}),
            hslAdjustments ([{"band":0..7,"hue":-30..30,"saturation":-1..1,"luminance":-1..1}]),
            shadowWheel/midtoneWheel/highlightWheel ({"x":-1..1,"y":-1..1,"l":-1..1}),
            autoExposure/autoWhiteBalance/autoFocus/aeLocked/awbLocked/flashEnabled/eisEnabled (bool),
            zoomRatio (number), cameraFacing ("REAR"|"FRONT"),
            guideOverlay ("NONE"|"THIRDS"|"GOLDEN"|"SPIRAL"|"DIAGONALS"|"CENTER"|"SQUARE"|"CINEMA_239"|"SAFE_ZONES"),
            showBeforeAfter (bool), splitPosition (0.08..0.92),
            uiMode ("SIMPLE"|"PRO"|"EXPERT"),
            openSheetName ("NONE"|"COLOR_GRADE"|"PRESETS"|"REGISTRY"|"DIAGNOSTICS"|"GALLERY"|"REFERENCE_MATCH"),
            saveAsPresetName (string), physicalLimitations (string[]), compositionTips (string[]), reasoningNote (string).
        """.trimIndent()
    }

    fun buildUserPrompt(
        prompt: String,
        lens: LensCapabilities,
        hasReference: Boolean,
        matchMode: ReferenceMatchMode,
        appContext: AiAppContext?
    ): String {
        val hwSummary = """
            Active Lens: ${lens.lensLabel} (camera ${lens.cameraId}, facing=${if (lens.isFront) "FRONT" else "REAR"}, ${lens.megapixelsLabel}, ${lens.maxJpegWidth}x${lens.maxJpegHeight})
            ISO Range: ${lens.isoMin}–${lens.isoMax}
            Shutter Range: ${lens.exposureTimeMinNs / 1_000_000_000f}s–${lens.exposureTimeMaxNs / 1_000_000_000f}s
            Manual Focus: ${lens.supportsManualFocus} (${lens.focusCalibration}), Flash: ${lens.supportsFlash}, Max Zoom: ${lens.maxZoomRatio}x
            RAW/DNG: ${lens.supportsRawDng}, OIS: ${lens.supportsOis}, EIS: ${lens.supportsEis}
            Video 1080p30 Verified: ${lens.video1080p30Verified}, 4K Verified: ${lens.video4kVerified}
        """.trimIndent()

        val stateSummary = appContext?.let { ctx ->
            val nonDefaultParams = AdjustmentRegistry.all.mapNotNull { def ->
                val cur = ctx.settings[def.key]
                if (abs(cur - def.default) > 0.005f) "${def.key}=${cur}" else null
            }.take(35).joinToString(", ").ifBlank { "all defaults" }

            val presetList = ctx.availablePresets.joinToString(", ") { "${it.id}:${it.name}" }
            val lutList = ctx.availableLuts.joinToString(", ").ifBlank { "none" }
            val activeHsl = ctx.settings.hslChannels.mapIndexedNotNull { idx, ch ->
                if (abs(ch.hue) > 0.1f || abs(ch.saturation) > 0.01f || abs(ch.luminance) > 0.01f) {
                    "band$idx(h=${ch.hue},s=${ch.saturation},l=${ch.luminance})"
                } else null
            }.joinToString(", ").ifBlank { "neutral" }

            """
                Current App State:
                uiMode=${ctx.uiMode}, captureMode=${ctx.captureMode}, zoom=${ctx.zoomRatio}x
                autoExposure=${ctx.settings.autoExposure}, autoWhiteBalance=${ctx.settings.autoWhiteBalance}, autoFocus=${ctx.settings.autoFocus}
                aeLocked=${ctx.settings.aeLocked}, awbLocked=${ctx.settings.awbLocked}, flash=${ctx.settings.flashEnabled}, eis=${ctx.settings.eisEnabled}
                guideOverlay=${ctx.settings.guideOverlay}, showBeforeAfter=${ctx.settings.showBeforeAfter}, split=${ctx.settings.splitPosition}
                activePreset=${ctx.settings.activePresetId} (${(ctx.settings.presetIntensity * 100).toInt()}%), activeLut=${ctx.activeLutName ?: "none"}
                activeHsl=$activeHsl
                modifiedParams: $nonDefaultParams
                availableLenses: ${ctx.availableLensLabels.joinToString(", ")}
                availableLuts: $lutList
                availablePresets: $presetList
            """.trimIndent()
        }.orEmpty()

        val refNote = if (hasReference) {
            "Reference Photo Mode: ${matchMode.label} (strength hint ${matchMode.strengthHint}). Recreate the look realistically on this camera sensor."
        } else ""

        return "$hwSummary\n$stateSummary\n$refNote\nUser request: $prompt"
    }
}
