# Status

Round 37: the feedback of QA round 36 and task 024, which make version 0.9.0 (versionCode 12). Weir (package
`dev.cleanroom.launcher`) is a home-screen launcher built with Android Views, minSdk 26, targetSdk 36. Full check:
`gradle assembleDebug assembleRelease testDebugUnitTest lintDebug` (700 unit tests, 0 failed; lint without errors) and
`tools/spelling.py` (nothing found). The APKs in `app/build/outputs` are built from the round's last commit; the release one is unsigned,
because no release key is kept here. Building, signing and the scripts named below are in `docs/BUILDING.md`. The previous reports are in
`docs/history` (`STATUS-r36.md` for task 023).

## What the build does
Everything edition 2 describes, with:
- **Themes (008, 014, 016):** Default, Daylight, Night, Pure black, Wallpaper tint, Paper, Frosted glass, Glass, Aero, Skeuomorphic, Hive,
  Cat café, each in light and dark. "Light or dark" is kept per theme: Light, Dark, Follow the system, Day and night. A dot button action
  and a quick settings tile flip it. 28 matching wallpapers. 21 accents, and up to three from the wallpaper.
- **Movement (017):** lists pulled past an end follow the finger and spring back (on by default). Parallax while scrolling, per theme, and
  parallax with tilt, Subtle or Full (both off by default).
- **Strip companions (018):** Off, the theme's own, or one of ten small characters. Off by default.
- **Media controls (006, 019):** the cover whole in its own shape, title and artist beside it, previous, play or pause and next below them (jumps back and forward where a player offers only those, dimmed where it offers neither for the moment), straight on the wallpaper
  without a background. Shown above the favorites while something plays and ten minutes after a pause.
- **Home (020):** favorites low on the screen (default), in one block with the clock, or below a top area of a set height. Rows of 60 dp with 40 dp icons.
- **Letter strip (020, 023):** Larger (default) or Compact. The strip opens up with the finger: the selected letter comes out to 40% of the width at most, its neighbors move 77 dp apart, and the letters lean toward the finger, each a little differently, by 24 degrees at most. Letter travel, Letter spread and Letter tilt change these.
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
**For the owner:** pictures of the final build are in `docs/screenshots/037`. The sheets T27 asks for, light and dark, are in `~/owner-sheets` (`024-*.png`), not in git.

**Feedback of QA round 36**
| Item | Result |
|---|---|
| Memory after the first scrub (part C) | **Cause:** not memory in use, but pictures no longer used, native memory that the runtime frees only when it collects. After a forced collection both builds have the same (56.9 to 57.1 MB native). Fixed: one collection, off the main thread, 4 s after the strip was used. See "Measurements" |
| Typing with results from the bottom (part C) | no cost of its own found: 31.3% missed from the bottom, 31.8% from the top in a first run. Nothing changed. **Not met in every run**, see "Measurements" |
| 020 T18, the letters' contrast against a label (part D) | **better**: before, 15 of 48 states were below the label, by up to 4%; now 4 are, by at most 2% |
| 020 T8, the weather symbol with Big (part D) | **fixed**: what is drawn starts on the shared edge (x = 120 px, was 128) |
| 022 T4, contrast of the media symbols (part E) | **measured**: symbols that can be used have at least 8.5:1 (jumps 7.9:1), dimmed ones at least 2.5:1 and at most 0.34 of the usable ones' contrast. Over a busy wallpaper a dimmed one goes down to 1.62:1 in 5 cases |
| Notification hint on a small screen with large text | **fixed**: "notifications" stays whole at 320 dp and font size 2.0 |

