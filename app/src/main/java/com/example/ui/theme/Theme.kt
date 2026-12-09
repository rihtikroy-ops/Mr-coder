package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val MrCoderDarkColorScheme = darkColorScheme(
    primary = NeonGreen,
    onPrimary = Obsidian,
    primaryContainer = NeonGreenDim,
    onPrimaryContainer = NeonGreen,
    secondary = NeonCyan,
    onSecondary = Obsidian,
    secondaryContainer = NeonCyanDim,
    onSecondaryContainer = NeonCyan,
    tertiary = VioletAccent,
    onTertiary = Obsidian,
    background = Obsidian,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = ObsidianCard,
    onSurfaceVariant = TextSecondary,
    surfaceContainer = ObsidianCard,
    surfaceContainerHigh = ObsidianElevated,
    outline = ObsidianBorder,
    error = CoralRed,
    onError = Obsidian,
    errorContainer = CoralDim,
    onErrorContainer = CoralRed,
)

private val MrCoderShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun MrCoderTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MrCoderDarkColorScheme,
        typography = Typography,
        shapes = MrCoderShapes,
        content = content,
    )
}
