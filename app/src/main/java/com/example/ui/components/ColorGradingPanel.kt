package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.gl.StillGradingProcessor
import com.example.model.AdjustmentRegistry
import com.example.model.CameraSettings
import com.example.model.ColorWheelState
import com.example.model.HslChannel
import com.example.model.LutProfile
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CinemaRed
import com.example.ui.theme.GlassRimMid
import com.example.ui.theme.GlassRimTop
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.SignalEmerald
import kotlin.math.roundToInt
import kotlin.math.sqrt

private val hslBandColors = listOf(
    "Red" to Color(0xFFEF4444),
    "Org" to Color(0xFFF97316),
    "Yel" to Color(0xFFEAB308),
    "Grn" to Color(0xFF22C55E),
    "Cyn" to Color(0xFF06B6D4),
    "Blu" to Color(0xFF3B82F6),
    "Pur" to Color(0xFF8B5CF6),
    "Mag" to Color(0xFFEC4899)
)

/**
 * Liquid Glass Color Grading Studio with expandable categorized tone panels,
 * interactive 3-Way Color Wheels, 8-band HSL Mix, draggable RGB Tone Curves,
 * Optical Effects, and 3D .cube LUT import & blending.
 */
@Composable
fun ColorGradingPanel(
    settings: CameraSettings,
    builtInLuts: List<LutProfile>,
    activeLut: LutProfile?,
    onUpdateParam: (String, Float) -> Unit,
    onUpdateWheel: (Int, ColorWheelState) -> Unit,
    onUpdateCurve: (Int, List<Float>) -> Unit,
    onUpdateHsl: (Int, HslChannel) -> Unit,
    onSelectLut: (LutProfile?) -> Unit,
    onImportCube: () -> Unit,
    onToggleCompare: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    var tabIdx by remember { mutableIntStateOf(0) }
    val tabs = listOf("Tone", "Wheels", "HSL", "Curves", "FX & LUT")

    LiquidGlassSheetContainer(modifier = modifier) {
        Column(modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
            LiquidGlassSheetHeader(
                title = "Color Grading Studio",
                subtitle = "Real-time GPU grade · Tap value label to reset",
                icon = Icons.Default.Palette,
                iconTint = AmberGold,
                closeTag = "close_grading_btn",
                closeContentDescription = "Close grading panel",
                onClose = onClose,
                extraActions = {
                    IconButton(onClick = onToggleCompare, modifier = Modifier.testTag("grading_compare_btn")) {
                        Icon(
                            Icons.Default.Compare,
                            contentDescription = "Before/After split compare",
                            tint = if (settings.showBeforeAfter) AmberGold else InkMuted
                        )
                    }
                }
            )

            SecondaryTabRow(
                selectedTabIndex = tabIdx,
                containerColor = ObsidianBlack.copy(alpha = 0.45f),
                contentColor = AmberGold,
                indicator = {
                    TabRowDefaults.SecondaryIndicator(
                        modifier = Modifier.tabIndicatorOffset(tabIdx, matchContentSize = false),
                        color = AmberGold
                    )
                }
            ) {
                tabs.forEachIndexed { idx, label ->
                    Tab(
                        selected = tabIdx == idx,
                        onClick = { tabIdx = idx },
                        text = {
                            Text(
                                label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (tabIdx == idx) AmberGold else InkMuted,
                                fontWeight = if (tabIdx == idx) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(286.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (tabIdx) {
                    0 -> ToneSlidersSection(settings, onUpdateParam)
                    1 -> ColorWheelsSection(settings, onUpdateWheel)
                    2 -> HslMixSection(settings, onUpdateHsl)
                    3 -> ToneCurveSection(settings, onUpdateCurve, onUpdateParam)
                    4 -> FxAndLutSection(settings, builtInLuts, activeLut, onUpdateParam, onSelectLut, onImportCube)
                }
            }
        }
    }
}

@Composable
private fun ToneSlidersSection(
    settings: CameraSettings,
    onUpdateParam: (String, Float) -> Unit
) {
    var expandExposure by remember { mutableStateOf(true) }
    var expandColor by remember { mutableStateOf(true) }

    val lightKeys = listOf(
        "exp_brightness", "tone_contrast", "tone_highlights", "tone_shadows",
        "tone_whites", "tone_blacks", "tone_gamma", "tone_midtones",
        "tone_fade", "tone_rolloff"
    )
    val colorKeys = listOf(
        "wb_warmth_preview", "wb_tint", "col_saturation",
        "col_vibrance", "wb_skin_protect", "col_mono_mix"
    )

    LiquidGlassAccordionCard(
        title = "Light & Dynamic Range",
        subtitle = "Exposure, highlights, shadows & film rolloff",
        expanded = expandExposure,
        onToggle = { expandExposure = !expandExposure },
        accentColor = AmberGold
    ) {
        lightKeys.forEach { key ->
            val def = AdjustmentRegistry.byKey(key) ?: return@forEach
            GradingSliderRow(
                label = def.label,
                value = settings[key],
                min = def.min,
                max = def.max,
                formatted = def.formatValue(settings[key]),
                onValueChange = { onUpdateParam(key, it) },
                onReset = { onUpdateParam(key, def.default) }
            )
        }
    }

    LiquidGlassAccordionCard(
        title = "Warmth & Color Balance",
        subtitle = "Temperature, vibrance, skin protection & mono mix",
        expanded = expandColor,
        onToggle = { expandColor = !expandColor },
        accentColor = OpticalCyan
    ) {
        colorKeys.forEach { key ->
            val def = AdjustmentRegistry.byKey(key) ?: return@forEach
            GradingSliderRow(
                label = def.label,
                value = settings[key],
                min = def.min,
                max = def.max,
                formatted = def.formatValue(settings[key]),
                onValueChange = { onUpdateParam(key, it) },
                onReset = { onUpdateParam(key, def.default) }
            )
        }
    }
}

@Composable
private fun ColorWheelsSection(
    settings: CameraSettings,
    onUpdateWheel: (Int, ColorWheelState) -> Unit
) {
    var activeRegion by remember { mutableIntStateOf(0) }
    val regions = listOf("Shadows", "Midtones", "Highlights")
    val activeWheel = when (activeRegion) {
        0 -> settings.shadowWheel
        1 -> settings.midtoneWheel
        else -> settings.highlightWheel
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        regions.forEachIndexed { idx, name ->
            val selected = activeRegion == idx
            FilterChip(
                selected = selected,
                onClick = { activeRegion = idx },
                label = { Text(name, style = MaterialTheme.typography.labelMedium) },
                colors = liquidGlassChipColors(AmberGold),
                border = liquidGlassChipBorder(selected, AmberGold),
                modifier = Modifier.weight(1f)
            )
        }
    }

    LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            InteractiveColorWheel(
                state = activeWheel,
                onChange = { onUpdateWheel(activeRegion, it) },
                modifier = Modifier.size(156.dp)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    regions[activeRegion],
                    style = MaterialTheme.typography.titleMedium,
                    color = AmberGold
                )
                Text(
                    String.format(java.util.Locale.US, "X %+.2f  Y %+.2f", activeWheel.x, activeWheel.y),
                    style = MaterialTheme.typography.labelMedium,
                    color = InkPrimary
                )
                GradingSliderRow(
                    label = "Luminance",
                    value = activeWheel.luminance,
                    min = -1f,
                    max = 1f,
                    formatted = String.format(java.util.Locale.US, "%+.0f", activeWheel.luminance * 100f),
                    onValueChange = { onUpdateWheel(activeRegion, activeWheel.copy(luminance = it)) },
                    onReset = { onUpdateWheel(activeRegion, activeWheel.copy(luminance = 0f)) }
                )
                OutlinedButton(
                    onClick = { onUpdateWheel(activeRegion, ColorWheelState()) },
                    border = BorderStroke(0.9.dp, GlassRimTop),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp), tint = InkPrimary)
                    Spacer(Modifier.width(6.dp))
                    Text("Reset Wheel", style = MaterialTheme.typography.labelMedium, color = InkPrimary)
                }
            }
        }
    }
}

