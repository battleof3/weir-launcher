package dev.cleanroom.launcher.theme

/**
 * Task 007 B1: the launcher's look as one set of named values. Every surface reads its colors, fonts, corner radii and
 * effects from the current [Theme] (see [ThemeManager] and docs/THEMES.md); nothing outside this package hard-codes them
 * (checked by `NoHardcodedLookTest`).
 *
 * A [Theme] is fully resolved: the light/dark variant and the wallpaper colors have already been applied by its [ThemeSpec].
 * All colors are ARGB ints. Sizes are dp/sp at size factor 1 (the size step, task 004 B6, still multiplies them where
 * the surface scaled them before).
 */
data class Theme(
    /** The [ThemeSpec.id] it was resolved from. */
    val id: String,
    /**
     * The theme's **dark value** (task 010 B): whether the variant now shown has a dark style (light text on dark surfaces).
     * Drives the status/navigation bar icon color on opaque screens, and the night flag of the configuration icon packs'
     * resources are loaded in (010 C2). Each built-in theme's value is listed in docs/THEMES.md.
     */
    val dark: Boolean,
    val colors: Palette,
    val type: Typography,
    val shapes: Shapes,
    val effects: Effects,
    /** Task 008: the extra values the six themes use (covering the wallpaper, plates, edges, clock details). Default: none. */
    val look: Look = Look(),
    /** Task 015 A5: the values of every kind of icon plate, and which one is the theme's own. */
    val plates: PlateColors = PlateColors.standard(dark, colors.iconColor),
)

/** Colors. Names say where a color is used; docs/THEMES.md lists each one with the surfaces that read it. */
data class Palette(
    // ---- screens and surfaces (opaque screens: settings, picker, reorder; sheets: options, agenda, dot menu, dialogs)
    /** Full screens: settings, the action picker, the favorites reorder screen. */
    val background: Int,
    /** Bottom sheets, menus and dialogs. With [Effects.translucent] this may be see-through; [sheetSolid] is the fallback. */
    val sheet: Int,
    /** Opaque version of [sheet], used where a translucent or blurred surface cannot be drawn. */
    val sheetSolid: Int,
    /** Raised surfaces on a screen or sheet: notification panel cards, rows that look like cards. */
    val surface: Int,
    /** Cards drawn over the wallpaper on Home: the media controls, Home messages, the notifications hint. */
    val card: Int,
    /** The notifications hint card on Home (slightly more see-through than [card] in Default). */
    val hintCard: Int,
    /** Text-field background (search field, picker search, settings search). */
    val field: Int,
    /** Placeholder disc of an app icon that is still loading. */
    val iconPlaceholder: Int,

    // ---- text on screens, sheets and cards
    val textPrimary: Int,
    /** Notes, secondary lines, times. */
    val textSecondary: Int,
    /** Text and symbols of rows that cannot be used right now. */
    val textDisabled: Int,
    /** Accent: current values, section headers, the highlighted strip letter, "Press Go to open". */
    val accent: Int,
    /** Text or symbols drawn on an [accent] fill. */
    val onAccent: Int,
    /** Links (weather credit, license links). */
    val link: Int,
    val divider: Int,

    // ---- over the wallpaper (Home rows, clock, date, weather, agenda lines, strip)
    val homeText: Int,
    val homeTextSecondary: Int,
    /** Shadow under text drawn over the wallpaper. */
    val homeShadow: Int,
    /** Color of the legibility veil behind the top area and favorites (its strength still follows the wallpaper). */
    val homeVeil: Int,
    /** Letters of the resting strip. */
    val stripText: Int,
    /** Scrim behind the app list. */
    val scrimList: Int,
    /** Scrim behind the notification panel and full-screen panels. */
    val scrimPanel: Int,
    /** Dim behind bottom sheets and dialogs. */
    val scrimSheet: Int,

    // ---- controls
    val ripple: Int,
    val rippleSubtle: Int,
    val rippleStrong: Int,
    /** The drag handle at the top of a sheet. */
    val handle: Int,
    /** Switches, check boxes and sliders; null = the platform's own control colors (Default keeps those, as before). */
    val switchThumbOn: Int?,
    val switchTrackOn: Int?,
    val switchThumbOff: Int?,
    val switchTrackOff: Int?,

    /** Shadow under the favorites' labels (row labels, hint) over the wallpaper. */
    val homeShadowLabel: Int,
    /** Accent over the wallpaper and the dark scrims (list, search results, reorder, strip highlight, row sublines); [accent] is for surfaces. */
    val homeAccent: Int,
    /** Shadow under the clock, date, weather and agenda lines. */
    val homeShadowClock: Int,
    /** Title line of a notification preview under a favorite. */
    val homePreviewTitle: Int,
    /** Text line of a notification preview under a favorite. */
    val homePreview: Int,
    /** Placeholder disc of a favorite's icon while it loads, and the pressed row highlight. */
    val homePlaceholder: Int,
    /** The swipe indicator on rows: disc before the commit point (it turns [accent] after it). */
    val indicatorFill: Int,
    /** Ring of the swipe indicator before the commit point. */
    val indicatorRing: Int,
    /** Symbol of the swipe indicator before the commit point (it turns [onAccent] after it). */
    val indicatorStroke: Int,
    /** The letter under the finger on the strip. */
    val stripTextActive: Int,
    /** The letter inside the strip's indicator bubble (the bubble itself is [accent]). */
    val bubbleText: Int,
    val bubbleShadow: Int,
    /** Dim behind the agenda sheet. */
    val scrimAgenda: Int,
    /** Dim behind the notification panel's cards. */
    val scrimNotifications: Int,
    /** Hints in input fields inside notification cards; placeholder text. */
    val textHint: Int,
    /** Body text of notification cards. */
    val textBody: Int,
    /** The action picker's screen (a little deeper than [background]). */
    val pickerBackground: Int,
    /** Choice tiles (dot icon chooser) and the picker's search field when selected. */
    val tile: Int,
    val tileSelected: Int,
    /** The glow of the dot button's halo effects. */
    val dotHalo: Int,

    /** Fill of plain (filled) buttons such as the reorder screen's Done; null = the platform's own button look (Default). */
    val buttonFill: Int?,

    /**
     * Task 010 C4: the theme's **icon color**. Icon-pack icons drawn with "match the theme" (010 B2) and uncovered apps'
     * monochrome icons (010 B3 value 2) use it. Where a theme has no reason to choose otherwise it equals [homeText].
     */
    val iconColor: Int,

    // ---- the dot button
    val dotDisc: Int,
    val dotRing: Int,
    val dotSymbol: Int,

    /** Paper: the knob of a switch that is on, on a track filled with the accent (ThemeKit draws the whole switch then); null = the platform's switch in the four colors above. */
    val switchKnobOn: Int? = null,
    /** Task 016 A4: the notification panel's cards where they differ from [surface]; null = [surface]. */
    val panelCard: Int? = null,
)

