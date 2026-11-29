package com.fliq.app

import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.fliq.app.data.settings.AppSettings
import com.fliq.app.ui.MainScreen
import com.fliq.app.ui.dashboard.DashboardViewModel
import com.fliq.app.ui.theme.FLIQTheme

class MainActivity : ComponentActivity() {

    private val viewModel: DashboardViewModel by viewModels()
    private val settings by lazy { AppSettings(this) }

    // Permission status, re-checked every time the user comes back to the app
    private var overlayAllowed by mutableStateOf(false)
    private var accessibilityOn by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            FLIQTheme(darkTheme = settings.darkMode) {
                val state by viewModel.state.collectAsState()

                MainScreen(
                    state = state,
                    settings = settings,
                    overlayAllowed = overlayAllowed,
                    accessibilityOn = accessibilityOn,
                    onAllowOverlay = {
                        startActivity(
                            Intent(
                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:$packageName")
                            )
                        )
                    },
                    onOpenAccessibility = {
                        startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // The user may have just turned a permission on in Settings
        overlayAllowed = Settings.canDrawOverlays(this)
        accessibilityOn = isDetectionServiceOn()
    }

    /** True if FLIQ's accessibility service is switched on in phone Settings. */
    private fun isDetectionServiceOn(): Boolean {
        val enabled = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false

        val ours = ComponentName(this, ScrollDetectionService::class.java)
        return enabled.split(':').any { ComponentName.unflattenFromString(it) == ours }
    }
}
