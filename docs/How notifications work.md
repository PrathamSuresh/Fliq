# How FLIQ notifications work

Technical reference for FLIQ's two notifications: the **limit alert** and the **daily summary**. It covers the Android APIs used, which files hold the code, how they connect, threading, and the design decisions behind them.

Related docs: `How the daily limit works.md`, `How reels are counted.md`.

---

## 1. The short version

| | Limit alert | Daily summary |
|---|---|---|
| When | Every time Instagram comes to the front while today's count is **at or over** the daily limit | Every day at **10 PM** |
| Triggered by | `ScrollDetectionService` noticing Instagram opened | An `AlarmManager` alarm firing a `BroadcastReceiver` |
| Code path | `setInstagramOpen()` -> `checkLimitOnOpen()` -> `FliqNotifications.showOverLimit()` | `DailySummaryScheduler` -> `DailySummaryReceiver.onReceive()` -> `FliqNotifications.showDailySummary()` |
| Channel | `limit_alerts`, importance HIGH (pops up over Instagram) | `daily_summary`, importance DEFAULT |
| Switch | Limit alerts | Daily summary |
| Example | *52 Reels today, 2 over your limit of 50.* | *34 Reels today (5 ads). 16 under your limit of 50.* |

Both are built and posted **on the phone**. There is no push server, no Firebase Cloud Messaging, and FLIQ has no internet permission.

---

## 2. Architecture

```
                         SETTINGS (SharedPreferences "fliq_settings")
                         notif_limit_alerts, notif_daily_summary, daily_limit
                                   ^                       ^
                    written by     |                       |  read at fire time
             SettingsPanel switches (AppSettings)          |
                                                           |
LIMIT ALERT                                                |
  Any app -> TYPE_WINDOW_STATE_CHANGED                     |
    ScrollDetectionService.updateForegroundApp()  (main thread)
      setInstagramOpen(true)  (only on a closed -> open change)
        checkLimitOnOpen()  -- limit > 0? alerts on? ----------+
          dbScope.launch  (DB thread)
            dao.countForDay(today).first()  >= limit ?
              FliqNotifications.showOverLimit(count, limit)
                                   |
DAILY SUMMARY                      |
  MainActivity.onCreate / ScrollDetectionService.onServiceConnected
    DailySummaryScheduler.schedule()  -> AlarmManager (next 10 PM)
                    ... 10 PM ...
  AlarmManager fires PendingIntent
    DailySummaryReceiver.onReceive()  -> goAsync()
      Dispatchers.IO: summary on? -> counts from Room
        FliqNotifications.showDailySummary(reels, ads, limit)
      DailySummaryScheduler.schedule()  (tomorrow)
                                   |
                                   v
              FliqNotifications.post()
                canPost()?  (permission + app notifications enabled)
                NotificationManagerCompat.notify(id, notification)
                                   |
                                   v
                     Android notification shade / pop-up
                     tap -> PendingIntent -> MainActivity
```

---

## 3. Files

| File | What's in it |
|---|---|
| `notifications/FliqNotifications.kt` | `object FliqNotifications`: `createChannels()`, `canPost()`, `showOverLimit()`, `showDailySummary()`, `openApp()` (tap action), `post()` |
| `notifications/DailySummary.kt` | `object DailySummaryScheduler` (`schedule()`, `SUMMARY_TIME`) and `class DailySummaryReceiver : BroadcastReceiver` |
| `ScrollDetectionService.kt` | `setInstagramOpen()`, `checkLimitOnOpen()`; creates channels and schedules the summary in `onServiceConnected()` |
| `MainActivity.kt` | Notification permission: `notificationPermission` launcher, first-launch request, `allowNotifications()`, `notificationsAllowed` state; also creates channels and schedules the summary |
| `data/settings/AppSettings.kt` | Switch storage: `dailySummary`, `limitAlerts`, `allNotifications`, `updateAllNotifications()`; static `isLimitAlertsOn()`, `isDailySummaryOn()`, `dailyLimit()` for code without an `AppSettings` instance |
| `ui/settings/SettingsPanel.kt` | The three switches, `withPermission()` wrapper, `BlockedRow` ("Notifications are blocked") |
| `ui/MainScreen.kt` | Passes `notificationsAllowed` / `onAllowNotifications` from the activity down to the settings sheet |
| `res/drawable/ic_notification.xml` | Status-bar icon: the Q from the app icon, scaled and turned with a `<group>` |
| `AndroidManifest.xml` | `POST_NOTIFICATIONS` permission; `<receiver android:name=".notifications.DailySummaryReceiver" android:exported="false" />` |

