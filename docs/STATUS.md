# Status

Round 25, a build round: tasks 012 (matching wallpapers, accent grid, settings in place, agenda, small layout changes) and 013 (icons for
single apps, the reaching strip). The lead did the shared settings, icon and Home changes; two workers, both on model `sonnet`, each in its
own worktree and emulator, did the wallpapers with the agenda sheet, and the strip. Weir (package `dev.cleanroom.launcher`) is a home-screen
launcher built with Android Views, minSdk 26, targetSdk 36. Full check: `gradle assembleDebug assembleRelease testDebugUnitTest lintDebug`
(410 unit tests, 0 failed; lint without errors). The APKs in `app/build/outputs` are built from the round's last commit. Building and test
helpers are in `docs/BUILDING.md`. The previous report is `docs/history/STATUS-r24.md`.

## What the build does
Everything edition 2 describes, with:
- **Themes (008 A):** Default, Daylight, Night, Pure black, Wallpaper tint, Paper, Glass, each new one with its own bundled font and
  one to three matching wallpapers, twelve in all, drawn by the launcher; 21 accent colors as swatches in the settings page.
- **Clock (008 B):** layouts Standard, Big, One line, Analog, Glance; next alarm, battery, steps, screen time.
- **Icons (010, 013):** any installed pack, "match the theme", a choice for apps the pack leaves out (own icon, or a line icon by category);
  an icon of its own for any app, from any installed pack. The Icons screen gets and updates Arcticons, whose own entries stay out of the
  app list. `-PnoInstaller`, `-PnoSteps`, `-PnoScreenTime`, `-PnoSms` leave parts and their permissions out.
- **Settings:** every choice, explanation and question opens in the page; no dialogs. Settings are a task of their own in the recent apps.
- **Home:** the status bar is hidden at rest. The strip's letters follow the finger across the screen.

## Checked in round 25
Emulator `phone` (Android 14, 1080x2400, 400 dpi), debug build. Pictures: `docs/screenshots/012/` and `013/`. "Nav" = 3-button navigation
with animations off, "RTL" = setting and system property on, mirroring seen in the pictures.

| 012 | Checked |
|---|---|
| T1, T2 | each theme's wallpapers listed in order, none with Default; all twelve renders compared with A3 |
| T3 | set on Home, lock screen and both after the question in the page; cancel keeps the old one. The picture set is exactly the screen's; the system shows it enlarged, see the open items |
| T4 | switching and restarting with every theme leaves the platform's wallpaper ids as they were |
| T5 | no banding in the renders, judged with the contrast amplified |
| T6 | Teal, then Rose under Wallpaper tint: the theme's hue follows without a restart |
| T7 | section in place in Default, Night, Paper and Wallpaper tint (note, unadjusted swatches); Rust chosen under Wallpaper tint is used after switching to Night; the 13 Earth and Mono colors on four themes (`t07-accents-on-themes`) |
| T8 | size steps, Nav, RTL, keyboard; screen reader by the node tree only |
| T9 | cold start and size below; nothing of the task runs at start |
| T10 | offline from the first install: every preview and wallpaper drawn, no request |
| T11 | all 18 sections open in place, one window, Back closes the section first; closed again after Home and reopening; a search result opens its section (`t11-every-section`) |
| T12 | one entry "Weir settings" in the recent apps, restored with section and scroll after the process was killed; Back from the first screen removes it (3 of 3) |
| T13 | pack entry absent from list, strip, empty search, newly installed apps (freshly installed) and action picker; found in search after the others, marked; shown with the setting on; options App info, Uninstall, Change icon |
| T14 | agenda sheet at three fifths, 48 dp rows, dragged up, empty (content height), Nav, RTL |
| T15 | every position with the strip on either side, on Home and in the list, RTL; an update from fbfbc60 keeps the button where it was (`t15-dot-position`) |
| T16 | against 108e052 with 20 favorites: the clock doesn't move in any of the five layouts, the first favorite is exactly 8 dp lower, unchanged with "Nothing"; list, search and picker rows 10 % shorter (`t16-before-after`). Bar hidden in 32 of 32 counted starts and returns; swipes from the top edge: `t16-status-bar` |