**Task 024**
| Part | Result |
|---|---|
| A, favorites page | **met**: order, suggestions, slips, dragging, search, keyboard, right-to-left, 3 buttons, an app removed during a drag. Opens in about 74 ms (debug build, more than 200 apps; limit 300) |
| B, gestures | **met** on Android 14: the shade, the quick settings within 4 dp of the zone's border, no panel from a scrub, the ways to fall back with an error, with nothing happening (500 ms) and with the service; each switch locks only in its area; after unlocking, the earlier view is back. Also with 3 buttons, animations off and the strip on the left |
| C, the clock's look | **met**: all weights, sizes and alignments in the five layouts (Glance has no alignment), 12-hour format, smallest and largest step, right-to-left. Centers at most 1.8 dp from the middle. In the other 11 themes the clock is the same as in 0.8.0 pixel by pixel; in Default only the date, the weather and the chips are lighter |
| C, T14 (contrast) | thin letters lost 3 to 17% over a busy wallpaper, so their shadow is drawn two or three times. Of 264 values, over white, black and busy, one is still below both its target and its value of today, by 1% (4.08 for 4.13, Cat café's date) |
| D, weather | **met**: T15 in every case (two apps, one, none, a default, a picked one, disabled), T16 in all twelve themes; no request by a tap or a long press. `024d-*.png` |
| E1, widget picker | **met**: 26 apps with more than 60 widgets, every kind of preview that Android 14 has, the icon for none and for one that fails, a picture of 4000 x 4000. Scrolling: 95% of the frames within 16 ms. Canceling a widget's own setup keeps the old widget |
| E2, place and size | **met**, see below |
| F, small things | **met**: the pencil on the icon, messages that swipe away, recently installed apps, Pure black's dot button, "Number of results". `024f-*.png` |
| G, speed | nothing new is read before the first frame. See "Measurements" |
| H, helpers | built, in `docs/BUILDING.md`, "Helpers of task 024" |

**Why widgets sat off center (E2).** Found with the square helper widgets, before anything was changed:
1. Every widget got a frame as wide as the area and only as high as its smallest height: a square of 110 x 110 dp was told and given 416 x 94 dp. It was squeezed to 86 dp, and a widget that places its content by the size it is told starts from a wide, low strip.
2. The list of sizes that widgets on Android 12 and later read wasn't sent at all.
3. In Low and at a set height the frame itself was centered, within 0.2 dp. In the block it is centered between the icons' edge and the end of the rows, 10 dp beside the screen's middle, as 020 B2 has it.

Now the square's center is 0.0 dp from the screen's middle in Low and at set heights, with the strip on either side, the dot button at each position, three size steps, right-to-left and after a restart; the size told is the size drawn within 1 dp. In the block the 10 dp stay, as the task says.

**Update from 0.8.0** (`8fbd8d0`, its own stored data, new build installed over it): all 65 stored settings, the favorites and the dot button's actions are the same, and so is Home. Swiping down opens the shade once updated; choosing search again holds, also after a restart. A widget keeps its id and its set height.

**Workers:** three, all on model "sonnet": the small things (F), the helpers (H), the weather (D).

## Open or unverified items
| Item | Source | State |
|---|---|---|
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
| Memory after the widget picker | 024 T17 | within 2 MB of a section that was opened and closed once; the very first opening leaves about 6 to 8 MB more, app icons and loaded code that stay for the next time |
| How the strip feels under a finger: lag, the tilt's changes while scrubbing | 023 T5 | the emulator draws in software; for the owner's phone |
| The three new sliders and their previews with a screen reader | 023 E | names and values are set, not listened to |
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
| App-list rows are about 45.5 dp high at the default size step | 012 H | as the task asks; under the usual 48 dp for touch |
| Letters of the bulge over app names, Compact's above all | 013 T9, 023 | readable by their shadow, faint over busy icons |
| Real icon packs other than the test packs | 013 T3 | none can be installed here; a 16,000-icon test pack was used |

## Measurements (29 December, release builds, against 8fbd8d0 (0.8.0), interleaved, one emulator, no build running)
Measured with the build before the last two commits, which add a tick to check boxes and change scripts and documents.

| | 0.8.0 | this build |
|---|---|---|
| Cold start, defaults, ms, median (range), 42 starts each | 299.5 (277-333) | 301.5 (277-349) |
| Cold start, centered clock with weather and all three double-tap switches on, 42 starts | | 299.0 (283-319) |
| Memory, PSS 15 s after Home, Default, MB, median of 8 | 79.1 | 79.1 |
| Memory, previews and media, MB, median of 8 | 82.8 | 82.7 |
| Release APK, unsigned, bytes | 2,061,267 | 2,131,119 (+68 KB, 3.4%) |

The medians of the cold start are 2 ms (0.7%) apart, less than one start differs from the next.

**Scrubbing**, 4 blocks of 20 s, each after a new install, median:
| | 90% of frames within, ms | Missed, % | Memory 10 s after, MB |
|---|---|---|---|
| Default: 0.8.0 / this build / tilt at 36 degrees | 48 / 48 / 48 | 20.5 / 19.7 / 20.2 | 79.6 / 73.1 / 73.6 |
| Glass: 0.8.0 / this build | 53 / 53 | 28.9 / 29.0 | 77.2 / 71.5 |

**Typing in search:** missed frames, all blocks together:
| | 0.8.0, from the top | from the top | from the bottom |
|---|---|---|---|
| Frames only, 5 blocks (about 1,600 frames each) | 36.2% | 36.0% | 36.8% |
| Letter by letter, 3 blocks (about 1,100 frames each) | 41.9% | 39.7% | 43.1% |
| A letter to its rows, ms, median of 120 | 32.0 | 32.5 | 31.6 |

From the top is as good as 0.8.0. From the bottom the longer run is 0.8 points above the top (limit 1), the shorter one 3.4, as QA saw; single blocks of the same way lie up to 3.7 points apart. The time from a letter to its rows is no longer. So no cost of its own could be
shown, but the limit isn't met in every run.

Not measured against 0.8.0: the favorites page's opening on a release build (74 ms in the debug build).
