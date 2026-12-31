package com.example

import com.example.ai.AiAppContext
import com.example.ai.AiRecipeSchema
import com.example.ai.RecipeValidator
import com.example.model.BuiltInPresets
import com.example.model.CameraSettings
import com.example.model.CaptureMode
import com.example.model.DeviceBaseline
import com.example.model.GuideOverlay
import com.example.model.ReferenceMatchMode
import com.example.model.UiMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OptikAiFullControlTest {

    @Test
    fun parseAndValidate_fullAppControlFields_applyAndEmitDiffs() {
        val rawJson = """
            ```json
            {
              "title": "Moody Tokyo Setup",
              "summary": "Full app reconfiguration for neon rain street shooting.",
              "photographicStyle": "Tokyo Night",
              "lightingMood": "Cool neon contrast",
              "colorPalette": ["#0D1B2A", "#1B263B", "#00E5FF"],
              "resetFirst": true,
              "applyPresetId": "Tokyo Night",
              "presetIntensity": 0.9,
              "lutName": "Teal Orange",
              "curvePreset": "s_curve",
              "customCurves": {
                "master": [0.02, 0.22, 0.50, 0.78, 0.98],
                "red": [0.0, 0.24, 0.51, 0.79, 1.0],
                "green": [0.0, 0.25, 0.50, 0.75, 1.0],
                "blue": [0.04, 0.28, 0.52, 0.77, 0.99]
              },
              "hslAdjustments": [
                { "band": 0, "hue": -8, "saturation": 0.25, "luminance": -0.1 },
                { "band": 4, "hue": 12, "saturation": 0.45, "luminance": 0.15 }
              ],
              "shadowWheel": { "x": -0.25, "y": 0.15, "l": -0.05 },
              "midtoneWheel": { "x": 0.05, "y": 0.0, "l": 0.0 },
              "highlightWheel": { "x": 0.2, "y": -0.1, "l": 0.08 },
              "autoExposure": false,
              "autoWhiteBalance": false,
              "autoFocus": false,
              "aeLocked": true,
              "awbLocked": true,
              "flashEnabled": true,
              "eisEnabled": true,
              "zoomRatio": 2.5,
              "cameraFacing": "REAR",
              "guideOverlay": "CINEMA_239",
              "showBeforeAfter": true,
              "splitPosition": 0.42,
              "uiMode": "EXPERT",
              "openSheetName": "COLOR_GRADE",
              "saveAsPresetName": "Neon Rain Pro",
              "recommendedMode": "NIGHT",
              "adjustments": [
                { "key": "tone_contrast", "value": 0.35 },
                { "key": "wb_kelvin", "value": 4200 },
                { "key": "vid_resolution", "value": 2 }
              ]
            }
            ```
        """.trimIndent()

        val parsed = RecipeValidator.parseRecipeJson(rawJson)
        val (validated, updated) = RecipeValidator.validateAndDiff(
            rawRecipe = parsed,
            currentSettings = CameraSettings(guideOverlay = GuideOverlay.THIRDS).withParam("tone_saturation", 0.5f),
            lens = DeviceBaseline.rearCamera0,
            availablePresets = BuiltInPresets.all
        )

        assertTrue(validated.resetFirst)
        assertEquals("Teal Orange", updated.activeLutName)
        assertEquals(0.02f, updated.curves.master[0], 0.001f)
        assertEquals(0.04f, updated.curves.blue[0], 0.001f)
        assertEquals(-8f, updated.hslChannels[0].hue, 0.01f)
        assertEquals(0.45f, updated.hslChannels[4].saturation, 0.01f)
        assertEquals(-0.25f, updated.shadowWheel.x, 0.001f)
        assertEquals(0.2f, updated.highlightWheel.x, 0.001f)
        assertFalse(updated.autoExposure)
        assertFalse(updated.autoWhiteBalance)
        assertFalse(updated.autoFocus)
        assertTrue(updated.aeLocked)
        assertTrue(updated.awbLocked)
        assertTrue(updated.flashEnabled)
        assertTrue(updated.eisEnabled)
        assertEquals(2.5f, validated.zoomRatio ?: 0f, 0.01f)
        assertEquals("REAR", validated.cameraFacing)
        assertEquals(GuideOverlay.CINEMA_239, updated.guideOverlay)
        assertTrue(updated.showBeforeAfter)
        assertEquals(0.42f, updated.splitPosition, 0.001f)
        assertEquals(UiMode.EXPERT, validated.uiMode)
        assertEquals("COLOR_GRADE", validated.openSheetName)
        assertEquals("Neon Rain Pro", validated.saveAsPresetName)
        assertEquals(CaptureMode.NIGHT, validated.recommendedMode)
        assertEquals(0.35f, updated["tone_contrast"], 0.001f)
        assertEquals(4200f, updated["wb_kelvin"], 1f)
        // Unverified 4K must stay clamped to 1080p (1f) on KL5 baseline
        assertEquals(1f, updated["vid_resolution"], 0.001f)
        assertTrue(validated.changes.size >= 15)
        assertTrue(validated.physicalLimitations.any { it.contains("4K") })
    }

    @Test
    fun parseAndValidate_presetBlendAndLutClear_workCorrectly() {
        val rawJson = """
            {
              "title": "Warm Moody Mix",
              "summary": "Blend Warm Film and Moody presets, clear LUT.",
              "blendPresetAId": "Warm Film",
              "blendPresetBId": "Moody",
              "blendFactor": 0.6,
              "lutName": "none"
            }
        """.trimIndent()

        val parsed = RecipeValidator.parseRecipeJson(rawJson)
        val initial = CameraSettings(activeLutName = "Fuji Eterna")
        val (validated, updated) = RecipeValidator.validateAndDiff(
            rawRecipe = parsed,
            currentSettings = initial,
            lens = DeviceBaseline.rearCamera0,
            availablePresets = BuiltInPresets.all
        )

        assertTrue(updated.activePresetId.contains("+"))
        assertNull(updated.activeLutName)
        assertTrue(validated.changes.any { it.key == "preset_blend" })
        assertTrue(validated.changes.any { it.key == "lut" && it.newValue == "None" })
    }

    @Test
    fun validateAndDiff_frontCamera_blocksManualFocusFlashAndClampsZoom() {
        val rawJson = """
            {
              "title": "Selfie Test",
              "summary": "Checks hardware capability guards on fixed-focus front camera.",
              "autoFocus": false,
              "flashEnabled": true,
              "zoomRatio": 99.0,
              "cameraFacing": "SELFIE",
              "splitPosition": 0.01,
              "guideOverlay": "GOLDEN"
            }
        """.trimIndent()

        val parsed = RecipeValidator.parseRecipeJson(rawJson)
        val (validated, updated) = RecipeValidator.validateAndDiff(
            rawRecipe = parsed,
            currentSettings = CameraSettings(),
            lens = DeviceBaseline.frontCamera1
        )

        assertEquals("FRONT", validated.cameraFacing)
        assertTrue("Fixed-focus front camera must force autoFocus = true", updated.autoFocus)
        assertFalse("Front camera without LED must force flashEnabled = false", updated.flashEnabled)
        assertEquals(DeviceBaseline.frontCamera1.maxZoomRatio, validated.zoomRatio ?: 0f, 0.01f)
        assertEquals(0.08f, updated.splitPosition, 0.001f)
        assertEquals(GuideOverlay.GOLDEN, updated.guideOverlay)
        assertTrue(validated.physicalLimitations.any { it.contains("fixed-focus") })
        assertTrue(validated.physicalLimitations.any { it.contains("LED") })
    }

    @Test
    fun buildUserPrompt_includesLiveAppContextPresetsAndLuts() {
        val ctx = AiAppContext(
            settings = CameraSettings(
                autoExposure = false,
                guideOverlay = GuideOverlay.THIRDS,
                activeLutName = "Kodak 2383"
            ).withParam("wb_kelvin", 4800f),
            uiMode = UiMode.PRO,
            captureMode = CaptureMode.PHOTO,
            zoomRatio = 1.5f,
            activeLutName = "Kodak 2383",
            availableLuts = listOf("Kodak 2383", "Teal Orange"),
            availablePresets = BuiltInPresets.all,
            availableLensLabels = listOf(DeviceBaseline.rearCamera0.lensLabel, DeviceBaseline.frontCamera1.lensLabel)
        )

        val prompt = AiRecipeSchema.buildUserPrompt(
            prompt = "Make it warmer and switch to golden spiral",
            lens = DeviceBaseline.rearCamera0,
            hasReference = false,
            matchMode = ReferenceMatchMode.MATCH_CLOSELY,
            appContext = ctx
        )

        assertNotNull(prompt)
        assertTrue(prompt.contains("Current App State:"))
        assertTrue(prompt.contains("Kodak 2383"))
        assertTrue(prompt.contains("Teal Orange"))
        assertTrue(prompt.contains("Tokyo Night"))
        assertTrue(prompt.contains("THIRDS"))
        assertTrue(prompt.contains("Make it warmer and switch to golden spiral"))
    }
}
