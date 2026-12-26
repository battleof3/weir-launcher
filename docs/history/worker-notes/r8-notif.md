# Round 8, worker notif (branch work/r8-notif)

Emulator slot A (5556), Android 14. Evidence in docs/screenshots/r10/notif/. Scripts: tools/r8_panel_stress.sh, tools/r8_a11y_repro.sh, tools/r8_nc.sh (notifier command helper).

| # | Item | What changed | Verified |
|---|------|--------------|----------|
| 1 | Crash "Called attach on a child which is not detached" when a post arrives with >= 2 entries open | Reproduced first (new post, 3 entries: crash, trace through RecyclerView.onMeasure -> dispatchLayoutStep2 -> layoutChunk, wrap_content list in the capped card). Cause: insert pre-layout (predictive animation + DefaultItemAnimator add animation) re-attaching a holder it still owned. Fix by construction: `supportsPredictiveItemAnimations() = false` and `itemAnimator = null` in NotificationPanel. | Emulator, scripted: 36 tries English gesture nav, 18 Hebrew (app language), 18 with 3-button nav = 72 tries, 0 crashes, launcher pid unchanged each try (logs stress-*.log). Mix: 2/3/4/5 entries, 0-2 swipe dismissals first, post right after open (wait 0), during open animation (0.15 s), 1.2 s later. Not covered: Hebrew as the system language (framework restart) |
| 2 | Panel entries lose a11y actions when a service starts after the panel was opened | Actions now live in the entry view's own `onInitializeAccessibilityNodeInfo`/`performAccessibilityAction`, no delegate (the list view only installs/wraps item delegates for views bound while a service is on). | Emulator with :a11yprobe: before fix 4/4 reps without Dismiss/Channel settings/Snooze (a11y-before-fix.log); after 10/10 reps with all three (a11y-after-fix.log), every second rep with a reopen. Panel opened with the row's own action (touch exploration is on). |
| 3 | Home hint returns | `NotifHint.doneAfter`: once on, done. Applied in SettingsStore.update and when Home sees the feature on. | Unit test (NotifTimeTest.hintNever...). Emulator: toggle on in settings, then toggle off -> no hint; old-data variant (on, hint flag false) + `cmd notification disallow_listener` -> no hint (hint-after-revoke-no-hint.png) |
| 4 | Times stale | RelativeTime.clock: best pattern for locale and 12/24 setting; Home refreshes rows (favorites, list) and panel on TIME_TICK, TIME_CHANGED, TIMEZONE_CHANGED, LOCALE_CHANGED and a TIME_12_24 observer; AppRowView.refreshTime, panel refreshTimes. App-list rows use the same path. | Unit tests (en-US 12/24, de, he patterns, relative kinds). Emulator: clock +3 h -> "1:57 AM", 24 h -> "01:57", back 12 h -> "1:57 AM"; "now" became "1m" after about 75 s (time-now-*.png). Note: the unit tests use the CLDR patterns as literals, getBestDateTimePattern itself is a framework call. |
| 5 | Indicator hard to see on light wallpaper | dark translucent disc + thin light ring + white symbol before commit; committed state unchanged | Emulator, light and dark areas (indicator-*.png) |
| 6 | Row cut 50 px before the edge | `RowRecyclerView`: vertical-only clip replaces clipToPadding for favorites and app list | Emulator: left and right drags in English and Hebrew (hebrew-drag-*.png) |
| 7a | Panel reopens scrolled | `scrollToPosition(0)` at every show | Emulator, 9 entries scrolled, reopen at top (panel-reopens-at-top.png) |
| 7b | Chevron swipe did nothing | A touch starting on the chevron also feeds the swipe; tap still opens | Emulator: swipe from chevron dismissed, tap opened panel |
| 8 | Regression | panel open/close, reply, dismiss, group3/progress/call/actions/mixed in 3-button nav; panel above dot button | Emulator (regress-*.png), English; Hebrew panel/stress run |

## Open points
- With item animations gone, an entry removal closes the gap at once (the swiped entry slid out first).
- Dark-wallpaper indicator was checked on the dark app-list area, not on a favorite row.
