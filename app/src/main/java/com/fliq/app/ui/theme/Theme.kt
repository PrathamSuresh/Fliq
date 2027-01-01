package com.fliq.app.ui.theme

import android.app.Activity
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

val LocalFliqColors = staticCompositionLocalOf { DarkColors }

/** Shortcut: Fliq.colors.ink */
object Fliq {
    val colors: FliqColors
        @Composable get() = LocalFliqColors.current
}

@Composable
fun FLIQTheme(darkTheme: Boolean, content: @Composable () -> Unit) {
    val lights by animateFloatAsState(if (darkTheme) 0f else 1f, tween(450), label = "theme")
    val colors = mix(DarkColors, LightColors, lights)

    CompositionLocalProvider(
        LocalFliqColors provides colors,
        LocalContentColor provides colors.ink,
        LocalTextStyle provides FliqType.body,
        content = content
    )
}

/** Black or white icons in the status bar and navigation bar, to suit what's behind them. */
@Composable
fun SystemBarIcons(statusOverDark: Boolean, navigationOverDark: Boolean) {
    val view = LocalView.current
    if (view.isInEditMode) return
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !statusOverDark
            isAppearanceLightNavigationBars = !navigationOverDark
        }
    }
}
