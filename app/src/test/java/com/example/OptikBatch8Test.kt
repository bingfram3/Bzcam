package com.example

import android.graphics.Color
import com.example.camera.RawCapturedFrame
import com.example.gl.CameraGlSurfaceView
import com.example.gl.ColorGradingShaders
import com.example.model.AdjustmentRegistry
import com.example.model.CameraSettings
import com.example.model.DeviceBaseline
import com.example.processing.ComputationalPhotoPipeline
import com.example.ui.viewmodel.CameraViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OptikBatch8Test {

    @Test
    fun batch8RegistryKeysAndShadersAreCompleteWithBalancedBraces() {
        val keys = listOf(
            "exp_priority_mode",
            "wb_auto_gray_world",
            "col_cct_override",
            "fx_echo_trail",
            "fx_live_bulb",
            "cmp_lucky_shot",
            "mon_aeb_preview",
            "mon_glare_warn",
            "mon_panorama_guide",
            "mon_spiral_orient",
            "mon_pitch_level"
        )
        for (k in keys) {
            assertNotNull("Missing Batch 8 registry key $k", AdjustmentRegistry.byKey(k))
        }

        val frag = ColorGradingShaders.FRAGMENT_SHADER
        for (u in listOf("uGrayWorld", "uGrayWorldGains", "uAutoDistortK1", "uAebPreview", "uGlareWarn")) {
            assertTrue("Missing GLSL uniform $u", frag.contains(u))
        }
        assertEquals(
            "Unbalanced braces in FRAGMENT_SHADER",
            frag.count { it == '{' },
            frag.count { it == '}' }
        )

        val tempFrag = ColorGradingShaders.TEMPORAL_BLEND_FRAGMENT_SHADER
        for (u in listOf("uCurrentTex", "uHistoryTex", "uEchoAmount", "uBulbAmount", "uCopyOnly")) {
            assertTrue("Missing temporal uniform $u", tempFrag.contains(u))
        }
        assertEquals(
            "Unbalanced braces in TEMPORAL_BLEND_FRAGMENT_SHADER",
            tempFrag.count { it == '{' },
            tempFrag.count { it == '}' }
        )
    }

    @Test
    fun grayWorldColorConstancyBalancesWarmCastAndGuardsLowLight() {
        val (rG, gG, bG) = CameraGlSurfaceView.computeGrayWorldGains(rAvg = 180f, gAvg = 140f, bAvg = 100f)
        assertTrue("Warm red channel should be attenuated (<1), got $rG", rG < 0.9f)
        assertTrue("Cool blue channel should be boosted (>1), got $bG", bG > 1.15f)
        assertEquals(1.0f, gG, 0.05f)

        val dark = CameraGlSurfaceView.computeGrayWorldGains(4f, 3f, 2f)
        assertEquals(Triple(1f, 1f, 1f), dark)
    }

    @Test
    fun exposurePriorityCalculatesMatchingIsoAndShutterWithinHardwareLimits() {
        val rear = DeviceBaseline.rearCamera0
        // Live scene: ISO 400 @ 1/60s -> product ≈ 6.67. User locks Shutter Priority at 1/120s -> ISO ≈ 800
        val sPri = CameraViewModel.computeExposurePriorityUpdate(
            mode = 1,
            liveIso = 400,
            liveShutterNs = 16_666_667L,
            lockedIso = 200f,
            lockedShutterSec = 1f / 120f,
            lens = rear
        )
        assertNotNull(sPri)
        assertEquals("exp_iso", sPri!!.first)
        assertTrue("Expected ISO near 800, got ${sPri.second}", sPri.second in 760f..840f)

        // ISO Priority: user locks ISO 200 -> shutter should double to ~1/30s
        val isoPri = CameraViewModel.computeExposurePriorityUpdate(
            mode = 2,
            liveIso = 400,
            liveShutterNs = 16_666_667L,
            lockedIso = 200f,
            lockedShutterSec = 1f / 60f,
            lens = rear
        )
        assertNotNull(isoPri)
        assertEquals("exp_shutter_sec", isoPri!!.first)
        assertTrue("Expected shutter near 0.033s, got ${isoPri.second}", isoPri.second in 0.030f..0.037f)
    }

    @Test
    fun luckyShotPicksSharpestBurstFrameViaLaplacianVariance() {
        val w = 32
        val h = 32
        val blurry = IntArray(w * h) { Color.rgb(120, 120, 120) }
        val sharp = IntArray(w * h) { idx ->
            val x = idx % w
            val y = idx / w
            if ((x + y) % 2 == 0) Color.rgb(240, 240, 240) else Color.rgb(20, 20, 20)
        }
        val blurScore = ComputationalPhotoPipeline.computeSharpnessScore(blurry, w, h)
        val sharpScore = ComputationalPhotoPipeline.computeSharpnessScore(sharp, w, h)
        assertTrue("Sharp frame ($sharpScore) must exceed blurry frame ($blurScore)", sharpScore > blurScore + 1000f)

        val f0 = RawCapturedFrame(
            width = w, height = h, argbPixels = blurry, rotationDegrees = 0,
            iso = 200, shutterNs = 16_666_667L, avgLuma = 0.47f, isYuvSource = true
        )
        val f1 = RawCapturedFrame(
            width = w, height = h, argbPixels = sharp, rotationDegrees = 0,
            iso = 200, shutterNs = 16_666_667L, avgLuma = 0.51f, isYuvSource = true
        )
        val res = ComputationalPhotoPipeline.processBurst(
            frames = listOf(f0, f1),
            settings = CameraSettings().withParam("cmp_lucky_shot", 1f),
            isHdrBracket = false
        )
        assertTrue("Expected summary to mention Lucky Shot #2, got '${res.summary}'", res.summary.contains("Lucky Shot #2"))
    }
}
