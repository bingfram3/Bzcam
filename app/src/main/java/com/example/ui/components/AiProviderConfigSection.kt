package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.model.AiApiProtocol
import com.example.model.AiEngineType
import com.example.model.AiProviderCatalog
import com.example.model.AiProviderConfig
import com.example.ui.theme.AmberGold
import com.example.ui.theme.CinemaRed
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.OpticalCyan
import com.example.ui.theme.SignalEmerald

@Composable
fun AiProviderConfigSection(
    config: AiProviderConfig,
    testStatus: String?,
    fetchedModels: List<String>,
    isFetchingModels: Boolean,
    onSave: (AiProviderConfig, String?) -> Unit,
    onTest: (AiProviderConfig, String?) -> Unit,
    onFetchModels: (AiProviderConfig, String?) -> Unit
) {
    var engine by remember(config) { mutableStateOf(config.engineType) }
    var providerId by remember(config) { mutableStateOf(config.providerId) }
    var protocol by remember(config) { mutableStateOf(config.protocol) }
    var providerName by remember(config) { mutableStateOf(config.providerName) }
    var baseUrl by remember(config) { mutableStateOf(config.baseUrl) }
    var modelName by remember(config) { mutableStateOf(config.modelName) }
    var visionCapable by remember(config) { mutableStateOf(config.visionCapable) }
    var apiKeyInput by remember { mutableStateOf("") }
    var modelFilter by remember { mutableStateOf("") }

    val selectedPreset = remember(providerId) { AiProviderCatalog.byId(providerId) }
    val draftConfig = AiProviderConfig(
        engineType = engine,
        providerId = providerId,
        protocol = protocol,
        providerName = providerName.ifBlank { selectedPreset?.displayName ?: "Custom API" },
        baseUrl = baseUrl,
        modelName = modelName,
        visionCapable = visionCapable,
        hasApiKey = config.hasApiKey || apiKeyInput.isNotBlank()
    )

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            AiEngineType.entries.forEach { type ->
                val selected = engine == type
                FilterChip(
                    selected = selected,
                    onClick = { engine = type },
                    label = { Text(type.label, style = MaterialTheme.typography.labelSmall) },
                    colors = liquidGlassChipColors(AmberGold),
                    border = liquidGlassChipBorder(selected, AmberGold),
                    modifier = Modifier.weight(1f).testTag("ai_engine_${type.name.lowercase()}")
                )
            }
        }

        if (engine == AiEngineType.GEMINI_FIREBASE) {
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    "Built-in Gemini uses Firebase AI Logic + App Check attestation with no API key required. Deep camera recipes use gemini-4-carbon with high thinking.",
                    style = MaterialTheme.typography.bodySmall,
                    color = InkSecondary,
                    modifier = Modifier.padding(12.dp)
                )
            }
            Button(
                onClick = { onSave(config.copy(engineType = engine), null) },
                colors = ButtonDefaults.buttonColors(containerColor = AmberGold, contentColor = ObsidianBlack),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("use_builtin_gemini_btn")
            ) { Text("Use Built-in Gemini", fontWeight = FontWeight.Bold) }
        } else {
            Text("Provider Preset", style = MaterialTheme.typography.labelSmall, color = InkSecondary)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(AiProviderCatalog.presets, key = { it.id }) { preset ->
                    val selected = providerId == preset.id
                    FilterChip(
                        selected = selected,
                        onClick = {
                            providerId = preset.id
                            protocol = preset.protocol
                            if (preset.id != "custom") {
                                providerName = preset.displayName
                                baseUrl = preset.baseUrl
                                modelName = preset.defaultModel
                                visionCapable = preset.defaultVision
                            } else if (baseUrl.isBlank()) {
                                providerName = "Custom API"
                            }
                            modelFilter = ""
                        },
                        label = { Text(preset.displayName, style = MaterialTheme.typography.labelSmall) },
                        colors = liquidGlassChipColors(OpticalCyan),
                        border = liquidGlassChipBorder(selected, OpticalCyan),
                        modifier = Modifier.testTag("ai_provider_${preset.id}")
                    )
                }
            }

            if (providerId == "custom") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    AiApiProtocol.entries.forEach { proto ->
                        val selected = protocol == proto
                        FilterChip(
                            selected = selected,
                            onClick = { protocol = proto },
                            label = { Text(proto.label, style = MaterialTheme.typography.labelSmall) },
                            colors = liquidGlassChipColors(AmberGold),
                            border = liquidGlassChipBorder(selected, AmberGold),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            } else {
                Text(
                    "Protocol: ${protocol.label}" + if (providerId == "openrouter") " · OpenRouter headers & JSON fallback enabled" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = InkMuted
                )
            }

            val suggested = selectedPreset?.suggestedModels.orEmpty()
            if (suggested.isNotEmpty()) {
                Text("Quick Models", style = MaterialTheme.typography.labelSmall, color = InkSecondary)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(suggested, key = { it.id }) { m ->
                        val selected = modelName == m.id
                        FilterChip(
                            selected = selected,
                            onClick = {
                                modelName = m.id
                                visionCapable = m.visionCapable
                            },
                            label = {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(m.label, style = MaterialTheme.typography.labelSmall)
                                    if (m.visionCapable) {
                                        Icon(
                                            Icons.Default.Visibility,
                                            contentDescription = "Vision capable",
                                            modifier = Modifier.size(12.dp),
                                            tint = if (selected) AmberGold else InkMuted
                                        )
                                    }
                                }
                            },
                            colors = liquidGlassChipColors(AmberGold),
                            border = liquidGlassChipBorder(selected, AmberGold)
                        )
                    }
                }
            }

            OutlinedTextField(
                value = providerName,
                onValueChange = { providerName = it },
                label = { Text("Provider Name") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = liquidGlassTextFieldColors(AmberGold),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = baseUrl,
                onValueChange = {
                    baseUrl = it
                    val inferred = AiProviderCatalog.inferProviderId(it)
                    if (providerId != "custom" && inferred != providerId && inferred != "custom") {
                        providerId = inferred
                    }
                },
                label = { Text("HTTPS Base URL") },
                placeholder = { Text("https://openrouter.ai/api/v1", color = InkMuted) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = liquidGlassTextFieldColors(AmberGold),
                modifier = Modifier.fillMaxWidth().testTag("ai_base_url_input")
            )
            OutlinedTextField(
                value = modelName,
                onValueChange = { modelName = it },
                label = { Text("Model ID") },
                placeholder = { Text(selectedPreset?.defaultModel ?: "vendor/model-name", color = InkMuted) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = liquidGlassTextFieldColors(AmberGold),
                modifier = Modifier.fillMaxWidth().testTag("ai_model_input")
            )

            if (protocol == AiApiProtocol.OPENAI_COMPATIBLE) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { onFetchModels(draftConfig, apiKeyInput.ifBlank { null }) },
                        enabled = !isFetchingModels && baseUrl.isNotBlank(),
                        border = BorderStroke(0.9.dp, OpticalCyan.copy(alpha = 0.7f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(48.dp).testTag("ai_fetch_models_btn")
                    ) {
                        Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp), tint = OpticalCyan)
                        Spacer(Modifier.width(6.dp))
                        Text(if (isFetchingModels) "Loading..." else "Fetch Models", style = MaterialTheme.typography.labelSmall, color = OpticalCyan)
                    }
                    if (fetchedModels.isNotEmpty()) {
                        OutlinedTextField(
                            value = modelFilter,
                            onValueChange = { modelFilter = it },
                            placeholder = { Text("Filter ${fetchedModels.size}...", style = MaterialTheme.typography.labelSmall, color = InkMuted) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = liquidGlassTextFieldColors(OpticalCyan),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                if (fetchedModels.isNotEmpty()) {
                    val filtered = remember(fetchedModels, modelFilter) {
                        if (modelFilter.isBlank()) fetchedModels.take(30)
                        else fetchedModels.filter { it.contains(modelFilter, ignoreCase = true) }.take(30)
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(filtered, key = { it }) { id ->
                            val selected = modelName == id
                            FilterChip(
                                selected = selected,
                                onClick = { modelName = id },
                                label = { Text(id, style = MaterialTheme.typography.labelSmall) },
                                colors = liquidGlassChipColors(OpticalCyan),
                                border = liquidGlassChipBorder(selected, OpticalCyan)
                            )
                        }
                    }
                }
            }

            OutlinedTextField(
                value = apiKeyInput,
                onValueChange = { apiKeyInput = it },
                label = {
                    Text(
                        if (config.hasApiKey) "API Key (encrypted — enter to replace)"
                        else "API Key (${selectedPreset?.keyHint ?: "encrypted via Keystore"})"
                    )
                },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = liquidGlassTextFieldColors(AmberGold),
                modifier = Modifier.fillMaxWidth().testTag("ai_api_key_input")
            )
            LiquidGlassCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Model supports Vision input", style = MaterialTheme.typography.bodySmall, color = InkPrimary)
                    Switch(
                        checked = visionCapable,
                        onCheckedChange = { visionCapable = it },
                        colors = liquidGlassSwitchColors(AmberGold)
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = {
                        onSave(draftConfig, apiKeyInput.ifBlank { null })
                        apiKeyInput = ""
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AmberGold, contentColor = ObsidianBlack),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("ai_save_config_btn")
                ) { Text("Save Encrypted", fontWeight = FontWeight.Bold) }
                OutlinedButton(
                    onClick = { onTest(draftConfig, apiKeyInput.ifBlank { null }) },
                    border = BorderStroke(1.dp, OpticalCyan.copy(alpha = 0.85f)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.height(48.dp).testTag("ai_test_config_btn")
                ) { Text("Test", color = OpticalCyan) }
            }
            if (!testStatus.isNullOrBlank()) {
                val statusColor = when {
                    testStatus.startsWith("Failed", ignoreCase = true) -> CinemaRed
                    testStatus.startsWith("Connected", ignoreCase = true) || testStatus.startsWith("Loaded", ignoreCase = true) -> SignalEmerald
                    else -> OpticalCyan
                }
                Text(testStatus, style = MaterialTheme.typography.labelSmall, color = statusColor)
            }
        }
    }
}
