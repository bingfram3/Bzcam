package com.example

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.example.gl.CameraGlSurfaceView
import com.example.gl.ColorGradingShaders
import com.example.gl.StillGradingProcessor
import com.example.model.AdjustmentRegistry
import com.example.model.CameraSettings
import com.example.model.HistogramData
import com.example.ui.viewmodel.CameraViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OptikBatch7Test {

    @Test
    fun batch7RegistryKeysAndGlslUniformsPresentWithBalancedBraces() {
        val keys = listOf(
            "col_sky_boost",
            "col_foliage_boost",
            "fx_swirly_bokeh",
            "fx_vignette_round",
            "mon_doc_edge",
            "mon_flicker_warn"
        )
        for (key in keys) {
            assertTrue("Missing registry key $key", AdjustmentRegistry.byKey(key) != null)
        }
        assertEquals(1f, requireNotNull(AdjustmentRegistry.byKey("mon_flicker_warn")).default, 0.001f)
        assertEquals(0f, requireNotNull(AdjustmentRegistry.byKey("mon_doc_edge")).default, 0.001f)

        val frag = ColorGradingShaders.FRAGMENT_SHADER
        val uniforms = listOf("uSkyBoost", "uFoliageBoost", "uSwirlyBokeh", "uVignetteRound", "uDocEdge")
        for (u in uniforms) {
            assertTrue("Missing GLSL uniform $u", frag.contains(u))
        }
        val opens = frag.count { it == '{' }
        val closes = frag.count { it == '}' }
        assertEquals("Unbalanced braces in FRAGMENT_SHADER ($opens open vs $closes close)", opens, closes)
    }

    @Test
    fun flickerScoreDetectsBandingAndIgnoresFlatOrLinearGradients() {
        val n = 48
        val flat = FloatArray(n) { 0.5f }
        assertTrue("Flat frame should have near-zero flicker", CameraGlSurfaceView.computeFlickerScore(flat) < 0.05f)

        val gradient = FloatArray(n) { i -> 0.15f + 0.70f * (i.toFloat() / (n - 1)) }
        assertTrue(
            "Linear sky-to-ground gradient should not trigger flicker (${CameraGlSurfaceView.computeFlickerScore(gradient)})",
            CameraGlSurfaceView.computeFlickerScore(gradient) < 0.10f
        )

        // 7-cycle horizontal AC rolling-shutter banding over a tilted background
        val banded = FloatArray(n) { i ->
            val bg = 0.45f + 0.15f * (i.toFloat() / (n - 1))
            val wave = 0.14f * sin(2.0 * PI * 7.0 * i / n).toFloat()
            (bg + wave).coerceIn(0f, 1f)
        }
        val score = CameraGlSurfaceView.computeFlickerScore(banded)
        assertTrue("Expected high flicker score >= 0.42 for 7-cycle banding, got $score", score >= 0.42f)

        // Confirm HistogramData equality includes flickerScore
        val h1 = HistogramData(flickerScore = 0.1f)
        val h2 = HistogramData(flickerScore = 0.8f)
        assertTrue(h1 != h2)
    }

    @Test
    fun skyBoostAndFoliageBoostProtectNeutralGrayAndEnhanceTargetHues() {
        val skyBmp = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(95, 165, 235))
        }
        val grayBmp = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(128, 128, 128))
        }
        val foliageBmp = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(75, 160, 65))
        }

        val skySettings = CameraSettings().withParam("col_sky_boost", 1.0f)
        val skyNeutral = StillGradingProcessor.applyGrading(skyBmp, CameraSettings()).getPixel(1, 1)
        val skyBoosted = StillGradingProcessor.applyGrading(skyBmp, skySettings).getPixel(1, 1)
        assertTrue(
            "Sky boost should deepen blue sky luminance (${Color.blue(skyBoosted)} vs ${Color.blue(skyNeutral)})",
            Color.blue(skyBoosted) < Color.blue(skyNeutral) && Color.red(skyBoosted) < Color.red(skyNeutral)
        )

        val grayBoosted = StillGradingProcessor.applyGrading(grayBmp, skySettings).getPixel(1, 1)
        assertTrue(
            "Sky boost must leave neutral gray untouched",
            abs(Color.red(grayBoosted) - 128) <= 1 &&
                abs(Color.green(grayBoosted) - 128) <= 1 &&
                abs(Color.blue(grayBoosted) - 128) <= 1
        )

        val folSettings = CameraSettings().withParam("col_foliage_boost", 1.0f)
        val folNeutral = StillGradingProcessor.applyGrading(foliageBmp, CameraSettings()).getPixel(1, 1)
        val folBoosted = StillGradingProcessor.applyGrading(foliageBmp, folSettings).getPixel(1, 1)
        assertTrue(
            "Foliage boost should brighten green vegetation (${Color.green(folBoosted)} vs ${Color.green(folNeutral)})",
            Color.green(folBoosted) > Color.green(folNeutral)
        )
    }

    @Test
    fun roundedVignetteDiffersFromCircularVignetteAtCorners() {
        val src = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(220, 220, 220))
        }
        val circ = StillGradingProcessor.applyGrading(
            src,
            CameraSettings().withParam("fx_vignette", -0.9f).withParam("fx_vignette_round", 0f)
        )
        val rect = StillGradingProcessor.applyGrading(
            src,
            CameraSettings().withParam("fx_vignette", -0.9f).withParam("fx_vignette_round", 1f)
        )
        // Mid-top edge is further along circular falloff vs rounded rect inset
        val circEdge = Color.red(circ.getPixel(32, 2))
        val rectEdge = Color.red(rect.getPixel(32, 2))
        val circCorner = Color.red(circ.getPixel(2, 2))
        val rectCorner = Color.red(rect.getPixel(2, 2))
        assertTrue(
            "Rounded vignette should alter corner/edge attenuation (edge $circEdge vs $rectEdge, corner $circCorner vs $rectCorner)",
            circCorner != rectCorner || circEdge != rectEdge
        )
    }

    @Test
    fun viewModelCyclesSelfTimerAndAntiBandingFrequency() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = CameraViewModel(app)

        assertEquals(0, vm.uiState.value.selfTimerSeconds)
        vm.cycleSelfTimer()
        assertEquals(3, vm.uiState.value.selfTimerSeconds)
        vm.cycleSelfTimer()
        assertEquals(10, vm.uiState.value.selfTimerSeconds)
        vm.cycleSelfTimer()
        assertEquals(0, vm.uiState.value.selfTimerSeconds)

        val initialFreq = vm.uiState.value.settings["exp_flicker_freq"].toInt()
        vm.cycleFlickerFreq()
        assertEquals((initialFreq + 1) % 3, vm.uiState.value.settings["exp_flicker_freq"].toInt())
        vm.cycleFlickerFreq()
        assertEquals((initialFreq + 2) % 3, vm.uiState.value.settings["exp_flicker_freq"].toInt())
        vm.cycleFlickerFreq()
        assertEquals(initialFreq, vm.uiState.value.settings["exp_flicker_freq"].toInt())
    }
}
