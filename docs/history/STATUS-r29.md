# Status

Round 29, a hardening round: task 011 (speed, stability, security and privacy), answer 017 and QA round 26. Version 0.6.0 (versionCode 5).
No feature is new. The lead did the feedback, the start-up, speed and memory work, the sessions and the measurements; two workers, both on
model `sonnet`, each in its own worktree, did the bad-data cases (B4) and the audit (C). Weir (package `dev.cleanroom.launcher`) is a
home-screen launcher built with Android Views, minSdk 26, targetSdk 36. Full check: `gradle assembleDebug assembleRelease testDebugUnitTest
lintDebug` (552 unit tests, 0 failed; lint without errors). The APKs in `app/build/outputs` are built from the round's last commit; the
release one is unsigned, because no release key is kept here. Building, signing and the scripts named below are in `docs/BUILDING.md`. The previous
report is `docs/history/STATUS-r28.md`.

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

## Found and fixed in this round
| Fault | Found by | Fix |
|---|---|---|
| The emulator ended in Glass when the dot button was held | QA r26 p4 | the halo's five-color gradient went to the graphics process and ended it; it is drawn from a picture now. 84 presses, 0 deaths |
| "Weir isn't responding", no focused window, twice | QA r26 p1 | the steps repeated 30 times with the old build and 32 with this one (load 6 to 16): not seen again, cause not proven |
| Home without its favorites, an empty frame, late icons at a cold start | rounds 22 to 28 | Home was shown before its content was read. The first frame waits for it now: 32 recorded starts, and 32 more right after a change of look, every one complete from the first frame |
| Icons of the previous theme after a switch | rounds 22, 27 | saved icons could outlive their style on disk; 32 switches, none seen |
| "Dot button gestures" sometimes showed Home without its menu | QA r26 p1 | it started a second Home beside the first. One Home now: 10 of 10, and 10 of 10 after a reinstall |
| A second Home kept alive after settings, with the app's callbacks | B3, heap | the same fault; also observers and window listeners that held an old Home. One Home in the heap after 35 minutes |
| Crash when the font or display size changed under an options sheet | B2 | the sheet closes with its activity |
| Crash on a damaged record of the pack installer | B4 | read with a limit; a bad record is dropped |
| A widget's own setup screen did not open on Android 14 | A1 | the launcher now allows that start |
| Calendar access given in the system's settings did not reach Home | C | Home looks again when it comes to the front |
| A pull at the end of a list opened the app under the finger, when it began while the list was still springing back | while measuring A2; also in 0.5.0 | the stretch took the whole movement, so the list saw a tap. 16 of 16 before, 0 of 40 now; the same in settings pages |
| The first search after a start stood still for a quarter of a second | while measuring A2; made by this round's change to the dot button | its shapes were faded one by one; the face fades as one picture again, with room for the diamond's tips |
| Agenda rows readable during the unlock animation; debug commands open to other apps; a label and addresses in the log; a second copy of the location | C | see `docs/SECURITY.md` |
| Scrubbing filled more than 20 MB with letter sizes; the wallpaper screen kept 30 MB of previews | B1 | whole-pixel sizes; previews let go when the screen is left |

QA round 26 and answer 017, the rest: the focus mark is a ring in every theme, 6.2:1 or more on Home, in the app list, sheets and settings over
white and black wallpapers (limit 3; the panel looked at, not measured); light cards, sheets and the panel have the tan stitches (3.6:1 on the card, 2.6:1 on
raised surfaces; also on the no-favorites card and an Icons card); the diamond keeps its tips while Home fades; Aero's inner highlight is one
line at the corners; the panel's last entry keeps its distance from the seam; the strip's letters no longer overlap at 560 dp height.

## Criteria of task 011
Emulator `phone` (Android 14, 1080x2400, 400 dpi, software drawing), release build unless said.

