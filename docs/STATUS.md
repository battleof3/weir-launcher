# Status

Round 44: version 0.10.0, versionCode 19. Faults from the two checks of round 42, memory and frames of the live preview, the refresh arrow's corner (answer 025), and Report a problem (035).
Weir (package `dev.cleanroom.launcher`) is a home-screen launcher built with Android Views, minSdk 26, targetSdk 36. Full check:
`gradle assembleDebug assembleRelease testDebugUnitTest lintDebug` (862 unit tests, 0 failed; lint without errors) and `tools/spelling.py` (nothing found). The APKs in `app/build/outputs` are built from the
round's last commit; the release one is unsigned, because no release key is kept here. Building, signing and the scripts named below are in `docs/BUILDING.md`. The previous
reports are in `docs/history` (`STATUS-r43.md` for the last round). The lead worked alone.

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
- **Weather (005, 024 D):** a tap opens a weather app (found automatically or picked) or the weather card; a long press always opens the card. An arrow at it, at the lower end first, where there is room (answer 025), and in the card refreshes it. It updates by itself every 30 minutes to 24 hours, 4 hours by default, or not at all; old weather is faded, then a dash (029). It takes touches in at least 48 by 48 dp where its neighbors leave room (025 M1).
- **Widget (004, 024 E):** picked by app, with previews; centered, a square one stays square.
- **Dot button (027):** every icon on it has one visible size, 25.5 dp on its longer side as drawn.
- **Favorites (024 A):** a page of their own to choose and order them. A favorite, dot button action or icon whose entry isn't listed is remembered for 14 days, or moves to the app's only other entry and finds its way back (answer 021).
- **Gestures (024 B, 025 M3):** swipe down for the notifications (or search), in the screen's outer 24 dp on the strip's side for the quick settings (it finds its way back after failures, answer 022); double tap to lock on empty space, the strip or the top edge (off by default).
- **Lock animation (032):** Home can close before the screen locks: CRT, CRT sideways, Fade, Shrink, Iris, Shutter, Tiles, Blinds or Random, Quick, Relaxed or an exact length. Off by default.
- **Icons (010, 013, 015, 016):** any installed pack, plates, sticky notes, category icons, an icon of its own for any app. The Icons screen
  gets and updates Arcticons. `-PnoInstaller`, `-PnoSteps`, `-PnoScreenTime`, `-PnoSms` leave parts out.
- **Settings (007, 012, 025):** nine pages of cards in three groups. Simple shows the 32 most used rows, Advanced all 70; a new install starts in Simple, an update in Advanced. The search knows every name and word of 0.9.0, everyday words for every row, and British spellings. While a control changes something on Home, the page turns transparent and Home itself shows it (025 F). Every choice, explanation and question opens in the page; settings are a task of their own in the recent apps.
- **Report a problem (035):** a page in About that puts a report or a wish together, shows every word of it, and hands it to a browser, the share sheet or the clipboard. Weir sends nothing. The last crash is kept on the phone for 30 days without its messages and goes in only if the user leaves it on.
- **Start:** Home's first frame is Home, with its favorites, icons, plates, strip, dot button and top area in place. 0.5.0 showed the
  wallpaper first.

## This round, item by item

