# Status

Round 33: the fixes for QA round 30 (on 0.6.2), answer 020 and task 019, for version 0.7.0 (versionCode 8). Weir (package
`dev.cleanroom.launcher`) is a home-screen launcher built with Android Views, minSdk 26, targetSdk 36. Full check:
`gradle assembleDebug assembleRelease testDebugUnitTest lintDebug` (611 unit tests, 0 failed; lint without errors) and
`tools/spelling.py` (nothing found). The APKs in `app/build/outputs` are built from the round's last commit; the release one is unsigned,
because no release key is kept here. Building, signing and the scripts named below are in `docs/BUILDING.md`. The previous reports are in
`docs/history` (`STATUS-r32.md` for the memory sessions and the first frame).

## What the build does
Everything edition 2 describes, with:
- **Themes (008, 014, 016):** Default, Daylight, Night, Pure black, Wallpaper tint, Paper, Frosted glass, Glass, Aero, Skeuomorphic, Hive,
  Cat café, each in light and dark. "Light or dark" is kept per theme: Light, Dark, Follow the system, Day and night. A dot button action
  and a quick settings tile flip it. 28 matching wallpapers. 21 accents, and up to three from the wallpaper.
- **Movement (017):** lists pulled past an end follow the finger and spring back (on by default). Parallax while scrolling, per theme, and
  parallax with tilt, Subtle or Full (both off by default).
- **Strip companions (018):** Off, the theme's own, or one of ten small characters. Off by default.
- **Media controls (006, 019):** the cover whole in its own shape, title and artist beside it, previous, play or pause and next below them, straight on the wallpaper
  without a background. Shown above the favorites while something plays and ten minutes after a pause.
- **Clock (008 B):** layouts Standard, Big, One line, Analog, Glance; next alarm, battery, steps, screen time.
- **Icons (010, 013, 015, 016):** any installed pack, plates, sticky notes, category icons, an icon of its own for any app. The Icons screen
  gets and updates Arcticons. `-PnoInstaller`, `-PnoSteps`, `-PnoScreenTime`, `-PnoSms` leave parts out.
- **Settings:** every choice, explanation and question opens in the page; settings are a task of their own in the recent apps.
- **Start:** Home's first frame is Home, with its favorites, icons, plates, strip, dot button and top area in place. 0.5.0 showed the
  wallpaper first.

## Task 019: the media controls
Pictures for the owner, of this build, are in `docs/screenshots/033`: `owner-*.png`.

| Criterion | Result |
|---|---|
| T1, nothing else drawn | **met**: controls on against off, 12 themes in their 22 variants over the white, black and busy wallpaper: in 66 of 66 every difference lies within 17 dp of the cover, a letter or a symbol (their shadow) |
| T2, contrast | **met** in 66 of 66, see the table below |
| T3, the covers' shapes | **met**: square 72 x 72, 16:9 96 x 54, 9:16 40 x 72, 3:1 cropped to 96 x 48, 1:3 cropped to 36 x 72 dp; the text 12 dp after each, at the start without a cover; the buttons stay: `019-cover-shapes` |
| T4, sizes and taps | **met** at the smallest, default and largest step with the dot button right and left: targets 56 and 48 dp; symbols 28.4 and 22, 36 and 28, 47.2 and 36.4 dp; 72 of 72 taps near the targets' edges reached the player, taps in the gaps opened the app. A square cover is 56 / 72 / 94 dp (dot button left: 56 / 72 / 70); before: 45 / 57.5 / 60 |
| T4a, 360 dp wide | **met**, recorded in DECISIONS: gaps 0, a square cover 48 dp (46 before), 24 of 24 taps right |
| T5, height | **met**: 111 dp at the default step and 8 to the first favorite (limit 124); 99 and 128 at the smallest and largest |
| T6, nine favorites | **met**: the list's bottom edge stays when the controls come and go; with them the ninth row is scrolled to, all nine reachable; after them the list is the same pixel for pixel; pulled past the end, nothing shows behind the controls |
| T7, long title, no artist, no previous and next | **met**, also with the system font at 1.3 and 2.0: `019-sizes-long-title` |
| T8, 006 T6 to T13 | **met**: every button reaches the player, a tap elsewhere opens it, the session started last is shown, nothing as a preview, gone after stop, when notification access is withdrawn and with the setting off; back when it is given again |
| T9 | **met**: right-to-left mirrors the places and keeps the buttons' order, 3-button bar, keyboard focus on the area and each button, animations off; the names were read from the node tree, not listened to: `019-right-to-left-3-buttons`, `019-focused-and-pressed` |
| T10 | **met**: cold start the same as 0.6.2, memory with music +0.7 MB (limit 2), APK +4 KB; see "Measurements" |
| T11 | 0.7.0, versionCode 8 |

