---
name: optik-studio-camera-guidelines
description: >-
  Synthesized Android camera, Jetpack Compose, UI/UX, performance, visual testing,
  and engineering guidelines integrated from android/skills, android/camera-samples,
  RubenGlez/mobile-design, anhvt52/jetpack-compose-skills, Drjacky/claude-android-ninja,
  lukas-hinterleitner/visual-app-skills, and GuillemRoca/agent-skills-android.
  Adapted specifically for Optik Studio (Camera2 + OpenGL ES 3.2 + MediaCodec + Room +
  Firebase AI Logic) targeting TECNO Spark 30C (KL5, MT6769, Android 14).
---

# Optik Studio Integrated Agent Guidance

> Compatibility Note: The cloud build container does not run interactive CLI skill
> installers (`npx skills` / `android skills add` / `claude plugin`). The latest
> documented practices from each requested repository have been retrieved via web
> search and persisted here as reusable project guidance. No unneeded dependencies
> (Hilt, Navigation 3 alpha, Room 3 alpha, or CameraX where raw Camera2 is required)
> were added to keep compatibility with AGP 9.1.1 / Kotlin 2.4.21 / Compose BOM 2026.06.01.

---

## 1. Camera2 & CameraX Patterns (`android/skills` & `android/camera-samples`)

- **Primary Interface Choice**: Use **Camera2** (`android.hardware.camera2`) directly for
  Optik Studio because the app requires verified manual ISO, shutter speed, manual focus
  distance, manual RGB white-balance gains (`COLOR_CORRECTION_GAINS`), YUV_420_888 burst
  acquisition, and safe read-only vendor tag inspection on TECNO KL5 (MediaTek MT6769).
- **Immutable API & Safe Surface Lifecycle**: Always chain/reassign builder results, create
  and destroy `CameraCaptureSession` inside a dedicated background `HandlerThread`, guard
  session callbacks against closed devices, and close every `Image` from `ImageReader` in
  `finally` blocks to avoid stalling buffer queues.
- **Unidirectional Data Flow (UDF)**: `UiState -> ViewModel -> CameraController -> Screen`.
  Keep ViewModels free of `Activity`, `Lifecycle`, and `View` references. Expose hardware
  capabilities as immutable `StateFlow<DeviceCapabilities>` probed dynamically at runtime.
- **Graceful Hardware Degradation**: Front camera (Camera 1) is fixed-focus (`MINIMUM_FOCUS_DISTANCE == 0f`
  or `CONTROL_AF_MODE_OFF` unsupported); never expose fake manual focus sliders. Rear camera
  (Camera 0) lacks RAW/DNG, OIS, and verified 4K/30 recording—surface verified capabilities
  honestly and render clear unsupported states rather than crashing or faking output.
- **Rotation Handling**: Read display rotation exclusively via `DisplayManager`
  (`getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: Surface.ROTATION_0`) or
  `LocalView.current.display?.rotation` so orientation works across API 24–37+.
- **Localization & Zero Hardcoded Copy**: Place all user-facing strings in
  `res/values/strings.xml` and reference via `stringResource(...)` / `context.getString(...)`.

## 2. Mobile Pro-Camera UI/UX (`RubenGlez/mobile-design`)

- **Intentional Aesthetic**: Inspired by Blackmagic Camera HUD, manual Leica/ProCam dials,
  and Lightroom Mobile color grading panels—true obsidian darkroom canvas (`#0A0B0E`),
  precision amber/cyan/coral accents, tabular monospace numeric readouts, crisp hairline
  borders, zero generic gray card clutter.
- **State Completeness**: Every screen (Camera, AI Operator, Reference Match, Color Grading,
  Presets, Gallery/Compare, Diagnostics) defines purposeful loading, empty, unsupported,
  permission-rationale, and error states with clear recovery actions.
- **Thumb Ergonomics & Touch Targets**: Keep primary shutter, mode switch, lens toggle, and
  AI prompt trigger inside natural thumb reach. Every interactive control—including compact
  HUD pills, dial steppers, and color wheel handles—must preserve a >= `48.dp` touch target.
- **Progressive Complexity (Simple / Pro / Expert)**:
  - **Simple**: Clean viewfinder, quick presets, AI operator prompt bar, reference match.
  - **Pro**: Live HUD strip (ISO, SS, EV, WB, AF, FPS, lens), precision scrollable dials,
    histogram/waveform/zebra/peaking toggles, Lightroom-style grading wheels/HSL/curves.
  - **Expert**: Complete 100+ categorized adjustment registry (tagged Hardware / Preview /
    Video / Post), runtime Camera2 diagnostics, vendor tag explorer, thermal/memory controls.
