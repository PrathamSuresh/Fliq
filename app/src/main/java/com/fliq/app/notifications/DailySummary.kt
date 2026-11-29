package com.fliq.app.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.fliq.app.data.local.FliqDatabase
import com.fliq.app.data.local.todayKey
import com.fliq.app.data.settings.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalTime
import java.time.ZonedDateTime

/**
 * Schedules the end-of-day summary for 10 PM every day.
 * Uses an inexact alarm (no special permission needed), so it can arrive
 * a few minutes late while the phone is idle.
 */
object DailySummaryScheduler {

    private val SUMMARY_TIME: LocalTime = LocalTime.of(22, 0)

    /** Safe to call often: replaces any alarm already set. */
    fun schedule(context: Context) {
        val now = ZonedDateTime.now()
        var next = now.with(SUMMARY_TIME).withSecond(0).withNano(0)
        // If 10 PM has passed (or is under a minute away, e.g. an alarm that fired early), use tomorrow
        if (!next.isAfter(now.plusMinutes(1))) next = next.plusDays(1)

        val alarmManager = context.getSystemService(AlarmManager::class.java)
        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            next.toInstant().toEpochMilli(),
            pendingIntent(context)
        )
    }

    private fun pendingIntent(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, DailySummaryReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
}

/** Runs at 10 PM: shows today's summary (if switched on) and sets tomorrow's alarm. */
class DailySummaryReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val appContext = context.applicationContext
        val result = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (AppSettings.isDailySummaryOn(appContext)) {
                    val dao = FliqDatabase.get(appContext).reelDao()
                    val day = todayKey()
                    val reels = dao.countForDay(day).first()
                    val ads = dao.adCountForDay(day).first()
                    FliqNotifications.showDailySummary(
                        appContext, reels, ads, AppSettings.dailyLimit(appContext)
                    )
                    Log.d("FLIQ_TRACKER", "Daily summary sent: $reels Reels")
                }
                DailySummaryScheduler.schedule(appContext)
            } finally {
                result.finish()
            }
        }
    }
}
