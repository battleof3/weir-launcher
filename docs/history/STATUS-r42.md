# Status

Round 42: still version 0.10.0, versionCode 17. A short follow-up to round 41: answers 022 to 024 and two points of QA r40 part B. The version is
finished with the second part of the settings redesign (025 F to I). Weir (package `dev.cleanroom.launcher`) is a home-screen launcher built with Android
Views, minSdk 26, targetSdk 36. Full check: `gradle assembleDebug assembleRelease testDebugUnitTest lintDebug` (822 unit tests, 0 failed; lint without errors) and
`tools/spelling.py` (nothing found). The APKs in `app/build/outputs` are built from the round's last commit; the release one is unsigned,
because no release key is kept here. Building, signing and the scripts named below are in `docs/BUILDING.md`. The previous reports are in
`docs/history` (`STATUS-r41.md` for the last round). The lead worked alone.

## What the build does
Everything edition 2 describes, with:
- **Themes (008, 014, 016):** Default, Daylight, Night, Pure black, Wallpaper tint, Paper, Frosted glass, Glass, Aero, Skeuomorphic, Hive,
  Cat café, each in light and dark. "Light or dark" is kept per theme: Light, Dark, Follow the system, Day and night. A dot button action
  and a quick settings tile flip it. 28 matching wallpapers. 21 accents, up to three from the wallpaper, and a custom color from a wheel or a hex value, made readable on each theme (028), as the fixed ones are (answer 024).
- **Movement (017):** lists pulled past an end follow the finger and spring back (on by default). Parallax while scrolling, per theme, and
  parallax with tilt, Subtle or Full (both off by default).
- **Strip companions (018):** Off, the theme's own, or one of ten small characters. Off by default.
- **Media controls (006, 019):** the cover whole in its own shape, title and artist beside it, previous, play or pause and next below them (jumps back and forward where a player offers only those, dimmed where it offers neither for the moment), straight on the wallpaper
  without a background. Shown above the favorites while something plays and ten minutes after a pause. A sideways swipe removes them until the player starts anew, and pauses it (026; a switch turns the pausing off).
- **Home (020):** favorites low on the screen (default), in one block with the clock, or below a top area of a set height. Rows, icons and labels as in the app list (026): 48 dp at the default size. A list that doesn't fit is cut along a straight line.
- **Letter strip (020, 026):** Letter size Compact (default) or Larger, both in the bright colors. The letters follow the finger along a curve, stop at 29% of the screen's width, and lean toward the finger, a little differently at each pass. How far letters come out, Distance from your finger and Letter tilt change these.
- **Search (021, 031):** the field and its results at the top (default) or at the bottom. The swipe that opens search moves Home with the finger; the lift decides, and going back takes it back.
- **Clock (008 B, 024 C):** layouts Standard, Big, One line, Analog, Glance; next alarm, battery, steps, screen time. Clock style sets the weight of the time and of the other texts, the size (60 to 140%) and the alignment.
- **Weather (005, 024 D):** a tap opens a weather app (found automatically or picked) or the weather card; a long press always opens the card. An arrow beside it, where there is room, and in the card refreshes it. It updates by itself every 30 minutes to 24 hours, 4 hours by default, or not at all; old weather is faded, then a dash (029). It takes touches in at least 48 by 48 dp where its neighbors leave room (025 M1).
- **Widget (004, 024 E):** picked by app, with previews; centered, a square one stays square.
- **Dot button (027):** every icon on it has one visible size, 25.5 dp on its longer side as drawn.
- **Favorites (024 A):** a page of their own to choose and order them. A favorite, dot button action or icon whose entry isn't listed is remembered for 14 days, or moves to the app's only other entry and finds its way back (answer 021).
- **Gestures (024 B, 025 M3):** swipe down for the notifications (or search), in the screen's outer 24 dp on the strip's side for the quick settings (it finds its way back after failures, answer 022); double tap to lock on empty space, the strip or the top edge (off by default).
- **Icons (010, 013, 015, 016):** any installed pack, plates, sticky notes, category icons, an icon of its own for any app. The Icons screen
  gets and updates Arcticons. `-PnoInstaller`, `-PnoSteps`, `-PnoScreenTime`, `-PnoSms` leave parts out.
