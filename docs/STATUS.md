# Status

Round 26, a build round: tasks 014 (light and dark, wallpaper accents) and 015 (icon plates), answers 013 and 014, and QA round 23.
Version 0.3.0 (versionCode 2). The lead did the shared parts (theme variants, legibility rule, icon drawing); two workers, both on model
`sonnet`, each in its own worktree and emulator, did the "Light or dark" setting with the flip and the tile, and the wallpapers with the
plate settings and test packs. Weir (package `dev.cleanroom.launcher`) is a home-screen launcher built with Android Views, minSdk 26,
targetSdk 36. Full check: `gradle assembleDebug assembleRelease testDebugUnitTest lintDebug` (443 unit tests, 0 failed; lint without
errors). The APKs in `app/build/outputs` are built from the round's last commit. Building and test helpers are in `docs/BUILDING.md`.
The previous report is `docs/history/STATUS-r25.md`.

## What the build does
Everything edition 2 describes, with:
- **Themes (008, 014):** Default, Daylight and Night, Pure black, Wallpaper tint, Paper, Glass, each with a light and a dark variant.
  "Light or dark" is kept per theme: Light, Dark, Follow the system, Day and night (sunrise and sunset, or fixed hours). A dot button
  action and a quick settings tile flip it. Eighteen matching wallpapers. 21 accents, and up to three from the wallpaper.
- **Clock (008 B):** layouts Standard, Big, One line, Analog, Glance; next alarm, battery, steps, screen time.
- **Icons (010, 013, 015):** any installed pack; plates behind line icons and sticky notes behind every icon, by theme or by choice, in
  four shapes; light or dark lines by themselves; category icons for apps a pack leaves out; an icon of its own for any app. The Icons
  screen gets and updates Arcticons. `-PnoInstaller`, `-PnoSteps`, `-PnoScreenTime`, `-PnoSms` leave parts and their permissions out.
- **Settings:** every choice, explanation and question opens in the page; settings are a task of their own in the recent apps.
- **Home:** the status bar is hidden at rest. The strip's letters follow the finger across the screen.

## Checked in round 26
Emulator `phone` (Android 14, 1080x2400, 400 dpi), debug build unless said. Pictures: `docs/screenshots/014/` and `015/`. "Nav" = 3-button
navigation, seen in the pictures; "RTL" = setting and system property on, mirroring seen.

| 014 | Checked |
|---|---|
| T1 | update from 1da0554, seven themes with plate None: Home, list, search, panel, options sheet identical pixel for pixel, except Wallpaper tint's changes in DECISIONS. The agenda sheet was compared with plates on: the same outside the icons, again except Wallpaper tint |
| T2, T3 | all twelve variants on six surfaces over the busy wallpaper (`variants-surfaces-1`, `-2` show the new ones) |
| T4, T20, T22 | color pairs of every theme, variant, accent and plate over the red, blue, white, black and busy wallpapers: about 8,100 pairs each, 0 failures; unit tests |
| T5, T10, T11, T14 | by the worker: marks and setting in step; all seven gestures on Home and in the list, one in every theme; the tile with the process ended and on the PIN lock screen; wallpaper ids unchanged |
| T6 | live on Home, in the options sheet, in search with text, and with a settings section open (Nav), same process |
| T7 | on screen, held while a finger is down, over midnight, equal times refused; right variant in the first frame after the process ended |
| T8 | unit test for the five rows; on the emulator New York 05:25 and 20:31, and Tromsø in both seasons |
| T9 | unavailable with reason and link, back with the place; no alarm or job of its own |
| T12, T13 | six renders and the grouped screen; hues 178, 235 and 340 from the three light wallpapers |
| T15, T16 | three, two, one, no swatches, and none as on Android 8.0 (`accent-swatches-3-2-1-0`); strip and dot mark follow, seen in Night and Daylight, the other themes by the pairs list |
| T17, T18 | ten wallpaper changes in one process, third place falls back and returns; listening in D3's cases only. After a change while the process was ended the new accent starts to show 0.7 to 0.8 s after Home (release build, 6 starts) |
| T19, T21 | adaptive pack and accent follow one change together; faint one-color line moved to 3:1, two-color one marked in the list |
| T23 | RTL at the largest size, animations off, keyboard, Nav |

