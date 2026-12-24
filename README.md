# FLIQ

**Understand Your Scrolling. Compare Your Habits. Take Control.**

FLIQ is an Android application designed to help users become more aware of their short-form video consumption on platforms such as Instagram Reels and YouTube Shorts.

The app aims to provide a lightweight floating counter that tracks the number of Reels or Shorts consumed in real time, alongside screen-time analytics and personalised usage insights.

## Features

### Floating Consumption Counter
- Displays a small floating counter when a supported Reels or Shorts feed is detected.
- Updates as the user moves through videos.
- Maintains the cumulative count when the user scrolls backwards.
- Automatically appears and disappears based on feed activity.
- Supports separate Reels and Shorts counts.
- Designed to be minimal and unobtrusive.

### Usage Analytics
- Tracks application screen time.
- Provides daily and weekly consumption statistics.
- Displays application-wise usage breakdowns.
- Helps users understand their scrolling habits.

### Personal Dashboard
- Visualises usage patterns and consumption trends.
- Displays daily and weekly statistics.
- Provides insights into peak usage periods.

### Social Features
- User profiles and authentication.
- Friend connections and consumption comparisons.
- Leaderboards and population-level statistics.

### Weekly FLIQ Wrapped
- Personalised weekly consumption report.
- Highlights total screen time and estimated video consumption.
- Shows usage trends and comparisons.
- Generates shareable weekly summary cards.

## Technology Stack

| Component | Technology |
|---|---|
| IDE | Android Studio |
| Programming Language | Kotlin |
| UI Framework | Jetpack Compose |
| Architecture | MVVM |
| Local Database | Room |
| Cloud Database | Firebase Firestore |
| Authentication | Firebase Authentication |
| App Usage Tracking | UsageStatsManager |
| Feed Detection | AccessibilityService |
| Floating Overlay | Android WindowManager |
| Background Tasks | WorkManager |
| Version Control | Git and GitHub |

## How It Works

FLIQ combines Android usage-monitoring capabilities with accessibility-based interface observation to estimate short-form video consumption.

1. The application monitors supported application activity.
2. When a supported Reels or Shorts feed is detected, FLIQ activates its floating counter.
3. The counter updates as the user advances through videos.
4. Consumption records are stored locally.
5. Usage statistics are processed to generate dashboards and weekly insights.
6. Firebase supports user accounts and social comparison features.

> **Note:** Short-form video consumption is estimated using observable interface activity. Exact video-view events are not directly exposed through the supported Android APIs, so tracking accuracy will depend on implementation and platform changes.

## Project Structure

The application follows a modular architecture:

```
com.fliq.app/
│
├── data/
│   ├── local/
│   ├── remote/
│   └── repository/
│
├── tracking/
│   ├── accessibility/
│   ├── overlay/
│   └── usage/
│
├── ui/
│   ├── dashboard/
│   ├── friends/
│   ├── leaderboard/
│   ├── wrapped/
│   └── components/
│
├── navigation/
│
└── MainActivity.kt
```

## Development Setup

1. Install Android Studio.
2. Clone the repository:
   ```
   git clone https://github.com/PrathamSuresh/Fliq.git
   ```
3. Open the project in Android Studio.
4. Allow Gradle to synchronise.
5. Connect an Android device or configure an emulator.
6. Build and run the application.

## Development Status

Currently in development.

The Android project has been set up using Kotlin and Jetpack Compose. The floating overlay counter and automatic Instagram Reel detection are working and have been tested on a Samsung Galaxy S24. Persistent storage (Room), analytics, YouTube Shorts support and social features are planned for subsequent development stages.

## Platform

- Android
- Kotlin
- Jetpack Compose

## Repository

[GitHub - FLIQ](https://github.com/PrathamSuresh/Fliq)

## License

Copyright 2026 Pratham Suresh and FLIQ contributors.

FLIQ is licensed under the [Apache License 2.0](LICENSE). See [NOTICE](NOTICE) for attribution, including the Gloock font used in the icons.
