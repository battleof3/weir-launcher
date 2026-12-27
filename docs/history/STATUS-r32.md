# Status

Round 32: the fixes for QA rounds 28 and 29, for version 0.6.2 (versionCode 7), the version meant for a real phone. No new feature. Weir (package
`dev.cleanroom.launcher`) is a home-screen launcher built with Android Views, minSdk 26, targetSdk 36. Full check:
`gradle assembleDebug assembleRelease testDebugUnitTest lintDebug` (595 unit tests, 0 failed; lint without errors) and
`tools/spelling.py` (nothing found). The APKs in `app/build/outputs` are built from the round's last commit; the release one is unsigned,
because no release key is kept here. Building, signing and the scripts named below are in `docs/BUILDING.md`. The previous reports are in
`docs/history` (`STATUS-r31.md` for the spelling, `STATUS-r29.md` for the full set of task 011).

## What the build does
Everything edition 2 describes, with:
- **Themes (008, 014, 016):** Default, Daylight, Night, Pure black, Wallpaper tint, Paper, Frosted glass, Glass, Aero, Skeuomorphic, Hive,
  Cat café, each in light and dark. "Light or dark" is kept per theme: Light, Dark, Follow the system, Day and night. A dot button action
  and a quick settings tile flip it. 28 matching wallpapers. 21 accents, and up to three from the wallpaper.
- **Movement (017):** lists pulled past an end follow the finger and spring back (on by default). Parallax while scrolling, per theme, and
  parallax with tilt, Subtle or Full (both off by default).
- **Strip companions (018):** Off, the theme's own, or one of ten small characters. Off by default.
- **Clock (008 B):** layouts Standard, Big, One line, Analog, Glance; next alarm, battery, steps, screen time.
- **Icons (010, 013, 015, 016):** any installed pack, plates, sticky notes, category icons, an icon of its own for any app. The Icons screen
  gets and updates Arcticons. `-PnoInstaller`, `-PnoSteps`, `-PnoScreenTime`, `-PnoSms` leave parts out.
- **Settings:** every choice, explanation and question opens in the page; settings are a task of their own in the recent apps.
- **Start:** Home's first frame is Home, with its favorites, icons, plates, strip, dot button and top area in place. 0.5.0 showed the
  wallpaper first.

## QA rounds 28 and 29, item by item
"Still there" is what was found before the fix; round 28's items had been seen on 0.6.0. Pictures are in `docs/screenshots/032`.

### Failures
| Item | Still there | Now |
|---|---|---|
| 011 T8, crash in the random input (r28 p1) | yes, in the code: Kotlin's `toList()` on a set of weak references looks at the size, then takes the first element, which the collector may have removed | `WeakSet` asks before every step. `WeakSetTest` fails with the old code. The same pattern was in two more places (open dialogs, icon users), all changed. 250,000 random events (seeds 1, 2, 3, 4 and 6, half with everything on; seed 4 crashed 0.6.0): 0 crashes, 0 "not responding" of the launcher |
| Requests with weather off (r28 p2 F1) | yes | the place row is disabled with weather off and says why; nothing typed is sent. `WeatherOffTest`; tapping the row and typing on a release build: 0 packets, no connection: `27-place-row-with-weather-off` |
| 018 T5, the snapped Cat (r29 p1 F1) | yes; from the r27 fix | it goes on to its place while the finger rests. `CatDragTest` has both cases and fails without the fix. Both cases 3 of 3 with the strip on the right and on the left |
| 011 T5, memory after the session (r28 p1) | yes | measured as answer 019 says; the closed icon chooser kept 7 MB of icons, fixed. See "Memory over a session" |
| 011 T8a, two faults without 30 tries (r28 p1) | not reproduced | status bar at rest after a start: hidden in 40 of 40 (20 of them with six busy loops). Preview after a work profile's removal: 32 of 32 without a blank frame (`tools/r26_profile_blank.sh`) |
| 011 T10, "isn't responding" once (r28 p1) | not reproduced | see "The first frame" |
| 011 T11, strict checks (r28 p1) | yes, 3 lines in debug builds | 0 lines: the debug settings are read on a thread |
| 012 D, scroll position after a kill (r28 p1) | yes | kept, 2 of 2 on a release build: `3-wallpaper-scroll-kill-before-after` |
| 09 §1, media at 540 dpi (r28 p1), title at 480 and 500 dpi (p1, p4a) | yes | below 400 dp of width the controls take a second row: `1-media-480-500-540-before-after` |
| SECURITY.md without versions (r28 p2 F2) | yes | lists 47 runtime dependencies with their versions |
| First Home of a process draws Glance smaller (r28 p2 F3) | yes | full size in the first frame, 3 of 3 |
| 02 §10, app list with a screen reader (r28 p4a) | yes | a button "Open app list" while touch exploration is on: 3 of 3, first row focused. Node tree read, not listened to |
| 004 T24, T25, T26, swipe indicators (r28 p4a) | yes | they stay for the whole drag: `01-swipe-indicators-default-glass-paper` |
| 004 T29, animations off (r28 p4a) | the enlarged row was not seen here | rows ask the system's setting and end at rest size; a test sets the state and fails without the fix |
| 006 T7, paused media (r28 p4a) | yes | the ten minutes count from the pause, also over a restart: `2-pause-before-after` |
| 007 T3, debug test theme (r28 p4b) | yes | one list of themes; its row shows it |
| Agenda lines added while the launcher was not running (r29 p1 O6) | yes, 0 of 10 | shown in 10 of 10 starts: `21-agenda-added-while-stopped` |

