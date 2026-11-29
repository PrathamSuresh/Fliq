# How the FLIQ daily limit works

The user can set how many Reels they want to watch per day. Once today's count **reaches** the limit, FLIQ makes it obvious, without blocking Instagram.

Reaching the limit counts as over it: with a limit of 50, the 50th Reel turns the counter red.

## Where to set it

Dashboard > Setup card > **Daily limit** (under Floating counter).

- **Set** (or **Change** once a limit exists) opens a dialog with a number box.
- Accepts 1 to 9999. Digits only; Save is greyed out until the number is valid.
- **Remove limit** (only shown when a limit is set) sets it back to no limit.
- The row text shows the current limit, or "No limit set."

## What happens at the limit

| Where | Under the limit | At or over the limit |
|---|---|---|
| Floating counter | Small dark pill, `FLIQ \| 12 Reels`, text 14sp | Red pill, a little bigger: text 17sp, more padding, rounder corners. Same text |
| Today card (dashboard) | *38 left of your daily limit of 50* | *Daily limit of 50 reached* or *4 over your daily limit of 50*, in red |
| Notifications | none | Limit alert every time Instagram is opened (if the Limit alerts switch is on). See "How notifications work" |
| Daily summary (10 PM) | *... 16 under your limit of 50.* | *... 2 over your limit of 50.* |

With no limit set, none of this appears and the counter always stays dark.

The limit never stops counting and never blocks Instagram. It is a nudge, not a lock.

## Files

| File | What it does |
|---|---|
| `data/settings/AppSettings.kt` | Saves the limit (`daily_limit`, an Int; 0 = no limit). `updateDailyLimit()`, `dailyLimit(context)`, and `dailyLimitFlow(context)` which emits the limit now and every time it changes |
| `ui/dashboard/DashboardScreen.kt` | `LimitRow`, `LimitDialog`, and the limit line in `TodayCard` |
| `OverlayService.kt` | `render(count, limit)`: switches the counter between normal and red |
| `ScrollDetectionService.kt` | `checkLimitOnOpen()`: the limit alert when Instagram opens |

## How the counter updates live

`OverlayService` combines two streams and redraws the counter whenever either changes:

```
today's count (Room database, switches to the new day at midnight)
        +
daily limit (dailyLimitFlow, from SharedPreferences)
        -> render(count, limit)
             overLimit = limit > 0 && count >= limit
             red + bigger if overLimit, normal otherwise
```

So:

- The counter turns red the moment the Reel that reaches the limit is counted, even mid-scroll.
- Changing or removing the limit in FLIQ updates the counter straight away, with no restart.
- At midnight the count goes back to 0, so the counter goes back to normal.

The overlay window is `WRAP_CONTENT`, so it grows and shrinks with the text size by itself.

## Interaction with the Setup switches

- **Floating counter off:** no counter, so no red counter. The Today card and the limit alert still work.
- **Reel detection paused:** nothing is counted, the counter is hidden, and no limit alerts are sent.

## Privacy

The limit is stored only on the phone, in FLIQ's private settings file, like the other settings. It is not included in Google backups (`allowBackup="false"`).

## Testing

1. Note today's count on the dashboard, for example 10.
2. Set the limit to 8. The Today card shows *2 over your daily limit of 8* in red.
3. Open Instagram: the counter is red and slightly bigger.
4. Change the limit to 50 (or remove it): the counter goes back to normal immediately.
5. Set it to one more than today's count, watch one more Reel: the counter turns red on that Reel.

## Ideas for later

- Different limits for weekdays and weekends
- Separate limits for Instagram and YouTube Shorts once Shorts are supported
- A "minutes" limit once screen time (UsageStatsManager) is added
