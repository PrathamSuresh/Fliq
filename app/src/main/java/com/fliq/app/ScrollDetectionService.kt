package com.fliq.app

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.fliq.app.data.local.FliqDatabase
import com.fliq.app.data.local.ReelView
import com.fliq.app.data.local.hashFingerprint
import com.fliq.app.data.local.todayKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.concurrent.Executors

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

    private val dao by lazy { FliqDatabase.get(this).reelDao() }

    // Database writes run one at a time, in the order Reels were seen
    private val dbExecutor = Executors.newSingleThreadExecutor()
    private val dbScope = CoroutineScope(SupervisorJob() + dbExecutor.asCoroutineDispatcher())

    // Re-reads the screen shortly after a swipe, once the new Reel has fully landed
    private val handler = Handler(Looper.getMainLooper())
    private val settleCheck = Runnable { countVisibleReel("settled") }
    private var lastLandingCheck = 0L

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

        when (event.eventType) {
            AccessibilityEvent.TYPE_VIEW_SCROLLED -> handleScroll(event)

            // Screen changed without a swipe (e.g. tapping a Reel to open it)
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> checkLanding()
        }
    }

    private fun handleScroll(event: AccessibilityEvent) {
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

        // The screen can still show the previous Reel at this instant,
        // so look again once the swipe has settled
        handler.removeCallbacks(settleCheck)
        handler.postDelayed(settleCheck, 400)
    }

    /** Throttled check for content changes: these events fire many times a second. */
    private fun checkLanding() {
        val now = System.currentTimeMillis()
        if (now - lastLandingCheck < 700) return
        lastLandingCheck = now
        countVisibleReel("landed")
    }

    /**
     * Counts whatever Reel is on screen right now, if it's new today.
     * Only used when the Reel has a caption, because then the fingerprint is
     * reliable and the database can safely ignore repeats.
     */
    private fun countVisibleReel(reason: String) {
        val info = readCurrentReel(rootInActiveWindow, requirePager = true) ?: return
        if (info.caption.isEmpty()) return

        val fingerprint = "${info.username}|${info.caption}"
        countReel("$fingerprint ($reason)", fingerprint, info.isAd, quiet = true)
    }

    private fun checkReel(index: Int, indexSaysNew: Boolean) {
        val info = readCurrentReel(rootInActiveWindow)

        // Couldn't read the screen: trust the swipe direction
        if (info == null) {
            Log.d(TAG, "Index $index: couldn't read Reel details, using index backup")
            if (indexSaysNew) countReel("index $index (backup)", null, false)
            return
        }

        // No caption: fingerprint isn't unique enough, so trust the swipe direction
        if (info.caption.isEmpty()) {
            if (indexSaysNew) {
                countReel("${info.username}|(no caption) index $index", null, info.isAd)
            } else {
                Log.d(TAG, "No-caption Reel, went back - not counted: ${info.username}")
            }
            return
        }

        // Normal case: the database counts it only if this exact Reel wasn't seen today
        val fingerprint = "${info.username}|${info.caption}"
        countReel(fingerprint, fingerprint, info.isAd)
    }

    // Finds the visible Reel's username, caption and ad status
    // requirePager = only accept it if the full-screen Reels viewer is open
    private fun readCurrentReel(
        root: AccessibilityNodeInfo?,
        requirePager: Boolean = false
    ): ReelInfo? {
        if (root == null) return null

        val nodes = mutableListOf<AccessibilityNodeInfo>()
        collectNodes(root, nodes, 0)

        if (requirePager && nodes.none { it.className?.toString() == REELS_PAGER }) return null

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

    /**
     * Saves the Reel to the database.
     * fingerprint = null means "always count" (backup / no-caption cases).
     * Otherwise the database rejects it if the same Reel was already counted today,
     * which also works after the app or phone restarts.
     */
    private fun countReel(
        label: String,
        fingerprint: String?,
        isAd: Boolean,
        quiet: Boolean = false      // true = don't log "already counted" (background checks run often)
    ) {
        val reel = ReelView(
            day = todayKey(),
            fingerprintHash = fingerprint?.let { hashFingerprint(it) },
            isAd = isAd,
            app = "instagram",
            viewedAt = System.currentTimeMillis()
        )

        dbScope.launch {
            try {
                val id = dao.insert(reel)
                if (id == -1L) {
                    if (!quiet) Log.d(TAG, "Already counted today: $label")
                } else {
                    Log.d(TAG, "New Reel counted! $label ${if (isAd) "[AD]" else ""}")
                    // Make sure the overlay is showing; it reads the count from the database itself
                    startService(Intent(this@ScrollDetectionService, OverlayService::class.java))
                }
            } catch (e: Exception) {
                Log.e(TAG, "Could not save Reel: $label", e)
            }
        }
    }

    override fun onInterrupt() {
        Log.d(TAG, "Accessibility Service Interrupted")
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        dbScope.cancel()
        dbExecutor.shutdown()
        super.onDestroy()
    }
}