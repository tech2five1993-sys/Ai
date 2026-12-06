package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.core.AppThemeMode

private val SoftNeumorphicColorScheme = lightColorScheme(
    primary = ElectricViolet,
    onPrimary = NeumorphicOnAccentWhite,
    primaryContainer = DeepRoyalContainer,
    onPrimaryContainer = LuminousLavender,
    secondary = PlasmaOrchid,
    onSecondary = NeumorphicOnAccentWhite,
    secondaryContainer = NeumorphicIconBgLavender,
    onSecondaryContainer = LuminousLavender,
    tertiary = TelemetryCyan,
    onTertiary = NeumorphicOnAccentWhite,
    tertiaryContainer = DeepCyanContainer,
    onTertiaryContainer = Color(0xFF1E4E8C),
    background = ObsidianVoid,
    onBackground = StarlightWhite,
    surface = MidnightVelvet,
    onSurface = StarlightWhite,
    surfaceVariant = AmethystSurface,
    onSurfaceVariant = MistLavender,
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = AmethystSurface,
    surfaceContainer = MidnightVelvet,
    surfaceContainerHigh = AmethystSurfaceHigh,
    surfaceContainerHighest = AmethystSurfaceHighest,
    outline = DimIndigoOutline,
    outlineVariant = Color(0xFFE2E9F5),
    error = NeonRoseError,
    onError = NeumorphicOnAccentWhite,
    errorContainer = DeepRoseContainer,
    onErrorContainer = Color(0xFF8C1D35)
)

private val SoftNeumorphicCoolMistScheme = SoftNeumorphicColorScheme.copy(
    background = Color(0xFFE9EFF8),
    surface = Color(0xFFF1F5FC),
    surfaceVariant = Color(0xFFF8FAFE),
    primary = Color(0xFF4672EB)
)

private val LiaNovaShapes = Shapes(
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun LiaNovaTheme(
    themeMode: AppThemeMode = AppThemeMode.MIDNIGHT,
    content: @Composable () -> Unit
) {
    val scheme = when (themeMode) {
        AppThemeMode.DARK -> SoftNeumorphicCoolMistScheme
        AppThemeMode.MIDNIGHT, AppThemeMode.SYSTEM -> SoftNeumorphicColorScheme
    }
    MaterialTheme(
        colorScheme = scheme,
        typography = LiaNovaTypography,
        shapes = LiaNovaShapes,
        content = content
    )
}
