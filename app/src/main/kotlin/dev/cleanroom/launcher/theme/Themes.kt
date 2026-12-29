package dev.cleanroom.launcher.theme

import dev.cleanroom.launcher.R

/**
 * The built-in themes (task 007 B3). [DEFAULT] is the launcher's look as it was before the theme engine (build 6dfef8b):
 * one dark style in both system modes, no wallpaper colors. Debug builds also have a test theme ([TestThemes], in the debug
 * source set) that differs in every value, so anything that does not follow the theme stands out.
 *
 * How to add a theme: docs/THEMES.md.
 */
object Themes {
    const val DEFAULT_ID = "default"
    /** Default's dot button plate, which Pure black's is too (task 024 F4). */
    const val DEFAULT_DOT_DISC = 0xEB262B33.toInt()
    const val TEST_ID = "test"

    // ------------------------------------------------------------------ Default: today's look

    private val defaultPalette = Palette(
        background = 0xFF1F2328.toInt(),
        sheet = 0xFF1F2328.toInt(),
        sheetSolid = 0xFF1F2328.toInt(),
        surface = 0xFF262B32.toInt(),
        card = 0xF2262B32.toInt(),
        hintCard = 0xE6262B32.toInt(),
        field = 0xFF2C3238.toInt(),
        iconPlaceholder = 0xFF1F2D3D.toInt(),
        textPrimary = 0xFFFFFFFF.toInt(),
        textSecondary = 0xB3FFFFFF.toInt(),
        textDisabled = 0x73FFFFFF,
        accent = 0xFF5CD6C0.toInt(),
        onAccent = 0xFF10151A.toInt(),
        link = 0xFF8AB4F8.toInt(),
        divider = 0x1FFFFFFF,
        homeText = 0xFFFFFFFF.toInt(),
        homeTextSecondary = 0xB3FFFFFF.toInt(),
        homeShadow = 0xCC000000.toInt(),
        homeVeil = 0xFF000000.toInt(),
        stripText = 0x99FFFFFF.toInt(),
        scrimList = 0x99000000.toInt(),
        scrimPanel = 0xCC000000.toInt(),
        scrimSheet = 0x80000000.toInt(),
        ripple = 0x33FFFFFF,
        rippleSubtle = 0x24FFFFFF,
        rippleStrong = 0x44FFFFFF,
        handle = 0x55FFFFFF,
        switchThumbOn = null, switchTrackOn = null, switchThumbOff = null, switchTrackOff = null,
        homeShadowLabel = 0xFF000000.toInt(),
        homeAccent = 0xFF5CD6C0.toInt(),
        homeShadowClock = 0xE6000000.toInt(),
        homePreviewTitle = 0xF2FFFFFF.toInt(),
        homePreview = 0xCCFFFFFF.toInt(),
        homePlaceholder = 0x33FFFFFF,
        indicatorFill = 0xB3101820.toInt(),
        indicatorRing = 0xCCFFFFFF.toInt(),
        indicatorStroke = 0xE6FFFFFF.toInt(),
        stripTextActive = 0xFFFFFFFF.toInt(),
        bubbleText = 0xFF000000.toInt(),
        bubbleShadow = 0x66000000,
        scrimAgenda = 0x99000000.toInt(),
        scrimNotifications = 0x55000000,
        textHint = 0x99FFFFFF.toInt(),
        textBody = 0xD9FFFFFF.toInt(),
        pickerBackground = 0xFF121519.toInt(),
        tile = 0x14FFFFFF,
        tileSelected = 0x33FFFFFF,
        dotHalo = 0xFF2F8BFF.toInt(),
        buttonFill = null,
        iconColor = 0xFFFFFFFF.toInt(), // = homeText
        dotDisc = DEFAULT_DOT_DISC,
        dotRing = 0x40FFFFFF,
        dotSymbol = 0xFFFFFFFF.toInt(),
    )

    private val defaultType = Typography(
        clock = FontSpec("sans-serif-medium"),
        medium = FontSpec("sans-serif-medium"),
        body = FontSpec("sans-serif"),
        bold = FontSpec("sans-serif", weight = 700),
        light = FontSpec("sans-serif-light"),
        clockSp = 76f, dateSp = 19f, weatherSp = 30f,
        titleSp = 28f, rowSp = 17f, secondarySp = 14f, captionSp = 13f,
        clockText = FontSpec("sans-serif-light"),
    )

