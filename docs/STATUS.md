# Status

Round 28, a build round: task 017 (springy list ends, parallax while scrolling and with tilt), task 018 (strip companions), answer 016
(colored icon lines without a plate) and QA round 25. Version 0.5.0 (versionCode 4). The lead did the shared parts, answer 016 and the QA
items; two workers, both on model `sonnet`, each in its own worktree and emulator, did one task each. Weir (package
`dev.cleanroom.launcher`) is a home-screen launcher built with Android Views, minSdk 26, targetSdk 36. Full check: `gradle assembleDebug
assembleRelease testDebugUnitTest lintDebug` (502 unit tests, 0 failed; lint without errors). The APKs in `app/build/outputs` are built
from the round's last commit. Building and test helpers are in `docs/BUILDING.md`. The previous report is `docs/history/STATUS-r27.md`.

## What the build does
Everything edition 2 describes, with:
- **Themes (008, 014, 016):** Default, Daylight, Night, Pure black, Wallpaper tint, Paper, Frosted glass, Glass, Aero, Skeuomorphic, Hive,
  Cat café, each in light and dark. "Light or dark" is kept per theme: Light, Dark, Follow the system, Day and night. A dot button action
  and a quick settings tile flip it. 28 matching wallpapers. 21 accents, and up to three from the wallpaper.
- **Movement (017):** lists pulled past an end follow the finger and spring back (on by default). Parallax while scrolling, per theme, and
  parallax with tilt, Subtle or Full, move the matching wallpaper's layers, panels and plates behind the text (both off by default).
- **Strip companions (018):** Off, the theme's own, or one of ten small characters beside the selected letter. It can be dragged anywhere,
  and "Animate" and "Follow the finger" can be switched off. Off by default.
- **Clock (008 B):** layouts Standard, Big (flip cards in Skeuomorphic), One line, Analog, Glance; next alarm, battery, steps, screen time.
- **Icons (010, 013, 015, 016):** any installed pack; eight plates behind line icons, sticky notes behind every icon, by theme or by choice,
  in four shapes; orbs and tiles colored by the app's category; category icons for apps a pack leaves out; an icon of its own for any app.
  The Icons screen gets and updates Arcticons. `-PnoInstaller`, `-PnoSteps`, `-PnoScreenTime`, `-PnoSms` leave parts out.
- **Settings:** every choice, explanation and question opens in the page; settings are a task of their own in the recent apps.
- **Home:** the status bar is hidden at rest. The strip's letters follow the finger; the selected one is twice its rest size and its
  neighbors make room.

## Checked in round 28
Emulator `phone` (Android 14, 1080x2400, 400 dpi), debug build unless said. Pictures: `docs/screenshots/017/`, `018/` and `028/`.

| 017 | Checked |
|---|---|
| T1 | release build against 0e75ebf: Home, app list and search of 11 themes, 0 pixels differ by more than 3 of 255 |
| T2, T7, T8, T14 | held values and the list of shifts; a short list reached k = 0.37, not 0.5; the flip by time of day not run |
| T3, T5 | recorded in Glass: the layers follow a scrub from A to Z, a scroll and the way Home without a jump, and the art layer comes in without a visible step. All 27 moving wallpapers within 3 of 255 levels of the renderer; no gap over magenta |
| T4 | themes with moving layers at p = 0, 0.5 and 1, by eye (`p0_p05_p1_*`) |
| T6 | another wallpaper: no art layer; the stored id survives a framework restart, not tried with a reboot |
| T9 | app list, favorites, settings, action picker, reorder, icon grid, agenda, notification panel (its top end only): stretch as in the table |
| T10 to T13 | half after 83 ms, a tenth after 195 ms, ends at 0; a tap during the spring opens the row drawn under the finger; lists close at the same distance; the agenda closes by a drag; P = 1.23 and -0.12 |
| T15 to T17 | poses give 1, -1 and 0; one registration at 20 a second; gone 0 to 18 ms after each condition, and 3.1 s after the phone lies still |
| T18 | everything on in Glass, with the Cat: 0 frames and 0 ms in 30 s on Home |
| T19, T20 | **missed on the emulator**, see below |
| T21 | parallax on: +26 MB in Hive, +21 in Skeuomorphic; within 1.4 MB of the start once off |
| T22 | below |
| T23, T25, T26 | animations off, right-to-left, strip on the left, 3-button navigation, largest size; settings found by search and kept |
| T24 | passes but for two places at rest, where the picture is the wallpaper as before this task: Glass dark, the date over the pane's outline (2.6 to 3.0 of 4.5), and Cat café light, the strip's star (4.15 of 4.5). Glass's thin dark clock is at its limit of 3.0 |

