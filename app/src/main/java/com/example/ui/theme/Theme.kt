package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val AuraDarkColorScheme = darkColorScheme(
    primary = JarvisTurquoise,
    onPrimary = Color(0xFF002026),
    primaryContainer = JarvisTurquoiseMuted,
    onPrimaryContainer = JarvisTurquoiseBright,
    secondary = WarmAmber,
    onSecondary = Color(0xFF281600),
    secondaryContainer = WarmAmberDeep,
    onSecondaryContainer = WarmAmberSoft,
    tertiary = SuccessEmerald,
    onTertiary = Color(0xFF00211B),
    background = ObsidianBg,
    onBackground = TextIceWhite,
    surface = ObsidianSurface,
    onSurface = TextIceWhite,
    surfaceVariant = ObsidianSurfaceContainer,
    onSurfaceVariant = TextMistSlate,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ObsidianSurfaceLow,
    surfaceContainer = ObsidianSurfaceContainer,
    surfaceContainerHigh = ObsidianSurfaceHigh,
    surfaceContainerHighest = ObsidianSurfaceHighest,
    outline = SlateOutline,
    outlineVariant = SlateOutlineVariant,
    error = ErrorCoral,
    onError = Color(0xFF33060A),
    errorContainer = ErrorContainerDark,
    onErrorContainer = Color(0xFFFFDADA)
)

private val AuraLightColorScheme = lightColorScheme(
    primary = DaylightTurquoisePrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFC2F3FA),
    onPrimaryContainer = Color(0xFF002026),
    secondary = DaylightAmberSecondary,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE7C2),
    onSecondaryContainer = Color(0xFF361D00),
    tertiary = Color(0xFF0F766E),
    onTertiary = Color.White,
    background = DaylightBg,
    onBackground = DaylightOnSurface,
    surface = DaylightSurface,
    onSurface = DaylightOnSurface,
    surfaceVariant = DaylightSurfaceContainer,
    onSurfaceVariant = DaylightOnSurfaceVariant,
    outline = Color(0xFFBDD0DF),
    outlineVariant = Color(0xFFD7E5F0),
    error = Color(0xFFBA1A1A),
    onError = Color.White
)

private val AuraShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun AuraEvTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) AuraDarkColorScheme else AuraLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = AuraShapes,
        content = content
    )
}
