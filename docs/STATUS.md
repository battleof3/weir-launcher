# Status

Round 20 (fix round on a2f9713); earlier: answer 009, the qa-r15 feedback, task 007 (settings by category, theme engine), and the second sentence of 005
T11. Commit: see `git log -1` (this file is updated in the round's last commit; the APKs in `app/build/outputs` are built
from it). A home-screen launcher ("Weir", package `dev.cleanroom.launcher`) built from the released specs: Android Views,
minSdk 26, targetSdk 36. `gradle assembleDebug assembleRelease testDebugUnitTest lintDebug` is the full check (use the
installed `gradle`; the wrapper cannot fetch Gradle in the build environment). Every APK (app, notifier, a11yprobe,
samples) is signed with the committed debug keystore. Building and test helpers: `docs/BUILDING.md`. The previous report
is `docs/history/STATUS-r18.md`.

**Task 007 baseline (B3, T7, T13): commit `6dfef8b`** (answer 009 and the qa-r15 fixes, before any task 007 change).

## What the build does
- **Home, top area, weather, agenda, media, letter strip, app list, favorites, search, dot button, notifications:** as in round 17 (see DECISIONS), with answer 009: a larger clock with more room above, the weather level with the time on the far side, centered time and date without weather; scrubbing places a section's first entry at one third of the list area (app list, spotlight, picker, strip highlight).
- **Settings (new, 007 A):** a first screen with a settings search and eight categories with icons and live summaries; each category is a screen with sections; switches, choice dialogs with the current value marked, the existing free controls. Places that lead into settings open the right category and section.
- **Themes (new, 007 B):** every launcher surface reads its look from one theme definition. Setting "Theme" in Appearance: Default (the baseline look) in release builds; debug builds also offer a test theme (serif, other colors and corners, translucent and blurred sheets, light and dark variants, wallpaper colors). Switching applies at once without a restart. A build-time check fails on hard-coded colors, font families and corner radii; a unit test checks 4.5:1 contrast for every theme.
- **Tools:** `:samples`, debug `:notifier` (notifications, calendar, widgets, media sessions, test wallpapers), `:a11yprobe` (now logs headings), the weather stand-in, the traffic observer, scripts in `tools/`, unit tests.

## Round 20 (QA r17 part 1 fixes)
Evidence: `docs/screenshots/r20/`. Emulator `phone`, gesture navigation, animations off.
| Item | State | Evidence |
|---|---|---|
| Answer 009 L4, first letter at the list's top | fixed in code: the first letter after `#` also leaves the list at its top (QA's set has several entries in the `#` section, so strip index 2 was placed at the line and scrolled 45 px). Checked on the emulator for A (list top row at its top, gesture navigation, spotlight off). 3-button navigation not run: the headless image draws no bar | `first_letter_A.png` (gesture navigation), unit test `R20PlacementTest` |
| Scrub to V/W keeps the section on screen | fixed: a letter's list-end scroll is limited so the section's first entry is not above the area's top | V and W checked on the emulator (own section at the line's neighborhood); unit test |
| Test theme Home accent (dark) | fixed and checked: strip letters, highlighted letter, row sublines and the dot button fill follow the wallpaper (dot fill sampled at x 950, y 2265: pink 205,122,156; green 107,156,111; blue 99,146,200) | `theme_pink.png`, `theme_green.png`, `theme_blue.png` |
| Weather card under force-RTL | fixed: "Updated" line and credit link right-aligned like the title | `rtl_weather_card.png` |
| 3-button: rows behind the bar | kept (DECISIONS) | |
Cold start was not re-measured this round (no startup path changed). TOTAL PSS 15 s after Home: 185.8 MB right after install (first sample; earlier rounds 115-170 MB first samples). Debug APK 4,221,702 bytes.

## This round's items
Emulator: Android 14, 1080x2400, 400 dpi, gesture navigation unless stated. Evidence: `docs/screenshots/009/` (answer
009), `docs/screenshots/r18/` (QA and 005 T11), `docs/screenshots/007/` (task 007).

### Answer 009
| Criterion | State | Evidence / notes |
|---|---|---|
| L1 weather level with the time, larger time, more room above (vs 465a291/e5f9212) | pass | `009/L1-before-e5f9212-after-step2-24h-weather.png` (time 76 sp, top room about 169 px instead of 72 at the default step) |
| L2 smallest and largest steps, 12-hour: nothing cut or overlapping, first favorite clear | pass | `009/L2-steps0-4-24h-12h.png` |
| L3 weather off, clock + agenda balanced; force-RTL mirrored | pass | `009/L3-weather-off-agenda-on.png`, `009/L3-force-rtl-mirrored.png`; round 18 RTL captures in `007/T12-...png` |
| L4 spotlight off: section top at one third; last letters scroll to the end; `#` and first letter stay at the top | pass | `009/L4-L7-spotlight-off-held-released-M.png`; unit test `SectionPlacementTest` |
| L5 spotlight on: same line, no jump on release | pass | `009/L5-spotlight-on-held-released-no-jump.png` |
| L6 action picker uses the same line | pass | `009/L6-picker-held-released.png` |
| L7 strip keeps the letter after release; next letter as its first entry passes the line | pass | `009/L7-strip-M-then-N-past-line.png` |

