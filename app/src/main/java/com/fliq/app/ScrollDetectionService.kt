package com.fliq.app

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.fliq.app.data.local.FliqDatabase
import com.fliq.app.data.local.ReelView
import com.fliq.app.data.local.hashFingerprint
import com.fliq.app.data.local.todayKey
import com.fliq.app.data.settings.AppSettings
import com.fliq.app.notifications.DailySummaryScheduler
import com.fliq.app.notifications.FliqNotifications
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.Executors
import kotlin.math.abs

class ScrollDetectionService : AccessibilityService() {

    companion object {
        private const val TAG = "FLIQ_TRACKER"
        private const val INSTAGRAM = "com.instagram.android"
        private const val REELS_PAGER = "androidx.viewpager.widget.ViewPager"
        private const val ID_USERNAME = "com.instagram.android:id/clips_author_username"
        private const val ID_LIKE = "com.instagram.android:id/like_button"

        // Windows that sit on top of an app without the user leaving it
        // (notification shade, volume panel, system dialogs)
        private val PASS_THROUGH = setOf("com.android.systemui", "android")
    }

    private data class ReelInfo(
        val username: String,
        val caption: String,
        val isAd: Boolean
    )

    private val dao by lazy { FliqDatabase.get(this).reelDao() }

    // Database writes run one at a time, in the order Reels were seen. The lock is needed
    // because a write pauses while it waits for Room, and the next one could slip in
    private val dbLock = Mutex()
    private val dbExecutor = Executors.newSingleThreadExecutor()
    private val dbScope = CoroutineScope(SupervisorJob() + dbExecutor.asCoroutineDispatcher())

    // Reads the Reel's details once a swipe has come to rest
    private val handler = Handler(Looper.getMainLooper())
    private var settling = false
    private var staleReads = 0
    private val settleCheck = Runnable {
        settling = false
        showCounterAgainIfNeeded()
        countVisibleReel("settled")
    }

    // Reads the screen after a change without a swipe (e.g. tapping a Reel to open it)
    private var landingQueued = false
    private val landingCheck = Runnable {
        landingQueued = false
        if (!settling) {
            showCounterAgainIfNeeded()
            countVisibleReel("landed")
        }
    }
    private var lastSkipReason = ""     // DEBUG: only log when the reason changes

    // Position in the Reels list (main thread)
    private var lastIndex = -1          // where the user is
    private var maxIndex = -1           // furthest reached in this list
    private var listGeneration = 0      // goes up every time a different list is opened
    private var lastSwipeTime = 0L
    private var closedTime = 0L

    // Last Reel identified and its position, to spot a screen still showing the previous one
    private var lastFingerprint: String? = null
    private var lastFingerprintIndex = -1

    // Reels counted by position whose details haven't been read yet:
    // (list, index) to database row. Only used on the database thread.
    private val unidentified = mutableMapOf<Pair<Int, Int>, Long>()

    // FLIQ's "Reel detection" switch. Cached here because events arrive many times a second.
    @Volatile private var detectionEnabled = true
    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
        if (key == AppSettings.KEY_DETECTION) {
            detectionEnabled = prefs.getBoolean(key, true)
            handler.removeCallbacks(settleCheck)
            settling = false
            // Start fresh when resumed, so old positions don't affect the next Reel
            lastIndex = -1
            maxIndex = -1
            Log.d(TAG, "Reel detection ${if (detectionEnabled) "resumed" else "paused"}")
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        Log.d(TAG, "Accessibility Service Connected!")

        val prefs = AppSettings.prefs(this)
        detectionEnabled = prefs.getBoolean(AppSettings.KEY_DETECTION, true)
        prefs.registerOnSharedPreferenceChangeListener(prefsListener)

        // The service restarts after a reboot, so this also re-sets the 10 PM summary alarm
        FliqNotifications.createChannels(this)
        DailySummaryScheduler.schedule(this)

        // Instagram may already be open when the service turns on
        val current = rootInActiveWindow?.packageName?.toString()
        if (current != null) setInstagramOpen(current == INSTAGRAM)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return

        // Any app coming to the front tells us whether Instagram is still open
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            updateForegroundApp(event)
        }

        if (event.packageName?.toString() != INSTAGRAM) return

        // Paused from the dashboard: don't count anything
        if (!detectionEnabled) return

