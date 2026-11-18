# Status

Round 16 (fix round: answer 008, QA r12 and r11). Commit: see `git log -1` (this file is updated in the round's last commit; the APKs in
`app/build/outputs` are built from it). A home-screen launcher ("Weir", package `dev.cleanroom.launcher`) built from the
released specs: Android Views, minSdk 26, targetSdk 36. `gradle assembleDebug assembleRelease testDebugUnitTest lintDebug` is
the full check (use the installed `gradle`; the wrapper cannot fetch Gradle in the build environment). Every APK (app,
notifier, a11yprobe, samples) is signed with the committed debug keystore. Building: `docs/BUILDING.md`.

## What the build does
- **Home:** favourites list (rows with icon and label), reached by a Home press; wallpaper legibility veil; status-bar icons stay white. With the defaults (top content "Nothing", height automatic) the favourites sit low: the last row's bottom edge at 90 % of the screen height (or just above the dot button's band), growing upward, with room above for heads-up notifications. A set height places them directly below the top area.
- **Top area:** nothing, clock and date, clock + date + agenda (next 3 events), or one widget. The clock has padding on all sides that grows with the size step. Weather (optional) sits beside the time, or after the date or on its own line; it never shrinks the time. Automatic or set height (slider in 1 dp steps, snap to the content's full height within +-10 dp); at a smaller set height agenda rows drop out first, then the clock shrinks; changes animate when Home is back.
- **Weather (off by default):** temperature and condition symbol from Open-Meteo (MET Norway as fallback) for a named place or the coarse device location (rounded to 0.1°). At most one refresh per 30 min, only with Home in front and the screen on. Data is faded after 1 h and hidden after 6 h; the unit is automatic, °C or °F. A tap opens a card with the place, the update time and the source's credit as a link; settings link to both sources and the CC BY 4.0 text. Without a build-time `projectUrl` the real MET Norway fallback is never contacted. These are the only network requests the app makes, and none while weather is off.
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
Evidence: `docs/screenshots/r16/` (moved from 006/ in round 17). Emulator: Android 14, 1080x2400, 400 dpi, `tools/r16_setup.sh`, `r16_dump.sh`, `r16_tap.sh`.

| Item | State | Evidence / notes |
|---|---|---|
| W1 no request to the real fallback without `projectUrl` | pass | debug build, real endpoints, offline: log "met.no unavailable: no project address set at build time", no MET request; unit test `FallbackGateTest` |
| W2 User-Agent carries `-PprojectUrl` | pass | stand-in log: primary and fallback requests both `Weir/0.1.0 (open-source launcher; https://example.com/weir-test)` |
| W3 credit links, no request | pass | `w3-weather-card-credit-link.png`; tap opened the browser (Chrome first-run); stand-in log 0 lines; settings rows Open-Meteo, MET Norway, License (CC BY 4.0) |
| W4 no refresh while away | pass | refresh 30 s: 80 s in the Settings app, 0 requests; Home again: 1; a 5 s away-and-back: 0 more |
| QA r12 T1 space under the date at steps 0/1 | changed, not re-measured at every step | bottom padding 24 → 36 dp (x step factor): +12 dp over the earlier value, so about 14 dp (35 px) instead of 1 px more at step 0 than 845b127; not remeasured over the 5 steps |
| QA r12 time shrinks beside weather (steps 0, 1) | fixed | before: time view 652 → 474 px at step 0 and 630 → 432 at step 1 (12 h clock); after: 652 / 630 with the weather on the date line (`time-full-size-with-weather-step1.png`); DECISIONS and build agree |
| QA r12 T14 snap with weather on | fixed | height dialog on Automatic reads 301 dp (settings measures at Home's width); set to that, all 3 events and the weather line show |
| QA r12 T11 swipe up 1.0-1.7 s after a cold start opens "Action for tap" | fixed | old build a586a94: picker in 8 of 12 (1.0 s and 1.4 s); this build: sheet in 20 of 20 (10 at 1.0 s, 4 at 1.4 s, 6 at 2.0 s), picker 0; cause: release delivered without the moves, now judged by the release point |
| QA r12 visual 1 dot menu shows `open_agenda` | fixed | `menu-he-gaps-agenda-label.png` ("פתיחת היומן") |
| QA r12 visual 2 sheet header after a language change | fixed | English → Hebrew → English with the sheet re-opened: title and control follow each time |
| QA r12 visual 3 orphan day header at the sheet's end | fixed (gesture navigation) | the viewport ends above a header whose event is out of view; 3-button navigation not driven this round |
| QA r11 F1 second edge's band | fixed | left-edge taps at x 40: y 2240, 2300, 2340 open the app list (y 2200-2340 did nothing before); `f1-left-edge-tap-y2240-opens-list.png` |
| QA r11 visual 1 picker labels after RTL → LTR | changed, not seen again | adapter rebuilt when the direction changed; not reproduced either way |
| QA r11 visual 2 menu rows without gap in RTL | fixed | `menu-he-gaps-agenda-label.png` |
| QA r11 visual 3 picker indicator over the icon in RTL | changed, not re-driven | rows get 40 dp more room on the side they begin at; screenshot not taken |
| QA r11 usability: stale names after a live language change | changed, partly checked | resolver cache and saved faces keyed by locale; the dot menu showed Hebrew names after the per-app language change |
| QA r11 row empty during a dismissal | not changed | observation, no released text sets the motion |
| QA r12 usability 1: permission granted by `pm grant` with Home in front | not changed | the top area updates when the sheet is opened; the in-app Allow path updates at once |

Hebrew: menu and sheet checked through the per-app language (`cmd locale set-app-locales`); system language and 3-button
navigation were not driven this round (the image's system language cannot be switched from the shell; no navigation bar).
Animations off was not re-run: none of the changes touch motion.

## Open or unverified items
| Item | Source | State | Notes |
|---|---|---|---|
| Real weather services (answers, terms in practice, rate) | 005 B3 | not verifiable here | no internet in the sandbox; stand-in only. Terms checked by the spec team on 2026-11-17 (answer 008) |
| Project address in the User-Agent | 005 B3, answer 008 | by owner | supplied at build time (`-PprojectUrl`); placeholder disables the real MET Norway fallback |
| Real device location | 005 T6 | not verifiable here | emulator location sources give a coarse app nothing; tested with a mock network provider |
| Live change of the SYSTEM language | QA r10 FAIL, 005 T8/T17 | partly | this image's system language cannot be switched from the shell (no `set-system-locales`; `system_locales` reverts); Hebrew checked through the per-app language, which uses the same resources |
| T11 at full frame rate | 005 T11 | partly | `screenrecord` changed the gesture outcome on this emulator; screencap series at ~2 fps |
| Work-profile calendars | 005 C3 | left out | needs cross-profile calendar access from the profile owner; the emulator's work profile has none (DECISIONS) |
| Hebrew wording | obs. 3 | unreviewed | written by the team; a native speaker's review is advisable (QUESTIONS 3) |
| Weather refresh limit over hours | 005 T7 | partly | shortened interval only (one 5-min run, one 4-min screen-off run); the 30-min floor is unit-tested |
| Haptic tick on arrival at the snap point | 007 §2 (U5) | not verifiable | the emulator cannot show haptics |
| Touch during the 130 ms strip fade-in | 007 §3 (U7) | not verifiable | not timeable with `input tap` |
| Restart keeps a snapped height | 007 (U3) | unverified | stored preference, not driven separately |
| Reorder overlap fix (row moving > 1.5 rows) | QA r10 visual 2 | unverified | code only, no drag driven in round 14 |
| Faint dismiss cross after a slowed panel close | QA r10 visual 3 | unverified | needs animator scale 10 and a Back at the right moment; fixed by reading code |
| Heads-up room on other system UIs and font scales | 007 §1 (U2) | unverified | emulator image only; DECISIONS |
| Expand chevron as its own accessibility node | QA r10 usability 3 | open by choice | QUESTIONS 4 |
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

## Latest measurements (round 16)
Emulator `phone`, 5 favourites, weather and agenda off. Before = a586a94, after = this round. `tools/r14_cold.sh`, interleaved
(2 cycles x 5 runs per build), pooled medians, ms after the Home press:

| | before | after |
|---|---|---|
| firstDraw | 425 | 431 |
| favsReveal | 597 | 598 |
| stripDrawn | 617 | 621 |
| favourites in final look (per cycle) | 825 / 793 | 750 / 824 |

Equal within the run-to-run spread (QA's 15-run comparison of a586a94 against 718b5b4 found 357 against 347 ms).
- **Memory (TOTAL PSS 15 s after Home, 3 samples each, content Nothing):** before 181.3 / 119.3 / 122.7 MB, after 122.2 / 127.0 / 128.4 MB; the first old sample is an outlier, otherwise equal.
- **APK size:** release 2,869,814 bytes (2,863,934 in round 15: +5.9 KB for the credit links, gate and fixes); debug 4,084,430 bytes (incremental build; compare clean builds only).

## Evidence
Key screenshots are under `docs/screenshots/`, one folder per round (`005/` for this round; `r5` to `r14`, plus the earlier
flat files and `003/`, `004/`, `final/`, `fixes/`). Older status reports, the full decision log, answered questions and worker
notes are in `docs/history/` (recordings and frame dumps were removed from the tree in round 15 and remain in git history).
