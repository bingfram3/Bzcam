package com.example

import android.graphics.Bitmap
import android.graphics.Color
import com.example.data.PresetQrCodec
import com.example.gl.ColorGradingShaders
import com.example.gl.StillGradingProcessor
import com.example.model.AdjustmentRegistry
import com.example.model.BuiltInPresets
import com.example.model.CameraSettings
import com.example.model.ColorWheelState
import com.example.model.CurveControlPoints
import com.example.model.DeviceBaseline
import com.example.model.HslChannel
import com.example.model.PresetItem
import com.example.ui.components.formatShutterAngle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OptikBatch6Test {

    @Test
    fun qrCodecRoundTripsCustomPresetThroughRealQrBitmap() {
        val hsl = MutableList(8) { HslChannel() }.also {
            it[1] = HslChannel(hue = -6f, saturation = 0.25f, luminance = 0.1f)
        }
        val preset = PresetItem(
            id = "test_qr",
            name = "Amber Noir",
            category = "Custom",
            description = "Warm shadows and green-to-red mix",
            isBuiltIn = false,
            accentHex = 0xFFF59E0B,
            settings = CameraSettings()
                .withParam("tone_contrast", 0.35f)
                .withParam("col_mix_rg", 0.40f)
                .withParam("fx_halftone", 0.20f)
                .copy(
                    shadowWheel = ColorWheelState(x = -0.15f, y = 0.10f, luminance = -0.05f),
                    curves = CurveControlPoints(
                        master = listOf(0.05f, 0.22f, 0.52f, 0.78f, 0.96f)
                    ),
                    hslChannels = hsl
                )
        )

        val compact = PresetQrCodec.encodeCompactString(preset)
        assertTrue(compact.startsWith(PresetQrCodec.PREFIX))

        val qrBmp = PresetQrCodec.generateQrBitmap(compact, 480)
        assertEquals(480, qrBmp.width)
        val decodedText = PresetQrCodec.decodeQrFromBitmap(qrBmp).getOrThrow()
        assertEquals(compact, decodedText)

        val decodedPreset = PresetQrCodec.decodeCompactString(decodedText).getOrThrow()
        assertEquals("Amber Noir", decodedPreset.name)
        assertEquals("Custom", decodedPreset.category)
        assertEquals(0.35f, decodedPreset.settings["tone_contrast"], 0.005f)
        assertEquals(0.40f, decodedPreset.settings["col_mix_rg"], 0.005f)
        assertEquals(0.20f, decodedPreset.settings["fx_halftone"], 0.005f)
        assertEquals(-0.15f, decodedPreset.settings.shadowWheel.x, 0.005f)
        assertEquals(0.22f, decodedPreset.settings.curves.master[1], 0.005f)
        assertEquals(-6f, decodedPreset.settings.hslChannels[1].hue, 0.01f)
    }

    @Test
    fun qrCompactEncodingIsSmallAndRejectsInvalidPrefix() {
        val film = BuiltInPresets.all.first { it.category == "Color Neg" }
        val compact = PresetQrCodec.encodeCompactString(film)
        assertTrue("Expected compact QR string < 1000 chars, got ${compact.length}", compact.length < 1000)
        assertTrue(PresetQrCodec.decodeCompactString("NOT_OPTIK:abc").isFailure)
    }

    @Test
    fun channelMixer3x3RegistryUniformsAndStillParity() {
        val keys = listOf("col_mix_rg", "col_mix_rb", "col_mix_gr", "col_mix_gb", "col_mix_br", "col_mix_bg")
        for (k in keys) {
            val def = requireNotNull(AdjustmentRegistry.byKey(k)) { "Missing $k" }
            assertEquals(-1f, def.min, 0.001f)
            assertEquals(1f, def.max, 0.001f)
            assertEquals(0f, def.default, 0.001f)
        }
        val frag = ColorGradingShaders.FRAGMENT_SHADER
        assertTrue(frag.contains("uHasChannelMix"))
        assertTrue(frag.contains("uMixRowR"))
        assertTrue(frag.contains("uMixRowG"))
        assertTrue(frag.contains("uMixRowB"))

        // Pure green pixel with col_mix_rg = 1.0 should gain strong red output
        val src = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(0, 200, 0))
        }
        val neutral = StillGradingProcessor.applyGrading(src, CameraSettings())
        val mixed = StillGradingProcessor.applyGrading(src, CameraSettings().withParam("col_mix_rg", 1.0f))
        assertTrue(
            "Expected red channel bleed from green (${Color.red(mixed.getPixel(1, 1))} vs ${Color.red(neutral.getPixel(1, 1))})",
            Color.red(mixed.getPixel(1, 1)) > Color.red(neutral.getPixel(1, 1)) + 80
        )
    }

    @Test
    fun shutterAngleReadoutAndTorchDefaultCapability() {
        val s30 = CameraSettings().withParam("vid_fps", 30f).copy(autoExposure = true)
        assertEquals("180°", formatShutterAngle(16_666_667L, s30))
        assertEquals("90°", formatShutterAngle(8_333_333L, s30))

        val s24 = CameraSettings().withParam("vid_fps", 24f).copy(autoExposure = true)
        assertEquals("180°", formatShutterAngle(20_833_333L, s24))

        assertEquals(1, DeviceBaseline.rearCamera0.maxTorchStrengthLevel)
    }
}
