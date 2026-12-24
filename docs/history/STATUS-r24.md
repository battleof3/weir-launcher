# Status

Round 24, a fix round: the two FAILs and every observation of QA r22 parts 1 to 3, answer 012 and its one-time right-to-left pass. The
lead worked alone, no worker, one emulator. Weir (package `dev.cleanroom.launcher`) is a home-screen launcher built with Android Views,
minSdk 26, targetSdk 36. Full check: `gradle assembleDebug assembleRelease testDebugUnitTest lintDebug` (380 unit tests, 0 failed; lint
without errors). The APKs in `app/build/outputs` are built from the round's last commit. Building and test helpers are in
`docs/BUILDING.md`. The previous report is `docs/history/STATUS-r23.md`.

## What the build does
Everything edition 2 describes, with:
- **Themes (008 A):** Default, Daylight, Night, Pure black, Wallpaper tint, Paper, Glass; an accent color for four of them. Each of the
  six new themes has its own bundled font (Inter, DM Sans, Atkinson Hyperlegible).
- **Clock (008 B):** layouts Standard, Big, One line, Analog, Glance; next alarm, battery, steps, screen time.
- **Icon packs (010):** any installed pack, "match the theme", a choice for apps the pack leaves out; the Icons screen gets and
  updates Arcticons. `-PnoInstaller`, `-PnoSteps`, `-PnoScreenTime`, `-PnoSms` leave parts and their permissions out.

## Fixed in round 24
Emulator `phone` (Android 14, 1080x2400, 400 dpi), debug build. Pictures: `docs/screenshots/r24/`.

| Item | Source | Checked |
|---|---|---|
| New previews missing after a work profile is removed | 06 §9 (FAIL) | fbfbc60: missing in 1 of 1. Final code: shown in 10 of 10, for a post about 2 s after the removal and one 9 s later; the older preview stays meanwhile. Also with the profile removed while the launcher was not running (1 run). Cause in DECISIONS, "Notifications" |
| Work apps installed while the launcher isn't running not listed as new | 011 §1, 012 §1 (FAIL) | no launcher process during the install: old personal app added to work 3 of 3, new work-only app 1 of 1 (`newly-installed-work-not-running`) |
| Apps that come back are not new | 012 §1 | work app, once each: disabled and enabled, suspended and unsuspended (launcher down), profile paused over a launcher restart and resumed, storage unmounted over a launcher restart and mounted. Record unchanged |
| Removed apps leave the record | 012 §1 | removed while running, while down, and while the profile was paused; installed again it is new |
| Settings gray all over after a key press; the search panel had the same veil | QA p1 V1 | `settings-after-key-before-after`; the same change in the other panels and lists is by code only |
| Theme previews not mirrored | QA p1 U2 | `rtl-settings-themes-icons` |
| Unusable switches very faint | QA p1 U1 | Default, Night, Pure black |
| Glance alarm text smaller, Analog small line smaller at the largest step, Big's battery alone on a line | QA p2 V1 to V3 | steps 0, 2, 4, 12-hour, everything on (`clocks-largest-step`) |
| Media title cut at the middle size step only | QA p2 | whole at all five steps; the same after 10 of 10 track changes at step 2 (`media-title-middle-step`) |
| Icons card: installed version beside an update; a failure line for each variant that survives closing the screen | QA p3 | two failed downloads, screen closed and opened (`icons-versions-and-failures`) |

What was kept, with reasons: DECISIONS, "QA r22 parts 1 to 3".

**Right-to-left pass (answer 012 §2)**, setting and system property on, mirroring seen in each picture: Home with the five clock layouts,
media card and a preview; app list, search, notification panel, options sheet, dot button menu, settings overview, theme dialog, Icons
(`rtl-*`). One defect found and fixed: the theme previews. Earlier right-to-left claims: rounds 21 and 23 were made with the property too
(round 23's pictures are mirrored), so no entry had to be corrected.
**3 buttons and animations off:** Big, Analog and Glance at the largest step (`three-buttons-largest-step`), the Icons screen with its
message, and profile removal (it failed here at first, which led to the final fix; that fix was then run 10 times with gesture
navigation and animations on, not again with 3 buttons). Panel stress script: 8 of 8.

## Open or unverified items
| Item | Source | State |
|---|---|---|
| Real Arcticons listing | 010 | can't be reached here; QA r22 checked it on fbfbc60 (P4) |
| Profile removal on Android versions other than 14 | 06 §9 | not run; the refresh does no harm where the system keeps its list |
| Real step sensor | 008 T13b | not verifiable on the emulator |
| Home once without favorites after a cold start | round 22 | seen once; not again since; cause unknown |
| Previous theme's icons after a switch | round 22 | seen once; two possible causes closed; not reproduced in 34 tries |
| Pack update on Android 8 to 11 | 010 T11 | another code path, not run |
| A failed install (not a failed check) on the Icons card | 010 | shares the code, not run |
| Glass on a real GPU | 008 T6 | not measured |
| TalkBack | 010 T24, 007 | node tree checked, not listened to |
| A light flat icon in gray is faint on Daylight | 010 T4 | known |
| Real weather services, real device location | 08 §5 | not verifiable here |
| Store installed while search is open | QA r19 p1 | fixed in code, not run |
| Haptic tick at the snap point, touch during the strip fade-in | 08 §2, 02 §1a | not verifiable on the emulator |
| Heads-up room on other system UIs; Android 8 to 9 | 08 §2, 01 | unverified |

## Latest measurements
Before = fbfbc60, after = this build. One emulator, animations on, Standard clock and six favorites on Home, as installed (what
`adb install` leaves), four blocks of six starts for each build in turn, one start after each install left out. Absolute times vary
between sessions; compare only within a row.

| Cold start "Displayed", median (range) | Before | After |
|---|---|---|
| Release, 48 starts each | 277.5 ms (225-643) | 281.5 ms (252-790) |
| of these, first and second 24 | 278 / 277.5 ms | 284 / 270 ms |
| Debug, 24 starts each | 410.5 ms (388-473) | 407 ms (394-438) |

The two release halves point in opposite directions, so no difference is shown. An earlier series was discarded for both builds: other
work on the host spread it from 253 to 899 ms.

| | Before | After |
|---|---|---|
| Memory (PSS) 20 s after Home, release, three readings | 86.1, 103.9, 104.0 MB | 104.0, 104.0, 105.1 MB |
| Memory (PSS) 20 s after Home, debug, three readings | 119.6, 122.0, 121.9 MB | 99.7, 119.2, 119.4 MB |
| Release APK | 3,772,120 bytes | 3,776,184 bytes |
| Debug APK | 11,128,791 bytes | 11,143,915 bytes |

One reading in each memory row is far below the rest (86.1 and 99.7 MB); the others are level. Themes other than Default were not measured
again (`docs/history/STATUS-r22.md`, `STATUS-r23.md`). No recordings were made this round.
