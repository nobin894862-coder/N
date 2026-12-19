package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val SignalPulseColorScheme = darkColorScheme(
    primary = BullionGold,
    onPrimary = OnBullionGold,
    primaryContainer = BullionGoldContainer,
    onPrimaryContainer = BullionGoldSoft,
    secondary = EmeraldSignal,
    onSecondary = OnEmerald,
    secondaryContainer = EmeraldContainer,
    onSecondaryContainer = EmeraldBright,
    tertiary = CyanAi,
    onTertiary = ObsidianBg,
    tertiaryContainer = CyanAiContainer,
    onTertiaryContainer = CyanAiBright,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ObsidianSurfaceLow,
    surfaceContainer = ObsidianSurface,
    surfaceContainerHigh = ObsidianSurfaceHigh,
    surfaceContainerHighest = ObsidianSurfaceHighest,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineVariant,
    error = CrimsonSignal,
    onError = OnCrimson,
    errorContainer = CrimsonContainer,
    onErrorContainer = CrimsonBright,
)

val SignalPulseShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun SignalPulseTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = SignalPulseColorScheme,
        typography = AppTypography,
        shapes = SignalPulseShapes,
        content = content,
    )
}
