# Status

Round 27, a build round: task 016 (five new themes), answer 015 (the selected letter) and QA round 24. Version 0.4.0 (versionCode 3).
The lead did the shared parts, the letter strip and the QA items; two workers, both on model `sonnet`, each in its own worktree and
emulator, drew the themes: one Glass and Aero, one Skeuomorphic, Hive and Cat café. Weir (package `dev.cleanroom.launcher`) is a
home-screen launcher built with Android Views, minSdk 26, targetSdk 36. Full check: `gradle assembleDebug assembleRelease
testDebugUnitTest lintDebug` (467 unit tests, 0 failed; lint without errors). The APKs in `app/build/outputs` are built from the round's
last commit. Building and test helpers are in `docs/BUILDING.md`. The previous report is `docs/history/STATUS-r26.md`.

## What the build does
Everything edition 2 describes, with:
- **Themes (008, 014, 016):** Default, Daylight, Night, Pure black, Wallpaper tint, Paper, Frosted glass (until now called Glass), Glass,
  Aero, Skeuomorphic, Hive, Cat café, each in light and dark. "Light or dark" is kept per theme: Light, Dark, Follow the system, Day and
  night. A dot button action and a quick settings tile flip it. 28 matching wallpapers. 21 accents, and up to three from the wallpaper.
- **Clock (008 B):** layouts Standard, Big (flip cards in Skeuomorphic), One line, Analog, Glance; next alarm, battery, steps, screen time.
- **Icons (010, 013, 015, 016):** any installed pack; eight plates behind line icons, sticky notes behind every icon, by theme or by choice,
  in four shapes; orbs and tiles colored by the app's category; category icons for apps a pack leaves out; an icon of its own for any app.
  The Icons screen gets and updates Arcticons. `-PnoInstaller`, `-PnoSteps`, `-PnoScreenTime`, `-PnoSms` leave parts out.
- **Settings:** every choice, explanation and question opens in the page; settings are a task of their own in the recent apps.
- **Home:** the status bar is hidden at rest. The strip's letters follow the finger; the selected one is twice its rest size and its
  neighbors make room.

## Checked in round 27
Emulator `phone` (Android 14, 1080x2400, 400 dpi), debug build unless said. Pictures: `docs/screenshots/016/`.

| 016 | Checked |
|---|---|
| T1 | release build installed fresh: the order, a preview each, dark for four and light for Cat café; Cat café chosen for the first time is light. All ten variants on eight surfaces over their own wallpaper (`surfaces-*`). "No blank frame" was not checked frame by frame |
| T2 | updated from the previous build with Glass at Light and at Dark: kept, named Frosted glass, Home and list identical; its two wallpapers carry the new name |
| T3 | ten variants of the older themes on Home, list and sheet against the previous build: 25 of 30 pictures identical, the rest within 2 of 255 levels |
| T4, T13 | unit tests; color pairs of all 550 combinations over the white, black and busy wallpapers: about 33,550 each, 0 failures; plate sheets borrowed by Daylight, Night and Paper |
| T5 | ten variants over white, black (`home-over-*`), busy and their own wallpaper |
| T6 | diamond, upright icon, fringes; long presses at the middle of its sides and across its touch target work; halo a round ring clear of the icon in Glass and Hive; the plate shape setting changes neither button |
| T7 | gloss on the top half, sharp edge, hairline, outer line |
| T8, T9, T10 | leather with 0, 1, 9 and more favorites; flip clock 9:41, 10:41, 09:41 at three size steps; nine favorites fit in all five |
| T11, T12 | plate sheets (`plates-*`); white lines on rendered orbs and tiles 3.1:1 or more |
| T14, T15 | ten renders at 390 x 844 (`wallpaper-*`) compared by eye with the layer lists; at 1080 x 2400 no run of equal pixels over 7 along sampled gradient columns |
| T16 | wallpaper ids unchanged through theme changes, flips and restarts; Sky set from the screen, seen on Home |
| T17 | own, red, blue, own again in all five (`accents-*`) |
| T18 | fresh install without network: Cat café in its own type; both files match their manifests; neither font is loaded with Default |
| T19 | smallest and largest step, RTL with animations off (`rtl-animations-off`), 3-button navigation. Screen reader: not listened to |
| T20, T21 | below |
| T22 | the look check passes in every build; 0.4.0 |

| Answer 015 | Checked |
|---|---|
| Size | cap height of G, M, T 2.0 to 2.05 times rest at 0, 100 and 200 dp |
| Room | 2 dp between letters, all in order; first and last entry, left edge, RTL, 3-button navigation, animations off, Glass's and Aero's panels, action picker (`strip-picker-default-glass`) |
| Selection | slow drag in 1 dp steps from A to I: each letter selected at the same height as in the previous build |
| Short screens | the unit test covers the smaller letter; not seen on a screen |

