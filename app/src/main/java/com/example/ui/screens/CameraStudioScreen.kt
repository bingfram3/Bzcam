package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.gl.CameraGlSurfaceView
import com.example.model.CaptureMode
import com.example.model.UiMode
import com.example.ui.components.AiOperatorSheet
import com.example.ui.components.BeforeAfterSplitHandle
import com.example.ui.components.ColorGradingPanel
import com.example.ui.components.CompositionGuideOverlay
import com.example.ui.components.DiagnosticsSheet
import com.example.ui.components.ExpertRegistrySheet
import com.example.ui.components.FocusReticle
import com.example.ui.components.GalleryCompareSheet
import com.example.ui.components.LiquidGlassSurface
import com.example.ui.components.LumaWaveformWidget
import com.example.ui.components.ManualControlDock
import com.example.ui.components.PresetsSheet
import com.example.ui.components.ProTelemetryHud
import com.example.ui.components.ReferencePhotoSheet
import com.example.ui.components.RgbHistogramWidget
import com.example.ui.components.StereoAudioMeterWidget
import com.example.ui.components.VectorscopeWidget
import com.example.ui.components.liquidGlassChipBorder
import com.example.ui.components.liquidGlassChipColors
import com.example.ui.components.liquidGlassSliderColors
import com.example.ui.theme.AmberGold
import com.example.ui.theme.AmberGoldSoft
import com.example.ui.theme.AmberRimHighlight
import com.example.ui.theme.CinemaRed
import com.example.ui.theme.GlassCapsuleBottom
import com.example.ui.theme.GlassCapsuleTop
import com.example.ui.theme.GlassRimBottom
import com.example.ui.theme.GlassRimMid
import com.example.ui.theme.GlassRimTop
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.SignalEmerald
import com.example.ui.viewmodel.ActiveSheet
import com.example.ui.viewmodel.CameraViewModel
import kotlinx.coroutines.launch