### QA r15 (parts 1-3)
All criteria in the three parts passed in QA; these are the visual, layout and usability items.

| Item | State | Evidence / notes |
|---|---|---|
| P1: falling drops and flakes lighter than the resting ones | fixed | drawn in the symbol's own colors and stroke (faded: its grey filter); `r18/qa-rain-drops-blue-frames.png` |
| P1: Home message pill over the lowest favorite row | fixed | centered in the dot button's band; `r18/qa-snack-in-dot-band-ltr-rtl.png`. The dot button's own messages had the same fault and now sit there too: `r18/qa-dot-message-in-band-before-after.png` |
| P1: force-RTL step 0, weather about 20 px from the time | not reproduced | answer 009 layout: about 55 px at steps 0 and 1 (`r18/qa-rtl-step0-weather.png`) |
| P1: force-RTL, time and date block stays at the left | fixed | text follows the layout direction; `009/L3-force-rtl-mirrored.png` |
| P1: step 0 weather far from the date | superseded | answer 009: weather level with the time |
| P1: a failed manual attempt started the 5-minute window | fixed | the window starts only on success |
| P1: two taps, the card closes on "Refresh" | kept | DECISIONS (sign and animation belong to the symbol on Home) |
| P1: card says nothing about an old value | fixed | "Not up to date." when Home shows it faded |
| P1: blocked primary: 10 s with only the pulse | changed | manual requests give up after 6 s; message 4.6 s after the tap (2 runs, worker); `r18/qa-weather-manual-timeout.png` |
| P2: card edges not lined up with the rows / not centered in RTL | fixed | margins equal the rows'; `r18/qa-media-card-aligned-with-rows.png` |
| P2: title and artist truncated at large steps | kept | one line with ellipsis, full text in the card's description; a worker's artwork cap gained little and changed Default's look, reverted (DECISIONS) |
| P2: 400 dp set height with the card: last row at the screen's bottom edge | fixed | scroll end above the dot band; `r18/qa-height400-media.png` (worker run, no navigation bar on that image) |
| P2: notifications switch stays off after access is granted again | kept | spec 06 §1 item 6 (DECISIONS) |
| P2: card 2.4 s after unlock | changed | sessions registered right after unlock; about 1.5 s in the worker's run |
| P2: stale card description in the accessibility tree while locked | fixed | content dropped at screen off; probe dump while locked had no launcher node (worker, 1 run) |
| P3: agenda sheet opening position ends on a fading row (3-button, small steps) | fixed | sheet uses the band above the bar; `r18/qa-agenda-3button-steps0-1-4.png` |
| P3: options sheet not mirrored in force-RTL | fixed | takes Home's layout direction; `r18/qa-options-sheet-force-rtl.png`, `007/T12-...png` |
| P3: swipe from x 40 does nothing; lost swipe before the first frame under load; disabled-app favorite hidden silently; contacts permission on first search | kept | by design, DECISIONS "QA r15 items handled in round 18" |

### 005 T11, second sentence (dot button used from the app list)
| Criterion | State | Evidence / notes |
|---|---|---|
| From a cold start, open the app list, swipe up on the dot button: the sheet has its events in its first frame | pass, 10 of 10 | force-stop, Home, list from the strip, swipe up on the button (assigned "Open agenda"), screen recording each run: 31 frames showing the sheet, 31 with the events, 0 without (frame check of the event area; frames viewed for runs 1 and 6). `r18/005-T11-dot-from-app-list-cold-start-frames.png`. The recorder only writes changed frames, so the slide-in is sampled sparsely. Not run under extra host load. |