        when (event.eventType) {
            AccessibilityEvent.TYPE_VIEW_SCROLLED -> handleScroll(event)

            // Screen changed without a swipe (e.g. tapping a Reel to open it)
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> checkLanding()
        }
    }

    /**
     * Decides whether Instagram is on screen after a window change.
     * The keyboard, the notification shade and FLIQ's own counter don't count
     * as leaving Instagram.
     */
    private fun updateForegroundApp(event: AccessibilityEvent) {
        val pkg = event.packageName?.toString() ?: return
        if (pkg in PASS_THROUGH || pkg == keyboardPackage()) return

        // FLIQ's own counter appearing also fires this event; only FLIQ's
        // dashboard screen means the user actually left Instagram
        if (pkg == packageName && event.className?.toString() != MainActivity::class.java.name) return

        setInstagramOpen(pkg == INSTAGRAM)
    }

    /** Package of the keyboard the user has selected, e.g. Samsung Keyboard or Gboard. */
    private fun keyboardPackage(): String? =
        Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
            ?.substringBefore('/')

    private fun setInstagramOpen(open: Boolean) {
        if (InstagramState.isOpen.value == open) return
        InstagramState.set(open)
        if (!open) closedTime = SystemClock.uptimeMillis()
        Log.d(TAG, "Instagram ${if (open) "opened" else "closed"}")

        // Start the counter the first time Instagram opens (it then shows/hides itself)
        if (open) ensureCounterRunning()

        if (open && detectionEnabled) checkLimitOnOpen()
    }

    /**
     * A pop-up from another app can look like leaving Instagram, and closing it doesn't
     * always send an event. If Instagram is in front after all, bring the counter back.
     * The one-second wait avoids reopening it while Instagram is still closing.
     */
    private fun showCounterAgainIfNeeded() {
        if (InstagramState.isOpen.value) return
        if (SystemClock.uptimeMillis() - closedTime < 1000) return
        if (rootInActiveWindow?.packageName?.toString() == INSTAGRAM) setInstagramOpen(true)
    }

    /**
     * Starts OverlayService if the counter is allowed to show. Safe to call often:
     * startService on a running service only calls onStartCommand again.
     * Checks the overlay permission first, because drawing without it would crash.
     */
    private fun ensureCounterRunning() {
        if (Settings.canDrawOverlays(this) && detectionEnabled && AppSettings.isCounterEnabled(this)) {
            startService(Intent(this, OverlayService::class.java))
        }
    }

    /** Every time Instagram opens at or over the daily limit, send a reminder. */
    private fun checkLimitOnOpen() {
        val limit = AppSettings.dailyLimit(this)
        if (limit <= 0 || !AppSettings.isLimitAlertsOn(this)) return

        dbScope.launch {
            val count = dao.countForDay(todayKey()).first()
            if (count >= limit) {
                FliqNotifications.showOverLimit(this@ScrollDetectionService, count, limit)
                Log.d(TAG, "Limit alert sent: $count of $limit")
            }
        }
    }

    /**
     * Counts a swipe the moment it happens, by position, so fast scrolling is never missed.
     * The Reel's details are read once the swipe has settled (see identifyReel).
     */
    private fun handleScroll(event: AccessibilityEvent) {
        if (event.className?.toString() != REELS_PAGER) return

        val index = event.toIndex
        if (index < 0 || index == lastIndex) return     // same Reel, still moving

        // Instagram restarts its numbering in every list, so a big jump means a different list.
        // A small jump straight after another swipe means Android skipped an event.
        val now = SystemClock.uptimeMillis()
        val step = abs(index - lastIndex)
        val sameList = lastIndex != -1 && (step == 1 || (step <= 4 && now - lastSwipeTime < 1000))
        if (!sameList) {
            listGeneration++
            maxIndex = index - 1
        }
        Log.d(TAG, "DEBUG swipe: index=$index last=$lastIndex max=$maxIndex list=$listGeneration")

        // Count every position not reached before, including any that were skipped
        for (i in maxIndex + 1..index) countByPosition(i)
        maxIndex = maxOf(maxIndex, index)
        lastIndex = index
        lastSwipeTime = now

        staleReads = 0
        waitForSettle()
    }

    private fun waitForSettle() {
        settling = true
        handler.removeCallbacks(settleCheck)
        handler.postDelayed(settleCheck, 400)
    }

    /** Content changes fire many times a second, so at most one check runs every 700 ms. */
    private fun checkLanding() {
        if (landingQueued || settling) return
        landingQueued = true
        handler.postDelayed(landingCheck, 700)
    }

    /**
     * Reads the Reel on screen and passes its fingerprint to the database.
     * Without a caption the fingerprint isn't unique enough, so the count by position stands.
     */
    private fun countVisibleReel(reason: String) {
        val root = rootInActiveWindow
        val info = readCurrentReel(root)
        if (info == null) {
            logSkip(reason, root)
            return
        }
        if (info.caption.isEmpty()) {
            logSkip(reason, null, "no caption (${info.username})")
            return
        }

        val fingerprint = "${info.username}|${info.caption}"

        // Same Reel at a new position: the screen may not have caught up yet, so look again.
        // If it still says the same after that, it really is the same Reel.
        if (fingerprint == lastFingerprint && lastIndex != lastFingerprintIndex && staleReads < 2) {
            staleReads++
            waitForSettle()
            return
        }
        lastFingerprint = fingerprint
        lastFingerprintIndex = lastIndex
        identifyReel(fingerprint, info.isAd, lastIndex, listGeneration)
    }

    // DEBUG: explains why a tap/settle check didn't count, and which scrolling
    // containers are on screen (to find what Instagram uses instead of ViewPager)
    private fun logSkip(reason: String, root: AccessibilityNodeInfo?, known: String? = null) {
        val why = known ?: run {
            if (root == null) return@run "screen not readable"
            val nodes = mutableListOf<AccessibilityNodeInfo>()
            collectNodes(root, nodes, 0)
            val hasPager = nodes.any { it.className?.toString() == REELS_PAGER }
            val hasUser = nodes.any { it.viewIdResourceName == ID_USERNAME && it.isVisibleToUser }
            val scrollers = nodes.filter { it.isScrollable }
                .map { it.className?.toString()?.substringAfterLast('.') ?: "?" }
                .distinct()
            "pager=$hasPager username=$hasUser scrollers=$scrollers"
        }
        if (why == lastSkipReason) return
        lastSkipReason = why
        Log.d(TAG, "DEBUG skip ($reason): $why")
    }

    // Finds the visible Reel's username, caption and ad status
    // Only accepted if the full-screen Reels viewer is open
    private fun readCurrentReel(root: AccessibilityNodeInfo?): ReelInfo? {
        if (root == null) return null

        val nodes = mutableListOf<AccessibilityNodeInfo>()
        collectNodes(root, nodes, 0)

        if (nodes.none { it.className?.toString() == REELS_PAGER }) return null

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

    private fun newRow(hash: String?, isAd: Boolean) = ReelView(
        day = todayKey(),
        fingerprintHash = hash,
        isAd = isAd,
        app = "instagram",
        viewedAt = System.currentTimeMillis()
    )

    /** Adds one Reel straight away, and remembers its row so the details can be added later. */
    private fun countByPosition(index: Int) {
        val list = listGeneration
        val reel = newRow(hash = null, isAd = false)
        dbScope.launch {
            dbLock.withLock {
                try {
                    unidentified[list to index] = dao.insert(reel)
                    Log.d(TAG, "New Reel counted at index $index")
                    ensureCounterRunning()
                } catch (e: Exception) {
                    Log.e(TAG, "Could not save Reel at index $index", e)
                }
            }
        }
    }

    /**
     * Gives the Reel already counted at this position its fingerprint. If the same Reel was
     * counted earlier today, the unique index refuses it and the extra row is removed.
     * A Reel opened without a swipe has no row yet, so it is added here.
     */
    private fun identifyReel(fingerprint: String, isAd: Boolean, index: Int, list: Int) {
        val hash = hashFingerprint(fingerprint)
        dbScope.launch {
            dbLock.withLock {
                try {
                    val rowId = unidentified.remove(list to index)
                    if (rowId == null) {
                        if (dao.insert(newRow(hash, isAd)) != -1L) {
                            Log.d(TAG, "New Reel counted! $fingerprint ${if (isAd) "[AD]" else ""}")
                            ensureCounterRunning()
                        }
                    } else if (dao.attachFingerprint(rowId, hash, isAd) == 1) {
                        Log.d(TAG, "Reel at index $index identified: $fingerprint")
                    } else {
                        dao.deleteById(rowId)
                        Log.d(TAG, "Already counted today, removed: $fingerprint")
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Could not save Reel: $fingerprint", e)
                }
            }
        }
    }

    override fun onInterrupt() {
        Log.d(TAG, "Accessibility Service Interrupted")
    }

    override fun onDestroy() {
        AppSettings.prefs(this).unregisterOnSharedPreferenceChangeListener(prefsListener)
        InstagramState.set(false)
        handler.removeCallbacksAndMessages(null)
        dbScope.cancel()
        dbExecutor.shutdown()
        super.onDestroy()
    }
}