T2, worst of all variants (needed: title and artist 4.5, in Paper 7; symbols 3):

| Wallpaper | Title | Artist | Symbols | Artist and title, Paper |
|---|---|---|---|---|
| white | 6.90 (default dark) | 6.69 (pure black light) | 7.94 (default dark) | 7.36 |
| black | 7.60 (skeuomorphic light) | 4.83 (daylight light) | 8.26 (skeuomorphic light) | 7.36 |
| busy | 6.19 (skeuomorphic dark) | 4.50 (wallpaper tint dark) | 4.57 (skeuomorphic dark) | 7.36 |

Default dark, title, symbols and a favorite's label at the same place: white title 6.9, symbols 7.9, label 6.8; busy title 6.6, symbols 5.2, label 6.5; the artist and a preview line: 7.8 and 3.9 on white, 6.0 and 3.7 on busy.

## QA round 30 on 0.6.2, item by item
| Item | Now |
|---|---|
| The soft ends are striped (p1b) | **fixed**: steps of two whole pixels, eased at both ends. Default and Glass, 12 favorites, largest size: no lines, where 0.6.2 shows them: `soft-ends-before-after`. Everything on, ten starts, three times: 30 of 30 stand on the quiet machine, no "not responding", the graphics never restarted; 0.6.2 in turn with it 30 of 30. On an overloaded machine it was not always so, see "Open" |
| Rows and controls drop before they rise when a favorite is added (p1c, visual 6) | **fixed**: 0 of 5 drop (0.6.2: 39 px in 4 of 5); controls and rows move together, their distance stays within 2 px |
| The last row fades just before a removal (p1c, new 1) | **fixed**: a row that is leaving no longer counts as hidden below; controls and rows go down together, 5 of 5 |
| An added favorite with animations off: first the old rows (p1b) | **fixed**: the new rows are there in the first frame of Home, 5 of 5 |
| Slow sideways drag: the row goes on behind the menu (p1b) | **fixed**: the row is back at rest when the menu opens, both directions |
| Accent swatches alike (p1c, visual 10) | **answer 020**: colors nearer than 6 (CIE76) are offered once. Frosted glass dark leaves out Umber, Graphite and Black, light Silver and Gray. A tap moves no swatch; Black chosen on Paper is there and marked in every other theme; "The theme's own" again gives the first set. Distances in every theme and variant by unit test: `020-frosted-glass-dark`, `020-night-black-rtl` |
| Place row while weather is being turned on (p1a) | **answer 020**: "Type a city or town". Left without a choice, weather stays off, and nothing more is sent: 0 requests in 20 tries that left right after typing: `020-place-row` |
| The clock's shadow has straight edges (p1d, O1) | **fixed** in all five layouts: `clock-shadow` |
| Glance with five tiles (p1c, visual 11, not seen by QA) | on one line at the smallest, default and largest step, with a simulated step counter: `glance-five-tiles` |
| Two of three favorites, or none, after a start (p1c, p1d O2) | **open**, not reproduced: every start of this round showed all its favorites |
| Round 29 part 1, O2 and O3 (named in p1c as without a note) | **open**: p1c doesn't say what they were, and that report is archived; not looked at |
| Name shortened at 540 dpi (p1b) | **kept**: name and time share the line |
| Weather card without a temperature; small clock at 70 dp; contacts question over the first results; Pencil below "..."; panels' small movement; the Cat between steps; a second update check | **kept**, the reasons in DECISIONS still hold |

Found on the way and fixed: with the shadows no longer cut, an agenda line drew itself in the screen's corner for a moment before it had its place (`HomeTextTest`).

