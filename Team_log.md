# FLIQ session log: 13 Nov 2026

## Goal
Make the Reel counter count automatically and correctly.

## Done
- **Fixed: counter stopped after reopening Reels.** Instagram restarts its index numbers for each list (Reels tab at 108, a Reel opened from Home at 0). The old `seenIndices` set treated them as already counted. Replaced it with current-index + furthest-index logic.
- **Dumped Instagram's screen labels** (`FLIQ_DUMP`) to find what can identify a Reel: `clips_author_username`, the caption, and ad markers (`Ad`, `Sponsored Reel`).
- **Built fingerprint counting:** `username|caption`. Each Reel counts once per day; back swipes and reopened Reels don't count again.
- **Added backups:** if the screen can't be read or a Reel has no caption, count by swipe direction instead.
- **Decided: count every Reel, even fast flicks.** Removed the 0.3 s delay; the screen is read immediately.
- **Ad detection:** ads logged with `[AD]`.
- **Config updated:** added `android:accessibilityFlags="flagDefault|flagReportViewIds"`.
- **Detection v1 locked** after testing on Samsung S24.
- Wrote the README.

## Problems hit (and fixes)
- **No logs after reinstall:** the accessibility service silently stops. Fix: toggle it off/on after every Run.
- **Logcat froze:** wireless debugging dropped. Fix: reconnect, or use USB.

## Remaining
- [ ] Commit the working code + README to Git
- [ ] **Next session: Room database:** save daily count + hashed fingerprints, survive restarts, reset overlay at midnight
- [ ] UsageStatsManager for Instagram screen time
- [ ] Stats screen
- [ ] Per-app config refactor + accept `ViewPager2`/`RecyclerView` triggers
- [ ] Self-check warning if nothing is detected
- [ ] Test on teammates' phones (note Instagram version)
