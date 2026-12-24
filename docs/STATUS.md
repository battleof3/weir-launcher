# Status

Round 22: task 008 (six themes, accent color, clock layouts, alarm, battery, steps, screen time), task 010 (icon packs, Get
Arcticons) and the observations of QA r20 parts 1 and 2. The round was interrupted by a power-off; the workers' unsaved work was
recovered and committed as such. The APKs in `app/build/outputs` are built from the round's last code commit. Weir (package
`dev.cleanroom.launcher`) is a home-screen launcher built with Android Views, minSdk 26, targetSdk 36. Full check:
`gradle assembleDebug assembleRelease testDebugUnitTest lintDebug` (376 unit tests, 0 failed; lint without errors). Building and
test helpers are in `docs/BUILDING.md`. The previous report is `docs/history/STATUS-r21.md`.

## What the build does
Everything edition 2 describes, as in round 21, and new:
- **Themes (008 A):** Default, Daylight, Night, Pure black, Wallpaper tint, Paper, Glass; an accent color for four of them.
- **Clock (008 B):** layouts Standard, Big, One line, Analog, Dashboard; next alarm, battery, steps, screen time.
- **Icon packs (010):** any installed pack, "match the theme", a choice for apps the pack leaves out; the Icons screen gets and
  updates Arcticons. `-PnoInstaller`, `-PnoSteps`, `-PnoScreenTime`, `-PnoSms` leave parts and their permissions out.

## Task 008 on the merged build
Emulator `phone` (Android 14, 1080x2400, 400 dpi). Evidence: `docs/screenshots/008/`.

| | Result | Notes |
|---|---|---|
| T1 | pass | Release build: themes chosen in settings, same process; Home, list, search, panel, sheets, dot menu, media card, settings pages (`t1-release-*`). Weather card, agenda sheet, picker and reorder in debug builds only |
| T2 | pass | 0 different pixels against the build before the round, on Home, list, three searches, sheets, panel, weather card, settings. Only pages with new rows differ |
| T3, T4 | pass | White, black, busy, red and blue wallpapers. Pure black and Paper covered the wallpaper in 10 of 10 cold starts (5 each) |
| T5 | pass | Follows the wallpaper in the same process |
| T6 | pass, without blur | Android can't blur the wallpaper behind part of a window. Nine favorites fit; slow frames while scrolling as in Default (39.2 / 39.7 %) |
| T7, T8 | pass | Unit tests for contrast and hard-coded looks |
| T9 | pass | Own, green and orange accent in four themes |
| T10 | pass | Five layouts, 12 and 24 h, all size steps, agenda, extras, right-to-left. Size steps 0 and 2 before the merge |
| T11 | pass | Every element tapped in every layout |
| T12 | pass | Automatic heights 246, 297, 78, 254, 230 dp; set heights 200, 90, 40 dp |
| T13, T13a | pass | Alarm, battery; explanation, refusal, permission |
| T13b | **partly** | Screen time from the real source. This emulator has no step sensor: steps were shown with a debug stand-in only |
| T14 | pass | Zone and time changes. The frame count within a minute was taken before the merge |
| T15 | pass | Real 3-button bar and animations off, all themes |
| T16 | **partly** | Inter works offline. DM Sans and Atkinson Hyperlegible were not available from a permitted source, so Wallpaper tint and Paper use the platform font |
| T17 | pass | See measurements |

## Task 010 on the merged build
T1 to T24 pass with test packs and a local stand-in for GitHub; the table with evidence is in
`docs/history/worker-notes/r22-icons.md`, pictures in `docs/screenshots/010/`. Pack icons were looked at in all seven themes
(`themes-*`). T25 can't be checked here.

