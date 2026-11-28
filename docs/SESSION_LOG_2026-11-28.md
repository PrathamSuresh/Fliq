# FLIQ session log: 28 Nov 2026

## Goal
Make the Reel count survive restarts (Room database) and fix missed counts.

## Done
- **GitHub connected to Claude** (Claude GitHub App installed on PrathamSuresh); Claude can pull `PrathamSuresh/Fliq` directly. Local Fliq folder also linked.
- **Room database added** (Room 2.8.4, KSP 2.3.6) in `data/local/`:
  - `ReelView.kt`: table `reel_views`, one row per counted Reel (day, SHA-256 fingerprint hash, is_ad, app, viewed_at). Unique index on (day, fingerprint_hash) blocks duplicates; null hash (backup / no-caption counts) always accepted.
  - `ReelDao.kt`: insert (IGNORE, returns -1 on duplicate), countForDay, adCountForDay.
  - `FliqDatabase.kt`: singleton `fliq.db`.
- **ScrollDetectionService**: in-memory `seenToday` and manual day reset removed; counts go to the database on a single-thread dispatcher.
- **OverlayService**: shows today's count from a Room Flow; re-checks the date every 30 s so it resets at midnight on its own. "1 Reel" vs "N Reels".
- **Bug fixes:**
  - Tapping a Reel open did not count (no swipe event). Fix: throttled "landed" check on content/window changes (max ~1 per 700 ms), only when the ViewPager Reels viewer is on screen and the Reel has a caption.
  - Second Reel sometimes missed, counted when scrolling back. Cause: screen read at the instant of the swipe could still show the previous Reel. Fix: "settled" re-read 400 ms after each swipe.
- Committed and pushed: `d0f1bd3 Added room db for daily reel count;fix missed swipes`.

## Problems hit (and fixes)
- **Android Studio terminal would not open** (powershell failed to start). Fix: Settings > Tools > Terminal > Shell path = `cmd.exe`.
- **Build failed with "Cannot snapshot ... build\intermediates"**: OneDrive was uploading build files mid-build. Fix: pause OneDrive, Build > Clean Project, Run. Permanent fix pending: move Fliq out of OneDrive (e.g. `C:\Projects\Fliq`).
- **Emulator stuck on "Connecting"**: not needed; test on the S24 (Instagram required).

## Known limits
- A Reel with no caption opened by tapping is not counted until a swipe.

## Remaining
- [ ] Move project out of OneDrive
- [ ] Stats screen (today, ads, last 7 days) from the Room table
- [ ] UsageStatsManager for Instagram screen time
- [ ] Per-app config refactor + YouTube Shorts
- [ ] Self-check warning if nothing is detected
- [ ] Test on teammates' phones (note Instagram version)
- [ ] Commit `docs/` (close Word first; skip the `~$` temp file)
