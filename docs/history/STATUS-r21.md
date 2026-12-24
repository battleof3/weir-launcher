# Status

Round 21: a fix round on build afd566a against **edition 2** of the specification (chapters 00 to 13). It covers the QA
milestone pass r19 (parts 1 to 4) and the targeted pass r18 part 1. Commit: see `git log -1`; this file is updated in the
round's last commit, and the APKs in `app/build/outputs` are built from it. Weir (package `dev.cleanroom.launcher`) is a
home-screen launcher built with Android Views, minSdk 26, targetSdk 36. `gradle assembleDebug assembleRelease
testDebugUnitTest lintDebug` is the full check: use the installed `gradle`, because the wrapper cannot fetch Gradle in
the build environment. Every APK (app, notifier, a11yprobe, samples) is signed with the committed debug keystore. Building
and test helpers are in `docs/BUILDING.md`. The previous report is `docs/history/STATUS-r20.md`.

## What the build does
Everything edition 2 describes, as in round 20, with this round's fixes:
- **00 to 04 (Home, app list, strip, favorites, search):** a quick flick down at the app list's top returns to Home
  (01 §5 "Scrolling", design choice; 001 #29). Home's own message pill stays in the dot button's band (03 §7 hint at nine favorites).
  The store row is rechecked while search is open (07 §6.2, 001 #56).
- **05 (dot button):** the action picker's strip shows only the selected section from a stationary press too (05 §9,
  02 §4a). The picker's rows end at the 3-button bar's top.
- **07 (search sources):** the first contacts request (07 §2.1) waits for a 600 ms pause in typing, so the system dialog
  no longer takes typed letters.
- **08 (top area):** at small set heights (08 §2 "Below the full height") the padding gives way first, then the date,
  so the time is drawn down to about 11 sp; at the default step it shows at 20 dp.
- **09 (media controls):** the card fades out as it fades in (09 §1, 10 §3). Long titles take two lines where they fit,
  and at the two largest size steps (10 §1) the card has two rows, so the whole title is readable.
- **11 (themes):** the debug-only test theme's see-through sheets are 95 % opaque.
- **Tools:** `:samples`, debug `:notifier` (notifications, calendar, widgets, media sessions, test wallpapers),
  `:a11yprobe`, the weather stand-in, the traffic observer, scripts in `tools/`, unit tests (341, all passing).

## Round 21 items
Emulator `phone` (Android 14, 1080x2400, 400 dpi), gesture navigation unless stated. Evidence is in `docs/screenshots/r21/`.
This round the image gave a real 3-button bar (`qemu.hw.mainkeys 0`, see BUILDING "Navigation modes"); earlier rounds
could not draw one.

| Item (source) | Edition | State | Evidence and notes |
|---|---|---|---|
| **004 T27 FAIL:** media controls disappear in one frame (r19 p2) | 09 §1, 10 §3 | fixed | The slot shrank to 1 px at once and clipped the fade; it now keeps its height until the fade ends. Screen recordings, 10 of 10 runs: the disappearance spans 7 to 10 changed frames (about 200 ms), as the appearance does. With animations off it goes in one frame (1 run). `004-T27-media-disappear-fade-frames.png` (frame sheet) |
| Picker: stationary press shows the whole list (r19 p2) | 05 §9, 02 §4a | fixed | Held presses on D, F, H, K, M, P, R, T, W and C: the area above the section was empty in 10 of 10 (pixel check plus viewing). QA's 2 of 2 failing runs were not repeated on afd566a. `05-picker-stationary-press-D-M-W-only-section.png` |
| Contacts dialog takes the first letters of a first search (r18 p1, r19 p1, p2, p4) | 07 §2.1 | fixed | After a fresh permission state: burst `alma` 10 of 10 and letter-by-letter (350 ms apart) 3 of 3 kept "alma" with the dialog shown afterwards; afd566a kept only "al" in 3 of 3 letter-by-letter runs. `07-contacts-request-after-typing-pause-query-alma.png` |
| Clock at small set heights (r19 p4 V2, O5) | 08 §2 | fixed | 20 and 40 dp: time alone; 60 dp and up: time and date (default step, gesture navigation and force-RTL with 3-button). `08-clock-set-heights-20-40-60-100-140.png`, `rtl-media-step4-step2-clock-40-60-3button.png` |
| Clock smaller at step 4 at a fixed 218 dp (r19 p4 O13) | 08 §2, 10 §1 | kept | The padding scales with the step and the set height is kept (DECISIONS) |
| Media title at the largest step (r19 p3) | 09 §1, 10 §1 | fixed | Steps 0 and 2: one row (step 2 wraps a long title onto two lines). Steps 3 and 4: two rows, full title. Force-RTL mirrored. `09-media-title-steps-0-2-3-4.png`, RTL sheet |
| Pull-down to Home on fast drags (r19 p1) | 01 §5, 001 #29 | not reproduced; hardened | 7 of 7 fast drags returned here. A quick flick (under 300 ms, 1/16 of the height) now also returns |
| Strip letter still shown after its only app was disabled (r19 p1, 1 of 3) | 02 §1, 001 #19 | not reproduced | Q (only "Quiz") gone and back within the first capture (about 1.05 s) in 9 of 9 disables and 10 of 10 enables; 0.2 to 0.4 s in 3 screen recordings |
| Store row only after a restart (r19 p1) | 07 §6.2 | fixed | Not reproduced with the store installed before search opened (the row showed at once); the store is now also rechecked on keystrokes (at most once a second), which covers a store installed while search is open. That case was not run on the emulator |
| Tenth-favorite message over the last favorite (r19 p1) | 03 §7 | fixed | One line inside the dot button's band, clear of the last row, with 3-button navigation. `03-tenth-favorite-message-in-band-3button.png` |
| Picker rows behind the 3-button bar (r18 p1, r19 p2) | 05 §9 | fixed | `05-picker-3button-rows-end-at-bar-M-Z.png`; the app list already ended at the bar |
| Test theme agenda sheet shows Home through it (r19 p2) | 11 §B | fixed | Sheet color 95 % opaque (theme value change; not photographed) |
| Repeated new apps after "...", fast fling on Y/Z/"...", picker first letter at the line, row cut at the top at the list's end, gesture-exclusion height on the second edge, settings text at every step, panel over the strip, chevron on indicator-only rows, short panel animation, hint card at height "none", weather description language, O1 to O4, O6 to O8, O10 to O12, O14, test-theme title color, U8 first frame | 01, 02, 05, 06, 07, 08, 10, 11 | kept | Reasons in DECISIONS "QA r18 part 1 and r19 parts 1 to 4 (round 21)" |

Checked conditions: force-RTL (media card at steps 4 and 2, clock at 40 and 60 dp, with 3-button navigation;
`rtl-media-step4-step2-clock-40-60-3button.png`), 3-button navigation (message pill, picker, app list, RTL sheet),
system animations off (media disappearance in one frame). Settings, global `debug.force_rtl` and the system property were
set back to 0.

## Open or unverified items
| Item | Source | State | Notes |
|---|---|---|---|
| Store installed while search is already open | QA r19 p1 | fixed in code, not run | The run with the store installed before search opened passed |
| Pull-down failure on QA's fast drags | QA r19 p1 | not reproduced | Flick rule added |
| Media controls: track changes, preview rows, top-area changes, weather card motion recorded | 004 T27 (QA's untested list) | not recorded this round | Unchanged code paths |
| Screen reader read-out of settings | 007 A5, 11 §A | partly | Node tree checked with the probe; TalkBack is not on the image |
| Size steps 1 to 3 for settings and the test theme | 007 T12 | not photographed | Steps 0, 2 and 4 checked earlier |
| Media card on a locked screen | 09 §3 | partly | One worker run with a PIN (round 18); QA r19 p3 re-checked it |
| Hebrew for new text | owner 2026-11-17, 10 §2 | by decision | New strings fall back to English in Hebrew |
| Real weather services, real device location | 08 §5 | not verifiable here | Stand-in and mock provider only |
| Haptic tick at the snap point, touch during the strip fade-in | 08 §2, 02 §1a | not verifiable | Emulator |
| Work-profile calendars | 08 §6 | left out | DECISIONS |
| Heads-up room on other system UIs | 08 §2 | unverified | Emulator image only |
| Expand chevron as its own accessibility node | 06, "Accessibility" criteria | open by choice | QUESTIONS 4 |
| Android 8 to 9 | 01 | unverified | No ICU transliteration there |
| Not built | edition "not built" lists | by choice | Swipe-down-to-close on search, extra store row with matches, suggested replies, picture thumbnails, custom dot text |

Edition 2 against the build: the sections read this round (00; 02 §4, §4a; 07 §1.5, §2.1; 08 §2, §3; 09; 10 §1, §2; 11's size
lines) ask for nothing the build does not do, so `docs/QUESTIONS.md` has no new entry.

## Latest measurements (round 21)
Emulator `phone`, 3-button navigation, animations on, 5 favorites, top area "Nothing", weather off, nothing playing,
notification access granted. Before = afd566a (QA's build), after = this round. Debug APKs, interleaved in 4 blocks of 5
runs each, alternating, the APK reinstalled with data kept between blocks.

| | before (afd566a) | after |
|---|---|---|
| Cold start, "Displayed" (ms, 20 runs each): median (min to max) | 333 (323 to 368) | 330.5 (322 to 365) |
| TOTAL PSS 15 s after Home (KB; 2 blocks x 2 samples, first sample after each install left out) | 128,511 / 128,503 / 128,577 / 128,514 | 127,781 / 127,850 / 127,129 / 127,942 |
| Release APK (bytes) | 2,995,670 | 2,998,226 (+2,556: the two-row card, clock fit and message fit code) |

The debug APK's size depends on the build state (4.0 to 4.6 MB for the same sources), so the release APK is the size
figure. The task 007 baseline for 007 T7 and T13 is still commit `6dfef8b`. Measured against afd566a, this round's
changes add nothing to start-up.

## Evidence
Key screenshots are under `docs/screenshots/`, one folder per round or task (`r21/` this round, `r20/`, `007/`, `009/`,
`r18/` and older). Recordings stayed under /tmp: 10 screen recordings of the media disappearance, 3 of the strip after a
disable, 1 with animations off. The frame sheet in the repository is made from the first of them. Older reports, the
decision log, answered questions and worker notes are in `docs/history/`.
