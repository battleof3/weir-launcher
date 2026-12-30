# Status

Round 38: the feedback of QA round 37 and task 026, which complete version 0.9.0 (versionCode 13). Weir (package
`dev.cleanroom.launcher`) is a home-screen launcher built with Android Views, minSdk 26, targetSdk 36. Full check:
`gradle assembleDebug assembleRelease testDebugUnitTest lintDebug` (720 unit tests, 0 failed; lint without errors) and
`tools/spelling.py` (nothing found). The APKs in `app/build/outputs` are built from the round's last commit; the release one is unsigned,
because no release key is kept here. Building, signing and the scripts named below are in `docs/BUILDING.md`. The previous reports are in
`docs/history` (`STATUS-r37.md` for task 024).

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
- **Letter strip (020, 026):** Compact (default) or Larger, both in the bright colors. The letters follow the finger along a curve, stop at 29% of the screen's width, and lean toward the finger, a little differently at each pass. Letter travel, Distance from your finger and Letter tilt change these.
- **Search results (021):** from the top (default) or from the bottom, upward from the field.
- **Clock (008 B, 024 C):** layouts Standard, Big, One line, Analog, Glance; next alarm, battery, steps, screen time. Clock style sets the weight of the time and of the other texts, the size (60 to 140%) and the alignment.
- **Weather (005, 024 D):** a tap opens a weather app (found automatically or picked) or the weather card; a long press always opens the card.
- **Widget (004, 024 E):** picked by app, with previews; centered, a square one stays square.
- **Favorites (024 A):** a page of their own to choose and order them.
- **Gestures (024 B):** swipe down for the notifications (or search), on the strip's side for the quick settings; double tap to lock on empty space, the strip or the top edge (off by default).
- **Icons (010, 013, 015, 016):** any installed pack, plates, sticky notes, category icons, an icon of its own for any app. The Icons screen
  gets and updates Arcticons. `-PnoInstaller`, `-PnoSteps`, `-PnoScreenTime`, `-PnoSms` leave parts out.
- **Settings:** every choice, explanation and question opens in the page; settings are a task of their own in the recent apps.
- **Start:** Home's first frame is Home, with its favorites, icons, plates, strip, dot button and top area in place. 0.5.0 showed the
  wallpaper first.

## This round, item by item
**For the owner:** the pictures T12 asks for, light and dark, are in `~/owner-sheets` (`026-*.png`), not in git. Key pictures are in `docs/screenshots/038`: Home beside the list, the letters, the media controls before and after, being swiped away and their setting, 20 favorites, the update.

**Feedback of QA round 37**
| Item | Result |
|---|---|
| 024 C3, a centered date cut off at large text | **fixed**: the date takes its short form, then smaller letters, and is never cut; looked at in all layouts at 320 dp and font size 2.0 |
| Favorites page: the check box lost its role for screen readers | **fixed**: the role was right in 4 of 4 node dumps, after ticking too; ea13a43 showed the fault |
| 024 T17, memory after the first opening of the widget picker | **left, explained**: +3.7 MB after the first closing, +0.8 and +1.3 MB after the second and third (one run, debug build). It is mostly native memory. Probably the apps' icons, the platform's code for widgets and what its allocator keeps; that is inferred, no heap dump was made. No small and safe way to give it back was found, and 0.8.0 is over the limit as well |
| 024 T22, the letters' edges on Pure black | **left on purpose**: last round's contrast fix (`478e45f`) draws the letters' shadow four times instead of three, which makes their edges look heavier. Compact's letters now have it too (026 C4) |
| The quick settings helper that makes the route fail | **documented** in `docs/BUILDING.md` and run: error, silence, and back to normal |

**Task 026**
| Part | Result |
|---|---|
| A, favorites like the list (T1 to T7) | **met**, but for the last line. Rows, icons and labels are the list's at all five steps, on either side and right-to-left; the list itself hasn't changed by a pixel. Nine rows fit on 360 x 640 dp with 3 buttons. In the block a widget starts at the icons' line and the first icon is 24 dp below it. Dragging works on the reorder screen and the favorites page. **Not photographed:** 360 x 800 dp (implied by the smaller screen). T2 at the smallest and largest step was looked at in 5 of 12 themes, at the default step in all |
| B, straight ends (T8) | **met** with 20 favorites in the three placements, with and without media, in Default, Glass and Skeuomorphic. The recording was made in Skeuomorphic. The springy pull past the end is shown by a unit test only |
| C, the letters (T9 to T9f) | **met**: the table's numbers at d = 0, 30, 71, 130, 180 and 250 dp for both sizes, both edges, right-to-left; both ends of every slider on 432 and 320 dp; with animations off nothing tilts. **Two limits:** with a wide letter (W, X) on small screens or at 36 degrees the angle can change by up to 14 degrees over a twentieth of a slot; no jump was seen in recordings. T9f (same colors in twelve themes) was judged by eye, its contrast not measured |
| D, swiping the media controls away (T13 to T16) | **met**, see below |
| T10, speed | cold start and scrubbing **met**; **the scroll on Home is not**: see "Measurements" |
| T11 | versionName 0.9.0, versionCode 13 |

