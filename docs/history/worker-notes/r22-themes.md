# Task 008 work notes: themes and clock layouts

For the lead, to merge into DECISIONS, STATUS and QUESTIONS. Base for every comparison: commit 839e7e1.
Screenshots: `docs/screenshots/008/`.

## 1. Decisions in force (to paste into DECISIONS)

### Themes
- **Where they live:** Default is in `Themes`; the six are in `theme/ThemesNew.kt`, loaded only when one is chosen or the theme setting opens. A theme's extra values (veil, edge, plate, weights, marks) are its `Look`; Default has none and takes the old drawing paths.
- **Changed from the owner's values:** Night's strip letters are `#b3a595` instead of `#9d9083`, for contrast. All default accents keep the owner's value as the starting point and are moved in lightness only where a surface needs it (4.5:1 for text, 3:1 for marks and controls), so the same accent can look lighter or darker from one surface to the next.
- **Veil** (alpha over the darkest / the lightest wallpaper, in between by the wallpaper's brightness): Daylight 80 / 45 % (light), Night 50 / 78 %, Wallpaper tint 35 / 74 %, Glass 25 / 71 %. Pure black and Paper cover the wallpaper instead. For the six, the veil runs to the bottom edge under the navigation bar.
- **Glass on Home has no blur.** Android can blur behind a window, not the wallpaper behind part of the app's own window, so the row, strip and dot plates are see-through dark plates always: `#101418` at 62 %, 4.5:1 for the text over white; radius 18 dp, gap 3 dp, 25 % white edge. Each plate is painted once and drawn as a stretched picture. Nine favorites still fit.
- **Blur is used for dialog and options-sheet windows only,** where the device allows it: 16 dp (Daylight, Night, Wallpaper tint), 24 dp (Glass).
- **Paper:** dots every 18 dp, 1.6 dp wide, ink at 18 %; edges 2 dp; the time in previews is ink; the charging bolt is cut out of the battery symbol because there is no second color.
- **System bars:** dark status and navigation icons in Daylight and Paper, on Home, sheets, dialogs and settings.
- **Accent palette:** blue `#3D7BD9`, teal `#139C93`, green `#4CA64C`, amber `#E8A33A`, orange `#EF6C33`, red `#E5484D`, pink `#E8559A`, purple `#9B6AE8`. The setting shows the adjusted color. Default, Paper and Wallpaper tint ignore it and the setting says so.

### Fonts
- **Inter** 3.18 variable, cut to the needed characters (`tools/fonts/make-inter.sh`), OFL 1.1, `assets/fonts/inter_var.ttf`, 344,708 bytes; read only when a theme that uses it is chosen. Missing characters fall back to the platform font.
- **DM Sans and Atkinson Hyperlegible are not bundled:** no permitted source had them. Wallpaper tint and Paper use the platform family at the same weights until the files are supplied.

### Clock
- **Standard stays in `TopArea`;** the other four are `ClockBody` classes in `ui/clock/`, created only when chosen.
- **Too little room:** One line lowers a common text size to 10 sp, then drops items from the end. Big shrinks its date to fit. Dashboard drops its tiles together with the high/low line when a set height is too small for them.
- **Extras in Standard** sit on a line under the date, so the weather keeps its place.
- **Battery:** a tap does nothing. Charging is shown only with power connected.
- **High/low:** appears after the next allowed weather refresh once Dashboard is chosen (no extra request); MET Norway, the fallback source, gives none, and then the line is left out.
- **Screen readers:** one stop per Dashboard tile.

### Steps, screen time, manifest
- **Steps:** the step counter sensor with ACTIVITY_RECOGNITION. One stored value, the day's starting reading (`steps_base`). Limits: steps before the first reading of a day are missed, unless the phone was started that day; a restart loses that day's earlier steps.
- **Screen time:** usage events of today, screen on and unlocked, Android 9 and newer; nothing stored.
- **New manifest entries:** `ACTIVITY_RECOGNITION` and the step counter feature (not required) from `src/steps`; `PACKAGE_USAGE_STATS` from `src/screentime`. `-PnoSteps` and `-PnoScreenTime` leave them out. The notifier test helper gets `USE_EXACT_ALARM` for the alarm fixture.

## 2. Criteria

**State on the merged build:** the re-check on master 089fb6b is not finished. The table is still the result from before the
merge (a224483). Checked on the merged build so far:
- **Glass while scrolling (final-debug.apk):** a frame held in mid-drag and the same position at rest differ by at most 4 of 255
  levels; edges and shadows do not jump (`t6-glass-drag-and-rest`: drag, rest, enlarged, difference times 6).
- **Big layout's colon, Default, busy wallpaper:** the raw pixels are the accent, `#5CD6C0`, with the digits' shadow. The gray
  in `t10-layouts-weather-extras` comes from that file's reduced palette.
- **Dashboard's high/low line** was too faint (secondary text, 70 % white in Default). Fixed in 7643a0f: main Home text color,
  as the date line (`t3-big-colon-dashboard-high-low`). `t10-*` and `t12-heights-agenda` still show the old color.

Still to run: T1 to T16, force-RTL per theme, cold start and memory per theme.

| | Result | Evidence |
|---|---|---|
| T1 | pass, with gaps | Release build, themes chosen through the setting: Home, list, search, panel, options sheet, dot menu, media, Appearance in all seven; same process, 0 crashes (`t1-release-*`). Weather card, other settings pages, agenda sheet, picker and reorder seen in debug builds only (`t1-more-surfaces`). One recording of seven switches: no blank frame in 24 frames. The release tour predates the last code commits. |
| T2 | pass | Pixel comparison with the base build on the final code, status bar left out: 0 different pixels for Home, list, search (three queries), panel, options sheet, dot menu, weather card, settings root, and the Top area, App list, Dot button, Notifications and Contacts settings. Appearance and Clock differ by the new rows, About by the Inter credit (`t2-*`). |
| T3 | pass | White, black, busy, red and blue wallpapers, Home and list, all themes, looked at on the final build (`t3-t4-*`). |
| T4 | pass | Same sheets, plus 10 of 10 cold starts covered in each of Pure black and Paper. |
| T5 | pass | Red gives a blue accent, blue a yellow-green one, white and black the teal hue with an orange accent; same process (`t5-*`). |
| T6 | pass, without blur | Plates on rows, strip and dot; nine favorites fit as in Default (`t6-*`). See Glass scrolling below. |
| T7 | pass | `ThemeContrastTest`, `AccentsTest`. |
| T8 | pass | `NoHardcodedLookTest` / `lookCheck`. |
| T9 | pass | Own, green and orange in Daylight, Night, Pure black, Glass: strip, dot mark, unread mark, switches. Paper and Wallpaper tint say it has no effect (`t9-*`). |
| T10 | pass | Five layouts, 12 and 24 h, all size steps, weather on and off, force-RTL (`t10-*`). |
| T11 | pass | Every layout on the final build: the time or face opens the clock app, the date the calendar chooser, the weather its card; the alarm opens the clock app. |
| T12 | pass | Automatic snap points with alarm and battery on: Standard 246, Big 297, One line 78, Analog 254, Dashboard 230 dp. Set heights 200, 150, 90, 40 dp: nothing drawn outside (`t12-*`). At 90 dp and below the small text gets very small, as Standard's already did. |
| T13 | pass | Alarm set and removed, battery at 37 %, plugged and unplugged, every layout, no gap left (`t13-*`). |
| T13a | pass | A fresh release install had neither access and no prompt. Explanation, refusal and grant checked (`t13a-*`). |
| T13b | partly verifiable | Screen time 42 to 43 min after a minute of use, from the real source. Steps 6,134 to 6,900 through a debug stand-in: this emulator has no step sensor, so the sensor path is **not proven**. Removing access removes the tile and the setting says so (`t13b-*`). |
| T14 | pass | Zone change and hand-set time (`t14-*`). 1 frame drawn in 50 s within a minute, 2 after the minute changed. |
| T15 | pass, with gaps | 3-button navigation and animations off: Home, search and sheet in all themes; five layouts in Paper and Glass; 0 crashes. Dot menu, weather card and list only in Daylight, Paper and Glass (`t15-*`). |
| T16 | **partly** | Inter shows with the network off after a fresh install, and CREDITS lists it. Wallpaper tint and Paper do not have their own fonts. |
| T17 | pass on the merged build (lead's runs) | Debug 382 against 403 ms, release 227.5 against 230. The six themes: before the merge only, see below. |

## 3. Measurements (this emulator, software rendering)

Taken before the merge. The lead measured the merged build: debug 382 ms against 403 before, release 227.5 against 230
("Displayed" line, a different method from the table below).

Cold start, medians in ms, interleaved:

| | First draw | Favorites | Strip |
|---|---|---|---|
| Debug, before (n=36) | 282 | 166 | 288 |
| Debug, after (n=36) | 288 | 173 | 298 |
| Release, before (n=24) | 94 | 51 | 114 |
| Release, after (n=24) | 98 | 50 | 116 |

- Debug is 6 to 10 ms slower. A second run (n=18) gave 282 before, 283 for the same APK installed again, 292 after, so it is not noise. Loading the themes on demand explained little of it; the rest of the cause was not found.
- Release: single runs spread by about 25 ms, so a difference of a few ms cannot be ruled out.
- The "before" release APK is taken to be 839e7e1 (it holds no Inter font); its commit was not verified.

Themes, debug, n=6 each, first draw in ms: Default 284, Daylight 298, Night 306, Pure black 302, Wallpaper tint 300, Paper 302, Glass 296. Memory (PSS) 107 to 111 MB.

- **Memory, Default:** debug 107 MB before and after; release 118 before, 117 after.
- **Release APK:** 3,004,722 to 3,446,138 bytes (+441 KB, mostly Inter).
- **Glass, scrolling Home** (10 interleaved pairs, 25 favorites), Default against Glass: janky frames 25.9 / 36.1 %, p50 34 / 44 ms, p90 48 / 53 ms, p95 53 / 53 ms. That was before the merge; since 1e25056 rows are painted once into a layer while Home scrolls, and the lead measured jank equal to Default in four paired runs. Not measured on a device with a GPU.

## 4. Questions
1. Can the owner supply DM Sans and Atkinson Hyperlegible (OFL files) through the handoff? Without them T16 stays partly met.
