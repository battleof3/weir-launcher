# Status

Round 30, a small fix round: QA round 27 (three parts, made with 0.5.0). Version 0.6.1 (versionCode 6). No feature is new. The lead did it
alone. Weir (package `dev.cleanroom.launcher`) is a home-screen launcher built with Android Views, minSdk 26, targetSdk 36. Full check:
`gradle assembleDebug assembleRelease testDebugUnitTest lintDebug` (555 unit tests, 0 failed; lint without errors). The APKs in
`app/build/outputs` are built from the round's last commit; the release one is unsigned, because no release key is kept here. Building, signing
and the scripts named below are in `docs/BUILDING.md`. The previous report is `docs/history/STATUS-r29.md`.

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

## QA round 27, item by item
"Still there" means seen or measured in 0.6.0 (9723c4f) before the fix, or found unchanged in its code.

| Item | In 0.6.0 | Now |
|---|---|---|
| 017 T4a, T7, V1: a plate behind full-color icons with a parallax switch on | still there | Gone. A plate is drawn only under icons that have one. Every theme and variant looked at with the switches off, scrolling, tilt, both, and held at the ends (`030/glass-dark-off-scroll-tilt-both-held`); line icons keep their plates (`030/line-icons-largest-held`) |
| 017 T4b: a shifted panel without 2 units to spare | still there | Text, icon and plate keep 2 units, also at Largest. In Glass and Aero the rows' panels therefore move less |
| 017 T24, V2: the date in dark Glass, 2.6 to 3.0:1 | still there (2.88) | At 4.5:1 or more in all 13 states, on Home and in the list. `tools/parallax_matrix.py`: 22 looks, about 50,000 readings, none below target; six looks more with line icons at Largest. Glass, Aero, Frosted glass and Skeuomorphic were read again after the last change to the panels |
| 017 T22: Glass starts 10 to 15 ms slower | gone with round 29's start-up work | Home complete is earlier than in 0.5.0 with the switches off and with all on, in both series of each. The system's own time for the first frame is earlier in three of the four; the fourth (all on: 460 against 533 ms) was reversed by its repeat. Table below |
| 014 T2, V4: navigation buttons on the light weather card, 1.6 to 2.4:1 | still there | 5.0 to 5.7:1 in all seven themes (`030/light-card-3-buttons`) |
| V3: agenda titles cut with the strip on the left at Largest | still there | In full; the clock area has the same width whichever edge the strip is on (`030/agenda-largest-strip-left-and-right`) |
| V5: Default's strip letters over a light wallpaper, 3.2:1 | still there | 4.8:1 on white; the star 3.5:1 (`030/default-white-wallpaper`) |
| V6: a bright band below the veil | still there | The veil reaches the bottom edge, with buttons and with the gesture bar |
| 018 T5: jumps of Bee, Cat and Pencil at the change of side, and at pickup | still there | They go around the finger. Frame by frame, both directions, strip on the right and on the left, 6 changes each: at most 20 to 32 dp up or down between two frames (QA: 67 to 82), at least 24 dp from the finger. Pickups at 150 and 300 dp/s: at most 25 dp, or 36 where frames were missed. Sideways pushes, up to 68 dp over 73 ms, are B2's (`030/round-the-finger-*`) |
| 018 T11: the scribble was a straight line at speed | still there | It bends and wavers, also in a scrub at 900 dp/s; unit test for the independence of the frame rate |
| Part 3 V1: the Needle's second thread | still there | One thread, behind it (`030/needle-one-thread`) |
| Part 3 V2: the companion on the strip's panel | still there | 2 dp above it (`030/companion-above-panel`) |
| Part 3: the companion 300 dp away at the first item | still there | It stays by the letter (`030/companion-first-item-far-finger`) |
| Part 3: idle acts with the strip hidden | still there | None in 30 s and no timer, against one act with the strip shown |
| Part 3: over app names in a scrub; not picked up over a row | as 018 B2 and B4 say | kept |
| 017 T19, T20, 018 T18 | a phone has to judge | not worked on; see the open items |
| Part 2: Night's letters, colored lines over real wallpapers, gray swatches, focus on the chosen swatch, contacts question | decided before | kept, reasons in DECISIONS |
| Part 2: frames while a finger rests; a blink at a start | not reproduced | see the open items |

