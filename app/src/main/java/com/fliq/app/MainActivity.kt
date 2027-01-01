package com.fliq.app

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.os.Build
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.fliq.app.data.settings.AppSettings
import com.fliq.app.notifications.DailySummaryScheduler
import com.fliq.app.notifications.FliqNotifications
import com.fliq.app.ui.MainScreen
import com.fliq.app.ui.dashboard.DashboardViewModel
import com.fliq.app.ui.theme.FLIQTheme

class MainActivity : ComponentActivity() {

    private val viewModel: DashboardViewModel by viewModels()
    private val settings by lazy { AppSettings(this) }

    // Permission status, re-checked every time the user comes back to the app
    private var overlayAllowed by mutableStateOf(false)
    private var accessibilityOn by mutableStateOf(false)
    private var notificationsAllowed by mutableStateOf(true)

    // Set once Android stops showing the permission pop-up (denied twice);
    // after that, "Allow" opens FLIQ's notification settings instead
    private var notificationPopupBlocked = false

    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            notificationsAllowed = FliqNotifications.canPost(this)
            if (!granted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)
            ) {
                notificationPopupBlocked = true
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        FliqNotifications.createChannels(this)
        DailySummaryScheduler.schedule(this)

        // Ask for notification permission on first launch if any notification is switched on
        if (!FliqNotifications.canPost(this) && (settings.dailySummary || settings.limitAlerts) &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        setContent {
            FLIQTheme(darkTheme = settings.darkMode) {
                val state by viewModel.state.collectAsState()

                MainScreen(
                    state = state,
                    weekOf = viewModel::week,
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
                    notificationsAllowed = notificationsAllowed,
                    onAllowNotifications = ::allowNotifications,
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
        notificationsAllowed = FliqNotifications.canPost(this)
    }

    /** Shows Android's permission pop-up, or FLIQ's notification settings if that's blocked. */
    private fun allowNotifications() {
        if (FliqNotifications.canPost(this)) return
        val permissionMissing = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED

        if (permissionMissing && !notificationPopupBlocked) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            )
        }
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