| | Result |
|---|---|
| T1 start | **median limit of 250 ms missed in every state**: 294 to 308 ms with Home complete in the first frame (322 after a change of look while away). Single starts over 350 ms: none in the states named by A1 except after a restart (1,940 ms; 2,233 before) in the full measurement; in a later one of the final build three of 52 (400 and 440 in Default, 519 with previews), and in a repeat of Default none of 40. In the other looks one run each in three (Aero dark 451, Glass light 378, Cat café dark 359). Compared with 0.5.0 up to 60 % shorter. Table below |
| T2 later content | met in the recordings: agenda, previews, media and the companion move neither the strip nor the dot button; agenda lines don't move the favorites |
| T3 the rest stays quick | met: no median is more than 5 % longer and no share of missed frames more than one point higher; most are better. Tables below |
| T4 memory at least 10 % lower | **met**: default 127.9 to 80.9 MB (-37 %), notifications and media 104.6 to 82.8 MB (-21 %) |
| T4a looks of 5b | met: every look is 21 to 60 % below 0.5.0 |
| T5 memory after the session within 10 % | **missed**: default 59.0 to 113.5 MB, everything on 62.0 to 124.8, Cat café 64.3 to 109.8. See below |
| T6 idle, nothing changed | met: 5 minutes with the screen on and 5 with it off: 0 frames, 0 ms, no sensor, wake lock or alarm |
| T6a idle, everything on | met: screen on, 5 minutes: 20 frames, 0.7 s of processor time (the clock and the screen-time tile, once a minute each), the sensor let go 3 s after the start, one alarm that doesn't wake the phone (the agenda's day change). Screen off: nothing |
| T7 size | met: 2,010,495 bytes unsigned; signed 2.03 MB, against 4.37 MB for 0.5.0 |
| T8 sessions and random input | met: four sessions of 35 minutes (default, everything on, Cat café with force-RTL and the strip on the left) and 350,087 random events, about half with everything on: 0 crashes, 0 "not responding". The final build had one session with everything on and 50,000 of the events; the others ran on earlier builds of this round |
| T8a faults seen once or twice | table above; at least 30 tries each |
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
| Cold start, median 250 ms | 011 T1 | missed: 294 to 308 ms here. A judgment needs a real phone or a faster machine |
| Single cold starts over 350 ms | 011 T1 | rare and not repeatable here, see T1; every start after a restart |
| Memory after the 30-minute session | 011 T5 | missed, see above |
| "Weir isn't responding", no focused window | 011 T8a | not reproduced in 62 tries; cause not proven |
| Parts of the random input and of the sessions ran before the round's last fixes | 011 T8 | the last builds differ in memory clean-up, the strip's letter sizes, the pull at a list's end and the dot button's fade |
| Focus mark on the notification panel | 016 E | looked at, not measured |
| "#" on the strip over a busy wallpaper; the enlarged letters over app names | seen in this round | faint in places; unchanged |
| Icon chooser: its first opening takes noticeably longer than later ones | seen in this round | the pack's list is read then; unchanged |
| Real weather services and GitHub in the traffic check | 011 T17 | for the spec team |
| Processor time with tilt | 017 T19 | 41 to 56 s for 60 s of movement; the limit is 3 s more than off. The emulator draws in software, and one full-screen layer is more than the limit |
| Frame time while moving in Glass and Aero | 017 T20 | 90th percentile +100 and +19 ms (limit 2; runs of the same state differ by about 25). Simplifying did not bring it near the limit |
| Battery and frame times on a phone | 017 T20a, 018 T18 | not verifiable here |
| Two places below 4.5:1 at rest | 017 T24 | in Glass dark and Cat café light, see above; older than this round |
| Discs in search results on the first start after an update | QA r25 | kept; search doesn't wait for icons |
| "No jump" when a companion is picked up; speeds of the Pencil's fall | 018 T5, T10 | from positions and unit tests, not from recordings |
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
Release builds, signed with the same measuring key, one emulator and nothing else running.

### Cold start (T1), ms from the request to the first frame, median (range) of 20
0.5.0 showed an empty first frame; its number is the time until Home was there.

