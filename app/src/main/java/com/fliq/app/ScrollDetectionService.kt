package com.fliq.app

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ScrollDetectionService : AccessibilityService() {

    companion object {
        private const val TAG = "FLIQ_TRACKER"
        private const val INSTAGRAM = "com.instagram.android"
        private const val REELS_PAGER = "androidx.viewpager.widget.ViewPager"
        private const val ID_USERNAME = "com.instagram.android:id/clips_author_username"
        private const val ID_LIKE = "com.instagram.android:id/like_button"
    }

    private data class ReelInfo(
        val username: String,
        val caption: String,
        val isAd: Boolean
    )

    private val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    // Fingerprints of Reels already counted today
    private val seenToday = mutableSetOf<String>()
    private var today = ""

    // Index tracking: trigger + backup when the fingerprint isn't usable
    private var lastIndex = -1
    private var maxIndex = -1

    override fun onServiceConnected() {
        super.onServiceConnected()
        Log.d(TAG, "Accessibility Service Connected!")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (event.packageName?.toString() != INSTAGRAM) return
        if (event.eventType != AccessibilityEvent.TYPE_VIEW_SCROLLED) return
        if (event.className?.toString() != REELS_PAGER) return

        val index = event.toIndex
        if (index < 0) return

        // Duplicate event for the same Reel
        if (index == lastIndex) return

        // Swipe direction: forward / new list = new, small step back = not new
        val isNewList = lastIndex == -1 || index < lastIndex - 1
        val indexSaysNew = isNewList || index > maxIndex
        if (indexSaysNew) maxIndex = index
        lastIndex = index

        // Read the Reel right away, so even fast swipes are counted
        checkReel(index, indexSaysNew)
    }

    private fun checkReel(index: Int, indexSaysNew: Boolean) {
        resetIfNewDay()

        val info = readCurrentReel(rootInActiveWindow)

        // Couldn't read the screen: trust the swipe direction
        if (info == null) {
            Log.d(TAG, "Index $index: couldn't read Reel details, using index backup")
            if (indexSaysNew) countReel("index $index (backup)", false)
            return
        }

        // No caption: fingerprint isn't unique enough, so trust the swipe direction
        if (info.caption.isEmpty()) {
            if (indexSaysNew) {
                countReel("${info.username}|(no caption) index $index", info.isAd)
            } else {
                Log.d(TAG, "No-caption Reel, went back - not counted: ${info.username}")
            }
            return
        }

        // Normal case: count only if this exact Reel wasn't seen today
        val fingerprint = "${info.username}|${info.caption}"

        if (seenToday.add(fingerprint)) {
            countReel(fingerprint, info.isAd)
        } else {
            Log.d(TAG, "Already counted today: $fingerprint")
        }
    }

    // Finds the visible Reel's username, caption and ad status
    private fun readCurrentReel(root: AccessibilityNodeInfo?): ReelInfo? {
        if (root == null) return null

        val nodes = mutableListOf<AccessibilityNodeInfo>()
        collectNodes(root, nodes, 0)

        val userPos = nodes.indexOfFirst {
            it.viewIdResourceName == ID_USERNAME && it.isVisibleToUser
        }
        if (userPos == -1) return null

        val username = nodes[userPos].text?.toString()?.trim().orEmpty()
        if (username.isEmpty()) return null

        // Caption = first unlabeled description after the username,
        // skipping extra info lines Instagram sometimes shows
        var caption = ""
        for (i in userPos + 1 until nodes.size) {
            val node = nodes[i]
            if (node.viewIdResourceName == ID_LIKE) break
            if (node.viewIdResourceName != null) continue

            val desc = node.contentDescription?.toString()?.trim() ?: continue
            if (desc.isEmpty()) continue
            if (desc.startsWith("Followed by")) continue
            if (desc.startsWith("Visit Instagram profile")) continue
            if (desc.contains("posts tagged")) continue

            caption = desc.removeSuffix("…").trim()
            break
        }

        val isAd = nodes.any {
            it.isVisibleToUser && (
                    it.text?.toString() == "Ad" ||
                            it.contentDescription?.toString()?.startsWith("Sponsored Reel") == true
                    )
        }

        return ReelInfo(username, caption, isAd)
    }

    private fun collectNodes(
        node: AccessibilityNodeInfo?,
        out: MutableList<AccessibilityNodeInfo>,
        depth: Int
    ) {
        if (node == null || depth > 40 || out.size >= 1000) return
        out.add(node)
        for (i in 0 until node.childCount) {
            if (out.size >= 1000) break
            collectNodes(node.getChild(i), out, depth + 1)
        }
    }

    private fun resetIfNewDay() {
        val now = dateFormat.format(Date())
        if (now != today) {
            today = now
            seenToday.clear()
            Log.d(TAG, "New day ($now) - fingerprints cleared")
        }
    }

    private fun countReel(label: String, isAd: Boolean) {
        Log.d(TAG, "New Reel counted! $label ${if (isAd) "[AD]" else ""}")

        val intent = Intent(this, OverlayService::class.java).apply {
            action = OverlayService.ACTION_INCREMENT
        }
        startService(intent)
    }

    override fun onInterrupt() {
        Log.d(TAG, "Accessibility Service Interrupted")
    }
}