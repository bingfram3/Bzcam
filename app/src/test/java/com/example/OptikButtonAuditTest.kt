package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.gl.CubeLutParser
import com.example.model.AiOperationState
import com.example.model.AiProviderConfig
import com.example.model.BuiltInPresets
import com.example.model.CameraSettings
import com.example.model.CaptureMode
import com.example.model.DeviceBaseline
import com.example.model.PerformanceTelemetry
import com.example.model.ReferenceMatchMode
import com.example.model.UiMode
import com.example.ui.components.AiOperatorSheet
import com.example.ui.components.ColorGradingPanel
import com.example.ui.components.DiagnosticsSheet
import com.example.ui.components.ExpertRegistrySheet
import com.example.ui.components.GalleryCompareSheet
import com.example.ui.components.ManualControlDock
import com.example.ui.components.PresetsSheet
import com.example.ui.components.ReferencePhotoSheet
import com.example.ui.screens.CameraStudioScreen
import com.example.ui.theme.OptikStudioTheme
import com.example.ui.viewmodel.ActiveSheet
import com.example.ui.viewmodel.CameraViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OptikButtonAuditTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun mainScreen_allModeToolCaptureAndActionButtonsWork() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val vm = CameraViewModel(app)

        composeRule.setContent {
            OptikStudioTheme {
                CameraStudioScreen(viewModel = vm)
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("grant_camera_perm_btn").assertIsDisplayed().assertIsEnabled()

        composeRule.onNodeWithTag("uimode_simple").performClick()
        composeRule.waitForIdle()
        assertEquals(UiMode.SIMPLE, vm.uiState.value.uiMode)

        composeRule.onNodeWithTag("uimode_expert").performClick()
        composeRule.waitForIdle()
        assertEquals(UiMode.EXPERT, vm.uiState.value.uiMode)
        composeRule.onNodeWithTag("tool_registry").assertIsDisplayed()
        composeRule.onNodeWithTag("tool_diag").assertIsDisplayed()

        composeRule.onNodeWithTag("uimode_pro").performClick()
        composeRule.waitForIdle()
        assertEquals(UiMode.PRO, vm.uiState.value.uiMode)

        val initialGuide = vm.uiState.value.settings.guideOverlay
        composeRule.onNodeWithTag("guide_cycle_btn").performClick()
        composeRule.waitForIdle()
        assertNotEquals(initialGuide, vm.uiState.value.settings.guideOverlay)

        val initialCompare = vm.uiState.value.settings.showBeforeAfter
        composeRule.onNodeWithTag("compare_toggle_btn").performClick()
        composeRule.waitForIdle()
        assertEquals(!initialCompare, vm.uiState.value.settings.showBeforeAfter)

        composeRule.onNodeWithTag("flash_toggle_btn").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("quick_tools_toggle_btn").performClick()
        composeRule.waitForIdle()
        val initialTimer = vm.uiState.value.selfTimerSeconds
        composeRule.onNodeWithTag("self_timer_btn").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertNotEquals(initialTimer, vm.uiState.value.selfTimerSeconds)
        composeRule.onNodeWithTag("wb_sample_toggle").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertTrue(vm.uiState.value.grayCardWbMode)
        composeRule.onNodeWithTag("wb_sample_toggle").performClick()
        composeRule.onNodeWithTag("quick_tools_toggle_btn").performClick()
        composeRule.waitForIdle()

        listOf(
            "capture_mode_night" to CaptureMode.NIGHT,
            "capture_mode_hdr_plus" to CaptureMode.HDR_PLUS,
            "capture_mode_burst" to CaptureMode.BURST,
            "capture_mode_video" to CaptureMode.VIDEO,
            "capture_mode_photo" to CaptureMode.PHOTO
        ).forEach { (tag, expected) ->
            composeRule.onNodeWithTag(tag).performClick()
            composeRule.waitForIdle()
            assertEquals("Expected mode $expected after clicking $tag", expected, vm.uiState.value.captureMode)
        }

        composeRule.onNodeWithTag("tool_ai").performClick()
        composeRule.waitForIdle()
        assertEquals(ActiveSheet.AI_OPERATOR, vm.uiState.value.activeSheet)
        composeRule.onNodeWithTag("close_ai_btn").performClick()
        composeRule.waitForIdle()
        assertEquals(ActiveSheet.NONE, vm.uiState.value.activeSheet)

        composeRule.onNodeWithTag("tool_ref").performClick()
        composeRule.waitForIdle()
        assertEquals(ActiveSheet.REFERENCE_MATCH, vm.uiState.value.activeSheet)
        composeRule.onNodeWithTag("close_ref_btn").performClick()
        composeRule.waitForIdle()
        assertEquals(ActiveSheet.NONE, vm.uiState.value.activeSheet)

        composeRule.onNodeWithTag("tool_grade").performClick()
        composeRule.waitForIdle()
        assertEquals(ActiveSheet.COLOR_GRADE, vm.uiState.value.activeSheet)
        composeRule.onNodeWithTag("close_grading_btn").performClick()
        composeRule.waitForIdle()
        assertEquals(ActiveSheet.NONE, vm.uiState.value.activeSheet)

        composeRule.onNodeWithTag("tool_presets").performClick()
        composeRule.waitForIdle()
        assertEquals(ActiveSheet.PRESETS, vm.uiState.value.activeSheet)
        composeRule.onNodeWithTag("close_presets_btn").performClick()
        composeRule.waitForIdle()
        assertEquals(ActiveSheet.NONE, vm.uiState.value.activeSheet)

        composeRule.onNodeWithTag("gallery_thumb_btn").performClick()
        composeRule.waitForIdle()
        assertEquals(ActiveSheet.GALLERY, vm.uiState.value.activeSheet)
        composeRule.onNodeWithTag("close_gallery_btn").performClick()
        composeRule.waitForIdle()
        assertEquals(ActiveSheet.NONE, vm.uiState.value.activeSheet)

        composeRule.onNodeWithTag("tool_reset").performClick()
        composeRule.waitForIdle()
        assertTrue(vm.uiState.value.canUndo)
        composeRule.onNodeWithTag("undo_btn").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("shutter_button").performClick()
        composeRule.waitForIdle()
        assertNotNull(vm.uiState.value.toastMessage)

        composeRule.onNodeWithTag("switch_camera_btn").performClick()
        composeRule.waitForIdle()

        listOf("dial_iso", "dial_shutter", "dial_ev", "dial_wb", "dial_focus").forEach { tag ->
            composeRule.onNodeWithTag(tag).performClick()
            composeRule.waitForIdle()
        }
    }

    @Test
    fun colorGradingPanel_allTabsAndButtonsWork() {
        var compareClicked = false
        var closed = false
        var importClicked = false
        var selectedLutName: String? = "unset"
        var wheelResetCalled = false
        val lut = CubeLutParser.createBuiltInLut("Teal & Orange", "teal_orange")

        composeRule.setContent {
            OptikStudioTheme {
                ColorGradingPanel(
                    settings = CameraSettings(),
                    builtInLuts = listOf(lut),
                    activeLut = null,
                    onUpdateParam = { _, _ -> },
                    onUpdateWheel = { _, _ -> wheelResetCalled = true },
                    onUpdateCurve = { _, _ -> },
                    onUpdateHsl = { _, _ -> },
                    onSelectLut = { selectedLutName = it?.name },
                    onImportCube = { importClicked = true },
                    onToggleCompare = { compareClicked = true },
                    onClose = { closed = true }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("grading_compare_btn").performClick()
        assertTrue(compareClicked)

        composeRule.onNodeWithText("Wheels").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Midtones").performClick()
        composeRule.onNodeWithText("Highlights").performClick()
        composeRule.onNodeWithText("Reset Wheel").performClick()
        assertTrue(wheelResetCalled)

        composeRule.onNodeWithText("HSL").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Red Channel Mix").assertIsDisplayed()

        composeRule.onNodeWithText("Curves").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Red").performClick()
        composeRule.onNodeWithText("Green").performClick()
        composeRule.onNodeWithText("Blue").performClick()

        composeRule.onNodeWithText("FX & LUT").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("import_cube_lut_btn").performClick()
        assertTrue(importClicked)
        composeRule.onNodeWithText("Teal & Orange").performClick()
        assertEquals("Teal & Orange", selectedLutName)

        composeRule.onNodeWithTag("close_grading_btn").performClick()
        assertTrue(closed)
    }

    @Test
    fun presetsSheet_dialogsBlendCopyAndApplyButtonsWork() {
        var appliedId: String? = null
        var savedName: String? = null
        var importedJson: String? = null
        var exportedId: String? = null
        var copiedNotified = false
        var closed = false
        val presets = BuiltInPresets.all.take(4)

        composeRule.setContent {
            OptikStudioTheme {
                PresetsSheet(
                    presets = presets,
                    activePresetId = presets.first().id,
                    presetIntensity = 1f,
                    onApplyPreset = { appliedId = it.id },
                    onIntensityChange = {},
                    onBlendPresets = { _, _, _ -> },
                    onSaveCurrentPreset = { savedName = it },
                    onRenamePreset = { _, _ -> },
                    onDuplicatePreset = {},
                    onDeletePreset = {},
                    onExportPresetJson = { exportedId = it.id; "{\"name\":\"${it.name}\"}" },
                    onImportPresetJson = { importedJson = it },
                    onCopiedJson = { copiedNotified = true },
                    onClose = { closed = true }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("preset_row_${presets[1].id}").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("preset_swatch_${presets[1].id}", useUnmergedTree = true).assertIsDisplayed()
        assertEquals(presets[1].id, appliedId)

        composeRule.onNodeWithTag("toggle_blend_presets_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Combine Mode: Tap A + Tap B").assertIsDisplayed()

        composeRule.onNodeWithTag("copy_preset_json_btn").performClick()
        assertEquals(presets.first().id, exportedId)
        assertTrue(copiedNotified)

        composeRule.onNodeWithTag("save_new_preset_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Save").performClick()
        assertEquals("My Look", savedName)

        composeRule.onNodeWithTag("import_preset_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("confirm_import_preset_btn").performClick()
        assertNotNull(importedJson)

        composeRule.onNodeWithTag("close_presets_btn").performClick()
        assertTrue(closed)
    }

    @Test
    fun aiOperatorSheet_promptAndMultiProviderButtonsWork() {
        var submittedPrompt: String? = null
        var savedConfig: AiProviderConfig? = null
        var testedConfig: AiProviderConfig? = null
        var fetchedFor: AiProviderConfig? = null
        var closed = false

        composeRule.setContent {
            OptikStudioTheme {
                AiOperatorSheet(
                    aiState = AiOperationState.Idle,
                    lastRecipe = null,
                    aiConfig = AiProviderConfig(),
                    connectionTestStatus = null,
                    fetchedModels = emptyList(),
                    isFetchingModels = false,
                    canUndo = true,
                    onSubmitPrompt = { submittedPrompt = it },
                    onUndo = {},
                    onSaveRecipePreset = {},
                    onSaveAiConfig = { cfg, _ -> savedConfig = cfg },
                    onTestConnection = { cfg, _ -> testedConfig = cfg },
                    onFetchModels = { cfg, _ -> fetchedFor = cfg },
                    onClose = { closed = true }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("ai_apply_btn").assertIsNotEnabled()
        composeRule.onNodeWithTag("ai_prompt_input").performTextInput("Warm cinematic sunset")
        composeRule.onNodeWithTag("ai_apply_btn").assertIsEnabled().performClick()
        assertEquals("Warm cinematic sunset", submittedPrompt)

        composeRule.onNodeWithTag("ai_settings_btn").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ai_engine_custom_openai").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ai_provider_openrouter").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ai_fetch_models_btn").performScrollTo().performClick()
        assertEquals("OpenRouter", fetchedFor?.providerName)
        composeRule.onNodeWithTag("ai_test_config_btn").performScrollTo().performClick()
        assertEquals("OpenRouter", testedConfig?.providerName)
        composeRule.onNodeWithTag("ai_save_config_btn").performScrollTo().performClick()
        assertEquals("OpenRouter", savedConfig?.providerName)

        composeRule.onNodeWithTag("close_ai_btn").performScrollTo().performClick()
        assertTrue(closed)
    }

    @Test
    fun referencePhotoSheet_buttonsWork() {
        var pickRef = false
        var useLastRef = false
        var closedRef = false

        composeRule.setContent {
            OptikStudioTheme {
                ReferencePhotoSheet(
                    referenceBitmap = null,
                    matchMode = ReferenceMatchMode.MATCH_CLOSELY,
                    strength = 1f,
                    aiState = AiOperationState.Idle,
                    lastRecipe = null,
                    onPickFromGallery = { pickRef = true },
                    onUseLastCapture = { useLastRef = true },
                    onSelectMatchMode = {},
                    onStrengthChange = {},
                    onAnalyze = {},
                    onSaveAsPreset = {},
                    onClose = { closedRef = true }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("analyze_ref_btn").assertIsNotEnabled()
        composeRule.onNodeWithTag("pick_ref_gallery_btn").performScrollTo().performClick()
        composeRule.onNodeWithTag("use_last_capture_ref_btn").performScrollTo().performClick()
        composeRule.onNodeWithTag("close_ref_btn").performScrollTo().performClick()
        assertTrue(pickRef && useLastRef && closedRef)
    }

    @Test
    fun expertRegistrySheet_searchAndCloseWork() {
        var closedRegistry = false
        composeRule.setContent {
            OptikStudioTheme {
                ExpertRegistrySheet(
                    settings = CameraSettings(),
                    lens = DeviceBaseline.frontCamera1,
                    onUpdateParam = { _, _ -> },
                    onClose = { closedRegistry = true }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("registry_cat_exposure").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("registry_cat_color_grading").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("registry_list").performScrollToNode(hasText("Saturation"))
        composeRule.onNodeWithText("Saturation").assertIsDisplayed()
        composeRule.onNodeWithTag("registry_search_input").performTextInput("ISO")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("registry_list").performScrollToNode(hasText("ISO Sensitivity"))
        composeRule.onNodeWithText("ISO Sensitivity").assertIsDisplayed()
        composeRule.onNodeWithTag("close_registry_btn").performClick()
        assertTrue(closedRegistry)
    }

    @Test
    fun diagnosticsSheet_refreshAndCloseWork() {
        var diagRefreshed = false
        var experimental4k = false
        var closedDiag = false
        composeRule.setContent {
            OptikStudioTheme {
                DiagnosticsSheet(
                    activeLens = DeviceBaseline.rearCamera0,
                    allLenses = listOf(DeviceBaseline.rearCamera0, DeviceBaseline.frontCamera1),
                    telemetry = PerformanceTelemetry(),
                    experimental4kUnlocked = false,
                    onToggle4kExperiment = { experimental4k = it },
                    onRunBenchmark = { diagRefreshed = true },
                    onClose = { closedDiag = true }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("refresh_diag_btn").performScrollTo().performClick()
        composeRule.onNodeWithTag("close_diag_btn").performScrollTo().performClick()
        assertTrue(diagRefreshed && closedDiag)
        assertFalse(experimental4k)
    }

    @Test
    fun galleryCompareSheet_closeButtonWorks() {
        var closedGallery = false
        composeRule.setContent {
            OptikStudioTheme {
                GalleryCompareSheet(
                    captures = emptyList(),
                    lastOriginal = null,
                    lastGraded = null,
                    onClose = { closedGallery = true }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("close_gallery_btn").performClick()
        assertTrue(closedGallery)
    }

    @Test
    fun manualControlDock_handlesDegenerateIsoRangeWithoutCrash() {
        val degenerateLens = DeviceBaseline.rearCamera0.copy(
            isoMin = 100,
            isoMax = 100,
            exposureTimeMinNs = 10_000_000L,
            exposureTimeMaxNs = 10_000_000L,
            supportsManualFocus = false
        )
        composeRule.setContent {
            OptikStudioTheme {
                ManualControlDock(
                    settings = CameraSettings(),
                    lens = degenerateLens,
                    activeDialKey = "exp_iso",
                    onSelectDial = {},
                    onUpdateParam = { _, _ -> },
                    onToggleAutoExp = {},
                    onToggleAutoWb = {},
                    onToggleAutoFocus = {},
                    onToggleAeLock = {},
                    onToggleAwbLock = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dial_focus").assertIsNotEnabled()
    }

    @Test
    fun viewModel_blendIntensityAndLensGuardsWork() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val vm = CameraViewModel(app)
        val presets = BuiltInPresets.all
        vm.blendTwoPresets(presets[1], presets[2], 0.5f)
        val beforeContrast = vm.uiState.value.settings["tone_contrast"]
        vm.setPresetIntensity(0.2f)
        val afterContrast = vm.uiState.value.settings["tone_contrast"]
        assertEquals(0.2f, vm.uiState.value.settings.presetIntensity, 0.01f)
        assertTrue(
            "Expected intensity change after blend to adjust contrast ($beforeContrast -> $afterContrast)",
            beforeContrast != afterContrast || kotlin.math.abs(beforeContrast) < 0.01f
        )
    }
}