- **Settings (007, 012, 025):** nine pages of cards in three groups. Simple shows the 30 most used rows, Advanced all 67; a new install starts in Simple, an update in Advanced. The search knows every name and word of 0.9.0, and everyday words for every row. Every choice, explanation and question opens in the page; settings are a task of their own in the recent apps.
- **Start:** Home's first frame is Home, with its favorites, icons, plates, strip, dot button and top area in place. 0.5.0 showed the
  wallpaper first.

## This round, item by item

| Item | Result |
|---|---|
| 022 criteria 1 to 5, swipe and dot button's action | all as asked, `tools/quick_way.py` on Android 14. 1,000 ms late: 5 of 5 quick settings each way. Busy (silent, fallback 800 ms late): 5 of 5 one panel, nothing counted. Silent: the fallback after 1.5 s twice, then at once; error: at once. The same with the access on, where the quick settings open. Way back after a start, after 25 hours and with the clock set back two days; still silent: the first request waits, the second doesn't; no retry with the access on. App list opened during the wait: no panel; asked again: one fallback |
| 022 criterion 6, settings | note and row with the mark, also after a start; gone after a success and with the mark 25 hours old. While they show, the old words find both. `022-note-and-explanation.png` |
| 022 criterion 7, update from abbc03c with its mark | note and row gone before the first request, which opened the quick settings; swipe and dot button |
| 022 criterion 8, busy computer | load average 19.5 to 23.2, 20 swipes: 20 quick settings, 0 notifications, 0 counted failures. After the load, a force stop and a start: 10 of 10 quick settings |
| 023 space between sections | 32 dp drawn at the default size, 24.8 at the smallest, 41.6 at the largest, in the app list and the action picker; rows as high as before. All 27 letters scrubbed on c685b8a and on this round's build: the first row at the same place except A, where the list is at its top; no row jumps when the full list returns. The highlighted letter was right at 24 of 24 places around three borders while scrolling by hand. All twelve themes in every variant looked at |
| 024 fixed accents | every fixed color in all nine themes that use an accent, light and dark: 0 under the limits; without the change the same test fails for dark Frosted glass, Skeuomorphic and Cat café. The table below is all that changed; every other combination has the values of c685b8a. **Dark Hive isn't in it:** the 3.9:1 of question 1 was for pure white; the fixed white there has 4.62:1 already |
| 024 update from c685b8a on dark Frosted glass, mid-gray wallpaper | clay: stored value the same, marks from #C08A70 to #CE977C; amber: stored value and color the same (counted in screenshots) |
| 024 accents from the wallpaper | none misses a limit (18,048 combinations of a wallpaper color, theme and variant worked out); nothing changed |
| QA r40 B, search | "Weather for this phone's location or a place" and the ten everyday words find their settings; other words for every row (DECISIONS, "Everyday words"). 2,179 names and words found in both modes, 30 and 67 rows, `tools/settings_check.py`: 0 wrong |
| QA r40 B, the reset row | the search finds only rows that are there (DECISIONS) |
| Updates with real data | from c685b8a 103 of 103 and from 2e6c591 97 of 97 stored entries the same (settings, icons, favorites, dot button, chosen icon), also after a restart. From 2e6c591 the mode is added: Advanced |
| Quick settings, both sides | swipe 5 of 5 on the right and on the left, dot button's action 5 of 5 on each side, with gestures and with 3 buttons. Mirrored, and with animations off: 3 of 3 |

For the owner, not in git: the sections in every theme in `/tmp/weir-r42/sections` (22), and fixed accents before and after in `/tmp/weir-r42/accents`
(clay and amber on dark Frosted glass, a chosen tile with white in dark Skeuomorphic, Hive and Cat café).

### Fixed colors that are drawn differently (answer 024)
Contrast in brackets: the lowest over all grounds. Limits: marks 3:1, the text of a chosen tile 4.5:1.

