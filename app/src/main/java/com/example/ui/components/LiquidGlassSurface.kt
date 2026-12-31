package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SelectableChipColors
import androidx.compose.material3.SliderColors
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AmberGold
import com.example.ui.theme.AmberGoldSoft
import com.example.ui.theme.AmberRimHighlight
import com.example.ui.theme.GlassCapsuleBottom
import com.example.ui.theme.GlassCapsuleTop
import com.example.ui.theme.GlassCardElevated
import com.example.ui.theme.GlassCardFill
import com.example.ui.theme.GlassFillBottom
import com.example.ui.theme.GlassFillTop
import com.example.ui.theme.GlassInnerSheen
import com.example.ui.theme.GlassRimBottom
import com.example.ui.theme.GlassRimMid
import com.example.ui.theme.GlassRimTop
import com.example.ui.theme.GlassSheetBottom
import com.example.ui.theme.GlassSheetTop
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkPrimary
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.ObsidianBlack

/**
 * Reusable Apple-inspired Liquid Glass visual primitives.
 * Uses layered translucent dark smoked fills, directional specular top-rim reflections,
 * subtle inner upper-edge sheen, and smooth low-overhead spring animations.
 */

fun liquidGlassBorderBrush(
    accentColor: Color? = null
): Brush {
    val top = accentColor?.copy(alpha = 0.62f) ?: GlassRimTop
    val mid = accentColor?.copy(alpha = 0.22f) ?: GlassRimMid
    val bottom = accentColor?.copy(alpha = 0.12f) ?: GlassRimBottom
    return Brush.verticalGradient(listOf(top, mid, bottom))
}

@Composable
fun LiquidGlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(18.dp),
    accentBorder: Color? = null,
    borderWidth: Dp = 0.85.dp,
    elevated: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    val topFill = if (elevated) GlassFillTop else GlassCapsuleTop
    val bottomFill = if (elevated) GlassFillBottom else GlassCapsuleBottom
    val tintOverlay = accentBorder?.copy(alpha = 0.08f) ?: Color.Transparent

    Box(
        modifier = modifier
            .clip(shape)
            .background(Brush.verticalGradient(listOf(topFill, bottomFill)))
            .background(tintOverlay)
            .drawBehind {
                // Soft upper internal specular sheen for glass depth
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(GlassInnerSheen, Color.Transparent),
                        startY = 0f,
                        endY = size.height * 0.45f
                    ),
                    topLeft = Offset.Zero,
                    size = Size(size.width, size.height * 0.45f),
                    cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx())
                )
            }
            .border(
                BorderStroke(borderWidth, liquidGlassBorderBrush(accentBorder)),
                shape
            ),
        content = content
    )
}

@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(16.dp),
    selected: Boolean = false,
    accentColor: Color = AmberGold,
    content: @Composable ColumnScope.() -> Unit
) {
    val borderColor by animateColorAsState(
        targetValue = if (selected) accentColor.copy(alpha = 0.78f) else GlassRimTop,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "glass_card_border"
    )
    val fillTop = if (selected) GlassCardElevated else GlassCardFill
    val fillBottom = if (selected) GlassCapsuleBottom else ObsidianBlack.copy(alpha = 0.78f)

    Column(
        modifier = modifier
            .clip(shape)
            .background(Brush.verticalGradient(listOf(fillTop, fillBottom)))
            .then(
                if (selected) Modifier.background(accentColor.copy(alpha = 0.07f)) else Modifier
            )
            .border(
                width = if (selected) 1.1.dp else 0.75.dp,
                brush = Brush.verticalGradient(
                    listOf(
                        borderColor,
                        if (selected) accentColor.copy(alpha = 0.25f) else GlassRimMid,
                        GlassRimBottom
                    )
                ),
                shape = shape
            ),
        content = content
    )
}

@Composable
fun LiquidGlassSheetContainer(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(sheetShape)
            .background(Brush.verticalGradient(listOf(GlassSheetTop, GlassSheetBottom)))
            .border(
                BorderStroke(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        listOf(
                            GlassRimTop,
                            AmberRimHighlight.copy(alpha = 0.14f),
                            GlassRimBottom
                        )
                    )
                ),
                shape = sheetShape
            )
    ) {
        // Minimal translucent pill drag handle
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp, bottom = 2.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .width(40.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.26f))
            )
        }
        content()
    }
}

