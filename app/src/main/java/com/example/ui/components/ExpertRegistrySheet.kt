package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.AdjustmentDef
import com.example.model.AdjustmentRegistry
import com.example.model.CameraSettings
import com.example.model.ControlCategory
import com.example.model.ControlScope
import com.example.model.LensCapabilities
import com.example.ui.theme.AmberGold
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.ScopeHardwareColor
import com.example.ui.theme.ScopePostColor
import com.example.ui.theme.ScopePreviewColor
import com.example.ui.theme.ScopeVideoColor
import com.example.ui.theme.SignalEmerald

@Composable
fun ExpertRegistrySheet(
    settings: CameraSettings,
    lens: LensCapabilities,
    onUpdateParam: (String, Float) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<ControlCategory?>(null) }
    var expandedCategories by remember { mutableStateOf(setOf(ControlCategory.EXPOSURE)) }

    val filteredControls by remember(query, selectedCategory) {
        derivedStateOf {
            AdjustmentRegistry.all.filter { def ->
                val matchesCat = selectedCategory == null || def.category == selectedCategory
                val q = query.trim().lowercase()
                val matchesQuery = q.isEmpty() ||
                    def.label.lowercase().contains(q) ||
                    def.description.lowercase().contains(q) ||
                    def.scope.badge.lowercase().contains(q)
                matchesCat && matchesQuery
            }
        }
    }

    LiquidGlassSheetContainer(modifier = modifier) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
            LiquidGlassSheetHeader(
                title = "Expert Control Registry",
                subtitle = "${AdjustmentRegistry.count} unique controls · Showing ${filteredControls.size}",
                icon = Icons.Default.Tune,
                iconTint = SignalEmerald,
                closeTag = "close_registry_btn",
                closeContentDescription = "Close registry",
                onClose = onClose
            )

            Spacer(Modifier.height(4.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = AmberGold) },
                placeholder = { Text("Search ISO, grain, LUT, HDR, zebra...", color = InkMuted) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = liquidGlassTextFieldColors(AmberGold),
                modifier = Modifier.fillMaxWidth().testTag("registry_search_input")
            )

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(vertical = 8.dp)
            ) {
                item {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                        label = { Text("All (${AdjustmentRegistry.count})", style = MaterialTheme.typography.labelSmall) },
                        colors = liquidGlassChipColors(AmberGold),
                        border = liquidGlassChipBorder(selectedCategory == null, AmberGold)
                    )
                }
                items(ControlCategory.entries) { cat ->
                    val selected = selectedCategory == cat
                    FilterChip(
                        selected = selected,
                        onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                        label = { Text(cat.title, style = MaterialTheme.typography.labelSmall) },
                        colors = liquidGlassChipColors(AmberGold),
                        border = liquidGlassChipBorder(selected, AmberGold)
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxWidth().height(340.dp).testTag("registry_list"),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val showGroupedSections = selectedCategory == null && query.isBlank()
                if (showGroupedSections) {
                    ControlCategory.entries.forEach { cat ->
                        val defs = filteredControls.filter { it.category == cat }
                        if (defs.isNotEmpty()) {
                            val isExpanded = cat in expandedCategories
                            val catAccent = categoryAccentColor(cat)
                            val editedCount = defs.count { def ->
                                val supported = !(def.requiresManualFocus && !lens.supportsManualFocus) &&
                                    !(def.requiresFlash && !lens.supportsFlash)
                                supported && kotlin.math.abs(settings[def.key] - def.default) > 0.001f
                            }
                            item(key = "cat_header_${cat.name}") {
                                val chevronRotation by animateFloatAsState(
                                    targetValue = if (isExpanded) 180f else 0f,
                                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                    label = "registry_cat_chevron_${cat.name}"
                                )
                                LiquidGlassCard(
                                    selected = isExpanded,
                                    accentColor = catAccent,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .minimumInteractiveComponentSize()
                                        .clickable {
                                            expandedCategories = if (isExpanded) {
                                                expandedCategories - cat
                                            } else {
                                                expandedCategories + cat
                                            }
                                        }
                                        .testTag("registry_cat_${cat.name.lowercase()}")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(8.dp)
                                                    .clip(CircleShape)
                                                    .background(catAccent)
                                            )
                                            Text(
                                                text = cat.title,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = InkPrimary,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .background(catAccent.copy(alpha = 0.16f), RoundedCornerShape(6.dp))
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            ) {
                                                Text(
                                                    text = "${defs.size}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = catAccent,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                            if (editedCount > 0) {
                                                Text(
                                                    text = "$editedCount edited",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = AmberGold,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                        Icon(
                                            imageVector = Icons.Default.KeyboardArrowDown,
                                            contentDescription = if (isExpanded) "Collapse ${cat.title}" else "Expand ${cat.title}",
                                            tint = if (isExpanded) catAccent else InkSecondary,
                                            modifier = Modifier
                                                .size(20.dp)
                                                .rotate(chevronRotation)
                                        )
                                    }
                                }
                            }
                            if (isExpanded) {
                                items(defs, key = { it.key }) { def ->
                                    RegistryControlItem(
                                        def = def,
                                        settings = settings,
                                        lens = lens,
                                        onUpdateParam = onUpdateParam
                                    )
                                }
                            }
                        }
                    }
                } else {
                    items(filteredControls, key = { it.key }) { def ->
                        RegistryControlItem(
                            def = def,
                            settings = settings,
                            lens = lens,
                            onUpdateParam = onUpdateParam
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

private fun categoryAccentColor(category: ControlCategory): Color = when (category) {
    ControlCategory.EXPOSURE,
    ControlCategory.TONAL,
    ControlCategory.FOCUS -> ScopeHardwareColor
    ControlCategory.WHITE_BALANCE,
    ControlCategory.COLOR_GRADING,
    ControlCategory.EFFECTS -> ScopePreviewColor
    ControlCategory.DETAIL,
    ControlCategory.NOISE,
    ControlCategory.MONITORING -> SignalEmerald
    ControlCategory.COMPUTATIONAL -> AmberGold
    ControlCategory.VIDEO -> ScopeVideoColor
}

@Composable
private fun RegistryControlItem(
    def: AdjustmentDef,
    settings: CameraSettings,
    lens: LensCapabilities,
    onUpdateParam: (String, Float) -> Unit
) {
    val supported = !(def.requiresManualFocus && !lens.supportsManualFocus) &&
        !(def.requiresFlash && !lens.supportsFlash)
    val scopeColor = when (def.scope) {
        ControlScope.HARDWARE -> ScopeHardwareColor
        ControlScope.PREVIEW -> ScopePreviewColor
        ControlScope.VIDEO -> ScopeVideoColor
        ControlScope.POST -> ScopePostColor
    }
    val currentVal = settings[def.key]

    LiquidGlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        selected = supported && kotlin.math.abs(currentVal - def.default) > 0.001f,
        accentColor = scopeColor
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .background(scopeColor.copy(alpha = 0.20f), RoundedCornerShape(5.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(def.scope.badge, style = MaterialTheme.typography.labelSmall, color = scopeColor, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        def.label,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (supported) InkPrimary else InkMuted,
                        fontWeight = FontWeight.Medium
                    )
                }
                Text(
                    if (supported) def.formatValue(currentVal) else "N/A",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (supported) AmberGold else InkMuted
                )
                IconButton(
                    onClick = { onUpdateParam(def.key, def.default) },
                    enabled = supported
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = "Reset ${def.label}", tint = InkMuted, modifier = Modifier.size(16.dp))
                }
            }
            if (def.description.isNotBlank()) {
                Text(
                    if (supported) def.description else "${def.description} (Unsupported on ${lens.lensLabel})",
                    style = MaterialTheme.typography.labelSmall,
                    color = InkSecondary
                )
            }
            Slider(
                value = currentVal.coerceIn(def.min, def.max),
                onValueChange = { onUpdateParam(def.key, it) },
                valueRange = def.min..def.max,
                enabled = supported,
                colors = liquidGlassSliderColors(scopeColor),
                modifier = Modifier.fillMaxWidth().height(28.dp)
            )
        }
    }
}

