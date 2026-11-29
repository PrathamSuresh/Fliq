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

    private val prefs = prefs(context)

    var darkMode by mutableStateOf(prefs.getBoolean(KEY_DARK_MODE, true))
        private set

    /** FLIQ's own on/off switches (the phone permissions stay granted either way). */
    var detectionEnabled by mutableStateOf(prefs.getBoolean(KEY_DETECTION, true))
        private set
    var counterEnabled by mutableStateOf(prefs.getBoolean(KEY_COUNTER, true))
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

    fun updateDetectionEnabled(on: Boolean) {
        detectionEnabled = on
        prefs.edit().putBoolean(KEY_DETECTION, on).apply()
    }

    fun updateCounterEnabled(on: Boolean) {
        counterEnabled = on
        prefs.edit().putBoolean(KEY_COUNTER, on).apply()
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

    companion object {
        // Also read by the detection and overlay services
        const val KEY_DETECTION = "detection_enabled"
        const val KEY_COUNTER = "counter_enabled"

        fun prefs(context: Context) =
            context.getSharedPreferences("fliq_settings", Context.MODE_PRIVATE)

        fun isDetectionEnabled(context: Context) = prefs(context).getBoolean(KEY_DETECTION, true)
        fun isCounterEnabled(context: Context) = prefs(context).getBoolean(KEY_COUNTER, true)

        private const val KEY_DARK_MODE = "dark_mode"
        private const val KEY_DAILY_SUMMARY = "notif_daily_summary"
        private const val KEY_LIMIT_ALERTS = "notif_limit_alerts"
    }
}