@Composable
private fun InteractiveColorWheel(
    state: ColorWheelState,
    onChange: (ColorWheelState) -> Unit,
    modifier: Modifier = Modifier
) {
    val hueStops = remember {
        (0..12).map { i -> Color.hsv((i * 30f) % 360f, 0.85f, 1f) }
    }
    Canvas(
        modifier = modifier
            .clip(CircleShape)
            .pointerInput(state.luminance) {
                detectDragGestures { change, _ ->
                    change.consume()
                    val r = (size.width / 2f).coerceAtLeast(1f)
                    val dx = (change.position.x - r) / r
                    val dy = (change.position.y - r) / r
                    val dist = sqrt(dx * dx + dy * dy).coerceAtLeast(1f)
                    val nx = (dx / dist).let { if (it.isFinite()) it.coerceIn(-1f, 1f) else 0f }
                    val ny = (dy / dist).let { if (it.isFinite()) it.coerceIn(-1f, 1f) else 0f }
                    onChange(state.copy(x = nx, y = ny))
                }
            }
    ) {
        val r = size.minDimension / 2f
        val center = Offset(size.width / 2f, size.height / 2f)
        drawCircle(brush = Brush.sweepGradient(hueStops, center), radius = r)
        drawCircle(
            brush = Brush.radialGradient(listOf(Color.White.copy(alpha = 0.85f), Color.Transparent), center, r),
            radius = r
        )
        drawCircle(color = GlassRimTop, radius = r, style = Stroke(2.dp.toPx()))
        drawLine(Color.Black.copy(alpha = 0.25f), Offset(center.x - r, center.y), Offset(center.x + r, center.y), 1f)
        drawLine(Color.Black.copy(alpha = 0.25f), Offset(center.x, center.y - r), Offset(center.x, center.y + r), 1f)

        val px = center.x + state.x * (r - 10.dp.toPx())
        val py = center.y + state.y * (r - 10.dp.toPx())
        drawCircle(Color.Black, radius = 9.dp.toPx(), center = Offset(px, py))
        drawCircle(AmberGold, radius = 6.dp.toPx(), center = Offset(px, py))
    }
}

