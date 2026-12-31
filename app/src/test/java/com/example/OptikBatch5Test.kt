package com.example

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.example.gl.ColorGradingShaders
import com.example.gl.StillGradingProcessor
import com.example.model.AdjustmentRegistry
import com.example.model.CameraSettings
import com.example.ui.viewmodel.CameraViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OptikBatch5Test {

    private val expectedKeys = listOf(
        "col_bw_filter",
        "col_density",
        "fx_vhs_bleed",
        "fx_halftone",
        "fx_crosshatch",
        "fx_prism_split",
        "fx_oil_paint",
        "fx_emboss",
        "fx_tritone",
        "fx_raindrop",
        "mon_zebra_skin",
        "mon_grid_color",
        "mon_grid_opacity"
    )

    @Test
    fun allBatch5RegistryKeysExistWithValidRanges() {
        for (key in expectedKeys) {
            val def = requireNotNull(AdjustmentRegistry.byKey(key)) { "Missing key: $key" }
            assertTrue("min >= max for $key", def.min < def.max)
            assertTrue("default out of range for $key", def.default in def.min..def.max)
            assertTrue("blank label for $key", def.label.isNotBlank())
        }
    }

    @Test
    fun allBatch5UniformsPresentInFragmentShader() {
        val frag = ColorGradingShaders.FRAGMENT_SHADER
        val uniforms = listOf(
            "uBwFilter",
            "uColorDensity",
            "uVhsBleed",
            "uHalftone",
            "uCrosshatch",
            "uPrismSplit",
            "uOilPaint",
            "uEmboss",
            "uTritone",
            "uRaindrop",
            "uZebraSkin"
        )
        for (u in uniforms) {
            assertTrue("Missing uniform $u in FRAGMENT_SHADER", frag.contains("uniform ") && frag.contains(u))
        }
    }

    @Test
    fun stillProcessorAppliesBwGlassFilterAndDensityAndStylizations() {
        val src = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888).apply {
            for (y in 0 until 16) {
                for (x in 0 until 16) {
                    val col = if (x < 8) Color.rgb(220, 60, 40) else Color.rgb(40, 80, 220)
                    setPixel(x, y, col)
                }
            }
        }

        // Red vs Blue glass filter should produce clearly different B&W brightness on red pixel
        val redFilter = StillGradingProcessor.applyGrading(
            src,
            CameraSettings().withParam("col_mono_mix", 1f).withParam("col_bw_filter", 1f)
        )
        val blueFilter = StillGradingProcessor.applyGrading(
            src,
            CameraSettings().withParam("col_mono_mix", 1f).withParam("col_bw_filter", 5f)
        )
        val redLumUnderRed = Color.red(redFilter.getPixel(2, 2))
        val redLumUnderBlue = Color.red(blueFilter.getPixel(2, 2))
        assertTrue("Red filter should render red brighter than blue filter ($redLumUnderRed vs $redLumUnderBlue)", redLumUnderRed > redLumUnderBlue + 80)

        // Subtractive color density should deepen saturated pixels
        val baseOut = StillGradingProcessor.applyGrading(src, CameraSettings())
        val denseOut = StillGradingProcessor.applyGrading(src, CameraSettings().withParam("col_density", 0.9f))
        assertTrue(Color.red(denseOut.getPixel(2, 2)) < Color.red(baseOut.getPixel(2, 2)))

        // Tritone, Halftone, and Crosshatch should visibly transform output
        val triOut = StillGradingProcessor.applyGrading(src, CameraSettings().withParam("fx_tritone", 1f))
        val halfOut = StillGradingProcessor.applyGrading(src, CameraSettings().withParam("fx_halftone", 1f))
        val hatchOut = StillGradingProcessor.applyGrading(src, CameraSettings().withParam("fx_crosshatch", 1f))
        assertNotEquals(baseOut.getPixel(2, 2), triOut.getPixel(2, 2))
        assertNotEquals(baseOut.getPixel(10, 10), halfOut.getPixel(10, 10))
        assertNotEquals(baseOut.getPixel(12, 12), hatchOut.getPixel(12, 12))
    }

    @Test
    fun grayCardWhiteBalanceLocksManualWbAndSupportsUndo() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = CameraViewModel(app)
        assertFalse(vm.uiState.value.grayCardWbMode)

        vm.toggleGrayCardWbMode()
        assertTrue(vm.uiState.value.grayCardWbMode)

        vm.applySampledWhiteBalance(kelvin = 4200f, tint = -0.15f, rGain = 1.25f, bGain = 1.85f)
        val after = vm.uiState.value
        assertFalse(after.grayCardWbMode)
        assertFalse(after.settings.autoWhiteBalance)
        assertEquals(4200f, after.settings["wb_kelvin"], 1f)
        assertEquals(-0.15f, after.settings["wb_tint"], 0.01f)
        assertEquals(1.25f, after.settings["wb_gain_r"], 0.01f)
        assertEquals(1.0f, after.settings["wb_gain_g"], 0.01f)
        assertEquals(1.85f, after.settings["wb_gain_b"], 0.01f)
        assertTrue(after.canUndo)

        vm.undo()
        assertTrue(vm.uiState.value.settings.autoWhiteBalance)
    }
}