- **Edge-to-Edge & Safe Areas**: Call `enableEdgeToEdge()`, apply `WindowInsets.safeDrawing`
  and `WindowInsets.navigationBars` explicitly on custom bottom control docks.

## 3. Modern Jetpack Compose & Performance (`anhvt52/jetpack-compose-skills` & `android/skills`)

- **Phase Deferral for 60 FPS Viewfinder Overlays**: Read rapidly changing sensor/histogram/
  exposure/dial state inside lambda-backed modifiers (`graphicsLayer {}`, `drawWithContent {}`,
  `Canvas {}`) to keep updates in the Draw/Layout phase instead of triggering full recompositions.
- **Stability & Immutable State**: Use `@Immutable` / `@Stable` data classes and `StateFlow`
  collected with `collectAsStateWithLifecycle()`. Use `derivedStateOf` for filtered control
  registries, preset searches, and active adjustment badge counts.
- **Avoid Backwards Writes**: Never mutate Compose state during composition after reading it
  in the same pass. Launch camera open/close, OpenGL shader updates, and image processing on
  `Dispatchers.Default` / `Dispatchers.IO` or dedicated GL/Camera threads.
- **No Unnecessary Rebuilds**: Profile GPU grading frame times, keep allocations out of
  `onDraw` and per-frame YUV loops (reuse `ByteArray`, `FloatArray`, `Bitmap`, and GL buffers).
- **Accessible Semantics**: Attach `Modifier.testTag("snake_case")` to primary controls and
  meaningful `contentDescription` to every icon/button.

## 4. Architecture & Compatibility (`Drjacky/claude-android-ninja` & `GuillemRoca/agent-skills-android`)

- **Pragmatic Single-Module Clean Architecture**: Honor the existing single-module `:app`
  AI Studio template while cleanly separating packages:
  - `camera/`: Camera2 controller, capability probe, YUV/JPEG capture, MediaCodec video recorder
  - `processing/`: Multi-frame alignment/stacking, denoising, tone mapping, sharpening, super-res
  - `gl/`: OpenGL ES 3.2 live grading renderer (curves, HSL, color wheels, .cube LUT, film grain, vignette, zebras, focus peaking, false color)
  - `registry/`: 100+ unique adjustment definitions with scope metadata (Hardware/Preview/Video/Post)
  - `data/`: Room offline preset database, DataStore/encrypted API key prefs, gallery repository
  - `ai/`: Firebase AI Logic (`gemini-4-carbon` with `ThinkingLevel.HIGH` for complex scene/reference reasoning + automatic failover) AND optional user-configured OpenAI-compatible 3P provider
  - `diagnostics/`: Latency, FPS, RAM, thermal status, battery, and safe-fallback monitor
  - `ui/`: Theme, HUD, Simple/Pro/Expert modes, Color Grading studio, Reference Match, Presets, Settings
- **Compatibility Guardrails**: Keep existing AGP 9.1.1, Kotlin 2.4.21, compileSdk 37,
  targetSdk 37, minSdk 24, KSP, Room 2.7.0, Firebase BoM 35.1.0, and signing configs untouched.
- **Security & Privacy**:
  - Never hardcode API keys or log user-entered third-party keys.
  - Encrypt user-supplied API keys with Android Keystore AES/GCM before local persistence.
  - Never upload reference photos or live frames externally without explicit user action.
  - Use Android Photo Picker (`ActivityResultContracts.PickVisualMedia`) instead of broad
    storage permissions (`READ_MEDIA_IMAGES`).
- **Verification Discipline**: Verify every stage with `compile_applet` and unit/Robolectric
  tests where complex computational/recipe validation logic warrants it. Never claim
  unverified hardware capabilities work.

## 5. Visual Verification & Honest Testing (`lukas-hinterleitner/visual-app-skills`)

- **Environment Constraint**: In this cloud container there is no direct `adb` or emulator
  attach access for agents. Compensate by:
  - Writing deterministic unit tests (JVM / Robolectric) for Camera2 capability validation,
    AI recipe clamping, .cube LUT parsing, preset import/export, and the 100+ control registry.
  - Building an in-app **Diagnostics & Live Preview Telemetry** screen (camera open latency,
    capture latency, preview FPS, thermal state, RAM usage, GPU shader status, and before/after
    comparison slider) so the user can visually validate output directly on the TECNO KL5.
