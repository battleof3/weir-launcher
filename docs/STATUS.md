# Status

Round 43: version 0.10.0, versionCode 18. The second half of the settings redesign (025 F to I, with the rest of 028), faults from the last two checks, a quicker search after the swipe,
and the lock animation (032). Weir (package `dev.cleanroom.launcher`) is a home-screen launcher built with Android Views, minSdk 26, targetSdk 36. Full check:
`gradle assembleDebug assembleRelease testDebugUnitTest lintDebug` (843 unit tests, 0 failed; lint without errors) and `tools/spelling.py` (nothing found). The APKs in `app/build/outputs` are built from the
round's last commit; the release one is unsigned, because no release key is kept here. Building, signing and the scripts named below are in `docs/BUILDING.md`. The previous
reports are in `docs/history` (`STATUS-r42.md` for the last round). The lead worked alone.

## What the build does
Everything edition 2 describes, with:
- **Themes (008, 014, 016):** Default, Daylight, Night, Pure black, Wallpaper tint, Paper, Frosted glass, Glass, Aero, Skeuomorphic, Hive,
  Cat café, each in light and dark. "Light or dark" is kept per theme: Light, Dark, Follow the system, Day and night. A dot button action
  and a quick settings tile flip it. 28 matching wallpapers. A theme page shows each theme as it looks; below it are the theme's wallpapers, your own photos and other apps' wallpapers (025 G, H). The first theme with a companion offers it once (025 I). 21 accents, up to three from the wallpaper, and a custom color from a wheel or a hex value, made readable on each theme (028), as the fixed ones are (answer 024).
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
- **Lock animation (032):** Home can close before the screen locks: CRT, CRT sideways, Fade, Shrink, Iris, Shutter, Tiles, Blinds or Random, Quick, Relaxed or an exact length. Off by default.
- **Icons (010, 013, 015, 016):** any installed pack, plates, sticky notes, category icons, an icon of its own for any app. The Icons screen
  gets and updates Arcticons. `-PnoInstaller`, `-PnoSteps`, `-PnoScreenTime`, `-PnoSms` leave parts out.
- **Settings (007, 012, 025):** nine pages of cards in three groups. Simple shows the 32 most used rows, Advanced all 70; a new install starts in Simple, an update in Advanced. The search knows every name and word of 0.9.0, everyday words for every row, and British spellings. While a control changes something on Home, the page turns transparent and Home itself shows it (025 F). Every choice, explanation and question opens in the page; settings are a task of their own in the recent apps.
- **Start:** Home's first frame is Home, with its favorites, icons, plates, strip, dot button and top area in place. 0.5.0 showed the
  wallpaper first.

## This round, item by item

