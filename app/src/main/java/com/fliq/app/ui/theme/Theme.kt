package com.fliq.app.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val FallbackDarkColorScheme = darkColorScheme(
    primary = DarkBlue,
    primaryContainer = DarkBlueContainer,
    onPrimaryContainer = DarkOnBlueContainer,
    background = Color.Black,
    surface = Color.Black
)

private val GreenLightColorScheme = lightColorScheme(
    primary = LightGreen,
    onPrimary = LightOnGreen,
    primaryContainer = LightGreenSoft,
    onPrimaryContainer = LightOnGreen,
    secondary = LightGreen,
    onSecondary = LightOnGreen,
    background = LightBackground,
    onBackground = LightText,
    surface = LightBackground,
    onSurface = LightText,
    onSurfaceVariant = LightTextMuted,
    surfaceContainerLowest = LightCard,
    surfaceContainerLow = LightBackground,  // settings panel: grey, so white cards stand out
    surfaceContainer = LightCard,
    surfaceContainerHigh = LightCard,
    surfaceContainerHighest = LightCard,   // cards and switch tracks are white
    outline = LightText,                   // dark switch border and thumb when off
    outlineVariant = LightDivider
)

/**
 * darkTheme = true: the current look (phone's dark colours on Android 12+).
 * darkTheme = false: green and white.
 */
@Composable
fun FLIQTheme(
    darkTheme: Boolean,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        !darkTheme -> GreenLightColorScheme
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> dynamicDarkColorScheme(LocalContext.current)
        else -> FallbackDarkColorScheme
    }

    // Dark status bar icons on the light theme, light icons on the dark theme
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !darkTheme
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
