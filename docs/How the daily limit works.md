# How the FLIQ daily limit works

Technical reference for the daily Reel limit: where it's stored, how one value reaches the dashboard, the floating counter and the notifications, and why it's built that way.

Related docs: `How reels are counted.md`, `How notifications work.md`.

---

## 1. The short version

- The user sets a number (1 to 9999) in Dashboard > Setup > **Daily limit**. `0` means no limit.
- It is stored as one Int, `daily_limit`, in SharedPreferences (`fliq_settings`).
- Once today's count **reaches** the limit (count >= limit):

| Where | Effect |
|---|---|
| Floating counter | Turns red and slightly bigger (text 14 to 17 sp, more padding) |
| Dashboard | Rings past the limit are red, and the line under the spool says *4 over your daily limit of 50* in red (or *38 left of...* before) |
| Limit alert | Notification every time Instagram is opened (if Limit alerts is on) |
| Daily summary | *... 2 over your limit of 50.* |

- It never blocks Instagram and never stops counting. It's a nudge, not a lock.
- **Reaching counts as over:** with a limit of 50, the 50th Reel triggers it, because that's the moment the allowance is used up.

---

## 2. Architecture: one value, four readers

```
            LimitEditor (Compose)  --Save-->  AppSettings.updateDailyLimit(n)
                                                 |                |
                                    mutableStateOf |                | prefs.edit().putInt("daily_limit", n).apply()
                                                 v                v
                         Compose recomposition        SharedPreferences "fliq_settings"
                         - Setup row text              (one cached instance per process)
                         - spool rim and limit line          |
                                                             | OnSharedPreferenceChangeListener
                                     +-----------------------+---------------------------+
                                     |                                                   |
                    AppSettings.dailyLimitFlow()  (callbackFlow)       read on demand: AppSettings.dailyLimit(ctx)
                                     |                                       |                        |
                    OverlayService: combine(count, limit)       checkLimitOnOpen()      DailySummaryReceiver
                                     |                          (limit alert)           (10 PM summary text)
                     CounterView.show(count, limit)
                              red + bigger if count >= limit
```

Today's **count** comes from the Room database (`dao.countForDay(today)`), see `How reels are counted.md`. The limit feature only compares that count with the stored limit; it never touches counting.

---

## 3. Files

| File | What it does for the limit |
|---|---|
| `data/settings/AppSettings.kt` | `dailyLimit` (Compose state), `updateDailyLimit()`, static `dailyLimit(context)` and `dailyLimitFlow(context)`, key `daily_limit` |
| `ui/dashboard/DashboardScreen.kt` | "Daily limit" row in `SetupSection`, limit line in `DayOnSpool` |
| `ui/dashboard/LimitSheet.kt` | `LimitEditor`: number field, ruler, Save, Remove limit |
| `ui/components/Spool.kt` | Puts the rim at the limit and draws rings past it in red |
| `ui/MainScreen.kt` | Passes `settings.dailyLimit` into `DashboardScreen`; owns the limit sheet and saves from it |
| `OverlayService.kt` | `showTodaysCount()` combines count + limit |
| `CounterView.kt` | `show(count, limit)` draws the counter, red at the limit |
| `ScrollDetectionService.kt` | `checkLimitOnOpen()`, the limit alert |
| `notifications/FliqNotifications.kt` | `showOverLimit()`, and the limit sentence in `showDailySummary()` |
| `notifications/DailySummary.kt` | Reads the limit at 10 PM for the summary |
| `ui/settings/InfoPages.kt` | "Daily limit" section of the How FLIQ counts Reels page |

---

## 4. Storage (`AppSettings.kt`)

```kotlin
var dailyLimit by mutableStateOf(prefs.getInt(KEY_DAILY_LIMIT, 0))
    private set

fun updateDailyLimit(limit: Int) {
    dailyLimit = limit.coerceAtLeast(0)
    prefs.edit().putInt(KEY_DAILY_LIMIT, dailyLimit).apply()
}
```

- **Why SharedPreferences and not Room:** it's a single setting, not a record. Room holds the Reel history; settings sit with the other switches.
- **Two views of the same value:**
  - Inside the activity, `AppSettings` is a normal object whose properties are Compose `mutableStateOf`. Changing `dailyLimit` makes every composable that read it recompose. `private set` means only `updateDailyLimit()` can change it, so state and disk never disagree.
  - Services and receivers have no `AppSettings` instance, so the companion object offers `dailyLimit(context)` (one-off read) and `dailyLimitFlow(context)` (live stream), both reading the same file.
- `apply()` updates the in-memory value immediately and writes to disk in the background.

### 4.1 `dailyLimitFlow()`: turning a callback into a Flow

