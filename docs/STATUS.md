# Status

Round 15. Commit: (filled in by the lead). A home-screen launcher ("Weir", package `dev.cleanroom.launcher`) built from the
released specs: Android Views, minSdk 26, targetSdk 36; `gradle assembleDebug testDebugUnitTest lintDebug` is the full check
(use the installed `gradle`; the wrapper cannot fetch Gradle in the build environment). Every APK (app, notifier, a11yprobe,
samples) is signed with the committed debug keystore. The state below is the one reached at the end of round 14 (build 7863c2c)
plus the round 15 housekeeping (docs moved to `docs/history/`); round 15 task items are added by the lead.

## What the build does
- **Home:** favourites list (rows with icon and label), reached by a Home press; wallpaper legibility veil; status-bar icons stay white. With the defaults (top content "Nothing", height automatic) the favourites sit low: the last row's bottom edge at 90 % of the screen height (or just above the dot button's band), growing upward, with room above for heads-up notifications. A set height places them directly below the top area.
- **Top area:** nothing, clock (one-line time, date, locale and 12/24 h aware) or one widget; automatic or set height (slider in 1 dp steps, snap to the clock's full height within +-10 dp); changes animate when Home is back.
- **Letter strip:** drawn from saved letters on the edge chosen (right by default), optionally on both edges; scrubbing magnifies letters with a round indicator and haptic ticks; releasing opens the app list at that section; only the selected section is shown while scrubbing (setting). Fresh install: no strip until the apps are known, then a 220 ms fade-in.
- **App list:** alphabetical (or most-used first) with ICU transliteration and accent folding, `#` section, 24 dp gaps between sections, extra section (launcher settings + up to 10 newly installed apps), work-profile apps with badges and dimming when paused, options sheet (favourite, app info, uninstall), pull-down returns to Home.
- **Favourites:** add/remove from the list, search and sheet; reorder overlay; 14-day memory for unavailable apps; soft limit hint at 10.
- **Search:** opened by swipe down (or shade mode + swipe up), typing on a hardware keyboard or the search key; sections top to bottom: apps (typo-tolerant tiers), contacts (with call button), device settings (index from AOSP Settings android-14.0.0_r75), messages (optional, SMS can be compiled out), web (default browser or Google app), app-store row when no app matches.
- **Dot button:** corner button (52 dp) with tap, long-press, swipe and hold-for-menu gestures, each assignable to an app, shortcut or built-in action (app list, search, settings, camera, shade, quick settings, lock, flashlight, work-profile pause/resume); picker with letter strip and shortcuts; icon chooser; hide from the menu.
- **Notifications (optional, off by default):** previews on favourites and app-list rows, swipe right opens a panel, swipe left dismisses, group preview setting, actions and inline reply, snooze and channel settings on long press, keyguard-aware, listener health row; screen-reader actions on rows.
- **Settings:** single scrollable screen (Home and app list, Dot button, Notifications, Search), dark fixed style; size steps 0.90 to 1.50 (default 1.15).
- **Look and motion:** shared motion values (140/200/220/150 ms) scaled by the system animation scale (off = instant); Views follow the layout direction except the strip, the dot button and swipe directions; English (US/GB) and Hebrew strings for the times.
- **Accessibility:** modal panels hide what lies below them from screen readers; actions on rows and panel entries; spoken labels on the dot menu.
- **Tools:** `:samples` test APKs, debug `:notifier` and `:a11yprobe`, scripts in `tools/`, unit tests (about 293).

## Open or unverified items
| Item | Source | State | Notes |
|---|---|---|---|
| Haptic tick on arrival at the snap point | 007 §2 (U5) | not verifiable | the emulator cannot show haptics |
| Touch during the 130 ms strip fade-in | 007 §3 (U7) | not verifiable | not timeable with `input tap` |
| Restart keeps a snapped height | 007 (U3) | unverified | stored preference, not driven separately |
| Live change of the SYSTEM language | QA r10 FAIL | partly | per-app locale change verified (same pid, both directions); system language not scriptable on the image |
| Reorder overlap fix (row moving > 1.5 rows) | QA r10 visual 2 | unverified | code only, no drag driven in round 14 |
| Faint dismiss cross after a slowed panel close | QA r10 visual 3 | unverified | needs animator scale 10 and a Back at the right moment; fixed by reading code |
| Heads-up room on other system UIs and font scales | 007 §1 (U2) | unverified | emulator image only; QUESTIONS 9 |
| Expand chevron as its own accessibility node | QA r10 usability 3 | open by choice | QUESTIONS 10 |
| Cut name "Pull down" in the picker | QA r9 | not proven fixed | did not reproduce; guard added |
| Grey icons after pausing the work profile | QA r9 | not proven fixed | did not reproduce; guard added |
| Widget empty once in 12 runs | 004 T14 | not proven gone | not seen in 25 later runs; 3-button widget flow not run |
| Gesture-exclusion rectangles | 02, 05 | not verifiable | cannot be dumped on this image |
| 3-button navigation for notification panel parts, dot menu corner | 06, 05 | partly | image needs `qemu.hw.mainkeys=0` + framework restart for a bar; earlier rounds were code-read only |
| Halo size at normal speed | 05 criterion 24 | by design | menu covers the bright halo after 100-150 ms (answer 002 item 6) |
| Lock action end to end, work-credential unlock, no-flash device | 05 | unverified | real unlock and hardware variants not available |
| Screen-reader wording of search rows, mixed-script ellipsis, widget label | QA | unverified | code only |
| Work-profile paused/unpaused flows after later changes | 01 | partly | last full pass in round 8/13 |
| Android 8-9 (API 26-28) | 01 | unverified | no ICU transliteration there (non-Latin under `#`); `adjustResize` keyboard handling untested |
| Notification shade by reflection | 04 | by design | vendors may block it; a toast is shown |
| Unit tests for the strip geometry | 02 | open | placement and snap logic are tested; the strip's drawing geometry is not |
| Not built: swipe-down-to-close on search, extra store row with matches, suggested replies, picture thumbnails, custom dot text | specs | by choice | see DECISIONS |

## Latest measurements
Round 14 (cold start before = 92dbc49, after = 7863c2c; `tools/r14_cold.sh`, 7 favourites, 3 interleaved cycles of 5 runs per build, pooled median of 15, ms after Home press):

| | before | after |
|---|---|---|
| firstDraw | 444 | 441 |
| favsReveal | 619 | 614 |
| entriesLoaded | 795 | 683 |
| favourites in final look | 830 | 863 (inside the spread of 763-1089) |

APK size and PSS were not recorded in the round 14 report. Round 15 values (cold start before/after, APK size, PSS after Home settles): filled in by the lead.

## Evidence
Key screenshots are under `docs/screenshots/`, one folder per round (`r5` to `r14`, plus the earlier flat files and
`003/`, `004/`, `final/`, `fixes/`); round 14 proofs are in `docs/screenshots/r14/`. Older status reports, the full
decision log, answered questions and worker notes are in `docs/history/` (see its README; recordings and frame dumps were
removed from the tree in round 15 and remain in git history).
