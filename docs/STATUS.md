# Status

Round 34, a short fix round before 0.7.0 goes out (versionCode 9): the failures of QA round 30 part 3 and round 31. Weir (package
`dev.cleanroom.launcher`) is a home-screen launcher built with Android Views, minSdk 26, targetSdk 36. Full check:
`gradle assembleDebug assembleRelease testDebugUnitTest lintDebug` (617 unit tests, 0 failed; lint without errors) and
`tools/spelling.py` (nothing found). The APKs in `app/build/outputs` are built from the round's last commit; the release one is unsigned,
because no release key is kept here. Building, signing and the scripts named below are in `docs/BUILDING.md`. The previous reports are in
`docs/history` (`STATUS-r33.md` for task 019 in full, QA round 30 on 0.6.2 item by item and the session with music; `STATUS-r32.md` for the memory sessions and the first frame).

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
| T1, nothing else drawn | **met** (round 33, and the panel's shadow in this one): controls on against off, 12 themes in their 22 variants over the white, black and busy wallpaper: in 66 of 66 every difference lies within 17 dp of the cover, a letter or a symbol (their shadow) |
| T2, contrast | **met** in 72 of 72, see the table below |
| T3, the covers' shapes | **met**: square 72 x 72, 16:9 96 x 54, 9:16 40 x 72, 3:1 cropped to 96 x 48, 1:3 cropped to 36 x 72 dp; the text 12 dp after each, at the start without a cover; the buttons stay: `019-cover-shapes` |
| T4, sizes and taps | **met** at the smallest, default and largest step with the dot button right and left: targets 56 and 48 dp; symbols 28.4 and 22, 36 and 28, 47.2 and 36.4 dp; 72 of 72 taps near the targets' edges reached the player, taps in the gaps opened the app. A square cover is 56 / 72 / 94 dp (dot button left: 56 / 72 / 70); before: 45 / 57.5 / 60 |
| T4a, 360 dp wide | **met**, recorded in DECISIONS: gaps 0, a square cover 48 dp (46 before), 24 of 24 taps right |
| T5, height | **met**: 111 dp at the default step and 8 to the first favorite (limit 124); 99 and 128 at the smallest and largest |
| T6, nine favorites | **met**: the list's bottom edge stays when the controls come and go; with them the ninth row is scrolled to, all nine reachable; after them the list is the same pixel for pixel; pulled past the end, nothing shows behind the controls |
| T7, long title, no artist, no previous and next | **met**, also with the system font at 1.3 and 2.0: `019-sizes-long-title` |
| T8, 006 T6 to T13 | **met**: every button reaches the player, a tap elsewhere opens it, the session started last is shown, nothing as a preview, gone after stop, when notification access is withdrawn and with the setting off; back when it is given again |
| T9 | **met**: right-to-left mirrors the places and keeps the buttons' order, 3-button bar, keyboard focus on the area and each button, animations off; the names were read from the node tree, not listened to: `019-right-to-left-3-buttons`, `019-focused-and-pressed` |
| T10 | **met**: against 0.6.2 in round 33: cold start the same, memory with music +0.7 MB (limit 2), APK +4 KB; this round: see "Measurements" |
| T11 | 0.7.0, versionCode 9 |

T2, worst of all 24 variants, measured again in this round (needed: title and artist 4.5, in Paper 7; symbols 3):

| Wallpaper | Title | Artist | Symbols | Artist, Paper |
|---|---|---|---|---|
| white | 7.34 (default dark) | 6.69 (pure black light) | 7.94 (default dark) | 7.37 |
| black | 7.57 (skeuomorphic light) | 4.79 (daylight light) | 8.26 (skeuomorphic light) | 7.37 |
| busy | 6.15 (hive dark) | 5.05 (hive light) | 5.82 (skeuomorphic dark) | 7.37 |

With other numbers of favorites, so at other places of the busy wallpaper, the lowest seen were 5.11 (title, hive dark), 4.51 (artist, aero light) and 3.95 (symbols, skeuomorphic dark). Before two more changes of this round the title of Skeuomorphic dark was at 4.46 and the artist of Aero dark at 4.35 in such a place.

## QA round 30 part 3 and round 31, item by item
Pictures in `docs/screenshots/034`. Tests written first and seen to fail: `MediaPlanTest`, `WarmCopyTest`, `BadSettingsTest`. `LeatherShadowTest` came with its fix.

| Item | Cause | Now |
|---|---|---|
| Cover 8 dp on a screen 320 dp wide, strip on both edges (r31 p1) | 172 dp are left there; the targets take 152 and the distance to the text 12 | **fixed**: the cover stands beside the texts only, above the buttons; table below. `cover-320dp-before-after`, `cover-320-340-360dp-sizes` |
| Shadow of Skeuomorphic's panel in the controls' area, 019 T1 (r31 p2 F1) | the panel's blurred shadow reaches above it | **fixed**: over white the pixels stay even to the area's end (light 172 to 172, before 172 to 166). Aero and Hive had none. `skeuomorphic-panel` |
| The same panel behind the buttons when a long list is pulled past its end (found here) | the panel moved with the pull, uncut | **fixed**: cut off where the controls end |
| Title under a favorite's label, 019 T2 (r31 p2 F2) | the same shadow adds up to less around smaller letters | **fixed**: one more pass; values below. `label-and-title-same-place` |
| A second letter strip at a cold start (r30 p3, finding 1) | the unseen copy that warms the large letters was opaque at its start and end, and didn't know the dot button's side | **fixed**: recorded cold starts with a second strip: dot button left 0 of 10, right 0 of 10; 0.7.0 as tested before: 3 of 3 and 3 of 3 (on the right it lay exactly over the first and only made it bolder). `strip-start-before-after` |
| Companion rows with an unknown stored value (r30 p3, item 7) | the unknown value was passed on as if one were chosen | **fixed**: "Off", and both rows say "Choose a strip companion first." |
| "noti-fications" broken in the hint at 540 dpi (r31 p1) | text and buttons in one row | **fixed**: buttons below the text there. `notification-hint-320dp` |
| Tab reaches the favorites before the controls (r31 p2 O5) | the list starts farther out | **fixed**: controls, their buttons, rows, dot button |
| The test helper crashes with a 2000 x 1 cover (O6) | the platform scales one side to 0 | **fixed**: no picture, with a log line; run once, no crash |
| O1 to O4, the other observations | | kept, reasons in DECISIONS |
| "Not responding" under a fixed heavy load (r31 p3) | not known | no fix asked for; what we know of our own start is in DECISIONS |

**A square cover, dp**, dot button on the right, strip on both edges / on one (targets 48, 56, 48 in every case; the 320 dp cases and 340 dp at the default step 36 of 36 taps near the targets' edges right):

| Screen | Smallest step | Default | Largest |
|---|---|---|---|
| 320 dp | 43 / 40 | 55 / 50 | 72 / 52 |
| 340 dp | 43 / 54 | 55 / 51 | 72 / 52 |
| 360 dp | 49 / 56 | 48 / 70 | 71 / 66 |
| 432 dp | 56 / 56 | 72 / 72 | 94 / 94 |

With the dot button on the left: 43, 70 and 71 at 320 dp smallest, 320 and 360 dp largest; 55 at 340 dp with the strip on one edge; 70 at 432 dp largest.
Long title, no artist, no previous and next, five cover shapes and the system font at 2.0 looked at on 320 dp; so were right-to-left, and the 3-button bar with animations off.

**Title and label over the same pixels** (the same word, "Messages", as a label with the controls off and as a title with them on; default dark; letters against the pixels 2 to 4 px around them, median / 10th percentile):

| Wallpaper, height on the screen | Title, 5322e6c | Label, 5322e6c | Title now | Label now |
|---|---|---|---|---|
| busy, y 965 | 12.9 / 7.9 | 13.1 / 6.9 | 16.1 / 10.3 | 14.0 / 7.8 |
| busy, y 1165 | 14.6 / 10.8 | 13.8 / 7.7 | 17.2 / 13.4 | 14.6 / 8.6 |
| busy, y 1365 | 13.6 / 9.3 | 12.8 / 7.6 | 16.5 / 12.3 | 13.7 / 8.5 |
| white, y 1165 | 16.9 / 14.2 | 16.3 / 12.5 | 18.3 / 15.2 | 16.3 / 12.5 |

The label itself has not changed; over the busy wallpaper its values differ a little between runs, so compare within a build. No row had the keyboard's focus mark, which lightens what is behind a label.

## Open or unverified items
| Item | Source | State |
|---|---|---|
| "Not responding" right after a start with everything on, on an overloaded computer | seen in this round | **open**. While a second emulator ran a session and the computer was swapping, 0.7.0 had 5 in 20 starts and 0.6.2, in turn with it, 0 in 20 (one more run of ten had 5, and one came while taking pictures). The traces show the launcher waiting for the emulator's graphics on the computer. Not repeated since: 0 in 30 for each version on the quiet machine, 0 in 18 and 17 with 9 of 12 processors kept busy. The longest drawing after a start is the same in both, 1.5 s (8 starts each; Glass drawn in software). So no cause in the new version was found, but it isn't ruled out |
| The five earlier "favorites missing after a start" | QA r30 p1 | not reproduced by QA in 30 of 30 starts; its own two-step database writes may explain them |
| An emulator went away twice while pictures were taken | seen in this round | **open**: both times with the build from before this round, one favorite and a low set height; no message in its log. The same step repeated once with each build: it stayed. Not known whether the drawing had to do with it |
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


## Measurements (28 December, release builds, against 5322e6c, interleaved, one emulator, no build running)
| | 5322e6c | this build |
|---|---|---|
| Cold start, Default, ms, median (range), first set, 24 starts each | 265 (254-287) | 272.5 (251-286) |
| The same, second set, 32 starts each | 273 (257-309) | 271 (259-302) |
| Memory, PSS 15 s after Home, Default, MB, median of 6 | 79.4 | 79.5 |
| Memory, previews and media, MB, median of 6 | 85.5 | 85.2 |

The second cold start set was made because the first showed 7.5 ms; together they show no difference. A set in between is left out: notification access was still on from the memory run, and with it the system had restarted the process before Home was asked for.
**Size:** release APK 2,027,063 bytes unsigned (5322e6c: 2,025,503; +1,560 for the second layout of the controls).
**Tests:** 617 unit tests, 0 failed; lint without errors. The figures against 0.6.2 are in `history/STATUS-r33.md`.
