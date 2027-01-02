# FLIQ session log: 1 Jan 2027

## Goal
Redesign the whole interface after feedback from our teacher, keep every feature, and let the weekly chart go back to earlier weeks.

## Done
- **Design idea:** a day is drawn as film wound on a spool. Everything is black, white or metal, so the two colours always mean something: yellow = ads, red = past the limit.
- **Spool** (`ui/components/Spool.kt`):
  - One ring per Reel, first of the day in the middle. The rim is the daily limit. On very heavy days one ring stands for several Reels.
  - With no limit set, a full spool is the busiest day of the week shown (at least 60 Reels).
  - Winds up when the app opens or the day changes. Flick it sideways and it spins, with vibration ticks, then settles upright.
  - The light follows the phone's tilt, using the gravity sensor (no permission needed).
  - The film is drawn once into its own layer and only rotated after that, so spinning does not redraw every ring.
- **Weekly chart** (`ui/dashboard/WeekStrips.kt`): bars are strips of film. Tapping a day puts it on the spool; "Back to today" returns.
- **Earlier weeks:** swipe the chart or use the arrows. Dates, total and average follow the week shown. `DashboardViewModel.week(back)` reads each week from the database only when it is needed. The arrows stay hidden until there is more than a week of data.
- **Daily limit** (`ui/dashboard/LimitSheet.kt`): the pop-up is now a sheet with a sliding ruler. Typing still works.
- **Settings:** slides up from the bottom instead of in from the left. The theme is picked from two small previews. Same switches and About pages as before.
- **Floating counter** (`CounterView.kt`): a black pill with a small spool that fills towards the limit. Still turns red and grows at the limit. Sizes are now in dp and sp. It no longer shows the word "FLIQ".
- **Shared parts:** `ui/components/Sheet.kt` (draggable sheet) and `Controls.kt` (buttons, switches, rows, icons) replace the Material cards, switches and dialog.
- **Fonts:** Gloock for big numbers and titles, Hanken Grotesk for the rest. Both are bundled and credited in `NOTICE` and on the Acknowledgements page.
- **App icon:** the Q in Fliq, drawn as a spool with a loose end of yellow film (`ic_launcher_foreground.xml`). Replaces the "Fq" letters. The notification icon and the one-colour themed icon use the same shape.
- **Launch screen** is black, so opening the app does not flash white.
- **Database:** `dailyCountsSince()` replaced by `reelsBetween()` and `firstDay()` in `ReelDao.kt`. The table is unchanged, so saved counts are kept.
- **Removed:** the "Understand your scrolling" line and the coloured Setup dots. The text and switches show the status instead.
- Reel detection (`ScrollDetectionService.kt`) was not changed.
- README and the three technical docs updated to match.

## Tested
- The app builds. Checks passed on simulated Android 9 and Android 15 screens: limit, switches, themes, picking days, earlier weeks and database counts.
- Runs on the S24. The full checklist below has not been gone through yet.

## Problem hit (and fix)
- **Build failed with "Unable to load class KSPLoader".** Gradle was most likely reusing a saved build plan from 28 November that pointed to files it had since cleared. Fix: close Android Studio, delete `.gradle/configuration-cache`, run again.

## How to test on the S24
1. Run from Android Studio without uninstalling the old app (uninstalling deletes the saved counts). Then toggle FLIQ off/on in Settings > Accessibility.
2. Dashboard: the spool winds up to today's count. Flick it: it spins and ticks. Tilt the phone: the light moves.
3. Swipe the chart right: earlier weeks appear. Tap a day, then "Back to today".
4. Set a limit just above today's count, then scroll past it in Instagram: the counter turns red and grows, and the extra rings on the spool are red.
5. Settings: switch theme, open each About page, press Back.
6. Counter switch off and detection switch off should behave as they did before.

## Known limits
- The limit is not saved per day, so earlier days are compared with today's limit.
- Debug logs still print usernames and captions to Logcat.

## Remaining
- [x] Run the redesign on the S24 and commit it
- [ ] Go through the S24 checklist above
- [ ] UsageStatsManager for Instagram screen time
- [ ] Per-app config refactor + YouTube Shorts
- [ ] Self-check warning if nothing is detected
- [ ] Test on teammates' phones (note Instagram version)
- [ ] Remove debug logs before final demo