```kotlin
fun dailyLimitFlow(context: Context): Flow<Int> = callbackFlow {
    val prefs = prefs(context)
    val listener = SharedPreferences.OnSharedPreferenceChangeListener { sp, key ->
        if (key == KEY_DAILY_LIMIT) trySend(sp.getInt(KEY_DAILY_LIMIT, 0))
    }
    trySend(prefs.getInt(KEY_DAILY_LIMIT, 0))          // current value first
    prefs.registerOnSharedPreferenceChangeListener(listener)
    awaitClose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
}.distinctUntilChanged()
```

- `callbackFlow` is the standard way to adapt a listener API into a Kotlin `Flow`.
- It emits the **current** value straight away, so a collector never waits for a change to get started.
- `awaitClose` keeps the flow open and unregisters the listener when the collector is cancelled (e.g. `OverlayService.onDestroy()` cancels its scope), so there's no leak.
- SharedPreferences keeps listeners in a **weak** map. Here the listener is referenced by the `awaitClose` lambda for as long as the flow is collected, so it can't be garbage-collected early.
- The key check also ignores `key == null`, which Android 11+ sends on `clear()`.
- `distinctUntilChanged()` drops duplicate emissions (e.g. saving the same number again).
- **Why it works across components:** `Context.getSharedPreferences(name)` returns one cached instance per process. The activity writes and the overlay service's listener fires, because they share that instance. (If the services ever moved to a separate process, this would need a different mechanism, such as a ContentProvider or DataStore.)

---

## 5. Setting the limit (UI)

### 5.1 State hoisting

`MainScreen` -> `DashboardScreen(dailyLimit, onEditLimit)`, and `MainScreen` -> `LimitEditor(current, onSave, onClose)`. The screens get the value and a callback, never `AppSettings` itself, so they stay simple, previewable composables. The single source of truth is `AppSettings`.

### 5.2 `LimitEditor`

The "Daily limit" row in Setup shows *50 Reels a day. The counter turns red when you reach it.* or *No limit set.*, with a button labelled **Set** or **Change** that calls `limitSheet.open()`. `MainScreen` holds the sheet:

```kotlin
LimitEditor(
    current = settings.dailyLimit,
    onSave = { settings.updateDailyLimit(it); limitSheet.close() },
    onClose = { limitSheet.close() }
)
```

- One `field` state feeds both controls. It starts at the current limit, or 50 when none is set. Nothing is saved until **Save**.
- **Number field:** `BasicTextField` with `KeyboardType.Number`. Input is sanitised in `onValueChange`: `filter(Char::isDigit).take(4)`, so pasting letters or more than 4 digits is impossible.
- **Ruler:** a `Canvas` whose `position` is an `Animatable<Float>`. Dragging moves it; letting go runs `animateDecay`, then springs to the nearest whole number, with a haptic tick each time the number changes. Only the notches on screen are drawn, so the 1 to 9999 range costs nothing.
- `valid = text.toIntOrNull() in 1..9999`. **Save** is disabled until valid.
- **Remove limit** (only when a limit exists) saves 0. The cross, Back, or pulling the sheet down closes it without saving.

### 5.3 What one Save does

```
Save(50)
 -> updateDailyLimit(50)
      dailyLimit = 50 (Compose state)  -> Setup row and spool recompose immediately
      prefs.apply()                    -> listener -> dailyLimitFlow emits 50
                                            -> OverlayService re-renders (red if count >= 50)
 -> next Instagram open: checkLimitOnOpen() reads 50
 -> 10 PM: DailySummaryReceiver reads 50
```

No restart, no service restart, no manual refresh.

### 5.4 The spool and the limit line

```kotlin
if (dailyLimit > 0) {
    val left = dailyLimit - state.todayReels
    text = when {
        left > 0  -> "$left left of your daily limit of $dailyLimit"
        left == 0 -> "Daily limit of $dailyLimit reached"
        else      -> "${-left} over your daily limit of $dailyLimit"
    }
    color = if (left > 0) c.ink else c.over
}
```

`state.todayReels` comes from `DashboardViewModel` (Room Flow), and `dailyLimit` from `AppSettings` state. A change to either recomposes the line.

On the spool, `Winding(count, target)` turns the limit into geometry: the rim is at 90% of the radius and one Reel is `(RIM - HUB) / limit` thick, so a full spool means the limit is reached. Rings with index >= limit are red. If the day runs so far over that they would not fit, every ring gets thinner by the same amount.

---

## 6. The red counter (`OverlayService.kt`)

### 6.1 Combining two streams

```kotlin
combine(
    currentDay.flatMapLatest { day -> dao.countForDay(day) },   // Room: live count, switches day at midnight
    AppSettings.dailyLimitFlow(this@OverlayService)              // SharedPreferences: live limit
) { count, limit -> count to limit }
    .collect { (count, limit) -> counterView.show(count, limit) }
```

