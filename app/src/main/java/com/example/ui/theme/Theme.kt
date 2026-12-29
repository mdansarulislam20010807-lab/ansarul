package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val NovaDarkColorScheme = darkColorScheme(
    primary = NovaCyan,
    onPrimary = Color(0xFF002029),
    primaryContainer = NovaCyanContainerDark,
    onPrimaryContainer = Color(0xFFBFF5FF),
    secondary = NovaIndigo,
    onSecondary = Color(0xFF101342),
    secondaryContainer = NovaIndigoContainerDark,
    onSecondaryContainer = Color(0xFFDCE1FF),
    tertiary = NovaEmerald,
    onTertiary = Color(0xFF00281B),
    background = ObsidianBg,
    onBackground = ObsidianOnSurface,
    surface = ObsidianSurface,
    onSurface = ObsidianOnSurface,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = ObsidianOnSurfaceVariant,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceHigh,
    surfaceContainerHigh = ObsidianSurfaceHighest,
    surfaceContainerHighest = Color(0xFF233052),
    outline = ObsidianBorder,
    outlineVariant = Color(0xFF1B2540),
    error = NovaRose,
    onError = Color(0xFF3F0714),
)

private val NovaLightColorScheme = lightColorScheme(
    primary = NovaCyanDeep,
    onPrimary = Color.White,
    primaryContainer = NovaCyanContainerLight,
    onPrimaryContainer = Color(0xFF003642),
    secondary = NovaIndigoDeep,
    onSecondary = Color.White,
    secondaryContainer = NovaIndigoContainerLight,
    onSecondaryContainer = Color(0xFF1A1F63),
    tertiary = Color(0xFF059669),
    onTertiary = Color.White,
    background = AlabasterBg,
    onBackground = AlabasterOnSurface,
    surface = AlabasterSurface,
    onSurface = AlabasterOnSurface,
    surfaceVariant = AlabasterSurfaceHigh,
    onSurfaceVariant = AlabasterOnSurfaceVariant,
    surfaceContainerLowest = AlabasterSurface,
    surfaceContainerLow = Color(0xFFF9FBFE),
    surfaceContainer = AlabasterSurfaceHigh,
    surfaceContainerHigh = AlabasterSurfaceHighest,
    surfaceContainerHighest = Color(0xFFD5DCE6),
    outline = AlabasterBorder,
    outlineVariant = Color(0xFFE2E8F0),
    error = Color(0xFFE11D48),
    onError = Color.White,
)

private val NovaShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

enum class ThemeMode {
    DARK, LIGHT, SYSTEM
}

@Composable
fun NovaTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    isBengali: Boolean = true,
    content: @Composable () -> Unit,
) {
    val useDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val colorScheme = if (useDark) NovaDarkColorScheme else NovaLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = novaTypography(isBengali),
        shapes = NovaShapes,
        content = content,
    )
}
