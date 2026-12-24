package dev.cleanroom.launcher.theme

import dev.cleanroom.launcher.R

/**
 * The built-in themes (task 007 B3). [DEFAULT] is the launcher's look as it was before the theme engine (build 6dfef8b):
 * one dark style in both system modes, no wallpaper colours. [TEST] (debug builds only) differs in every value and uses
 * both the light/dark variants and the wallpaper colours, so anything that does not follow the theme stands out.
 *
 * How to add a theme: docs/THEMES.md.
 */
object Themes {
    const val DEFAULT_ID = "default"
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
        dotDisc = 0xEB262B33.toInt(),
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
    )

    private val defaultShapes = Shapes(
        sheetDp = 20f, cardDp = 20f, buttonDp = 20f, fieldDp = 28f, smallDp = 2f, artDp = 8f,
        hintDp = 16f, mediaDp = 18f, tipDp = 12f, pickerFieldDp = 24f, barDp = 6f,
        dot = DotShapeKind.CIRCLE,
    )

    private val defaultTheme = Theme(DEFAULT_ID, true, defaultPalette, defaultType, defaultShapes,
        Effects(translucent = false, blurDp = 0f, elevationDp = 8f))

    val DEFAULT = ThemeSpec(DEFAULT_ID, R.string.theme_default, debugOnly = false, defaultMode = LightDark.DARK, usesWallpaper = false,
        resolve = { dark, _ -> if (dark) defaultTheme else ThemeLooks.defaultLight(defaultType, defaultShapes, defaultTheme.effects) })

    // ------------------------------------------------------------------ Test theme (debug builds): different in every value

    internal fun testTheme(dark: Boolean, wp: WallpaperTones?): Theme {
        val base = if (dark) Palette(
            background = 0xFF1B1030.toInt(),
            sheet = 0xF22A1A47.toInt(), // QA r19 p2: 95 %, so Home content behind a sheet never shows through its text
            sheetSolid = 0xFF2A1A47.toInt(),
            surface = 0xFF38245E.toInt(),
            card = 0xE62A1A47.toInt(),
            hintCard = 0xD938245E.toInt(),
            field = 0xFF432B6E.toInt(),
            iconPlaceholder = 0xFF5A3D8A.toInt(),
            textPrimary = 0xFFFFF0C8.toInt(),
            textSecondary = 0xD9FFE2A0.toInt(),
            textDisabled = 0x80FFF0C8.toInt(),
            accent = 0xFFFFB86B.toInt(),
            onAccent = 0xFF2A1A47.toInt(),
            link = 0xFF9AD0FF.toInt(),
            divider = 0x40FFB86B,
            homeText = 0xFFFFF0C8.toInt(),
            homeTextSecondary = 0xE6FFE2A0.toInt(),
            homeShadow = 0xE62A0A40.toInt(),
            homeVeil = 0xFF2A0A40.toInt(),
            stripText = 0xCCFFE2A0.toInt(),
            scrimList = 0xB32A0A40.toInt(),
            scrimPanel = 0xD92A0A40.toInt(),
            scrimSheet = 0x992A0A40.toInt(),
            ripple = 0x55FFB86B,
            rippleSubtle = 0x33FFB86B,
            rippleStrong = 0x77FFB86B,
            handle = 0x99FFB86B.toInt(),
            switchThumbOn = 0xFFFFB86B.toInt(), switchTrackOn = 0x99FFB86B.toInt(),
            switchThumbOff = 0xFFB9A6D9.toInt(), switchTrackOff = 0x66B9A6D9,
            homeShadowLabel = 0xF22A0A40.toInt(),
            homeAccent = 0xFFFFB86B.toInt(),
            homeShadowClock = 0xF22A0A40.toInt(),
            homePreviewTitle = 0xFFFFF0C8.toInt(),
            homePreview = 0xE6FFE2A0.toInt(),
            homePlaceholder = 0x55FFB86B,
            indicatorFill = 0xD92A1A47.toInt(),
            indicatorRing = 0xFFFFB86B.toInt(),
            indicatorStroke = 0xFFFFF0C8.toInt(),
            stripTextActive = 0xFFFFB86B.toInt(),
            bubbleText = 0xFF2A1A47.toInt(),
            bubbleShadow = 0x992A0A40.toInt(),
            scrimAgenda = 0xB32A0A40.toInt(),
            scrimNotifications = 0x802A0A40.toInt(),
            textHint = 0x99FFE2A0.toInt(),
            textBody = 0xEBFFF0C8.toInt(),
            pickerBackground = 0xFF2A0A40.toInt(),
            tile = 0x33B9A6D9,
            tileSelected = 0x66FFB86B,
            dotHalo = 0xFFFF5C9A.toInt(),
            buttonFill = 0xFF5A3D8A.toInt(),
            iconColor = 0xFFFFB86B.toInt(), // 010 C4: clearly unlike Default's white
            dotDisc = 0xE6FFB86B.toInt(),
            dotRing = 0xFF2A1A47.toInt(),
            dotSymbol = 0xFF2A1A47.toInt(),
        ) else Palette(
            background = 0xFFF6EFE2.toInt(),
            sheet = 0xF2FFF8EC.toInt(),
            sheetSolid = 0xFFFFF8EC.toInt(),
            surface = 0xFFEDE1CC.toInt(),
            card = 0xF0FFF8EC.toInt(),
            hintCard = 0xF2EDE1CC.toInt(),
            field = 0xFFE5D7BE.toInt(),
            iconPlaceholder = 0xFFD9C7A6.toInt(),
            textPrimary = 0xFF2A1E12.toInt(),
            textSecondary = 0xE6553A1E.toInt(),
            textDisabled = 0x802A1E12.toInt(),
            accent = 0xFF9C3D00.toInt(),
            onAccent = 0xFFFFF8EC.toInt(),
            link = 0xFF1E4FB8.toInt(),
            divider = 0x402A1E12,
            homeText = 0xFFFFF3D6.toInt(),
            homeTextSecondary = 0xE6FFE7B8.toInt(),
            homeShadow = 0xF03B1F00.toInt(),
            homeVeil = 0xFF3B1F00.toInt(),
            stripText = 0xE6FFE7B8.toInt(),
            scrimList = 0xB33B1F00.toInt(),
            scrimPanel = 0xD93B1F00.toInt(),
            scrimSheet = 0x803B1F00.toInt(),
            ripple = 0x449C3D00,
            rippleSubtle = 0x2A9C3D00,
            rippleStrong = 0x669C3D00,
            handle = 0x999C3D00.toInt(),
            switchThumbOn = 0xFF9C3D00.toInt(), switchTrackOn = 0x889C3D00.toInt(),
            switchThumbOff = 0xFF8A7A66.toInt(), switchTrackOff = 0x668A7A66,
            homeShadowLabel = 0xF03B1F00.toInt(),
            homeAccent = 0xFFFFC27A.toInt(),
            homeShadowClock = 0xF03B1F00.toInt(),
            homePreviewTitle = 0xFFFFF3D6.toInt(),
            homePreview = 0xE6FFE7B8.toInt(),
            homePlaceholder = 0x559C3D00,
            indicatorFill = 0xD9FFF8EC.toInt(),
            indicatorRing = 0xFF9C3D00.toInt(),
            indicatorStroke = 0xFF9C3D00.toInt(),
            stripTextActive = 0xFFFFFFFF.toInt(),
            bubbleText = 0xFF2A1E12.toInt(),
            bubbleShadow = 0x993B1F00.toInt(),
            scrimAgenda = 0xB33B1F00.toInt(),
            scrimNotifications = 0x803B1F00.toInt(),
            textHint = 0x99553A1E.toInt(),
            textBody = 0xF02A1E12.toInt(),
            pickerBackground = 0xFFEFE4CF.toInt(),
            tile = 0x338A7A66,
            tileSelected = 0x669C3D00,
            dotHalo = 0xFFD81B60.toInt(),
            buttonFill = 0xFFE0CFAE.toInt(),
            iconColor = 0xFFFFC27A.toInt(), // 010 C4: clearly unlike Default's white (light variant: Home stays on a dark veil)
            dotDisc = 0xF0FFF8EC.toInt(),
            dotRing = 0xFF9C3D00.toInt(),
            dotSymbol = 0xFF9C3D00.toInt(),
        )
        // Task 007 B4: wallpaper colours tint the accent and the veil; the accent is moved until it reads on the sheet.
        val grounds = listOf(base.background, base.sheet, base.sheetSolid, base.surface, base.card, base.hintCard, base.field).flatMap { Legibility.over(it, Legibility.WALLPAPERS) }.distinct()
        val p = if (wp == null) base.copy(accent = Legibility.fit("accent on surfaces", base.accent, grounds)) else {
            val accent = Legibility.fit("accent on surfaces", wp.primary, grounds)
            val veil = Contrast.blend(Contrast.withAlpha(wp.secondary ?: wp.primary, 0xFF), base.homeVeil, 0.8f)
            // QA r16: the accent used on Home (strip highlight, row sublines, dot fill) stayed the preset orange; it follows the
            // wallpaper too, lightened and moved until it reads on the veil and on black.
            val home = listOf(veil, Contrast.OPAQUE_BLACK)
            val homeAccent = Legibility.fit("accent on Home and in lists", Contrast.blend(Contrast.withAlpha(wp.primary, 0xFF), Contrast.OPAQUE_WHITE, 0.35f), home)
            val soft = Legibility.fit("strip letters", Contrast.blend(homeAccent, Contrast.OPAQUE_WHITE, 0.45f), home)
            val disc = if (dark) homeAccent else base.dotDisc
            base.copy(
                accent = accent,
                homeAccent = homeAccent,
                // QA r17: the strip letters, the highlighted letter, the row sublines and the dot button's fill stayed orange too.
                stripText = Contrast.withAlpha(soft, 0xCC),
                stripTextActive = if (dark) homeAccent else base.stripTextActive,
                homePreview = Contrast.withAlpha(soft, 0xE6),
                homePlaceholder = Contrast.withAlpha(homeAccent, 0x55),
                dotDisc = disc,
                dotSymbol = if (dark) Legibility.fit("dot button symbol", base.dotSymbol, Legibility.over(disc, Legibility.WALLPAPERS)) else base.dotSymbol,
                homeVeil = veil,
                dotRing = accent,
            )
        }
        return Theme(TEST_ID, dark, p,
            Typography(
                clock = FontSpec("serif", weight = 700),
                medium = FontSpec("serif", weight = 600),
                body = FontSpec("serif"),
                bold = FontSpec("serif", weight = 800),
                light = FontSpec("serif", weight = 300),
                clockSp = 64f, dateSp = 21f, weatherSp = 26f,
                titleSp = 30f, rowSp = 18f, secondarySp = 15f, captionSp = 14f,
            ),
            Shapes(sheetDp = 36f, cardDp = 6f, buttonDp = 6f, fieldDp = 6f, smallDp = 0f, artDp = 20f,
                hintDp = 4f, mediaDp = 4f, tipDp = 0f, pickerFieldDp = 4f, barDp = 0f,
                dot = DotShapeKind.ROUNDED_SQUARE, dotCornerFraction = 0.22f),
            Effects(translucent = true, blurDp = 24f, elevationDp = 14f),
        )
    }

    val TEST get() = MoreThemes.TEST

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
    val ALL: List<ThemeSpec> get() = listOf(DEFAULT, DAYLIGHT, NIGHT, PURE_BLACK, WALLPAPER_TINT, PAPER, FROSTED_GLASS, GLASS, AERO, SKEUOMORPHIC, HIVE, CAT_CAFE, TEST)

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
    val TEST = ThemeSpec(Themes.TEST_ID, R.string.theme_test, true, LightDark.SYSTEM, true, Themes::testTheme)
}