| QA round 24 | Checked |
|---|---|
| 012 T12, Home card in the recent apps | none in 14 runs; the button's menu opened every time |
| 012 T16, status bar over an open options sheet | shown; the same code serves the weather card, which was not looked at |
| Navigation bar over a light wallpaper, checkbox label and app name in RTL, chooser at Largest, loading ring | seen fixed; the ring in one run |
| Lock-screen note, two-part swatch mark, keyboard focus on a swatch, Arcticons text | seen in place |
| Kept as they are | three gray swatches on Daylight, shapes behind the agenda sheet, white or black pack icons under System icons (DECISIONS) |

## Open or unverified items
| Item | Source | State |
|---|---|---|
| The emulator crashed while Glass or Aero was on screen | round 27 | two causes found and removed (DECISIONS, "Glass and Aero"); then 36 scrubs in Glass and 80 passes through the theme list without a crash. The fault is in the emulator's renderer |
| Glass, Frosted glass and Aero on a real GPU | 008 T6, 016 T20 | not measured |
| Tips of Glass's diamond button | 016 T6 | the outer 4 dp of each tip don't react to touch |
| Aero's bent strip | 016 B2 | shadow in five steps and inner highlight only at the top; behind sheets there is blur but no added saturation |
| A thin unevenness of Aero's inner highlight at the rounded corners | 016 B2 | visible at four times magnification only |
| Previous theme's icons after a switch | rounds 22, 27 | seen once more, in search after an update and a switch; not again in 15 tries |
| Preview blank for a moment after a work profile's removal | QA r23 p1 | frame by frame, 21 valid runs with the old build and 21 with the new one (gestures with animations; animations off; Nav under load) showed no blank in either, so the fix is not proven by a run |
| Placeholder discs on the first start after a change of look, with the machine under heavy load | round 26 | seen for 1 to 2 s in 2 of 3 starts under load and once before (over 3 s), in 0 of 3 with the old build; without load the icons were there within 2 s in 6 of 6 |
| Home complete, empty for one frame, complete again | round 26 | seen twice in single screen captures with animations off; in 0 of 22 recorded starts, checked frame by frame |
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
Before = 7f3ed69, after = this round's code. One emulator, release builds as installed, nine favorites, light-line pack, Standard clock,
animations on, busy wallpaper; `tools/cold_compare.sh`, order rotated. Compare only within a series.

| Cold start "Displayed", median (range) | | |
|---|---|---|
| Default, 42 each | before 252 ms (230-275) | after 252.5 ms (205-303) |
| Default, 24 each | before 247 ms (208-263) | after 253.5 ms (202-276) |
| Default, no favorites, 30 each | before 267 ms (234-422) | after 266 ms (230-596) |

| Theme, 15 starts each | Cold start | Memory (PSS) |
|---|---|---|
| Default | 253 ms (225-266) | 98.6 MB |
| Glass | 275 ms (205-291) | 103.5 MB |
| Aero | 271 ms (225-289) | 80.1 MB (one reading, unexpectedly low) |
| Skeuomorphic | 280 ms (231-300) | 119.5 MB |
| Hive | 250 ms (221-265) | 99.2 MB |
| Cat café | 250 ms (205-260) | 96.8 MB |

Memory is read 20 s after Home, on the second start with a theme: the first redraws every icon and reads 200 to 280 MB once.

| | Before | After |
|---|---|---|
| Memory (PSS), Default | 98.3, 98.1, 98.2 MB | 98.6, 98.6, 98.6 MB |
| Release APK | 3,757,668 bytes | 4,249,378 bytes; without the two fonts (401,756) it grew by 89,954 |
| Debug APK | 11,610,340 bytes | 13,622,721 bytes |

| Frame time, median / 90 % / 95 % (ms), two runs, software GPU | List scroll | Strip scrub |
|---|---|---|
| Default, before | 36 / 53 / 57, 42 / 65 / 69 | 44 / 57 / 65, 44 / 61 / 65 |
| Default, after | 44 / 61 / 73, 40 / 61 / 69 | 48 / 69 / 77, 46 / 65 / 69 |
| Glass | 40 / 48 / 61, 40 / 69 / 85 | 48 / 65 / 73, 46 / 61 / 69 |
| Aero | 44 / 65 / 69, 44 / 61 / 65 | 57 / 73 / 81, 48 / 73 / 85 |

Scrubbing takes 2 to 4 ms a frame more than before in Default: the neighbors are now placed anew every frame. Reasons for size and memory
are in DECISIONS, "Performance". No recordings are in the repository.