---

## 4. Building a notification (`FliqNotifications.kt`)

### 4.1 Channels

Since Android 8 (API 26) every notification must belong to a **channel**. The channel, not the app, decides sound, pop-up and importance, and the user can change each channel in phone Settings.

```kotlin
NotificationChannel("limit_alerts",  "Limit alerts",  NotificationManager.IMPORTANCE_HIGH)
NotificationChannel("daily_summary", "Daily summary", NotificationManager.IMPORTANCE_DEFAULT)
```

- **HIGH** importance gives a heads-up pop-up over the current app. That's the point of the limit alert: it appears on top of Instagram.
- `createChannels()` is called from `MainActivity.onCreate()` and `ScrollDetectionService.onServiceConnected()`. Creating an existing channel is a no-op, so calling it often is safe.
- **Once created, the app can't change a channel's importance.** Only the user can, or the app can delete the channel and create one with a new id. Worth knowing before tweaking.
- The `SDK_INT < O` guard is defensive only; `minSdk` is 26.

### 4.2 Builders

Both use `NotificationCompat.Builder` (from `androidx.core`):

| Call | Purpose |
|---|---|
| `setSmallIcon(R.drawable.ic_notification)` | Status-bar icon. Android uses only its alpha channel, so it must be a single-colour shape (the launcher icon would show as a white square) |
| `setContentTitle / setContentText` | Collapsed text |
| `setStyle(BigTextStyle().bigText(text))` | Expanded view shows the full sentence |
| `setPriority(PRIORITY_HIGH)` (alert only) | Ignored on API 26+ (the channel decides), kept for clarity |
| `setCategory(CATEGORY_REMINDER)` (alert only) | Lets the system treat it as a reminder (e.g. for Do Not Disturb rules) |
| `setContentIntent(openApp(context))` | Tap opens the dashboard |
| `setAutoCancel(true)` | Tapping dismisses it |

### 4.3 Fixed ids

`ID_LIMIT = 1001`, `ID_SUMMARY = 1002`. Posting with an id that's already showing **replaces** that notification instead of adding another one, so repeated limit alerts never stack up in the shade; the newest count replaces the old one and alerts again.

### 4.4 Tap action

```kotlin
PendingIntent.getActivity(
    context, 0,
    Intent(context, MainActivity::class.java)
        .addFlags(FLAG_ACTIVITY_NEW_TASK or FLAG_ACTIVITY_CLEAR_TOP),
    FLAG_UPDATE_CURRENT or FLAG_IMMUTABLE
)
```

- A `PendingIntent` is a token that lets the system launch FLIQ's activity on FLIQ's behalf later.
- `FLAG_IMMUTABLE` is required from Android 12 (API 31) for PendingIntents that don't need to be modified.
- `NEW_TASK` is needed when starting an activity from a non-activity context; `CLEAR_TOP` brings an existing dashboard to the front instead of stacking another copy.

### 4.5 Posting safely

```kotlin
fun canPost(context) =
    (SDK < 33 || POST_NOTIFICATIONS granted) &&
    NotificationManagerCompat.from(context).areNotificationsEnabled()
```

- On Android 13+ (API 33, "Tiramisu") posting needs the runtime permission `POST_NOTIFICATIONS`.
- `areNotificationsEnabled()` also catches the user switching FLIQ's notifications off in Settings, on any version.
- `post()` checks `canPost()`, then calls `notify()` inside `try/catch (SecurityException)`. `@SuppressLint("MissingPermission")` silences lint because the check is in `canPost()`, which lint can't follow.
- If blocked, it logs `Notification not shown: notifications are not allowed for FLIQ` and returns.
- Not checked: a single **channel** switched off by the user. Android then drops that notification silently, which is correct behaviour (the user chose it).