| Theme, variant | Fixed color | Mark before | Mark now | Tile fill before | Tile fill now |
|---|---|---|---|---|---|
| Frosted glass, dark | blue | #5B96F5 (2.57:1) | #6CA3FF (3.00:1) | – | – |
| Frosted glass, dark | teal | #29A79E (2.57:1) | #3DB5AB (3.03:1) | – | – |
| Frosted glass, dark | green | #4FA94E (2.57:1) | #5CB75A (3.02:1) | – | – |
| Frosted glass, dark | orange | #F36F36 (2.57:1) | #FF7E47 (3.00:1) | – | – |
| Frosted glass, dark | red | #FF6163 (2.58:1) | #FF7B79 (3.02:1) | – | – |
| Frosted glass, dark | pink | #F660A5 (2.57:1) | #FF73B1 (3.01:1) | – | – |
| Frosted glass, dark | purple | #AE7DFC (2.57:1) | #B98EFF (3.02:1) | – | – |
| Frosted glass, dark | terracotta | #E07C53 (2.59:1) | #EF885E (3.01:1) | – | – |
| Frosted glass, dark | rust | #E87556 (2.56:1) | #F88262 (3.01:1) | – | – |
| Frosted glass, dark | ochre | #C9962E (2.84:1) | #CE9B33 (3.01:1) | – | – |
| Frosted glass, dark | olive | #9A9A53 (2.57:1) | #A7A75E (3.00:1) | – | – |
| Frosted glass, dark | moss | #839F66 (2.57:1) | #90AC72 (3.00:1) | – | – |
| Frosted glass, dark | clay | #C08A70 (2.56:1) | #CE977C (3.01:1) | – | – |
| Frosted glass, dark | umber | #B98D72 (2.57:1) | #C79A7E (3.01:1) | – | – |
| Frosted glass, dark | gray | #979696 (2.57:1) | #A4A3A3 (3.01:1) | – | – |
| Frosted glass, dark | graphite | #979696 (2.57:1) | #A4A3A3 (3.01:1) | – | – |
| Frosted glass, dark | black | #989695 (2.57:1) | #A5A3A2 (3.01:1) | – | – |
| Skeuomorphic, dark | white | – | – | 33.3% (4.16:1) | 30.6% (4.53:1) |
| Cat café, dark | white | – | – | 33.3% (4.36:1) | 32.2% (4.54:1) |

