package com.fliq.app.data.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * User settings (theme, Setup switches, daily limit, notification switches),
 * saved in SharedPreferences so they survive restarts.
 * The services read the same file through the static helpers in the companion object.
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
    /** Reels per day before the counter turns red. 0 = no limit. */
    var dailyLimit by mutableStateOf(prefs.getInt(KEY_DAILY_LIMIT, 0))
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

    fun updateDailyLimit(limit: Int) {
        dailyLimit = limit.coerceAtLeast(0)
        prefs.edit().putInt(KEY_DAILY_LIMIT, dailyLimit).apply()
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
        fun dailyLimit(context: Context) = prefs(context).getInt(KEY_DAILY_LIMIT, 0)
        fun isLimitAlertsOn(context: Context) = prefs(context).getBoolean(KEY_LIMIT_ALERTS, true)
        fun isDailySummaryOn(context: Context) = prefs(context).getBoolean(KEY_DAILY_SUMMARY, true)

        /** The daily limit now, and again whenever it is changed. */
        fun dailyLimitFlow(context: Context): Flow<Int> = callbackFlow {
            val prefs = prefs(context)
            val listener = SharedPreferences.OnSharedPreferenceChangeListener { sp, key ->
                if (key == KEY_DAILY_LIMIT) trySend(sp.getInt(KEY_DAILY_LIMIT, 0))
            }
            trySend(prefs.getInt(KEY_DAILY_LIMIT, 0))
            prefs.registerOnSharedPreferenceChangeListener(listener)
            awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
        }.distinctUntilChanged()

        private const val KEY_DAILY_LIMIT = "daily_limit"

        private const val KEY_DARK_MODE = "dark_mode"
        private const val KEY_DAILY_SUMMARY = "notif_daily_summary"
        private const val KEY_LIMIT_ALERTS = "notif_limit_alerts"
    }
}