@Composable
private fun HslMixSection(
    settings: CameraSettings,
    onUpdateHsl: (Int, HslChannel) -> Unit
) {
    var bandIdx by remember { mutableIntStateOf(0) }
    val band = settings.hslChannels.getOrElse(bandIdx) { HslChannel() }
    val (name, swatch) = hslBandColors[bandIdx]

    LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                hslBandColors.forEachIndexed { idx, (_, color) ->
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(44.dp)
                            .clip(CircleShape)
                            .clickable { bandIdx = idx }
                    ) {
                        Box(
                            modifier = Modifier
                                .size(if (idx == bandIdx) 28.dp else 20.dp)
                                .background(color, CircleShape)
                                .border(
                                    if (idx == bandIdx) 2.dp else 1.dp,
                                    if (idx == bandIdx) Color.White else GlassRimTop,
                                    CircleShape
                                )
                        )
                    }
                }
            }

            Text("$name Channel Mix", style = MaterialTheme.typography.titleSmall, color = swatch)
            GradingSliderRow(
                label = "Hue",
                value = band.hue,
                min = -30f,
                max = 30f,
                formatted = String.format(java.util.Locale.US, "%+.0f°", band.hue),
                onValueChange = { onUpdateHsl(bandIdx, band.copy(hue = it)) },
                onReset = { onUpdateHsl(bandIdx, band.copy(hue = 0f)) }
            )
            GradingSliderRow(
                label = "Saturation",
                value = band.saturation,
                min = -1f,
                max = 1f,
                formatted = String.format(java.util.Locale.US, "%+.0f%%", band.saturation * 100f),
                onValueChange = { onUpdateHsl(bandIdx, band.copy(saturation = it)) },
                onReset = { onUpdateHsl(bandIdx, band.copy(saturation = 0f)) }
            )
            GradingSliderRow(
                label = "Luminance",
                value = band.luminance,
                min = -1f,
                max = 1f,
                formatted = String.format(java.util.Locale.US, "%+.0f%%", band.luminance * 100f),
                onValueChange = { onUpdateHsl(bandIdx, band.copy(luminance = it)) },
                onReset = { onUpdateHsl(bandIdx, band.copy(luminance = 0f)) }
            )
        }
    }
}

