package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.AiEngineType
import com.example.model.AiOperationState
import com.example.model.AiProviderConfig
import com.example.model.AiRecipe
import com.example.model.ControlScope
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CinemaRed
import com.example.ui.theme.GlassRimTop
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.LensViolet
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.ScopeHardwareColor
import com.example.ui.theme.ScopePostColor
import com.example.ui.theme.ScopePreviewColor
import com.example.ui.theme.ScopeVideoColor
import com.example.ui.theme.SignalEmerald

private val quickAiPrompts = listOf(
    "Professional DSLR look",
    "Cinematic Japanese night photography",
    "Warm lighting, preserve natural skin tones",
    "Best possible low-light photograph",
    "Make the video look like a movie",
    "Soft natural colors with detailed shadows"
)

@Composable
fun AiOperatorSheet(
    aiState: AiOperationState,
    lastRecipe: AiRecipe?,
    aiConfig: AiProviderConfig,
    connectionTestStatus: String?,
    fetchedModels: List<String>,
    isFetchingModels: Boolean,
    canUndo: Boolean,
    onSubmitPrompt: (String) -> Unit,
    onUndo: () -> Unit,
    onSaveRecipePreset: (String) -> Unit,
    onSaveAiConfig: (AiProviderConfig, String?) -> Unit,
    onTestConnection: (AiProviderConfig, String?) -> Unit,
    onFetchModels: (AiProviderConfig, String?) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    var promptText by remember { mutableStateOf("") }
    var showSettings by remember { mutableStateOf(false) }

    LiquidGlassSheetContainer(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .verticalScroll(rememberScrollState())
        ) {
            LiquidGlassSheetHeader(
                title = "AI Camera Operator",
                subtitle = if (aiConfig.engineType == AiEngineType.GEMINI_FIREBASE) {
                    "Gemini High Thinking · Built-in"
                } else {
                    "${aiConfig.providerName} · ${aiConfig.modelName}"
                },
                icon = Icons.Default.AutoAwesome,
                iconTint = AmberGold,
                closeTag = "close_ai_btn",
                closeContentDescription = "Close AI operator",
                onClose = onClose,
                extraActions = {
                    IconButton(onClick = { showSettings = !showSettings }, modifier = Modifier.testTag("ai_settings_btn")) {
                        Icon(Icons.Default.Settings, contentDescription = "AI Provider Settings", tint = if (showSettings) AmberGold else InkMuted)
                    }
                }
            )

            if (showSettings) {
                Spacer(Modifier.height(8.dp))
                AiProviderConfigSection(
                    config = aiConfig,
                    testStatus = connectionTestStatus,
                    fetchedModels = fetchedModels,
                    isFetchingModels = isFetchingModels,
                    onSave = onSaveAiConfig,
                    onTest = onTestConnection,
                    onFetchModels = onFetchModels
                )
            } else {
                Spacer(Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(quickAiPrompts) { suggestion ->
                        FilterChip(
                            selected = false,
                            onClick = { promptText = suggestion },
                            label = { Text(suggestion, style = MaterialTheme.typography.labelSmall) },
                            colors = liquidGlassChipColors(AmberGold),
                            border = liquidGlassChipBorder(false, AmberGold)
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = promptText,
                    onValueChange = { promptText = it },
                    placeholder = { Text("Describe the photo or video look you want...", color = InkMuted) },
                    shape = RoundedCornerShape(16.dp),
                    colors = liquidGlassTextFieldColors(AmberGold),
                    modifier = Modifier.fillMaxWidth().testTag("ai_prompt_input"),
                    minLines = 2,
                    maxLines = 4
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { onSubmitPrompt(promptText) },
                        enabled = promptText.isNotBlank() && aiState !is AiOperationState.Thinking,
                        colors = ButtonDefaults.buttonColors(containerColor = AmberGold, contentColor = ObsidianBlack),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("ai_apply_btn")
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Configure Camera", fontWeight = FontWeight.Bold)
                    }
                    if (canUndo) {
                        OutlinedButton(
                            onClick = onUndo,
                            border = BorderStroke(0.9.dp, GlassRimTop),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo AI changes", tint = InkPrimary)
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                when (aiState) {
                    is AiOperationState.Thinking -> {
                        LiquidGlassCard(
                            selected = true,
                            accentColor = OpticalCyan,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(color = OpticalCyan, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                                Text(aiState.status, style = MaterialTheme.typography.bodySmall, color = OpticalCyan)
                            }
                        }
                    }
                    is AiOperationState.Error -> {
                        LiquidGlassCard(
                            selected = true,
                            accentColor = CinemaRed,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                aiState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = InkPrimary,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                    else -> {
                        lastRecipe?.let { recipe ->
                            RecipeSummaryCard(
                                recipe = recipe,
                                onSaveAsPreset = { onSaveRecipePreset(recipe.title) },
                                onApplyAndShoot = onClose,
                                presetFolderLabel = "Presets → AI Recipes"
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
fun RecipeSummaryCard(
    recipe: AiRecipe,
    onSaveAsPreset: () -> Unit,
    onApplyAndShoot: (() -> Unit)? = null,
    presetFolderLabel: String = "Presets",
    modifier: Modifier = Modifier
) {
    var expandChanges by remember(recipe) { mutableStateOf(true) }
    var expandGuidance by remember(recipe) { mutableStateOf(true) }

    LiquidGlassCard(
        modifier = modifier.fillMaxWidth(),
        selected = true,
        accentColor = AmberGold,
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(recipe.title, style = MaterialTheme.typography.titleSmall, color = AmberGold, fontWeight = FontWeight.Bold)
                if (recipe.photographicStyle.isNotBlank()) {
                    Text(recipe.photographicStyle, style = MaterialTheme.typography.labelSmall, color = OpticalCyan)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onApplyAndShoot != null) {
                    Button(
                        onClick = onApplyAndShoot,
                        colors = ButtonDefaults.buttonColors(containerColor = AmberGold, contentColor = ObsidianBlack),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("apply_ai_recipe_btn")
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Apply", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    }
                }
                OutlinedButton(
                    onClick = onSaveAsPreset,
                    border = BorderStroke(1.dp, AmberGold.copy(alpha = 0.85f)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("save_ai_recipe_preset_btn")
                ) {
                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(15.dp), tint = AmberGold)
                    Spacer(Modifier.width(4.dp))
                    Text("Save Preset", style = MaterialTheme.typography.labelSmall, color = AmberGold, maxLines = 1)
                }
            }
            Text(
                text = "Already live on preview · Save Preset stores this look in $presetFolderLabel.",
                style = MaterialTheme.typography.labelSmall,
                color = InkMuted
            )

            if (recipe.summary.isNotBlank()) {
                Text(recipe.summary, style = MaterialTheme.typography.bodySmall, color = InkSecondary)
            }

            if (recipe.colorPalette.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    recipe.colorPalette.take(5).forEach { hex ->
                        val parsedColor = runCatching { Color(android.graphics.Color.parseColor(hex)) }
                            .getOrDefault(AmberGold)
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .background(parsedColor, RoundedCornerShape(7.dp))
                                .border(0.8.dp, GlassRimTop, RoundedCornerShape(7.dp))
                        )
                    }
                }
            }

            if (recipe.changes.isNotEmpty()) {
                LiquidGlassAccordionCard(
                    title = "What AI Changed (${recipe.changes.size})",
                    subtitle = "Tap to collapse parameter diff",
                    expanded = expandChanges,
                    onToggle = { expandChanges = !expandChanges },
                    accentColor = SignalEmerald
                ) {
                    recipe.changes.take(24).forEach { diff ->
                        val badgeColor = when (diff.scope) {
                            ControlScope.HARDWARE -> ScopeHardwareColor
                            ControlScope.PREVIEW -> ScopePreviewColor
                            ControlScope.VIDEO -> ScopeVideoColor
                            ControlScope.POST -> ScopePostColor
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Box(
                                    modifier = Modifier
                                        .background(badgeColor.copy(alpha = 0.2f), RoundedCornerShape(5.dp))
                                        .padding(horizontal = 5.dp, vertical = 2.dp)
                                ) {
                                    Text(diff.scope.badge, style = MaterialTheme.typography.labelSmall, color = badgeColor)
                                }
                                Text(diff.label, style = MaterialTheme.typography.bodySmall, color = InkPrimary)
                            }
                            Text("${diff.oldValue} → ${diff.newValue}", style = MaterialTheme.typography.labelSmall, color = SignalEmerald)
                        }
                    }
                }
            }

            if (recipe.physicalLimitations.isNotEmpty() || recipe.compositionTips.isNotEmpty()) {
                LiquidGlassAccordionCard(
                    title = "Optics & Shooting Guidance",
                    subtitle = "Physical sensor notes & framing tips",
                    expanded = expandGuidance,
                    onToggle = { expandGuidance = !expandGuidance },
                    accentColor = OpticalCyan
                ) {
                    if (recipe.physicalLimitations.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(LensViolet.copy(alpha = 0.12f), RoundedCornerShape(10.dp))
                                .padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text("Hardware & Physical Notes", style = MaterialTheme.typography.labelSmall, color = LensViolet, fontWeight = FontWeight.Bold)
                            recipe.physicalLimitations.forEach { lim ->
                                Text("• $lim", style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                            }
                        }
                    }
                    if (recipe.compositionTips.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Shooting & Lighting Tips", style = MaterialTheme.typography.labelSmall, color = OpticalCyan, fontWeight = FontWeight.Bold)
                            recipe.compositionTips.forEach { tip ->
                                Text("• $tip", style = MaterialTheme.typography.bodySmall, color = InkSecondary)
                            }
                        }
                    }
                }
            }
        }
    }
}
