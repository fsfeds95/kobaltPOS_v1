package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.model.ThemePreference

@Immutable
data class KobaltExtendedColors(
    val success: Color,
    val warning: Color,
    val subtleBorder: Color,
    val cyanHighlight: Color,
    val isDark: Boolean,
)

val LocalKobaltColors = staticCompositionLocalOf {
    KobaltExtendedColors(
        success = SuccessGreen,
        warning = WarningAmber,
        subtleBorder = DarkOutlineSubtle,
        cyanHighlight = CyanAccent,
        isDark = true,
    )
}

private val KobaltDarkColorScheme = darkColorScheme(
    primary = CobaltPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF0E3E8C),
    onPrimaryContainer = Color(0xFFD6E3FF),
    secondary = CyanAccent,
    onSecondary = Color(0xFF00242A),
    secondaryContainer = Color(0xFF004F58),
    onSecondaryContainer = Color(0xFF9CF0FF),
    tertiary = WarningAmber,
    onTertiary = Color(0xFF281700),
    background = DarkCanvas,
    onBackground = DarkOnSurface,
    surface = DarkCanvas,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceElevated,
    onSurfaceVariant = DarkOnSurfaceMuted,
    surfaceContainerLowest = DarkSurfaceLowest,
    surfaceContainerLow = DarkSurfaceCard,
    surfaceContainer = DarkSurfaceCard,
    surfaceContainerHigh = DarkSurfaceElevated,
    surfaceContainerHighest = DarkSurfaceHighest,
    outline = DarkOutline,
    outlineVariant = DarkOutlineSubtle,
    error = ErrorRed,
    onError = Color.White,
    errorContainer = Color(0xFF5F1116),
    onErrorContainer = Color(0xFFFFDAD6),
)

private val KobaltLightColorScheme = lightColorScheme(
    primary = CobaltPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDBE6FF),
    onPrimaryContainer = Color(0xFF001C52),
    secondary = CyanDarkReadable,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD2F8FF),
    onSecondaryContainer = Color(0xFF00373F),
    tertiary = WarningAmber,
    onTertiary = Color.White,
    background = LightCanvas,
    onBackground = LightOnSurface,
    surface = LightCanvas,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceElevated,
    onSurfaceVariant = LightOnSurfaceMuted,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = LightSurfaceCard,
    surfaceContainer = LightSurfaceCard,
    surfaceContainerHigh = LightSurfaceElevated,
    surfaceContainerHighest = LightSurfaceHighest,
    outline = LightOutline,
    outlineVariant = LightOutlineSubtle,
    error = ErrorRed,
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D),
)

val KobaltShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp),
)

@Composable
fun KobaltPOSTheme(
    themePreference: ThemePreference = ThemePreference.DARK,
    content: @Composable () -> Unit,
) {
    val useDarkTheme = when (themePreference) {
        ThemePreference.LIGHT -> false
        ThemePreference.DARK -> true
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
    }

    val colorScheme = if (useDarkTheme) KobaltDarkColorScheme else KobaltLightColorScheme
    val extendedColors = KobaltExtendedColors(
        success = SuccessGreen,
        warning = WarningAmber,
        subtleBorder = if (useDarkTheme) DarkOutlineSubtle else LightOutlineSubtle,
        cyanHighlight = if (useDarkTheme) CyanAccent else CyanDarkReadable,
        isDark = useDarkTheme,
    )

    CompositionLocalProvider(LocalKobaltColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = KobaltTypography,
            shapes = KobaltShapes,
            content = content,
        )
    }
}
