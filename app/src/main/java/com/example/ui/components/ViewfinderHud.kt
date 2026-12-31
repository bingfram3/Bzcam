package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.camera.LiveExposureReadout
import com.example.model.CameraSettings
import com.example.model.GuideOverlay
import com.example.model.HistogramData
import com.example.model.LensCapabilities
import com.example.model.PerformanceTelemetry
import com.example.ui.theme.AmberGold
import com.example.ui.theme.AmberRimHighlight
import com.example.ui.theme.CinemaRed
import com.example.ui.theme.GlassCapsuleBottom
import com.example.ui.theme.GlassCapsuleTop
import com.example.ui.theme.GlassRimBottom
import com.example.ui.theme.GlassRimMid
import com.example.ui.theme.GlassRimTop
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.SignalEmerald
import java.util.Locale
import kotlin.math.abs

/**
 * Floating Liquid Glass precision telemetry capsule showing live lens, FPS, shutter,
 * ISO, WB Kelvin, thermal state dot, and battery pill.
 */
@Composable
fun ProTelemetryHud(
    lens: LensCapabilities,
    readout: LiveExposureReadout,
    settings: CameraSettings,
    telemetry: PerformanceTelemetry,
    isRecording: Boolean,
    recordingSeconds: Int,
    onTapMetric: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val shutterStr = formatShutter(readout.shutterNs, settings)
    val isoVal = if (settings.autoExposure) readout.iso else settings["exp_iso"].toInt()
    val wbVal = if (settings.autoWhiteBalance) readout.kelvinApprox else settings["wb_kelvin"].toInt()
    val thermalColor = when {
        telemetry.thermalLevel >= 3 -> CinemaRed
        telemetry.thermalLevel >= 2 -> AmberGold
        else -> SignalEmerald
    }

    LiquidGlassSurface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        accentBorder = if (isRecording) CinemaRed else null
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            HudMetricCell(
                label = "LENS",
                value = lens.lensLabel.substringBefore(" "),
                accent = InkPrimary,
                onClick = { onTapMetric("lens") }
            )
            HudDivider()
            HudMetricCell(
                label = "FPS",
                value = if (telemetry.previewFps > 0f) String.format(Locale.US, "%.0f", telemetry.previewFps) else "${settings["vid_fps"].toInt()}",
                accent = OpticalCyan,
                onClick = { onTapMetric("diag") }
            )
            HudDivider()
            val shutterAngleStr = formatShutterAngle(readout.shutterNs, settings)
            HudMetricCell(
                label = if (settings["vid_shutter_angle"] >= 0.5f) "SS · $shutterAngleStr" else "SS",
                value = shutterStr,
                accent = if (!settings.autoExposure) AmberGold else InkPrimary,
                onClick = { onTapMetric("exp_shutter_sec") }
            )
            HudDivider()
            if (isRecording) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(CinemaRed.copy(alpha = 0.24f))
                        .border(0.9.dp, CinemaRed.copy(alpha = 0.85f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .background(CinemaRed, CircleShape)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = String.format(Locale.US, "%02d:%02d", recordingSeconds / 60, recordingSeconds % 60),
                        style = MaterialTheme.typography.labelMedium,
                        color = InkPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
            } else {
                HudMetricCell(
                    label = "ISO",
                    value = isoVal.toString(),
                    accent = if (!settings.autoExposure) AmberGold else InkPrimary,
                    onClick = { onTapMetric("exp_iso") }
                )
            }
            HudDivider()
            HudMetricCell(
                label = "WB",
                value = "${wbVal}K",
                accent = if (!settings.autoWhiteBalance) OpticalCyan else InkPrimary,
                onClick = { onTapMetric("wb_kelvin") }
            )
            HudDivider()
            Column(
                horizontalAlignment = Alignment.End,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onTapMetric("diag") }
                    .padding(horizontal = 5.dp, vertical = 3.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .background(thermalColor, CircleShape)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "${telemetry.batteryPercent}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = InkPrimary,
                        fontWeight = FontWeight.Medium
                    )
                }
                Text(
                    text = String.format(Locale.US, "%.0f°C", telemetry.batteryTempC),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                    color = InkMuted
                )
            }
        }
    }
}

