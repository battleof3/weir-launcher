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
- **Saved pictures:** written beside their place and moved there when complete; a cut-off file counts as missing and is made again. An icon drawn while the pack is changing is not saved.
- **Going back to the earlier style** cancels the one still being drawn, so its icons cannot arrive later.
- **Pack resources** are opened from the installed APK, not through the platform's kept package object, which can point to the version before an update.
- **First key at start:** no icon is drawn or saved before the style is known (waits up to 3 s, off the main thread).
- **Shapes:** adaptive pack icons get the device's icon mask; line icons are drawn as they are, with the theme's shadow.
- **Monochrome for uncovered apps:** the app's monochrome layer in the theme's icon color, with a 22 % wash of that color filling the icon shape for adaptive packs and no wash for line packs. An app without such a layer (and every app below Android 13) keeps its own icon, as B3 asks.
- **Paused work apps:** the remembered work icon is always the system's; pack icons are drawn anew.
- **Not styled:** notification icons, contact photos, app shortcuts, device-settings rows, the dot button's gesture previews.

### Choice and messages
- **Returning to a pack:** an uninstalled or disabled pack stays the saved choice and its icons return with it. "System icons" is marked meanwhile; tapping it lets the pack go for good.
- **Hard-to-see message:** once, the next time settings open after a theme change, not at a process start.
- **Loss of the pack:** at once if settings are open, else at the next opening.
- **Marked variant:** exactly one. On a dark theme Arcticons, on a light one Arcticons Black; Day & Night suits both but is not marked.
- **Cards on the Icons screen** have the theme's edge (a line in Paper, none in Default). A download, or the missing install permission, is scrolled into view when its state changes.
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

Re-check on the merged build (master 089fb6b plus the fixes on this branch), Android 14 emulator, test packs and the local stand-in. Screenshots are in `docs/screenshots/010/`.

| | Merged build | Evidence |
|---|---|---|
| T1 | Pass with test packs | List by label, gone after uninstall. The four real variants are not verifiable here |
| T2 | Pass | Home, app list, search, options sheet and dot button in 7 themes (`themes-*`); reorder screen and action picker (`T02-T06-T08-merged`, `T10-midnight-and-picker`) |
| T3 | Pass | `T03-unchanged`: notification panel, contact photo, device-settings rows and dot preview look the same with and without a pack; the shortcut icon on the dot button differs by 0 px |
| T4 | Pass | Own, monochrome and gray in 7 themes; malformed row and missing drawable (Ölmühle, Übersicht); apps without a monochrome layer keep their own icon |
| T5 | Pass | Work badge in all themes |
| T6 | Pass | `themes-home-as-drawn`: light lines on Default, Night, Pure black, Wallpaper tint, Glass; dark lines on Daylight, Paper. Default and Daylight keep theirs in both system modes (`T06-T07-modes-and-palette`) |
| T7 | Pass | Red and blue wallpaper: the icons take the system palette color exactly, no restart. The platform applies a new palette when the screen goes off and on |
| T8 | Pass | The drawn color equals the theme's icon color exactly in all 7 themes. Wallpaper tint follows a red and a blue wallpaper live and after a cold start (live and cold differ by 1 of 255 for red). Row absent for the adaptive pack, present for the day/night pack |
| T9 | Pass | Daylight and Paper: message once, "Switch to" and "Match the theme"; "Get" in Daylight |
| T10 | Pass | Date change, and 30 to 31 December across midnight, in the same process |
| T11 | Pass after a fix (below) | Update shown in 5 of 5 runs, also after the next cold start. Recordings of update, disable, enable and uninstall: 0 frames with an empty icon row. Message with the name of the pack |
| T12 | Pass, 4 of 4 cold starts | `T12-cold-start-frames`: pack icons from the first frame that shows Home |
| T13 | Measured by the lead | Section 3 has the figures from before the merge |
| T14 | Pass after a fix (below) | 15 changes, icons and dot button compared with the next cold start: 0 px different. That comparison missed that both pictures of the pack update were old; the update was repeated 5 times with a check of the new icon itself |
| T15 | Pass | The mark moves to the dark-line variant on light themes; hiding by unit test |
| T16 | Pass | Explanation, system screen, "still off" with Allow, continues after allowing |
| T17 | Pass | Progress, cancel, killed and resumed from byte 12,000, dropped at 20,000 and continued, declined, installed, Undo |
| T18 | Pass, 5 of 5 | Digest, missing digest, size, key, package name |
| T19 | Pass | Row, screen, one message, update to version code 2 (the system asked to confirm). Weekly check: metered 0, unmetered 1, within the interval 0, after it 1, none updatable 0, switch off 0 of 3 and on 3 of 3 |
| T20 | Pass | "Updated by the store it came from", no update |
| T21 | Pass with the stand-in | 0 packets without the Icons screen (stand-in and GitHub address); Icons screen: only 127.0.0.1:8766 |
| T22 | Pass | Built with `-PnoInstaller -PnoSms -PnoSteps -PnoScreenTime` together, debug and release: none of the permissions, no api.github.com, 368 unit tests pass. On the device: "Open on F-Droid" opens `f-droid.org/packages/com.donnnno.arcticons/`, 0 packets, no update-check setting |
| T23 | Pass | About in both builds, README |
| T24 | Pass | Paper and Night: size steps 0 and 4, 3-button bar, font 1.5, animations off, screen-reader nodes (`T24-*`); Icons screen also in Default, Daylight, Glass, and force-RTL in Glass |
| T25 | Not verifiable here | GitHub is not reachable |

