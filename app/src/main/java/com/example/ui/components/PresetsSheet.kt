package com.example.ui.components

import android.content.ClipData
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.PresetQrCodec
import com.example.model.PresetItem
import kotlinx.coroutines.launch
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CinemaRed
import com.example.ui.theme.GlassRimTop
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.OpticalCyan

@Composable
fun PresetsSheet(
    presets: List<PresetItem>,
    activePresetId: String,
    presetIntensity: Float,
    onApplyPreset: (PresetItem) -> Unit,
    onIntensityChange: (Float) -> Unit,
    onBlendPresets: (PresetItem, PresetItem, Float) -> Unit,
    onSaveCurrentPreset: (String) -> Unit,
    onRenamePreset: (String, String) -> Unit,
    onDuplicatePreset: (PresetItem) -> Unit,
    onDeletePreset: (String) -> Unit,
    onExportPresetJson: (PresetItem) -> String,
    onImportPresetJson: (String) -> Unit,
    onPickQrPhoto: () -> Unit = {},
    onCopiedJson: () -> Unit = {},
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboard.current
    val coroutineScope = rememberCoroutineScope()
    var selectedCategory by remember { mutableStateOf("All") }
    var showSaveDialog by remember { mutableStateOf(false) }
    var showImportDialog by remember { mutableStateOf(false) }
    var qrSharePreset by remember { mutableStateOf<PresetItem?>(null) }
    var renameTarget by remember { mutableStateOf<PresetItem?>(null) }
    var blendMode by remember { mutableStateOf(false) }
    var blendA by remember { mutableStateOf<PresetItem?>(null) }
    var blendB by remember { mutableStateOf<PresetItem?>(null) }
    var blendFactor by remember { mutableFloatStateOf(0.5f) }

    val categories = remember(presets) {
        listOf("All") + presets.map { it.category }.distinct()
    }
    val filtered = remember(presets, selectedCategory) {
        if (selectedCategory == "All") presets else presets.filter { it.category == selectedCategory }
    }

    LiquidGlassSheetContainer(modifier = modifier) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
            LiquidGlassSheetHeader(
                title = "Presets Studio",
                subtitle = "${presets.size} offline profiles · Combine or customize",
                icon = Icons.Default.PhotoLibrary,
                iconTint = AmberGold,
                closeTag = "close_presets_btn",
                closeContentDescription = "Close presets",
                onClose = onClose,
                extraActions = {
                    IconButton(
                        onClick = {
                            blendMode = !blendMode
                            if (!blendMode) {
                                blendA = null
                                blendB = null
                            }
                        },
                        modifier = Modifier.testTag("toggle_blend_presets_btn")
                    ) {
                        Icon(Icons.Default.Layers, contentDescription = "Blend two presets", tint = if (blendMode) OpticalCyan else InkMuted)
                    }
                    IconButton(onClick = { showSaveDialog = true }, modifier = Modifier.testTag("save_new_preset_btn")) {
                        Icon(Icons.Default.Add, contentDescription = "Save current as preset", tint = AmberGold)
                    }
                }
            )

            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Preset Intensity", style = MaterialTheme.typography.labelMedium, color = InkSecondary)
                        Text("${(presetIntensity * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = AmberGold, fontWeight = FontWeight.Bold)
                    }
                    Slider(
                        value = presetIntensity,
                        onValueChange = onIntensityChange,
                        valueRange = 0f..1.2f,
                        colors = liquidGlassSliderColors(AmberGold),
                        modifier = Modifier.fillMaxWidth().height(28.dp)
                    )
                }
            }

            if (blendMode) {
                Spacer(Modifier.height(6.dp))
                LiquidGlassCard(
                    selected = true,
                    accentColor = OpticalCyan,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "Combine Mode: ${blendA?.name ?: "Tap A"} + ${blendB?.name ?: "Tap B"}",
                            style = MaterialTheme.typography.labelMedium,
                            color = OpticalCyan,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (blendA != null && blendB != null) {
                            Slider(
                                value = blendFactor,
                                onValueChange = {
                                    blendFactor = it
                                    onBlendPresets(blendA!!, blendB!!, it)
                                },
                                colors = liquidGlassSliderColors(OpticalCyan),
                                modifier = Modifier.fillMaxWidth().height(28.dp)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { showImportDialog = true },
                    border = BorderStroke(0.9.dp, GlassRimTop),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1f).testTag("import_preset_btn")
                ) {
                    Text("Import", style = MaterialTheme.typography.labelMedium, color = InkPrimary, maxLines = 1)
                }
                OutlinedButton(
                    onClick = {
                        val active = presets.firstOrNull { it.id == activePresetId } ?: presets.firstOrNull()
                        if (active != null) qrSharePreset = active
                    },
                    border = BorderStroke(0.9.dp, AmberGold.copy(alpha = 0.72f)),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1f).testTag("qr_share_preset_btn")
                ) {
                    Icon(Icons.Default.QrCode2, contentDescription = null, tint = AmberGold, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("QR Share", style = MaterialTheme.typography.labelMedium, color = AmberGold, maxLines = 1)
                }
                OutlinedButton(
                    onClick = {
                        val active = presets.firstOrNull { it.id == activePresetId } ?: presets.firstOrNull()
                        if (active != null) {
                            val json = onExportPresetJson(active)
                            coroutineScope.launch {
                                clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("Optik Preset JSON", json)))
                            }
                            onCopiedJson()
                        }
                    },
                    border = BorderStroke(0.9.dp, GlassRimTop),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1f).testTag("copy_preset_json_btn")
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, tint = InkPrimary, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("JSON", style = MaterialTheme.typography.labelMedium, color = InkPrimary, maxLines = 1)
                }
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                items(categories) { cat ->
                    val selected = selectedCategory == cat
                    FilterChip(
                        selected = selected,
                        onClick = { selectedCategory = cat },
                        label = { Text(cat, style = MaterialTheme.typography.labelSmall) },
                        colors = liquidGlassChipColors(AmberGold),
                        border = liquidGlassChipBorder(selected, AmberGold)
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxWidth().height(235.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filtered, key = { it.id }) { preset ->
                    val isSelected = activePresetId == preset.id
                    val accent = Color(preset.accentHex)
                    LiquidGlassCard(
                        selected = isSelected,
                        accentColor = accent,
                        shape = RoundedCornerShape(15.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (blendMode) {
                                    if (blendA == null) {
                                        blendA = preset
                                    } else if (blendA?.id != preset.id) {
                                        blendB = preset
                                        onBlendPresets(blendA!!, preset, blendFactor)
                                    }
                                } else {
                                    onApplyPreset(preset)
                                }
                            }
                            .testTag("preset_row_${preset.id}")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val swatches = remember(preset.id, preset.accentHex, preset.settings) {
                                presetSwatchPalette(preset)
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.06f))
                                    .border(0.6.dp, GlassRimTop, CircleShape)
                                    .padding(horizontal = 6.dp, vertical = 5.dp)
                                    .testTag("preset_swatch_${preset.id}")
                            ) {
                                swatches.forEach { swatchColor ->
                                    Box(
                                        modifier = Modifier
                                            .size(9.dp)
                                            .clip(CircleShape)
                                            .background(swatchColor)
                                            .border(0.5.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                                    )
                                }
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(preset.name, style = MaterialTheme.typography.titleSmall, color = InkPrimary, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        if (preset.isBuiltIn) preset.category else "CUSTOM",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (preset.isBuiltIn) InkMuted else OpticalCyan
                                    )
                                }
                                Text(preset.description, style = MaterialTheme.typography.bodySmall, color = InkSecondary, maxLines = 2)
                            }
                            IconButton(onClick = { onDuplicatePreset(preset) }) {
                                Icon(Icons.Default.ContentCopy, contentDescription = "Duplicate preset", tint = InkMuted, modifier = Modifier.size(18.dp))
                            }
                            if (!preset.isBuiltIn) {
                                IconButton(onClick = { renameTarget = preset }) {
                                    Icon(Icons.Default.Edit, contentDescription = "Rename preset", tint = InkMuted, modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { onDeletePreset(preset.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Delete preset", tint = CinemaRed, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }

    if (showSaveDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            containerColor = ObsidianSurfaceElevated,
            shape = RoundedCornerShape(22.dp),
            title = { Text("Save Current Look", color = InkPrimary) },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Preset name") },
                    singleLine = true,
                    colors = liquidGlassTextFieldColors(AmberGold)
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveCurrentPreset(name.ifBlank { "My Look" })
                        showSaveDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AmberGold, contentColor = ObsidianBlack)
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) { Text("Cancel", color = InkSecondary) }
            }
        )
    }

    renameTarget?.let { target ->
        var newName by remember(target.id) { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            containerColor = ObsidianSurfaceElevated,
            shape = RoundedCornerShape(22.dp),
            title = { Text("Rename Preset", color = InkPrimary) },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("New name") },
                    singleLine = true,
                    colors = liquidGlassTextFieldColors(AmberGold)
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRenamePreset(target.id, newName)
                        renameTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AmberGold, contentColor = ObsidianBlack)
                ) { Text("Rename") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel", color = InkSecondary) }
            }
        )
    }

    if (showImportDialog) {
        var rawJson by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            containerColor = ObsidianSurfaceElevated,
            shape = RoundedCornerShape(22.dp),
            title = { Text("Import Preset", color = InkPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = {
                            showImportDialog = false
                            onPickQrPhoto()
                        },
                        border = BorderStroke(1.dp, AmberGold.copy(alpha = 0.7f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("import_qr_photo_btn")
                    ) {
                        Icon(Icons.Default.QrCode2, contentDescription = null, tint = AmberGold, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Import QR Code Image", color = AmberGold)
                    }
                    OutlinedTextField(
                        value = rawJson,
                        onValueChange = { rawJson = it },
                        label = { Text("Or paste JSON / OPTIK1 code") },
                        minLines = 3,
                        colors = liquidGlassTextFieldColors(OpticalCyan)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onImportPresetJson(rawJson)
                        showImportDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = OpticalCyan, contentColor = ObsidianBlack),
                    modifier = Modifier.testTag("confirm_import_preset_btn")
                ) { Text("Import") }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) { Text("Cancel", color = InkSecondary) }
            }
        )
    }

    qrSharePreset?.let { preset ->
        val compactCode = remember(preset.id, preset.settings) { PresetQrCodec.encodeCompactString(preset) }
        val qrBitmap = remember(compactCode) { runCatching { PresetQrCodec.generateQrBitmap(compactCode, 440) }.getOrNull() }
        AlertDialog(
            onDismissRequest = { qrSharePreset = null },
            containerColor = ObsidianSurfaceElevated,
            shape = RoundedCornerShape(22.dp),
            title = { Text("Share ${preset.name}", color = InkPrimary) },
            text = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (qrBitmap != null) {
                        Surface(color = Color.White, shape = RoundedCornerShape(14.dp)) {
                            Image(
                                bitmap = qrBitmap.asImageBitmap(),
                                contentDescription = "QR code for ${preset.name}",
                                modifier = Modifier.size(210.dp).padding(10.dp)
                            )
                        }
                    }
                    Text(
                        "Compact code (${compactCode.length} chars) — scan with another Optik Studio device or copy below.",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSecondary
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        coroutineScope.launch {
                            clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("Optik Preset Code", compactCode)))
                        }
                        onCopiedJson()
                        qrSharePreset = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AmberGold, contentColor = ObsidianBlack)
                ) { Text("Copy Code") }
            },
            dismissButton = {
                TextButton(onClick = { qrSharePreset = null }) { Text("Close", color = InkSecondary) }
            }
        )
    }
}