/** A font: a platform family name ("sans-serif-medium", "serif", "monospace") or a bundled font resource, and a weight. */
data class FontSpec(
    val family: String,
    /** 100-900; 400 = the family's own weight. Applied on Android 9+ (older versions use the family as named). */
    val weight: Int = 400,
    val italic: Boolean = false,
    /** A font bundled with the app (res/font), 0 = none. Task 007 B5: none are bundled yet; fonts are never downloaded. */
    val bundledRes: Int = 0,
    /** Task 008 A1: a font bundled with the app as an asset (path under assets/), drawn at [weight] through its weight axis. */
    val asset: String? = null,
    /** Whether [asset] is a variable font with a weight axis (false: the file has the one weight named by [weight]). */
    val variable: Boolean = true,
)

/** Fonts and text sizes (sp at size factor 1; surfaces multiply by the size step where they did before). */
data class Typography(
    /** The time on Home. */
    val clock: FontSpec,
    /** Date, weather number, emphasized text. */
    val medium: FontSpec,
    /** All other text. */
    val body: FontSpec,
    /** Bold text (titles of cards, the time of an agenda line). */
    val bold: FontSpec,
    /** The weather badge's number while its data is stale. */
    val light: FontSpec,
    val clockSp: Float,
    val dateSp: Float,
    val weatherSp: Float,
    /** Screen titles (settings). */
    val titleSp: Float,
    /** Row labels in lists (app list, favorites, settings rows). */
    val rowSp: Float,
    /** Secondary lines and values. */
    val secondarySp: Float,
    /** Notes, section headers, captions. */
    val captionSp: Float,
    /** Task 016 B5: the digits of the time in the clock layouts that draw it in [medium]; null = [medium]. */
    val digits: FontSpec? = null,
    /** Task 024 C1: the clock's texts beside the time; null = [medium]. */
    val clockText: FontSpec? = null,
    /** Only in the copy the clock is drawn with ([forClock]). */
    val onClock: ClockFonts? = null,
)

enum class DotShapeKind { CIRCLE, ROUNDED_SQUARE }

