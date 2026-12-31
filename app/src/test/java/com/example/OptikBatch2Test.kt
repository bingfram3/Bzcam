package com.example

import android.graphics.Bitmap
import android.graphics.Color
import com.example.ai.RecipeValidator
import com.example.gl.ColorGradingShaders
import com.example.gl.StillGradingProcessor
import com.example.model.AdjustmentRegistry
import com.example.model.CameraSettings
import com.example.model.DeviceBaseline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OptikBatch2Test {

    private val batch2Keys = listOf(
        "fx_starburst", "fx_tilt_shift", "fx_radial_blur", "fx_kaleidoscope",
        "fx_mirror_mode", "fx_light_leak", "fx_crt_scanlines", "fx_pixelate",
        "fx_neon_edge", "fx_thermal", "fx_night_vision", "fx_distortion",
        "fx_glitch", "fx_duotone", "fx_posterize", "fx_solarize"
    )

    @Test
    fun registry_containsAllBatch2OpticalAndCreativeEffects() {
        batch2Keys.forEach { key ->
            val d = requireNotNull(AdjustmentRegistry.byKey(key)) { "Missing registry key $key" }
            assertTrue("$key default must be within min..max", d.default in d.min..d.max)
        }
    }

    @Test
    fun fragmentShader_declaresAllBatch2Uniforms() {
        val shader = ColorGradingShaders.FRAGMENT_SHADER
        val requiredUniforms = listOf(
            "uGlow", "uAnamorphicFlare", "uStarburst", "uTiltShift", "uRadialBlur",
            "uKaleidoscope", "uMirrorMode", "uLightLeak", "uCrtScanlines",
            "uPixelate", "uNeonEdge", "uThermal", "uNightVision",
            "uDistortion", "uGlitch", "uDuotone", "uPosterize", "uSolarize"
        )
        requiredUniforms.forEach { name ->
            assertTrue("Missing uniform $name in FRAGMENT_SHADER", shader.contains(" $name;"))
        }
    }

    @Test
    fun stillGradingProcessor_appliesThermalNightVisionDuotoneSolarizePosterize() {
        val src = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        for (y in 0 until 8) {
            for (x in 0 until 8) {
                src.setPixel(x, y, Color.rgb(x * 32, 120, y * 32))
            }
        }
        val basePixel = src.getPixel(6, 2)

        val thermalOut = StillGradingProcessor.applyGrading(src, CameraSettings().withParam("fx_thermal", 1f))
        assertNotEquals(basePixel, thermalOut.getPixel(6, 2))

        val nvOut = StillGradingProcessor.applyGrading(src, CameraSettings().withParam("fx_night_vision", 1f))
        val nvP = nvOut.getPixel(6, 2)
        assertTrue("Night vision must be green-dominant", Color.green(nvP) >= Color.red(nvP))

        val duoOut = StillGradingProcessor.applyGrading(src, CameraSettings().withParam("fx_duotone", 1f))
        assertNotEquals(basePixel, duoOut.getPixel(6, 2))

        val solOut = StillGradingProcessor.applyGrading(src, CameraSettings().withParam("fx_solarize", 1f))
        assertNotEquals(basePixel, solOut.getPixel(6, 2))

        val postOut = StillGradingProcessor.applyGrading(src, CameraSettings().withParam("fx_posterize", 1f))
        assertNotEquals(basePixel, postOut.getPixel(6, 2))
    }

    @Test
    fun aiValidator_parsesAndClampsBatch2Effects() {
        val raw = """
            {
              "title": "Cyber Thermal",
              "summary": "Thermal glitch look",
              "adjustments": [
                {"key": "fx_thermal", "value": 1.5},
                {"key": "fx_kaleidoscope", "value": 2},
                {"key": "fx_distortion", "value": -0.6},
                {"key": "fx_crt_scanlines", "value": 0.4}
              ]
            }
        """.trimIndent()
        val parsed = RecipeValidator.parseRecipeJson(raw)
        val (_, updated) = RecipeValidator.validateAndDiff(parsed, CameraSettings(), DeviceBaseline.rearCamera0)
        assertEquals(1f, updated["fx_thermal"], 0.001f)
        assertEquals(2f, updated["fx_kaleidoscope"], 0.001f)
        assertEquals(-0.6f, updated["fx_distortion"], 0.001f)
        assertEquals(0.4f, updated["fx_crt_scanlines"], 0.001f)
    }
}