`themes-home-match-and-uncovered`: the Default picture of the adaptive row was taken again after the fix below, on a white wallpaper.

### Found and fixed in the re-check
- **Old icons after a pack update (T11, T14, E3):** when the launcher had already drawn from a pack, an update kept showing the old version's icons, also after a cold start (0 of 5 updates right; 5 of 5 with the fix). The platform's kept package object went on reading the old APK, and the pictures were saved under the new version. Pack resources are now opened from the installed APK. Android 8 to 11 take another code path for this, which was not run on a device.
- **Half-written icon files:** pictures were written in place, so a reader (or the next start, after the process ended while writing) could get a cut-off picture, and it stayed. Shown by cutting files on the device; with the fix they are made again. One favorite without its icon was seen before the fix; 0 of 72 theme switches after it. That this was the cause is likely, not proven.
- **Icons of the previous theme after a switch,** seen once (Daylight with Glass's white icons, 1.5 s after the switch). Not reproduced. Two possible causes found by reading are closed. Afterwards 0 of 24 quick switches there and back, 0 of 10 repeats of the same steps. Not proven that one of them was the cause.
- **Icons screen:** cards had no edge in Paper; a download started from the note ran below the visible part of the screen.

### Not proven
- **Home without favorites, seen once,** before the merge: clock, strip and dot button, no favorites, just after "Apps without a pack icon" was set to gray. No log. The picture was taken about 3.8 s after Home was pressed. On this emulator Home becomes visible 1.6-2.8 s after the start, because the software GPU compiles its programs then, so a slow first drawing is a possible explanation, but the picture is later than that and it is not proven. Not seen in 127 cold starts before the merge nor in this re-check.
- **Icons follow the labels** 0.2 to 0.35 s after a theme switch with a pack and an empty icon cache (9 recordings, idle and under load). The old icons stay until then, never a blank.
- **Gray icons on Daylight:** a light flat icon turned gray (Ölmühle) is faint on the light veil. The label stays readable.
- HTTPS to GitHub, real Arcticons, listening with TalkBack.

## 3. Measurements

Release APK 3,579,266 bytes (3,577,942 at the first merge), debug 11,451,076 (code stored uncompressed since the merge). Unit tests: 376, 0 failed; lint without errors.

**Before the merge only** (the lead measures cold start and PSS on the merged build):

| | Base 839e7e1 | System icons | Pack chosen |
|---|---|---|---|
| Cold start to first drawn Home, median of 15, interleaved | 252 ms | 238 ms | 235 ms |
| range | 221-327 | 219-314 | 216-305 |
| PSS after Home settles | about 133.6 MB | about 135.6 MB | about 140.0 MB |

- This task added 129 KB (4.3 %) to the release APK. PSS was 2 MB (1.5 %) higher with System icons; the reason is not isolated.
- Synthetic appfilter of 51,011 rows: 1.9 to 2.0 s, once per pack version, off the main thread. A newly installed app gets its pack icon after about 0.85 s.

## 4. Questions
1. Is Arcticons' `versionName` always the same as the release tag? The update check compares the two; if not, updates are missed or offered again.
2. Should the Appearance line in the settings overview also name the icon pack? It shows only theme and size now.

## 5. Known limits
- If the launcher's process ends during a first install, the pack is installed but the Icons setting does not switch by itself.
- If an install finishes while Home is in front, the Undo message waits for the Icons screen.