## Open or unverified items
| Item | Source | State |
|---|---|---|
| The way to the quick settings on other Android versions | answer 022 | run on Android 14 only, the one image here; the ordinary way isn't a public call, so another version may differ |
| How much larger the space between sections looks | answer 023 | 32 dp as drawn, as the criterion says; before it was drawn at 27.6 dp, not 24. See QUESTIONS |
| How soon search can be used after the swipe, and late frames in the motion | 031 E, T7 | **not met on the emulator**, see `docs/history/STATUS-r41.md`. The keyboard comes as early as before but for the first opening after a flick (11 to 15 ms later); the first frame of search is 65 to 220 ms later once search has been opened before, a letter about 15 ms, in one case 40. The first opening after a start is later by more in Default. A phone has to judge |
| A widget that scrolls by itself, swiped sideways or with two fingers | 031 T12 | up and down run with a list widget of our own; no other app's was tried |
| Frames while the wheel is dragged | 028 T5 | **not proven**: 43% late in Night, where plain scrolling of the same page has 51%; the software-drawn emulator is over the limit of 5% by itself |
| An emulator that ends at 320 dp with font 2.0 | seen in round 41 | six times in the worker's instance ("Failed to find ColorBuffer" in its log), never in the lead's with the same size and font. Cause not known |
| TalkBack on the arrow, the slider, the wheel and search from the top | 028, 029, 031 | names, order, values and announcements read and walked with the probe and a keyboard; not listened to |
| The assist request | 031 T9 | the launcher has never offered itself for it, so there is nothing that opens search |
| Ten letters typed at once right after the swipe | 031 T6 | all arrive, in order, 20 of 20; on the busy computer the last ones up to 2 s late |
| The list under a keyboard of 420 dp on a screen 569 dp high | 031 T18 | 55 dp are left, less than one row; the rows are cut there |
| Part C of 028 that depends on 025 G | 028 | comes with the theme page |
| Theme page, live preview, Wallpaper row with own photos, companion offer | 025 F to I | **next round (025b)**. Until then the row Wallpaper opens the wallpaper screen of 0.9.0, and the small previews in rows are still there |
| The mode switches, and search follows a letter, within 100 ms | 025 J | medians hold (59 to 63 and 59 to 84 ms); single tries took up to 152 ms on the software-drawn emulator. A phone has to judge. The page About was not timed |
| TalkBack in the new settings | 025 T17 | names, states, headings, reasons and the order read with the probe; everything done with a keyboard alone; not listened to |
| A phone that lacks the step sensor or the usage access; builds without the installer | 025, "Rows a build can leave out" | 751 unit tests pass in the build without the installer; not looked at on a device |
| Memory after the widget picker, above its limit by one of two baselines | QA r39 part C | not looked into this round, so the cause is not known |
| Scrolling Home with 20 favorites is slower than in ea13a43 | 026 T10, QA r39 part C | **not met on the emulator**. Not worked on this round. More rows are on screen. A phone has to judge |
| Contrast of the thin dates and the colon by QA's measure; agenda lines over a busy wallpaper in dark | 024 T14 | improved by our measure, not repeated with QA's; the agenda lines stay as they are |
| Answer 021 in a work profile, with a real app that changes its icon, and on Android versions other than 14 | answer 021 | profiles by unit tests only; the rest not run |
| Black screenshots of the settings after the update from 0.8.0 | QA r38 part B | seen once by QA, not in its four later updates; not seen here. Cause not known |
| Real players: which of them report a pause between tracks, and how long | 026 D3 | only the media helper was used |
| Quick settings and taps at the top edge on Android versions other than 14 | 024 B2, B3, T11 | **not tried**: only an Android 14 image exists here. Tried on 14 with gesture and with 3-button navigation: the quick settings open, and taps at the top edge arrive (3 of 3 each time). On every other version an error, or no panel within 500 ms, opens the quick settings through the accessibility service where it is on, else the notification shade |
| Which widget the owner sees off center, and in which place | 024 E2 | the causes found with the helper are in `docs/history/STATUS-r39.md` and before; the owner's own widget wasn't tried |
| An app's generated widget preview | 024 E1 | needs Android 15; not run |
| TalkBack on the favorites page, the clock's style, the widget picker, the weather card and dismissing messages | 024 T24 | names, states and actions set, the card and others read with the probe; not listened to |
| Work-profile apps on the favorites page and as the weather app | 024 A, D1 | covered by unit tests; not run on the device |
| A weather app that was uninstalled (disabling was run) | 024 D1 | unit test only |
| Double tap on the media controls, and with a screen reader on | 024 B3 | ruled out in the code, not run |
| A message in search swiped away; messages of the wallpaper screen and the notification panel | 024 F2 | the same code, not run; the system's own toast (weather, some gestures) can't be swiped |
| The session with everything on | 011 T17 | not run in this round (last in round 35) |
| How the strip feels under a finger: lag, the changing tilt; how the media swipe feels | 026 | the emulator draws in software; for the owner's phone |
| The sliders, their previews and the media controls' dismiss action with a screen reader | 026 C3, D1 | names, values and actions are set and read with the probe, not listened to |
| Following the keyboard on Android 10 and earlier | 021 C2 | our own path was run through a debug switch; what those versions really report is not verified |
| A real keyboard with a number row, a split or a floating mode | 021 C1 | only the test keyboard and the image's own one were used |
| A screen reader on the results from the bottom | 021 T16 | the order was read and walked with the probe, not listened to |
| Favorites without their last rows after `tools/state.py` | round 35 | twice, 0 in 68 tries after it; the exact steps are in `docs/history`. Probably the tool, which wrote row by row; it writes in one step now. Not proven |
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
| Rows at the two smaller size steps are 37.6 and 41.6 dp high, in the app list and now on Home | 026 A2 | as the task asks; under the usual 48 dp for touch |
| Real icon packs other than the test packs | 013 T3 | none can be installed here; a 16,000-icon test pack was used |

## Measurements (31 December, release builds, interleaved, one emulator, no build and no other emulator running)
| | round 41 (c685b8a) | this build |
|---|---|---|
| Cold start, Default, ms, median (range), 24 starts each | 305.5 (272-615) | 300 (278-626) |
| Cold start, dark Frosted glass with the adjusted color clay, ms, 12 starts each | 293.5 (279-736) | 300.5 (278-583) |
| Memory, PSS 15 s after Home, Default, MB, median of 4 | 79.0 | 79.0 (0.0%) |
| Release APK, unsigned, bytes | 2,217,171 | 2,222,339 (+0.2%) |

The computer was restless: single starts took twice as long in both columns. A first run in Default (367 against 293.5 ms) was left out for that reason and repeated.

The swipe to search (031 E) wasn't touched in this round; its figures, and those with everything on, are in `docs/history/STATUS-r41.md`.