@Composable
private fun HudDivider() {
    Box(
        modifier = Modifier
            .width(0.6.dp)
            .height(20.dp)
            .background(Color.White.copy(alpha = 0.12f))
    )
}

@Composable
private fun HudMetricCell(
    label: String,
    value: String,
    accent: Color,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 3.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, letterSpacing = 0.8.sp),
            color = InkMuted
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = accent,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
fun RgbHistogramWidget(
    histogram: HistogramData,
    modifier: Modifier = Modifier
) {
    LiquidGlassSurface(
        modifier = modifier
            .width(114.dp)
            .height(50.dp),
        shape = RoundedCornerShape(12.dp)
    ) {
        Box(modifier = Modifier.fillMaxSize().padding(5.dp)) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                drawChannel(histogram.red, Color(0x99EF4444), w, h)
                drawChannel(histogram.green, Color(0x9910B981), w, h)
                drawChannel(histogram.blue, Color(0x993B82F6), w, h)
                drawLine(
                    color = Color.White.copy(alpha = 0.16f),
                    start = Offset(w * 0.5f, 0f),
                    end = Offset(w * 0.5f, h),
                    strokeWidth = 1f
                )
            }
            if (histogram.highlightClipPercent > 1.5f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(6.dp)
                        .background(CinemaRed, CircleShape)
                )
            }
            if (histogram.shadowClipPercent > 2.5f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .size(6.dp)
                        .background(OpticalCyan, CircleShape)
                )
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawChannel(
    bins: FloatArray,
    color: Color,
    w: Float,
    h: Float
) {
    if (bins.isEmpty()) return
    val path = Path().apply {
        moveTo(0f, h)
        val step = w / (bins.size - 1).coerceAtLeast(1)
        for (i in bins.indices) {
            lineTo(i * step, h - bins[i].coerceIn(0f, 1f) * h)
        }
        lineTo(w, h)
        close()
    }
    drawPath(path, color = color)
}

