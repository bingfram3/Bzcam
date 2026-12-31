package com.example

import com.example.camera.CameraXEngine
import com.example.camera.RawCapturedFrame
import com.example.diagnostics.DiagnosticsMonitor
import com.example.gl.StillGradingProcessor
import com.example.gl.StillSpatialEffects
import com.example.model.AdjustmentRegistry
import com.example.model.CameraSettings
import com.example.model.LutProfile
import com.example.model.PerformanceProfile
import com.example.model.PerformanceTelemetry
import com.example.processing.ComputationalPhotoPipeline
import com.example.processing.ImageQualityEnhancer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OptikQualityPipelineTest {

    @Test
    fun registry_supports12FrameStacksAndMaxQualityOverride() {
        val stackDef = AdjustmentRegistry.byKey("cmp_stack_frames")
        val overrideDef = AdjustmentRegistry.byKey("cmp_max_quality_override")
        assertTrue(stackDef != null && stackDef.max >= 12f)
        assertTrue(overrideDef != null && overrideDef.default == 0f)
    }

    @Test
    fun safeBurstFrames_honorsMaxQualityOverrideEvenWhenThermalSafe() {
        val monitor = DiagnosticsMonitor(RuntimeEnvironment.getApplication())
        val hotTelemetry = PerformanceTelemetry(
            activeProfile = PerformanceProfile.THERMAL_SAFE,
            isThermalThrottled = true
        )
        assertEquals(2, monitor.safeBurstFrames(12, hotTelemetry, maxQualityOverride = false))
        assertEquals(12, monitor.safeBurstFrames(12, hotTelemetry, maxQualityOverride = true))
        assertEquals(12, monitor.safeBurstFrames(20, hotTelemetry, maxQualityOverride = true))
    }

    @Test
    fun bracketOffsetEv_evenlySpansFullRange() {
        assertEquals(-1.0f, CameraXEngine.computeBracketOffsetEv(0, 5, 2.0f), 0.001f)
        assertEquals(-0.5f, CameraXEngine.computeBracketOffsetEv(1, 5, 2.0f), 0.001f)
        assertEquals(0.0f, CameraXEngine.computeBracketOffsetEv(2, 5, 2.0f), 0.001f)
        assertEquals(0.5f, CameraXEngine.computeBracketOffsetEv(3, 5, 2.0f), 0.001f)
        assertEquals(1.0f, CameraXEngine.computeBracketOffsetEv(4, 5, 2.0f), 0.001f)
    }

    @Test
    fun mertensPyramidHdr_preservesHighlightAndLiftsShadow() {
        val w = 48
        val h = 32
        // Dark frame keeps sky (right half) well exposed, foreground (left half) crushed
        val dark = IntArray(w * h) { i ->
            val x = i % w
            val v = if (x >= w / 2) 150 else 10
            (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }
        // Bright frame blows out sky (right half), lifts foreground (left half) cleanly
        val bright = IntArray(w * h) { i ->
            val x = i % w
            val v = if (x >= w / 2) 254 else 135
            (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }
        val frames = listOf(
            RawCapturedFrame(w, h, dark, 0, 100, 2_000_000L, 0.31f, true),
            RawCapturedFrame(w, h, bright, 0, 100, 16_000_000L, 0.76f, true)
        )
        val fused = ImageQualityEnhancer.fuseHdrMertensPyramid(frames, w, h, 0.9f, 0.6f)
        val leftVal = (fused[(h / 2) * w + 6] ushr 16) and 0xFF
        val rightVal = (fused[(h / 2) * w + w - 6] ushr 16) and 0xFF
        assertTrue("Left shadow should be lifted well above 10, got $leftVal", leftVal > 80)
        assertTrue("Right highlight should stay below blown 254, got $rightVal", rightVal < 230)
    }

    @Test
    fun enhancer_removesIsolatedHotPixelAndSmoothsFlatShadow() {
        val w = 32
        val h = 32
        val pixels = IntArray(w * h) { i ->
            val x = i % w
            val y = i / w
            // Checker noise in dark patch around 28..42
            val v = if ((x + y) % 2 == 0) 24 else 44
            (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }
        val hotIdx = 16 * w + 16
        pixels[hotIdx] = (0xFF shl 24) or (255 shl 16) or (255 shl 8) or 255

        val settings = CameraSettings().withParam("noi_hot_pixel", 0.9f)
            .withParam("noi_luma_nr", 0.85f)
            .withParam("noi_shadow_denoise", 0.8f)
            .withParam("det_sharpen", 0f)
            .withParam("det_micro_contrast", 0f)
            .withParam("cmp_tone_map", 0f)
            .withParam("det_local_contrast", 0f)
            .withParam("cmp_subject_pop", 0f)

        val out = ImageQualityEnhancer.enhanceImage(pixels, w, h, settings)
        val hotAfter = (out[hotIdx] ushr 16) and 0xFF
        assertTrue("Isolated hot pixel should be suppressed (< 90), got $hotAfter", hotAfter < 90)
        val a = (out[8 * w + 8] ushr 16) and 0xFF
        val b = (out[8 * w + 9] ushr 16) and 0xFF
        assertTrue("Flat dark noise delta should shrink (< 20), got ${abs(a - b)}", abs(a - b) < 20)
    }

    @Test
    fun subPixelAlignment_andSuperResStack_executeCleanly() {
        val w = 64
        val h = 64
        val ref = IntArray(w * h) { i ->
            val x = i % w; val y = i / w
            val v = if (x in 22..42 && y in 22..42) 220 else 30
            (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }
        val shifted = IntArray(w * h) { i ->
            val x = i % w; val y = i / w
            // Feature moved +2 px right, +1 px down
            val v = if (x in 24..44 && y in 23..43) 220 else 30
            (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }
        val (dx, dy) = ComputationalPhotoPipeline.estimateSubPixelShift(ref, shifted, w, h, 6)
        assertTrue("Expected dx near +2, got $dx", abs(dx - 2f) < 0.75f)
        assertTrue("Expected dy near +1, got $dy", abs(dy - 1f) < 0.75f)

        val frames = listOf(
            RawCapturedFrame(w, h, ref, 0, 200, 10_000_000L, 0.25f, true),
            RawCapturedFrame(w, h, shifted, 0, 200, 10_000_000L, 0.25f, true),
            RawCapturedFrame(w, h, ref.copyOf(), 0, 200, 10_000_000L, 0.25f, true)
        )
        val settings = CameraSettings().withParam("cmp_super_res", 0.8f)
        val result = ComputationalPhotoPipeline.processBurst(frames, settings, isHdrBracket = false)
        assertTrue("Summary should mention Super-Res: ${result.summary}", result.summary.contains("Super-Res"))
        assertEquals(w, result.mergedBitmap.width)
    }

    @Test
    fun trilinearLut3D_interpolatesSmoothlyMidCell() {
        // 2x2x2 identity cube
        val data = FloatArray(2 * 2 * 2 * 3)
        for (b in 0..1) for (g in 0..1) for (r in 0..1) {
            val base = ((b * 2 + g) * 2 + r) * 3
            data[base] = r.toFloat()
            data[base + 1] = g.toFloat()
            data[base + 2] = b.toFloat()
        }
        val lut = LutProfile(name = "Identity", size = 2, data = data)
        val (ro, go, bo) = StillGradingProcessor.sampleLut3D(lut, 0.25f, 0.5f, 0.75f)
        assertEquals(0.25f, ro, 0.001f)
        assertEquals(0.50f, go, 0.001f)
        assertEquals(0.75f, bo, 0.001f)
    }

    @Test
    fun stillSpatialEffects_addsWarmHalationHaloAroundSpecularSpot() {
        val w = 32
        val h = 32
        val pixels = IntArray(w * h) { (0xFF shl 24) or (20 shl 16) or (20 shl 8) or 25 }
        for (y in 14..17) for (x in 14..17) {
            pixels[y * w + x] = (0xFF shl 24) or (255 shl 16) or (255 shl 8) or 255
        }
        val settings = CameraSettings().withParam("fx_halation", 0.9f)
        StillSpatialEffects.applySpatialEffects(pixels, w, h, settings)
        val near = pixels[16 * w + 20]
        val r = (near ushr 16) and 0xFF
        val b = near and 0xFF
        assertTrue("Halation should warm red channel ($r) above blue ($b)", r > b + 10)
    }

    @Test
    fun previewFitScale_preservesFullHorizontalFovOnTallScreen() {
        // KL5 screen is 720x1600 (0.45) and 3:4 portrait sensor buffer has aspect 0.75
        val (fitX, fitY) = com.example.gl.CameraGlSurfaceView.computeFitScaleForAspect(720, 1600, 0.75f)
        assertEquals("Horizontal FOV must not crop (fitX == 1f)", 1.0f, fitX, 0.001f)
        assertEquals("Vertical scale should letterbox 0.45 / 0.75 = 0.60", 0.60f, fitY, 0.01f)
    }

    @Test
    fun enhancer_preservesCrispDetailsForHalJpegStills() {
        val w = 32
        val h = 32
        val pixels = IntArray(w * h) { i ->
            val x = i % w
            val y = i / w
            // Subtle texture delta around midtones (delta = 26)
            val v = if ((x + y) % 2 == 0) 110 else 136
            (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }
        val settings = CameraSettings() // natural defaults: noi_luma_nr = 0.10f
        val out = ImageQualityEnhancer.enhanceImage(pixels, w, h, settings, isYuvSource = false)
        val a = (out[8 * w + 8] ushr 16) and 0xFF
        val b = (out[8 * w + 9] ushr 16) and 0xFF
        assertTrue("Clean HAL still texture should not be smeared away (delta >= 18), got ${abs(a - b)}", abs(a - b) >= 18)
    }

    @Test
    fun blurrySecondaryFrame_isRejectedDuringMultiFrameStack() {
        val w = 32
        val h = 32
        val sharp = IntArray(w * h) { idx ->
            val x = idx % w
            val y = idx / w
            val v = if ((x + y) % 2 == 0) 240 else 20
            (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }
        val blurryUniform = IntArray(w * h) { (0xFF shl 24) or (130 shl 16) or (130 shl 8) or 130 }
        val fSharp = RawCapturedFrame(w, h, sharp, 0, 200, 10_000_000L, 0.51f, true)
        val fBlur = RawCapturedFrame(w, h, blurryUniform, 0, 200, 10_000_000L, 0.51f, true)
        val settings = CameraSettings()
            .withParam("cmp_lucky_shot", 1f)
            .withParam("noi_luma_nr", 0f)
            .withParam("noi_chroma_nr", 0f)
            .withParam("noi_shadow_denoise", 0f)
            .withParam("cmp_tone_map", 0f)
            .withParam("det_local_contrast", 0f)
            .withParam("cmp_subject_pop", 0f)
            .withParam("det_sharpen", 0f)
            .withParam("det_micro_contrast", 0f)

        val result = ComputationalPhotoPipeline.processBurst(listOf(fSharp, fBlur), settings, isHdrBracket = false)
        val pxA = (result.mergedBitmap.getPixel(8, 8) ushr 16) and 0xFF
        val pxB = (result.mergedBitmap.getPixel(9, 8) ushr 16) and 0xFF
        assertTrue("Sharp high-contrast checkerboard should not be washed out by blurry frame (delta=${abs(pxA - pxB)})", abs(pxA - pxB) >= 200)
    }

    @Test
    fun downsampleForPreview_capsLargeBitmapsMemorySafely() {
        val huge = android.graphics.Bitmap.createBitmap(4064, 3048, android.graphics.Bitmap.Config.ARGB_8888)
        val preview = com.example.ui.viewmodel.CameraViewModel.downsampleForPreview(huge, 1440)
        assertEquals(1440, preview.width)
        assertEquals(1080, preview.height)
        huge.recycle()
        preview.recycle()
    }
}
