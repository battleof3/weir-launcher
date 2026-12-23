# Work notes, task 010 (icon packs), branch `work/icons`

For the lead: section 1 is ready to paste into DECISIONS, sections 2 and 3 into STATUS, section 4 into QUESTIONS.

## 1. Decisions in force

### Reading a pack
- **Index:** a pack's appfilter is read once per pack version into `files/iconpacks/<package>.idx`, and the rows of the installed apps into a small `.sel` file beside it, so later starts do not scan the index. Files of packs that are gone are deleted. Malformed rows and rows that name a missing drawable count as "not covered". Calendar rows win over item rows.
- **Pack state at process start:** only "installed and enabled" is asked, because Home's first frame waits for the answer.
- **Single color or not:** up to 24 of the pack's drawables are drawn at 24 px with day and with night resources. More than 3 % of pixels off the main color by more than 48 (of 255) means many colors; an adaptive icon also means many colors. Only single-color packs get the Icon color row and the hard-to-see note.
- **Light or dark:** mean luminance of the same samples, light from 0.5; "follows the theme" when day and night samples differ in this. Hard to see = dark lines on a dark theme or light lines on a light one, with Icon color "As the pack draws it".

### Drawing
- **Style key:** every cached or saved icon carries a key of pack, pack version, theme dark value, tint, treatment of uncovered apps, system palette and day. A change of any of them makes a new key, so an old icon cannot be served. With System icons the key is empty and file names are as before.
- **First key at start:** no icon is drawn or saved before the style is known (waits up to 3 s, off the main thread).
- **Shapes:** adaptive pack icons get the device's icon mask; line icons are drawn as they are, with the theme's shadow.
- **Monochrome for uncovered apps:** the app's monochrome layer in the theme's icon color, with a 22 % wash of that color filling the icon shape for adaptive packs and no wash for line packs. Without such a layer: gray.
- **Paused work apps:** the remembered work icon is always the system's; pack icons are drawn anew.
- **Not styled:** notification icons, contact photos, app shortcuts, device-settings rows, the dot button's gesture previews.

### Choice and messages
- **Returning to a pack:** an uninstalled or disabled pack stays the saved choice and its icons return with it. "System icons" is marked meanwhile; tapping it lets the pack go for good.
- **Hard-to-see message:** once, the next time settings open after a theme change, not at a process start.
- **Loss of the pack:** at once if settings are open, else at the next opening.
- **Marked variant:** exactly one. On a dark theme Arcticons, on a light one Arcticons Black; Day & Night suits both but is not marked.
- **Size steps:** the Icons screen, like every settings screen, does not scale with the launcher's size step; it follows the system font size.

### Installer (default build)
- **Transfer:** one thread owns a job from the request to the install session. Progress is shown at most once a second. A part file is continued with a range request; size, `Content-Length` and `Content-Range` are checked; a wrong size is a safety failure, not a dropped connection.
- **Checks before install:** size, SHA-256 from the release listing, package name, pinned signing certificate. Any failure deletes the file. A release file without a digest is not offered.
- **Storage margin:** three times the file size plus 50 MB must be free.
- **Updatable:** a variant signed with the pinned certificate, whoever installed it. Any other signature reads "Updated by the store it came from".
- **Weekly check:** 2.5 s after Home comes to the front, on an unmetered connection, only with an updatable variant installed.
- **Undo** after an install returns to what was shown before it (System icons if the previous pack was unavailable).
- **Stand-in:** debug builds only, and only 127.0.0.1, localhost or 10.0.2.2.
- **Manifest:** `REQUEST_INSTALL_PACKAGES`, `UPDATE_PACKAGES_WITHOUT_USER_ACTION` (update without a second confirmation) and `ACCESS_NETWORK_STATE` (metered or not) are only in the `*-installer` overlays under `app/src/overlay/`. The main manifest gets the queries for the two icon-pack actions and for f-droid.org, and `IconsActivity`.
- **APK size:** the release grows by 129 KB (4.3 %): 84 KB code, 45 KB resource table. No library was added.

## 2. Criteria

Screenshots are in `docs/screenshots/010/`. "Test packs" are the ones in `:testpacks`; the real Arcticons cannot be reached from here.

