package com.fliq.app

import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.TextView

class OverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var counterView: TextView

    private var reelCount = 0

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int
    ): Int {

        if (intent?.action == "UPDATE_COUNTER") {

            reelCount = intent.getIntExtra("reel_count", 0)

            counterView.text = "FLIQ  |  $reelCount Reels"
        }

        return START_STICKY
    }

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

            setOnClickListener {
                reelCount++
                text = "FLIQ  |  $reelCount Reels"
            }
        }

        val params = WindowManager.LayoutParams(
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

        windowManager.addView(counterView, params)
    }

    override fun onDestroy() {
        super.onDestroy()

        if (::counterView.isInitialized) {
            windowManager.removeView(counterView)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