| State | 0.5.0 | 0.6.0 |
|---|---|---|
| Default, untouched | 317 | 300 (287-315) |
| 20 favorites | 315 | 298 (278-338) |
| Nothing on top | 333 | 300 (282-344) |
| Clock, weather, agenda | 688 | 297 (280-323) |
| Widget | 328 | 301 (283-318) |
| Previews and media | 443 | 299 (278-315) |
| Clock Standard, Big, One line, Analog, Glance | 469, 829, 310, 336, 331 | 302, 296, 298, 298, 295 |
| Size steps 0, 1, 3, 4 | 636, 323, 322, 363 | 303, 300, 295, 300 |
| Large pack, matched / as drawn | 593 / 631 | 297 (279-329) / 301 (285-318) |
| Default light, Glass dark with everything, Aero light, Skeuomorphic dark | 320, 345, 322, 336 | 300, 294, 302, 308 |
| Cat café light, Paper light, Wallpaper tint dark, Night with a borrowed plate | 608, 370, 340, 321 | 298, 299, 306, 300 |
| Look changed while away | 316 | 322 (308-347) |
| After a restart of the emulator | 2,233 | 1,940 (1,456-3,229) |
| After an update | 614 | 300 (285-322) |

### The rest (T3), medians
Reaction in ms, 0.5.0 / 0.6.0 (medians of 20, *Return to Home* and *notification panel* in Default of 60):

| | Default | Everything on |
|---|---|---|
| Return to Home | 48 / 48 (+1 %) | 70 / 68 (-3 %) |
| App list from the strip | 29 / 28 (-3 %) | 46 / 46 (-1 %) |
| Search | 49 / 51 (+5 %) | 55 / 48 (-12 %) |
| Options sheet | 398 / 399 (+0 %) | 403 / 399 (-1 %) |
| Action picker | 36 / 32 (-12 %) | 48 / 46 (-4 %) |
| Notification panel | 51 / 50 (-2 %) | 46 / 48 (+3 %) |
| Variant flip | 65 / 58 (-12 %) | 123 / 121 (-2 %) |
| Settings category | 29 / 26 (-8 %) | 28 / 27 (-4 %) |
| Section in a category | 26 / 26 (+0 %) | 23 / 24 (+3 %) |

Share of frames that missed their deadline, percent, 0.5.0 / 0.6.0 (points). The emulator draws in software, so only the comparison counts:

| | Default | Skeuomorphic, line icons | Everything on, moving sensor |
|---|---|---|---|
| Scrubbing | 45.8 / 30.8 (-15.0) | 38.2 / 31.8 (-6.4) | 71.5 / 62.6 (-8.8) |
| Scrolling the app list | 40.3 / 36.8 (-3.5) | 36.1 / 35.6 (-0.6) | 77.6 / 72.6 (-4.9) |
| Past the end | 46.5 / 41.7 (-4.9) | 43.8 / 39.6 (-4.2) | 71.2 / 65.3 (-5.9) |
| Typing in search | 35.9 / 36.3 (+0.4) | 36.1 / 32.6 (-3.5) | 38.1 / 36.5 (-1.6) |

The Default and Skeuomorphic frames were taken before the dot button's last change, which only makes a frame cheaper.

### Memory (PSS, MB)
15 s after Home, medians of 6 interleaved runs; the first, second and Glass rows are the final build:

| State | 0.5.0 | 0.6.0 | |
|---|---|---|---|
| Default, untouched | 127.9 | 80.9 | -36.7 % |
| Previews and media | 104.6 | 82.8 | -20.9 % |
| Default light | 126.2 | 64.0 | -49.3 % |
| Glass dark, everything on | 120.4 | 54.1 | -55.0 % |
| Aero light | 81.4 | 60.4 | -25.8 % |
| Skeuomorphic dark | 151.8 | 61.4 | -59.5 % |
| Cat café light | 125.9 | 64.9 | -48.4 % |
| Paper light | 123.0 | 64.9 | -47.2 % |
| Wallpaper tint dark | 129.3 | 66.7 | -48.4 % |
| Night, borrowed plate | 104.8 | 63.3 | -39.6 % |

A session of about 35 minutes, memory after a minute at rest in the look of the start:

| Session | Start | After | |
|---|---|---|---|
| Default | 59.0 | 113.5 | +92 % |
| Everything on, final build | 62.0 | 124.8 | +101 % |
| Cat café, right-to-left | 64.3 | 109.8 | +71 % |

APK size: release 2.01 MB unsigned, 2.03 MB signed (0.5.0: 4.37 MB); debug 12.8 MB.