    private val defaultShapes = Shapes(
        sheetDp = 20f, cardDp = 20f, buttonDp = 20f, fieldDp = 28f, smallDp = 2f, artDp = 8f,
        hintDp = 16f, tipDp = 12f, pickerFieldDp = 24f, barDp = 6f,
        dot = DotShapeKind.CIRCLE,
    )

    private val defaultTheme = Theme(DEFAULT_ID, true, defaultPalette, defaultType, defaultShapes,
        Effects(translucent = false, blurDp = 0f, elevationDp = 8f))

    val DEFAULT = ThemeSpec(DEFAULT_ID, R.string.theme_default, debugOnly = false, defaultMode = LightDark.DARK, usesWallpaper = false,
        resolve = { dark, _ -> if (dark) defaultTheme else ThemeLooks.defaultLight(defaultType, defaultShapes, defaultTheme.effects) })

    // ------------------------------------------------------------------ Task 008's six themes: agreed basics (shared with task 010)

    const val DAYLIGHT_ID = "daylight"
    const val NIGHT_ID = "night"
    const val PURE_BLACK_ID = "pure_black"
    const val WALLPAPER_TINT_ID = "wallpaper_tint"
    const val PAPER_ID = "paper"
    /** 008 A7's Glass, named Frosted glass since task 016 A1. Its stored id stays, so every choice made for it does too. */
    const val FROSTED_GLASS_ID = "glass"

    // Task 016: the owner's five.
    const val GLASS_ID = "clear_glass"
    const val AERO_ID = "aero"
    const val SKEUOMORPHIC_ID = "skeuomorphic"
    const val HIVE_ID = "hive"
    const val CAT_CAFE_ID = "cat_cafe"

    /**
     * The values tasks 008 and 010 agreed on before either was built: each theme's dark value (010 B) and its icon color
     * (010 C4, = the theme's text over the wallpaper, 008 A2 to A7), of the variant each had before task 014. Wallpaper tint's icon color is its light text tint, worked out from the wallpaper's hue
     * ([wallpaperTintText]); the teal fallback hue's value is given here. Task 008's theme functions must use these.
     */
    class Basics(val id: String, val dark: Boolean, val iconColor: Int)

    val BASICS: Map<String, Basics> = listOf(
        Basics(DAYLIGHT_ID, dark = false, iconColor = 0xFF1D2330.toInt()),
        Basics(NIGHT_ID, dark = true, iconColor = 0xFFF1E7DA.toInt()),
        Basics(PURE_BLACK_ID, dark = true, iconColor = 0xFFDEDEDE.toInt()),
        Basics(WALLPAPER_TINT_ID, dark = true, iconColor = 0xFFE1F4F3.toInt()), // teal fallback (hue 178); else wallpaperTintText(hue)
        Basics(PAPER_ID, dark = false, iconColor = 0xFF141414.toInt()),
        Basics(FROSTED_GLASS_ID, dark = true, iconColor = 0xFFFFFFFF.toInt()),
    ).associateBy { it.id }

    /** Wallpaper tint's text (and icon color): a very light tint of [hue] (degrees). Task 008 may refine the tone. */
    fun wallpaperTintText(hue: Float): Int = Contrast.hsl(hue, 0.45f, 0.92f)

    // Task 008: the six themes. They live in an object of their own, so a start with Default loads none of them (T17).
    val DAYLIGHT get() = MoreThemes.DAYLIGHT
    val NIGHT get() = MoreThemes.NIGHT
    val PURE_BLACK get() = MoreThemes.PURE_BLACK
    val WALLPAPER_TINT get() = MoreThemes.WALLPAPER_TINT
    val PAPER get() = MoreThemes.PAPER
    val FROSTED_GLASS get() = MoreThemes.FROSTED_GLASS
    val GLASS get() = MoreThemes.GLASS
    val AERO get() = MoreThemes.AERO
    val SKEUOMORPHIC get() = MoreThemes.SKEUOMORPHIC
    val HIVE get() = MoreThemes.HIVE
    val CAT_CAFE get() = MoreThemes.CAT_CAFE