| Item | Result |
|---|---|
| A. Letters typed right after the swipe | in bd8a13a 3 of 40 tries were out of order; now 60 of 60 are right |
| A. Swipe up at the edge opposite the strip | that edge is the strip's second one ("Use the strip from both edges", on by default) and holds the touch. With the switch off, 6 of 6 swipes open search. Kept (DECISIONS) |
| A. Settings search | British spellings and other variants find what the American word finds; "weather", "cat" and other plain names show their main setting first. The hex field has a box in every theme |
| B. Two calendar cards, one Back from a day | both are the calendar app's own doing and can't be changed from here (DECISIONS; QUESTIONS 2) |
| C. "Reset the icons you chose" isn't found with no icon chosen | as designed: the search finds only rows that are there |
| 1a. Search after the swipe | **better than bd8a13a, not as early as abbc03c**, see the table below. The time was in the drawing: full-screen layers and programs the GPU compiles at the first opening. In abbc03c the first frame after the decision held a search that was still invisible, which makes its figure small. The letter comes sooner than in either build |
| 025 F, live preview | the real Home stands behind the page for every setting tried; "–" rows stay opaque. 42 to 190 ms from the change to the transparent page in most tries (debug build). Touch, Back, Home, ten quick switches, longer time to act, keyboard, touch exploration, split screen, animations off: as asked. With a magenta second launcher as the default: 84 frames recorded, none of it seen. Nothing counted, posted or granted; with real notifications only invented examples show. Pictures `043-slider`, `043-choice`, `043-notice-sample` |
| 025 F, found while checking | each visit with a preview left one Home in memory (21 MB after twenty): fixed. The example for "Text shown for a group" lay under its own control: that section opens at the top now |
| 025 G, theme page | twelve tiles; each choice seen on Home and back at the same place. A tile partly under the bottom part comes clear of it. The offer, the three targets, canceling and Back: the system's wallpaper changes only with "Set wallpaper". `043-offer`, `043-themes-light` |
| 025 H, photos and other apps | large, wide, turned and animated photos are set upright, the damaged one and a text file give a message; no permission more, no copy kept. The sample wallpaper app's picture shows on Home, and the way back leads to the theme page. A policy that forbids wallpapers is named |
| 025 I, companion offer | once, after every way of ending it, a force stop, an update and a screen that went off; not with a companion on. Both the offer and the tile stay usable beside it |
| 028, the rest for 025b | dragging on the color wheel shows Home (39 ms, debug build) and the page comes back; a typed hex value applies at once and leaves the page as it is, as the task says; with Paper, which uses no accent, the page stays opaque |
| 032, styles | all eight in Default, Glass, Paper (light and dark), Pure black and Night dark, Daylight light: nothing changes at 0, every pixel is black at 1. Iris closes on the place touched, mirrored too. Random: 50 locks, eight styles, none twice in a row. `043-lock-styles` |
| 032, the lock is certain | power button (also with a phone that locks later), shade, another app, a call (the dial screen stood in for it), blocked main thread, refused or silent request, process stopped halfway: locked each time, asked once, Home whole after it. Keys and touches open nothing. The same with 3 buttons for keys, power button, shade and another app |
| 032, unlocking | 100 of 100 recordings (half with a PIN, half woken at once) show Home whole from its first frame |
| 032, times | the request goes out 28 to 43 ms after the chosen length (median, 300 ms); first frame after 6 to 12 ms. With None the lock comes 1 ms after the second tap in bd8a13a and now (25 each) |
| 032, while it plays | music plays on, the companion stands still, the tilt sensor stops and comes back (3 of 3). The dot button's menu covers every lock gesture, so the two can't meet |
| 032, card and search | 32 rows in Simple, 70 in Advanced, 0 wrong in `tools/settings_check.py`; reasons and the phone's own animation tried with three tables. The preview never locks. `043-lock-card` |
| Updates | bd8a13a 102, 2e6c591 97, 8fbd8d0 92 stored entries, all the same after the update and a restart; from the last two the mode is added: Advanced |
| Mirrored, 320 dp with font 2.0, 3 buttons, keyboard, accessibility probe, animations off | theme page, photo confirmation, companion card, lock card: looked at, nothing cut or out of reach |

For the owner, not in git: recordings in `/tmp/weir-r43/owner/025` (slider, choice, switch, a theme with its wallpaper) and `/tmp/weir-r43/owner/032` (each style in a dark and a light theme: Quick, Relaxed, then slowed to 1.5 s);
pictures of the first screen, a page in both modes and the theme page, light and dark, in `/tmp/weir-r43/key`.