@Composable
fun LiquidGlassSheetHeader(
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconTint: Color = AmberGold,
    closeTag: String,
    closeContentDescription: String,
    onClose: () -> Unit,
    extraActions: (@Composable RowScope.() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            if (icon != null) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(iconTint.copy(alpha = 0.16f))
                        .border(0.8.dp, iconTint.copy(alpha = 0.45f), CircleShape)
                ) {
                    Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(18.dp))
                }
            }
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = InkPrimary,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = InkSecondary,
                        maxLines = 1
                    )
                }
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            extraActions?.invoke(this)
            IconButton(
                onClick = onClose,
                modifier = Modifier.testTag(closeTag)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.08f))
                        .border(0.7.dp, GlassRimTop, CircleShape)
                ) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = closeContentDescription,
                        tint = InkPrimary,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun LiquidGlassAccordionCard(
    title: String,
    subtitle: String? = null,
    expanded: Boolean,
    onToggle: () -> Unit,
    accentColor: Color = AmberGold,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "accordion_chevron"
    )
    LiquidGlassCard(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = spring(stiffness = Spring.StiffnessMediumLow)),
        selected = expanded,
        accentColor = accentColor
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggle)
                .padding(horizontal = 12.dp, vertical = 10.dp),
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
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(accentColor)
                )
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = InkPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = InkMuted
                        )
                    }
                }
            }
            Icon(
                imageVector = Icons.Default.KeyboardArrowDown,
                contentDescription = if (expanded) "Collapse $title" else "Expand $title",
                tint = if (expanded) accentColor else InkSecondary,
                modifier = Modifier
                    .size(20.dp)
                    .rotate(chevronRotation)
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                content = content
            )
        }
    }
}

@Composable
fun liquidGlassSliderColors(
    accent: Color = AmberGold
): SliderColors = SliderDefaults.colors(
    thumbColor = accent,
    activeTrackColor = accent,
    inactiveTrackColor = Color.White.copy(alpha = 0.14f)
)

@Composable
fun liquidGlassChipColors(
    selectedAccent: Color = AmberGold
): SelectableChipColors = FilterChipDefaults.filterChipColors(
    containerColor = ObsidianBlack.copy(alpha = 0.56f),
    labelColor = InkSecondary,
    selectedContainerColor = selectedAccent.copy(alpha = 0.22f),
    selectedLabelColor = selectedAccent,
    selectedLeadingIconColor = selectedAccent
)

@Composable
fun liquidGlassChipBorder(
    selected: Boolean,
    selectedAccent: Color = AmberGold
) = FilterChipDefaults.filterChipBorder(
    enabled = true,
    selected = selected,
    borderColor = GlassRimMid,
    selectedBorderColor = selectedAccent.copy(alpha = 0.72f),
    borderWidth = 0.75.dp,
    selectedBorderWidth = 1.dp
)

@Composable
fun liquidGlassTextFieldColors(
    accent: Color = AmberGold
): TextFieldColors = OutlinedTextFieldDefaults.colors(
    focusedTextColor = InkPrimary,
    unfocusedTextColor = InkPrimary,
    cursorColor = accent,
    focusedBorderColor = accent.copy(alpha = 0.85f),
    unfocusedBorderColor = GlassRimTop,
    focusedLabelColor = accent,
    unfocusedLabelColor = InkSecondary,
    focusedContainerColor = ObsidianBlack.copy(alpha = 0.52f),
    unfocusedContainerColor = ObsidianBlack.copy(alpha = 0.42f)
)

@Composable
fun liquidGlassSwitchColors(
    accent: Color = AmberGold
): SwitchColors = SwitchDefaults.colors(
    checkedThumbColor = ObsidianBlack,
    checkedTrackColor = accent,
    checkedBorderColor = accent,
    uncheckedThumbColor = InkSecondary,
    uncheckedTrackColor = ObsidianBlack.copy(alpha = 0.65f),
    uncheckedBorderColor = GlassRimTop
)
