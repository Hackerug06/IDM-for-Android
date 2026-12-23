package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.ThemeMode

private val VoltDarkColorScheme = darkColorScheme(
    primary = VoltCobalt,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF0E2A4D),
    onPrimaryContainer = Color(0xFFCCE3FF),
    secondary = VoltCyan,
    onSecondary = Color(0xFF002A3A),
    secondaryContainer = Color(0xFF0D2D3E),
    onSecondaryContainer = Color(0xFFB8EAFF),
    tertiary = VoltEmerald,
    onTertiary = Color(0xFF00291D),
    tertiaryContainer = Color(0xFF093125),
    onTertiaryContainer = Color(0xFFA6F4D2),
    error = VoltRose,
    onError = Color.White,
    errorContainer = Color(0xFF3F121D),
    onErrorContainer = Color(0xFFFFD6DE),
    background = DarkBg,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceMuted,
    surfaceContainerLowest = DarkBg,
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkSurfaceVariant,
    surfaceContainerHigh = DarkSurfaceHigh,
    surfaceContainerHighest = Color(0xFF28364C),
    outline = DarkOutline,
    outlineVariant = DarkOutlineSubtle
)

private val VoltLightColorScheme = lightColorScheme(
    primary = VoltCobaltDeep,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCEBFF),
    onPrimaryContainer = Color(0xFF00326E),
    secondary = Color(0xFF0284C7),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDDF2FF),
    onSecondaryContainer = Color(0xFF003A59),
    tertiary = VoltEmeraldDark,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFD1FAE5),
    onTertiaryContainer = Color(0xFF003D27),
    error = Color(0xFFE11D48),
    onError = Color.White,
    errorContainer = Color(0xFFFFE4E8),
    onErrorContainer = Color(0xFF5F0A1D),
    background = LightBg,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceMuted,
    surfaceContainerLowest = LightSurface,
    surfaceContainerLow = Color(0xFFF8FAFC),
    surfaceContainer = LightSurfaceVariant,
    surfaceContainerHigh = LightSurfaceHigh,
    surfaceContainerHighest = Color(0xFFCBD7E6),
    outline = LightOutline,
    outlineVariant = LightOutlineSubtle
)

val VoltDmShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(22.dp)
)

@Immutable
data class VoltExtraColors(
    val success: Color,
    val warning: Color,
    val info: Color,
    val segmentBg: Color,
    val segmentDivider: Color,
    val telemetryBg: Color
)

val LocalVoltColors = staticCompositionLocalOf {
    VoltExtraColors(
        success = VoltEmerald,
        warning = VoltAmber,
        info = VoltCyan,
        segmentBg = Color(0xFF0A1624),
        segmentDivider = Color(0xFF0C1118),
        telemetryBg = Color(0xFF091018)
    )
}

@Composable
fun VoltDmTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }
    val colorScheme = if (isDark) VoltDarkColorScheme else VoltLightColorScheme
    val extras = if (isDark) {
        VoltExtraColors(
            success = VoltEmerald,
            warning = VoltAmber,
            info = VoltCyan,
            segmentBg = Color(0xFF0A1524),
            segmentDivider = Color(0xFF121923),
            telemetryBg = Color(0xFF0A0F16)
        )
    } else {
        VoltExtraColors(
            success = VoltEmeraldDark,
            warning = Color(0xFFD97706),
            info = Color(0xFF0284C7),
            segmentBg = Color(0xFFDBE6F4),
            segmentDivider = Color(0xFFFFFFFF),
            telemetryBg = Color(0xFFEFF4FA)
        )
    }

    androidx.compose.runtime.CompositionLocalProvider(LocalVoltColors provides extras) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = VoltDmTypography,
            shapes = VoltDmShapes,
            content = content
        )
    }
}
