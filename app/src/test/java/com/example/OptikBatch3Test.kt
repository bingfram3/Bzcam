package com.example

import com.example.ai.AiAppContext
import com.example.ai.AiRecipeSchema
import com.example.ai.RecipeValidator
import com.example.model.AdjustmentRegistry
import com.example.model.BuiltInPresets
import com.example.model.CameraSettings
import com.example.model.CaptureMode
import com.example.model.DeviceBaseline
import com.example.model.FilmStockPresets
import com.example.model.ReferenceMatchMode
import com.example.model.UiMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OptikBatch3Test {

    @Test
    fun filmStocks_hasAll40StocksAcross4Categories() {
        assertEquals(15, FilmStockPresets.colorNegative.size)
        assertEquals(8, FilmStockPresets.slideReversal.size)
        assertEquals(10, FilmStockPresets.blackAndWhite.size)
        assertEquals(7, FilmStockPresets.instantAndSpecialty.size)
        assertEquals(40, FilmStockPresets.all.size)
        assertTrue(BuiltInPresets.all.size >= 59)
        assertEquals("natural", BuiltInPresets.all.first().id)

        val ids = BuiltInPresets.all.map { it.id }
        assertEquals("All built-in preset IDs must be unique", ids.size, ids.toSet().size)
    }

    @Test
    fun filmStocks_useOnlyValidRegistryKeysWithinBounds() {
        FilmStockPresets.all.forEach { preset ->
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
    fun aiOperator_canApplyBlendAndDiscoverFilmStocks() {
        val raw = """
            {
              "title": "CineStill Night",
              "summary": "Applies CineStill 800T emulation",
              "applyPresetId": "CineStill 800T",
              "presetIntensity": 1.0
            }
        """.trimIndent()
        val parsed = RecipeValidator.parseRecipeJson(raw)
        val (validated, updated) = RecipeValidator.validateAndDiff(
            rawRecipe = parsed,
            currentSettings = CameraSettings(),
            lens = DeviceBaseline.rearCamera0,
            availablePresets = BuiltInPresets.all
        )
        assertEquals("film_cinestill_800t", updated.activePresetId)
        assertTrue(updated["fx_halation"] > 0.5f)
        assertTrue(validated.changes.any { it.key == "preset_apply" })

        val prompt = AiRecipeSchema.buildUserPrompt(
            prompt = "Give me Kodak Portra 400 look",
            lens = DeviceBaseline.rearCamera0,
            hasReference = false,
            matchMode = ReferenceMatchMode.MATCH_CLOSELY,
            appContext = AiAppContext(
                settings = CameraSettings(),
                uiMode = UiMode.PRO,
                captureMode = CaptureMode.PHOTO,
                zoomRatio = 1f,
                activeLutName = null,
                availableLuts = emptyList(),
                availablePresets = BuiltInPresets.all,
                availableLensLabels = listOf(DeviceBaseline.rearCamera0.lensLabel)
            )
        )
        assertTrue(prompt.contains("Kodak Portra 400"))
        assertTrue(prompt.contains("LomoChrome Purple"))
    }
}
