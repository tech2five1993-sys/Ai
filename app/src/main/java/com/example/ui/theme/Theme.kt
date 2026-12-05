package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val LiaNovaDarkColorScheme = darkColorScheme(
    primary = ElectricViolet,
    onPrimary = StarlightWhite,
    primaryContainer = DeepRoyalContainer,
    onPrimaryContainer = LuminousLavender,
    secondary = PlasmaOrchid,
    onSecondary = ObsidianVoid,
    secondaryContainer = AmethystSurfaceHigh,
    onSecondaryContainer = LuminousLavender,
    tertiary = TelemetryCyan,
    onTertiary = ObsidianVoid,
    tertiaryContainer = DeepCyanContainer,
    onTertiaryContainer = StarlightWhite,
    background = ObsidianVoid,
    onBackground = StarlightWhite,
    surface = MidnightVelvet,
    onSurface = StarlightWhite,
    surfaceVariant = AmethystSurface,
    onSurfaceVariant = MistLavender,
    surfaceContainerLowest = ObsidianVoid,
    surfaceContainerLow = MidnightVelvet,
    surfaceContainer = AmethystSurface,
    surfaceContainerHigh = AmethystSurfaceHigh,
    surfaceContainerHighest = AmethystSurfaceHighest,
    outline = DimIndigoOutline,
    outlineVariant = GlowingBorderColor,
    error = NeonRoseError,
    onError = ObsidianVoid,
    errorContainer = DeepRoseContainer,
    onErrorContainer = StarlightWhite
)

private val LiaNovaShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun LiaNovaTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = LiaNovaDarkColorScheme,
        typography = LiaNovaTypography,
        shapes = LiaNovaShapes,
        content = content
    )
}