Also checked: right-to-left (really mirrored, `030/glass-right-to-left`), 3-button navigation, the gesture bar, and animations off (nothing shifts).

**Correction to round 29.** `tools/state.py` stored the weather reading under a name the launcher didn't look for, so the start times of the states
"Clock, weather, agenda" and "Glass dark, everything on" were taken without a weather sign. The script is right now; the first of them is measured
again below.

## Criteria of task 011 (measured in round 29 with 0.6.0)
Emulator `phone` (Android 14, 1080x2400, 400 dpi, software drawing), release build unless said.

| | Result |
|---|---|
| T1 start | **median limit of 250 ms missed in every state**: 294 to 308 ms with Home complete in the first frame (322 after a change of look while away). Single starts over 350 ms: none in the states named by A1 except after a restart (1,940 ms; 2,233 before) in the full measurement; in a later one of the final build three of 52 (400 and 440 in Default, 519 with previews), and in a repeat of Default none of 40. In the other looks one run each in three (Aero dark 451, Glass light 378, Cat café dark 359). Compared with 0.5.0 up to 60 % shorter. Table in the previous report |
| T2 later content | met in the recordings: agenda, previews, media and the companion move neither the strip nor the dot button; agenda lines don't move the favorites |
| T3 the rest stays quick | met: no median is more than 5 % longer and no share of missed frames more than one point higher; most are better. Tables in the previous report |
| T4 memory at least 10 % lower | **met**: default 127.9 to 80.9 MB (-37 %), notifications and media 104.6 to 82.8 MB (-21 %) |
| T4a looks of 5b | met: every look is 21 to 60 % below 0.5.0 |
| T5 memory after the session within 10 % | **missed**: default 59.0 to 113.5 MB, everything on 62.0 to 124.8, Cat café 64.3 to 109.8. See below |
| T6 idle, nothing changed | met: 5 minutes with the screen on and 5 with it off: 0 frames, 0 ms, no sensor, wake lock or alarm |
| T6a idle, everything on | met: screen on, 5 minutes: 20 frames, 0.7 s of processor time (the clock and the screen-time tile, once a minute each), the sensor let go 3 s after the start, one alarm that doesn't wake the phone (the agenda's day change). Screen off: nothing |
| T7 size | met: 2,010,495 bytes unsigned; signed 2.03 MB, against 4.37 MB for 0.5.0 |
| T8 sessions and random input | met: four sessions of 35 minutes (default, everything on, Cat café with force-RTL and the strip on the left) and 350,087 random events, about half with everything on: 0 crashes, 0 "not responding". The final build had one session with everything on and 50,000 of the events; the others ran on earlier builds of this round |
| T8a faults seen once or twice | table in the previous report; at least 30 tries each |
| T9 killed in the background | met for every surface of B2: a new process each time, Home back with favorites and settings; settings, Icons and wallpaper screens also from the recent apps |
| T10 changes with a surface open | met: font, display size, language, dark mode, tile on every surface; wallpaper, battery saver and animations on Home, in the list, during a scrub and a companion drag |
| T11 strict checks, leaks | met: a debug session of 35 minutes; only the exceptions in DECISIONS. Heap dump (`tools/heap_count.py`): one Home, one of each controller, one companion, no settings screen |
| T12 bad data | met: every case of `tools/bad_data.py`, and unit tests |
| T13 `docs/SECURITY.md` | written |
| T14, T14a other apps | met: a helper app tried every component with empty, malformed and odd intents, and the closed ones: refused, no crash, no setting changed. The tile on a locked screen: 3 taps flip, nothing opens |
| T15 permissions | met: each taken away while running and all refused from the start: no crash, each feature shows its refused state |
| T16 logs | met: `tools/log_check.py` finds none of the test data's texts in three release logs and one debug log; every line of the launcher's own read |
| T16a backups | met, by the manifest and its rules |
| T16b agenda while locked | met: `029/agenda-after-unlock`; a screen reader finds no entry either |
| T17 traffic | met here: with weather off no packet and no connection in 30 minutes. With weather on (debug, stand-in) only weather requests; with an updatable pack only the shortened weekly check. The real services are for the spec team |
| T18, T18a debug aids, licenses | met: not in the release APK (classes listed after shrinking); debug commands need a system permission |
| T19 keys | met: no key in the repository; a fresh clone made its own keys and built the launcher and the test packs |
| T20 earlier criteria | not re-run as a full set; that is the spec team's |
| T21 update | met: 0.6.0 over 0.5.0, both signed with the old key: settings, favorites, chosen icon and dot actions the same (`029/update-from-0.5.0`) |