@Composable
fun CameraStudioScreen(viewModel: CameraViewModel) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val presets by viewModel.allPresets.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val uiScope = rememberCoroutineScope()
    var quickToolsExpanded by remember { mutableStateOf(false) }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }
    var hasStoragePermission by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT > Build.VERSION_CODES.Q ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        hasCameraPermission = results[Manifest.permission.CAMERA] == true || hasCameraPermission
        hasAudioPermission = results[Manifest.permission.RECORD_AUDIO] == true || hasAudioPermission
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.Q) {
            hasStoragePermission = results[Manifest.permission.WRITE_EXTERNAL_STORAGE] == true ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }
        if (hasCameraPermission) {
            viewModel.openActiveCamera()
        }
    }

    val storagePermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasStoragePermission = granted || Build.VERSION.SDK_INT > Build.VERSION_CODES.Q ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        if (hasStoragePermission) {
            viewModel.captureShutter()
        } else {
            uiScope.launch {
                snackbarHostState.showSnackbar("Storage permission is needed to save photos directly to your phone gallery.")
            }
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) viewModel.setReferencePhotoFromUri(uri)
    }

    val qrPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) viewModel.importPresetQrFromUri(uri)
    }

    val lutPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) viewModel.importCubeLut(uri)
    }

    LaunchedEffect(state.toastMessage) {
        state.toastMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearToast()
        }
    }

    BackHandler(enabled = state.activeSheet != ActiveSheet.NONE) {
        viewModel.closeSheet()
    }

    Scaffold(
        containerColor = ObsidianBlack,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0)
    ) { _ ->
        Box(modifier = Modifier.fillMaxSize().background(ObsidianBlack)) {

            // =============== LAYER 1: LIVE OPENGL ES 3.2 VIEWFINDER ===============
            if (hasCameraPermission) {
                var glViewRef by remember { mutableStateOf<CameraGlSurfaceView?>(null) }

                val latestState by rememberUpdatedState(state)
                AndroidView(
                    factory = { ctx ->
                        CameraGlSurfaceView(
                            context = ctx,
                            onSurfaceTextureReady = { st ->
                                viewModel.onSurfaceTextureReady(st, hasCameraPermission)
                            },
                            onGlVersionDetected = { ver -> viewModel.onGlVersionDetected(ver) },
                            onFpsMeasured = { fps -> viewModel.onFpsMeasured(fps) },
                            onHistogramUpdated = { hist -> viewModel.onHistogramUpdated(hist) }
                        ).also { glViewRef = it }
                    },
                    update = { view ->
                        view.updateSettings(state.settings)
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures { offset ->
                                val rawNx = offset.x / size.width.coerceAtLeast(1)
                                val rawNy = offset.y / size.height.coerceAtLeast(1)
                                val cur = latestState
                                val buf = cur.previewBufferSize
                                val (nx, ny) = if (buf != null && buf.first > 0 && buf.second > 0 && size.height > 0) {
                                    val orientedLandscape = buf.third % 180 != 0
                                    val bufW = if (orientedLandscape) buf.second else buf.first
                                    val bufH = if (orientedLandscape) buf.first else buf.second
                                    val bufAspect = bufW.toFloat() / bufH.toFloat()
                                    val (fitX, fitY) = CameraGlSurfaceView.computeFitScaleForAspect(size.width, size.height, bufAspect)
                                    val mappedX = ((rawNx - 0.5f) / fitX + 0.5f).coerceIn(0f, 1f)
                                    val mappedY = ((rawNy - 0.5f) / fitY + 0.5f).coerceIn(0f, 1f)
                                    mappedX to mappedY
                                } else {
                                    rawNx to rawNy
                                }
                                if (cur.cleanViewfinder) {
                                    viewModel.setCleanViewfinder(false)
                                } else if (cur.grayCardWbMode) {
                                    val gl = glViewRef
                                    if (gl != null && cur.isCameraReady) {
                                        gl.sampleWhiteBalanceAt(rawNx, rawNy) { k, t, rG, bG ->
                                            viewModel.applySampledWhiteBalance(k, t, rG, bG)
                                        }
                                    } else {
                                        viewModel.setGrayCardWbMode(false)
                                    }
                                } else if (cur.activeSheet != ActiveSheet.NONE) {
                                    viewModel.closeSheet()
                                } else {
                                    viewModel.onTapFocus(nx, ny, reticleX = rawNx, reticleY = rawNy)
                                }
                            }
                        }
                )

                LaunchedEffect(state.activeLut) {
                    glViewRef?.updateLut(state.activeLut)
                }

                LaunchedEffect(state.previewBufferSize) {
                    state.previewBufferSize?.let { (w, h, orient) ->
                        glViewRef?.setPreviewAspect(w, h, orient)
                    }
                }

                LaunchedEffect(state.activeLens.lensDistortionK1) {
                    glViewRef?.setLensDistortionK1(state.activeLens.lensDistortionK1)
                }

                val lifecycleOwner = LocalLifecycleOwner.current
                DisposableEffect(lifecycleOwner, hasCameraPermission) {
                    viewModel.bindLifecycleOwner(lifecycleOwner)
                    val observer = LifecycleEventObserver { _, event ->
                        when (event) {
                            Lifecycle.Event.ON_PAUSE -> {
                                glViewRef?.onPause()
                                viewModel.pauseCamera()
                            }
                            Lifecycle.Event.ON_RESUME -> {
                                hasCameraPermission = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                                hasAudioPermission = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                hasStoragePermission = Build.VERSION.SDK_INT > Build.VERSION_CODES.Q ||
                                    ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
                                glViewRef?.onResume()
                                viewModel.resumeCamera(hasCameraPermission)
                            }
                            else -> Unit
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose {
                        lifecycleOwner.lifecycle.removeObserver(observer)
                        glViewRef = null
                    }
                }

                // Graceful non-fatal camera open message (e.g., cloud emulator without physical sensor)
                if (!state.isCameraReady && state.cameraError != null) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxSize().padding(horizontal = 32.dp)
                    ) {
                        LiquidGlassSurface(
                            shape = RoundedCornerShape(22.dp),
                            accentBorder = AmberGold,
                            elevated = true
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(22.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(stringResource(R.string.camera_unavailable_title), style = MaterialTheme.typography.titleMedium, color = AmberGold)
                                Text(
                                    stringResource(R.string.camera_unavailable_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = InkSecondary,
                                    textAlign = TextAlign.Center
                                )
                                Text(state.cameraError.orEmpty(), style = MaterialTheme.typography.labelSmall, color = InkMuted, textAlign = TextAlign.Center)
                            }
                        }
                    }
                }
            } else {
                PermissionRationaleCard(
                    onGrant = {
                        val perms = if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.Q) {
                            arrayOf(
                                Manifest.permission.CAMERA,
                                Manifest.permission.RECORD_AUDIO,
                                Manifest.permission.WRITE_EXTERNAL_STORAGE
                            )
                        } else {
                            arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
                        }
                        permissionLauncher.launch(perms)
                    },
                    onOpenSettings = {
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.fromParts("package", context.packageName, null)
                            }
                        )
                    },
                    modifier = Modifier.align(Alignment.Center).padding(24.dp)
                )
            }

            // Shutter flash feedback
            if (state.shutterFlashAlpha > 0f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.White.copy(alpha = state.shutterFlashAlpha * 0.45f))
                )
            }

            // Ghost Reference Alignment Overlay (never baked into saved photo)
            if (state.ghostOverlayEnabled && state.referenceBitmap != null) {
                Image(
                    bitmap = state.referenceBitmap!!.asImageBitmap(),
                    contentDescription = "Ghost reference alignment overlay",
                    contentScale = ContentScale.Crop,
                    alpha = state.ghostOverlayOpacity,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Composition Guides & Spirit Level
            CompositionGuideOverlay(
                guide = state.settings.guideOverlay,
                showLevel = !state.cleanViewfinder && state.uiMode != UiMode.SIMPLE && state.settings["mon_level_gauge"] >= 0.5f,
                rollAngleDeg = state.rollAngleDeg,
                isFlatLayMode = state.isFlatLayMode,
                flatLayX = state.flatLayX,
                flatLayY = state.flatLayY,
                gridColorIndex = state.settings["mon_grid_color"].toInt(),
                gridOpacity = state.settings["mon_grid_opacity"],
                spiralOrientation = state.settings["mon_spiral_orient"].toInt(),
                showPitch = state.settings["mon_pitch_level"] >= 0.5f,
                pitchAngleDeg = state.pitchAngleDeg,
                showPanoramaGuide = !state.cleanViewfinder && state.settings["mon_panorama_guide"] >= 0.5f,
                panoramaYawDeg = state.panoramaYawDeg
            )

            // Focus Reticle
            state.focusPoint?.let { (fx, fy) ->
                FocusReticle(normX = fx, normY = fy)
            }

            // Before/After split drag bar on viewfinder (kept beneath floating HUD controls in Z-order)
            if (!state.cleanViewfinder && state.settings.showBeforeAfter && state.activeSheet == ActiveSheet.NONE) {
                BeforeAfterSplitHandle(
                    splitPosition = state.settings.splitPosition,
                    onSplitChange = { viewModel.setSplitPosition(it) },
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            // Clean Viewfinder restore tap target when HUD is hidden
            if (state.cleanViewfinder) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(onClick = { viewModel.setCleanViewfinder(false) })
                        .testTag("clean_viewfinder_restore")
                ) {
                    LiquidGlassSurface(
                        shape = CircleShape,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .windowInsetsPadding(WindowInsets.statusBars)
                            .padding(top = 14.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                        ) {
                            Icon(Icons.Default.Visibility, contentDescription = null, tint = AmberGold, modifier = Modifier.size(16.dp))
                            Text("Tap to show HUD", style = MaterialTheme.typography.labelSmall, color = InkPrimary)
                        }
                    }
                }
            }

            // =============== LAYER 2: TOP LIQUID GLASS HUD & MODE BAR ===============
            if (!state.cleanViewfinder) {
                // Soft top protective scrim so floating glass remains legible over bright skies
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(175.dp)
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    ObsidianBlack.copy(alpha = 0.58f),
                                    ObsidianBlack.copy(alpha = 0.24f),
                                    Color.Transparent
                                )
                            )
                        )
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ProTelemetryHud(
                        lens = state.activeLens,
                        readout = state.liveReadout,
                        settings = state.settings,
                        telemetry = state.telemetry,
                        isRecording = state.isRecording,
                        recordingSeconds = state.recordingSeconds,
                        onTapMetric = { key ->
                            when (key) {
                                "lens" -> viewModel.switchCamera()
                                "diag" -> viewModel.openSheet(ActiveSheet.DIAGNOSTICS)
                                else -> {
                                    if (state.uiMode == UiMode.SIMPLE) viewModel.setUiMode(UiMode.PRO)
                                    viewModel.selectDial(key)
                                }
                            }
                        }
                    )

                    // Simple / Pro / Expert Mode Glass Segmented Bar + Floating Quick Actions Capsule
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LiquidGlassSurface(shape = CircleShape) {
                            Row(
                                modifier = Modifier.padding(3.dp),
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                UiMode.entries.forEach { mode ->
                                    val selected = state.uiMode == mode
                                    val pillBg by animateColorAsState(
                                        targetValue = if (selected) AmberGold else Color.Transparent,
                                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                        label = "mode_pill_bg"
                                    )
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(pillBg)
                                            .clickable { viewModel.setUiMode(mode) }
                                            .padding(horizontal = 11.dp, vertical = 6.dp)
                                            .testTag("uimode_${mode.name.lowercase()}")
                                    ) {
                                        Text(
                                            text = mode.name.lowercase().replaceFirstChar { it.uppercase() },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (selected) ObsidianBlack else InkSecondary,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }

                        LiquidGlassSurface(shape = CircleShape) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 2.dp)
                            ) {
                                IconButton(onClick = { viewModel.toggleFlash() }, modifier = Modifier.testTag("flash_toggle_btn")) {
                                    Icon(
                                        if (state.settings.flashEnabled) Icons.Default.FlashOn else Icons.Default.FlashOff,
                                        contentDescription = "Toggle flash torch",
                                        tint = if (state.settings.flashEnabled) AmberGold else InkPrimary,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                                IconButton(onClick = { viewModel.cycleGuideOverlay() }, modifier = Modifier.testTag("guide_cycle_btn")) {
                                    Icon(Icons.Default.GridOn, contentDescription = "Cycle composition grid", tint = InkPrimary, modifier = Modifier.size(19.dp))
                                }
                                IconButton(onClick = { viewModel.toggleBeforeAfter() }, modifier = Modifier.testTag("compare_toggle_btn")) {
                                    Icon(
                                        Icons.Default.Compare,
                                        contentDescription = "Toggle before/after split",
                                        tint = if (state.settings.showBeforeAfter) AmberGold else InkPrimary,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                                IconButton(onClick = { viewModel.toggleCleanViewfinder() }, modifier = Modifier.testTag("clean_hud_toggle_btn")) {
                                    Icon(
                                        Icons.Default.VisibilityOff,
                                        contentDescription = "Hide HUD clean viewfinder",
                                        tint = InkPrimary,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                                if (state.canUndo) {
                                    IconButton(onClick = { viewModel.undo() }, modifier = Modifier.testTag("undo_btn")) {
                                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo last change", tint = AmberGold, modifier = Modifier.size(19.dp))
                                    }
                                }
                            }
                        }
                    }

                    // Live Scopes (RGB Histogram, Luma Waveform, Vectorscope) & Video Stereo Audio Meters
                    if (state.uiMode != UiMode.SIMPLE && state.activeSheet == ActiveSheet.NONE) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (state.settings["mon_histogram"] >= 0.5f) {
                                    RgbHistogramWidget(histogram = state.histogram)
                                }
                                if (state.settings["mon_waveform"] >= 0.5f) {
                                    LumaWaveformWidget(histogram = state.histogram)
                                }
                                if (state.settings["mon_vectorscope"] >= 0.5f) {
                                    VectorscopeWidget(histogram = state.histogram)
                                }
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (state.settings["mon_flicker_warn"] >= 0.5f && state.histogram.flickerScore >= 0.42f) {
                                    LiquidGlassSurface(
                                        shape = CircleShape,
                                        accentBorder = AmberGold,
                                        modifier = Modifier
                                            .clickable { viewModel.cycleFlickerFreq() }
                                            .testTag("flicker_warning_badge")
                                    ) {
                                        Text(
                                            "FLICKER",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = AmberGold,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                                if (state.captureMode == CaptureMode.VIDEO && state.settings["mon_audio_meter"] >= 0.5f) {
                                    StereoAudioMeterWidget(level = state.audioMeterDb)
                                } else if (state.telemetry.isThermalThrottled) {
                                    LiquidGlassSurface(
                                        shape = CircleShape,
                                        accentBorder = CinemaRed
                                    ) {
                                        Text(
                                            "THERMAL ${state.telemetry.activeProfile.label.uppercase()}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = CinemaRed,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Expandable Quick Utility Pill Drawer: Self-Timer, Gray-Card WB Picker & Ghost Overlay
                    if (state.activeSheet == ActiveSheet.NONE) {
                        val hasActiveUtility = state.selfTimerSeconds > 0 ||
                            (state.uiMode != UiMode.SIMPLE && state.grayCardWbMode) ||
                            (state.referenceBitmap != null && state.ghostOverlayEnabled)
                        val activeLabels = remember(
                            state.selfTimerSeconds,
                            state.uiMode,
                            state.grayCardWbMode,
                            state.referenceBitmap,
                            state.ghostOverlayEnabled
                        ) {
                            buildList {
                                if (state.selfTimerSeconds > 0) add("${state.selfTimerSeconds}s")
                                if (state.uiMode != UiMode.SIMPLE && state.grayCardWbMode) add("WB Pick")
                                if (state.referenceBitmap != null && state.ghostOverlayEnabled) add("Ghost")
                            }
                        }
                        val utilityChevronRotation by animateFloatAsState(
                            targetValue = if (quickToolsExpanded) 180f else 0f,
                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                            label = "quick_tools_chevron"
                        )

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            LiquidGlassSurface(
                                shape = CircleShape,
                                accentBorder = if (hasActiveUtility) AmberGold else null,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(CircleShape)
                                    .clickable { quickToolsExpanded = !quickToolsExpanded }
                                    .testTag("quick_tools_toggle_btn")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Tune,
                                        contentDescription = null,
                                        tint = if (hasActiveUtility) AmberGold else InkSecondary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = if (activeLabels.isEmpty()) "Tools" else "Tools · ${activeLabels.joinToString(" · ")}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (hasActiveUtility) AmberGold else InkPrimary,
                                        fontWeight = if (hasActiveUtility) FontWeight.SemiBold else FontWeight.Medium
                                    )
                                    Icon(
                                        Icons.Default.KeyboardArrowDown,
                                        contentDescription = if (quickToolsExpanded) "Collapse quick tools" else "Expand quick tools",
                                        tint = if (quickToolsExpanded || hasActiveUtility) AmberGold else InkSecondary,
                                        modifier = Modifier
                                            .size(16.dp)
                                            .rotate(utilityChevronRotation)
                                    )
                                }
                            }

                            AnimatedVisibility(
                                visible = quickToolsExpanded,
                                enter = expandVertically() + fadeIn(),
                                exit = shrinkVertically() + fadeOut()
                            ) {
                                LiquidGlassSurface(shape = RoundedCornerShape(16.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        FilterChip(
                                            selected = state.selfTimerSeconds > 0,
                                            onClick = { viewModel.cycleSelfTimer() },
                                            label = {
                                                Text(
                                                    if (state.selfTimerSeconds == 0) "Timer Off" else "${state.selfTimerSeconds}s",
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            },
                                            colors = liquidGlassChipColors(AmberGold),
                                            border = liquidGlassChipBorder(state.selfTimerSeconds > 0, AmberGold),
                                            modifier = Modifier.testTag("self_timer_btn")
                                        )
                                        if (state.uiMode != UiMode.SIMPLE) {
                                            FilterChip(
                                                selected = state.grayCardWbMode,
                                                onClick = { viewModel.toggleGrayCardWbMode() },
                                                label = {
                                                    Text(
                                                        if (state.grayCardWbMode) "Tap Gray Card" else "WB Pick",
                                                        style = MaterialTheme.typography.labelSmall
                                                    )
                                                },
                                                colors = liquidGlassChipColors(OpticalCyan),
                                                border = liquidGlassChipBorder(state.grayCardWbMode, OpticalCyan),
                                                modifier = Modifier.testTag("wb_sample_toggle")
                                            )
                                        }
                                        if (state.referenceBitmap != null) {
                                            FilterChip(
                                                selected = state.ghostOverlayEnabled,
                                                onClick = { viewModel.toggleGhostOverlay() },
                                                label = { Text("Ghost", style = MaterialTheme.typography.labelSmall) },
                                                colors = liquidGlassChipColors(AmberGold),
                                                border = liquidGlassChipBorder(state.ghostOverlayEnabled, AmberGold),
                                                modifier = Modifier.testTag("ghost_overlay_toggle")
                                            )
                                            if (state.ghostOverlayEnabled) {
                                                Slider(
                                                    value = state.ghostOverlayOpacity,
                                                    onValueChange = { viewModel.setGhostOverlayOpacity(it) },
                                                    valueRange = 0.08f..0.85f,
                                                    colors = liquidGlassSliderColors(AmberGold),
                                                    modifier = Modifier.width(120.dp).testTag("ghost_opacity_slider")
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Self-timer center countdown glass orb (tap to cancel)
            if (state.countdownRemaining > 0) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(142.dp)
                        .clip(CircleShape)
                        .background(Brush.verticalGradient(listOf(GlassCapsuleTop, GlassCapsuleBottom)))
                        .border(2.dp, AmberGold.copy(alpha = 0.88f), CircleShape)
                        .clickable { viewModel.cancelCountdown() }
                        .testTag("self_timer_countdown_overlay")
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "${state.countdownRemaining}",
                            fontSize = 60.sp,
                            fontWeight = FontWeight.Bold,
                            color = AmberGold
                        )
                        Text(
                            text = "Tap to cancel",
                            style = MaterialTheme.typography.labelSmall,
                            color = InkSecondary
                        )
                    }
                }
            }

            // =============== LAYER 3: BOTTOM LIQUID GLASS STUDIO DECK ===============
            if (!state.cleanViewfinder && state.activeSheet == ActiveSheet.NONE) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp)
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    ObsidianBlack.copy(alpha = 0.56f),
                                    ObsidianBlack.copy(alpha = 0.88f)
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Quick Preset Strip in Simple mode
                    if (state.uiMode == UiMode.SIMPLE) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(presets.take(8), key = { it.id }) { preset ->
                                val active = state.settings.activePresetId == preset.id
                                val presetAccent = Color(preset.accentHex)
                                FilterChip(
                                    selected = active,
                                    onClick = { viewModel.applyPreset(preset) },
                                    label = { Text(preset.name, style = MaterialTheme.typography.labelSmall) },
                                    colors = liquidGlassChipColors(presetAccent),
                                    border = liquidGlassChipBorder(active, presetAccent)
                                )
                            }
                        }
                    }

                    // Pro/Expert Manual Control Dial Dock
                    if (state.uiMode != UiMode.SIMPLE) {
                        ManualControlDock(
                            settings = state.settings,
                            lens = state.activeLens,
                            activeDialKey = state.activeDialKey,
                            onSelectDial = { viewModel.selectDial(it) },
                            onUpdateParam = { k, v -> viewModel.updateParam(k, v) },
                            onToggleAutoExp = { viewModel.toggleAutoExposure() },
                            onToggleAutoWb = { viewModel.toggleAutoWhiteBalance() },
                            onToggleAutoFocus = { viewModel.toggleAutoFocus() },
                            onToggleAeLock = { viewModel.toggleAeLock() },
                            onToggleAwbLock = { viewModel.toggleAwbLock() }
                        )
                    }

                    // Quick Tool Bar: AI, Ref Match, Grade, Presets, Controls, Diagnostics
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StudioToolChip(Icons.Default.AutoAwesome, "AI", AmberGold, "tool_ai", Modifier.weight(1f)) {
                            viewModel.openSheet(ActiveSheet.AI_OPERATOR)
                        }
                        StudioToolChip(Icons.Default.Style, "Ref", OpticalCyan, "tool_ref", Modifier.weight(1f)) {
                            viewModel.openSheet(ActiveSheet.REFERENCE_MATCH)
                        }
                        StudioToolChip(Icons.Default.Palette, "Grade", InkPrimary, "tool_grade", Modifier.weight(1f)) {
                            viewModel.openSheet(ActiveSheet.COLOR_GRADE)
                        }
                        StudioToolChip(Icons.Default.PhotoLibrary, "Presets", InkPrimary, "tool_presets", Modifier.weight(1f)) {
                            viewModel.openSheet(ActiveSheet.PRESETS)
                        }
                        if (state.uiMode == UiMode.EXPERT) {
                            StudioToolChip(Icons.Default.Tune, "112+", SignalEmerald, "tool_registry", Modifier.weight(1f)) {
                                viewModel.openSheet(ActiveSheet.REGISTRY)
                            }
                            StudioToolChip(Icons.Default.Speed, "Diag", AmberGold, "tool_diag", Modifier.weight(1f)) {
                                viewModel.openSheet(ActiveSheet.DIAGNOSTICS)
                            }
                        } else {
                            StudioToolChip(Icons.Default.Refresh, "Reset", InkSecondary, "tool_reset", Modifier.weight(1f)) {
                                viewModel.resetAllSettings()
                            }
                        }
                    }

                    // Floating Liquid Glass Capture Mode Pill Track
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        LiquidGlassSurface(shape = CircleShape) {
                            Row(
                                modifier = Modifier.padding(3.dp),
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val labels = listOf(
                                    CaptureMode.NIGHT to "NIGHT",
                                    CaptureMode.HDR_PLUS to "HDR+",
                                    CaptureMode.PHOTO to "PHOTO",
                                    CaptureMode.BURST to "BURST",
                                    CaptureMode.VIDEO to "VIDEO"
                                )
                                labels.forEach { (mode, title) ->
                                    val selected = state.captureMode == mode
                                    val accent = if (mode == CaptureMode.VIDEO) CinemaRed else AmberGold
                                    val bg by animateColorAsState(
                                        targetValue = if (selected) accent.copy(alpha = 0.22f) else Color.Transparent,
                                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                        label = "capture_mode_bg"
                                    )
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(bg)
                                            .then(
                                                if (selected) Modifier.border(0.8.dp, accent.copy(alpha = 0.72f), CircleShape)
                                                else Modifier
                                            )
                                            .clickable { viewModel.setCaptureMode(mode) }
                                            .padding(horizontal = 11.dp, vertical = 6.dp)
                                            .testTag("capture_mode_${mode.name.lowercase()}")
                                    ) {
                                        Text(
                                            text = title,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (selected) accent else InkMuted,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Prominent Apple-inspired Liquid Glass Shutter Deck
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Gallery Thumbnail Glass Squircle
                        LiquidGlassSurface(
                            shape = RoundedCornerShape(16.dp),
                            elevated = true,
                            modifier = Modifier
                                .size(56.dp)
                                .clickable { viewModel.openSheet(ActiveSheet.GALLERY) }
                                .testTag("gallery_thumb_btn")
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                val last = state.lastGradedBitmap
                                if (last != null) {
                                    Image(
                                        bitmap = last.asImageBitmap(),
                                        contentDescription = "Open recent captures",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(Icons.Default.PhotoLibrary, contentDescription = "Open gallery", tint = InkSecondary)
                                }
                            }
                        }

                        // Prominent Multi-Ring Liquid Glass Shutter / Record Button
                        val isVideo = state.captureMode == CaptureMode.VIDEO
                        val coreSize by animateDpAsState(
                            targetValue = when {
                                state.isRecording -> 28.dp
                                state.isCapturing -> 48.dp
                                else -> 60.dp
                            },
                            animationSpec = spring(stiffness = Spring.StiffnessMedium),
                            label = "shutter_core_size"
                        )
                        val ringColor = if (isVideo) CinemaRed else AmberGold.copy(alpha = 0.92f)
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(82.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            Color.White.copy(alpha = 0.16f),
                                            ObsidianBlack.copy(alpha = 0.68f)
                                        )
                                    )
                                )
                                .border(
                                    BorderStroke(
                                        2.6.dp,
                                        Brush.verticalGradient(
                                            listOf(
                                                Color.White.copy(alpha = 0.92f),
                                                ringColor,
                                                Color.White.copy(alpha = 0.55f)
                                            )
                                        )
                                    ),
                                    CircleShape
                                )
                                .clickable(enabled = !state.isCapturing) {
                                    if (hasCameraPermission && !hasStoragePermission && Build.VERSION.SDK_INT <= Build.VERSION_CODES.Q) {
                                        storagePermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                                    } else {
                                        viewModel.captureShutter()
                                    }
                                }
                                .padding(7.dp)
                                .testTag("shutter_button")
                        ) {
                            if (state.isCapturing) {
                                CircularProgressIndicator(color = AmberGold, strokeWidth = 3.dp, modifier = Modifier.size(34.dp))
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(coreSize)
                                        .clip(if (state.isRecording) RoundedCornerShape(9.dp) else CircleShape)
                                        .background(
                                            if (isVideo) {
                                                Brush.verticalGradient(listOf(Color(0xFFF87171), CinemaRed))
                                            } else {
                                                Brush.verticalGradient(listOf(Color.White, Color(0xFFE6E9F0)))
                                            }
                                        )
                                        .border(
                                            0.8.dp,
                                            if (isVideo) Color.White.copy(alpha = 0.35f) else AmberRimHighlight.copy(alpha = 0.35f),
                                            if (state.isRecording) RoundedCornerShape(9.dp) else CircleShape
                                        )
                                )
                            }
                        }

                        // Frosted Glass Switch Lens Button
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(Brush.verticalGradient(listOf(GlassCapsuleTop, GlassCapsuleBottom)))
                                .border(
                                    BorderStroke(0.9.dp, Brush.verticalGradient(listOf(GlassRimTop, GlassRimMid, GlassRimBottom))),
                                    CircleShape
                                )
                        ) {
                            IconButton(
                                onClick = { viewModel.switchCamera() },
                                modifier = Modifier.size(56.dp).testTag("switch_camera_btn")
                            ) {
                                Icon(
                                    Icons.Default.Cameraswitch,
                                    contentDescription = stringResource(R.string.action_switch_camera),
                                    tint = InkPrimary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }

            // =============== LAYER 4: MODAL LIQUID GLASS STUDIO SHEETS ===============
            AnimatedVisibility(
                visible = state.activeSheet != ActiveSheet.NONE,
                enter = slideInVertically { it / 2 } + fadeIn(spring(stiffness = Spring.StiffnessMediumLow)),
                exit = slideOutVertically { it / 2 } + fadeOut(spring(stiffness = Spring.StiffnessMediumLow)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.navigationBars)
            ) {
                AnimatedContent(targetState = state.activeSheet, label = "sheet_content") { sheet ->
                    when (sheet) {
                        ActiveSheet.COLOR_GRADE -> ColorGradingPanel(
                            settings = state.settings,
                            builtInLuts = state.builtInLuts,
                            activeLut = state.activeLut,
                            onUpdateParam = { k, v -> viewModel.updateParam(k, v) },
                            onUpdateWheel = { r, w -> viewModel.updateColorWheel(r, w) },
                            onUpdateCurve = { c, p -> viewModel.updateCurve(c, p) },
                            onUpdateHsl = { i, h -> viewModel.updateHslChannel(i, h) },
                            onSelectLut = { viewModel.selectLut(it) },
                            onImportCube = { lutPickerLauncher.launch(arrayOf("*/*")) },
                            onToggleCompare = { viewModel.toggleBeforeAfter() },
                            onClose = { viewModel.closeSheet() }
                        )
                        ActiveSheet.PRESETS -> PresetsSheet(
                            presets = presets,
                            activePresetId = state.settings.activePresetId,
                            presetIntensity = state.settings.presetIntensity,
                            onApplyPreset = { viewModel.applyPreset(it) },
                            onIntensityChange = { viewModel.setPresetIntensity(it) },
                            onBlendPresets = { a, b, f -> viewModel.blendTwoPresets(a, b, f) },
                            onSaveCurrentPreset = { name -> viewModel.saveCurrentAsPreset(name) },
                            onRenamePreset = { id, name -> viewModel.renamePreset(id, name) },
                            onDuplicatePreset = { viewModel.duplicatePreset(it) },
                            onDeletePreset = { viewModel.deletePreset(it) },
                            onExportPresetJson = { viewModel.exportPresetJson(it) },
                            onImportPresetJson = { viewModel.importPresetJson(it) },
                            onPickQrPhoto = {
                                qrPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onCopiedJson = { viewModel.onPresetJsonCopied() },
                            onClose = { viewModel.closeSheet() }
                        )
                        ActiveSheet.AI_OPERATOR -> AiOperatorSheet(
                            aiState = state.aiState,
                            lastRecipe = state.lastAppliedRecipe,
                            aiConfig = state.aiConfig,
                            connectionTestStatus = state.connectionTestStatus,
                            fetchedModels = state.fetchedAiModels,
                            isFetchingModels = state.isFetchingAiModels,
                            canUndo = state.canUndo,
                            onSubmitPrompt = { viewModel.submitAiPrompt(it) },
                            onUndo = { viewModel.undo() },
                            onSaveRecipePreset = { title -> viewModel.saveCurrentAsPreset(title, "AI Recipes") },
                            onSaveAiConfig = { cfg, key -> viewModel.saveAiConfig(cfg, key) },
                            onTestConnection = { cfg, key -> viewModel.testAiConnection(cfg, key) },
                            onFetchModels = { cfg, key -> viewModel.fetchAiModels(cfg, key) },
                            onClose = { viewModel.closeSheet() }
                        )
                        ActiveSheet.REFERENCE_MATCH -> ReferencePhotoSheet(
                            referenceBitmap = state.referenceBitmap,
                            matchMode = state.referenceMatchMode,
                            strength = state.referenceStrength,
                            aiState = state.aiState,
                            lastRecipe = state.lastAppliedRecipe,
                            onPickFromGallery = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onUseLastCapture = { viewModel.useLastCaptureAsReference() },
                            onSelectMatchMode = { viewModel.setReferenceMatchMode(it) },
                            onStrengthChange = { viewModel.setReferenceStrength(it) },
                            onAnalyze = { note -> viewModel.analyzeReferencePhoto(note) },
                            onSaveAsPreset = { title -> viewModel.saveCurrentAsPreset(title, "Reference Match") },
                            onClose = { viewModel.closeSheet() }
                        )
                        ActiveSheet.REGISTRY -> ExpertRegistrySheet(
                            settings = state.settings,
                            lens = state.activeLens,
                            onUpdateParam = { k, v -> viewModel.updateParam(k, v) },
                            onClose = { viewModel.closeSheet() }
                        )
                        ActiveSheet.DIAGNOSTICS -> DiagnosticsSheet(
                            activeLens = state.activeLens,
                            allLenses = state.availableLenses,
                            telemetry = state.telemetry,
                            experimental4kUnlocked = state.experimental4kUnlocked,
                            onToggle4kExperiment = { viewModel.setExperimental4kUnlocked(it) },
                            onRunBenchmark = { viewModel.runDiagnosticBenchmark() },
                            onClose = { viewModel.closeSheet() }
                        )
                        ActiveSheet.GALLERY -> GalleryCompareSheet(
                            captures = state.captures,
                            lastOriginal = state.lastOriginalBitmap,
                            lastGraded = state.lastGradedBitmap,
                            onClose = { viewModel.closeSheet() }
                        )
                        ActiveSheet.NONE -> Spacer(Modifier.height(1.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioToolChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color,
    tag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .height(48.dp)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(GlassCapsuleTop, GlassCapsuleBottom)))
            .border(
                BorderStroke(0.8.dp, Brush.verticalGradient(listOf(GlassRimTop, GlassRimMid, GlassRimBottom))),
                shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp)
            .testTag(tag)
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(18.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = InkPrimary, maxLines = 1)
    }
}

@Composable
private fun PermissionRationaleCard(
    onGrant: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    LiquidGlassSurface(
        shape = RoundedCornerShape(24.dp),
        accentBorder = AmberGold,
        elevated = true,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(stringResource(R.string.permission_camera_title), style = MaterialTheme.typography.headlineSmall, color = AmberGold)
            Text(
                stringResource(R.string.permission_camera_rationale),
                style = MaterialTheme.typography.bodyMedium,
                color = InkSecondary,
                textAlign = TextAlign.Center
            )
            Button(
                onClick = onGrant,
                colors = ButtonDefaults.buttonColors(containerColor = AmberGold, contentColor = ObsidianBlack),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("grant_camera_perm_btn")
            ) {
                Text(stringResource(R.string.permission_grant), fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = onOpenSettings,
                border = BorderStroke(1.dp, GlassRimTop),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Text(stringResource(R.string.permission_open_settings), color = InkPrimary)
            }
        }
    }
}
