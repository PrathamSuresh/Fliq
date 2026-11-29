package com.fliq.app

import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.IBinder
import android.view.Gravity
import android.view.WindowManager
import android.widget.TextView
import com.fliq.app.data.local.FliqDatabase
import com.fliq.app.data.local.todayKey
import com.fliq.app.data.settings.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch

class OverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var counterView: TextView
    private lateinit var params: WindowManager.LayoutParams
    private var isShowing = false

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()

        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        counterView = TextView(this).apply {

            text = "FLIQ  |  0 Reels"
            textSize = 14f
            setTextColor(Color.WHITE)
            setPadding(24, 16, 24, 16)

            background = GradientDrawable().apply {
                setColor(Color.rgb(25, 25, 35))
                cornerRadius = 40f
            }
        }

        params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {

            gravity = Gravity.TOP or Gravity.END
            x = 30
            y = 200
        }

        showTodaysCount()
        showOnlyInInstagram()
    }

    /** Adds the counter when Instagram comes to the front, removes it when you leave. */
    private fun showOnlyInInstagram() {
        scope.launch {
            InstagramState.isOpen.collect { open ->
                // Respect the dashboard switches: counter off, or detection paused
                val show = open &&
                    AppSettings.isCounterEnabled(this@OverlayService) &&
                    AppSettings.isDetectionEnabled(this@OverlayService)

                if (show && !isShowing) {
                    windowManager.addView(counterView, params)
                    isShowing = true
                } else if (!show && isShowing) {
                    windowManager.removeView(counterView)
                    isShowing = false
                }
            }
        }
    }

    /**
     * Shows today's count from the database and keeps it updated.
     * The date is re-checked every 30 seconds, so at midnight the counter
     * switches to the new day and starts again from 0 on its own.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun showTodaysCount() {
        val dao = FliqDatabase.get(this).reelDao()

        val currentDay = flow {
            while (true) {
                emit(todayKey())
                delay(30_000)
            }
        }.distinctUntilChanged()

        scope.launch {
            currentDay
                .flatMapLatest { day -> dao.countForDay(day) }
                .collect { count ->
                    counterView.text = "FLIQ  |  $count ${if (count == 1) "Reel" else "Reels"}"
                    android.util.Log.d("FLIQ_TRACKER", "Overlay shows today's count: $count")
                }
        }
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int
    ): Int {

        // Nothing to do here: the count comes from the database (see showTodaysCount)
        return START_STICKY
    }

    override fun onDestroy() {
        super.onDestroy()
        scope.cancel()

        if (isShowing) {
            windowManager.removeView(counterView)
            isShowing = false
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