| 013 | Checked |
|---|---|
| T1 | "Change icon" from a favorite, an app-list row and a search result |
| T2 | current icon, suggestions, packs; without any pack, the way to the Icons screen |
| T3 | catalog headings in the pack's order, `res/xml` and `assets` catalogs, a pack without one, search; the 16,000-icon pack shows pictures about 0.3 s after the tap and scrolls without gaps (`t03-huge-pack-scroll`) |
| T4 | a chosen icon in Home (first frame included), list, search, reorder and action picker (`t04-chosen-everywhere`); work copy separate |
| T5, T6, T6a | theme and pack coloring; pack removed and back, disabled, icon gone after an update, app disabled and removed, profile removed; reset with its question; category icons |
| T7 | below |
| T8, T9 | selected letter at 26.4, 55.2, 95.2, 164.4 and 306 dp for the finger at 0, 25, 60, 120 and 300 dp; either edge, RTL, picker, size steps, animations off, Glass |
| T10 | largest size step, Nav, RTL (`t10-*`), keyboard from the first suggestion to a chosen icon; screen reader by the node tree only |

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
| TalkBack on the icon chooser, the accent swatches, the wallpaper screen and the agenda | 012 T8, 013 T10 | names, "selected" and focus order read from the node tree, not listened to |
| Wallpapers stand 1.1 times enlarged on Home and the lock screen | 012 T3 | the emulator's system does this to every wallpaper; question in QUESTIONS.md |
| Setting a wallpaper on real devices, other Android versions, foldables | 012 A | not run; rendered at 1080x2400 only |
| Status bar hidden at rest on Android 8 to 10 | 012 H | the platform library's older path, not run |
| App-list rows are about 45.5 dp high at the default size step | 012 H | as the task asks; under the usual 48 dp for touch |
| Flank letters of the wide bulge over light app rows | 013 T9 | readable by their shadow, faint over busy icons |
| Real icon packs other than the test packs | 013 T3 | none can be installed here; a 16,000-icon test pack was used |
| Status bar shown at rest once after a start | 012 T16 | seen once, before the hide was asked again with the focus; cause not proven |

## Latest measurements
Before = 108e052, after = this build. One emulator, animations on, Standard clock and six favorites on Home, as installed (what
`adb install` leaves), three blocks of six starts for each build in turn. Absolute times vary between sessions; compare only within a row.

| Cold start "Displayed", median (range) | Before | After |
|---|---|---|
| Release, Default, 18 starts each | 248 ms (240-274) | 249.5 ms (227-292) |
| Release, Glass, 32 starts each, build order rotated, first start after each install left out | 244.5 ms (234-289) | 246 ms (228-303) |
| Release, Glass, two earlier series, always "before" first, 36 each | 249 ms (230-307) | 255.5 ms (230-308) |
| Debug, Default, 12 starts each | 380.5 ms (370-391) | 380 ms (368-401) |

| Task 013 T7, this release build, Default, 20 starts each | No chosen icon | Ten, six of them on favorites |
|---|---|---|
| Cold start "Displayed" | 247.5 ms (224-294) | 249.5 ms (235-295) |

The rotated Glass series was made because the first two leaned against this build; with the order changed the lean is gone, so no
difference is shown. The blocks of one build differ by up to 14 ms.

| | Before | After |
|---|---|---|
| Memory (PSS) 20 s after Home, release, Default | 83.0, 93.5, 95.3 MB | 81.2, 87.1, 96.2 MB |
| Memory (PSS) 20 s after Home, release, Glass | 93.4 to 95.8 MB, median 95.3 (6) | 94.7 to 97.3 MB, median 97.0 (6) |
| Release APK | 3,776,184 bytes | 3,662,016 bytes |
| Debug APK | 11,143,915 bytes | 11,280,319 bytes |

Glass reads about 1.7 MB more; see DECISIONS, "Performance". Themes other than Default and Glass were not measured. No recordings are
in the repository; `t03-huge-pack-scroll` is a sheet of frames 0.1 s apart.