---

## 5. Limit alert in detail

### 5.1 Trigger

`ScrollDetectionService` receives `TYPE_WINDOW_STATE_CHANGED` events from **every** app (the accessibility config sets no `packageNames` filter). `updateForegroundApp()` decides whether Instagram is in front, ignoring the keyboard, the notification shade (`com.android.systemui`), system dialogs (`android`) and FLIQ's own counter window. Full table in `How reels are counted.md`, section 13.

```kotlin
private fun setInstagramOpen(open: Boolean) {
    if (InstagramState.isOpen.value == open) return   // only act on a change
    InstagramState.set(open)
    if (open) ensureCounterRunning()
    if (open && detectionEnabled) checkLimitOnOpen()
}
```

The early return is what makes it **once per open**: lots of window events arrive while Instagram is in use, but only the closed -> open transition passes.

### 5.2 The check

```kotlin
private fun checkLimitOnOpen() {
    val limit = AppSettings.dailyLimit(this)
    if (limit <= 0 || !AppSettings.isLimitAlertsOn(this)) return   // main thread, cheap

    dbScope.launch {                                               // DB thread
        val count = dao.countForDay(todayKey()).first()
        if (count >= limit) FliqNotifications.showOverLimit(this@ScrollDetectionService, count, limit)
    }
}
```

| Condition | Why |
|---|---|
| `limit > 0` | 0 means no limit |
| Limit alerts switch on | User's choice |
| `detectionEnabled` (checked in `setInstagramOpen`) | If detection is paused the count is frozen; nagging would be wrong |
| `count >= limit` | Reaching the limit counts as over it (product decision) |

- The settings reads are plain SharedPreferences lookups (an in-memory map after first load), fine on the main thread.
- The count is a database read, so it runs on `dbScope`, the service's single background thread (Room forbids main-thread queries).
- `countForDay()` returns a `Flow`; `.first()` runs the query once, takes the value and cancels, a one-shot read reusing the same DAO method the overlay observes.
- `notify()` is called from the background thread. `NotificationManager` is thread-safe; this is fine.

### 5.3 Behaviour to know

- **Every** open over the limit alerts, with no cooldown. Switching apps quickly and back gives another alert. Intended: it's meant to nag.
- It does **not** fire when the limit is crossed **during** a session; the counter turning red handles that moment (see `How the daily limit works.md`).
- Tapping the alert opens FLIQ, which counts as leaving Instagram; going back triggers the next one.
- Messages: at the limit, *You've reached your limit: 50 of 50 Reels today.*; over it, *52 Reels today, 2 over your limit of 50.*

---

## 6. Daily summary in detail

### 6.1 Scheduling (`DailySummaryScheduler.schedule()`)

```kotlin
val now  = ZonedDateTime.now()
var next = now.with(LocalTime.of(22, 0)).withSecond(0).withNano(0)
if (!next.isAfter(now.plusMinutes(1))) next = next.plusDays(1)

alarmManager.setAndAllowWhileIdle(RTC_WAKEUP, next.toInstant().toEpochMilli(), pendingIntent)
```

- **RTC_WAKEUP:** wall-clock time; wakes the CPU if the phone is asleep.
- **`setAndAllowWhileIdle`:** allowed to fire during **Doze** (deep idle), but it's **inexact**; Android may delay it, and in Doze an app gets at most one such alarm roughly every 9 minutes. In practice the summary can arrive a few minutes after 10 PM.
- **Why not an exact alarm:** `setExactAndAllowWhileIdle` needs `SCHEDULE_EXACT_ALARM`, which is denied by default for new installs from Android 14, or `USE_EXACT_ALARM`, which Play Store reserves for alarm-clock and calendar apps. A summary doesn't need second accuracy.
- **Why not WorkManager:** it would add a dependency, and its periodic work is designed for "roughly every N hours", not "at 10 PM". `AlarmManager` is the direct tool for a time of day.
- **The one-minute rule:** an inexact alarm can fire slightly *before* 10:00. Without the rule, rescheduling at 21:59:58 would pick "today 22:00" and fire twice.
- `ZonedDateTime` handles time zones and daylight-saving changes (not relevant in India, but correct elsewhere).

