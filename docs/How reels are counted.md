# How FLIQ detects and counts Reels

Technical reference for FLIQ's core feature: noticing every Instagram Reel the user lands on and counting each one once per day. It also covers how FLIQ knows whether Instagram is on screen, which the floating counter and the limit alerts depend on.

Related docs: `How the daily limit works.md`, `How notifications work.md`.

---

## 1. The short version

- FLIQ runs an **AccessibilityService** (`ScrollDetectionService`). Android sends it events whenever something changes on screen in any app.
- When Instagram's full-screen Reels viewer (a `ViewPager`) scrolls to a new page, or a Reel is opened by tapping, FLIQ reads Instagram's on-screen view tree, finds the Reel's **username** and **caption**, and joins them into a **fingerprint**: `username|caption`.
- The fingerprint is **SHA-256 hashed** and written to a **Room (SQLite) database**. A **unique index on (day, hash)** makes the database itself reject a Reel already counted today, so duplicates are impossible even across app restarts.
- When the screen can't be read, FLIQ falls back to the **swipe position (index)** and reconciles later if the details become readable.
- The floating counter and the dashboard never talk to the detection service. They **observe the database** through Kotlin `Flow`s, so they update automatically whenever a row is inserted.

---

## 2. Architecture

```
                     Android system (accessibility framework)
                                   |
             AccessibilityEvents (all apps), main thread
                                   v
+-------------------------------------------------------------------+
| ScrollDetectionService  (AccessibilityService)                    |
|                                                                   |
|  onAccessibilityEvent()                                           |
|    |- TYPE_WINDOW_STATE_CHANGED (any app) -> updateForegroundApp() |
|    |                                   -> InstagramState (StateFlow)|
|    |- Instagram only, detection on:                               |
|         TYPE_VIEW_SCROLLED  -> handleScroll() -> checkReel()      |
|                                      + settle re-read (400 ms)    |
|         WINDOW_STATE / CONTENT_CHANGED -> checkLanding() (700 ms) |
|                                                                   |
|  readCurrentReel()  : walks the view tree -> username, caption, ad |
|  countReel()/countBackup() --> dbScope (single background thread)  |
+-------------------------------|-----------------------------------+
                                v
                 Room database  fliq.db, table reel_views
            UNIQUE INDEX (day, fingerprint_hash) blocks repeats
                                |
            Room InvalidationTracker re-runs observed queries
                 |                                    |
                 v                                    v
   OverlayService                         DashboardViewModel
   dao.countForDay(today) Flow            dao.reelsBetween(..) Flow
   + InstagramState.isOpen                 -> StateFlow<DashboardState>
   -> floating counter (WindowManager)     -> Compose dashboard
```

Everything runs in **one app process** (`com.fliq.app`). That matters: the singleton database, the shared `InstagramState` object and the SharedPreferences listeners all rely on the services and the activity living in the same process.

---

## 3. Files

| File | Role |
|---|---|
| `ScrollDetectionService.kt` | The AccessibilityService. Receives events, detects Reels, reads the screen, writes to the database, tracks whether Instagram is open |
| `res/xml/accessibility_service_config.xml` | Tells Android which events to send and what the service may read |
| `AndroidManifest.xml` | Declares the service with `BIND_ACCESSIBILITY_SERVICE` |
| `InstagramState.kt` | Process-wide `StateFlow<Boolean>`: is Instagram on screen |
| `data/local/ReelView.kt` | Room entity (table `reel_views`), plus `todayKey()`, `currentDate()`, `hashFingerprint()` |
| `data/local/ReelDao.kt` | Insert / update / delete / count queries |
| `data/local/FliqDatabase.kt` | Singleton Room database `fliq.db` |
| `OverlayService.kt` | Floating counter; observes the database and `InstagramState` |
| `ui/dashboard/DashboardViewModel.kt` | Turns database rows into the dashboard's numbers |
| `data/settings/AppSettings.kt` | The "Reel detection" pause switch (`detection_enabled`) |

---

## 4. Android setup

### 4.1 Manifest