| Item | Result |
|---|---|
| Settings search, letters typed fast (QA B-F1) | in c97b8fd 0 of 5 words were right straight after a page with Home behind it; now 27 of 27, from 0.3 s after the field has the cursor. The hex field of the color wheel wasn't tried |
| Check marks tapped quickly (A-F3) | 66 of 66 taps counted; before, one series in three lost one |
| Letter sliders over the letters they change (A-F1) | clear of them in the six cases tried |
| Names of wallpapers while a question is open (A-F2); a page's title | the names stay, the title stands still |
| Bars over a picture alone, Pure black and its light form with 3 buttons | readable. Android's own symbols in dark bars can't be changed, see below |
| 2. Memory after twenty visits | the previews of every app were made anew at each step of a slider, now only when what they depend on changes; the list keeps small keys instead of texts. Numbers under Measurements |
| 2. Frames while a slider is dragged | cause found: about 100 ms of the launcher's own work for each step. Input handling for the clock's size 102 ms before, 0.5 to 1 ms now; for the letters' travel 89 before, 23 to 30 now (debug builds). In release builds little of it shows: see Measurements |
| 025, where the arrow stands (1) | the first corner with room in the new order, in every clock layout, alignment, 60, 100 and 140%, low and in the block, with and without the agenda, with battery and alarm on and off: 204 cases each at the smallest, default and largest size, at the default size mirrored too, and at 320 dp with font 2.0: 0 wrong. The mirrored runs are at the default size only. See the table below |
| 025, touches, looks, no weather (2) | at the border: 20 of 20 refresh and 20 of 20 open the card, 2 dp to each side, in Standard in the block, Glance and Big. Twelve themes, light and dark, over the busy wallpaper looked at; 3:1 by the unit test. Weather off, no place, no clock: no arrow. A double tap doesn't lock, a long press opens the card |
| 025, update (3) | ten layouts and placements, light and dark, before and after: nothing else on Home differs. **Found here:** the arrow came some frames after the weather at every start, already in c97b8fd. Now it is in the first frame that has the weather, also on the first start after an update |
| 025, pictures (4) | `044-arrow-before-after`; for the owner all ten, light and dark, c97b8fd at the left and this build at the right |
| 035, page and row (T1, T2, T10) | in About in both modes, found by its words; 32 and 70 rows stay, 0 wrong in `tools/settings_check.py`. What is shown is what Share and Copy give, letter for letter (14 of 14). Twelve themes, 320 dp with font 2.0, mirrored, 3 buttons, animations off, a keyboard and the probe. `044-report`, `044-report-narrow`, `044-report-rtl` |
| 035, nothing private (T3), nothing sent (T11) | a marker in names of apps, places, calendars, a contact and in the crash's message: in none of the report, the address, the stored crash or the log. The marker in an own photo's name was checked by unit test only. 0 packets from the launcher in all of it |
| 035, address and limits (T4, T5) | every field comes back from the address; 1,500 emoji, English, Hebrew and Chinese letters stay under both limits, with both notices |
| 035, browsers (T6) | default, two without a default, one beside an app that takes the site's addresses, none: as asked. A build without a project address shows no GitHub button |
| 035, crashes (T7, T8), what is kept (T9) | main thread, another thread, out of memory, stack overflow, nine causes, before Home: 564 to 5,672 bytes, no message, the system's own handling as before; full storage and a cut-off file do no harm. The line goes after 30 days, a report or its removal. Words survive Back, font size, theme and the end of the process |
| Calendar events | the owner's answer is in DECISIONS: a tap keeps opening the event |
| Updates from 2e6c591, bd8a13a, c97b8fd | 84, 91 and 94 stored entries and all nine tables, the same after the update and a restart; from 2e6c591 the mode is added: Advanced |

For the owner, not in git: `/work/app/build/owner` (the arrow in ten layouts and placements, light and dark, before and after; the arrow in the twelve themes).

### Where the arrow stands, at the default size
"Was" is c97b8fd. With next alarm and battery shown there is less room.

| Layout | Favorites low | In one block with the clock |
|---|---|---|
| Standard | above the weather at the upper end, **as before**; beside it at the lower end if centered (was upper end) | lower end (was upper end); aligned to the end above it, as before |
| Big | lower end (was upper end). With alarm and battery: none if aligned to the start, else lower start (was upper start) | lower end (was upper end); with alarm and battery lower start (was upper start) |
| One line | lower end (was upper end); with alarm and battery below it, as before | lower end (was upper end); with alarm and battery none |
| Analog | lower end (was upper end). With alarm and battery none, except aligned to the end | none |
| Glance | lower end (was upper end); with alarm and battery lower start (was upper start) | the same |

