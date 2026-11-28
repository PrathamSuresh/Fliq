# FLIQ session log: 28 Nov 2026

## Goal
Make the Reel count survive restarts (Room database) and fix missed counts.

## Done
- **GitHub connected to Claude** (Claude GitHub App installed on PrathamSuresh); Claude can pull `PrathamSuresh/Fliq` directly. Local Fliq folder also linked.
- **Room database added** (Room 2.8.4, KSP 2.3.6) in `data/local/`:
  - `ReelView.kt`: table `reel_views`, one row per counted Reel (day, SHA-256 fingerprint hash, is_ad, app, viewed_at). Unique index on (day, fingerprint_hash) blocks duplicates; null hash (backup / no-caption counts) always accepted.
  - `ReelDao.kt`: insert (IGNORE, returns -1 on duplicate), countForDay, adCountForDay, attachFingerprint (UPDATE OR IGNORE on a backup row), deleteById.
  - `FliqDatabase.kt`: singleton `fliq.db`.
- **ScrollDetectionService**: in-memory `seenToday` and manual day reset removed; counts go to the database on a single-thread dispatcher.
- **OverlayService**: shows today's count from a Room Flow; re-checks the date every 30 s so it resets at midnight on its own. "1 Reel" vs "N Reels".
- **Bug fixes:**
  - Tapping a Reel open did not count (no swipe event). Fix: throttled "landed" check on content/window changes (max ~1 per 700 ms), only when the ViewPager Reels viewer is on screen and the Reel has a caption.
  - Second Reel sometimes missed, counted when scrolling back. Cause: screen read at the instant of the swipe could still show the previous Reel. Fix: "settled" re-read 400 ms after each swipe.
  - **Double count when opening a Reel from the home feed.** Logs showed: opening fires a scroll event (e.g. index 16) while the screen is unreadable, so the index backup counted it; Instagram then hid the username for ~10 s, after which the landed check counted the same Reel again by fingerprint. Fix: the backup row is remembered (id, index, list generation); when the fingerprint becomes readable at the same position it is attached to that row (or the row is deleted if the fingerprint was already counted today). A stale read of the previous Reel (same fingerprint, different index) is never attached. Tested on S24: works.
- Debug logging added (`DEBUG swipe`, `DEBUG skip`, `DEBUG already counted`); remove or gate before release.
- Commits pushed: `d0f1bd3 Added room db for daily reel count;fix missed swipes`, `bdaca20 Add debugs and logs;Add reels doc` (includes `docs/How reels are counted.docx` and `docs/SESSION_LOG_2026-11-28.md`).
- Claude Doc "How Fliq Detects Reels" written (needs an update for the tap fix and settled re-check).

## Problems hit (and fixes)
- **Android Studio terminal would not open** (powershell failed to start). Fix: Settings > Tools > Terminal > Shell path = `cmd.exe`.
- **Build failed with "Cannot snapshot ... build\intermediates"**: OneDrive was uploading build files mid-build. Fix: pause OneDrive, Build > Clean Project, Run. Permanent fix pending: move Fliq out of OneDrive (e.g. `C:\Projects\Fliq`).
- **Emulator stuck on "Connecting"**: not needed; test on the S24 (Instagram required).
- **Commit failed "Permission denied" on the .docx**: Word had it open. Close Word before committing.

## Known limits
- A Reel with no caption opened by tapping is counted by position only (no fingerprint), so it could be counted again later the same day.

## Remaining
- [ ] Move project out of OneDrive
- [ ] Stats screen (today, ads, last 7 days) from the Room table (plan agreed in chat, waiting for OK)
- [ ] UsageStatsManager for Instagram screen time
- [ ] Per-app config refactor + YouTube Shorts
- [ ] Self-check warning if nothing is detected
- [ ] Test on teammates' phones (note Instagram version)
- [ ] Update the "How Fliq Detects Reels" doc
- [ ] Remove debug logs before final demo