| 018 | Checked |
|---|---|
| T1 | with the default, no pixel differs from 0e75ebf |
| T2, T3 | three rows with reasons, found by search; the table of own companions in all 12 themes; 22 variants, lowest contrast 3.02 |
| T4 to T8 | held and fast scrubs; snapping at 72 dp and leaving at 88; 28 touches elsewhere left it in place; Back and edge swipes; both switches; it covers nothing that can be tapped |
| T9 to T13 | movement, reactions and idle acts of all ten on frame sheets; the Cat's eight directions and every state |
| T14, T15 | strip left, both edges, hidden; right-to-left; smallest and largest step; 3-button navigation; no node for a screen reader |
| T16, T17 | no frame at rest in 33 windows of 30 s; in 10 minutes on Home: off 0 ms, Bee 1,000 ms, Cat 80 ms (medians of 3; limit 2 s); with an app in front or the screen off 0 ms (one run each) |
| T18 | frame time level; the Pencil's slow frames +1.4 points by medians, +0.8 by rounds, against a limit of 1 |
| T19, T20 | below; 0.5.0 |
| With 017 | the companion stays in place while the layers tilt, scroll and stretch, and follows the finger (`028/parallax-and-companion-together`) |

| Answer 016 and QA round 25 | Checked |
|---|---|
| Colored lines without a plate | unit test: every theme and variant, palette lines of a red, a blue and a gray wallpaper and the test line, 3:1 on every ground, hue within 5 degrees, no exceptions. On screen in the listed color: Outline on Default, Night and Daylight; None and Outline on Skeuomorphic and Glass, Home and list (`outline-adaptive-pack`, `colored-line-none-outline`). Red to blue wallpaper in the same process; the emulator's palette itself did not change with it |
| 014 T2, weather card | dark navigation icons in the ten light looks, also mirrored (`weather-card-light-3-buttons`) |
| Home moving by 70 px with the system's dark mode, 3 buttons | 0 px in 10 changes; 70 px with the old build |
| 014 T18, accent after a start | 18 recorded starts with a changed wallpaper: begins 0.02 to 0.11 s after Home's first frame in 12, no late change seen in 6. Old build: 0.43 to 1.19 s in 8 starts, 2 over a second |
| Blank discs after an update | none in 9 updates (2 more recordings could not be used) |
| Media card over favorites | none in 10 starts with 12 favorites (`media-card-at-start`) |
| Paper settings over a 3-button bar | the page's color under the bar, also mirrored (`paper-bars-rtl-3-buttons`) |
| Icon chooser while scrolling | no empty cell in one recording over 17,000 icons |
| Found here: rows too high on Home's first frame | in place on the first draw in 8 of 8 starts; the old build does it too |
| Kept as they are | Night's strip letters, gray swatches, focus on the chosen option, "Paper" on dark themes, the contacts question (DECISIONS) |

## Open or unverified items
| Item | Source | State |
|---|---|---|
| Processor time with tilt | 017 T19 | 41 to 56 s for 60 s of movement; the limit is 3 s more than off. The emulator draws in software, and one full-screen layer is more than the limit |
| Frame time while moving in Glass and Aero | 017 T20 | 90th percentile +100 and +19 ms (limit 2; runs of the same state differ by about 25). Simplifying did not bring it near the limit |
| Battery and frame times on a phone | 017 T20a, 018 T18 | not verifiable here |
| Two places below 4.5:1 at rest | 017 T24 | in Glass dark and Cat café light, see above; older than this round |
| Home, bare wallpaper for a frame, Home again at a start | rounds 26, 28 | seen in 2 of 9 recorded starts: the first is the system's own old picture of Home, with the old time (DECISIONS) |
| Discs in search results on the first start after an update | QA r25 | kept; search doesn't wait for icons |
| "No jump" when a companion is picked up; speeds of the Pencil's fall | 018 T5, T10 | from positions and unit tests, not from recordings |
| Glass, Frosted glass and Aero on a real GPU | 008 T6, 016 T20 | not measured |
| The emulator crashed while Glass or Aero was on screen | round 27 | not seen in round 28 |
| Tips of Glass's diamond button | 016 T6 | the outer 4 dp of each tip don't react to touch |
| Aero's bent strip | 016 B2 | shadow in five steps and inner highlight only at the top; behind sheets there is blur but no added saturation |
| A thin unevenness of Aero's inner highlight at the rounded corners | 016 B2 | visible at four times magnification only |
| Previous theme's icons after a switch | rounds 22, 27 | seen once more, in search after an update and a switch; not again in 15 tries |
| Preview blank for a moment after a work profile's removal | QA r23 p1 | frame by frame, 21 valid runs with the old build and 21 with the new one (gestures with animations; animations off; Nav under load) showed no blank in either, so the fix is not proven by a run |
| Listening to wallpaper colors on Android 8.0 | round 26 | the listener is now made only from 8.1 on; not run there |
| Follow the system left out on Android 8 and 9 | 014 T6 | unit test only |
| No network request by Day and night with weather off | 014 T9 | by the code; traffic not measured |
| Icon chooser grid's scrolling with plates | 015 E | not measured |
| TalkBack on the new rows, the tile and the flip message | 014 T23, 015 T14 | names and states come from the shared rows; not listened to |
| Real Arcticons listing | 010 | can't be reached here; QA r22 checked it on fbfbc60 (P4) |
| Profile removal on Android versions other than 14 | 06 §9 | not run; the refresh does no harm where the system keeps its list |
| Real step sensor | 008 T13b | not verifiable on the emulator |
| Home once without favorites after a cold start | round 22 | seen once; not again since; cause unknown |
| Pack update on Android 8 to 11 | 010 T11 | another code path, not run |
| A failed install (not a failed check) on the Icons card | 010 | shares the code, not run |
| TalkBack | 010 T24, 007 | node tree checked, not listened to |
| A light flat icon in gray is faint on Daylight | 010 T4 | known |
| Real weather services, real device location | 08 §5 | not verifiable here |
| Store installed while search is open | QA r19 p1 | fixed in code, not run |
| Haptic tick at the snap point, touch during the strip fade-in | 08 §2, 02 §1a | not verifiable on the emulator |
| Heads-up room on other system UIs; Android 8 to 9 | 08 §2, 01 | unverified |
| TalkBack on the icon chooser, the accent swatches, the wallpaper screen and the agenda | 012 T8, 013 T10 | names, "selected" and focus order read from the node tree, not listened to |
| Setting a wallpaper on real devices, other Android versions, foldables | 012 A | not run; rendered at 1080x2400 only |
| Status bar hidden at rest on Android 8 to 10 | 012 H | the platform library's older path, not run |
| App-list rows are about 45.5 dp high at the default size step | 012 H | as the task asks; under the usual 48 dp for touch |
| Flank letters of the wide bulge over light app rows | 013 T9 | readable by their shadow, faint over busy icons |
| Real icon packs other than the test packs | 013 T3 | none can be installed here; a 16,000-icon test pack was used |
| Status bar shown at rest once after a start | 012 T16 | seen once, before the hide was asked again with the focus; cause not proven |