private fun presetSwatchPalette(preset: PresetItem): List<Color> {
    val accent = Color(preset.accentHex)
    val monoMix = preset.settings["col_mono_mix"].coerceIn(0f, 1f)
    if (monoMix >= 0.7f) {
        val warmMono = preset.settings["wb_warmth_preview"].coerceIn(-0.4f, 0.4f)
        val shadow = lerp(Color(0xFF1E2024), Color(0xFF34312C), (warmMono + 0.4f).coerceIn(0f, 1f))
        val mid = Color(0xFF8A8D93)
        val highlight = lerp(Color(0xFFDCE1E8), Color(0xFFF3EAD8), (warmMono + 0.4f).coerceIn(0f, 1f))
        return listOf(shadow, mid, highlight)
    }

    val shadowSplitSat = preset.settings["col_split_shadow_sat"].coerceIn(0f, 1f)
    val shadowSplitHue = preset.settings["col_split_shadow_hue"]
    val shadowTarget = if (shadowSplitSat > 0.05f) {
        Color.hsv(shadowSplitHue.mod(360f), (shadowSplitSat * 1.4f).coerceIn(0.2f, 0.85f), 0.45f)
    } else {
        val sw = preset.settings.shadowWheel
        val wheelTint = Color(
            red = (0.28f + sw.x * 0.25f).coerceIn(0.08f, 0.65f),
            green = (0.28f - (sw.x + sw.y) * 0.1f).coerceIn(0.08f, 0.65f),
            blue = (0.34f + sw.y * 0.25f).coerceIn(0.08f, 0.7f)
        )
        lerp(Color(0xFF1F242D), wheelTint, 0.55f)
    }
    val shadowSwatch = lerp(shadowTarget, accent, 0.22f)

    val warmth = preset.settings["wb_warmth_preview"].coerceIn(-0.5f, 0.5f)
    val highSplitSat = preset.settings["col_split_highlight_sat"].coerceIn(0f, 1f)
    val highSplitHue = preset.settings["col_split_highlight_hue"]
    val highlightTarget = if (highSplitSat > 0.05f) {
        Color.hsv(highSplitHue.mod(360f), (highSplitSat * 1.2f).coerceIn(0.18f, 0.75f), 0.94f)
    } else if (warmth >= 0f) {
        lerp(Color(0xFFF3EFE6), Color(0xFFFFD18A), warmth * 1.5f)
    } else {
        lerp(Color(0xFFEAF2FA), Color(0xFF9AD8FF), -warmth * 1.5f)
    }
    val highlightSwatch = lerp(highlightTarget, Color.White, 0.18f)

    return listOf(shadowSwatch, accent, highlightSwatch)
}