/** Corner radii in dp at size factor 1. */
data class Shapes(
    /** Top corners of bottom sheets (options, agenda, dot menu, icon chooser) and dialogs. */
    val sheetDp: Float,
    /** Cards: notification panel cards, the media card, the hint card. */
    val cardDp: Float,
    /** Pills and buttons: Home messages, the dot's messages, chips. */
    val buttonDp: Float,
    /** Text fields (search field). */
    val fieldDp: Float,
    /** Small marks: the sheet's drag handle, agenda color bars, skeleton bars. */
    val smallDp: Float,
    /** Artwork of the media card. */
    val artDp: Float,
    /** Home hint card and the dot button's messages. */
    val hintDp: Float,
    /** The media card (at its normal height; it scales with the card). */
    /** Tip box in the action picker. */
    val tipDp: Float,
    /** The action picker's search field. */
    val pickerFieldDp: Float,
    /** Label bars of the list skeleton. */
    val barDp: Float,
    /** The shape behind the dot button, and for ROUNDED_SQUARE its corner radius as a share of the button's size. */
    val dot: DotShapeKind,
    val dotCornerFraction: Float = 0f,
)

/** Effects. A theme may ask for translucent or blurred surfaces; where the device cannot draw them the solid fallback is used. */
data class Effects(
    /** Sheets and panels use [Palette.sheet] (may be see-through) instead of [Palette.sheetSolid]. */
    val translucent: Boolean,
    /** Blur behind dialogs and sheet windows in dp (Android 12+ with cross-window blur on); 0 = none. */
    val blurDp: Float,
    /** Elevation of cards and sheets in dp. */
    val elevationDp: Float,
)

/** Wallpaper colors as the platform reports them (WallpaperColors), nothing more: no image is read. [darkText]: its hint that dark text suits. */
data class WallpaperTones(val primary: Int, val secondary: Int?, val tertiary: Int?, val darkHints: Boolean, val darkText: Boolean = false)

/** Task 014 A4: the values of "Light or dark". */
enum class LightDark(val id: String) { LIGHT("light"), DARK("dark"), SYSTEM("system"), DAY_NIGHT("day_night");
    companion object { fun fromId(s: String?) = entries.firstOrNull { it.id == s } }
}

/**
 * A built-in theme: resolves to a [Theme] for one of its two variants (task 014 A), the wallpaper's colors and a chosen accent.
 * [usesWallpaper]: its colors come from the wallpaper (Wallpaper tint, the test theme).
 */
class ThemeSpec(
    val id: String,
    /** String resource of the theme's name in settings. */
    val nameRes: Int,
    /** Offered only in debug builds (the test theme, 007 B3). */
    val debugOnly: Boolean,
    /** Task 014 A4: "Light or dark" until the user chooses: the variant the theme had before it had two. */
    val defaultMode: LightDark,
    val usesWallpaper: Boolean,
    val resolve: (dark: Boolean, wallpaper: WallpaperTones?) -> Theme,
    /** Task 008 A8: how the theme treats the accent color setting. */
    val accentRule: AccentRule = AccentRule.NOT_OFFERED,
    /** Task 014 A3: Daylight and Night are the light and the dark variant of one pair: the only variant this entry shows; null = both. */
    val only: Boolean? = null,
    /** Task 008 A8: resolves with a chosen accent color (themes with [AccentRule.FOLLOWS]); null = [resolve]. */
    val resolveAccent: ((dark: Boolean, accent: Int?) -> Theme)? = null,
) {
    /** The key its "Light or dark" value is stored under; Daylight and Night share one. */
    val modeKey: String get() = if (only != null) PAIR_KEY else id

    /**
     * The theme's variant [dark] with [accent] (a chosen color, or null for the theme's own). [checked]: it was chosen in
     * the accent setting, as a fixed or a picked color, and is checked once more ([PickedAccent]).
     */
    fun resolve(dark: Boolean, wallpaper: WallpaperTones?, accent: Int?, checked: Boolean = false): Theme =
        if (accent != null && accentRule == AccentRule.FOLLOWS && resolveAccent != null)
            resolveAccent.invoke(only ?: dark, accent).let { if (checked) PickedAccent.readable(it) else it }
        else resolve(dark, wallpaper)

    companion object { const val PAIR_KEY = "daylight_night" }
}

/**
 * Task 008 A8: FOLLOWS the accent setting (Daylight, Night, Pure black, Glass); IGNORES it and says so in the setting (Paper:
 * the ink; Wallpaper tint: from the wallpaper); NOT_OFFERED: Default (and the debug test theme) keep their accent in this task.
 */
enum class AccentRule { FOLLOWS, IGNORES, NOT_OFFERED }

/**
 * Task 008: what the six themes add to the engine. Every field's default is the look Default had before, so Default and the
 * test theme are unchanged. docs/THEMES.md lists each field with the surfaces that read it.
 */
