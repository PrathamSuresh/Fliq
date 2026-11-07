package com.fliq.app

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import android.util.Log

class ScrollDetectionService : AccessibilityService() {

    private val seenIndices = mutableSetOf<String>()

    private var reelCount = 0

    override fun onServiceConnected() {
        super.onServiceConnected()

        Log.d("FLIQ_TRACKER", "Accessibility Service Connected!")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {

        if (event == null) return

        val packageName = event.packageName?.toString() ?: return

        if (packageName != "com.instagram.android" &&
            packageName != "com.google.android.youtube") {
            return
        }

        if (event.eventType != AccessibilityEvent.TYPE_VIEW_SCROLLED) {
            return
        }

        val index = event.toIndex

        if (index < 0) return

        val uniqueKey = "$packageName:$index"

        if (seenIndices.add(uniqueKey)) {

            reelCount++

            Log.d(
                "FLIQ_TRACKER",
                "NEW VIDEO POSITION: $uniqueKey | COUNT: $reelCount"
            )

            val intent = Intent(this, OverlayService::class.java).apply {
                action = "UPDATE_COUNTER"
                putExtra("reel_count", reelCount)
            }

            startService(intent)
        }
    }

    override fun onInterrupt() {
        Log.d("FLIQ_TRACKER", "Accessibility Service Interrupted")
    }
}