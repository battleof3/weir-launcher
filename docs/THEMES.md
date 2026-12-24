# Themes

Task 007 B. The launcher's look is defined in one place, as a **theme**: a set of named values that every surface reads.
Code: `app/src/main/kotlin/dev/cleanroom/launcher/theme/`.

| File | What it holds |
|---|---|
| `Theme.kt` | The value types: `Theme` = `Palette` (colors) + `Typography` (fonts, text sizes) + `Shapes` (corner radii, the dot button's shape) + `Effects` (translucency, blur, elevation); `ThemeSpec` (a theme that resolves for its light or dark variant and the wallpaper colors). |
| `Themes.kt` | The list of themes, **Default** (its dark variant is the look of build 6dfef8b, the baseline) and the debug-only **test theme**. |
| `ThemesNew.kt` | The six themes of task 008 (`ThemeLooks`) and the accent palette with its contrast adjustment (`Accents`: Bright, Earth, Mono). |
| `Wallpapers.kt`, `WallpaperRenderer.kt`, `WallpaperPreviewView.kt` | The matching wallpapers of each theme (task 012 A): what they are made of, how they are drawn, and their previews. |
| `Materials.kt`, `ThemesFive.kt` | Task 016: what panels, buttons, edges and the flip clock of the five newest themes are made of, and those themes' values (`FiveLooks`). |
| `PanelPainters.kt`, `CoolPainters.kt`, `WarmPainters.kt` | Task 016: draw those materials: Glass and Aero; Skeuomorphic, Hive and Cat café. |
| `PlateTones.kt` | Task 016 C2: the colors of orbs and tiles by category, and the numbers their gradients and gloss are drawn and tested with. |
| `WallpapersCool.kt`, `WallpapersWarm.kt` | Task 016 D: the matching wallpapers of the five. |
| `HomeKit.kt` | Task 008 drawing helpers: the cover, surfaces with an edge, the veil's strength, Frosted glass plates, weather symbol tones. |
| `SurfaceKit.kt` | Windows of their own: dim, blur behind, system bar icons. |
| `ThemePreview.kt` | The small preview in the theme setting, drawn with the theme's own values. |
| `ThemeManager.kt` | Holds the current theme (`ThemeManager.current`, `app.themes.theme` as a flow) and re-resolves it when the setting, the system's light/dark mode or (for themes that use them) the wallpaper colors change. |
| `ThemeKit.kt` | Helpers surfaces use: typefaces, rounded/sheet backgrounds, ripples, control tints, styling the launcher's dialogs, window colors of opaque screens. |
| `Variants.kt` | Task 014: which theme and variant the settings ask for ("Light or dark"), day and night, sunrise and sunset. |
| `Legibility.kt` | Task 014 E: the one rule for every computed color, the memory of its results, and the only use of the color library (`:color`). |
| `WallpaperAccent.kt` | Task 014 D: accents from the wallpaper's colors. |
| `Plates.kt`, `PlatePainter.kt` | Task 015: the kinds of icon plate, their shapes, sticky notes; how they are drawn. |
| `LookFade.kt` | The short cross-fade when the look changes. |
| `Contrast.kt` | Contrast ratios (WCAG 2 luminance) and color helpers used by themes and the contrast test. |

## The values

Every field has a KDoc comment in `Theme.kt` saying which surfaces read it. In short:

- **Colors** (`Palette`): screens (`background`), sheets and dialogs (`sheet`, opaque fallback `sheetSolid`), raised surfaces
  (`surface`), cards over the wallpaper (`card`, `hintCard`), fields, text (`textPrimary`, `textSecondary`, `textDisabled`),
  `accent` / `onAccent`, `link`, `divider`; over the wallpaper: `homeText`, `homeTextSecondary`, `homeShadow`, `homeVeil`,
  `stripText`, scrims (`scrimList`, `scrimPanel`, `scrimSheet`); controls (`ripple*`, `handle`, switch colors — null means
  the platform's own); the dot button (`dotDisc`, `dotRing`, `dotSymbol`).
- **Type** (`Typography`): `FontSpec`s for the clock, medium, body and bold text (a platform family name such as
  `sans-serif-medium`, `serif`, `monospace`, a weight, or a bundled font resource), and text sizes in sp at size factor 1
  (`clockSp`, `dateSp`, `weatherSp`, `titleSp`, `rowSp`, `secondarySp`, `captionSp`); surfaces still multiply by the size
  step where they did before (task 004 B6).
- **Shapes** (`Shapes`): corner radii in dp for sheets, cards, buttons and pills, fields, small marks, media artwork; the
  dot button's shape (circle or rounded square with a corner share).
- **Effects** (`Effects`): `translucent` (sheets may be see-through; otherwise `sheetSolid`), `blurDp` (blur behind the
  launcher's dialogs on Android 12+ where cross-window blur is on; elsewhere the solid fallback), `elevationDp`.

## Fields added for the surfaces (task 007 B, part 2)

Default's value is the look the field replaced (build 6dfef8b); both test-theme variants differ clearly.

| Field | Used by |
|---|---|
| `Palette.homeShadowLabel`, `homeShadowClock` | shadow under favourite labels / under clock, date, weather, agenda lines |
| `homeAccent` | accent over the wallpaper and dark scrims: row sublines, section markers, strip highlight and bubble, search headers and hints, reorder flash |
| `homePreviewTitle`, `homePreview`, `homePlaceholder` | notification preview lines under a favourite; icon placeholder disc |
| `indicatorFill`, `indicatorRing`, `indicatorStroke` | the swipe indicator on rows |
| `stripTextActive`, `bubbleText`, `bubbleShadow` | the letter under the finger, the bubble's letter and shadow |
| `scrimAgenda`, `scrimNotifications` | dim behind the agenda sheet / behind the panel's card |
| `textHint`, `textBody` | reply field hint; body text of panel cards |
| `pickerBackground`, `tile`, `tileSelected`, `dotHalo`, `buttonFill` | action picker screen; icon chooser tiles and picker field; halo glow; filled buttons (null = the platform look) |
| `Typography.light` | the weather number while its value is stale |
| `Shapes.hintDp`, `mediaDp`, `tipDp`, `pickerFieldDp`, `barDp` | hint card and dot messages; media card; picker tip; picker field; skeleton bars |

`ThemeKit.LINK_TAG` marks a text view as a link: dialogs restyled by `ThemeKit.style` give it `Palette.link`.
Surfaces expose `applyTheme(t)`; `HomeActivity` calls them all when the theme flow emits (rows re-read the theme when bound).

## Look: what the six themes add (task 008)

`Theme.look` holds values Default leaves at "none", so Default is unchanged. Each field has a KDoc comment in `Theme.kt`.

| Field | Read by |
|---|---|
| `cover`, `coverDot`, `coverDotStepDp`, `coverDotDp` | Home, app list and search ground of a theme that covers the wallpaper (Pure black, Paper with its ink dots) |
| `veilOnDark`, `veilOnLight` | the veil's alpha on the darkest and the lightest wallpaper; -1 = Default's rule. With a value, the veil also runs on under the navigation bar |
| `edge`, `edgeDp` | the edge of sheets, cards, dialogs, search fields and tiles |
| `label` | font of row labels |
| `previewTime`, `previewTimeBold` | the time in a favorite's preview |
| `homeMark` (`Theme.markAccent`) | marks over the wallpaper (3:1): unread marks, strip highlight and bubble, dot mark, colon, analog hands, battery bolt; null = `Palette.homeAccent` |
| `unreadRing` | ring around unread marks (Wallpaper tint) |
| `clockTracking`, `dateTracking`, `dateUpper`, `dateWeekdayBold`, `colonAccent`, `dateBar` | clock and date in every layout |
| `plate` | Frosted glass: the plate behind favorite rows (and the shape of their press and focus marks), the strip, also in use, and the dot button |
| `dotMark` | the dot button's mark: none, accent dot, glow or accent ring |
| `haloDp` | light halo under dark text over the wallpaper |
| `symbols` | weather artwork as drawn, shaded (Daylight) or in ink (Paper) |
| `materials` | task 016: panels of rows and strip, the leather, the dot button's shape, the trim of sheets, the flip clock |
| `star`, `colon`, `stripAtRest` | task 016 A2: marks with a color of their own while the accent is the theme's own |

| Theme | Wallpaper | Accent setting | Font |
|---|---|---|---|
| Daylight | light veil | follows | Inter |
| Night | dark veil | follows | Inter |
| Pure black | covered | follows | Inter |
| Wallpaper tint | dark veil in the wallpaper's hue | ignores (from the wallpaper) | DM Sans |
| Paper | covered | ignores (the ink) | Atkinson Hyperlegible |
| Frosted glass | dark veil, plates | follows | Inter |
| Glass | veil, a clear pane per row | follows | Inter |
| Aero | veil, a glossy panel per row | follows | Inter |
| Skeuomorphic | veil, one leather panel for all favorites | follows | Inter |
| Hive | veil | follows | Inter |
| Cat café | veil | follows | Quicksand; clock digits in Nunito |

A chosen accent goes through `Legibility.fit`, which moves only its tone until it reads (4.5:1 for text, 3:1 for marks).
An app cannot blur the wallpaper behind a part of its own window, so Home's plates are see-through without blur. Dialogs and
the options sheet are windows and do blur what is behind them (Android 12+, where the device allows it).

`Palette.switchKnobOn` (Paper only) makes `ThemeKit` draw the whole switch: a filled track with this knob when on, an outline when off.

## The five themes of task 016

Each has a dark and a light variant; "Light or dark" starts at Dark, for Cat café at Light.

| Theme | In a few words | Dot button | Own accent, dark / light |
|---|---|---|---|
| Glass | clear panes, 4 dp corners, a thin edge, a cyan and a pink fringe | a pane turned by 45 degrees | `#8FE3FF` / `#00627F` |
| Aero | blue or white glass with a gloss on its top half | a gloss orb | `#7FE08A` / `#0F56A8` |
| Skeuomorphic | stitched leather, a groove for the strip, a flip clock in Big | polished metal | `#E8C659` / `#5C230B` |
| Hive | no panels; plum and honey | a gold hexagon | `#D9A84E` / `#6E4A0C` |
| Cat café | no panels; rounded type | a disc in the accent | `#E39A7D` / `#A8553D` |

A chosen accent changes marks and controls, the strip's star, Hive's button and Cat café's; panels, category colors, metal, Aero's orb and
the flip clock stay as drawn.

## Dark value and icon color (tasks 008 and 010)

Every theme has a **dark value** (`Theme.dark`, task 010 B: the variant now shown has light text on dark surfaces) and an
**icon color** (`Palette.iconColor`, 010 C4: the color of tinted icon-pack icons and of uncovered apps' monochrome icons).
Where a theme has no reason to choose otherwise, the icon color is its text over the wallpaper (`homeText`). The six
themes of task 008 take both from `Themes.BASICS`, agreed before the two tasks were built; `ThemeBasicsTest` checks them.

| Theme | Dark variant's icon color | Light variant's icon color |
|---|---|---|
| Default | `#FFFFFF` (today's look) | `#1B1B1B` |
| Daylight and Night | Night `#F1E7DA` | Daylight `#1D2330` |
| Pure black | `#DEDEDE` (today's look) | `#000000` |
| Wallpaper tint | a very light tint of the wallpaper's hue (today's look), teal fallback | a very dark shade of it |
| Paper | `#F3F0E7` | `#141414`, the ink (today's look) |
| Frosted glass | `#FFFFFF` (today's look) | `#1A1430` |
| Glass | `#FFFFFF` | `#14161B` |
| Aero | `#FFFFFF` | `#06264F` |
| Skeuomorphic | `#F6ECD9` | `#2A1B10` |
| Hive | `#F3ECE6` | `#33231F` |
| Cat café | `#F3E6D5` | `#3A2A22` |
| Test theme (debug) | `#FFB86B` | `#FFC27A` (clearly unlike Default's) |

The icon color is used for every solid pixel of a tinted icon (transparency is kept). Without a filled plate the theme's `homeShadow`
lies under it, because the icons may sit over the wallpaper. Behind an uncovered app's monochrome icon it is also the faint wash (22 %)
that fills the icon shape when the pack draws adaptive icons. The dark value decides the night flag a pack's resources are
loaded with, so a theme that changes it (a variant for the system's mode) gets its icons drawn again.

## Plates (task 015)

`Theme.plates` (`PlateColors`) holds the values of every kind of plate, so a plate borrowed from another theme takes this theme's
colors: `own` (the theme's own kind), `discFill`, `discEdge`, `discLine` (null = the icon color), `outline`, `frostA`, `frostB`,
`frostEdge`, `discUnder` and `frostUnder` (a layer of black under a see-through plate, found ahead of time), `paperNotes`.
`Plates.of` turns them and the settings into the plate in use, with its lines checked. Own plates: Default none, Daylight and Night a
disc, Pure black an outline, Wallpaper tint a disc, Paper a sticky note, Frosted glass a frosted plate, Glass a lens ring, Aero a gloss orb, Skeuomorphic
a beveled tile, Hive a hexagon cell, Cat café an eared tile. In their own themes orbs and tiles are colored by the app's category
(`PlateTones`); borrowed, those five take the accent, the sheet color and the icon color (016 C3).

A new kind of plate: an entry in `PlateKind`, its values in `PlateColors`, a branch in `Plates.of` and in `PlatePainter`, and its name in
the setting.

## Variants and wallpaper colors

`ThemeSpec.resolve(dark, wallpaper)` gives the `Theme` for one variant and the wallpaper colors the platform reports
(`WallpaperColors`: primary, secondary, tertiary). `defaultMode` is what "Light or dark" says until the user chooses; `only` marks
Daylight and Night, which are the two variants of one pair; `usesWallpaper` says that the colors come from the wallpaper (Wallpaper
tint, the test theme). The manager listens for wallpaper colors only while something shown depends on them. No image of the wallpaper
is read; only the platform's color summary.

## Rules

- **Nothing outside the theme spells out a color, a font family or a corner radius.** `NoHardcodedLookTest` (a unit test,
  part of `gradle testDebugUnitTest`, and run before every `assembleDebug`/`assembleRelease` as the `lookCheck` task) fails the build when one appears in Kotlin outside `theme/` or in a resource outside
  `values/colors.xml` / `values/themes.xml` (the window styles drawn before any code runs, holding Default's values).
  A line may opt out with `// theme-ok: <reason>`; every exception is listed in DECISIONS ("Theme engine").
- **Vector icons** are white masks tinted from the theme where they are used (`imageTintList`). Artwork keeps its own
  colors: the weather symbols (`ic_wx_*`), the role icons (`ic_role_*`) and the app's own icon.
- **Readable:** `ThemeContrastTest` checks every built-in theme, in both variants and with sample wallpaper colors, for
  4.5:1 between body text, secondary text, the accent and links and every surface they sit on (translucent surfaces
  composited over black and over white). Text over the wallpaper keeps the theme's shadow and veil.
- **Fonts** are platform families or fonts bundled under `src/main/assets/fonts` with an open license (recorded in
  CREDITS.md), and are never downloaded. Bundled: Inter (one variable file, weights 200 to 700), DM Sans (variable, 300 to 700) and
  Atkinson Hyperlegible (two files, Regular and Bold: its `FontSpec`s have `variable = false`), Quicksand (300 to 700) and Nunito (200 to
1000), both unmodified; their defaults are the thinnest weights, so every use names its weight. Each is loaded only when a theme
  that uses it, or its preview, is shown. Characters a font lacks come from the platform font.

## How to add a theme

1. In `Themes.kt` (or `ThemesNew.kt`), write a function `(dark: Boolean, wallpaper: WallpaperTones?) -> Theme` that fills every field of
   `Palette`, `Typography`, `Shapes` and `Effects`, and what it needs of `Look` (the compiler makes sure none is forgotten), and register it:
   `val MINE = ThemeSpec("mine", R.string.theme_mine, debugOnly = false, defaultMode = ..., usesWallpaper = ..., ::mine)`.
2. Add it to `Themes.ALL` and its name to `strings_007.xml`.
3. Run `gradle testDebugUnitTest`: the contrast test checks it in both variants and with the sample wallpapers.
4. Check it on the emulator: every surface listed in task 007 B2 (the test theme's screenshots in
   `docs/screenshots/007/` show what to look at).

A new field (a color a new surface needs) goes into `Theme.kt` with a KDoc line naming the surfaces, gets a value in every
theme (Default's value = the look it replaces) and a line in this file.