- `combine` emits whenever **either** input changes, with the latest of both. So the counter reacts to a new Reel (count changes), a new limit (limit changes) and midnight (count drops to 0), all through one code path.
- Collected in a `CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)`. Views must be touched on the main thread, and `immediate` avoids an extra re-dispatch when already on it.
- `currentDay` re-checks the date every 30 s (`distinctUntilChanged`), and `flatMapLatest` swaps the Room query when the date changes.

### 6.2 `CounterView.show()`

```kotlin
count = newCount
limit = newLimit
text.textSize = sp(if (overLimit) 17f else 14f)    // overLimit = limit > 0 && count >= limit
requestLayout()
invalidate()
if (added == 1 && isAttachedToWindow) turnOneNotch()
```

- A custom `View` that draws a pill, a tiny spool and the count in `onDraw()`. It is not Compose, because a `ComposeView` needs a lifecycle owner and a Service does not have one.
- It is added with `WindowManager.addView()` as a `TYPE_APPLICATION_OVERLAY` window (needs the "appear on top" permission, `SYSTEM_ALERT_WINDOW`).
- **How the window grows by itself:** the window's LayoutParams are `WRAP_CONTENT` and `onMeasure()` works the size out from the text. `requestLayout()` makes the window's `ViewRootImpl` measure again and ask WindowManager to resize. Gravity is `TOP | END` (x = 30, y = 200), so it stays pinned to the top-right corner and grows left and down.
- About 20% bigger was chosen to be noticeable and slightly annoying, without hiding Instagram's own buttons.
- The "/ limit" text (`12 / 50 Reels`) was tried and removed by product decision; the spool, colour and size signal the limit.
- Sizes are in dp and sp, so the pill looks the same on every screen density.

### 6.3 When the counter is visible at all

Separate from the limit. `showOnlyInInstagram()` collects `InstagramState.isOpen` and adds/removes the view when:

```
show = Instagram open
    && overlay permission granted (Settings.canDrawOverlays)
    && Floating counter switch on
    && Reel detection on
```

So with the counter switched off there's no red counter, but the dashboard's limit line, limit alerts and summary still work.

---

## 7. Edge cases

| Situation | What happens |
|---|---|
| Limit set **below** today's count | Counter turns red immediately (combine re-emits); dashboard shows "N over" |
| Limit raised above the count, or removed | Counter returns to normal immediately |
| Midnight | Count goes to 0 via `flatMapLatest`; counter returns to normal; limit stays set |
| Reel detection paused | Count frozen, counter hidden, no limit alerts |
| Counter switched off | No counter; dashboard line, alerts and summary still work |
| Overlay permission revoked | Counter never drawn (`canDrawOverlays` checked before `addView`) |
| FLIQ process killed | `OverlayService` returns `START_STICKY`, so Android recreates it; `onCreate()` re-subscribes to both flows and gets the current values |
| Invalid input (0, empty, >9999, letters) | Blocked in the dialog; Save disabled |

---

## 8. Privacy

The limit is a single number in FLIQ's private SharedPreferences file. It's covered by `android:allowBackup="false"` (not copied to Google backups) and never leaves the phone.

---

## 9. Testing

1. Note today's count, e.g. 10.
2. Set the limit to 8: the dashboard shows *2 over your daily limit of 8* in red; in Instagram the counter is red and bigger; opening Instagram gives a limit alert.
3. Change to 50 and open Instagram: the counter is back to normal (it re-renders the moment the limit is saved, even while hidden).
4. Set it to count + 1 and watch one Reel: the counter turns red on that Reel.
5. Remove the limit: the dashboard line disappears and the counter stays dark.

Logcat (`tag:FLIQ_TRACKER`): `Overlay shows today's count: 10 (limit 8)` on every re-render, and `Limit alert sent: 10 of 8`.

---

## 10. Likely interview questions

**How does changing a setting in the app update a service that's already running?**
The service collects a `callbackFlow` wrapping a SharedPreferences change listener. Both share one SharedPreferences instance in the same process, so the write fires the listener, the flow emits, and `combine` re-renders.

**Why `combine` instead of reading the limit each time the count changes?**
The counter must also react when **only** the limit changes. `combine` gives one place that handles both inputs.

**Why Compose state in `AppSettings` as well as SharedPreferences?**
SharedPreferences persists; `mutableStateOf` makes Compose recompose. `updateDailyLimit()` updates both, so they can't drift.

**Why is reaching the limit treated as over it?**
The limit is an allowance. Once it's used up, the next Instagram open should already warn.

**Why not block Instagram at the limit?**
Product decision: FLIQ is about awareness. Blocking would also need a device-admin or accessibility "press back" hack, which is intrusive and fragile.

**What would you add?**
Weekday/weekend limits, separate limits per app once YouTube Shorts is supported, a minutes-based limit using UsageStatsManager, and dp-based sizing for the counter.
