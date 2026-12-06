package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.core.AppThemeMode

private val LiaNovaMidnightColorScheme = darkColorScheme(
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

private val LiaNovaObsidianColorScheme = LiaNovaMidnightColorScheme.copy(
    background = Color(0xFF030306),
    surface = Color(0xFF09090F),
    surfaceVariant = Color(0xFF12121C),
    primary = Color(0xFF9333EA)
)

private val LiaNovaShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun LiaNovaTheme(
    themeMode: AppThemeMode = AppThemeMode.MIDNIGHT,
    content: @Composable () -> Unit
) {
    val scheme = when (themeMode) {
        AppThemeMode.DARK -> LiaNovaObsidianColorScheme
        AppThemeMode.MIDNIGHT, AppThemeMode.SYSTEM -> LiaNovaMidnightColorScheme
    }
    MaterialTheme(
        colorScheme = scheme,
        typography = LiaNovaTypography,
        shapes = LiaNovaShapes,
        content = content
    )
}