```xml
<service
    android:name=".ScrollDetectionService"
    android:permission="android.permission.BIND_ACCESSIBILITY_SERVICE"
    android:exported="true">
    <intent-filter>
        <action android:name="android.accessibilityservice.AccessibilityService" />
    </intent-filter>
    <meta-data
        android:name="android.accessibilityservice"
        android:resource="@xml/accessibility_service_config" />
</service>
```

- `BIND_ACCESSIBILITY_SERVICE` means only the system can bind to the service. It has to be `exported` so the system can see it.
- The user must switch the service on manually in Settings > Accessibility. An app cannot do it for itself. `MainActivity.isDetectionServiceOn()` reads `Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES` to show the status on the dashboard.
- After every reinstall from Android Studio, Android silently stops the service. It has to be toggled off and on again.

### 4.2 Service config (`accessibility_service_config.xml`)

| Attribute | Value | Why |
|---|---|---|
| `accessibilityEventTypes` | `typeWindowStateChanged \| typeWindowContentChanged \| typeViewScrolled` | Scrolls are the main trigger; window changes catch tapped-open Reels and app switches |
| `canRetrieveWindowContent` | `true` | Needed for `rootInActiveWindow`, i.e. reading the view tree |
| `accessibilityFlags` | `flagDefault \| flagReportViewIds` | `flagReportViewIds` fills `viewIdResourceName` (e.g. `clips_author_username`); without it every id is null |
| `notificationTimeout` | `100` | Android batches events of the same type and delivers at most one per 100 ms |
| `packageNames` | *(not set)* | Deliberately not limited to Instagram: FLIQ needs window events from **every** app to know when the user leaves Instagram. Filtering happens in code |

---

## 5. Event pipeline

`onAccessibilityEvent()` runs on the **main thread** for every event from every app:

```kotlin
if (event.eventType == TYPE_WINDOW_STATE_CHANGED) updateForegroundApp(event)  // all apps
if (event.packageName != "com.instagram.android") return                      // Instagram only from here
if (!detectionEnabled) return                                                 // paused from dashboard
when (event.eventType) {
    TYPE_VIEW_SCROLLED -> handleScroll(event)
    TYPE_WINDOW_STATE_CHANGED, TYPE_WINDOW_CONTENT_CHANGED -> checkLanding()
}
```

There are three ways a Reel gets checked:

| Trigger | Function | When | Notes |
|---|---|---|---|
| Swipe | `handleScroll()` then `checkReel()` | `TYPE_VIEW_SCROLLED` from `androidx.viewpager.widget.ViewPager` | Immediate read; fast flicks still count |
| Settle | `settleCheck` -> `countVisibleReel("settled")` | 400 ms after the last swipe | Fixes stale reads (see 5.2) |
| Landing | `checkLanding()` -> `countVisibleReel("landed")` | Window/content change, at most once per 700 ms | Catches Reels opened by tapping, which fire no scroll event |

### 5.1 Swipe handling and the index

A `TYPE_VIEW_SCROLLED` event from a ViewPager carries `toIndex`, the position of the page now showing (0, 1, 2, ...). `handleScroll()`:

1. Ignores scroll events not from `androidx.viewpager.widget.ViewPager`. The Reels viewer is the only full-screen pager; the home feed and grids are `RecyclerView`s.
2. Ignores `index < 0` and repeats of the same index (Android often sends several events per swipe).
3. Works out direction:

```kotlin
val isNewList   = lastIndex == -1 || index < lastIndex - 1   // fresh start or a big jump back
val indexSaysNew = isNewList || index > maxIndex             // never been this far in this list
if (isNewList) listGeneration++
if (indexSaysNew) maxIndex = index
lastIndex = index
```

- `lastIndex`: where the user just was. `maxIndex`: furthest reached in this list.
- **Why "new list" detection:** Instagram restarts numbering per list. The Reels tab might be at index 108 while a Reel opened from Home starts at 0. A plain "seen indices" set (the first design) wrongly treated 0..107 as already counted. Now a jump back of more than one position is treated as a new list and tracking restarts.
- `listGeneration` is a counter that tells apart "index 5 in this list" from "index 5 in the previous list". It is used by the backup reconciliation (section 8).

The index is only a **backup**. The fingerprint (section 6) is what normally decides.

### 5.2 Why the settle re-read exists