### Visual and layout
| Item | Still there | Now |
|---|---|---|
| Line pack invisible on light themes (r28 p1) | yes: one blue icon made the whole pack "many colors" | packs are judged icon by icon, also those chosen before the update: `20-line-pack-light-theme-after-update` |
| Moved row over the strip (r28 p4a) | yes | stops at the strip's column: `02-strip-left-and-rtl` |
| Favorites cut along a line (r28 p4a, p4b 12) | yes | they fade over 48 dp: `25-soft-ends-scrolled` (as built), `03-04-soft-ends-held-rest-end` |
| Calendar widget off center (r28 p4a) | yes | equal sides: `05-calendar-widget-before-after` |
| Dark text shadow on the light list, once (r28 p4a) | 0 of 10 | a row kept aside takes the theme when it comes back; a test fails without the fix |
| Test theme's strip letters and dot (r28 p4b 1, 8) | yes | 3.8 to 4:1, a dark dot: `10-test-theme-strip-and-dot` |
| Lower edge of the veil (r28 p4b 2) | yes | ends along a curve of 160 dp: `07-veil-end-before-after` |
| White band below the dimming (r28 p4b 3) | no, gone since the r27 fix | |
| Weather card moves down (r28 p4b 4) | yes | laid out for the status bar from its first frame (Android 11 and later) |
| Rows and media card when a favorite is added or removed (r28 p4b 5, 6) | yes, both | they move together: `22-favorite-added-with-media`, `23-favorite-removed-with-media` |
| Weather missing in the first frame after a start (r28 p4b 7) | yes | in its final place in 10 of 10 starts |
| Icon chooser's title (r28 p4b 9) | yes | where the settings have theirs: `8-icon-chooser-title-before-after-settings` |
| Accent swatches alike (r28 p4b 10) | yes | **kept**, a question for the spec team (QUESTIONS 1) |
| Glance's alarm on two lines (r28 p4b 11) | yes | one line: `10-glance-alarm-one-line-before-after` |
| Dot menu see-through in Daylight and Night (r28 p4b 13) | yes | solid, except in the see-through themes: `08-dot-menu-daylight-before-after` |
| Dot button's shadow cut (r29 p1 1) | yes | whole: `06-dot-shadow-before-after` |
| Glass's pane outline crosses date and clock (r29 p1 2) | yes | **kept**: the pane is part of the wallpaper (016 B1) and its remedy is in place (017 T24) |
| The companion and the strip's panel (answer 018) | the Pencil could touch the panel's side | with the four panel themes in both variants, dot button on the strip's edge, the other edge and off: 2.0 dp above the panel; beside Skeuomorphic's groove 1.5 dp: `24-pencil-clear-of-panels` |

