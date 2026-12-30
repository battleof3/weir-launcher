# Status

Round 40: version 0.10.0 (versionCode 15), the first of its two parts: task 025 A to E and M, and J to L where they apply. The version is finished
with the second part. Weir (package `dev.cleanroom.launcher`) is a home-screen launcher built with Android Views, minSdk 26, targetSdk 36. Full check:
`gradle assembleDebug assembleRelease testDebugUnitTest lintDebug` (761 unit tests, 0 failed; lint without errors) and
`tools/spelling.py` (nothing found). The APKs in `app/build/outputs` are built from the round's last commit; the release one is unsigned,
because no release key is kept here. Building, signing and the scripts named below are in `docs/BUILDING.md`. The previous reports are in
`docs/history` (`STATUS-r39.md` for 0.9.0). The lead did this round alone; no workers were used.

## What the build does
Everything edition 2 describes, with:
- **Themes (008, 014, 016):** Default, Daylight, Night, Pure black, Wallpaper tint, Paper, Frosted glass, Glass, Aero, Skeuomorphic, Hive,
  Cat café, each in light and dark. "Light or dark" is kept per theme: Light, Dark, Follow the system, Day and night. A dot button action
  and a quick settings tile flip it. 28 matching wallpapers. 21 accents, and up to three from the wallpaper.
- **Movement (017):** lists pulled past an end follow the finger and spring back (on by default). Parallax while scrolling, per theme, and
  parallax with tilt, Subtle or Full (both off by default).
- **Strip companions (018):** Off, the theme's own, or one of ten small characters. Off by default.
- **Media controls (006, 019):** the cover whole in its own shape, title and artist beside it, previous, play or pause and next below them (jumps back and forward where a player offers only those, dimmed where it offers neither for the moment), straight on the wallpaper
  without a background. Shown above the favorites while something plays and ten minutes after a pause. A sideways swipe removes them until the player starts anew, and pauses it (026; a switch turns the pausing off).
- **Home (020):** favorites low on the screen (default), in one block with the clock, or below a top area of a set height. Rows, icons and labels as in the app list (026): 48 dp at the default size. A list that doesn't fit is cut along a straight line.
- **Letter strip (020, 026):** Letter size Compact (default) or Larger, both in the bright colors. The letters follow the finger along a curve, stop at 29% of the screen's width, and lean toward the finger, a little differently at each pass. How far letters come out, Distance from your finger and Letter tilt change these.
- **Search results (021):** from the top (default) or from the bottom, upward from the field.
- **Clock (008 B, 024 C):** layouts Standard, Big, One line, Analog, Glance; next alarm, battery, steps, screen time. Clock style sets the weight of the time and of the other texts, the size (60 to 140%) and the alignment.
- **Weather (005, 024 D):** a tap opens a weather app (found automatically or picked) or the weather card; a long press always opens the card. It takes touches in at least 48 by 48 dp where its neighbors leave room (025 M1).
- **Widget (004, 024 E):** picked by app, with previews; centered, a square one stays square.
- **Favorites (024 A):** a page of their own to choose and order them. A favorite, dot button action or icon whose entry isn't listed is remembered for 14 days, or moves to the app's only other entry and finds its way back (answer 021).
- **Gestures (024 B, 025 M3):** swipe down for the notifications (or search), in the screen's outer 24 dp on the strip's side for the quick settings; double tap to lock on empty space, the strip or the top edge (off by default).
- **Icons (010, 013, 015, 016):** any installed pack, plates, sticky notes, category icons, an icon of its own for any app. The Icons screen
  gets and updates Arcticons. `-PnoInstaller`, `-PnoSteps`, `-PnoScreenTime`, `-PnoSms` leave parts out.
- **Settings (007, 012, 025):** nine pages of cards in three groups. Simple shows the 30 most used rows, Advanced all 66; a new install starts in Simple, an update in Advanced. The search knows every name and word of 0.9.0. Every choice, explanation and question opens in the page; settings are a task of their own in the recent apps.
- **Start:** Home's first frame is Home, with its favorites, icons, plates, strip, dot button and top area in place. 0.5.0 showed the
  wallpaper first.