At the instant the scroll event fires, the view tree can still show the **previous** Reel. The immediate read then produces the old fingerprint, which the database rejects as "already counted", so the new Reel would be missed until the user scrolled back.

Fix: after each swipe, `handler.postDelayed(settleCheck, 400)`. Any newer swipe first calls `removeCallbacks(settleCheck)`, so only the last swipe in a burst gets re-read (a debounce). 400 ms is long enough for the page to land and short enough that the user is still on that Reel.

### 5.3 Tapped-open Reels

Tapping a Reel in the feed opens the viewer **without a scroll event**. `checkLanding()` handles this using window and content change events:

- Content-change events fire many times a second, so it is **throttled** to one check per 700 ms (`lastLandingCheck`).
- `countVisibleReel()` calls `readCurrentReel(root, requirePager = true)`, so it only counts when the ViewPager is actually on screen.
- It only counts Reels **with a caption**. Then the fingerprint is reliable and the unique index makes repeated checks harmless: the 2nd, 3rd, ... check of the same Reel just hits the unique index and is ignored (`quiet = true` keeps Logcat clean).

---

## 6. Reading the screen

### 6.1 Walking the view tree

`rootInActiveWindow` returns the root `AccessibilityNodeInfo` of the window in focus. `collectNodes()` flattens it with a **pre-order depth-first traversal** into a list:

```kotlin
if (node == null || depth > 40 || out.size >= 1000) return
out.add(node)
for (i in 0 until node.childCount) collectNodes(node.getChild(i), out, depth + 1)
```

- **Pre-order matters:** parents come before children and siblings stay in layout order, which for Instagram's Reels layout matches top-to-bottom reading order. That is what makes "the first description after the username" meaningful.
- **Limits** (depth 40, 1000 nodes) protect against pathological trees; Instagram's Reels screen is a few hundred nodes.

### 6.2 `readCurrentReel()`

| Field | How it is found |
|---|---|
| Username | First node with `viewIdResourceName == "com.instagram.android:id/clips_author_username"` **and** `isVisibleToUser` (the ViewPager keeps neighbouring Reels in the tree, off screen, so visibility is essential) |
| Caption | Scan forward from the username until the node with id `like_button`. Take the first node that has **no view id** and a non-empty `contentDescription`, skipping `Followed by...`, `Visit Instagram profile...` and `...posts tagged...`. Strip a trailing `...` (Instagram truncates long captions) |
| Ad | Any visible node with text `Ad`, or a description starting with `Sponsored Reel` |

Returns `null` if the screen can't be read, the pager is required but missing, or no visible username exists.

These ids and strings were found by dumping Instagram's tree to Logcat (the old `FLIQ_DUMP` tool) on a Galaxy S24.

### 6.3 Fingerprint and hashing

```kotlin
val fingerprint = "${username}|${caption}"
val hash = hashFingerprint(fingerprint)   // SHA-256, lowercase hex (ReelView.kt)
```

- **Why username + caption:** together they identify a Reel well, and both are stable. Likes, comments and view counts were rejected because they change while you watch.
- **Why hash:** privacy. Usernames and captions are never stored; the database only sees a 64-character hex string. Same input always gives the same hash, so dedupe still works. SHA-256 collisions are not a practical concern.
- **No-caption Reels:** `username|` alone would merge every caption-less Reel by the same creator, so these are counted by index instead (section 7).

---

## 7. Counting decision (`checkReel`)

```
readCurrentReel() == null  (screen unreadable)
    -> index says new?  yes: countBackup(index)        (row with NULL hash)
                         no: skip
caption is empty
    -> index says new?  yes: countReel(hash = NULL)    (always inserted)
                         no: skip ("went back")
otherwise
    -> countReel(fingerprint)                          (database decides)
```

Rule from product decisions: **every Reel the user lands on counts once per day, however fast they swipe.** A minimum watch time (0.3 s) was tried and rejected; doomscrolling is exactly what FLIQ measures.

---

## 8. Database

### 8.1 Schema (`ReelView.kt`)