### 6.2 Why calling `schedule()` often is safe

```kotlin
PendingIntent.getBroadcast(context, 0, Intent(context, DailySummaryReceiver::class.java),
                           FLAG_UPDATE_CURRENT or FLAG_IMMUTABLE)
```

Same request code + an equal Intent = the **same** PendingIntent. `AlarmManager` keeps at most one alarm per PendingIntent, so each `schedule()` call **replaces** the previous alarm rather than adding one. It's idempotent.

### 6.3 When it is (re)scheduled

| Where | Why |
|---|---|
| `MainActivity.onCreate()` | Every app launch |
| `ScrollDetectionService.onServiceConnected()` | **Rebooting clears all alarms.** The accessibility service is restarted by the system after boot, so this re-arms the alarm without a `BOOT_COMPLETED` receiver or extra permission |
| `DailySummaryReceiver` after each run | Sets tomorrow's alarm (one-shot alarms, chained) |

Known gap: if FLIQ is **force-stopped** from Settings, Android cancels its alarms and won't deliver broadcasts until the app is opened again. That's an Android rule for stopped apps.

### 6.4 The receiver (`DailySummaryReceiver`)

```kotlin
override fun onReceive(context: Context, intent: Intent?) {
    val appContext = context.applicationContext
    val result = goAsync()
    CoroutineScope(Dispatchers.IO).launch {
        try {
            if (AppSettings.isDailySummaryOn(appContext)) {
                val reels = dao.countForDay(todayKey()).first()
                val ads   = dao.adCountForDay(todayKey()).first()
                FliqNotifications.showDailySummary(appContext, reels, ads, AppSettings.dailyLimit(appContext))
            }
            DailySummaryScheduler.schedule(appContext)
        } finally {
            result.finish()
        }
    }
}
```

- `onReceive()` runs on the main thread and the process may be killed as soon as it returns. `goAsync()` returns a `PendingResult` that keeps the broadcast alive until `finish()`. The work must finish within about 10 seconds; two COUNT queries take milliseconds.
- Database work on `Dispatchers.IO`. `finally` guarantees `finish()` even on an exception.
- The **switch is read at fire time**, not at schedule time. Turning the summary off just makes that evening's run skip the notification; the alarm keeps chaining, so turning it back on needs nothing else.
- `exported="false"`: no other app can send this broadcast. The alarm still reaches it because the PendingIntent was created by FLIQ itself.
- If FLIQ's process isn't running at 10 PM, Android starts it just to run the receiver. The singleton database is created on demand.

### 6.5 Message

`showDailySummary(reels, ads, limit)` builds the sentence:

- Reels: *No Reels today.* or *34 Reels today (5 ads).* (singular/plural handled, ads omitted when 0)
- Limit part if a limit is set: *16 under / Exactly at / 2 over your limit of 50.*

---

## 7. Permission flow (Android 13+)

`POST_NOTIFICATIONS` is a **runtime** permission. Implemented with the Activity Result API in `MainActivity`:

```kotlin
private val notificationPermission =
    registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notificationsAllowed = FliqNotifications.canPost(this)
        if (!granted && !shouldShowRequestPermissionRationale(POST_NOTIFICATIONS))
            notificationPopupBlocked = true
    }
```

- Registered as a property, because launchers must be registered before the activity is STARTED.
- **First launch:** in `onCreate()`, if `canPost()` is false and either switch is on, launch the request.
- **`allowNotifications()`** (Allow button, or turning a switch on): if the permission is missing and the pop-up isn't blocked, launch the request; otherwise open `Settings.ACTION_APP_NOTIFICATION_SETTINGS` for FLIQ.
- **Denied twice:** Android stops showing the pop-up. `shouldShowRequestPermissionRationale()` returns false both *before the first ask* and *after a permanent denial*, so it's only meaningful right after a denial, which is why it's checked inside the result callback.
- `notificationPopupBlocked` lives in memory only. After an app restart, the first Allow tap re-launches the request, which Android answers instantly with "denied", setting the flag; the next tap opens Settings. Acceptable trade-off for not storing extra state.
- `notificationsAllowed` is a Compose `mutableStateOf`, refreshed in `onResume()`, so returning from Settings immediately updates the UI.

