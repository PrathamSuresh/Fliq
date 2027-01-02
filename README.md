# FLIQ

**Understand your scrolling.**

FLIQ is an Android app that counts the Instagram Reels you watch. It shows a live counter on top of Instagram, a dashboard that draws your day as film on a spool, your history week by week, and reminders when you pass a daily limit you set. Everything stays on your phone: the app has no internet permission.

## Features

**Reel counting**
- Counts each Reel once per day, however fast you swipe past it.
- Going back to a Reel, or opening it again later that day, does not add to the count.
- Sponsored Reels are counted and shown separately.
- Counts survive app and phone restarts, and start again from 0 at midnight.

**Floating counter**
- Appears only while Instagram is on screen.
- Updates live as you scroll.
- A small spool on it fills as you approach your daily limit.
- Turns red and grows slightly once you reach the limit.

**Dashboard**
- Today drawn as film wound on a spool: one ring per Reel, ads in yellow, anything past your limit in red. Flick it and it spins; tilt the phone and the light moves.
- Today's total, split into ads and regular Reels.
- Strip chart of the last 7 days, with the total and daily average. Swipe back for earlier weeks. Tap a day to put it on the spool.
- Switches to pause counting or hide the counter.
- Optional daily Reel limit, set by sliding a ruler or typing.

**Notifications**
- Limit alert each time you open Instagram at or over your limit.
- Daily summary at about 10 PM.
- Each can be switched off separately.

**Settings**
- Dark and light themes.
- In-app privacy policy, an explanation of how counting works, and acknowledgements.

## How it works

1. `ScrollDetectionService`, an accessibility service, receives scroll and window events from Instagram.
2. When a new Reel appears, it reads the username and caption on screen and joins them into a fingerprint.
3. The fingerprint is hashed with SHA-256 and saved in a Room database. A unique index on day and hash rejects repeats, so each Reel counts once per day.
4. If the username or caption cannot be read, FLIQ falls back to the swipe position to decide whether the Reel is new.
5. The dashboard and floating counter observe the database through Kotlin Flows, so both update as soon as a Reel is saved.

Detailed write-ups:
- [How reels are counted](docs/How%20reels%20are%20counted.md)
- [How the daily limit works](docs/How%20the%20daily%20limit%20works.md)
- [How notifications work](docs/How%20notifications%20work.md)

## Tech stack

| Area | Technology |
|---|---|
| Language | Kotlin |
| UI | Jetpack Compose, custom components drawn on Canvas |
| Dashboard architecture | MVVM (ViewModel and StateFlow) |
| Database | Room (SQLite) |
| Settings storage | SharedPreferences |
| Async work | Kotlin Coroutines and Flow |
| Reel detection | AccessibilityService |
| Floating counter | WindowManager overlay |
| Daily summary | AlarmManager and BroadcastReceiver |
| Build | Gradle (Kotlin DSL), version catalog, KSP |

## Project structure

