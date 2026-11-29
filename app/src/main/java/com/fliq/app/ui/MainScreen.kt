package com.fliq.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.fliq.app.data.settings.AppSettings
import com.fliq.app.ui.dashboard.DashboardScreen
import com.fliq.app.ui.dashboard.DashboardState
import com.fliq.app.ui.settings.InfoPage
import com.fliq.app.ui.settings.InfoScreen
import com.fliq.app.ui.settings.SettingsPanel
import kotlinx.coroutines.launch

/**
 * Dashboard with the settings panel that slides in from the right.
 * Compose's drawer opens from the start (left) side, so the drawer is laid out
 * right-to-left to put it on the right, and its contents are switched back to
 * left-to-right so the text still reads normally.
 */
@Composable
fun MainScreen(
    state: DashboardState,
    settings: AppSettings,
    overlayAllowed: Boolean,
    accessibilityOn: Boolean,
    onAllowOverlay: () -> Unit,
    onOpenAccessibility: () -> Unit
) {
    val drawerState = rememberDrawerState(DrawerValue.Closed)

    // About page open on top of everything (null = none). The panel stays open
    // underneath, so going back returns to it.
    var openPage by remember { mutableStateOf<InfoPage?>(null) }
    var lastPage by remember { mutableStateOf(InfoPage.PRIVACY) }   // kept while sliding out
    val scope = rememberCoroutineScope()

    // Panel takes about 78% of the screen width (300dp on a Galaxy S24),
    // but never narrower than 256dp on small phones or wider than 360dp
    // on tablets, foldables and landscape
    val screenWidth = LocalConfiguration.current.screenWidthDp.dp
    val panelWidth = (screenWidth * 0.78f).coerceIn(256.dp, 360.dp)

    // Back button / back gesture slides the panel out instead of leaving the app
    BackHandler(enabled = drawerState.isOpen) {
        scope.launch { drawerState.close() }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            ModalNavigationDrawer(
                drawerState = drawerState,
                // Dims the dashboard behind the panel so it's clear you haven't left it
                scrimColor = Color.Black.copy(alpha = 0.45f),
                drawerContent = {
                    // Sheet stays right-to-left so its rounded corners face the dashboard
                    ModalDrawerSheet(
                        drawerState = drawerState,
                        modifier = Modifier.width(panelWidth),
                        drawerContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
                    ) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            SettingsPanel(settings, onOpenPage = { lastPage = it; openPage = it })
                        }
                    }
                }
            ) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    DashboardScreen(
                        state = state,
                        overlayAllowed = overlayAllowed,
                        accessibilityOn = accessibilityOn,
                        onAllowOverlay = onAllowOverlay,
                        onOpenAccessibility = onOpenAccessibility,
                        detectionEnabled = settings.detectionEnabled,
                        counterEnabled = settings.counterEnabled,
                        onDetectionChange = settings::updateDetectionEnabled,
                        onCounterChange = settings::updateCounterEnabled,
                        onOpenMenu = { scope.launch { drawerState.open() } }
                    )
                }
            }
        }

        // About pages slide in from the right, over the panel
        AnimatedVisibility(
            visible = openPage != null,
            enter = slideInHorizontally { it },
            exit = slideOutHorizontally { it }
        ) {
            InfoScreen(page = lastPage, onBack = { openPage = null })
            // Composed after the panel's back handler, so Back closes the page first
            BackHandler { openPage = null }
        }
    }
}