```kotlin
@Entity(tableName = "reel_views",
        indices = [Index(value = ["day", "fingerprint_hash"], unique = true)])
data class ReelView(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val day: String,                               // "2026-11-29", phone's time zone
    @ColumnInfo(name = "fingerprint_hash") val fingerprintHash: String?,
    @ColumnInfo(name = "is_ad") val isAd: Boolean,
    val app: String,                               // "instagram" (YouTube later)
    @ColumnInfo(name = "viewed_at") val viewedAt: Long
)
```

One row = one counted Reel. Today's count is just `COUNT(*) WHERE day = today`.

### 8.2 How the unique index does the dedupe

- `@Insert(onConflict = IGNORE)` returns the new row id, or **-1** if the unique index rejected it. -1 means "already counted today".
- The check and the insert happen **atomically inside SQLite**. There is no read-then-write race, and it keeps working after the app, service or phone restarts. The first version kept an in-memory `seenToday` set, which was lost on every restart.
- **NULLs:** SQLite treats every NULL as distinct in a unique index, so rows with `fingerprint_hash = NULL` (index backups, no-caption Reels) are **always** accepted. That is exactly the wanted behaviour: those cases were already filtered by the index rules.

### 8.3 DAO (`ReelDao.kt`)

| Function | SQL / behaviour |
|---|---|
| `insert(reel)` | `INSERT OR IGNORE`, returns id or -1 |
| `attachFingerprint(id, hash, isAd)` | `UPDATE OR IGNORE reel_views SET fingerprint_hash = :hash, is_ad = :isAd WHERE id = :id AND fingerprint_hash IS NULL`, returns rows changed (1 or 0) |
| `deleteById(id)` | Removes a duplicate backup row |
| `countForDay(day)` | `Flow<Int>`, live count |
| `adCountForDay(day)` | `Flow<Int>`, live ad count |
| `reelsBetween(fromDay, toDay)` | `Flow<List<ReelMark>>`, the day and ad flag of every Reel in that range, `ORDER BY id` (the order watched) |
| `firstDay()` | `Flow<String?>`, the oldest day saved; decides how many weeks the chart can go back |

### 8.4 Singleton

`FliqDatabase.get()` uses double-checked locking (`@Volatile` + `synchronized`) so the accessibility service, the overlay service, the ViewModel and the notification receiver all share **one** `RoomDatabase`. One instance means one `InvalidationTracker`, which is what makes an insert from the service instantly refresh the Flows the UI is collecting.

---

## 9. Backup reconciliation (the double-count fix)

**Problem seen in logs:** opening a Reel from the home feed fires a scroll event (e.g. index 16) while the tree is still unreadable, so `countBackup(16)` inserts a NULL-hash row. Instagram then hides the username for roughly 10 seconds. When it appears, the landing check reads the fingerprint and inserts a **second** row for the same Reel.

**Fix:** remember the backup row and upgrade it instead of inserting again.

```
countBackup(index)                       (DB thread)
   id = insert(row with NULL hash)
   pendingBackupId    = id
   pendingBackupIndex = index
   pendingBackupList  = listGeneration

countReel(fingerprint) later             (DB thread)
   attachToPendingBackup():
     stale = fingerprint == lastFingerprint && index != lastFingerprintIndex
     pending row exists, same index, same list, not stale?
        attachFingerprint(id, hash) == 1 -> backup row now has its fingerprint (still 1 row)
        attachFingerprint(id, hash) == 0 -> that fingerprint was already counted today:
                                            deleteById(id) (remove the duplicate)
        return true (handled, no new insert)
     otherwise -> normal insert
```

- **Stale-read guard:** right after a swipe the tree may still show the previous Reel. If the same fingerprint shows up at a **different** index, it is the old Reel, not the backup's Reel, and it must not be attached.
- `UPDATE OR IGNORE` + `WHERE fingerprint_hash IS NULL`: if attaching would violate the unique index, SQLite skips it and returns 0, which tells the service the backup was a repeat.

---

## 10. Threading

| Thread | What runs there |
|---|---|
| Main | All accessibility callbacks, `handleScroll`, `checkLanding`, `readCurrentReel`, index state (`lastIndex`, `maxIndex`, `listGeneration`), the settle `Handler` |
| `dbScope` (single-thread executor) | Every database write, `attachToPendingBackup`, `pendingBackup*`, `lastFingerprint*` |