### Task 007
| Criterion | State | Evidence / notes |
|---|---|---|
| T1 categories with summaries; a summary follows its value | pass | `007/settings-categories.png`; switching the strip side changed the App list summary (while hidden it now names the side too: "Strip hidden (right side)"); Appearance reads "Theme: Default · Size: Default" |
| T2 every setting in its category, none from e5f9212 missing | pass | DECISIONS table; `SettingsCategoriesTest`; `007/T6-upgraded-every-category.png` shows all 34 stored settings of e5f9212 in their rows |
| T3 sections with headers announced as headings; rows show values; choosing updates the row at once | pass | a11y probe dump: section headers and the screen title `heading=true`; choice dialog marks the current value, the row showed the new value at once |
| T4 search "strip", "weather", "density", "media"; tap opens the category at the setting, marked | pass | `007/T4-search-strip-weather-density-media-and-opened-marked.png` |
| T5 entry points open the right category and section; Back to the first screen, then out | pass | list's settings row and dot menu: first screen; search panel's button: Search; weather card: Clock, weather and agenda at Weather; long press on the top area: Home at Top area; message after hiding the dot: Dot button. `007/T5-entry-points-...png` |
| T6 update from e5f9212 with every setting non-default: kept and in effect | pass | 34 keys written non-default (plus dot assignments and icon) on e5f9212, then updated: stored files identical, rows show the values, Home without strip and dot, swipe down opens the shade. `007/T6-...png` |
| T7 Default looks like the baseline (Home with clock, weather and three favorites with a preview, list, search, panel, options sheet, settings) | pass | `007/T7-baseline-6dfef8b-top-vs-default-bottom.png`; below the clock digits, 0 pixels differ by more than 24 levels on Home, list, search, panel and options sheet; settings differs only by the new layout |
| T8 test theme changes every surface, and back, no restart, no blank frame | pass | `007/T8-test-theme-surfaces.png` (Home, list, search, panel, options sheet, settings, dot menu, weather card, dialog, message) plus the round's earlier captures `007/theme-dark-*.png`, `theme-light-*.png` (agenda, icon chooser, picker, reorder, hint, media card); live switch with an open sheet: pid unchanged, no blank frame, one frame mixed (`007/T8-live-switch-...png`). Found and fixed: the settings search field turned orange in the test theme |
| T9 build fails on a hard-coded color, font family, corner radius | pass | `lookCheck` before every assemble; failed for each in Kotlin (`Color.parseColor`, `Typeface.create("serif")`, `cornerRadius = 12f`) and in XML (`textColor`, `fontFamily`, `<corners>`); the XML font check was widened to catch plain names |
| T10 test theme: light/dark switches live; wallpaper change changes its colors | pass | `cmd uimode night`, then three test wallpapers: accent became pink, green, blue (sampled from the screen), veil followed, pid unchanged; `007/T10-...png` |
| T11 contrast test passes for both themes and fails for a weak pair | pass | `ThemeContrastTest` green; built-in weak-pair case; a weakened test-theme color made it fail, then reverted |
| T12 force-RTL, 3-button, animations off, every size step | pass | test theme with force-RTL and animations off at steps 0 and 4, and 3-button at step 4: `007/T12-...png`; earlier `007/settings-rtl-*.png`, `settings-font-scale-2.png`, `settings-animations-off-marked.png`, `theme-size4-home.png`. Steps 1-3 not photographed this round |
| T13 cold start with Default not slower than the baseline | pass | see measurements |

## Open or unverified items
| Item | Source | State | Notes |
|---|---|---|---|
| Screen reader read-out of settings | 007 A5 | partly | node tree checked with the probe (headings, switch rows with name and state); TalkBack itself is not on the image |
| 005 T11 second sentence under host load | QA r15 p3 | not run | 10 of 10 without extra load |
| Size steps 1-3 for settings and the test theme | 007 T12 | not photographed | steps 0, 2 (default) and 4 checked |
| Media card on a locked screen | 006 B3 | partly | one worker run with a PIN |
| Hebrew for new text | owner 2026-11-17 | by decision | new strings fall back to English in Hebrew |
| Real weather services, real device location | 005 | not verifiable here | stand-in and mock provider only |
| Haptic tick at the snap point, touch during the strip fade-in | 007 (answer) | not verifiable | emulator |
| Work-profile calendars | 005 C3 | left out | DECISIONS |
| Heads-up room on other system UIs | answer 007 §1 | unverified | emulator image only |
| Expand chevron as its own accessibility node | QA r10 | open by choice | QUESTIONS 4 |
| Gesture-exclusion rectangles | 02, 05 | by platform | 200 dp per edge |
| Android 8-9 | 01 | unverified | no ICU transliteration there |
| Not built | specs | by choice | swipe-down-to-close on search, extra store row with matches, suggested replies, picture thumbnails, custom dot text |

## Latest measurements (round 18)
Emulator `phone` (this round with `adb root` active), 5 favorites, top area "Nothing", weather off, nothing playing,
notification access granted. Before = baseline 6dfef8b, after = this round; debug APKs, interleaved (4 blocks of 5 runs
each, alternating, the APK reinstalled with data kept between blocks).

| | before (6dfef8b) | after |
|---|---|---|
| "Displayed" (ms, 20 runs each): median (min-max) | 674.5 (654-767) | 663.5 (653-722) |

- The absolute times are about twice round 17's (325 / 331.5 ms) on the same AVD; both builds were measured the same way in the same session, so the comparison holds, the absolute value does not compare with earlier rounds.
- **Memory (TOTAL PSS 15 s after Home, interleaved, the first sample after each install left out):** before 114.5 / 115.9 MB, after 115.5 / 120.5 MB (first samples about 170 MB in both). Within the spread; reason for any small growth in DECISIONS "Round 18 size, memory and start-up".
- **APK size:** release 2,995,618 bytes (round 19 fix round; was 2,995,274) (e5f9212: 2,903,582; +91.7 KB for task 007, reason in DECISIONS); debug 4,309,422 bytes.

## Evidence
Key screenshots are under `docs/screenshots/`, one folder per round or task (`007/` task 007, `009/` answer 009, `r18/`
this round's QA items and 005 T11, `006/` and `r17/` the previous round). Recordings stayed under /tmp: the theme
switch with an open sheet (19 frames, no blank frame, one mixed frame) and ten 3 s recordings of 005 T11; the frame sheets
in the repository are made from them. Older reports, the decision log, answered questions and worker notes are in
`docs/history/`.