## Latest measurements
Before = 0e75ebf, after = this round's code. One emulator on a quiet machine, release builds as installed, nine favorites, light-line pack,
Standard clock, animations on, 3-button navigation, Glass's Beam wallpaper; `tools/cold_compare.sh`, order rotated, 24 starts each.
Compare only within a series.

| Cold start "Displayed" | Median (range) |
|---|---|
| Default, before | 236.5 ms (226-274) |
| Default, after, as installed | 238 ms (225-287) |
| Default, after, with the Cat | 232.5 ms (215-274) |
| Glass, before | 232.5 ms (218-286) |
| Glass, after, all three movement switches off | 233.5 ms (222-290) |
| Glass, after, all three on | 240 ms (223-294) |

The 7.5 ms with everything on lie inside the spread; whether they are real is not settled (017 T22). A worker's series on a busy machine
gave -8 and +30 ms.

| Memory (PSS), 20 s after Home | |
|---|---|
| Default, before | 100.7, 101.0, 100.9 MB |
| Default, after | 101.3, 101.1 MB, and 85.9 once |
| Default with the Cat | 101.7, 101.5, 101.8 MB |
| Glass, switches off | 106.3, 106.1, 106.4 MB |
| Glass, all on | 92.5, 91.9, 92.2 MB on settled starts |

With everything on Glass reads lower on a start, because less native memory stays reserved; switched on in a running launcher, parallax adds
21 to 26 MB in the heaviest themes. The first start after a change of look redraws every icon and reads about 235 MB once.

| | Before | After |
|---|---|---|
| Release APK | 4,249,378 bytes | 4,366,206 bytes: about 50 KB for task 017, 62 for 018, 5 for the rest (each task may add 100) |
| Debug APK | 13,622,721 bytes | 13,286,769 bytes |

| Each new switch, medians (software GPU; the machine was busy for 017) | 90th percentile frame | Slow frames | Processor time |
|---|---|---|---|
| Glass, all off, scrolling and scrubbing | 150 ms | 78 % | 7.10 s |
| scroll / tilt / springy / all on, against off | +100 / +100 / 0 / +100 ms | +18 / +15 / -5 / +16 points | +4 / +69 / -13 / +77 % |
| Aero, all off | 131 ms | 84 % | 8.45 s |
| scroll / tilt / springy / all on, against off | +19 / +19 / +19 / +19 ms | +12 / +10 / -9 / +7 points | -10 / +40 / -6 / +44 % |
| Default, all off | 127 ms | 78 % | 5.87 s |
| scroll / tilt / springy / all on, against off (nothing moves but the ends: this is the noise) | +23 / +14 / +23 / +23 ms | +8 / +8 / 0 / +3 points | -8 / -8 / 0 / -9 % |
| Scrubbing 20 s, companion off | 65 ms | 33.3 % | 22.9 ms a frame |
| Bee / Pencil / Bubble / Cat | 65 / 67 / 67 / 65 ms | 32.9 / 34.7 / 33.5 / 33.0 % | 22.8 / 23.2 / 22.6 / 22.6 ms a frame |
| Tilt at Full for 60 s on Home, off / scripted / moving sensor | | | 0.05 to 0.12 / 51 to 56 / 41 to 45 s |

Reasons for size and memory are in DECISIONS, "Performance". No recordings are in the repository.