@Composable
fun LumaWaveformWidget(
    histogram: HistogramData,
    modifier: Modifier = Modifier
) {
    val cols = 32
    val rows = 16
    LiquidGlassSurface(
        modifier = modifier
            .width(104.dp)
            .height(50.dp)
            .testTag("luma_waveform_widget"),
        shape = RoundedCornerShape(12.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(4.dp)) {
            val cellW = size.width / cols
            val cellH = size.height / rows
            drawLine(Color.White.copy(alpha = 0.16f), Offset(0f, size.height * 0.5f), Offset(size.width, size.height * 0.5f), 0.8f)
            drawLine(AmberGold.copy(alpha = 0.22f), Offset(0f, size.height * 0.1f), Offset(size.width, size.height * 0.1f), 0.8f)
            val grid = histogram.waveformGrid
            if (grid.size == cols * rows) {
                for (r in 0 until rows) {
                    val y = size.height - (r + 1) * cellH
                    for (c in 0 until cols) {
                        val density = grid[r * cols + c]
                        if (density > 0.04f) {
                            val col = if (r >= rows - 2) AmberGold else SignalEmerald
                            drawRect(
                                color = col.copy(alpha = (0.22f + density * 0.78f).coerceIn(0f, 1f)),
                                topLeft = Offset(c * cellW, y),
                                size = Size(cellW + 0.5f, cellH + 0.5f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun VectorscopeWidget(
    histogram: HistogramData,
    modifier: Modifier = Modifier
) {
    val vsSize = 24
    Box(
        modifier = modifier
            .size(56.dp)
            .clip(CircleShape)
            .background(Brush.verticalGradient(listOf(GlassCapsuleTop, GlassCapsuleBottom)))
            .border(
                BorderStroke(0.85.dp, Brush.verticalGradient(listOf(GlassRimTop, GlassRimMid, GlassRimBottom))),
                CircleShape
            )
            .testTag("vectorscope_widget")
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(4.dp)) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val rad = minOf(cx, cy)
            drawCircle(Color.White.copy(alpha = 0.18f), radius = rad, center = Offset(cx, cy), style = Stroke(0.8f))
            drawCircle(Color.White.copy(alpha = 0.11f), radius = rad * 0.5f, center = Offset(cx, cy), style = Stroke(0.8f))
            drawLine(Color.White.copy(alpha = 0.15f), Offset(0f, cy), Offset(size.width, cy), 0.8f)
            drawLine(Color.White.copy(alpha = 0.15f), Offset(cx, 0f), Offset(cx, size.height), 0.8f)
            val ix = cx - rad * 0.54f
            val iy = cy - rad * 0.84f
            drawLine(AmberGold.copy(alpha = 0.62f), Offset(cx, cy), Offset(ix, iy), 1.3f)

            val grid = histogram.vectorscopeGrid
            if (grid.size == vsSize * vsSize) {
                val cell = size.width / vsSize
                for (y in 0 until vsSize) {
                    for (x in 0 until vsSize) {
                        val v = grid[y * vsSize + x]
                        if (v > 0.08f) {
                            drawRect(
                                color = OpticalCyan.copy(alpha = (0.28f + v * 0.72f).coerceIn(0f, 1f)),
                                topLeft = Offset(x * cell, y * cell),
                                size = Size(cell.coerceAtLeast(1.5f), cell.coerceAtLeast(1.5f))
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun StereoAudioMeterWidget(
    level: Float,
    modifier: Modifier = Modifier
) {
    LiquidGlassSurface(
        modifier = modifier
            .width(102.dp)
            .height(28.dp),
        shape = RoundedCornerShape(10.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(horizontal = 7.dp, vertical = 5.dp)) {
            val segments = 14
            val gap = 2f
            val segW = (size.width - gap * (segments - 1)) / segments
            val rowH = (size.height - 4f) / 2f
            for (ch in 0..1) {
                val lit = ((level + (if (ch == 1) 0.06f else 0f)) * segments).toInt().coerceIn(2, segments)
                val y = ch * (rowH + 4f)
                for (i in 0 until segments) {
                    val col = when {
                        i >= 12 -> CinemaRed
                        i >= 9 -> AmberGold
                        else -> SignalEmerald
                    }
                    drawRect(
                        color = if (i < lit) col else col.copy(alpha = 0.16f),
                        topLeft = Offset(i * (segW + gap), y),
                        size = Size(segW, rowH)
                    )
                }
            }
        }
    }
}

@Composable
fun CompositionGuideOverlay(
    guide: GuideOverlay,
    showLevel: Boolean,
    rollAngleDeg: Float,
    isFlatLayMode: Boolean = false,
    flatLayX: Float = 0f,
    flatLayY: Float = 0f,
    gridColorIndex: Int = 0,
    gridOpacity: Float = 0.30f,
    spiralOrientation: Int = 0,
    showPitch: Boolean = true,
    pitchAngleDeg: Float = 0f,
    showPanoramaGuide: Boolean = false,
    panoramaYawDeg: Float = 0f,
    modifier: Modifier = Modifier
) {
    val baseGridColor = when (gridColorIndex) {
        1 -> AmberGold
        2 -> OpticalCyan
        3 -> SignalEmerald
        4 -> CinemaRed
        else -> Color.White
    }
    val clampedOpacity = gridOpacity.coerceIn(0.1f, 1.0f)
    val lineColor = baseGridColor.copy(alpha = clampedOpacity)
    val accentLineColor = (if (gridColorIndex == 0) AmberGold else baseGridColor).copy(alpha = (clampedOpacity + 0.25f).coerceAtMost(0.95f))

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        when (guide) {
            GuideOverlay.THIRDS -> {
                drawLine(lineColor, Offset(w / 3f, 0f), Offset(w / 3f, h), 1.2f)
                drawLine(lineColor, Offset(w * 2f / 3f, 0f), Offset(w * 2f / 3f, h), 1.2f)
                drawLine(lineColor, Offset(0f, h / 3f), Offset(w, h / 3f), 1.2f)
                drawLine(lineColor, Offset(0f, h * 2f / 3f), Offset(w, h * 2f / 3f), 1.2f)
            }
            GuideOverlay.GOLDEN -> {
                val r = 0.382f
                drawLine(lineColor, Offset(w * r, 0f), Offset(w * r, h), 1.2f)
                drawLine(lineColor, Offset(w * (1 - r), 0f), Offset(w * (1 - r), h), 1.2f)
                drawLine(lineColor, Offset(0f, h * r), Offset(w, h * r), 1.2f)
                drawLine(lineColor, Offset(0f, h * (1 - r)), Offset(w, h * (1 - r)), 1.2f)
            }
            GuideOverlay.SPIRAL -> {
                val phi = 0.618f
                val flipX = spiralOrientation == 1 || spiralOrientation == 3
                val flipY = spiralOrientation == 2 || spiralOrientation == 3
                val divX = if (flipX) w * (1f - phi) else w * phi
                val divY = if (flipY) h * (1f - phi) else h * phi
                drawLine(lineColor, Offset(divX, 0f), Offset(divX, h), 1.1f)
                drawLine(lineColor, Offset(divX, divY), Offset(if (flipX) 0f else w, divY), 1.1f)
                val maxR = minOf(w, h) * 0.62f
                val spiral = Path()
                val steps = 72
                for (i in 0..steps) {
                    val t = i.toFloat() / steps
                    val angle = t * Math.PI * 2.5
                    val radius = maxR * (1f - t * 0.94f)
                    val dx = (kotlin.math.cos(angle) * radius).toFloat() * (if (flipX) -1f else 1f)
                    val dy = (kotlin.math.sin(angle) * radius).toFloat() * (if (flipY) -1f else 1f)
                    val px = divX + dx
                    val py = divY + dy
                    if (i == 0) spiral.moveTo(px, py) else spiral.lineTo(px, py)
                }
                drawPath(spiral, color = accentLineColor, style = Stroke(1.6f))
            }
            GuideOverlay.DIAGONALS -> {
                drawLine(lineColor, Offset(0f, h), Offset(w, 0f), 1.2f)
                drawLine(lineColor, Offset(0f, 0f), Offset(w * 0.36f, h * 0.64f), 1.1f)
                drawLine(lineColor, Offset(w, h), Offset(w * 0.64f, h * 0.36f), 1.1f)
            }
            GuideOverlay.CENTER -> {
                val cx = w / 2f; val cy = h / 2f
                drawLine(accentLineColor, Offset(cx - 24f, cy), Offset(cx + 24f, cy), 1.8f)
                drawLine(accentLineColor, Offset(cx, cy - 24f), Offset(cx, cy + 24f), 1.8f)
            }
            GuideOverlay.SQUARE -> {
                val side = minOf(w, h)
                val x0 = (w - side) / 2f; val y0 = (h - side) / 2f
                drawRect(Color.Black.copy(alpha = 0.45f), Offset.Zero, Size(w, y0))
                drawRect(Color.Black.copy(alpha = 0.45f), Offset(0f, y0 + side), Size(w, h - y0 - side))
                drawRect(accentLineColor, Offset(x0, y0), Size(side, side), style = Stroke(1.6f))
            }
            GuideOverlay.CINEMA_239 -> {
                val targetH = w / 2.39f
                val bar = ((h - targetH) / 2f).coerceAtLeast(0f)
                drawRect(Color.Black.copy(alpha = 0.65f), Offset.Zero, Size(w, bar))
                drawRect(Color.Black.copy(alpha = 0.65f), Offset(0f, h - bar), Size(w, bar))
            }
            GuideOverlay.SAFE_ZONES -> {
                val left = w * 0.06f
                val right = w * 0.84f
                val top = h * 0.14f
                val bottom = h * 0.78f
                drawRect(Color.Black.copy(alpha = 0.25f), Offset.Zero, Size(w, top))
                drawRect(Color.Black.copy(alpha = 0.25f), Offset(0f, bottom), Size(w, h - bottom))
                drawRect(if (gridColorIndex == 0) OpticalCyan.copy(alpha = (clampedOpacity + 0.28f).coerceAtMost(0.95f)) else accentLineColor, Offset(left, top), Size(right - left, bottom - top), style = Stroke(1.6f))
            }
            GuideOverlay.NONE -> Unit
        }

        if (showLevel) {
            val cy = h / 2f
            val cx = w / 2f
            if (isFlatLayMode) {
                val dist = kotlin.math.hypot(flatLayX, flatLayY)
                val flatLeveled = dist < 0.06f
                val col = if (flatLeveled) SignalEmerald else AmberGold.copy(alpha = 0.82f)
                val ringR = 26.dp.toPx()
                drawCircle(col, radius = ringR, center = Offset(cx, cy), style = Stroke(if (flatLeveled) 2.5f else 1.5f))
                drawCircle(
                    col,
                    radius = 8.dp.toPx(),
                    center = Offset(cx + flatLayX * 38.dp.toPx(), cy + flatLayY * 38.dp.toPx()),
                    style = Stroke(2.2f)
                )
            } else {
                val leveled = abs(rollAngleDeg) < 1.2f
                val levelCol = if (leveled) SignalEmerald else AmberGold.copy(alpha = 0.75f)
                drawLine(levelCol, Offset(cx - 72f, cy), Offset(cx - 32f, cy), if (leveled) 2.5f else 1.5f)
                drawLine(levelCol, Offset(cx + 32f, cy), Offset(cx + 72f, cy), if (leveled) 2.5f else 1.5f)
                val tiltY = (rollAngleDeg.coerceIn(-20f, 20f) * 1.4f)
                drawLine(levelCol, Offset(cx - 28f, cy - tiltY), Offset(cx + 28f, cy + tiltY), 2.5f)
                if (showPitch) {
                    val pOff = (pitchAngleDeg.coerceIn(-35f, 35f) * 1.8f)
                    val pCol = if (abs(pitchAngleDeg) < 2.0f) SignalEmerald else OpticalCyan.copy(alpha = 0.75f)
                    drawLine(pCol, Offset(cx - 10f, cy + pOff), Offset(cx + 10f, cy + pOff), 2.0f)
                    drawLine(Color.White.copy(alpha = 0.28f), Offset(cx, cy - 42f), Offset(cx, cy + 42f), 1.0f)
                }
            }
        }

        if (showPanoramaGuide) {
            val cy = h * 0.5f
            val trackW = w * 0.74f
            val x0 = (w - trackW) * 0.5f
            val boxH = 44.dp.toPx()
            drawRect(
                color = Color.Black.copy(alpha = 0.35f),
                topLeft = Offset(x0, cy - boxH * 0.5f),
                size = Size(trackW, boxH)
            )
            drawRect(
                color = OpticalCyan.copy(alpha = 0.85f),
                topLeft = Offset(x0, cy - boxH * 0.5f),
                size = Size(trackW, boxH),
                style = Stroke(1.5f)
            )
            drawLine(AmberGold.copy(alpha = 0.8f), Offset(x0, cy), Offset(x0 + trackW, cy), 1.2f)
            val progress = (panoramaYawDeg / 180f).coerceIn(0f, 1f)
            drawRect(
                color = AmberGold.copy(alpha = 0.28f),
                topLeft = Offset(x0, cy - boxH * 0.5f),
                size = Size(trackW * progress, boxH)
            )
            val markerX = x0 + trackW * progress
            val pitchErr = (pitchAngleDeg.coerceIn(-15f, 15f) / 15f) * (boxH * 0.35f)
            drawCircle(
                color = if (abs(pitchAngleDeg) < 3f) SignalEmerald else AmberGold,
                radius = 7.dp.toPx(),
                center = Offset(markerX, cy + pitchErr)
            )
        }
    }
}

@Composable
fun BeforeAfterSplitHandle(
    splitPosition: Float,
    onSplitChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    val pos = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0.08f, 0.92f)
                    onSplitChange(pos)
                }
            },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        LiquidGlassSurface(shape = CircleShape) {
            Text(
                "ORIGINAL",
                style = MaterialTheme.typography.labelSmall,
                color = InkPrimary,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
            )
        }
        Surface(
            color = AmberGold.copy(alpha = 0.92f),
            shape = CircleShape,
            border = BorderStroke(0.9.dp, Color.White.copy(alpha = 0.55f)),
            modifier = Modifier.testTag("split_handle_pill")
        ) {
            Text(
                "SPLIT ${(splitPosition * 100).toInt()}%",
                style = MaterialTheme.typography.labelSmall,
                color = ObsidianBlack,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
            )
        }
        LiquidGlassSurface(shape = CircleShape, accentBorder = OpticalCyan) {
            Text(
                "GRADED",
                style = MaterialTheme.typography.labelSmall,
                color = OpticalCyan,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
            )
        }
    }
}

@Composable
fun FocusReticle(
    normX: Float,
    normY: Float,
    modifier: Modifier = Modifier
) {
    var visible by remember(normX, normY) { mutableStateOf(false) }
    LaunchedEffect(normX, normY) { visible = true }
    val scale by animateFloatAsState(
        targetValue = if (visible) 1f else 1.24f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "focus_reticle_scale"
    )

    AnimatedVisibility(visible = true, enter = fadeIn() + scaleIn(initialScale = 1.15f), modifier = modifier) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = normX * size.width
            val cy = normY * size.height
            val half = 34.dp.toPx() * scale
            val corner = 12.dp.toPx()
            val stroke = 2.dp.toPx()

            // Subtle dark outer halo for bright-scene readability
            drawRect(
                color = Color.Black.copy(alpha = 0.25f),
                topLeft = Offset(cx - half, cy - half),
                size = Size(half * 2, half * 2),
                style = Stroke(width = stroke + 2f)
            )
            // Apple-inspired precision corner brackets in luminous AmberGold
            val pts = listOf(
                Offset(cx - half, cy - half) to Pair(Offset(cx - half + corner, cy - half), Offset(cx - half, cy - half + corner)),
                Offset(cx + half, cy - half) to Pair(Offset(cx + half - corner, cy - half), Offset(cx + half, cy - half + corner)),
                Offset(cx - half, cy + half) to Pair(Offset(cx - half + corner, cy + half), Offset(cx - half, cy + half - corner)),
                Offset(cx + half, cy + half) to Pair(Offset(cx + half - corner, cy + half), Offset(cx + half, cy + half - corner))
            )
            pts.forEach { (origin, ends) ->
                drawLine(AmberGold, origin, ends.first, strokeWidth = stroke, cap = StrokeCap.Round)
                drawLine(AmberGold, origin, ends.second, strokeWidth = stroke, cap = StrokeCap.Round)
            }
            drawCircle(AmberGold, radius = 2.8.dp.toPx(), center = Offset(cx, cy))
        }
    }
}

fun formatShutter(shutterNs: Long, settings: CameraSettings): String {
    val sec = if (settings.autoExposure) shutterNs / 1_000_000_000f else settings["exp_shutter_sec"]
    return when {
        sec >= 1f -> String.format(Locale.US, "%.1fs", sec)
        sec > 0.00001f -> "1/${(1f / sec).toInt().coerceAtLeast(1)}"
        else -> "AUTO"
    }
}

fun formatShutterAngle(shutterNs: Long, settings: CameraSettings): String {
    val sec = if (settings.autoExposure) shutterNs / 1_000_000_000f else settings["exp_shutter_sec"]
    val fps = settings["vid_fps"].coerceIn(24f, 60f)
    val deg = kotlin.math.round((sec * fps * 360f)).toInt().coerceIn(1, 360)
    return "${deg}°"
}
