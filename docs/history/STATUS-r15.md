# Status

Round 15 (task 005, QA round 10 part 4). Commit: see `git log -1` (this file is updated in the round's last commit; the APKs in
`app/build/outputs` are built from it). A home-screen launcher ("Weir", package `dev.cleanroom.launcher`) built from the
released specs: Android Views, minSdk 26, targetSdk 36. `gradle assembleDebug assembleRelease testDebugUnitTest lintDebug` is
the full check (use the installed `gradle`; the wrapper cannot fetch Gradle in the build environment). Every APK (app,
notifier, a11yprobe, samples) is signed with the committed debug keystore. Building: `docs/BUILDING.md`.

## What the build does
- **Home:** favourites list (rows with icon and label), reached by a Home press; wallpaper legibility veil; status-bar icons stay white. With the defaults (top content "Nothing", height automatic) the favourites sit low: the last row's bottom edge at 90 % of the screen height (or just above the dot button's band), growing upward, with room above for heads-up notifications. A set height places them directly below the top area.
- **Top area:** nothing, clock and date, clock + date + agenda (next 3 events), or one widget. The clock has padding on all sides that grows with the size step. Weather (optional) sits beside the time, or after the date or on its own line when the time would otherwise shrink. Automatic or set height (slider in 1 dp steps, snap to the content's full height within +-10 dp); at a smaller set height agenda rows drop out first, then the clock shrinks; changes animate when Home is back.
- **Weather (off by default):** temperature and condition symbol from Open-Meteo (MET Norway as fallback) for a named place or the coarse device location (rounded to 0.1°). At most one refresh per 30 min, only with Home in front and the screen on. Data is faded after 1 h and hidden after 6 h; the unit is automatic, °C or °F. A tap opens a card with the source and update time. These are the only network requests the app makes, and none while weather is off.
- **Agenda:** built-in agenda sheet (dot-button action "Open agenda", or a tap on the top area's events) over Home or the app list, grouped by day, from the calendar provider kept ready in memory; range and calendars-shown settings; tap opens the event in the calendar app.
- **Letter strip:** drawn from saved letters on the edge chosen (right by default), optionally on both edges; scrubbing magnifies letters with a round indicator and haptic ticks; releasing opens the app list at that section; only the selected section is shown while scrubbing (setting). Fresh install: no strip until the apps are known, then a 220 ms fade-in.
- **App list:** alphabetical (or most-used first) with ICU transliteration and accent folding, `#` section, 24 dp gaps between sections, extra section (launcher settings + up to 10 newly installed apps), work-profile apps with badges and dimming when paused, options sheet (favourite, app info, uninstall), pull-down returns to Home.
- **Favourites:** add/remove from the list, search and sheet; reorder overlay; 14-day memory for unavailable apps; soft limit hint at 10.
- **Search:** opened by swipe down (or shade mode + swipe up), typing on a hardware keyboard or the search key; sections top to bottom: apps (typo-tolerant tiers), contacts (with call button), device settings (index from AOSP Settings android-14.0.0_r75), messages (optional, SMS can be compiled out), web (default browser or Google app), app-store row when no app matches.
- **Dot button:** corner button (52 dp) with tap, long-press, swipe and hold-for-menu gestures, each assignable to an app, shortcut or built-in action (app list, search, agenda, settings, camera, shade, quick settings, lock, flashlight, work-profile pause/resume); picker with letter strip and shortcuts; icon chooser; hide from the menu.
- **Notifications (optional, off by default):** previews on favourites and app-list rows, swipe right opens a panel, swipe left dismisses, group preview setting, actions and inline reply, snooze and channel settings on long press, keyguard-aware, listener health row; screen-reader actions on rows.
- **Settings:** single scrollable screen (Home and app list, Weather and agenda, Dot button, Notifications, Search), dark fixed style; size steps 0.90 to 1.50 (default 1.15).
- **Look and motion:** shared motion values (140/200/220/150 ms) scaled by the system animation scale (off = instant); Views follow the layout direction except the strip, the dot button and swipe directions; English (US/GB) and complete Hebrew strings.
- **Accessibility:** modal panels hide what lies below them from screen readers; actions on rows and panel entries; spoken labels on the dot menu.
- **Tools:** `:samples` test APKs, debug `:notifier` (also a test calendar) and `:a11yprobe`, the weather stand-in and the traffic observer, scripts in `tools/`, unit tests.

## This round's items
Evidence: `docs/screenshots/005/lead/`, `005/weather/`, `005/agenda/`. Emulator: Android 14, 1080x2400, 400 dpi.

| Item | State | Evidence / notes |
|---|---|---|
| QA r10 p4 FAIL: number picker stays over Home | fixed, 10 of 10 | `lead/qa-fail-number-picker-then-home.png`; picker shown, Home: plain Home, no "Choose a number" in the window dump (3-button overlay on; key event Home) |
| QA obs. 1: query lost after settings from search's menu | fixed, 3 of 3 | old build lost it (1 of 1), new build keeps "alice"; Home from settings still gives plain Home |
| QA obs. 2: adaptive brightness offered without the feature | fixed | `lead/qa-obs2-no-adaptive-brightness.png` |
| QA obs. 3: English UI under Hebrew | fixed | `lead/qa-obs3-hebrew-search.png`, `lead/qa-obs3-hebrew-settings.png`; checked through the app language (see open items) |
| 005 T1 clock padding | pass | `lead/t1-clock-padding-before-after.png`: time start 190 px before at every step; 246 px (Default), 300 px (Largest) after. Bottom padding 8 dp → 24 dp × step factor (code; with automatic height the gap below the date is the padding) |
| 005 T2 no traffic with weather off | pass | traffic tool over 11 min of scripted use: packets=0, remotes=[] |
| 005 T3 place search, first forecast | pass | `weather/t3-*.png`; stand-in log: search sends only name/count/language/format; forecast to the primary with the coordinates, no identifiers |
| 005 T4 tap | pass | `weather/t4-weather-card.png`; stand-in log unchanged by the tap |
| 005 T5 fallback, faded, hidden | pass | `weather/t5-*.png` (debug durations 60/30/90 s) |
| 005 T6 device location | pass (mock provider) | request `latitude=52.5&longitude=13.4`; no background location permission; real location sources not verifiable here |
| 005 T7 refresh limit | pass | 60 s interval: 4 attempts in ~5 min of repeated Home; screen off 240 s: 0; 30 min floor unit-tested |
| 005 T8 units, RTL | pass | `weather/t8-*.png`: en-US °F, de-DE °C, override without restart, de-DE with the Fahrenheit regional preference, Hebrew "-3°" |
| 005 T9 weather off | pass | `files/weather.json` deleted; no packets afterwards |
| 005 T10 agenda action, permission once | pass | `agenda/t10-*.png`; no other activity resumed |
| 005 T11 sheet never empty from cold start | pass (sampled) | `agenda/t11-sheet-over-app-list.png`; a screencap series at ~2 fps from a cold start (kept out of the tree as a frame dump) showed only plain Home or the sheet with its events, never an empty sheet; screenrecord disturbed the gesture on this emulator; the code fills the sheet before showing it |
| 005 T12 open event, live changes | pass | `agenda/t12-*.png` (test helper as calendar app) |
| 005 T13 range, calendars shown | pass | `agenda/t13-*.png` |
| 005 T14 top area agenda, height, snap | pass | `agenda/t14-*.png`, `lead/t14-t17-clock-weather-agenda-sizes-he.png` (with weather) |
| 005 T15 permission refused | pass | `agenda/t15-*.png` |
| 005 T16 Home with the sheet open | pass | `agenda/t16-sheet-home-home.png` |
| 005 T17 RTL, 3-button, animations off, sizes | pass with limits | `agenda/t17-*.png`, `weather/t17-*.png`, `lead/t14-t17-*.png`; Hebrew through the app language; 3-button bar visible only after `qemu.hw.mainkeys=0` + framework restart |

## Open or unverified items
| Item | Source | State | Notes |
|---|---|---|---|
| Real weather services (answers, terms in practice, rate) | 005 B3 | not verifiable here | no internet in the sandbox; stand-in only. Terms recorded from general knowledge (QUESTIONS 2) |
| Project address in the User-Agent | 005 B3 | open | placeholder `https://example.org/weir` (QUESTIONS 1) |
| Real device location | 005 T6 | not verifiable here | emulator location sources give a coarse app nothing; tested with a mock network provider |
| Live change of the SYSTEM language | QA r10 FAIL, 005 T8/T17 | partly | this image's system language cannot be switched from the shell (no `set-system-locales`; `system_locales` reverts); Hebrew checked through the per-app language, which uses the same resources |
| T11 at full frame rate | 005 T11 | partly | `screenrecord` changed the gesture outcome on this emulator; screencap series at ~2 fps |
| Work-profile calendars | 005 C3 | left out | needs cross-profile calendar access from the profile owner; the emulator's work profile has none (DECISIONS) |
| Hebrew wording | obs. 3 | unreviewed | written by the team; a native speaker's review is advisable (QUESTIONS 5) |
| Weather refresh limit over hours | 005 T7 | partly | shortened interval only (one 5-min run, one 4-min screen-off run); the 30-min floor is unit-tested |
| Haptic tick on arrival at the snap point | 007 §2 (U5) | not verifiable | the emulator cannot show haptics |
| Touch during the 130 ms strip fade-in | 007 §3 (U7) | not verifiable | not timeable with `input tap` |
| Restart keeps a snapped height | 007 (U3) | unverified | stored preference, not driven separately |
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

## Latest measurements (round 15)
Emulator `phone` (read-only instance), 7 favourites, weather and agenda off (defaults). Before = 718b5b4 (round 14 final),
after = this round. `tools/r14_cold.sh`, interleaved, ms after the Home press, pooled medians.

Final round (after = the final code with the debug knobs read off the main thread), 3 cycles x 5 runs per build:

| | before | after |
|---|---|---|
| firstDraw | 430 | 428 |
| favsReveal | 596 | 594 |
| stripDrawn | 618 | 609 |
| favourites in final look (per cycle) | 775 / 759 / 811 | 734 / 799 / 779 |
| entriesLoaded (full app list, off screen) | 668 (slow mode in 7 of 15 runs) | 630 (slow mode in 5 of 15) |

The full app list arrives either at ~0.63 s or at ~1.33 s in both builds (a race with the transliterator's warm-up thread on
this emulator). An earlier measurement of the round's build (25 runs per build) showed the slow mode in 15 of 25 runs against 8
of 25; that build read the debug knobs' prefs file on the main thread at start, which was then moved to a spare thread. Visible
start-up (first draw, favourites, strip) was equal in every batch.

- **Memory (TOTAL PSS 15 s after Home, 3 interleaved samples each):** before 181.9 / 193.1 / 198.2 MB, after 181.0 / 198.4 / 185.5 MB; median 193.1 → 185.5 MB, within the run-to-run spread.
- **APK size:** debug 3,691,970 → 3,861,451 bytes (+169 KB: weather and agenda code, Hebrew strings, symbols; clean builds of both); release 2,863,934 bytes (no earlier release figure recorded). Debug builds made incrementally carry unused space in the zip (up to +0.5 MB); compare clean builds only.

## Evidence
Key screenshots are under `docs/screenshots/`, one folder per round (`005/` for this round; `r5` to `r14`, plus the earlier
flat files and `003/`, `004/`, `final/`, `fixes/`). Older status reports, the full decision log, answered questions and worker
notes are in `docs/history/` (recordings and frame dumps were removed from the tree in round 15 and remain in git history).
