# Status

Round 36: task 023, which finishes version 0.8.0 (versionCode 11), and two leftovers of round 35. Weir (package
`dev.cleanroom.launcher`) is a home-screen launcher built with Android Views, minSdk 26, targetSdk 36. Full check:
`gradle assembleDebug assembleRelease testDebugUnitTest lintDebug` (651 unit tests, 0 failed; lint without errors) and
`tools/spelling.py` (nothing found). The APKs in `app/build/outputs` are built from the round's last commit; the release one is unsigned,
because no release key is kept here. Building, signing and the scripts named below are in `docs/BUILDING.md`. The previous reports are in
`docs/history` (`STATUS-r35.md` for the results of tasks 020, 021 and 022).

## What the build does
Everything edition 2 describes, with:
- **Themes (008, 014, 016):** Default, Daylight, Night, Pure black, Wallpaper tint, Paper, Frosted glass, Glass, Aero, Skeuomorphic, Hive,
  Cat café, each in light and dark. "Light or dark" is kept per theme: Light, Dark, Follow the system, Day and night. A dot button action
  and a quick settings tile flip it. 28 matching wallpapers. 21 accents, and up to three from the wallpaper.
- **Movement (017):** lists pulled past an end follow the finger and spring back (on by default). Parallax while scrolling, per theme, and
  parallax with tilt, Subtle or Full (both off by default).
- **Strip companions (018):** Off, the theme's own, or one of ten small characters. Off by default.
- **Media controls (006, 019):** the cover whole in its own shape, title and artist beside it, previous, play or pause and next below them (jumps back and forward where a player offers only those, dimmed where it offers neither for the moment), straight on the wallpaper
  without a background. Shown above the favorites while something plays and ten minutes after a pause.
- **Home (020):** favorites low on the screen (default), in one block with the clock, or below a top area of a set height. Rows of 60 dp with 40 dp icons.
- **Letter strip (020, 023):** Larger (default) or Compact. The strip opens up with the finger: the selected letter comes out to 40% of the width at most, its neighbors move 77 dp apart, and the letters lean toward the finger, each a little differently, by 24 degrees at most. Letter travel, Letter spread and Letter tilt change these.
- **Search results (021):** from the top (default) or from the bottom, upward from the field.
- **Clock (008 B):** layouts Standard, Big, One line, Analog, Glance; next alarm, battery, steps, screen time.
- **Icons (010, 013, 015, 016):** any installed pack, plates, sticky notes, category icons, an icon of its own for any app. The Icons screen
  gets and updates Arcticons. `-PnoInstaller`, `-PnoSteps`, `-PnoScreenTime`, `-PnoSms` leave parts out.
- **Settings:** every choice, explanation and question opens in the page; settings are a task of their own in the recent apps.
- **Start:** Home's first frame is Home, with its favorites, icons, plates, strip, dot button and top area in place. 0.5.0 showed the
  wallpaper first.

