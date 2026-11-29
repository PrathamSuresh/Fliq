package com.fliq.app.data.settings

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * User settings from the side panel, saved on the phone so they survive restarts.
 * Notification switches are only saved for now; notifications come later.
 */
class AppSettings(context: Context) {

    private val prefs = context.getSharedPreferences("fliq_settings", Context.MODE_PRIVATE)

    var darkMode by mutableStateOf(prefs.getBoolean(KEY_DARK_MODE, true))
        private set
    var dailySummary by mutableStateOf(prefs.getBoolean(KEY_DAILY_SUMMARY, true))
        private set
    var limitAlerts by mutableStateOf(prefs.getBoolean(KEY_LIMIT_ALERTS, true))
        private set

    /** "All notifications" is on only when every notification type is on. */
    val allNotifications: Boolean
        get() = dailySummary && limitAlerts

    fun updateDarkMode(on: Boolean) {
        darkMode = on
        prefs.edit().putBoolean(KEY_DARK_MODE, on).apply()
    }

    fun updateDailySummary(on: Boolean) {
        dailySummary = on
        prefs.edit().putBoolean(KEY_DAILY_SUMMARY, on).apply()
    }

    fun updateLimitAlerts(on: Boolean) {
        limitAlerts = on
        prefs.edit().putBoolean(KEY_LIMIT_ALERTS, on).apply()
    }

    fun updateAllNotifications(on: Boolean) {
        updateDailySummary(on)
        updateLimitAlerts(on)
    }

    private companion object {
        const val KEY_DARK_MODE = "dark_mode"
        const val KEY_DAILY_SUMMARY = "notif_daily_summary"
        const val KEY_LIMIT_ALERTS = "notif_limit_alerts"
    }
}