```
Fliq/
├── app/
│   ├── build.gradle.kts                    App module: SDK versions, dependencies
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml         Permissions, activity, services, receiver
│       │   ├── java/com/fliq/app/
│       │   │   ├── MainActivity.kt             Entry point, permission checks
│       │   │   ├── ScrollDetectionService.kt   Detects and counts Reels
│       │   │   ├── OverlayService.kt           Shows and hides the floating counter
│       │   │   ├── CounterView.kt              Draws the floating counter
│       │   │   ├── InstagramState.kt           Shared flag: is Instagram on screen
│       │   │   ├── data/
│       │   │   │   ├── local/
│       │   │   │   │   ├── FliqDatabase.kt     Room database
│       │   │   │   │   ├── ReelDao.kt          Queries
│       │   │   │   │   └── ReelView.kt         Table, date and hashing helpers
│       │   │   │   └── settings/
│       │   │   │       └── AppSettings.kt      Theme, switches, daily limit
│       │   │   ├── notifications/
│       │   │   │   ├── DailySummary.kt         10 PM alarm and receiver
│       │   │   │   └── FliqNotifications.kt    Channels and notifications
│       │   │   └── ui/
│       │   │       ├── MainScreen.kt           Dashboard with the settings and limit sheets
│       │   │       ├── components/
│       │   │       │   ├── Spool.kt                The spool: drawing, winding, flicking, tilt light
│       │   │       │   ├── Sheet.kt                Bottom sheet that can be dragged
│       │   │       │   └── Controls.kt             Buttons, switches, rows, icons
│       │   │       ├── dashboard/
│       │   │       │   ├── DashboardScreen.kt      Page layout and Setup section
│       │   │       │   ├── WeekStrips.kt           7-day chart
│       │   │       │   ├── LimitSheet.kt           Daily limit editor and ruler
│       │   │       │   └── DashboardViewModel.kt   Database rows to screen state
│       │   │       ├── settings/
│       │   │       │   ├── SettingsPanel.kt    Settings list
│       │   │       │   ├── InfoScreen.kt       Layout for the About pages
│       │   │       │   └── InfoPages.kt        Text for the About pages
│       │   │       └── theme/
│       │   │           ├── Color.kt
│       │   │           ├── Theme.kt
│       │   │           └── Type.kt
│       │   └── res/                        Fonts, icons, strings, themes, service config
│       ├── test/                           Unit tests (template only)
│       └── androidTest/                    Instrumented tests (template only)
├── docs/                                   Technical write-ups and session logs
├── gradle/
│   ├── libs.versions.toml                  Dependency versions
│   └── wrapper/                            Gradle wrapper
├── build.gradle.kts                        Root build file
├── settings.gradle.kts                     Modules and repositories
├── Team_log.md                             Early session log
├── LICENSE
├── NOTICE
└── README.md
```

## Getting started

**You need**
- A recent Android Studio that supports Android Gradle Plugin 9.4
- An Android 8.0 (API 26) or newer phone with Instagram installed

**Build and run**
1. Clone the repository:
   ```
   git clone https://github.com/PrathamSuresh/Fliq.git
   ```
2. Open the folder in Android Studio and let Gradle sync.
3. Connect the phone and press Run.

**Set up on the phone**
1. On the dashboard, tap **Turn on** beside Reel detection and enable FLIQ in Accessibility settings.
2. Tap **Allow** beside Floating counter and allow FLIQ to display over other apps.
3. Allow notifications if you want limit alerts and the daily summary.
4. Open Instagram and scroll through Reels.

**If something does not work**
- **Accessibility option is greyed out (Android 13 or newer):** open Settings > Apps > FLIQ, tap the menu, and choose Allow restricted settings.
- **Counting stops after reinstalling from Android Studio:** turn FLIQ off and on again in Accessibility settings.
- **Counting stops in the background:** set FLIQ's battery usage to unrestricted. Some manufacturers close background services aggressively.

## Privacy

- No internet permission, accounts, ads or analytics.
- For each Reel, the database stores the date and time, the app name, whether it was an ad, and a SHA-256 hash if the Reel could be identified. Usernames and captions are not saved in it.
- Android cloud backup is turned off for the app.
- The current version still prints usernames and captions to Android's debug log (Logcat). These debug lines will be removed before release.

## Limitations

- Instagram only. YouTube Shorts and Instagram Lite are not supported.
- Reel counting has been tested only on a Samsung Galaxy S24.
- FLIQ reads Instagram's screen layout, so an Instagram update can break detection.
- Counts are a close estimate. A Reel with no readable caption is counted by position, so it can be counted twice in a day.
- The daily limit is not saved per day, so earlier days are compared with your current limit.

## Planned

- YouTube Shorts support
- Instagram screen time
- A warning when detection stops working
- Testing on more phones

## About

Built as a Mobile Application Development lab project at B.M.S. College of Engineering, Bengaluru.

## License

Copyright 2026 Pratham Suresh and FLIQ contributors.

FLIQ is licensed under the [Apache License 2.0](LICENSE). See [NOTICE](NOTICE) for attribution, including the Gloock and Hanken Grotesk fonts.
