# How FLIQ notifications work

FLIQ sends two kinds of notification, both created on the phone. Nothing is sent from a server; FLIQ has no internet permission.

| Notification | When | Switch in the settings panel |
|---|---|---|
| Limit alert | Every time Instagram is opened while today's count is at or over the daily limit | Limit alerts |
| Daily summary | Every day at 10 PM | Daily summary |

**All notifications** is not a separate setting. It shows as on only when both switches are on, and flipping it turns both on or off together.

## Files

| File | What it does |
|---|---|
| `notifications/FliqNotifications.kt` | Creates the notification channels, builds both notifications, checks permission before posting |
| `notifications/DailySummary.kt` | `DailySummaryScheduler` (sets the 10 PM alarm) and `DailySummaryReceiver` (runs at 10 PM) |
| `ScrollDetectionService.kt` | `checkLimitOnOpen()`: sends the limit alert when Instagram opens |
| `data/settings/AppSettings.kt` | Saves the switches (`notif_daily_summary`, `notif_limit_alerts`) |
| `ui/settings/SettingsPanel.kt` | The switches and the "Notifications are blocked" row |
| `MainActivity.kt` | Asks for the notification permission |
| `res/drawable/ic_notification.xml` | The small "Fq" icon in the status bar |
| `AndroidManifest.xml` | `POST_NOTIFICATIONS` permission and the `DailySummaryReceiver` |

## Channels

Android groups notifications into channels, which the user can also control from phone Settings > Apps > FLIQ > Notifications.

| Channel id | Name | Importance | Why |
|---|---|---|---|
| `limit_alerts` | Limit alerts | High | Pops up on top of Instagram |
| `daily_summary` | Daily summary | Default | Normal notification, no pop-up |

Channels are created in `MainActivity.onCreate` and when the accessibility service connects. Creating them again is harmless.

Each notification type has a fixed id (1001 limit, 1002 summary), so a new one replaces the old one instead of stacking. Tapping either opens the FLIQ dashboard.

## Permission

Android 13 and newer need the `POST_NOTIFICATIONS` permission.

1. **First launch:** if either notification switch is on and permission is missing, FLIQ shows Android's permission pop-up.
2. **Turning a switch on** in the settings panel also asks again if permission is missing.
3. **Blocked:** if notifications are switched on in FLIQ but Android blocks them, the notifications card shows a red "Notifications are blocked" row with an **Allow** button.
4. **Denied twice:** Android stops showing the pop-up after two denials. From then on, Allow opens FLIQ's notification page in phone Settings instead.

`FliqNotifications.canPost()` checks both the permission and whether notifications are turned off for the app. If it returns false, the notification is skipped and Logcat shows `Notification not shown: notifications are not allowed for FLIQ`.

## Limit alert

```
Any app comes to the front
  -> ScrollDetectionService.updateForegroundApp()
  -> Instagram? setInstagramOpen(true)
  -> checkLimitOnOpen()
       limit set (> 0)?            no  -> stop
       Limit alerts switch on?     no  -> stop
       Reel detection on?          no  -> stop
       today's count >= limit?     no  -> stop
       -> FliqNotifications.showOverLimit(count, limit)
```

- "Opened" means Instagram came to the front from another app, the home screen, recents or the FLIQ dashboard. The keyboard, notification shade and FLIQ's own floating counter do not count as leaving, so they don't trigger a new alert.
- It fires **every** time Instagram is opened while over the limit. There is no cooldown.
- It does **not** fire at the moment you cross the limit while already in Instagram; the floating counter turning red covers that moment (see "How the daily limit works").
- Text:
  - at the limit: *You've reached your limit: 50 of 50 Reels today.*
  - over it: *52 Reels today, 2 over your limit of 50.*
- Logcat: `Limit alert sent: 52 of 50`

## Daily summary

- `DailySummaryScheduler.schedule()` sets an alarm for the next 10 PM. If it is already past 10 PM (or less than a minute away), it uses 10 PM tomorrow, so an alarm that fires a few seconds early can't fire twice.
- It uses `setAndAllowWhileIdle`, an **inexact** alarm. No special alarm permission is needed, but when the phone is idle it can arrive a few minutes late.
- The alarm is set again:
  - every time the FLIQ app is opened
  - when the accessibility service connects, which also happens after the phone restarts (restarting clears all alarms)
  - by the receiver itself after each summary, for the next day
- At 10 PM `DailySummaryReceiver` checks the Daily summary switch **at that moment**. If it's off, nothing is shown, but tomorrow's alarm is still set, so turning the switch back on works without anything else.
- Text examples:
  - *34 Reels today (5 ads). 16 under your limit of 50.*
  - *52 Reels today. 2 over your limit of 50.*
  - *No Reels today.* (plus the limit part if a limit is set)
- Logcat: `Daily summary sent: 34 Reels`
- If FLIQ is force-stopped from phone Settings, Android cancels its alarms until the app is opened again.

## Testing

1. Run, allow notifications when asked, turn FLIQ's service back on in Settings > Accessibility.
2. Set a daily limit just below today's count.
3. Open Instagram: the limit alert pops up. Go Home, open Instagram again: it pops up again.
4. Turn Limit alerts off: no alert when opening Instagram.
5. Deny the permission (Settings > Apps > FLIQ > Notifications off): the settings panel shows "Notifications are blocked".
6. Daily summary: leave it on and check at 10 PM. To test sooner, temporarily change `SUMMARY_TIME` in `DailySummary.kt` to a minute or two from now, run, and change it back afterwards.

## Not built yet / ideas

- Choosing the summary time in settings (fixed at 10 PM for now)
- A cooldown for limit alerts if they feel spammy
- An alert at the moment the limit is crossed
