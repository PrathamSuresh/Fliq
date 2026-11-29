package com.fliq.app

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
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
import java.util.concurrent.Executors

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

    // Database writes run one at a time, in the order Reels were seen
    private val dbExecutor = Executors.newSingleThreadExecutor()
    private val dbScope = CoroutineScope(SupervisorJob() + dbExecutor.asCoroutineDispatcher())

    // Re-reads the screen shortly after a swipe, once the new Reel has fully landed
    private val handler = Handler(Looper.getMainLooper())
    private val settleCheck = Runnable { countVisibleReel("settled") }
    private var lastLandingCheck = 0L
    @Volatile private var lastSkipReason = ""     // DEBUG: only log when the reason changes

    // Bumped every time a new Reels list is opened (main thread)
    private var listGeneration = 0

    // A Reel counted by position because its details weren't readable yet.
    // When its details show up, the fingerprint is attached to this row instead of
    // counting it again. Only used on the database thread.
    private var pendingBackupId: Long? = null
    private var pendingBackupIndex = -1
    private var pendingBackupList = -1

    // Last fingerprint seen and its position, to spot a stale read of the previous Reel
    // right after a swipe. Only used on the database thread.
    private var lastFingerprint: String? = null
    private var lastFingerprintIndex = -1

    // Index tracking: trigger + backup when the fingerprint isn't usable
    private var lastIndex = -1
    private var maxIndex = -1

    // FLIQ's "Reel detection" switch. Cached here because events arrive many times a second.
    @Volatile private var detectionEnabled = true
    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
        if (key == AppSettings.KEY_DETECTION) {
            detectionEnabled = prefs.getBoolean(key, true)
            handler.removeCallbacks(settleCheck)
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
        Log.d(TAG, "Instagram ${if (open) "opened" else "closed"}")

        // Start the counter the first time Instagram opens (it then shows/hides itself)
        if (open) ensureCounterRunning()

        if (open && detectionEnabled) checkLimitOnOpen()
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

    private fun handleScroll(event: AccessibilityEvent) {
        if (event.className?.toString() != REELS_PAGER) return

        val index = event.toIndex
        Log.d(TAG, "DEBUG swipe: index=$index from=${event.fromIndex} last=$lastIndex max=$maxIndex")
        if (index < 0) return

        // Duplicate event for the same Reel
        if (index == lastIndex) return

        // Swipe direction: forward / new list = new, small step back = not new
        val isNewList = lastIndex == -1 || index < lastIndex - 1
        val indexSaysNew = isNewList || index > maxIndex
        if (isNewList) listGeneration++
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
        val root = rootInActiveWindow
        val info = readCurrentReel(root, requirePager = true)
        if (info == null) {
            logSkip(reason, root)
            return
        }
        if (info.caption.isEmpty()) {
            logSkip(reason, null, "no caption (${info.username})")
            return
        }

        val fingerprint = "${info.username}|${info.caption}"
        countReel("$fingerprint ($reason)", fingerprint, info.isAd, quiet = true)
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

    private fun checkReel(index: Int, indexSaysNew: Boolean) {
        val info = readCurrentReel(rootInActiveWindow)

        // Couldn't read the screen: trust the swipe direction
        if (info == null) {
            Log.d(TAG, "Index $index: couldn't read Reel details, using index backup")
            if (indexSaysNew) countBackup(index)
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
        val hash = fingerprint?.let { hashFingerprint(it) }
        val reel = ReelView(
            day = todayKey(),
            fingerprintHash = hash,
            isAd = isAd,
            app = "instagram",
            viewedAt = System.currentTimeMillis()
        )
        // Where we are right now (read on the main thread, used on the database thread)
        val index = lastIndex
        val list = listGeneration

        dbScope.launch {
            try {
                if (fingerprint != null && hash != null &&
                    attachToPendingBackup(fingerprint, hash, isAd, index, list, label)
                ) return@launch

                val id = dao.insert(reel)
                if (id == -1L) {
                    if (!quiet) Log.d(TAG, "Already counted today: $label")
                    else if (lastSkipReason != label) {
                        lastSkipReason = label
                        Log.d(TAG, "DEBUG already counted today: $label")
                    }
                } else {
                    Log.d(TAG, "New Reel counted! $label ${if (isAd) "[AD]" else ""}")
                    // Make sure the overlay is running; it reads the count from the database itself
                    ensureCounterRunning()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Could not save Reel: $label", e)
            }
        }
    }

    /** Counts a Reel by position only, and remembers the row so its fingerprint can be added later. */
    private fun countBackup(index: Int) {
        val reel = ReelView(
            day = todayKey(),
            fingerprintHash = null,
            isAd = false,
            app = "instagram",
            viewedAt = System.currentTimeMillis()
        )
        val list = listGeneration

        dbScope.launch {
            try {
                val id = dao.insert(reel)
                pendingBackupId = id
                pendingBackupIndex = index
                pendingBackupList = list
                Log.d(TAG, "New Reel counted! index $index (backup, details pending)")
                ensureCounterRunning()
            } catch (e: Exception) {
                Log.e(TAG, "Could not save backup Reel at index $index", e)
            }
        }
    }

    /**
     * Runs on the database thread. If the Reel on screen is the one we already counted
     * by position, give that row its fingerprint instead of adding a second row.
     * Returns true if it handled the Reel.
     */
    private suspend fun attachToPendingBackup(
        fingerprint: String, hash: String, isAd: Boolean,
        index: Int, list: Int, label: String
    ): Boolean {
        // Same fingerprint as the previous position = the screen still shows the
        // previous Reel (stale read just after a swipe). Don't attach it here.
        val stale = fingerprint == lastFingerprint && index != lastFingerprintIndex
        if (!stale) {
            lastFingerprint = fingerprint
            lastFingerprintIndex = index
        }

        val pendingId = pendingBackupId ?: return false
        if (stale || pendingBackupIndex != index || pendingBackupList != list) return false

        pendingBackupId = null
        if (dao.attachFingerprint(pendingId, hash, isAd) == 1) {
            Log.d(TAG, "Backup Reel identified (not counted again): $label")
        } else {
            dao.deleteById(pendingId)
            Log.d(TAG, "Backup Reel was already counted today, removed duplicate: $label")
        }
        return true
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