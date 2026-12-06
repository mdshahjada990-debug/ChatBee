package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val AmoledColorScheme = darkColorScheme(
    primary = Emerald50,
    onPrimary = Color(0xFF002116),
    primaryContainer = Color(0xFF0A3828),
    onPrimaryContainer = Emerald90,
    secondary = SkyTeal,
    onSecondary = Color(0xFF00201D),
    secondaryContainer = AmoledSurfaceContainer,
    onSecondaryContainer = Emerald80,
    tertiary = GoldAccent,
    onTertiary = Color(0xFF281700),
    background = AmoledBackground,
    onBackground = AmoledText,
    surface = AmoledSurface,
    onSurface = AmoledText,
    surfaceVariant = AmoledSurfaceVariant,
    onSurfaceVariant = AmoledTextMuted,
    surfaceContainerLowest = AmoledBackground,
    surfaceContainerLow = AmoledSurface,
    surfaceContainer = AmoledSurfaceContainer,
    surfaceContainerHigh = Color(0xFF182922),
    surfaceContainerHighest = Color(0xFF1F332B),
    outline = AmoledOutline,
    outlineVariant = Color(0xFF16251F),
    error = ErrorRed,
    onError = Color.White,
    errorContainer = ErrorContainerDark
)

private val StandardDarkColorScheme = darkColorScheme(
    primary = Emerald50,
    onPrimary = Color(0xFF002116),
    primaryContainer = Color(0xFF0D4431),
    onPrimaryContainer = Emerald90,
    secondary = SkyTeal,
    onSecondary = Color(0xFF00201D),
    secondaryContainer = DarkSurfaceContainer,
    onSecondaryContainer = Emerald80,
    tertiary = GoldAccent,
    onTertiary = Color(0xFF281700),
    background = DarkBackground,
    onBackground = AmoledText,
    surface = DarkSurface,
    onSurface = AmoledText,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = AmoledTextMuted,
    surfaceContainerLowest = DarkBackground,
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkSurfaceContainer,
    surfaceContainerHigh = Color(0xFF21352D),
    surfaceContainerHighest = Color(0xFF284037),
    outline = DarkOutline,
    outlineVariant = Color(0xFF1E3029),
    error = ErrorRed,
    onError = Color.White,
    errorContainer = ErrorContainerDark
)

private val BartaLightColorScheme = lightColorScheme(
    primary = Emerald40,
    onPrimary = Color.White,
    primaryContainer = Emerald90,
    onPrimaryContainer = Emerald10,
    secondary = SkyTeal,
    onSecondary = Color.White,
    secondaryContainer = LightSurfaceContainer,
    onSecondaryContainer = LightText,
    tertiary = GoldAccent,
    onTertiary = Color.White,
    background = LightBackground,
    onBackground = LightText,
    surface = LightSurface,
    onSurface = LightText,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightTextMuted,
    surfaceContainerLowest = LightSurface,
    surfaceContainerLow = LightSurfaceContainer,
    surfaceContainer = LightSurfaceVariant,
    surfaceContainerHigh = Color(0xFFDCEBE3),
    surfaceContainerHighest = Color(0xFFD0E3DA),
    outline = LightOutline,
    outlineVariant = Color(0xFFD7E6DF),
    error = ErrorRed,
    onError = Color.White
)

@Composable
fun BartaTheme(
    themeMode: String = "amoled",
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val isDark = when (themeMode) {
        "light" -> false
        "dark", "amoled" -> true
        else -> systemDark
    }
    val colorScheme = when {
        themeMode == "amoled" -> AmoledColorScheme
        isDark -> StandardDarkColorScheme
        else -> BartaLightColorScheme
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !isDark
                controller.isAppearanceLightNavigationBars = !isDark
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = BartaTypography,
        content = content
    )
}