data class Look(
    /** Covers the wallpaper on Home, in the app list and in search with this opaque color (Pure black, Paper); null = the wallpaper shows. */
    val cover: Int? = null,
    /** Small dots drawn on [cover] (Paper's ink dots), 0 = none, every [coverDotStepDp] dp, [coverDotDp] in diameter. */
    val coverDot: Int = 0,
    val coverDotStepDp: Float = 18f,
    val coverDotDp: Float = 1.6f,
    /**
     * Strength (alpha 0-255) of the veil ([Palette.homeVeil]) behind Home's top area and favorites, as the wallpaper's brightest
     * main color goes from dark to light. Default: 0x40 to 0x8C (WallpaperTone.scrimAlpha). A light theme (dark text) gives a
     * stronger veil on dark wallpapers ([veilOnDark] = alpha on the darkest wallpaper, [veilOnLight] on the lightest).
     */
    val veilOnDark: Int = -1,
    val veilOnLight: Int = -1,
    /** Edge of sheets, cards, the panel's cards and the dot button: color (0 = none) and width in dp. */
    val edge: Int = 0,
    val edgeDp: Float = 0f,
    /** Font of row labels (favorites, app list, search results); null = [Typography.body]. */
    val label: FontSpec? = null,
    /** Color of the time in a favorite's preview; null = [Palette.homeTextSecondary]. */
    val previewTime: Int? = null,
    /** The preview's time in [Typography.bold] (Wallpaper tint). */
    val previewTimeBold: Boolean = false,
    /**
     * The accent of marks over the wallpaper, where 3:1 is enough: unread marks, the strip's highlight and bubble, the dot button's
     * mark, the clock's colon and hands; null = [Palette.homeAccent] (which also colors text and so may be adjusted further).
     */
    val homeMark: Int? = null,
    /** Unread marks get a ring in this color (Wallpaper tint), 0 = none. */
    val unreadRing: Int = 0,
    /** Letter spacing of the time (em) and of the date; [dateUpper]: the date in capitals (Pure black). */
    val clockTracking: Float = 0f,
    val dateTracking: Float = 0f,
    val dateUpper: Boolean = false,
    /** The weekday in the date is drawn in [Typography.bold] (Paper). */
    val dateWeekdayBold: Boolean = false,
    /** The time's separator (colon) in the accent (Pure black, Wallpaper tint; the Big layout always does). */
    val colonAccent: Boolean = false,
    /** A short bar in [Palette.homeText] under the date in the Standard and Big layouts (Paper). */
    val dateBar: Boolean = false,
    /** Glass: a translucent plate behind each favorite row, the strip and the dot button; null = none. */
    val plate: Plate? = null,
    /** The dot button's mark: an accent ring inside the disc's edge (Pure black), a small accent dot (Daylight), a soft glow (Night). */
    val dotMark: DotMark = DotMark.NONE,
    /** A light halo under dark text over the wallpaper (light themes): radius in dp of the label shadow; 0 = the usual shadow. */
    val haloDp: Float = 0f,
    /** How the weather symbols' light artwork is drawn: as it is, shaded (Daylight) or in ink (Paper; LIGHT_INK in its dark variant). */
    val symbols: SymbolTone = SymbolTone.ARTWORK,
    /** Task 016: what the panels, the dot button, the sheets and the flip clock are made of; null in the older themes. */
    val materials: Materials? = null,
    /** Task 016 A2: the strip's star; null = as the letters, and in the accent while it is the highlighted item. */
    val star: Int? = null,
    /** The highlighted letter of the strip at rest, where 4.5:1 is needed (the accent as text); null = [markAccent]. */
    val stripAtRest: Int? = null,
    /** The colon of the Big clock; null = [markAccent]. */
    val colon: Int? = null,
    /** How much larger the text of a preview line is (sp). */
    val previewExtraSp: Float = 0f,
)

enum class SymbolTone { ARTWORK, SHADED, INK, LIGHT_INK }

/** SYMBOL: no mark on the button, and the previews draw its symbol's color (task 024 F4). */
enum class DotMark { NONE, ACCENT_DOT, GLOW, SYMBOL }

/**
 * Task 008 A7: Glass plates. An app cannot blur the wallpaper behind part of its window, so plates are always the solid,
 * see-through fallback of 11 §B1: [fill] keeps white text at 4.5:1 over any wallpaper (checked by ThemeContrastTest).
 */
data class Plate(
    val fill: Int,
    val edge: Int,
    val highlight: Int,
    val shadow: Int,
    val radiusDp: Float,
    val gapDp: Float,
)

/** The accent of marks on Home ([Look.homeMark], else [Palette.homeAccent]). */
val Theme.markAccent: Int get() = look.homeMark ?: colors.homeAccent

/** The separator of the time where a layout or theme draws it in a color of its own (008 B; 016 B1: Glass's text color). */
val Theme.colonColor: Int get() = look.colon ?: markAccent