@Composable
private fun ToneCurveSection(
    settings: CameraSettings,
    onUpdateCurve: (Int, List<Float>) -> Unit,
    onUpdateParam: (String, Float) -> Unit
) {
    var channel by remember { mutableIntStateOf(0) }
    val labels = listOf("Master" to Color.White, "Red" to CinemaRed, "Green" to SignalEmerald, "Blue" to OpticalCyan)
    val activePts = when (channel) {
        0 -> settings.curves.master
        1 -> settings.curves.red
        2 -> settings.curves.green
        else -> settings.curves.blue
    }
    val activeColor = labels[channel].second

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        labels.forEachIndexed { idx, (label, col) ->
            val selected = channel == idx
            FilterChip(
                selected = selected,
                onClick = { channel = idx },
                label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                colors = liquidGlassChipColors(col),
                border = liquidGlassChipBorder(selected, col),
                modifier = Modifier.weight(1f)
            )
        }
    }

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(140.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(ObsidianBlack.copy(alpha = 0.8f))
            .border(0.9.dp, GlassRimTop, RoundedCornerShape(14.dp))
            .pointerInput(channel, activePts) {
                detectDragGestures { change, _ ->
                    change.consume()
                    val nx = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    val ny = (1f - change.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                    val nearestNode = (nx * 4f).roundToInt().coerceIn(0, (activePts.size - 1).coerceAtLeast(0))
                    if (activePts.isNotEmpty()) {
                        val mutable = activePts.toMutableList()
                        mutable[nearestNode] = ny
                        onUpdateCurve(channel, mutable)
                    }
                }
            }
    ) {
        val w = size.width; val h = size.height
        for (i in 1..3) {
            drawLine(GlassRimMid, Offset(w * i / 4f, 0f), Offset(w * i / 4f, h), 1f)
            drawLine(GlassRimMid, Offset(0f, h * i / 4f), Offset(w, h * i / 4f), 1f)
        }
        drawLine(Color.White.copy(alpha = 0.16f), Offset(0f, h), Offset(w, 0f), 1.5f)
        val lut = StillGradingProcessor.sampleCurveLut(activePts)
        val path = Path().apply {
            for (i in 0 until 256) {
                val x = w * i / 255f
                val y = h * (1f - lut[i])
                if (i == 0) moveTo(x, y) else lineTo(x, y)
            }
        }
        drawPath(path, color = activeColor, style = Stroke(width = 2.6.dp.toPx()))
        activePts.forEachIndexed { idx, v ->
            val x = w * idx / 4f
            val y = h * (1f - v)
            drawCircle(ObsidianBlack, radius = 6.dp.toPx(), center = Offset(x, y))
            drawCircle(activeColor, radius = 4.dp.toPx(), center = Offset(x, y))
        }
    }

    val def = AdjustmentRegistry.byKey("tone_curve_strength")!!
    GradingSliderRow(
        label = "Curve Mix",
        value = settings["tone_curve_strength"],
        min = def.min,
        max = def.max,
        formatted = def.formatValue(settings["tone_curve_strength"]),
        onValueChange = { onUpdateParam("tone_curve_strength", it) },
        onReset = { onUpdateCurve(channel, listOf(0f, 0.25f, 0.5f, 0.75f, 1f)) }
    )
}