## A long session with music
One session with everything on (`tools/session.py -n 4 -t true everything`), four rounds in 97.5 minutes, music playing all the time and the track changing
every four seconds, on the release build of this round before its last small changes to the texts' drawing: memory at the start 76.3 MB, after the rounds
124.2, 120.1, 108.6 and 125.1 MB, in the same process. Native memory in use after the rounds: 92.8, 87.7, 88.2, 91.7 MB. Nothing keeps growing with
the rounds, so the controls and the fade keep nothing. No crash, no "not responding", no restart. 74 of the 76 things on the list were done; the contacts and messages
search sources were not reached in four rounds.

## Open or unverified items
| Item | Source | State |
|---|---|---|
| "Not responding" right after a start with everything on, on an overloaded computer | seen in this round | **open**. While a second emulator ran a session and the computer was swapping, 0.7.0 had 5 in 20 starts and 0.6.2, in turn with it, 0 in 20 (one more run of ten had 5, and one came while taking pictures). The traces show the launcher waiting for the emulator's graphics on the computer. Not repeated since: 0 in 30 for each version on the quiet machine, 0 in 18 and 17 with 9 of 12 processors kept busy. The longest drawing after a start is the same in both, 1.5 s (8 starts each; Glass drawn in software). So no cause in the new version was found, but it isn't ruled out |
| Pencil below or beside the last letter in Glass, Frosted glass and Aero | 018 T10 | neither place has room on 1080 x 2400 with any position of the dot button, so it rests above the marker; beside was seen in Skeuomorphic |
| Real gesture-bar and 3-button heights with the Pencil below the strip | 018 T10 | emulator only |
| A player that keeps updating its position while paused | 006 T7 | each update starts the ten minutes anew when the launcher finds the session paused; players don't normally do that |
| Contacts question on screen after a scripted "sam" (QA r28 p1) | 07 §2.1 | seen once by QA, 0 of 6 in its repeats; typing in search asks once, as the text says |
| 004 T11 | QA r28 p4a | left as it is; a later task settles it |
| Cold start, median 250 ms | 011 T1 | **missed on the emulator**: 273 to 276 ms in round 32, 320 in this one on a slower computer, the same as 0.6.2. The limit stays; the spec team repeats it on a phone |
| Single cold starts over 350 ms | 011 T1 | rare and not repeatable here, see T1; every start after a restart |
| Focus mark on the notification panel | 016 E | looked at, not measured |
| "#" on the strip over a busy wallpaper; the enlarged letters over app names | seen in this round | faint in places; unchanged |
| Icon chooser: its first opening takes noticeably longer than later ones | seen in this round | the pack's list is read then; unchanged |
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
| Flank letters of the wide bulge over light app rows | 013 T9 | readable by their shadow, faint over busy icons |
| Real icon packs other than the test packs | 013 T3 | none can be installed here; a 16,000-icon test pack was used |


## Measurements (27 December, release builds, against 0.6.2, c3cead9, interleaved, one emulator, no build running)
| Cold start, ms, median (standard deviation), 24 starts each | 0.6.2: first frame | Home | 0.7.0: first frame | Home |
|---|---|---|---|---|
| Default, untouched | 320 (75) | 287 | 320 (60) | 286.5 |
| Previews and media | 320 (93) | 288 | 321.5 (29) | 287.5 |

The computer was slower than in round 32 (274.5 ms for the same 0.6.2), because of other work on it; only the two columns can be compared.

| Memory, PSS 15 s after Home, MB, medians of 6 | 0.6.2 | 0.7.0 |
|---|---|---|
| Default, untouched | 79.8 | 79.7 |
| Previews and media | 83.0 | 83.7 |

**Moving with tilt, everything on, music playing** (20 s, 5 runs each): 39.9 ms of processor time a frame for 0.6.2, 40.1 for 0.7.0; 90th percentile of the frame times 133 and 121 ms.
**Size:** release APK 2,025,503 bytes unsigned (0.6.2: 2,021,427; +4,076, reason in DECISIONS).
**Tests:** 611 unit tests, 0 failed; lint without errors.
