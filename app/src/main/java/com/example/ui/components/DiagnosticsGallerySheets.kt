package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.CapturedMediaItem
import com.example.model.LensCapabilities
import com.example.model.PerformanceTelemetry
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CinemaRed
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.SignalEmerald
import java.util.Locale

@Composable
fun DiagnosticsSheet(
    activeLens: LensCapabilities,
    allLenses: List<LensCapabilities>,
    telemetry: PerformanceTelemetry,
    experimental4kUnlocked: Boolean,
    onToggle4kExperiment: (Boolean) -> Unit,
    onRunBenchmark: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    var expandPipeline by remember { mutableStateOf(true) }
    var expandHardware by remember { mutableStateOf(true) }
    var expandVendor by remember { mutableStateOf(false) }

    LiquidGlassSheetContainer(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(480.dp)
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            LiquidGlassSheetHeader(
                title = "Hardware & Benchmarks",
                subtitle = if (activeLens.isRuntimeProbed) "Live Camera2 Runtime Probe" else stringResource(R.string.device_baseline_label),
                icon = Icons.Default.Speed,
                iconTint = AmberGold,
                closeTag = "close_diag_btn",
                closeContentDescription = "Close diagnostics",
                onClose = onClose
            )

            // Live telemetry cards
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                MetricBox("Open", "${telemetry.openLatencyMs}ms", AmberGold, Modifier.weight(1f))
                MetricBox("Capture", "${telemetry.captureLatencyMs}ms", OpticalCyan, Modifier.weight(1f))
                MetricBox("Process", "${telemetry.processingDurationMs}ms", SignalEmerald, Modifier.weight(1f))
                MetricBox("FPS", String.format(Locale.US, "%.1f", telemetry.previewFps), InkPrimary, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                MetricBox("RAM", "${telemetry.usedRamMb}/${telemetry.totalRamMb}MB", OpticalCyan, Modifier.weight(1f))
                MetricBox("Thermal", telemetry.thermalStatusLabel, if (telemetry.isThermalThrottled) CinemaRed else SignalEmerald, Modifier.weight(1f))
                MetricBox("Battery", "${telemetry.batteryPercent}% · ${telemetry.batteryTempC}°C", AmberGold, Modifier.weight(1f))
            }

            Button(
                onClick = onRunBenchmark,
                colors = ButtonDefaults.buttonColors(containerColor = AmberGold, contentColor = ObsidianBlack),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("refresh_diag_btn")
            ) {
                Icon(Icons.Default.Memory, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Re-Probe Hardware & Refresh Metrics", fontWeight = FontWeight.Bold)
            }

            LiquidGlassAccordionCard(
                title = "Pipeline & Last Output",
                subtitle = "${telemetry.activeProfile.label} · ${telemetry.lastCaptureResolution}",
                expanded = expandPipeline,
                onToggle = { expandPipeline = !expandPipeline },
                accentColor = AmberGold
            ) {
                Text("Adaptive Profile: ${telemetry.activeProfile.label}", style = MaterialTheme.typography.labelMedium, color = AmberGold)
                Text("GL Renderer: ${telemetry.glVersion}", style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                Text("Last Output: ${telemetry.lastCaptureResolution} · ${telemetry.lastProcessingPath}", style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                if (telemetry.lastMeasuredEvSpread > 0f) {
                    Text(
                        String.format(Locale.US, "Verified Bracket Spread: Δ%.2f EV (%d frames)", telemetry.lastMeasuredEvSpread, telemetry.lastBurstFrameCount),
                        style = MaterialTheme.typography.labelSmall,
                        color = SignalEmerald
                    )
                }
            }

            LiquidGlassAccordionCard(
                title = "Optical Capability Matrix (${allLenses.size} lenses)",
                subtitle = "Active: Camera ${activeLens.cameraId} · ${activeLens.hardwareLevel}",
                expanded = expandHardware,
                onToggle = { expandHardware = !expandHardware },
                accentColor = OpticalCyan
            ) {
                allLenses.forEach { lens ->
                    LiquidGlassCard(
                        selected = lens.cameraId == activeLens.cameraId,
                        accentColor = OpticalCyan,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Camera ${lens.cameraId} — ${lens.lensLabel} (${lens.hardwareLevel})", style = MaterialTheme.typography.titleSmall, color = OpticalCyan)
                            CapRow("Max JPEG / YUV", "${lens.maxJpegWidth}×${lens.maxJpegHeight} (${lens.megapixelsLabel})", true)
                            CapRow("Manual ISO", "${lens.isoMin} – ${lens.isoMax}", lens.supportsManualSensor)
                            CapRow("Manual Focus", if (lens.supportsManualFocus) "Yes (${lens.focusCalibration})" else "Fixed Focus (disabled)", lens.supportsManualFocus)
                            CapRow("Manual WB Gains", if (lens.supportsManualWbGains) "Verified" else "Unavailable", lens.supportsManualWbGains)
                            CapRow("RAW / DNG", if (lens.supportsRawDng) "Supported" else "Unavailable on HAL", lens.supportsRawDng)
                            CapRow("OIS / EIS", "OIS=${lens.supportsOis} · EIS=${lens.supportsEis}", lens.supportsEis)
                            CapRow("Video 1080p30", if (lens.video1080p30Verified) "Verified" else "Unverified", lens.video1080p30Verified)
                            if (lens.video4kProfileListed) {
                                CapRow("Video 4K/30", "Profile listed · Prep failed (experimental)", false)
                            }
                            lens.notes.forEach { n ->
                                Text("• $n", style = MaterialTheme.typography.labelSmall, color = InkMuted)
                            }
                        }
                    }
                }
            }

            if (activeLens.vendorReadOnlyKeys.isNotEmpty()) {
                LiquidGlassAccordionCard(
                    title = "Read-Only Vendor HAL Keys",
                    subtitle = "${activeLens.vendorReadOnlyKeys.size} keys reported",
                    expanded = expandVendor,
                    onToggle = { expandVendor = !expandVendor },
                    accentColor = AmberGold
                ) {
                    activeLens.vendorReadOnlyKeys.take(16).forEach { key ->
                        Text(key, style = MaterialTheme.typography.labelSmall, color = InkMuted)
                    }
                }
            }

            LiquidGlassCard(
                selected = experimental4kUnlocked,
                accentColor = CinemaRed,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Experimental: Allow 4K/30 Retry", style = MaterialTheme.typography.labelMedium, color = CinemaRed)
                        Text("Disabled by default. 4K failed MediaRecorder preparation on KL5.", style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                    }
                    Switch(
                        checked = experimental4kUnlocked,
                        onCheckedChange = onToggle4kExperiment,
                        colors = liquidGlassSwitchColors(CinemaRed)
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun MetricBox(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    LiquidGlassCard(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(9.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = InkMuted)
            Text(value, style = MaterialTheme.typography.labelMedium, color = color, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

@Composable
private fun CapRow(label: String, value: String, ok: Boolean) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = InkSecondary)
        Text(value, style = MaterialTheme.typography.labelSmall, color = if (ok) SignalEmerald else CinemaRed)
    }
}

@Composable
fun GalleryCompareSheet(
    captures: List<CapturedMediaItem>,
    lastOriginal: Bitmap?,
    lastGraded: Bitmap?,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    var split by remember { mutableFloatStateOf(0.5f) }

    LiquidGlassSheetContainer(modifier = modifier) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            LiquidGlassSheetHeader(
                title = "Captures & Compare",
                subtitle = if (captures.isEmpty()) "Recent studio frames" else "${captures.size} captured frames",
                icon = Icons.Default.PhotoLibrary,
                iconTint = AmberGold,
                closeTag = "close_gallery_btn",
                closeContentDescription = "Close gallery",
                onClose = onClose
            )

            if (lastOriginal != null && lastGraded != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(ObsidianBlack)
                        .pointerInput(Unit) {
                            detectHorizontalDragGestures { change, _ ->
                                change.consume()
                                split = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0.05f, 0.95f)
                            }
                        }
                ) {
                    Image(
                        bitmap = lastGraded.asImageBitmap(),
                        contentDescription = "Graded capture",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Image(
                        bitmap = lastOriginal.asImageBitmap(),
                        contentDescription = "Original capture",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .drawWithContent {
                                clipRect(right = size.width * split) {
                                    this@drawWithContent.drawContent()
                                }
                            }
                    )
                    LiquidGlassSurface(
                        shape = CircleShape,
                        accentBorder = AmberGold,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(10.dp)
                    ) {
                        Text(
                            "Drag to compare: Original | Graded",
                            style = MaterialTheme.typography.labelSmall,
                            color = AmberGold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            if (captures.isEmpty()) {
                LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.fillMaxWidth().height(150.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.PhotoCamera, contentDescription = null, tint = InkMuted, modifier = Modifier.size(36.dp))
                            Spacer(Modifier.height(6.dp))
                            Text(stringResource(R.string.empty_gallery_title), style = MaterialTheme.typography.titleSmall, color = InkPrimary)
                            Text(stringResource(R.string.empty_gallery_subtitle), style = MaterialTheme.typography.bodySmall, color = InkMuted)
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().height(180.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(captures, key = { it.id }) { item ->
                        LiquidGlassCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.title, style = MaterialTheme.typography.titleSmall, color = InkPrimary)
                                    Text(item.processingSummary, style = MaterialTheme.typography.bodySmall, color = OpticalCyan)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("ISO ${item.iso}", style = MaterialTheme.typography.labelSmall, color = AmberGold)
                                    Text(item.shutterLabel, style = MaterialTheme.typography.labelSmall, color = InkMuted)
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