**The media swipe (D).** Long swipes and short flings to both sides from the title, the picture, play/pause and a dimmed button: the controls went and the player logged one pause and nothing else, also with force-RTL and with animations off (there from two of
the four places each). Short swipes sprang back and sent nothing; vertical drags and taps work as before. T14 and T15 were run case by case: paused, setting off, a player that ignores the pause, Home left at once, buffering, a new track, short and long pauses, light and
dark, the lock screen, two sessions, a new session. The screen reader's action is called "Dismiss and pause" or "Dismiss" and does the same (run with the probe).

**Found on the way:** the speed of a sideways fling was measured relative to the moving row, so short flings on notification rows hardly ever dismissed: 1 of 20 in ea13a43, 28 of 30 now. On the media controls 20 of 20.

**Update from 0.8.0** (`8fbd8d0`, its own stored data, this build installed over it), three cases: travel, spread, tilt and other settings changed; only another setting changed; nothing changed. Every one has the new curve and Compact; all other settings and
the nine favorites are the same. Larger, new slider values and "Pause when swiped away" off, chosen afterward, survived a restart and another installation. The three old slider values and the old size stay in the file unread until the next change of a setting.

**Workers:** none; the round was done alone.

## Open or unverified items
| Item | Source | State |
|---|---|---|
| Scrolling Home with 20 favorites is slower than in ea13a43 | 026 T10 | **not met on the emulator**, because more rows are on screen; see "Measurements". A phone has to judge |
| A favorite ("Notifier") was gone after the system's framework was restarted | seen once this round | **open**: 0 of 3 later restarts. A favorite whose activity the system doesn't list while the app's others are there is dropped at once; whether that happened isn't proven |
| Real players: which of them report a pause between tracks, and how long | 026 D3 | only the media helper was used |
| Quick settings and taps at the top edge on Android versions other than 14 | 024 B2, B3, T11 | **not tried**: only an Android 14 image exists here. Tried on 14 with gesture and with 3-button navigation: the quick settings open, and taps at the top edge arrive (3 of 3 each time). On every other version an error, or no panel within 500 ms, opens the quick settings through the accessibility service where it is on, else the notification shade |
| Which widget the owner sees off center, and in which place | 024 E2 | the causes found with the helper are below; the owner's own widget wasn't tried |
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
| Rows at the two smaller size steps are 37.6 and 41.6 dp high, in the app list and now on Home | 026 A2 | as the task asks; under the usual 48 dp for touch |
| Real icon packs other than the test packs | 013 T3 | none can be installed here; a 16,000-icon test pack was used |

## Measurements (29 December, release builds, interleaved, one emulator, no build and no other emulator running)
Measured with the build before the last commit, which changes scripts and documents only.

| | 0.8.0 (8fbd8d0) | ea13a43 | this build |
|---|---|---|---|
| Cold start, clock and nine favorites, ms, median (range), 20 starts each | 274 (254-303) | 275 (264-294) | 276 (259-300) |
| Memory, PSS 15 s after Home, Default, MB, median of 6 | 79.5 | | 79.0 |
| Memory, previews and media, MB, median of 6 | 82.7 | | 82.7 |
| Release APK, unsigned, bytes | 2,061,195 | 2,131,047 | 2,134,903 (+3.6% over 0.8.0, +0.2% over ea13a43) |

**Scrubbing**, blocks of 20 s, Compact in every build, medians; two separate runs:
| | 90% of frames within, ms | Missed, % | Memory 10 s after, MB |
|---|---|---|---|
| ea13a43 / this build / tilt at 36 degrees, 4 blocks | 48 / 48 / 48 | 17.2 / 17.4 / 17.0 | 70.4 / 69.3 / 69.5 |
| 0.8.0 / this build, 3 blocks | 48 / 48 | 17.1 / 17.3 | 75.2 / 69.6 |

Glass wasn't measured this round.

**Scrolling Home with 20 favorites**, six swipes, medians:
| | 90% / 95% of frames within, ms | Late frames |
|---|---|---|
| ea13a43 / this build, 5 runs each | 48 / 48 and 53 / 61 | 77 of 248 and 90 of 247 |
| This build at the largest size, about as many rows as ea13a43 at the default, 3 runs | 48 / 48 | 80 of 253 |
| ea13a43 at the smallest size, about as many rows as this build at the default, 3 runs | 48 / 57 | 89 of 246 |

So the scroll is slower than before (T10 not met), and the number of rows on screen explains it: at equal numbers of rows both builds are alike. The rows' size is what the task asks for (DECISIONS, "Task 026 A").
