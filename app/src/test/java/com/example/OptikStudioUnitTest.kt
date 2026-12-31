package com.example

import com.example.ai.RecipeValidator
import com.example.gl.CubeLutParser
import com.example.gl.StillGradingProcessor
import com.example.model.AdjustmentRegistry
import com.example.model.AiRecipe
import com.example.model.BuiltInPresets
import com.example.model.CameraSettings
import com.example.model.ControlCategory
import com.example.model.DeviceBaseline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class OptikStudioUnitTest {

    @Test
    fun adjustmentRegistry_hasAtLeast100UniqueValidControls() {
        val all = AdjustmentRegistry.all
        assertTrue("Expected >= 100 unique adjustments, found ${all.size}", all.size >= 100)
        val keys = all.map { it.key }
        assertEquals("Adjustment keys must be strictly unique", keys.size, keys.toSet().size)
        assertEquals("All 11 categories must be represented", ControlCategory.entries.size, all.map { it.category }.toSet().size)
        all.forEach { def ->
            assertTrue("${def.key} min < max", def.min < def.max)
            assertTrue("${def.key} default in bounds", def.default in def.min..def.max)
        }
    }

    @Test
    fun builtInPresets_includeAll19RequestedProfiles() {
        val names = BuiltInPresets.all.map { it.name }.toSet()
        val required = listOf(
            "Natural", "Professional", "Cinematic", "Warm Film", "Vintage Film",
            "Tokyo Night", "Neon Night", "Moody", "Horror", "Black and White",
            "Portrait", "Selfie", "Landscape", "Food", "Street Photography",
            "Night Photography", "Product Photography", "Dramatic Video", "Natural Video"
        )
        required.forEach { name ->
            assertTrue("Missing built-in preset: $name", names.contains(name))
        }
    }

    @Test
    fun recipeValidator_clampsFrontCameraCapabilitiesHonestly() {
        val recipe = AiRecipe(
            title = "Test",
            summary = "Clamp check",
            appliedParams = mapOf(
                "exp_iso" to 12800f,       // exceeds front camera 2400 max!
                "foc_distance" to 5.0f,    // front camera is fixed-focus!
                "vid_resolution" to 2.0f,  // unverified 4K must fall back to 1080p!
                "tone_contrast" to 0.35f
            )
        )
        val (validated, updated) = RecipeValidator.validateAndDiff(
            rawRecipe = recipe,
            currentSettings = CameraSettings(),
            lens = DeviceBaseline.frontCamera1
        )
        assertEquals(2400f, updated["exp_iso"], 0.01f)
        assertFalse("Fixed-focus front camera must skip foc_distance", validated.appliedParams.containsKey("foc_distance"))
        assertEquals("Unverified 4K must clamp to 1080p (1f)", 1f, updated["vid_resolution"], 0.01f)
        assertTrue(validated.physicalLimitations.any { it.contains("fixed-focus") })
        assertTrue(validated.physicalLimitations.any { it.contains("4K") })
        assertTrue(validated.changes.isNotEmpty())
    }

    @Test
    fun cubeLutParser_parsesValid3DLutAndRejectsInvalid1D() {
        val cubeContent = """
            TITLE "Tiny Test"
            LUT_3D_SIZE 2
            0.0 0.0 0.0
            1.0 0.0 0.0
            0.0 1.0 0.0
            1.0 1.0 0.0
            0.0 0.0 1.0
            1.0 0.0 1.0
            0.0 1.0 1.0
            1.0 1.0 1.0
        """.trimIndent()
        val parsed = CubeLutParser.parse(ByteArrayInputStream(cubeContent.toByteArray()))
        assertTrue(parsed.isSuccess)
        assertEquals(2, parsed.getOrThrow().size)
        assertEquals("Tiny Test", parsed.getOrThrow().name)

        val bad1D = "LUT_1D_SIZE 4\n0 0 0\n"
        assertTrue(CubeLutParser.parse(ByteArrayInputStream(bad1D.toByteArray())).isFailure)
    }

    @Test
    fun curveSampler_returns256ClampedEntries() {
        val lut = StillGradingProcessor.sampleCurveLut(listOf(0f, 0.2f, 0.5f, 0.8f, 1f))
        assertEquals(256, lut.size)
        assertTrue(lut.all { it in 0f..1f })
        assertTrue(lut.last() > lut.first())
    }
}
