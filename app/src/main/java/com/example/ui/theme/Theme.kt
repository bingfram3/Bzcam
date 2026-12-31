package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val OptikDarkColorScheme = darkColorScheme(
    primary = AmberGold,
    onPrimary = ObsidianBlack,
    primaryContainer = AmberGoldDim,
    onPrimaryContainer = InkPrimary,
    secondary = OpticalCyan,
    onSecondary = ObsidianBlack,
    secondaryContainer = OpticalCyanDim,
    onSecondaryContainer = InkPrimary,
    tertiary = LensViolet,
    onTertiary = ObsidianBlack,
    error = CinemaRed,
    onError = InkPrimary,
    background = ObsidianBlack,
    onBackground = InkPrimary,
    surface = ObsidianSurface,
    onSurface = InkPrimary,
    surfaceVariant = ObsidianSurfaceElevated,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLowest = ObsidianBlack,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceElevated,
    surfaceContainerHigh = ObsidianSurfaceBright,
    surfaceContainerHighest = ObsidianBorder,
    outline = ObsidianBorder,
    outlineVariant = ObsidianSurfaceBright
)

private val OptikShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun OptikStudioTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = OptikDarkColorScheme,
        typography = Typography,
        shapes = OptikShapes,
        content = content
    )
}