**What holds T5 back.** A fresh process starts with empty platform caches; a session through every theme, clock layout and size fills them once.
Native memory really in use: 48 MB after a start, 71.8 after two whole rounds, 70.8 after four, so nothing goes on growing. The 24 MB are letter
pictures (capped by the platform at 10 MB), font sizes, text layouts and drawing buffers, which an app can't empty. The rest of the reading
is memory the system's allocator keeps after use. Before this round's fixes the same session ended at 131 to 142 MB.

**What holds T1 back.** Nothing but the wait for the first complete frame is left in the launcher's own part. The floor of this emulator is
high: a bare activity with one text view (the sample app) needs 484 ms (460 to 545), the launcher 302 (292 to 326), 20 interleaved starts.
0.5.0 reached 310 in the same hour with an empty first frame, and its Home followed later or was complete at 306 to 780 ms, by state.
The same 0.5.0 read 236 ms in round 28, so today's machine is slower by about a third; the comparison counts, not the bare number.
No limit was met with a partial frame. After a restart of the emulator the whole system competes for the processor.


## Open or unverified items
| Item | Source | State |
|---|---|---|
| Cold start, median 250 ms | 011 T1 | **missed on the emulator**: 294 to 308 ms in round 29. The limit stays; the spec team repeats it on a phone |
| Single cold starts over 350 ms | 011 T1 | rare and not repeatable here, see T1; every start after a restart |
| Memory after the 30-minute session | 011 T5 | **missed**: +71 to +101 % in round 29 (59.0 to 113.5 MB in Default). The spec team's answer follows |
| "Weir isn't responding", no focused window | 011 T8a | not reproduced in 62 tries; cause not proven |
| Parts of the random input and of the sessions ran before the round's last fixes | 011 T8 | the last builds differ in memory clean-up, the strip's letter sizes, the pull at a list's end and the dot button's fade |
| Focus mark on the notification panel | 016 E | looked at, not measured |
| "#" on the strip over a busy wallpaper; the enlarged letters over app names | seen in this round | faint in places; unchanged |
| Icon chooser: its first opening takes noticeably longer than later ones | seen in this round | the pack's list is read then; unchanged |
| Real weather services and GitHub in the traffic check | 011 T17 | for the spec team |
| Processor time with tilt | 017 T19 | 41 to 56 s for 60 s of movement; the limit is 3 s more than off. The emulator draws in software, and one full-screen layer is more than the limit |
| Frames while scrubbing with the Pencil | 018 T18 | over the limit on the emulator (QA r27: +7.5 points of late frames); a phone has to judge. Not worked on. Not worse than 0.6.0: 35.1 ms of processor time a frame against 36.4 (7 interleaved rounds) |
| Speed of the Pencil's fall | 018 T10 | from positions and unit tests |
| Frames drawn while a finger rests on Home | QA r27 p2 | QA counted 551 to 997 in 30 s. **Not reproduced:** 0 frames in 8 holds with this build and 0 to 10 in 11 holds of 5 s with 0.5.0; see QUESTIONS |
| Starts where Home blinks | QA r27 p2 | not seen in 9 recorded starts with a changed accent (a tenth recording ended too early), nor in the 64 of round 29 |
| Frosted glass with a full agenda | 018 B3 | no room for the resting companion above the strip, so it isn't drawn; B3 allows it |
| Frame time while moving in Glass and Aero | 017 T20 | 90th percentile +100 and +19 ms (limit 2; runs of the same state differ by about 25). Simplifying did not bring it near the limit |
| Battery and frame times on a phone | 017 T20a, 018 T18 | not verifiable here |
| Discs in search results on the first start after an update | QA r25 | kept; search doesn't wait for icons |
| Glass, Frosted glass and Aero on a real GPU | 008 T6, 016 T20 | not measured |
| Tips of Glass's diamond button | 016 T6 | the outer 4 dp of each tip don't react to touch |
| Aero's bent strip | 016 B2 | shadow in five steps and inner highlight only at the top; behind sheets there is blur but no added saturation |
| Preview blank for a moment after a work profile's removal | QA r23 p1 | frame by frame, 21 valid runs with the old build and 21 with the new one (gestures with animations; animations off; Nav under load) showed no blank in either, so the fix is not proven by a run |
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
| Status bar shown at rest once after a start | 012 T16 | seen once, before the hide was asked again with the focus; cause not proven |