### Settings sheet side (`SettingsPanel.kt`)

```kotlin
fun withPermission(update: (Boolean) -> Unit): (Boolean) -> Unit = { on ->
    update(on)
    if (on && !notificationsAllowed) onAllowNotifications()
}
```

Every switch is wrapped: turning one **on** saves the choice and asks for the permission if missing. `BlockedRow` (red "Notifications are blocked" + Allow) is shown while FLIQ wants to notify but Android won't let it.

---

## 8. The switches (`AppSettings.kt`)

| Key | Default | Meaning |
|---|---|---|
| `notif_limit_alerts` | true | Limit alerts |
| `notif_daily_summary` | true | Daily summary |
| *(none)* | | **All notifications** = `dailySummary && limitAlerts`; turning it on/off calls both setters |

- In the UI, `AppSettings` exposes each value as Compose state (`mutableStateOf`), so switches recompose instantly when changed.
- Services and the receiver can't hold that instance, so they use static helpers (`isLimitAlertsOn(context)`, etc.) that read the same `fliq_settings` file.
- Writes use `apply()` (asynchronous disk write, in-memory value updated immediately), so a value written by the UI is visible to a service in the same process right away.

---

## 9. Testing and debugging

**Manual test**
1. Run, allow notifications, re-enable FLIQ in Settings > Accessibility.
2. Set a daily limit below today's count.
3. Open Instagram: heads-up alert. Home, open again: alert again.
4. Limit alerts off: no alert.
5. Phone Settings > Apps > FLIQ > Notifications off: panel shows "Notifications are blocked"; Logcat shows `Notification not shown...`.
6. Summary: temporarily set `SUMMARY_TIME` in `DailySummary.kt` to a couple of minutes from now, run, wait (inexact: may be a few minutes late), then set it back to 22:00.

**Useful commands** (Android Studio terminal, phone connected)

```
adb shell dumpsys alarm | findstr fliq                  (Windows; use grep on Mac/Linux)
adb shell dumpsys notification | findstr fliq
```

The first shows FLIQ's pending alarm and when it will fire; the second lists FLIQ's channels and active notifications.

**Logcat** (`tag:FLIQ_TRACKER`): `Instagram opened`, `Limit alert sent: 52 of 50`, `Daily summary sent: 34 Reels`, `Notification not shown: ...`.

---

## 10. Likely interview questions

**Why local notifications instead of push?**
All data is on the phone and FLIQ has no internet permission. Nothing on a server knows the count, so there's nothing to push from.

**How does the limit alert know Instagram opened?**
The accessibility service gets `TYPE_WINDOW_STATE_CHANGED` from every app, filters out overlays like the keyboard and shade, and only acts on a closed-to-open change of a `StateFlow`.

**Why AlarmManager and not WorkManager or a Handler?**
A Handler dies with the process. WorkManager is for deferrable background work, not a wall-clock time. AlarmManager survives process death and can wake the device; inexact is fine for a summary and avoids the restricted exact-alarm permissions.

**What happens after a reboot?**
Alarms are cleared on reboot. The system restarts the accessibility service, whose `onServiceConnected()` reschedules. Opening the app also reschedules.

**Why `goAsync()` in the receiver?**
`onReceive()` runs on the main thread and the process can be killed right after it returns. `goAsync()` keeps it alive while the database is read on a background thread.

**Why are notification ids fixed?**
So a new alert replaces the previous one instead of piling up.

**What would you add?**
User-chosen summary time, a cooldown option for limit alerts, an alert at the moment the limit is crossed, and grouping/actions (e.g. "Pause for today") on the notification.
