package com.fliq.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.fliq.app.data.settings.AppSettings
import com.fliq.app.ui.components.FliqSheet
import com.fliq.app.ui.components.SheetState
import com.fliq.app.ui.components.rememberSheetState
import com.fliq.app.ui.dashboard.DashboardScreen
import com.fliq.app.ui.dashboard.DashboardState
import com.fliq.app.ui.dashboard.DayStat
import com.fliq.app.ui.dashboard.LimitEditor
import com.fliq.app.ui.settings.SettingsPanel
import com.fliq.app.ui.theme.SystemBarIcons
import kotlinx.coroutines.flow.StateFlow

/**
 * The dashboard, with two sheets that slide up over it: settings and the daily limit.
 * The dashboard steps back as a sheet rises, so it's clear you haven't left it.
 */
@Composable
fun MainScreen(
    state: DashboardState,
    weekOf: (Int) -> StateFlow<List<DayStat>>,
    settings: AppSettings,
    overlayAllowed: Boolean,
    accessibilityOn: Boolean,
    onAllowOverlay: () -> Unit,
    notificationsAllowed: Boolean,
    onAllowNotifications: () -> Unit,
    onOpenAccessibility: () -> Unit,
    settingsSheet: SheetState = rememberSheetState(),
    limitSheet: SheetState = rememberSheetState()
) {
    // Behind an open sheet the top of the screen is dimmed, so it needs white icons in both themes
    val sheetUp by remember { derivedStateOf { maxOf(settingsSheet.openness, limitSheet.openness) > 0.5f } }
    SystemBarIcons(statusOverDark = settings.darkMode || sheetUp, navigationOverDark = settings.darkMode)

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val back = maxOf(settingsSheet.openness, limitSheet.openness)
                    scaleX = 1f - 0.08f * back
                    scaleY = 1f - 0.08f * back
                    transformOrigin = TransformOrigin(0.5f, 0.12f)
                    if (back > 0f) {
                        shape = RoundedCornerShape(36.dp * back.coerceIn(0.01f, 1f))
                        clip = true
                    }
                }
        ) {
            DashboardScreen(
                state = state,
                weekOf = weekOf,
                overlayAllowed = overlayAllowed,
                accessibilityOn = accessibilityOn,
                onAllowOverlay = onAllowOverlay,
                onOpenAccessibility = onOpenAccessibility,
                detectionEnabled = settings.detectionEnabled,
                counterEnabled = settings.counterEnabled,
                onDetectionChange = settings::updateDetectionEnabled,
                onCounterChange = settings::updateCounterEnabled,
                dailyLimit = settings.dailyLimit,
                onEditLimit = limitSheet::open,
                onOpenSettings = settingsSheet::open
            )
        }

        FliqSheet(
            state = settingsSheet,
            modifier = Modifier
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(top = 18.dp)
                .fillMaxHeight()
        ) {
            SettingsPanel(
                settings = settings,
                notificationsAllowed = notificationsAllowed,
                onAllowNotifications = onAllowNotifications,
                onClose = { settingsSheet.close() }
            )
        }

        FliqSheet(state = limitSheet) {
            LimitEditor(
                current = settings.dailyLimit,
                onSave = { settings.updateDailyLimit(it); limitSheet.close() },
                onClose = { limitSheet.close() }
            )
        }
    }
}