## Open or unverified items
| Item | Source | State |
|---|---|---|
| The way to the quick settings on other Android versions | answer 022 | run on Android 14 only, the one image here; the ordinary way isn't a public call, so another version may differ |
| How much larger the space between sections looks | answer 023 | 32 dp as drawn, as the criterion says; before it was drawn at 27.6 dp, not 24. See QUESTIONS |
| A widget that scrolls by itself, swiped sideways or with two fingers | 031 T12 | up and down run with a list widget of our own; no other app's was tried |
| Frames while the wheel is dragged | 028 T5 | **not proven**: 43% late in Night, where plain scrolling of the same page has 51%; the software-drawn emulator is over the limit of 5% by itself |
| An emulator that ends at 320 dp with font 2.0 | seen in round 41 | six times in the worker's instance ("Failed to find ColorBuffer" in its log), never in the lead's with the same size and font. Cause not known |
| TalkBack on the arrow, the slider, the wheel and search from the top | 028, 029, 031 | names, order, values and announcements read and walked with the probe and a keyboard; not listened to |
| The assist request | 031 T9 | the launcher has never offered itself for it, so there is nothing that opens search |
| Ten letters typed at once right after the swipe | 031 T6 | all arrive, in order, 20 of 20; on the busy computer the last ones up to 2 s late |
| The list under a keyboard of 420 dp on a screen 569 dp high | 031 T18 | 55 dp are left, less than one row; the rows are cut there |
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
| Search's first frame after the swipe, against abbc03c | 1a | **not as early as there**: 71 to 123 ms against 26 to 42 for later openings. A phone has to judge |
| Late frames while a slider is dragged over the live preview | 025 J | **not met on the emulator**: 60% with Default, 88% with everything on in Glass, where scrolling a page has 19% and pulling Home 42%. The launcher's own work is under 1 ms a frame; the rest is the emulator's drawing |
| First transparent frame within 100 ms | 025 J | **not proven**: some tries took up to 190 ms in the debug build; not timed on a release build |
| Memory after twenty visits, within 3 MB of the first | 025 T37 | **not met**: previews +3.9 MB, theme page +7.3 MB, nearly all in the first ten; no screen is left over |
| Settings that the preview script didn't reach | 025 T19 | uncovered icons, icon color, note color, the agenda's rows and media were not run |
| One frame of the lock screen before the display goes dark | 032 T9 | 3 of 11 locks with CRT, 8 of 10 with None: Android's own. Not preventable from a launcher |
| The lock animation on a real phone, and on Android versions other than 14 | 032 | **not tried**: unlocking, the process's return and the phone's own animation above all. On Android 8 there is no lock |
| The lock animation with a real incoming call or alarm, with a widget on Home, and with the status bar shown before | 032 B, T9, T10 | not run |
| The lock card's preview with another launcher as the default | 032 T12 | not run; the live preview itself was |

## Measurements (31 December, release builds, interleaved, one emulator, no build and no other emulator running)
| | bd8a13a | this build |
|---|---|---|
| Cold start, Default, ms, median (range), 24 starts each | 279.5 (261-295) | 273 (254-302) |
| The same again, 18 each; with CRT chosen | 275 (265-295) | 276 (265-286); CRT 274.5 (259-288) |
| The same with the last commit's code, 16 each | 276.5 (259-286) | 281 (265-308) |
| Memory, PSS 15 s after Home, Default, MB, 8 samples; last code, 4 | 76.4; 76.6 | 77.2 (+1.1%); 77.2 (+0.7%), see DECISIONS |
| Memory with None and with CRT, MB, 8 each | | 81.2 and 81.2 |
| Release APK, signed for measuring, bytes | 2,244,200 | 2,297,448 (+2.4%; the lock animation 16,384) |
| Settings open, ms | 72 | 74 |
| Pages (limit 300), ms: Appearance, Icons, Clock and weather, Home | 147, 95, 72, 77 | 144, 113, 73, 76 |
| App list and letters, Dot button, Search, Notifications, ms | 68, 59, 57, 59 | 81, 53, 53, 76 |
| Mode switch; search, first and next letters (limit 100), ms | 60; 81, 55 | 77 (up to 164); 75, 72 |
| Theme page (limit 400), everything on, ms, three runs of 12 | | 154, 155, 130 (93-295) |

Search after the swipe, `tools/open_bench.py`, field at the top, ms from the decision, medians (16 each against bd8a13a, 8 each against abbc03c):
| Opening, lift after | first frame: bd8a13a, now | letter: bd8a13a, now | first frame: abbc03c, now | letter: abbc03c, now |
|---|---|---|---|---|
| First, up, 80 ms | 182, 152 | 114, 34 | 72, 168 | 81, 40 |
| First, up, 300 ms | 188, 190 | 57, 39 | 71, 194 | 75, 47 |
| First, down, 80 ms | 186, 154 | 69, 34 | 56, 145 | 78, 35 |
| First, down, 300 ms | 208, 211 | 166, 48 | 73, 209 | 78, 40 |
| Later, up, 80 ms | 76, 71 | 82, 34 | 33, 80 | 67, 37 |
| Later, up, 300 ms | 139, 103 | 89, 42 | 29, 111 | 62, 50 |
| Later, down, 80 ms | 95, 71 | 96, 32 | 26, 75 | 72, 42 |
| Later, down, 300 ms | 137, 119 | 84, 44 | 42, 123 | 72, 41 |

Late frames in the opening: 23.5% in bd8a13a and 23.2% now; 16.0% in abbc03c and 24.8% now. Only the cold start, the memory and the size were measured again with the last commit's code; it differs by two small repairs in settings and the keyboard's listener.