| 015 | Checked |
|---|---|
| T1, T3, T3a, T5 | every plate, shape, color and tilt in all twelve variants (`plates-*`), the packs on Home, full-color icons on notes |
| T2 | Default with System icons and with the light-line pack: identical to 1da0554 (search caret apart) |
| T4 | the same texts at the same bounds with all five plates; work badges upright (`work-badges-3-button-rtl`) |
| T6, T11 | rows expand in place; patterned, random, shuffle, borrowed by Night and Daylight |
| T7, T8 | sibling used, its missing icon tinted, all tinted without it, night-dependent pack used where it fits; the Icons screen names it |
| T9 | unit test over every plate, variant and eight hues |
| T10, T14 | tilt and color stay while scrolling (with the strip showing one section: not looked at); smallest and largest step (`notes-smallest-largest-size`), RTL with Nav |
| T12 | first frame with icons is the final one in 22 of 22 recorded starts with Random notes |
| T13 | below; list flings with notes and with None: median 44 ms a frame in both on this emulator (release build, 3 runs each) |

| Other | Checked |
|---|---|
| Answer 013 | own and unset become category icons once; mono, gray and a later choice stay |
| QA r23 p1, blank preview | cause fixed in code with a unit test; **not reproduced**, see the open items |
| QA r23 p2 | visual 1 (6 of 6) and 2, usability 1, 2, 4 fixed; 5 improved; 3 kept (DECISIONS) |

## Open or unverified items
| Item | Source | State |
|---|---|---|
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
| Previous theme's icons after a switch | round 22 | seen once; two possible causes closed; not reproduced in 34 tries |
| Pack update on Android 8 to 11 | 010 T11 | another code path, not run |
| A failed install (not a failed check) on the Icons card | 010 | shares the code, not run |
| Glass on a real GPU | 008 T6 | not measured |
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
Before = 1da0554, after = this round's code (measured just before Glance's date change and the version number). One emulator, release
builds as installed, Standard clock on Home, animations on; `tools/cold_compare.sh`, three blocks of six starts per state, order rotated.
Compare only within a row.

| Cold start "Displayed", median (range) | | |
|---|---|---|
| Default, 18 each | before 279.5 ms (247-461) | after 262.5 ms (228-288) |
| Night, 18 each | own accent 257.5 ms (235-289) | wallpaper accent 259.5 ms (239-287) |
| Night, weather on, 42 each | Dark 261 ms (234-302) | Day and night by the sun 263.5 ms (240-294) |
| Paper, System icons, 18 each | None 309 ms (289-344) | sticky notes 314.5 ms (288-341) |
| Paper, light-line pack, 18 each | None 303 ms (285-348) | sticky notes 314 ms (298-345) |

A first series of 18 for the sun gave 253 and 269.5 ms; the longer one replaces it. With Default the color library isn't loaded (heap dump;
it is there after a new accent).

| | Before | After |
|---|---|---|
| Memory (PSS) 20 s after Home, Default | 94.7, 92.8, 95.1 MB | 95.0, 95.3, 95.4 MB |
| The same, Paper with None / with notes | 84.5, 93.3, 84.2 MB | 87.7 to 97.2 MB / 96.3 MB |
| Release APK | 3,662,016 bytes | 3,757,740 bytes |
| Debug APK | 11,280,319 bytes | 11,610,340 bytes |

The first start after a change of look redraws every icon and reads 150 to 240 MB once, with the old build too (150 to 200); flips in a
running launcher don't add up. Reasons for the size are in DECISIONS, "Performance". No recordings are in the repository.