## Latest measurements
Release builds signed with the same measuring key, one emulator, builds interleaved in blocks. **The host was busy with other work (load 8 to 30)**, so
the medians are far above round 29's 300 ms and single starts scatter up to 2.6 s; only the comparison within a line counts. Round 29's full set,
taken on a quiet machine, is in `docs/history/STATUS-r29.md`.

### Cold start, ms, median (range) of 20
"First frame" is the system's number. "Home" is when Home's content was drawn; 0.5.0's first frame was still empty.

| Glass dark with its wallpaper (017 T22) | 0.5.0: first frame | Home | 0.6.1: first frame | Home |
|---|---|---|---|---|
| Movement switches off | 707 (423-1748) | 760 | 524 (325-1087) | 452 |
| the same, repeated | 524 (362-1664) | 552 | 462 (319-1713) | 378 |
| All on | 460 (369-1645) | 524 | 533 (324-855) | 482 |
| the same, repeated | 676 (358-1840) | 730 | 554 (340-2597) | 442 |

| Against 0.6.0 (9723c4f) | 0.6.0: first frame | Home | 0.6.1: first frame | Home |
|---|---|---|---|---|
| Default, untouched | 350 (320-804) | 315 | 362 (325-713) | 321 |
| the same, repeated | 540 (339-935) | 488 | 464 (338-1243) | 384 |
| Clock, weather, agenda (now with weather) | 345 (320-484) | 308 | 350 (327-549) | 314 |

### Memory (PSS 15 s after Home, MB, medians of 6)
| State | 0.6.0 | 0.6.1 |
|---|---|---|
| Default, untouched | 79.0 | 79.0 |
| Previews and media (without the four copies of the notifier) | 79.2 | 79.4 |

### Size
Release APK 2,014,087 bytes unsigned (0.6.0: 2,010,495; +3,592).

### Frames while moving, 0.6.0 / 0.6.1
Glass with parallax while scrolling, scrubbing: late frames 84.7 / 74.5 %, 90th percentile 150 / 150 ms (medians of 5 rounds). The Pencil, scrubbing: late frames
62.0 / 72.2 % and 90th percentile 113 / 105 ms, with single rounds from 53 to 97 %; in a second series of 7 rounds 82.1 / 79.3 %.
