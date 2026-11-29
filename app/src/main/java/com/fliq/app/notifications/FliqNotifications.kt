package com.fliq.app.notifications

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.fliq.app.MainActivity
import com.fliq.app.R

/** Builds and shows FLIQ's two notifications: over-limit alerts and the daily summary. */
object FliqNotifications {

    private const val TAG = "FLIQ_TRACKER"
    private const val CHANNEL_LIMIT = "limit_alerts"
    private const val CHANNEL_SUMMARY = "daily_summary"
    private const val ID_LIMIT = 1001
    private const val ID_SUMMARY = 1002

    /** Safe to call many times; Android ignores channels that already exist. */
    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_LIMIT,
                "Limit alerts",
                // High: pops up on top of Instagram
                NotificationManager.IMPORTANCE_HIGH
            ).apply { description = "When you open Instagram after reaching your daily Reel limit" }
        )
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_SUMMARY,
                "Daily summary",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply { description = "Your Reel count at the end of the day" }
        )
    }

    /** True if Android lets FLIQ show notifications (permission given and not blocked). */
    fun canPost(context: Context): Boolean {
        val permissionOk = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        return permissionOk && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun showOverLimit(context: Context, count: Int, limit: Int) {
        val text = if (count == limit) {
            "You've reached your limit: $count of $limit Reels today."
        } else {
            "$count Reels today, ${count - limit} over your limit of $limit."
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_LIMIT)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Daily Reel limit reached")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(openApp(context))
            .setAutoCancel(true)
            .build()
        post(context, ID_LIMIT, notification)
    }

    fun showDailySummary(context: Context, reels: Int, ads: Int, limit: Int) {
        val text = buildString {
            if (reels == 0) {
                append("No Reels today.")
            } else {
                append("$reels ${if (reels == 1) "Reel" else "Reels"} today")
                if (ads > 0) append(" ($ads ${if (ads == 1) "ad" else "ads"})")
                append(".")
            }
            if (limit > 0) {
                when {
                    reels < limit -> append(" ${limit - reels} under your limit of $limit.")
                    reels == limit -> append(" Exactly at your limit of $limit.")
                    else -> append(" ${reels - limit} over your limit of $limit.")
                }
            }
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_SUMMARY)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Your day in Reels")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(openApp(context))
            .setAutoCancel(true)
            .build()
        post(context, ID_SUMMARY, notification)
    }

    /** Tapping a notification opens the FLIQ dashboard. */
    private fun openApp(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    @SuppressLint("MissingPermission")   // checked by canPost()
    private fun post(context: Context, id: Int, notification: android.app.Notification) {
        if (!canPost(context)) {
            Log.d(TAG, "Notification not shown: notifications are not allowed for FLIQ")
            return
        }
        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (e: SecurityException) {
            Log.e(TAG, "Notification blocked", e)
        }
    }
}
