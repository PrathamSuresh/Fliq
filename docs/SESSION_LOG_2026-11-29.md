# FLIQ session log: 29 Nov 2026

## Goal
Make the floating counter appear only inside Instagram, polish the dashboard, and add a settings panel (theme, notifications, privacy).

## Done
- **Old OneDrive copy deleted.** The only copy of the project is now `C:\Users\prath\GitHub\Fliq`.
- **Floating counter shows only in Instagram** (commit `6fd3c7c`):
  - New `InstagramState.kt`: a shared on/off flag for "Instagram is on screen".
  - `ScrollDetectionService` watches window changes from every app. Instagram in front = open; any other app, the home screen, recents or FLIQ's dashboard = closed.
  - These do not count as leaving Instagram: the keyboard, the notification shade / volume panel (`com.android.systemui`), system dialogs (`android`), and FLIQ's own counter window.
  - `OverlayService` adds the counter when Instagram opens and removes it when you leave.
  - The detection service starts the counter itself the first time Instagram opens, so the "Show floating counter" button was removed.
- **Settings panel** (commits `ac7f79d`, `2a4b68e`):
  - Three-line menu button at the top right of the dashboard. The panel slides in from the right, covers about 78% of the screen width (300dp on the S24, never under 256dp or over 360dp), and dims the dashboard behind it. Back or tapping the dashboard slides it out.
  - Compose's drawer only opens from the left, so the drawer is laid out right-to-left and its contents switched back to left-to-right (`ui/MainScreen.kt`).
  - **Theme:** Dark mode (default, the original look: phone's dark colours on Android 12+) or Light mode (green and white: grey background, white cards, mint green Today card, brighter green bars/buttons/switches). Colours in `ui/theme/Color.kt`, schemes in `Theme.kt`. Status bar icons switch with the theme.
  - **In app notifications:** All notifications, Daily summary, Limit alerts switches. Saved only; notifications are not built yet.
  - **About:** Privacy policy, How FLIQ counts Reels, Acknowledgements. Each opens a full page that slides in from the right (`ui/settings/InfoPages.kt` holds the text, `InfoScreen.kt` shows it). Made by: PraVaShank Developers, MAD lab project, BMSCE.
  - **App version** at the bottom, read from `versionName` in `app/build.gradle.kts` (now 1.0).
  - Settings are saved with SharedPreferences in `data/settings/AppSettings.kt`.
- **Setup card switches:**
  - Before a phone permission is given, the row shows its Turn on / Allow button. After that, it shows a switch.
  - Reel detection switch pauses / resumes counting inside FLIQ (Accessibility stays granted).
  - Floating counter switch hides / shows the counter. Reels are still counted and shown on the dashboard when it is off.
  - Pausing detection also hides the counter (a frozen counter would be misleading).
  - Dot colours: red = no permission, green = on, grey = switched off.
- **Privacy:** checked that data stays on the phone. No internet permission; the database stores date, time, ad flag and a SHA-256 hash of username|caption only. Turned off Android cloud backup (`android:allowBackup="false"`) so the database is not copied to Google Drive.

## Problems hit (and fixes)
- **Counter appeared for a second, then vanished.** FLIQ's own counter window fired a window-change event, which was read as "left Instagram". Fix: from FLIQ's package, only `MainActivity` counts as leaving.
- **Logcat showed nothing.** Check the Logcat device dropdown shows the S24 and filter with `tag:FLIQ_TRACKER`; if still empty, wireless debugging dropped, use USB.

## How to test
1. Run, then toggle FLIQ's service off/on in Settings > Accessibility (needed after every Run).
2. Open Instagram: counter appears. Home / other app / recents: it disappears. Notification shade or keyboard: it stays.
3. Counter switch off: no counter in Instagram, but the Today number still goes up.
4. Detection switch off: Today number does not change.
5. Menu > Light mode / Dark mode; reopen the app and the choice is kept.
6. Settings > Display > Screen zoom (smallest and biggest) to check the panel on other screen sizes.

## Known limits
- Notification switches do nothing yet.
- Samsung extras (edge panel, etc.) were not tested; they may need adding to the "doesn't count as leaving" list.
- Dark mode uses the phone's own colours on Android 12+, so it can look slightly different on teammates' phones.
- Debug logs still print usernames and captions to Logcat, which does not match the privacy policy. Remove before the demo.

## Remaining
- [ ] Check the Gloock font credit (Duarte Pinto) on Google Fonts
- [ ] Build notifications (daily summary, limit alerts) and a daily Reel limit setting
- [ ] UsageStatsManager for Instagram screen time
- [ ] Per-app config refactor + YouTube Shorts
- [ ] Self-check warning if nothing is detected
- [ ] Test on teammates' phones (note Instagram version)
- [ ] Update the "How Fliq Detects Reels" doc
- [ ] Remove debug logs before final demo