## QA r20 (no FAIL)
| Observation | State |
|---|---|
| Media card did not return after notification access was removed and given again (O3) | fixed, 10 of 10 |
| Media title wrapped differently depending on the track before (O1, O2) | fixed, size steps 0, 2, 4 |
| Track change left empty frames (O4) | fixed, a true cross-fade (`r22/`) |
| Tenth-favorite message over an open app list | fixed, waits for Home |
| "Osol" seen once | not reproduced by QA, not tested again |
| All others | kept, reasons in DECISIONS "QA r20 parts 1 and 2" |

## Defects found while checking the merged build, all fixed
- After an icon pack update the old version's icons stayed (0 of 5 updates right before, 5 of 5 after).
- Saved icon pictures could be cut off and stay so; a quick theme switch there and back could leave the other theme's icons.
- Big and Analog made Home's first full frame 0.6 s longer on the emulator.
- Dashboard's high/low line was too faint on busy wallpapers.
- Track change in the media card had about three empty frames (last round's claim that it had none was wrong).

## Open or unverified items
| Item | Source | State |
|---|---|---|
| Real Arcticons, its four variants, HTTPS to GitHub | 010 T25 | not verifiable: no access |
| Real step sensor | 008 T13b | not verifiable on the emulator |
| Two theme fonts | 008 T16 | waiting for the files, QUESTIONS 6 |
| Home once without favorites after a cold start | round 22 | seen once before the merge, about 3.8 s after the start; not again in more than 150 starts; cause unknown |
| Previous theme's icons after a switch | round 22 | seen once; two possible causes closed; not reproduced in 34 tries |
| Daylight starts about 55 ms and Paper about 35 ms later than Default (debug) | 008 T17 | recorded; cause not found |
| Pack update on Android 8 to 11 | 010 T11 | another code path, not run |
| Glass on a real GPU | 008 T6 | not measured |
| TalkBack | 010 T24, 007 | node tree checked, not listened to |
| A light flat icon in gray is faint on Daylight | 010 T4 | known |
| Real weather services, real device location | 08 §5 | not verifiable here |
| Store installed while search is open | QA r19 p1 | fixed in code, not run |
| Haptic tick at the snap point, touch during the strip fade-in | 08 §2, 02 §1a | not verifiable on the emulator |
| Heads-up room on other system UIs; Android 8 to 9 | 08 §2, 01 | unverified |
| Expand chevron as its own accessibility node | 06 | QUESTIONS 4 |

## Latest measurements
Before = 839e7e1, after = this build. Emulator with animations on, clock on Home, interleaved blocks. Absolute times vary between sessions
with the load on the host; compare only within a row.

| | Before | After |
|---|---|---|
| Cold start "Displayed", debug, median of 36 (range) | 444 ms (412-478) | 445.5 ms (402-513) |
| Cold start "Displayed", release, median of 36 (range) | 256 ms (218-293), mean 254.6 | 260.5 ms (209-294), mean 254.2 |
| Memory (PSS) settled, debug, two samples each | 108.6, 108.6 MB | 109.8, 109.7 MB |
| Release APK | 3,004,722 bytes | 3,579,338 bytes |

| Debug, this build | Cold start, median | Memory after a collection, two readings |
|---|---|---|
| Default | 523 ms (n=12) | 106.2, 112.5 and 102.2, 108.1 MB |
| Daylight | 578.5 ms (n=12) | 103.3, 109.2 MB |
| Night | 516.5 ms (n=12) | 102.7, 108.5 MB |
| Pure black | 527.5 ms (n=6) | 103.2, 109.0 MB |
| Wallpaper tint | 531.5 ms (n=6) | 102.7, 108.5 MB |
| Paper | 556.5 ms (n=12) | 104.6, 109.4 MB |
| Glass | 521.5 ms (n=6) | 103.4, 109.2 MB |
| System icons / icon pack, six covered favorites | 517 / 506.5 ms (n=12 each) | 102.4-112.4 / 106.5-112.7 MB |

"Displayed" ends before Home is visible: on this emulator Home shows about 2 s after the start, before and after this round
alike (DECISIONS, Performance). Reasons for the APK size and memory are there too.

Recordings stayed under /tmp; the repository has frame sheets only.