## This round, item by item
| Item | Result |
|---|---|
| M1 weather's touch target (T17a) | 1224 cases by script: five layouts, sizes 60, 100, 140%, each alignment, low and in the block, with and without the agenda, at three size steps, normal and right to left. 0 wrong: nothing overlaps, and a target is under 48 dp only where neighbors leave no room (72 cases at the smallest step, 73 mirrored; 44 at the default; none at the largest). The smallest: Analog 48 x 30 dp in the block, 48 x 35.6 at 60%; Big 48 x 39.6 with the agenda; One line at 60% 43.6 x 48; at the default step Analog 52.8 x 38.4. Tap and long press at the middle and the edges work in all five layouts (long press not run for Standard). 15 pictures against 0.9.0: 14 identical, one differs in the status bar only |
| M2 icon on loan (T17b) | returned after 1, 13, 15 and 75 days, running and restarted, and with an icon of its own chosen before or during the loan: 0 failed |
| M3 the quick settings' zone (T17c) | 4, 12 and 20 dp from the edge open the quick settings, 28, 48 and 90 dp the shade (or search): strip right, left, hidden, mirrored, both kinds of navigation. **At 12 dp 10 of 10 with gestures, 9 of 10 with 3 buttons** (the first swipe right after the navigation was switched got the shade). Scrubs on the letters open neither. 024 T7: 3 of 3. `docs/screenshots/040/zone.png` |
| A, B pages and modes (T1, T2, T9, T10) | the built pages equal the task's table, read by script: **30 rows in Simple, 66 in Advanced**, none dimmed with everything in effect. The numbers in "More in Advanced" are right with none, one and all changed (all: Appearance 6, Icons 7, Clock 5, Home 3, App list 8, Dot button 1, Search 2, Notifications 5). A new install starts in Simple, updates in Advanced, and it stays so. Pictures in `docs/screenshots/040/`: `simple.png`, `advanced.png`, `simple-dark.png`, `advanced-dark.png` |
| Rows without effect (T11), Custom (T12), mode changes nothing (T8) | 29 rows dimmed in Advanced, each with its reason; Simple leaves out 11. Custom asks in place, keeps on cancel, replaces on confirm. Switching the mode changes one stored value and no pixel of Home and the app list |
| Merged rows, companion (T5, T15), ways in (T6, T7) | right; the companion comes back after off and on and a force stop. 91 of 91 links lead to their row in both modes; the weather card, the search panel's button, the long press on Home's top and the message after hiding the dot button tapped by hand in both. After the process was ended, the recent apps bring back the same page at the same place (012 D) |
| C search (T13, T14) | 2012 names and words of the table and of 0.9.0, in both modes: 0 not found. `search.png` |
| Updates with real data (T9, T16) | from 2e6c591 with every value changed: 80 of 80 stored values the same before and after. From 8fbd8d0: 68 of 68; the first change of a setting then brings the changes 0.9.0 made once (letter values at their defaults, Compact). A damaged mode counts as Advanced and nothing else changes |
| Themes (T3) | first screen and Appearance with an open section looked at in twelve themes, light and dark; the contrast test covers cards and edges. `themes.png` |
| Layout (T4) | 0 texts cut off or overlapping on any page at five size steps, mirrored, with 3 buttons and animations off, and in 39 opened sections. Font size 2.0 on a 320 dp wide screen: only addresses in About break inside a word. `rtl.png`, `large-font.png` |
| Screen reader's view, keyboard (T17) | headings, chosen mode, expanded state and the reasons of dimmed rows are there; a keyboard alone switches the mode, reaches every row and answers a Custom row |
| QA round 39 | part A = M2, part B = M1, both fixed. Part C: scrolling with 20 favorites and the memory after the widget picker are left (below) |

## Open or unverified items
| Item | Source | State |
|---|---|---|
| Theme page, live preview, Wallpaper row with own photos, companion offer | 025 F to I | **next round (025b)**. Until then the row Wallpaper opens the wallpaper screen of 0.9.0, and the small previews in rows are still there |
| The mode switches, and search follows a letter, within 100 ms | 025 J | medians hold (59 to 63 and 59 to 84 ms); single tries took up to 152 ms on the software-drawn emulator. A phone has to judge. The page About was not timed |
| TalkBack in the new settings | 025 T17 | names, states, headings, reasons and the order read with the probe; everything done with a keyboard alone; not listened to |
| The Hebrew note under Weather says it is the only feature that uses the internet | seen this round | not true since the icon pack installer. The English text is corrected; Hebrew texts are to stay as they are, so the owner has to decide |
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
| 006 T5 (the weather's refresh schedule), 013 T1 to T6 in full | 024 D, F | not rerun; the schedule wasn't changed |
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

## Measurements (30 December, release builds, interleaved, one emulator, no build and no other emulator running)
Measured with the round's code; only one line of text was changed and unused texts were removed after it.

| | 0.9.0 (2e6c591) | this build |
|---|---|---|
| Cold start, ms, median (range), 36 starts each | 99.5 (90-330) | 99.5 (90-145) |
| The same in an earlier run, 20 starts each, the computer busier | 154.5 (130-479) | 160.0 (125-375) |
| Memory, PSS 15 s after Home, Default, MB, median of 4 | 81.7 | 81.8 |
| Memory, previews and media, MB, median of 4 | 84.9 | 85.7 (+0.8%) |
| Release APK, unsigned, bytes | 2,138,611 | 2,169,299 (+1.4%) |

The figures are lower than in round 39 for both builds: the computer was faster this time, so only the two columns can be compared.

Settings (025 J), 200 apps and everything on, ms from the touch to the end of the third frame after it, median (range). First run (2 to 12 per figure):

| | 0.9.0 | this build | Limit |
|---|---|---|---|
| Settings open | 85 | 106 (64-236) | 300 |
| Pages | 57 to 99 | 77 (Notifications) to 164 (Appearance, 70-233); App list and letters up to 252 | 300 |
| Switching the mode | - | 63 (52-152) | 100 |
| Search, first letter | 388 | 113 (76-151) | 100 |
| Search, next letters | 164 | 63 (56-146) | 100 |

Second, shorter run with the search prepared when its field gets the focus (1 to 6 per figure): settings open 69 against 76 (65-185); Appearance 94 against 134;
the other pages 55 to 102; mode 59 (48-148); **first letter 267 against 84**, next letters 161 against 59 (57-75).
