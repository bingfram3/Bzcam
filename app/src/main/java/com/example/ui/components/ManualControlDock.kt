package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.AdjustmentRegistry
import com.example.model.CameraSettings
import com.example.model.LensCapabilities
import com.example.ui.theme.AmberGold
import com.example.ui.theme.AmberGoldSoft
import com.example.ui.theme.GlassCardElevated
import com.example.ui.theme.GlassCardFill
import com.example.ui.theme.GlassRimBottom
import com.example.ui.theme.GlassRimMid
import com.example.ui.theme.GlassRimTop
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OpticalCyan
import kotlin.math.ln
import kotlin.math.pow

/**
 * Floating Liquid Glass horizontal ruler & slider control dock for Pro manual ISO, Shutter, EV,
 * White Balance Kelvin, and Focus Distance (disabled honestly on fixed-focus front lens).
 */
@Composable
fun ManualControlDock(
    settings: CameraSettings,
    lens: LensCapabilities,
    activeDialKey: String?,
    onSelectDial: (String?) -> Unit,
    onUpdateParam: (String, Float) -> Unit,
    onToggleAutoExp: () -> Unit,
    onToggleAutoWb: () -> Unit,
    onToggleAutoFocus: () -> Unit,
    onToggleAeLock: () -> Unit,
    onToggleAwbLock: () -> Unit,
    modifier: Modifier = Modifier
) {
    LiquidGlassSurface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        elevated = true
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            AnimatedVisibility(
                visible = activeDialKey != null,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                if (activeDialKey != null) {
                    Column {
                        PrecisionDialDrawer(
                            dialKey = activeDialKey,
                            settings = settings,
                            lens = lens,
                            onUpdateParam = onUpdateParam,
                            onToggleAutoExp = onToggleAutoExp,
                            onToggleAutoWb = onToggleAutoWb,
                            onToggleAutoFocus = onToggleAutoFocus,
                            onToggleAeLock = onToggleAeLock,
                            onToggleAwbLock = onToggleAwbLock
                        )
                        Spacer(Modifier.height(6.dp))
                    }
                }
            }

            // Manual Parameter Strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DialPillButton(
                    title = "ISO",
                    value = if (settings.autoExposure) "AUTO" else settings["exp_iso"].toInt().toString(),
                    isSelected = activeDialKey == "exp_iso",
                    isManual = !settings.autoExposure,
                    tag = "dial_iso",
                    modifier = Modifier.weight(1f),
                    onClick = { onSelectDial("exp_iso") }
                )
                DialPillButton(
                    title = "SS",
                    value = if (settings.autoExposure) "AUTO" else formatSecShort(settings["exp_shutter_sec"]),
                    isSelected = activeDialKey == "exp_shutter_sec",
                    isManual = !settings.autoExposure,
                    tag = "dial_shutter",
                    modifier = Modifier.weight(1f),
                    onClick = { onSelectDial("exp_shutter_sec") }
                )
                DialPillButton(
                    title = "EV",
                    value = String.format(java.util.Locale.US, "%+.1f", settings["exp_ev"]),
                    isSelected = activeDialKey == "exp_ev",
                    isManual = kotlin.math.abs(settings["exp_ev"]) > 0.05f,
                    tag = "dial_ev",
                    modifier = Modifier.weight(1f),
                    onClick = { onSelectDial("exp_ev") }
                )
                DialPillButton(
                    title = "WB",
                    value = if (settings.autoWhiteBalance) "AWB" else "${settings["wb_kelvin"].toInt()}K",
                    isSelected = activeDialKey == "wb_kelvin",
                    isManual = !settings.autoWhiteBalance,
                    tag = "dial_wb",
                    modifier = Modifier.weight(1f),
                    onClick = { onSelectDial("wb_kelvin") }
                )
                DialPillButton(
                    title = "AF",
                    value = when {
                        !lens.supportsManualFocus -> "FIXED"
                        settings.autoFocus -> "AF-C"
                        else -> String.format(java.util.Locale.US, "%.1fD", settings["foc_distance"])
                    },
                    isSelected = activeDialKey == "foc_distance",
                    isManual = !settings.autoFocus && lens.supportsManualFocus,
                    enabled = lens.supportsManualFocus,
                    tag = "dial_focus",
                    modifier = Modifier.weight(1f),
                    onClick = { if (lens.supportsManualFocus) onSelectDial("foc_distance") }
                )
            }
        }
    }
}

