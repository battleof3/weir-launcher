package dev.cleanroom.launcher.theme

/**
 * Task 007 B1: the launcher's look as one set of named values. Every surface reads its colours, fonts, corner radii and
 * effects from the current [Theme] (see [ThemeManager] and docs/THEMES.md); nothing outside this package hard-codes them
 * (checked by `NoHardcodedLookTest`).
 *
 * A [Theme] is fully resolved: the light/dark variant and the wallpaper colours have already been applied by its [ThemeSpec].
 * All colours are ARGB ints. Sizes are dp/sp at size factor 1 (the size step, task 004 B6, still multiplies them where
 * the surface scaled them before).
 */
data class Theme(
    /** The [ThemeSpec.id] it was resolved from. */
    val id: String,
    /**
     * The theme's **dark value** (task 010 B): whether the variant now shown has a dark style (light text on dark surfaces).
     * Drives the status/navigation bar icon colour on opaque screens, and the night flag of the configuration icon packs'
     * resources are loaded in (010 C2). Each built-in theme's value is listed in docs/THEMES.md.
     */
    val dark: Boolean,
    val colors: Palette,
    val type: Typography,
    val shapes: Shapes,
    val effects: Effects,
)

/** Colours. Names say where a colour is used; docs/THEMES.md lists each one with the surfaces that read it. */
data class Palette(
    // ---- screens and surfaces (opaque screens: settings, picker, reorder; sheets: options, agenda, dot menu, dialogs)
    /** Full screens: settings, the action picker, the favourites reorder screen. */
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
    /** Links (weather credit, licence links). */
    val link: Int,
    val divider: Int,

    // ---- over the wallpaper (Home rows, clock, date, weather, agenda lines, strip)
    val homeText: Int,
    val homeTextSecondary: Int,
    /** Shadow under text drawn over the wallpaper. */
    val homeShadow: Int,
    /** Colour of the legibility veil behind the top area and favourites (its strength still follows the wallpaper). */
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
    /** Switches, check boxes and sliders; null = the platform's own control colours (Default keeps those, as before). */
    val switchThumbOn: Int?,
    val switchTrackOn: Int?,
    val switchThumbOff: Int?,
    val switchTrackOff: Int?,

    /** Shadow under the favourites' labels (row labels, hint) over the wallpaper. */
    val homeShadowLabel: Int,
    /** Accent over the wallpaper and the dark scrims (list, search results, reorder, strip highlight, row sublines); [accent] is for surfaces. */
    val homeAccent: Int,
    /** Shadow under the clock, date, weather and agenda lines. */
    val homeShadowClock: Int,
    /** Title line of a notification preview under a favourite. */
    val homePreviewTitle: Int,
    /** Text line of a notification preview under a favourite. */
    val homePreview: Int,
    /** Placeholder disc of a favourite's icon while it loads, and the pressed row highlight. */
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
)

/** A font: a platform family name ("sans-serif-medium", "serif", "monospace") or a bundled font resource, and a weight. */
data class FontSpec(
    val family: String,
    /** 100-900; 400 = the family's own weight. Applied on Android 9+ (older versions use the family as named). */
    val weight: Int = 400,
    val italic: Boolean = false,
    /** A font bundled with the app (res/font), 0 = none. Task 007 B5: none are bundled yet; fonts are never downloaded. */
    val bundledRes: Int = 0,
)

/** Fonts and text sizes (sp at size factor 1; surfaces multiply by the size step where they did before). */
data class Typography(
    /** The time on Home. */
    val clock: FontSpec,
    /** Date, weather number, emphasised text. */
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
    /** Row labels in lists (app list, favourites, settings rows). */
    val rowSp: Float,
    /** Secondary lines and values. */
    val secondarySp: Float,
    /** Notes, section headers, captions. */
    val captionSp: Float,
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
    /** Small marks: the sheet's drag handle, agenda colour bars, skeleton bars. */
    val smallDp: Float,
    /** Artwork of the media card. */
    val artDp: Float,
    /** Home hint card and the dot button's messages. */
    val hintDp: Float,
    /** The media card (at its normal height; it scales with the card). */
    val mediaDp: Float,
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

/** Wallpaper colours as the platform reports them (WallpaperColors), nothing more: no image is read. */
data class WallpaperTones(val primary: Int, val secondary: Int?, val tertiary: Int?, val darkHints: Boolean)

/**
 * A built-in theme: resolves to a [Theme] for the system's light/dark mode and the wallpaper's colours (task 007 B4).
 * [usesWallpaper]: the manager listens to wallpaper colour changes only for themes that need them.
 */
class ThemeSpec(
    val id: String,
    /** String resource of the theme's name in settings. */
    val nameRes: Int,
    /** Offered only in debug builds (the test theme, 007 B3). */
    val debugOnly: Boolean,
    val followsDarkMode: Boolean,
    val usesWallpaper: Boolean,
    val resolve: (dark: Boolean, wallpaper: WallpaperTones?) -> Theme,
)
