package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Style
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AiOperationState
import com.example.model.AiRecipe
import com.example.model.ReferenceMatchMode
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CinemaRed
import com.example.ui.theme.GlassRimTop
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OpticalCyan

@Composable
fun ReferencePhotoSheet(
    referenceBitmap: Bitmap?,
    matchMode: ReferenceMatchMode,
    strength: Float,
    aiState: AiOperationState,
    lastRecipe: AiRecipe?,
    onPickFromGallery: () -> Unit,
    onUseLastCapture: () -> Unit,
    onSelectMatchMode: (ReferenceMatchMode) -> Unit,
    onStrengthChange: (Float) -> Unit,
    onAnalyze: (String) -> Unit,
    onSaveAsPreset: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    var note by remember { mutableStateOf("") }

    LiquidGlassSheetContainer(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            LiquidGlassSheetHeader(
                title = "Reference-Photo Camera Mode",
                subtitle = "Match mood, palette & tone from any image",
                icon = Icons.Default.Style,
                iconTint = OpticalCyan,
                closeTag = "close_ref_btn",
                closeContentDescription = "Close reference mode",
                onClose = onClose
            )

            Text(
                stringResource(R.string.ai_privacy_notice),
                style = MaterialTheme.typography.bodySmall,
                color = InkMuted
            )

            // Reference image picker / preview in Liquid Glass frame
            LiquidGlassSurface(
                shape = RoundedCornerShape(16.dp),
                accentBorder = if (referenceBitmap != null) OpticalCyan else null,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxWidth().height(150.dp)
                ) {
                    if (referenceBitmap != null) {
                        Image(
                            bitmap = referenceBitmap.asImageBitmap(),
                            contentDescription = "Selected reference photograph",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(150.dp)
                                .clip(RoundedCornerShape(16.dp))
                        )
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = null, tint = InkMuted, modifier = Modifier.size(32.dp))
                            Spacer(Modifier.height(6.dp))
                            Text("Pick a photo or use your last capture", style = MaterialTheme.typography.bodySmall, color = InkMuted)
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = onPickFromGallery,
                    border = BorderStroke(1.dp, OpticalCyan.copy(alpha = 0.8f)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("pick_ref_gallery_btn")
                ) {
                    Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp), tint = OpticalCyan)
                    Spacer(Modifier.width(6.dp))
                    Text("Gallery", color = OpticalCyan)
                }
                OutlinedButton(
                    onClick = onUseLastCapture,
                    border = BorderStroke(0.9.dp, GlassRimTop),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("use_last_capture_ref_btn")
                ) {
                    Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp), tint = InkPrimary)
                    Spacer(Modifier.width(6.dp))
                    Text("Last Shot", color = InkPrimary)
                }
            }

            Text("Style Strategy", style = MaterialTheme.typography.labelMedium, color = InkSecondary)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(ReferenceMatchMode.entries) { mode ->
                    val selected = matchMode == mode
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectMatchMode(mode) },
                        label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) },
                        colors = liquidGlassChipColors(OpticalCyan),
                        border = liquidGlassChipBorder(selected, OpticalCyan)
                    )
                }
            }

            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                placeholder = { Text("Optional instruction, e.g. keep skin tones natural", color = InkMuted) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = liquidGlassTextFieldColors(OpticalCyan),
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = { onAnalyze(note) },
                enabled = referenceBitmap != null && aiState !is AiOperationState.Thinking,
                colors = ButtonDefaults.buttonColors(containerColor = OpticalCyan, contentColor = ObsidianBlack),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("analyze_ref_btn")
            ) {
                if (aiState is AiOperationState.Thinking) {
                    CircularProgressIndicator(color = ObsidianBlack, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(aiState.status, maxLines = 1)
                } else {
                    Text("Analyze & Apply Camera Look", fontWeight = FontWeight.Bold)
                }
            }

            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Applied Style Strength", style = MaterialTheme.typography.labelMedium, color = InkSecondary)
                        Text("${(strength * 100).toInt()}%", style = MaterialTheme.typography.labelMedium, color = AmberGold, fontWeight = FontWeight.Bold)
                    }
                    Slider(
                        value = strength,
                        onValueChange = onStrengthChange,
                        valueRange = 0f..1.4f,
                        colors = liquidGlassSliderColors(AmberGold),
                        modifier = Modifier.fillMaxWidth().height(28.dp)
                    )
                }
            }

            if (aiState is AiOperationState.Error) {
                Text(aiState.message, style = MaterialTheme.typography.bodySmall, color = CinemaRed)
            }
            lastRecipe?.let { recipe ->
                RecipeSummaryCard(
                    recipe = recipe,
                    onSaveAsPreset = { onSaveAsPreset(recipe.title) },
                    onApplyAndShoot = onClose,
                    presetFolderLabel = "Presets → Reference Match"
                )
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}