```kotlin
private val dbExecutor = Executors.newSingleThreadExecutor()
private val dbScope = CoroutineScope(SupervisorJob() + dbExecutor.asCoroutineDispatcher())
```

- **Why one thread:** writes run strictly in the order Reels were seen, and the reconciliation state is only touched by that thread, so it needs no locks (thread confinement).
- **Why off the main thread:** Room forbids database work on the main thread, and a slow write must never delay the next accessibility event.
- Values the DB thread needs from the main thread (`lastIndex`, `listGeneration`) are **copied before** `launch`, so it works on a snapshot.
- `SupervisorJob`: one failed write doesn't cancel the scope. Errors are caught and logged.
- `@Volatile` on `detectionEnabled` and `lastSkipReason`, which are read on one thread and written on another.
- `onDestroy()` cancels the scope and shuts the executor down.

---

## 11. Days and midnight

- `todayKey()` = `LocalDate.now().toString()`, e.g. `2026-11-29`, in the **phone's time zone**.
- `currentDate()` is a Flow that emits the date, re-checks every 30 s, and uses `distinctUntilChanged()`, so it only emits again when the date actually changes.
- The overlay and the ViewModel use `flatMapLatest` on it: at midnight they drop the old day's query and subscribe to the new day's, so the counter resets to 0 with no special reset code.
- Rows are never deleted at midnight. Old days stay, so the chart can be swiped back to earlier weeks.

---

## 12. From database to screen

**Floating counter:** `OverlayService` collects `combine(currentDay.flatMapLatest { dao.countForDay(it) }, dailyLimitFlow)` and redraws. See `How the daily limit works.md`.

**Dashboard:**

```
dao.reelsBetween(today - 6 days, today)   Flow<List<ReelMark>>
  -> groupBy day; DayStat.adMarks keeps the order watched, so the spool can place each ad
  -> map: fill all 7 days (missing days = 0), today = last
  -> DashboardState(todayReels, todayAds, week, weekTotal, dailyAverage = total / 7)
  -> stateIn(viewModelScope, WhileSubscribed(5_000), DashboardState())
  -> MainActivity: viewModel.state.collectAsState()
  -> Compose recomposes Spool / WeekStrips
```

- **Earlier weeks:** `DashboardViewModel.week(back)` gives the 7 days ending `back` weeks ago as its own `StateFlow`. The chart is a `HorizontalPager` with one page per week, and each page collects its week only while it is on (or next to) the screen, so a long history is never loaded at once.
- MVVM: `DashboardViewModel` (an `AndroidViewModel`) owns the logic; Compose only displays `DashboardState`.
- `WhileSubscribed(5_000)` keeps the database query alive for 5 s after the last collector goes away. A rotation recreates the activity but the ViewModel survives and re-subscribes within that window, so the query isn't restarted; if the activity is really gone, the query stops 5 s later. (`collectAsState` is not lifecycle-aware; `collectAsStateWithLifecycle` would also stop collecting while the app is in the background.)
- Because counting writes to the database and the dashboard reads from it, **counting does not depend on the floating counter**. With the counter switched off, the Today number still goes up.

---

## 13. Is Instagram on screen? (`InstagramState`)

Used by the floating counter (show/hide) and by limit alerts (fire on open).

```kotlin
object InstagramState {                       // InstagramState.kt
    private val _isOpen = MutableStateFlow(false)
    val isOpen: StateFlow<Boolean> = _isOpen.asStateFlow()
    fun set(open: Boolean) { _isOpen.value = open }
}
```

`updateForegroundApp()` runs for **every** `TYPE_WINDOW_STATE_CHANGED`, from any app:

| Event from | Result |
|---|---|
| `com.instagram.android` | open |
| `com.android.systemui` (notification shade, volume panel), `android` (system dialogs) | ignored: you haven't left |
| The current keyboard (package read from `Settings.Secure.DEFAULT_INPUT_METHOD`, e.g. Samsung Keyboard or Gboard) | ignored: typing a comment |
| FLIQ itself, class not `MainActivity` | ignored: that's FLIQ's own counter window appearing |
| FLIQ's `MainActivity` | closed: the user opened the dashboard |
| Anything else (launcher, recents, other apps) | closed |

