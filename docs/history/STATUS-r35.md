# Status

Round 35: the observations of QA rounds 30 and 32, then tasks 022, 020 and 021. Version 0.8.0 (versionCode 10). Weir (package
`dev.cleanroom.launcher`) is a home-screen launcher built with Android Views, minSdk 26, targetSdk 36. Full check:
`gradle assembleDebug assembleRelease testDebugUnitTest lintDebug` (651 unit tests, 0 failed; lint without errors) and
`tools/spelling.py` (nothing found). The APKs in `app/build/outputs` are built from the round's last commit; the release one is unsigned,
because no release key is kept here. Building, signing and the scripts named below are in `docs/BUILDING.md`. The previous reports are in
`docs/history` (`STATUS-r34.md` for the media controls' contrast and cover sizes).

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
- **Letter strip (020):** Larger (default) with a wide bulge, or Compact as before. The letters lean 0 to 24 degrees, 12 by default.
- **Search results (021):** from the top (default) or from the bottom, upward from the field.
- **Clock (008 B):** layouts Standard, Big, One line, Analog, Glance; next alarm, battery, steps, screen time.
- **Icons (010, 013, 015, 016):** any installed pack, plates, sticky notes, category icons, an icon of its own for any app. The Icons screen
  gets and updates Arcticons. `-PnoInstaller`, `-PnoSteps`, `-PnoScreenTime`, `-PnoSms` leave parts out.
- **Settings:** every choice, explanation and question opens in the page; settings are a task of their own in the recent apps.
- **Start:** Home's first frame is Home, with its favorites, icons, plates, strip, dot button and top area in place. 0.5.0 showed the
  wallpaper first.

## This round, item by item
Pictures for the owner, of this build, are in `docs/screenshots/035`. The frame sheet of the letters' tilt (020 C7) is only in the owner's folder `~/owner-sheets`, not in git.

**Observations of QA r30 parts 2 and 4 and r32:** a title never breaks inside a word; right-to-left controls end 12 dp before the edge; Tab goes to the controls first once the keyboard is used;
the agenda's timer is taken back when Home goes out of sight. What is kept, and why, is in DECISIONS, "QA round 30 parts 2 and 4, round 32".

**Task 022**

| Criterion | Result |
|---|---|
| T1, T2, T4 to T8 | **met** |
| T3, sizes | **met**: play/pause 30 dp, the symbols beside it 22.8 to 23.2; places as in 0.7.0 to the pixel at 320 and 432 dp, five steps |
| T9 | **met**: right-to-left; animations off: held for 1 s, then dimmed at once |
| T10, T11 | pictures looked at; the session with music: see "Measurements" |

**Task 020**

| Criterion | Result |
|---|---|
| T1 to T3, rows | **met**: favorites 60 dp, list 48, nine favorites on 360 x 800 dp |
| T4, T4a, taps | **met**, 24 of 24 |
| T5, T6, T7, T12 | **met**, seen in pictures |
| T8, places in the block | **met**: content from 20.0 to 20.2%, start edge 48.0 to 48.8 dp, gap 24.0 dp; 26.4 below Analog and Big with the weather (DECISIONS) |
| T9, T10 | **met**: 1 to 9 favorites start at the same place, 10 to 12 higher, from 13 on they scroll; all 20 reached, faded under the content. Media with 5 and 12 favorites moves them by the controls' height, the clock by 0 px, and back to the pixel. Square covers at 320, 340, 360 and 432 dp, three steps, strip on one edge and both: none smaller than the table. **Four of them were (up to 16 dp at 340 dp, largest step); fixed.** `020-square-cover-narrow-screens` |
| T11, T18, contrast | **met** on white, black and busy, but one: in the block over the busy wallpaper, Clear glass has 3.04 where the low placement has 3.19 |
| T13 to T17, T19, T20, T22, the strip | **met** in stills: both edges, right-to-left, the picker, the smallest and largest step; all 29 entries selected in order on the small screens, at the largest step and with Glance and an agenda; pitch and letter size in DECISIONS. The recording of T15 was looked at on the emulator, which draws in software |
| T21 | **met**: button on the strip's edge, on the other and off: taps at the button's edge open its action, taps on the strip's last letter and lowest edge open the list there. `020-strip-small-screens-largest-step-button` |
| T23 | **met**: an update keeps a set height, the strip's side and the theme |
| T24, T25 | see "Measurements" |
| T27, T28, tilt | **met**: 24 degrees at the smallest and largest step and on 360 x 640 dp without overlaps; off with animations off |
| T29 | **met** |

**Task 021** (T8's distances come from recordings, frame by frame)

| Criterion | Result |
|---|---|
| T1 | **met**: default from the top; the setting is found by "thumb", applies to a search still open behind settings, at the list's start, in both directions |
| T2, T3, T4 | **met**: 12 dp from the best match to the field; "show more": every row nearer the field on the same pixels |
| T5, T6 | **met** in 32 of 32: keyboard 200, 300, 420 dp and none, gesture and 3-button, at 432 dp, on 360 x 640 dp, at the largest size step and at the largest font |
| T5a | **met where the platform reports the bar**, in both orders; otherwise open, see below |
| T6a, 320 x 569 dp | **met** with 300 dp of keys plus the navigation bar: two whole results at the smallest and default step with the largest font, one at the largest step; "Weather and Calendar" and "Alice Martin" in full |
| T7 | **met**: 300 to 420 to 200 dp, at the start and in the middle, 0 px of change; floating: above the navigation bar |
| T8 | **met**: rows to field within 2 px, field 21 to 24 px above the keyboard in every frame, so no frame behind; older path and animations off end at the same places, no row behind the field |
| T9, T9a, T10 | **met**; T10's permission row found a jump of 224 px (the messages section went and came back), fixed |
| T11, T12, T13, T14, T15 | **met**; T15 with 43 rows up and 50 presses down |
| T16 | **met** with the probe: 48 steps forward and back through "al" |
| T17, T18 | **met**, also with a work profile |
| T19 | the other searches don't use this list; settings search looked at |
| T20 | see "Measurements" |

## Open or unverified items
| Item | Source | State |
|---|---|---|
| A keyboard's separate suggestions bar that the platform doesn't report | 021 T5a | **open**, asked in QUESTIONS.md: with the platform's default layout Android 14 tells the app nothing of the bar, so the field is behind it in both orders. Where it is reported, the field stands above it |
| Following the keyboard on Android 10 and earlier | 021 C2 | our own path was run through a debug switch; what those versions really report is not verified |
| A real keyboard with a number row, a split or a floating mode | 021 C1 | only the test keyboard and the image's own one were used |
| A screen reader on the results from the bottom | 021 T16 | the order was read and walked with the probe, not listened to |
| Missed frames in Glass while scrubbing | 020 T25 | **on the limit** on the emulator: 0.9 and 1.1 points more than 0.7.0, limit 1. A phone has to judge |
| Missed frames while typing, results from the top | 021 T20 | **missed** on the emulator: 1.8 points more than 0.7.0, limit 1. See Measurements |
| Favorites without their last rows after `tools/state.py` | seen in this round | twice (1 of 6 with 0.7.0, 5 of 6 with this build) while pictures were taken; 0 in 68 tries after it. Probably the tool, which wrote row by row; it writes in one step now. Not proven |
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


## Measurements (28 December, release builds, against 5c308c0 (0.7.0), interleaved, one emulator, no build running)
| | 0.7.0 | this build | in the block |
|---|---|---|---|
| Cold start, ms, median (range), 28 starts each, before the last two code changes | 284.0 (261-303) | 285.0 (261-300) | 280.0 (268-290) |
| The same, final build, 24 starts each | 313.5 (297-397) | 304.5 (281-344) | 307.0 (292-436) |
| Memory, PSS 15 s after Home, Default, MB, median of 6 | 78.5 | 79.0 | |
| Memory, previews and media, MB, median of 6 | 82.8 | 82.9 | |
| Release APK, unsigned, bytes | 2,027,063 | 2,055,287 (+28 KB) | |

The first frame of the first touch after a start takes 67 ms instead of 33, because the letters' pictures are made then; the longest of the first six is unchanged (about 217).

**Scrubbing for 20 s (020 T24, T25)**, five blocks, Glass once more with six on the final build:
| | 90 % of frames within, ms | Missed, % | Memory after, MB |
|---|---|---|---|
| Default, 0.7.0 / this build / letters at 24 degrees | 48 / 48 / 48 | 24.4 / 25.0 / 23.4 | 88.9 / 81.4 / 83.5 |
| Glass, 0.7.0 / this build | 53 / 48 | 31.3 / 32.2 | 85.1 / 83.4 |
| Glass, final build | 53 / 53 | 32.3 / 33.4 | 92.3 / 85.2 |

T24 is met, Default meets T25. Glass is **on the limit** of 1 point: 0.9 in one run, 1.1 in the other.

**Typing in search (021 T20):** letter to rows 31.1 ms in 0.7.0, 32.0 from the top, 31.3 from the bottom (160 letters each): met. Missed frames 31.0 / 32.8 / 33.6 %: from the bottom 0.8 points more than from the top, met; from the top
**1.8 more than 0.7.0, limit 1: missed** (DECISIONS). Opening search misses fewer: 37.6 / 24.4 / 24.8 %.

**One session with everything on and music** (`tools/session.py -n 4 -t true everything`, 86 minutes, all 76 things on the list done): no crash, no "not responding", the same process to the end. Memory at the start 64.9 MB, after the rounds 109.1, 107.9, 128.1 and
128.9; native memory in use 77.7, 86.1, 96.4 and 93.8. The same session on 0.7.0's content in round 33: 124.2, 120.1, 108.6, 125.1 and 92.8, 87.7, 88.2, 91.7. One Home and 173 views were alive at the end, and 36 more scrubs in that process changed nothing (118.1 to 118.7 MB).
So nothing new was seen to keep memory, but four rounds end in the middle of a range of 20 MB. It ran before the last two code changes: the media controls' choice of layout and the smaller warm-up.