## This round, item by item
**For the owner (T9):** `~/owner-sheets/letters-023-light.png` and `~/owner-sheets/letters-023-dark.png`, not in git. Each has Larger above and Compact below, with the finger 0, 30, 60, 120 and 250 dp out, near the top and near the bottom.
(`letter-tilt.png` beside them is round 35's and out of date.) The owner's pictures in `docs/screenshots/035` show the strip at rest only; nothing in them changed, so they stay. All numbers to adjust are in `ui/StripTuning.kt`.

**Task 023.** Places, sizes, angles and opacity were read from the strip as drawn (the debug build's held touch) and checked by a script, and the screenshots were looked at. With a real gesture bar unless said otherwise.

| Criterion | Result |
|---|---|
| T1 | **met**, both sizes: Larger 72, 106, 141, 145 and 145 dp, Compact 26, 61, 95, 155 and 155 (d = 0, 30, 60, 120, 250); 3 letters on each side bend at d = 0, 7 at the cap; neighbors 24, 49, 77, 77, 77 dp apart with Larger, 17, 28, 50, 77, 77 with Compact; size 2.0; readable at 130 dp too |
| T2 | **met** in 180 of 180 states: 320 x 711, 360 x 800 and 360 x 640 dp with 3 buttons, 432 dp with 3 buttons, the other edge, the strip on the left, right-to-left with either edge; 40% of the width everywhere, 70 dp apart on 640 dp. `023-small-screens-3-buttons`, `023-right-to-left-and-picker` |
| T3 | **met**: the selected letter and two on each side whole at the first, second, middle, last but one and last entry; a slow scrub at 250 dp selects all 29 entries once, in order, with both sizes |
| T4 | **met**: 10 of 10 letters nearest to M turn toward the aim point (8 or more asked); at most 24 degrees. The unit tests check direction, limits, the smooth start and the fixed own amounts |
| T5 | **met** in the recording's frames (the emulator draws in software, so lag has to be judged on a phone); unit tests check that nothing jumps. Animations off: every angle 0, travel and spread hold |
| T6 | **met**: all three at the low and at the top end on the device, each alone in the unit tests; values survive a restart; previews looked at. `023-settings` |
| T7 | **met** in stills in Frosted glass, Glass and Aero. `023-panel-aero-first-middle-last` |
| T8 | 020 T15 to T17, T19, T27 and T28 as above and in the picker; T20: Bee and Pencil in Default, Cat in Glass at five distances, looked at with Larger; T21: by the unit tests for the button's area, taps not repeated; T24 and T25: "Measurements" |
| Settings | found by "travel", "spread" and "tilt"; keyboard steps, "Back to", 48 dp of touch height checked; the spoken value is set but wasn't listened to |

**A keyboard's suggestions bar nobody reports (021 C1):** closed as told, no fixed room; noted in DECISIONS as a known limit.

**Missed frames while typing (021 T20):** the cause of what could be found is task 020's commit `be9d1cc`. Its rows in search have two heights, 60 dp for the first result with its second line and 52 for the others (0.7.0: one height for all). A row used again for another
result then changes its height and is laid out once more: about 670 frames in a run instead of 620. A trial with one height for all rows brought it back to 627. The share of missed frames hardly depends on it, though (31.2% as it is, 31.3% in the trial, 30.5% in 0.7.0), so the heights,
which the owner approved, stay. The 1.8 points of round 35 were not seen again; see "Measurements".

**The missing favorites of round 35: how it came about.** Seen twice, both times on Home a few seconds after the state had been written from outside. For the testers:
1. Common to both: the emulator at 1080 x 2400, the launcher as the home app with notification access allowed (`cmd notification allow_listener`), the sample apps installed, the image's own apps mostly disabled with `pm disable-user`. The six favorites, in this order: Photos, Weather, Notes, Mail, Camera, Wallet
   (`dev.cleanroom.sample.s42`, `s27`, `s18`, `s17`, `s04`, `s45`). They were written by the `tools/state.py` of commit `64fa7cc` (`git show 64fa7cc:tools/state.py`), which stops the launcher, deletes the rows of the favorites table in `launcher.db` and inserts them one by one, each a write of its own.
2. **0.7.0 (`5c308c0`, release build), 1 of 6 shown (Photos):** `adb uninstall`, `adb install -g`, home role and notification access given, then `adb install -r -d -g` of the same APK, `state.py fav=<the six> top_content=clock media_on_home=true light_dark=default=dark`, Home, 2.5 s, a tap at 540,60, 0.6 s, picture. It was the first
   start with stored favorites after the install.
3. **0.8.0 (round 35's last release build), 5 of 6 shown (no Wallet):** no fresh install. The media helper was playing "Riverside Morning". The state was written for dark and light Default before, each time complete, then `state.py fav=<the six> top_content=clock media_on_home=true theme=paper light_dark=paper=light`, Home, 2.5 s, the tap, 0.6 s. The Paper pictures
   taken then lack Wallet. The next three starts written the same way had all six.
4. What is stored was not read while rows were missing, so it isn't known whether the database or only the screen lacked them. Repeating both ways, also with starts and other writers in between, gave six of six in all 68 tries.

## Open or unverified items
| Item | Source | State |
|---|---|---|
| How the strip feels under a finger: lag, the tilt's changes while scrubbing | 023 T5 | the emulator draws in software; for the owner's phone |
| The three new sliders and their previews with a screen reader | 023 E | names and values are set, not listened to |
| Following the keyboard on Android 10 and earlier | 021 C2 | our own path was run through a debug switch; what those versions really report is not verified |
| A real keyboard with a number row, a split or a floating mode | 021 C1 | only the test keyboard and the image's own one were used |
| A screen reader on the results from the bottom | 021 T16 | the order was read and walked with the probe, not listened to |
| Favorites without their last rows after `tools/state.py` | round 35 | twice, 0 in 68 tries after it; the exact steps are above. Probably the tool, which wrote row by row; it writes in one step now. Not proven |
| "Not responding" right after a start with everything on, on an overloaded computer | seen in an earlier round | **open**. While a second emulator ran a session and the computer was swapping, 0.7.0 had 5 in 20 starts and 0.6.2, in turn with it, 0 in 20 (one more run of ten had 5, and one came while taking pictures). The traces show the launcher waiting for the emulator's graphics on the computer. Not repeated since: 0 in 30 for each version on the quiet machine, 0 in 18 and 17 with 9 of 12 processors kept busy. The longest drawing after a start is the same in both, 1.5 s (8 starts each; Glass drawn in software). So no cause in the new version was found, but it isn't ruled out |
| The five earlier "favorites missing after a start" | QA r30 p1 | not reproduced by QA in 30 of 30 starts; its own two-step database writes may explain them |
| An emulator went away twice while pictures were taken | seen in an earlier round | **open**: both times with the build from before this round, one favorite and a low set height; no message in its log. The same step repeated once with each build: it stayed. Not known whether the drawing had to do with it |
| Pencil below or beside the last letter in Glass, Frosted glass and Aero | 018 T10 | neither place has room on 1080 x 2400 with any position of the dot button, so it rests above the marker; beside was seen in Skeuomorphic |
| Real gesture-bar and 3-button heights with the Pencil below the strip | 018 T10 | emulator only |
| A player that keeps updating its position while paused | 006 T7 | each update starts the ten minutes anew when the launcher finds the session paused; players don't normally do that |
| Contacts question on screen after a scripted "sam" (QA r28 p1) | 07 §2.1 | seen once by QA, 0 of 6 in its repeats; typing in search asks once, as the text says |
| 004 T11 | QA r28 p4a | left as it is; a later task settles it |
| Cold start, median 250 ms | 011 T1 | **missed on the emulator**: 273 to 276 ms in round 32, 320 in round 33 on a slower computer, the same as 0.6.2. The limit stays; the spec team repeats it on a phone |
| Single cold starts over 350 ms | 011 T1 | rare and not repeatable here, see T1; every start after a restart |
| Focus mark on the notification panel | 016 E | looked at, not measured |
| "#" on the strip over a busy wallpaper; the enlarged letters over app names | seen in an earlier round | faint in places; unchanged |
| Icon chooser: its first opening takes noticeably longer than later ones | seen in an earlier round | the pack's list is read then; unchanged |
| Real weather services and GitHub in the traffic check | 011 T17 | for the spec team |
| Processor time with tilt | 017 T19 | 41 to 56 s for 60 s of movement; the limit is 3 s more than off. The emulator draws in software, and one full-screen layer is more than the limit |
| Frames while scrubbing with the Pencil | 018 T18 | over the limit on the emulator (QA r27: +7.5 points of late frames); a phone has to judge. Not worked on. Not worse than 0.6.0: 35.1 ms of processor time a frame against 36.4 (7 interleaved rounds) |
| Speed of the Pencil's fall | 018 T10 | from positions and unit tests |
| Frosted glass with a full agenda | 018 B3 | no room for the resting companion above the strip, so it isn't drawn; B3 allows it |
| Frame time while moving in Glass and Aero | 017 T20 | 90th percentile +100 and +19 ms (limit 2; runs of the same state differ by about 25). Simplifying did not bring it near the limit |
| Battery and frame times on a phone | 017 T20a, 018 T18 | not verifiable here |
| Discs in search results on the first start after an update | QA r25 | kept; search doesn't wait for icons |
| Glass, Frosted glass and Aero on a real GPU | 008 T6, 016 T20 | not measured |
| Tips of Glass's diamond button | 016 T6 | the outer 4 dp of each tip don't react to touch |
| Aero's bent strip | 016 B2 | shadow in five steps and inner highlight only at the top; behind sheets there is blur but no added saturation |
| Listening to wallpaper colors on Android 8.0 | round 26 | the listener is now made only from 8.1 on; not run there |
| Follow the system left out on Android 8 and 9 | 014 T6 | unit test only |
| Icon chooser grid's scrolling with plates | 015 E | not measured |
| TalkBack on the new rows, the tile and the flip message | 014 T23, 015 T14 | names and states come from the shared rows; not listened to |
| Real Arcticons listing | 010 | can't be reached here; QA r22 checked it on fbfbc60 (P4) |
| Profile removal on Android versions other than 14 | 06 §9 | not run; the refresh does no harm where the system keeps its list |
| Real step sensor | 008 T13b | not verifiable on the emulator |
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
| Letters of the bulge over app names, Compact's above all | 013 T9, 023 | readable by their shadow, faint over busy icons |
| Real icon packs other than the test packs | 013 T3 | none can be installed here; a 16,000-icon test pack was used |


## Measurements (28 December, release builds, against 5c308c0 (0.7.0), interleaved, one emulator, no build running)
| | 0.7.0 | this build |
|---|---|---|
| Cold start, ms, median (range), 42 starts each, order swapped halfway | 291.5 (270-315) | 298.5 (274-339) |
| The same once more, three builds in rotating order, 30 starts each: median, mean | 296.0, 300.7 | 299.5, 300.0 |
| Memory, PSS 15 s after Home, Default, MB, median of 6 | 79.0 | 78.7 |
| Memory, previews and media, MB, median of 6 | 84.2 | 84.5 |
| Release APK, unsigned, bytes | 2,026,991 | 2,061,267 (+34 KB; 6 KB of it this round) |

Cold start: 3.5 to 7 ms (1 to 2%) more than 0.7.0 by the medians, less than one start differs from the next. It doesn't come from this round: a build from the middle of round 35 (`73f0cb7`) had 305.5 in the second run (24 starts). See DECISIONS.

**Scrubbing (020 T24, T25)**, blocks of 20 s, median:
| | 90% of frames within, ms | Missed, % | Memory after, MB |
|---|---|---|---|
| Default, finger at the strip: 0.7.0 / this build / tilt at 36 degrees (5 blocks) | 48 / 48 / 48 | 24.1 / 20.2 / 20.1 | 91.2 / 83.0 / 83.0 |
| Glass, finger at the strip: 0.7.0 / this build (5 blocks) | 53 / 53 | 30.6 / 29.0 | 90.7 / 77.7 |
| Default, finger well inside the screen: 0.7.0 / this build (4 blocks) | 48 / 48 | 25.8 / 19.9 | |
| Glass, finger well inside the screen: 0.7.0 / this build (4 blocks) | 65 / 59 | 44.1 / 36.9 | |

T24 and T25 are met in Default and in Glass. An earlier run of five blocks in Glass had 27.4 and 27.6% missed; so Glass is no worse than 0.7.0, and how much better differs from run to run.

**Typing in search from the top (021 T20):** missed frames 30.5% in 0.7.0 and 31.2% now (3 blocks), 30.3 and 30.9% in an earlier run (2 blocks): 0.6 to 0.7 points more, limit 1: **met**. The median frame takes 22 ms instead of 18.

**The session with everything on** (86 minutes) was not repeated in this round; round 35's result is in `docs/history/STATUS-r35.md`.