- `setInstagramOpen()` returns early if the state didn't change, so the side effects (start counter, limit alert) run once per open.
- On `onServiceConnected()`, the current window's package is checked, in case Instagram was already open.
- `onDestroy()` sets it to false.
- **Bug found while building it:** adding the counter window itself fired a `TYPE_WINDOW_STATE_CHANGED` from FLIQ's package, which was read as "left Instagram", so the counter vanished after a second. Hence the class-name check.
- `StateFlow` was chosen because it always holds a current value (a new collector immediately learns the state), is conflated, and only emits on change.

---

## 14. Pause switch

The dashboard's "Reel detection" switch writes `detection_enabled` to SharedPreferences. The service caches it, because events arrive many times a second:

- `onServiceConnected()` reads it and registers an `OnSharedPreferenceChangeListener`.
- On change: update `detectionEnabled`, cancel any pending settle check, reset `lastIndex` / `maxIndex` (so a stale position doesn't count something on resume), log `Reel detection paused/resumed`.
- The listener is a field, because SharedPreferences only holds listeners **weakly**: a lambda passed inline could be garbage-collected and silently stop working.
- This works across components because `getSharedPreferences("fliq_settings")` returns the **same cached instance** to the activity and the service within one process, so a write from the dashboard notifies the service's listener.

---

## 15. Logcat

Filter: `tag:FLIQ_TRACKER`

| Message | Meaning |
|---|---|
| `Accessibility Service Connected!` | Service started |
| `Instagram opened` / `Instagram closed` | Foreground state changed |
| `New Reel counted! user\|caption` | Inserted |
| `Already counted today: ...` | Unique index rejected it |
| `New Reel counted! index N (backup, details pending)` | Backup row inserted |
| `Backup Reel identified (not counted again)` | Fingerprint attached to the backup row |
| `Backup Reel was already counted today, removed duplicate` | Backup row deleted |
| `DEBUG swipe / DEBUG skip / DEBUG already counted` | Debug-only, to be removed before release (they print usernames and captions in plain text) |

---

## 16. Limits and risks

- **Depends on Instagram's internals:** the class name `androidx.viewpager.widget.ViewPager` and the view ids `clips_author_username` and `like_button`. An Instagram update or A/B test can rename them, and detection then stops **silently**. Mitigations planned: a per-app config file, a "nothing detected" self-check warning, and noting the Instagram version when testing on other phones.
- **Caption-less Reels** are counted by position, so one reopened later from a different list can count twice.
- **Estimate, not exact:** FLIQ sees what's on screen, not Instagram's own view events.
- **Android only:** iOS has no equivalent API.
- **Accessibility off after reinstall:** an Android behaviour; users must re-enable it.

---

## 17. Likely interview questions

**Why an AccessibilityService and not UsageStatsManager?**
UsageStats only reports which app was in front and for how long. It can't see individual Reels. Accessibility is the only public API that exposes another app's on-screen content. (UsageStats is still planned for screen-time minutes.)

**Why dedupe in the database instead of in memory?**
An in-memory set is lost when the service or phone restarts, and check-then-insert can race. A unique index makes the check and the insert one atomic SQLite operation, and it persists.

**Why hash the fingerprint?**
Privacy: FLIQ never stores what people watched, only an irreversible code. Dedupe needs equality, not the text.

**Why a single-thread executor?**
Ordered writes and lock-free state. The reconciliation logic depends on processing Reels in the order they were seen.

**How do the counter and dashboard update without the service calling them?**
Room's `InvalidationTracker` notices writes to `reel_views` and re-runs every query being observed as a `Flow`. Both UIs collect Flows from the same database instance.

**What happens at midnight?**
The `currentDate()` Flow emits the new date and `flatMapLatest` switches every query to it. No rows are deleted.

**How do you handle the screen not being readable?**
Index-based backup counting, then reconciling the backup row when the fingerprint becomes readable (section 9).

**What would you improve?**
Move Instagram's ids and class names into a per-app config, add a self-check for silent breakage, add YouTube Shorts, and add unit tests for the index rules and the reconciliation logic.