| | Result | Evidence |
|---|---|---|
| T1 | Pass with test packs; the four real variants not verifiable | List by label, gone after uninstall |
| T2 | Pass | T02: Home, list, search, sheet, picker, reorder, dot button |
| T3 | Pass | T03. Notifications, contact photo, settings rows and dot previews identical. A Messages shortcut on the dot button is identical too (looked at, no file kept) |
| T4 | Pass | T04: own, monochrome, gray; malformed row and missing drawable |
| T5 | Pass | Work badge on pack icons (Mail in T14) |
| T6 | Pass | T06 |
| T7 | Pass | T07. The platform itself delays a palette change until the screen goes off and on |
| T8 | Pass | T08. The Icon color row is absent for the adaptive pack |
| T9 | Pass | T09. "Switch to", "Match the theme" and "Get" each used once |
| T10 | Pass | T10: date change, and 30 to 31 across midnight |
| T11 | Pass | T11. No blank frame in the recordings of update, disable, enable, uninstall |
| T12 | Pass, 4 of 4 cold starts | T12 |
| T13 | Pass | Section 3 |
| T14 | Pass for icons; one unexplained start, see below | T14: 10 changes, each compared by pixels with the next cold start, 0 px different (the gray pair from a repeat; its first cold start is the one below, and the picture shows it). The picture's last column, back to System icons from a missing pack, was taken before that row was fixed; the fix was checked by the saved setting and the screen. Theme and system-mode changes and the day change in a separate run, also 0 px |
| T15 | Pass | List, sizes, state, one mark on the device; hiding by unit test |
| T16 | Pass | T16 |
| T17 | Pass | T17: progress, cancel, drop and resume, process killed and resume, decline, install, switch, Undo |
| T18 | Pass, 5 of 5 cases | T18 |
| T19 | Pass | T19; weekly check: metered, unmetered, within and after the interval, none updatable, switch off |
| T20 | Pass | T20 |
| T21 | Pass with the stand-in | No Icons screen, no updatable variant, check interval cut to 5 s: 0 packets, twice (stand-in and GitHub address). Icons screen: only 127.0.0.1:8766. With the GitHub address the only traffic was the name lookup for api.github.com, which fails here, so HTTPS to GitHub was not observed |
| T22 | Pass | No install permission in debug or release, no api.github.com in the code, 0 packets on the Icons screen, the button opens `f-droid.org/packages/com.donnnno.arcticons/`; T22-T23, T22-offer |
| T23 | Pass | T22-T23: About in both builds; README |
| T24 | Pass | T24-*: five sizes, RTL, 3 buttons, font 1.5; animations off; screen-reader nodes (headings, radio rows with "Selected", named buttons) read with `:a11yprobe`, not heard with TalkBack |
| T25 | Not verifiable here | GitHub is not reachable from the sandbox |

**Open: Home without favorites, seen once.** In the T14 run, one cold start (about 4 s after the start, just after "Apps without a pack icon" was set to gray) showed the clock, strip and dot button but no favorites. No log was kept. It did not come back in 127 further cold starts: 40 plain, 22 straight after changing that same setting, 65 under CPU load. Cause unknown; it is not known whether it comes from this task or was there before.

**Seen before this task too:** the first one or two Home frames of a cold start can show the favorites near the top before they move down (3 of 4 baseline starts).

## 3. Measurements

| | Base 839e7e1 | System icons | Pack chosen |
|---|---|---|---|
| Cold start to first drawn Home, median of 15, interleaved | 252 ms | 238 ms | 235 ms |
| range | 221-327 | 219-314 | 216-305 |
| PSS after Home settles | about 133.6 MB | about 135.6 MB | about 140.0 MB |

- Release APK: 3,004,650 to 3,133,722 bytes (without the installer 3,117,734). Debug: 4,498,186 to 4,516,598.
- PSS is 2 MB (1.5 %) higher with System icons. Reason not isolated; it needs a line in DECISIONS.
- Cold start and PSS were measured before the last two small fixes (System icons row, message at start) and not repeated.
- Synthetic appfilter of 51,011 rows: 1.9 to 2.0 s, once per pack version, off the main thread. A newly installed app gets its pack icon after about 0.85 s.
- Default build: 357 unit tests, 0 failed; lint without errors. `-PnoInstaller`: 349 unit tests, 0 failed.

## 4. Questions
1. Is Arcticons' `versionName` always the same as the release tag? The update check compares the two; if not, updates are missed or offered again.
2. Should the Appearance line in the settings overview also name the icon pack? It shows only theme and size now.

## 5. Known limits
- If the launcher's process ends during a first install, the pack is installed but the Icons setting does not switch by itself.
- If an install finishes while Home is in front, the Undo message waits for the Icons screen.