@Composable
private fun DialPillButton(
    title: String,
    value: String,
    isSelected: Boolean,
    isManual: Boolean,
    enabled: Boolean = true,
    tag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val borderTop by animateColorAsState(
        targetValue = when {
            isSelected -> AmberGold.copy(alpha = 0.92f)
            isManual -> OpticalCyan.copy(alpha = 0.65f)
            else -> GlassRimTop
        },
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "dial_border"
    )
    val pillShape = RoundedCornerShape(13.dp)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .height(48.dp)
            .clip(pillShape)
            .background(
                Brush.verticalGradient(
                    if (isSelected) listOf(AmberGoldSoft, AmberGold.copy(alpha = 0.08f))
                    else listOf(GlassCardElevated, GlassCardFill)
                )
            )
            .border(
                width = if (isSelected) 1.2.dp else 0.75.dp,
                brush = Brush.verticalGradient(listOf(borderTop, GlassRimMid, GlassRimBottom)),
                shape = pillShape
            )
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(tag)
            .padding(horizontal = 4.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            color = if (isSelected) AmberGold else InkMuted
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            color = if (!enabled) InkMuted else if (isManual || isSelected) InkPrimary else InkPrimary.copy(alpha = 0.88f),
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun PrecisionDialDrawer(
    dialKey: String,
    settings: CameraSettings,
    lens: LensCapabilities,
    onUpdateParam: (String, Float) -> Unit,
    onToggleAutoExp: () -> Unit,
    onToggleAutoWb: () -> Unit,
    onToggleAutoFocus: () -> Unit,
    onToggleAeLock: () -> Unit,
    onToggleAwbLock: () -> Unit
) {
    val def = AdjustmentRegistry.byKey(dialKey) ?: return
    val currentVal = settings[dialKey]
    val isLog = dialKey == "exp_shutter_sec" || dialKey == "exp_iso"
    val minVal = when (dialKey) {
        "exp_iso" -> lens.isoMin.toFloat()
        "exp_shutter_sec" -> (lens.exposureTimeMinNs / 1_000_000_000f).coerceAtLeast(0.0001f)
        else -> def.min
    }
    val maxVal = when (dialKey) {
        "exp_iso" -> lens.isoMax.toFloat()
        "exp_shutter_sec" -> (lens.exposureTimeMaxNs / 1_000_000_000f).coerceAtLeast(0.05f)
        "foc_distance" -> lens.minFocusDistanceDiopters.coerceAtLeast(1f)
        else -> def.max
    }

    val sliderPos = if (maxVal <= minVal) {
        0f
    } else if (isLog) {
        val safeMin = minVal.coerceAtLeast(1e-5f)
        val denom = ln(maxVal / safeMin)
        if (denom <= 0f || !denom.isFinite()) 0f
        else (ln(currentVal.coerceIn(safeMin, maxVal) / safeMin) / denom).let {
            if (it.isFinite()) it.coerceIn(0f, 1f) else 0f
        }
    } else {
        ((currentVal - minVal) / (maxVal - minVal)).let {
            if (it.isFinite()) it.coerceIn(0f, 1f) else 0f
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "${def.label}: ${def.formatValue(currentVal)}",
                style = MaterialTheme.typography.labelMedium,
                color = AmberGold,
                fontWeight = FontWeight.Bold
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                when (dialKey) {
                    "exp_iso", "exp_shutter_sec" -> {
                        MiniToggleChip("AUTO", settings.autoExposure, onToggleAutoExp)
                        MiniToggleChip("AE-L", settings.aeLocked, onToggleAeLock)
                    }
                    "wb_kelvin" -> {
                        MiniToggleChip("AWB", settings.autoWhiteBalance, onToggleAutoWb)
                        MiniToggleChip("WB-L", settings.awbLocked, onToggleAwbLock)
                    }
                    "foc_distance" -> {
                        MiniToggleChip("AF-C", settings.autoFocus, onToggleAutoFocus)
                    }
                }
            }
        }
        Spacer(Modifier.height(2.dp))
        Box(modifier = Modifier.fillMaxWidth()) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(14.dp)
                    .align(Alignment.BottomCenter)
            ) {
                val ticks = 28
                for (i in 0..ticks) {
                    val x = size.width * i / ticks
                    val h = if (i % 7 == 0) size.height else size.height * 0.45f
                    drawLine(
                        color = Color.White.copy(alpha = if (i % 7 == 0) 0.28f else 0.12f),
                        start = Offset(x, size.height - h),
                        end = Offset(x, size.height),
                        strokeWidth = if (i % 7 == 0) 2f else 1f
                    )
                }
            }
            Slider(
                value = sliderPos,
                onValueChange = { pos ->
                    if (maxVal > minVal) {
                        val safePos = if (pos.isFinite()) pos.coerceIn(0f, 1f) else 0f
                        val nextVal = if (isLog) {
                            val safeMin = minVal.coerceAtLeast(1e-5f)
                            safeMin * (maxVal / safeMin).pow(safePos)
                        } else {
                            minVal + (maxVal - minVal) * safePos
                        }
                        if (nextVal.isFinite()) onUpdateParam(dialKey, nextVal)
                    }
                },
                enabled = maxVal > minVal,
                colors = liquidGlassSliderColors(AmberGold),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun MiniToggleChip(
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Surface(
        color = if (active) OpticalCyan.copy(alpha = 0.22f) else ObsidianBlack.copy(alpha = 0.65f),
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(
            0.8.dp,
            if (active) OpticalCyan.copy(alpha = 0.8f) else GlassRimTop
        ),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (active) OpticalCyan else InkMuted,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        )
    }
}

private fun formatSecShort(sec: Float): String = when {
    sec >= 1f -> String.format(java.util.Locale.US, "%.1fs", sec)
    sec > 0.0001f -> "1/${(1f / sec).toInt().coerceAtLeast(1)}"
    else -> "AUTO"
}
