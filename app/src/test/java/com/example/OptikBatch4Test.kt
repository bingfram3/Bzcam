package com.example

import com.example.ai.RecipeValidator
import com.example.model.AdjustmentRegistry
import com.example.model.BuiltInPresets
import com.example.model.CameraSettings
import com.example.model.CinemaStreetLookPresets
import com.example.model.DeviceBaseline
import com.example.model.PortraitLandscapeLookPresets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OptikBatch4Test {

    @Test
    fun all85Looks_arePresentUniqueAndValid() {
        assertEquals(25, CinemaStreetLookPresets.cinemaLooks.size)
        assertEquals(20, CinemaStreetLookPresets.streetLooks.size)
        assertEquals(20, PortraitLandscapeLookPresets.portraitLooks.size)
        assertEquals(20, PortraitLandscapeLookPresets.landscapeLooks.size)
        assertEquals(144, BuiltInPresets.all.size) // 19 core + 40 film stocks + 85 looks

        val ids = BuiltInPresets.all.map { it.id }
        assertEquals("All 144 preset IDs must be unique", ids.size, ids.toSet().size)

        (CinemaStreetLookPresets.all + PortraitLandscapeLookPresets.all).forEach { preset ->
            preset.settings.params.forEach { (key, value) ->
                val def = requireNotNull(AdjustmentRegistry.byKey(key)) {
                    "Preset ${preset.id} uses unknown param key $key"
                }
                assertTrue(
                    "Preset ${preset.id} param $key=$value out of bounds ${def.min}..${def.max}",
                    value in def.min..def.max
                )
            }
        }
    }

    @Test
    fun aiOperator_appliesLookPresetByName() {
        val raw = """
            {
              "title": "Dune Look",
              "summary": "Applies Dune Desert Ochre cinema grade",
              "applyPresetId": "Dune Desert Ochre",
              "presetIntensity": 0.9
            }
        """.trimIndent()
        val parsed = RecipeValidator.parseRecipeJson(raw)
        val (_, updated) = RecipeValidator.validateAndDiff(
            rawRecipe = parsed,
            currentSettings = CameraSettings(),
            lens = DeviceBaseline.rearCamera0,
            availablePresets = BuiltInPresets.all
        )
        assertEquals("c1_dune_ochre", updated.activePresetId)
        assertTrue(updated["wb_warmth_preview"] > 0.1f)
    }
}
