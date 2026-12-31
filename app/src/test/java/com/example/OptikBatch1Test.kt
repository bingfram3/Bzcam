package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.ai.RecipeValidator
import com.example.model.AdjustmentRegistry
import com.example.model.CameraSettings
import com.example.model.DeviceBaseline
import com.example.model.GuideOverlay
import com.example.model.HistogramData
import com.example.ui.components.CompositionGuideOverlay
import com.example.ui.components.LumaWaveformWidget
import com.example.ui.components.VectorscopeWidget
import com.example.ui.screens.CameraStudioScreen
import com.example.ui.theme.OptikStudioTheme
import com.example.ui.viewmodel.CameraViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OptikBatch1Test {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun registry_includesShadingAndVectorscopeControls() {
        val shading = AdjustmentRegistry.byKey("det_shading_mode")
        val vectorscope = AdjustmentRegistry.byKey("mon_vectorscope")
        assertNotNull("det_shading_mode should exist", shading)
        assertNotNull("mon_vectorscope should exist", vectorscope)
        assertEquals(2f, shading!!.default, 0.001f)
        assertEquals(0f, vectorscope!!.default, 0.001f)
    }

    @Test
    fun aiValidator_parsesNewCompositionGuides() {
        listOf(
            "SPIRAL" to GuideOverlay.SPIRAL,
            "DIAGONALS" to GuideOverlay.DIAGONALS,
            "SAFE_ZONES" to GuideOverlay.SAFE_ZONES,
            "TIKTOK" to GuideOverlay.SAFE_ZONES
        ).forEach { (token, expected) ->
            val raw = """{"title":"G","summary":"Guide","guideOverlay":"$token"}"""
            val parsed = RecipeValidator.parseRecipeJson(raw)
            val (validated, updated) = RecipeValidator.validateAndDiff(
                rawRecipe = parsed,
                currentSettings = CameraSettings(),
                lens = DeviceBaseline.rearCamera0
            )
            assertEquals(expected, validated.guideOverlay)
            assertEquals(expected, updated.guideOverlay)
        }
    }

    @Test
    fun viewModel_cleanHudGhostGuardAndGuideCycleWork() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val vm = CameraViewModel(app)

        assertFalse(vm.uiState.value.cleanViewfinder)
        vm.toggleCleanViewfinder()
        assertTrue(vm.uiState.value.cleanViewfinder)
        vm.setCleanViewfinder(false)
        assertFalse(vm.uiState.value.cleanViewfinder)

        // Ghost overlay cannot enable without a reference photo loaded
        vm.toggleGhostOverlay()
        assertFalse(vm.uiState.value.ghostOverlayEnabled)
        assertNotNull(vm.uiState.value.toastMessage)

        vm.setGhostOverlayOpacity(2.5f)
        assertEquals(0.85f, vm.uiState.value.ghostOverlayOpacity, 0.001f)
        vm.setGhostOverlayOpacity(0.01f)
        assertEquals(0.08f, vm.uiState.value.ghostOverlayOpacity, 0.001f)

        // Cycling through all guides visits every single guide and wraps back
        val start = vm.uiState.value.settings.guideOverlay
        val seen = mutableSetOf(start)
        repeat(GuideOverlay.entries.size) {
            vm.cycleGuideOverlay()
            seen.add(vm.uiState.value.settings.guideOverlay)
        }
        assertEquals(GuideOverlay.entries.size, seen.size)
        assertEquals(start, vm.uiState.value.settings.guideOverlay)
    }

    @Test
    fun cleanHudToggleButton_hidesAndRestoresHud() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val vm = CameraViewModel(app)

        composeRule.setContent {
            OptikStudioTheme {
                CameraStudioScreen(viewModel = vm)
            }
        }

        composeRule.onNodeWithTag("clean_hud_toggle_btn").assertIsDisplayed().performClick()
        assertTrue(vm.uiState.value.cleanViewfinder)
        composeRule.onNodeWithTag("clean_viewfinder_restore").assertIsDisplayed().performClick()
        assertFalse(vm.uiState.value.cleanViewfinder)
    }

    @Test
    fun scopesAndFlatLayGuide_renderWithoutCrash() {
        val wf = FloatArray(32 * 16) { if (it % 19 == 0) 0.8f else 0f }
        val vs = FloatArray(24 * 24) { if (it % 23 == 0) 0.9f else 0f }
        val hist = HistogramData(waveformGrid = wf, vectorscopeGrid = vs)

        composeRule.setContent {
            OptikStudioTheme {
                LumaWaveformWidget(histogram = hist)
                VectorscopeWidget(histogram = hist)
                CompositionGuideOverlay(
                    guide = GuideOverlay.SPIRAL,
                    showLevel = true,
                    rollAngleDeg = 0f,
                    isFlatLayMode = true,
                    flatLayX = 0.02f,
                    flatLayY = -0.01f
                )
            }
        }

        composeRule.onNodeWithTag("luma_waveform_widget").assertIsDisplayed()
        composeRule.onNodeWithTag("vectorscope_widget").assertIsDisplayed()
    }
}
