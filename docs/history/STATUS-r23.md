# Status

Round 23, a fix round: the layout name Glance (answer 010), the eight answered questions (answer 011), the two theme fonts, and every
observation of QA r21 parts 1 to 4. The lead worked alone. Weir (package `dev.cleanroom.launcher`) is a home-screen launcher built
with Android Views, minSdk 26, targetSdk 36. Full check: `gradle assembleDebug assembleRelease testDebugUnitTest lintDebug`
(378 unit tests, 0 failed; lint without errors). The APKs in `app/build/outputs` are built from the round's last commit. Building
and test helpers are in `docs/BUILDING.md`. The previous report is `docs/history/STATUS-r22.md`.

## What the build does
Everything edition 2 describes, with:
- **Themes (008 A):** Default, Daylight, Night, Pure black, Wallpaper tint, Paper, Glass; an accent color for four of them. Each of the
  six new themes has its own bundled font (Inter, DM Sans, Atkinson Hyperlegible).
- **Clock (008 B):** layouts Standard, Big, One line, Analog, Glance; next alarm, battery, steps, screen time.
- **Icon packs (010):** any installed pack, "match the theme", a choice for apps the pack leaves out; the Icons screen gets and
  updates Arcticons. `-PnoInstaller`, `-PnoSteps`, `-PnoScreenTime`, `-PnoSms` leave parts and their permissions out.

## Fixed in round 23
Emulator `phone` (Android 14, 1080x2400, 400 dpi). Pictures: `docs/screenshots/r23/`.

| Item | Source | Checked |
|---|---|---|
| Fonts of Wallpaper tint and Paper | 008 T16 (FAIL) | release build, airplane mode from the install on, all seven themes (`t16-*`) |
| Dashboard is Glance; a stored `dashboard` still works | answer 010 | emulator and unit test |
| A returning app is not "new"; a reinstalled one is | answer 011 §1 | disable/enable, suspend/unsuspend, reinstall, personal profile (`newly-installed-*`); work profile by unit tests |
| Previews go at once when access is revoked | 011 §2 | 5 of 5, about 35 ms (was 1.23 s) |
| "Open notifications" on app-list rows | 011 §4 | accessibility probe: offered by that name, opens the panel |
| Versions compared as numbers | 011 §7 | same, newer and not-a-number versions; the offer goes away after the update (`icons-*`) |
| Appearance summary names the pack | 011 §8 | pack in use, pack removed |
| Glass strip has its plate while scrubbed | QA p1 | both edges, right-to-left, 3 buttons |
| Glass focus mark follows the plate; Paper's on and off switches differ; long settings title fits one line; fainter unusable switches | QA p1, p2 | emulator, switches in right-to-left too |
| Clock: equal Glance tiles, one text size per line, Big fills the width, One line does not shrink at larger steps, "7:00 PM" in right-to-left | QA p2 | size steps 0, 2, 4; right-to-left (`clock-sizes-*`, `rtl-*`) |
| Long media title wraps the same after a track change | QA p4 | 30 of 30 (10 each at steps 0, 2, 4) |
| All rows bumped at the first preview update | QA p4 | before 10 of 10 restarts, now 0 of 10; the cause is in DECISIONS |
| Version and last failure on the Icons cards | QA p4 | safety failure (`icons-last-failure-*`); a failed install shares the code and was not run |
| Test packs offered updates from the real listing | QA p3 | by code only: the real listing can't be reached here |

What was kept as it is, with reasons: DECISIONS, "QA r21 parts 1 to 4". Default against 0102db2: 0 different pixels on Home, app list,
search and two settings screens (dates and clocks aside: no clock on Home, fixed status bar).

## Open or unverified items
| Item | Source | State |
|---|---|---|
| Real Arcticons listing against the test packs, after this round's fix | QA r21 p3 | needs access to GitHub |
| Real step sensor | 008 T13b | not verifiable on the emulator |
| Newly installed in the work profile | answer 011 §1 | unit tests only |
| Home once without favorites after a cold start | round 22 | seen once before the merge; not again in more than 150 starts then and about 300 now (those starts were timed, not looked at); cause unknown |
| Previous theme's icons after a switch | round 22 | seen once; two possible causes closed; not reproduced in 34 tries |
| Pack update on Android 8 to 11 | 010 T11 | another code path, not run |
| Glass on a real GPU | 008 T6 | not measured |
| TalkBack | 010 T24, 007 | node tree checked, not listened to |
| A light flat icon in gray is faint on Daylight | 010 T4 | known |
| Real weather services, real device location | 08 §5 | not verifiable here |
| Store installed while search is open | QA r19 p1 | fixed in code, not run |
| Haptic tick at the snap point, touch during the strip fade-in | 08 §2, 02 §1a | not verifiable on the emulator |
| Heads-up room on other system UIs; Android 8 to 9 | 08 §2, 01 | unverified |

## Latest measurements
Before = 0102db2, after = this build. One emulator on a quiet host, animations on, Standard clock and six favorites on Home, blocks of the
two builds in turn (one start after each install left out). "As installed" is what `adb install` leaves; "compiled" is after
`cmd package compile -m speed -f`. Absolute times vary between sessions; compare only within a row.

| Cold start "Displayed", median of 24 (range) | Before | After |
|---|---|---|
| Release, as installed | 239.5 ms (224-270) | 236 ms (212-257) |
| Release, compiled | 242 ms (222-284) | 236.5 ms (218-267) |
| Debug, as installed | 377 ms (360-414) | 372.5 ms (358-399) |
| Debug, compiled | 345 ms (330-373) | 342 ms (329-379) |

| Debug, compiled, per theme, median of 12 (range) | Before | After |
|---|---|---|
| Default | 342.5 ms (330-358) | 346.5 ms (325-375) |
| Wallpaper tint (now DM Sans) | 356 ms (341-399) | 357 ms (339-378) |
| Paper (now Atkinson Hyperlegible) | 410 ms (388-448) | 412 ms (406-454) |

| | Before | After |
|---|---|---|
| Memory (PSS) settled, release, four readings | 106.8 to 108.6 MB | 108.5 to 109.4 MB |
| Memory (PSS) settled, debug, four readings | 125.0 to 125.4 MB | 124.9 to 125.2 MB |
| Memory, debug, Wallpaper tint / Paper, two readings each | 120.4, 122.0 / 123.1, 124.7 MB | 119.3, 121.6 / 125.0, 123.2 MB |
| Release APK | 3,579,266 bytes | 3,772,120 bytes |
| Debug APK | 10,927,377 bytes | 11,128,791 bytes |

The other four themes were not measured again; their figures are in `docs/history/STATUS-r22.md`. Reasons for size and memory are in
DECISIONS, "Performance". "Displayed" ends before Home is visible (same place). No recordings were made this round.