@Composable
private fun FxAndLutSection(
    settings: CameraSettings,
    builtInLuts: List<LutProfile>,
    activeLut: LutProfile?,
    onUpdateParam: (String, Float) -> Unit,
    onSelectLut: (LutProfile?) -> Unit,
    onImportCube: () -> Unit
) {
    var expandLuts by remember { mutableStateOf(true) }
    var expandFx by remember { mutableStateOf(true) }

    LiquidGlassAccordionCard(
        title = "3D .cube LUTs",
        subtitle = activeLut?.let { "${it.name} (${it.size}³ active)" } ?: "Film & cinema 3D color profiles",
        expanded = expandLuts,
        onToggle = { expandLuts = !expandLuts },
        accentColor = OpticalCyan
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            OutlinedButton(
                onClick = onImportCube,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = AmberGold),
                border = BorderStroke(0.9.dp, AmberGold.copy(alpha = 0.8f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("import_cube_lut_btn")
            ) {
                Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Import .cube", style = MaterialTheme.typography.labelMedium)
            }
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                FilterChip(
                    selected = activeLut == null,
                    onClick = { onSelectLut(null) },
                    label = { Text("None", style = MaterialTheme.typography.labelSmall) },
                    colors = liquidGlassChipColors(AmberGold),
                    border = liquidGlassChipBorder(activeLut == null, AmberGold)
                )
            }
            items(builtInLuts) { lut ->
                val selected = activeLut?.name == lut.name
                FilterChip(
                    selected = selected,
                    onClick = { onSelectLut(lut) },
                    label = { Text(lut.name, style = MaterialTheme.typography.labelSmall) },
                    colors = liquidGlassChipColors(OpticalCyan),
                    border = liquidGlassChipBorder(selected, OpticalCyan)
                )
            }
        }

        if (activeLut != null) {
            val def = AdjustmentRegistry.byKey("col_lut_intensity")!!
            GradingSliderRow(
                label = "LUT Intensity (${activeLut.size}³)",
                value = settings["col_lut_intensity"],
                min = 0f,
                max = 1f,
                formatted = def.formatValue(settings["col_lut_intensity"]),
                onValueChange = { onUpdateParam("col_lut_intensity", it) },
                onReset = { onUpdateParam("col_lut_intensity", 1f) }
            )
        }
    }

    val fxKeys = listOf(
        "det_sharpen", "det_clarity", "det_dehaze",
        "fx_vignette", "fx_grain_amount", "fx_bloom",
        "fx_halation", "fx_chromatic_ab", "fx_film_stock"
    )
    LiquidGlassAccordionCard(
        title = "Optical & Film Finishing",
        subtitle = "Clarity, grain, halation, bloom & film stock",
        expanded = expandFx,
        onToggle = { expandFx = !expandFx },
        accentColor = AmberGold
    ) {
        fxKeys.forEach { key ->
            val def = AdjustmentRegistry.byKey(key) ?: return@forEach
            GradingSliderRow(
                label = def.label,
                value = settings[key],
                min = def.min,
                max = def.max,
                formatted = def.formatValue(settings[key]),
                onValueChange = { onUpdateParam(key, it) },
                onReset = { onUpdateParam(key, def.default) }
            )
        }
    }
}

@Composable
fun GradingSliderRow(
    label: String,
    value: Float,
    min: Float,
    max: Float,
    formatted: String,
    onValueChange: (Float) -> Unit,
    onReset: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onReset),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = InkPrimary)
            Text(formatted, style = MaterialTheme.typography.labelMedium, color = AmberGold, fontWeight = FontWeight.SemiBold)
        }
        Slider(
            value = value.coerceIn(min, max),
            onValueChange = onValueChange,
            valueRange = min..max,
            colors = liquidGlassSliderColors(AmberGold),
            modifier = Modifier.fillMaxWidth().height(30.dp)
        )
    }
}