Right-to-left (forced, mirrored in the picture), 3-button navigation and animations off, over the merged build: Home, its soft ends, a held swipe, the list, the
options sheet and the dot button's menu are right: `26-right-to-left-and-3-buttons`. The dot button's menu was not opened with the real 3-button bar.

### Usability and accessibility
| Item | Now |
|---|---|
| Frames while a finger rests on Home (r27 p2, answer 018 §2) | **found**: 1,007 to 1,013 frames in 30 s when the finger holds a pull on the favorites and springy ends are off. The platform's edge effect asks for a frame as long as the pull is held. Now 0, with the probe on and off |
| Top area appears without a fade in 4 of 12 (r28 p4a) | fades in 12 of 12 |
| Gap for a few frames when a favorite is removed with animations off (r28 p4a) | done in one frame |
| Unnamed full-area nodes in the panels (r28 p4a) | hidden from screen readers; the agenda area has a name |
| Debug sentence in the release resources (r28 p2 O1) | only in debug builds |
| Location access taken away is not said (r28 p2 O2) | the row says so: `6-location-access-missing-and-back` |
| Kept, with the reason in DECISIONS | the companion not drawn without room (018 B3), back gesture at the strip's upper part, picker without letter headings, weather card without a temperature, small clock at a small set height, the note after a failed download, the weekly check after an install, the contacts question, the Cat sliding between steps (018 B4), panels' small movement (017 A4) |

Found on the way: the first version of the soft ends drew the whole list as one picture on every frame and ended the emulator's graphics within 30 s with
everything on (0.6.1 did not). Now only two narrow bands are drawn apart, without a gradient; the final build stayed up in 3 of 3 runs of ten starts, where the first version ended each time. The benches had asked for Glass's wallpaper by a name the
launcher doesn't know, so "everything on" was measured without the moving wallpaper in round 30; corrected.

## The first frame ("isn't responding", 011 T10)
**Nothing in the launcher explains the dialog.** From the process's start to the first frame on the screen, release build, one emulator and nothing else running, medians of 10 cold starts
from a system trace (`tools/first_frame.py`), ms:

| | Default | Everything on (Glass) | Default, 8 busy loops | Everything on, 8 busy loops |
|---|---|---|---|---|
| First frame | 249 (226-272) | 224 (206-244) | 584 (458-694) | 602 (415-1024) |
| Main thread: ran / ready without a processor / slept | 74 / 16 / 160 | 146 / 15 / 58 | 65 / 254 / 233 | 77 / 265 / 270 |
| Render thread: ran / ready without a processor | 146 / 7 | 162 / 11 | 61 / 185 | 63 / 244 |
| of it, setting up the graphics (EGL) | 50 | 51 | 178 | 164 |
| of it, drawing and handing over the frame (`eglSwapBuffers` in the first two columns: 100 and 117) | 110 | 128 | 154 | 164 |
| Launcher's own code, application's start to finished views | 27 | 35 | 85 | 91 |

- **The launcher's own share** up to finished views is about a tenth to a sixth of the time. Then the views are measured and drawn on the main thread, which also waits for the render thread to set up the graphics. The
  render thread's time is the emulator's graphics in software: a phone's graphics chip does that part.
- **On a busy device** both threads mostly wait for a processor. The slowest of the 40 starts took 1.0 s; the system shows the dialog after 5 s.
- **Shortened:** nothing. What can come later comes after the first frame already (DECISIONS, "Start-up"), and taking the rest out would show a Home without its content first.

## The slow rise of the Java heap (QA r28 p1)
**A leak, fixed.** Home notes for each of its layers what screen readers and the keyboard had there before a panel covered it. A companion's trail is
such a layer for a moment; its note, and with it the trail and its buffers, stayed for good. A heap dump after 80 minutes of use held 244 trails. The
notes hold the layers weakly now. Release builds, Glass dark with clock, agenda, weather, media, the theme's companion and parallax; a cycle is about three minutes
of use and one of rest; "in use" is the platform's figure for the Java heap after two forced collections:

| | After the first use | Then |
|---|---|---|
| Before the fix | 8.5 MB (cycle 8) | 8.7, 8.9, 9.1, 9.4, 9.6, 9.7, 9.9, 10.2 (cycle 16) |
| After the fix | 6.7 MB (cycle 1) | 6.7, 6.8, 6.8, 6.8, 6.8, 6.9, 6.9, 6.8, 6.8 (cycle 10) |

Between collections the reading goes up and down by some megabytes in both; that part was only not collected yet.

## Memory over a session (011 T5 and T8, answer 019)
Three sessions of `tools/session.py` on this release build, side by side on three emulators as answer 019 allows, 27 December. Each ran in one process and had
done all 76 items of B1's list after round 4. Total PSS in MB; "R4" to "R9" are the readings after those rounds:

| Session | Process | Longest round | Start | R4 | R5 | R6 | R7 | R8 | R9 | Median R7 to R9 against R4 to R6 |
|---|---|---|---|---|---|---|---|---|---|---|
| Default | 4933 | 20.5 min | 60.1 | 115.4 | 116.5 | 115.2 | 120.8 | 117.0 | 120.6 | +4.4 %, met |
| Everything on | 5337 | 17.1 min | 61.3 | 114.1 | 116.2 | 122.3 | 121.1 | 126.6 | 125.4 | +7.9 %, so three more rounds: 125.8, 127.9, 128.5; +1.9 %, met |
| Cat café light, strip on the left, force-RTL | 4876 | 17.0 min | 65.6 | 112.8 | 115.4 | 119.3 | 117.1 | 112.6 | 115.3 | -0.1 %, met |

**T5 is met in all three, and with it the session part of T8:** no crash, no "isn't responding", no lost focus and no ended process in 30 rounds. "Everything on" still rose slowly to the end
(116 to 128 MB from round 5 to 12); it is the closest to the limit.

**Two causes in the launcher were found with earlier runs of the same three sessions, and fixed:**

| Run | Session | Process | Start | Readings from R4 on | Result |
|---|---|---|---|---|---|
| 1, before both changes | Default | 11642 | 59.1 | 121.3, 119.6, 133.8, 142.5, 128.5, 133.8 (then, out of the count: 135.6, 151.0, 156.0) | +10.3 %, missed |
| | Everything on | 18916 | 62.2 | 121.2, 135.3, 135.2, 125.6, 134.4, 135.6 | -0.6 %, met |
| | Cat café | 13457 | 64.7 | 116.3, 121.6, 133.4, 124.5, 123.3, 146.8 | +2.3 %, met |
| 2, chooser fixed | Default | 4784 | 61.0 | 126.2, 125.4, 126.7, 132.1, 130.1, 135.9 | +4.7 %, met |
| | Everything on | 5251 | 62.5 | 125.7, 128.3, 136.5, 137.1, 140.7, 130.3, 146.9, 144.1, 148.3 | +6.9 %, then +7.1 %, missed |
| | Cat café | 4907 | 66.8 | 118.8, 125.4, 130.8, 126.7, 126.1, 126.4 | +0.8 %, met |

- **The icon chooser.** Closed, it still held the last page of icons it had shown (95 icons, 6.9 MB, and 125 views) until Home was built again: a list that isn't laid
  out any more keeps its cells, though its contents were emptied. It lets them go now (`DropCellsTest`). No other closed panel holds more than a few rows.
- **The strip's leaning letters.** The platform keeps an entry for every letter at every angle it was ever drawn at and never empties that store. With free angles each
  scrubbing left about 330 KB more; it held 14 MB after five rounds. The letters lean by whole degrees now (`StripLeanTest`; `28-strip-letters-lean-before-after`): 13 KB a scrubbing and falling.
  What else fills that store levels off: the twelve themes add 90 to 396 KB each when first shown, 43 to 137 KB the second time.
- **Is there more?** The platform's allocation profiler ran along in both grown processes. Of 12.9 GB and 51 GB allocated in two and four and a half rounds, 42 and 53 MB were still held: the app icons (24 MB,
  replacing the ones before), plates, and the platform's own caches for letters and text. The launcher's own objects were the same in number three rounds later.
- In run 1 the script stopped once by an error of its own ("Everything on", first reading) and went on in the same process five minutes later.