No arrow on Home, of 48 cases each (Glance 12), with alarm and battery / without; the same as in c97b8fd:
| Size | Standard | Big | One line | Analog | Glance |
|---|---|---|---|---|---|
| smallest | 0 / 0 | 42 / 36 | 40 / 14 | 39 / 24 | 0 / 0 |
| default | 0 / 0 | 12 / 0 | 36 / 12 | 43 / 24 | 0 / 0 |
| largest | 0 / 0 | 12 / 0 | 24 / 0 | 14 / 0 | 0 / 0 |
| 320 dp, font 2.0 | 0 / 0 | 24 / 0 | 48 / 0 | 40 / 8 | 12 / 12 |

## Open or unverified items
| Item | Source | State |
|---|---|---|
| The arrow in the default layout stays above the weather | answer 025 | as the rules say: the date line under it takes touches over its whole width, which leaves 29 dp for the arrow's 48. See QUESTIONS 2 |
| Android's own symbols on dark 3-button bars | QA r42 B-F2, 032 C | **can't be changed**: Android draws them in an opaque #666666 on black. The bars of the launcher itself are readable now |
| The report on the real site, signed in and out, and in GitHub's own app | 035 F | the address was checked by its text only, taken apart again; nothing was opened on the web |
| The report page with TalkBack, and on Android versions other than 14 | 035 T10 | read with the probe and a keyboard; not listened to, not run |
| Late frames while a slider is dragged over the live preview | 025 J | **not met on the emulator**: 43 to 45% for the clock's size (c97b8fd 50%), 35 to 37% for the letters' travel and 65 to 68% in Frosted glass, both no better than before. What is left is the emulator's drawing; a phone has to judge |
| Memory after twenty visits, within 3 MB of the first | 025 T37 | theme page **met** (-0.8 and -3.4 MB in two runs). Clock previews **not met**: +5.8 and +7.9 MB, c97b8fd +8.2. With the memory cleaned first (debug build) nothing of the launcher's own grows; the cause of the rest was not found |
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
| First transparent frame within 100 ms | 025 J | **not proven**: some tries took up to 190 ms in the debug build; not timed on a release build |
| Settings that the preview script didn't reach | 025 T19 | uncovered icons, icon color, note color, the agenda's rows and media were not run |
| One frame of the lock screen before the display goes dark | 032 T9 | 3 of 11 locks with CRT, 8 of 10 with None: Android's own. Not preventable from a launcher |
| The lock animation on a real phone, and on Android versions other than 14 | 032 | **not tried**: unlocking, the process's return and the phone's own animation above all. On Android 8 there is no lock |
| The lock animation with a real incoming call or alarm, with a widget on Home, and with the status bar shown before | 032 B, T9, T10 | not run |
| The lock card's preview with another launcher as the default | 032 T12 | not run; the live preview itself was |


## Measurements
Release builds, 2 January, c97b8fd and this build in turn, one emulator, nothing else running.

| | c97b8fd | this build |
|---|---|---|
| Cold start, Default with the clock, ms, median (range), 18 starts each | 278 (244-293) | 281 (267-314) |
| The same with weather | 283.5 (265-311) | 277.5 (257-305) |
| The same with weather and a stored crash | 275 (267-288) | 278.5 (256-300) |
| Memory with weather, PSS 15 s after Home, MB, median of 4 (range) | 88.6 (87.9-89.6) | 88.2 (86.6-88.3) |
| Release APK, signed for measuring, bytes | 2,297,448 | 2,326,176 (+1.3%, nearly all of it Report a problem) |
| Late frames while a slider is dragged, two runs: clock size | 49.6, 50.4% | 45.1, 42.6% |
| how far letters come out | 34.8, 32.8% | 35.3, 36.6% |
| clock size in Frosted glass | 62.9, 65.7% | 67.6, 65.4% |
| Memory, 1st to 20th visit, MB: theme page | 78.7 to 85.1 | 81.7 to 80.9; 85.8 to 82.4 |
| clock previews | 76.0 to 84.2 | 75.4 to 81.2; 78.6 to 86.6 |

The first of the two memory runs of this build was made with the code before Report a problem. Settings pages and search after the swipe weren't timed again (`docs/history/STATUS-r43.md`).