    /** Every built-in theme (also the debug-only ones; [offered] filters by build type). */
    val ALL: List<ThemeSpec> get() = listOf(DEFAULT, DAYLIGHT, NIGHT, PURE_BLACK, WALLPAPER_TINT, PAPER, FROSTED_GLASS, GLASS, AERO, SKEUOMORPHIC, HIVE, CAT_CAFE) + TestThemes.ALL

    /** The themes settings offers in this build (release: all but the test theme). */
    fun offered(debug: Boolean) = ALL.filter { debug || !it.debugOnly }

    /** The spec for a stored id; unknown ids and debug-only themes in a release build fall back to Default. */
    fun byId(id: String?, debug: Boolean): ThemeSpec = if (id == DEFAULT_ID) DEFAULT else offered(debug).firstOrNull { it.id == id } ?: DEFAULT

    /** Default's resolved look, usable before anything is read (the first frames). */
    val defaultResolved: Theme get() = defaultTheme
}

/** Every theme but Default (see [Themes]); loaded when one of them is chosen or the theme setting is opened. */
internal object MoreThemes {
    // Task 008: the six themes (ThemesNew.kt), task 014: each in two variants.
    val DAYLIGHT = ThemeSpec(Themes.DAYLIGHT_ID, R.string.theme_daylight, false, LightDark.LIGHT, false,
        { _, _ -> ThemeLooks.daylight(null) }, AccentRule.FOLLOWS, only = false) { _, a -> ThemeLooks.daylight(a) }
    val NIGHT = ThemeSpec(Themes.NIGHT_ID, R.string.theme_night, false, LightDark.DARK, false,
        { _, _ -> ThemeLooks.night(null) }, AccentRule.FOLLOWS, only = true) { _, a -> ThemeLooks.night(a) }
    private fun black(dark: Boolean, a: Int?) = if (dark) ThemeLooks.pureBlack(a) else ThemeLooks.pureWhite(a)
    val PURE_BLACK = ThemeSpec(Themes.PURE_BLACK_ID, R.string.theme_pure_black, false, LightDark.DARK, false,
        { d, _ -> black(d, null) }, AccentRule.FOLLOWS) { d, a -> black(d, a) }
    val WALLPAPER_TINT = ThemeSpec(Themes.WALLPAPER_TINT_ID, R.string.theme_wallpaper_tint, false, LightDark.DARK, true,
        { d, wp -> ThemeLooks.wallpaperTint(wp, d) }, AccentRule.IGNORES)
    val PAPER = ThemeSpec(Themes.PAPER_ID, R.string.theme_paper, false, LightDark.LIGHT, false,
        { d, _ -> ThemeLooks.paper(d) }, AccentRule.IGNORES)
    private fun frosted(dark: Boolean, a: Int?) = if (dark) ThemeLooks.glass(a) else ThemeLooks.glassLight(a)
    val FROSTED_GLASS = ThemeSpec(Themes.FROSTED_GLASS_ID, R.string.theme_frosted_glass, false, LightDark.DARK, false,
        { d, _ -> frosted(d, null) }, AccentRule.FOLLOWS) { d, a -> frosted(d, a) }

    // Task 016: the variant the owner drew is the default (A2).
    private fun five(id: String, name: Int, mode: LightDark, look: (Boolean, Int?) -> Theme) =
        ThemeSpec(id, name, false, mode, false, { d, _ -> look(d, null) }, AccentRule.FOLLOWS) { d, a -> look(d, a) }
    val GLASS = five(Themes.GLASS_ID, R.string.theme_glass, LightDark.DARK, FiveLooks::glass)
    val AERO = five(Themes.AERO_ID, R.string.theme_aero, LightDark.DARK, FiveLooks::aero)
    val SKEUOMORPHIC = five(Themes.SKEUOMORPHIC_ID, R.string.theme_skeuomorphic, LightDark.DARK, FiveLooks::skeuomorphic)
    val HIVE = five(Themes.HIVE_ID, R.string.theme_hive, LightDark.DARK, FiveLooks::hive)
    val CAT_CAFE = five(Themes.CAT_CAFE_ID, R.string.theme_cat_cafe, LightDark.LIGHT, FiveLooks::catCafe)
}