## Open or unverified items
| Item | Source | State |
|---|---|---|
| "Weir isn't responding", once 6 s after a start | 011 T10 (QA r28 p1) | not seen again: 88 counted and 40 traced cold starts of this build, 20 of them with eight busy loops, and three sessions of 9 to 12 rounds. See "The first frame" |
| Pencil below or beside the last letter in Glass, Frosted glass and Aero | 018 T10 | neither place has room on 1080 x 2400 with any position of the dot button, so it rests above the marker; beside was seen in Skeuomorphic |
| Real gesture-bar and 3-button heights with the Pencil below the strip | 018 T10 | emulator only |
| A player that keeps updating its position while paused | 006 T7 | each update starts the ten minutes anew when the launcher finds the session paused; players don't normally do that |
| Icon seen as a gray disc for one frame when a favorite is removed with animations off (1 of 6 in QA r28 p4a) | 004 | cause found by reading the code and fixed (the leaving row keeps its icon); not reproduced before |
| Contacts question on screen after a scripted "sam" (QA r28 p1) | 07 §2.1 | seen once by QA, 0 of 6 in its repeats; typing in search asks once, as the text says |
| 004 T11 | QA r28 p4a | left as it is; a later task settles it |
| Cold start, median 250 ms | 011 T1 | **missed on the emulator**: 273 to 276 ms in this round. The limit stays; the spec team repeats it on a phone |
| Single cold starts over 350 ms | 011 T1 | rare and not repeatable here, see T1; every start after a restart |
| Focus mark on the notification panel | 016 E | looked at, not measured |
| "#" on the strip over a busy wallpaper; the enlarged letters over app names | seen in this round | faint in places; unchanged |
| Icon chooser: its first opening takes noticeably longer than later ones | seen in this round | the pack's list is read then; unchanged |
| Real weather services and GitHub in the traffic check | 011 T17 | for the spec team |
| Processor time with tilt | 017 T19 | 41 to 56 s for 60 s of movement; the limit is 3 s more than off. The emulator draws in software, and one full-screen layer is more than the limit |
| Frames while scrubbing with the Pencil | 018 T18 | over the limit on the emulator (QA r27: +7.5 points of late frames); a phone has to judge. Not worked on. Not worse than 0.6.0: 35.1 ms of processor time a frame against 36.4 (7 interleaved rounds) |
| Speed of the Pencil's fall | 018 T10 | from positions and unit tests |
| Starts where Home blinks | QA r27 p2 | not seen in 9 recorded starts with a changed accent (a tenth recording ended too early), nor in the 64 of round 29 |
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
| Flank letters of the wide bulge over light app rows | 013 T9 | readable by their shadow, faint over busy icons |
| Real icon packs other than the test packs | 013 T3 | none can be installed here; a 16,000-icon test pack was used |

## Measurements (27 December, all after the machine's restart; against 0.6.1, e319ecf, interleaved, nothing else running)
| Cold start, ms, median (standard deviation) | Starts each | 0.6.1: first frame | Home | 0.6.2: first frame | Home |
|---|---|---|---|---|---|
| Default, untouched | 52 | 272.5 (11.4) | 246 | 274.5 (9.2) | 248 |
| Clock, weather, agenda | 32 | 278 (11.2) | 251 | 275.5 (8.0) | 248.5 |
| Everything on (Glass) | 8 / 4 | 268.5 (21.4) | 242.5 | 273.5 (19.2) | 247.5 |

No difference beyond the spread. In "Everything on" the system starts the process again by itself for the notifications, so few starts count. Round 31's figures (350 ms and more) came from the machine before its restart and can't be compared.

| Memory, PSS 15 s after Home, MB, medians of 6 | 0.6.1 | 0.6.2 |
|---|---|---|
| Default, untouched | 80.1 | 80.1 |
| Previews and media | 82.5 | 82.6 |

After hours of use the difference is larger, see "Memory over a session".

**Size:** release APK 2,021,427 bytes unsigned (0.6.1: 2,014,015; +7,412, reason in DECISIONS).
**Tests:** 595 unit tests, 0 failed; lint without errors.
