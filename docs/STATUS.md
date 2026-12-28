# Status

Round 33: the fixes for QA round 30 (on 0.6.2), answer 020 and task 019, for version 0.7.0 (versionCode 8). Weir (package
`dev.cleanroom.launcher`) is a home-screen launcher built with Android Views, minSdk 26, targetSdk 36. Full check:
`gradle assembleDebug assembleRelease testDebugUnitTest lintDebug` (@TESTS@ unit tests, 0 failed; lint without errors) and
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
| T6, nine favorites | **met**: the last row stays on the same pixels with the controls, without them and after them; all nine reachable; pulled past the end, nothing shows behind the controls |
| T7, long title, no artist, no previous and next | **met**, also with the system font at 1.3 and 2.0: `019-sizes-long-title` |
| T8, 006 T6 to T13 | **met**: every button reaches the player, a tap elsewhere opens it, the session started last is shown, nothing as a preview, gone after stop |
| T9 | **met**: right-to-left mirrors the places and keeps the buttons' order, 3-button bar, keyboard focus on the area and each button, animations off; the names were read from the node tree, not listened to: `019-right-to-left-3-buttons`, `019-focused-and-pressed` |
| T10 | @T10@ |
| T11 | 0.7.0, versionCode 8 |

T2, worst of all variants (needed: title and artist 4.5, in Paper 7; symbols 3):

@T2@

Default dark, title, symbols and a favorite's label at the same place: white @DW@; busy @DB@; the artist and a preview line: @DA@.

## QA round 30 on 0.6.2, item by item
| Item | Now |
|---|---|
| The soft ends are striped (p1b) | **fixed**: steps of two whole pixels, eased at both ends. Default and Glass, 12 favorites, largest size: no lines, where 0.6.2 shows them: `soft-ends-before-after`. Everything on, ten starts, three times: @TENS@ |
| Rows and controls drop before they rise when a favorite is added (p1c, visual 6) | @MOVES@ |
| The last row fades just before a removal (p1c, new 1) | **fixed**: a row that is leaving no longer counts as hidden below; @REM@ |
| An added favorite with animations off: first the old rows (p1b) | **fixed**: the new rows are there in the first frame of Home, 3 of 3 |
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

@SESSION@

## Open or unverified items
| Item | Source | State |
|---|---|---|
| Pencil below or beside the last letter in Glass, Frosted glass and Aero | 018 T10 | neither place has room on 1080 x 2400 with any position of the dot button, so it rests above the marker; beside was seen in Skeuomorphic |
| Real gesture-bar and 3-button heights with the Pencil below the strip | 018 T10 | emulator only |
| A player that keeps updating its position while paused | 006 T7 | each update starts the ten minutes anew when the launcher finds the session paused; players don't normally do that |
| Contacts question on screen after a scripted "sam" (QA r28 p1) | 07 §2.1 | seen once by QA, 0 of 6 in its repeats; typing in search asks once, as the text says |
| 004 T11 | QA r28 p4a | left as it is; a later task settles it |
| Cold start, median 250 ms | 011 T1 | **missed on the emulator**: 273 to 276 ms in this round. The limit stays; the spec team repeats it on a phone |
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


@MEASURE@
