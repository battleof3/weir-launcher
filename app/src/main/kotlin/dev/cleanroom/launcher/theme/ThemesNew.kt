package dev.cleanroom.launcher.theme

import kotlin.math.max
import kotlin.math.min

/**
 * Task 008 A: the owner's six looks. Each function returns a full [Theme]; values the task gives are the owner's starting
 * points (changes for contrast are listed in docs/DECISIONS.md), the rest are derived in the theme's spirit by [assemble].
 *
 * Task 014 A: every theme has a light and a dark variant (Daylight and Night are each other's); the second variants are made
 * by the functions ending in the variant's name. Which one shows is decided by [Variants]. Wallpaper tint takes its hue from
 * the wallpaper colors; the other five ignore them. Daylight, Night, Pure black, Frosted glass and the five themes of task 016 take a chosen accent ([Accents]);
 * Paper and Wallpaper tint ignore it (A8).
 */
object ThemeLooks {
    // ------------------------------------------------------------------ fonts (task 008 A1, docs/CREDITS.md)

    /** Inter, bundled as one subset variable font (weights 200-700 only) under assets/fonts (SIL OFL 1.1). */
    private const val INTER = "fonts/inter_var.ttf"
    internal fun inter(w: Int) = FontSpec("sans-serif", weight = w, asset = INTER)
    /** DM Sans (Wallpaper tint), one subset variable font (weights 300-700 only), SIL OFL 1.1. */
    private fun dmSans(w: Int) = FontSpec("sans-serif", weight = w, asset = "fonts/dm_sans_var.ttf")
    /** Atkinson Hyperlegible (Paper) has two weights, one file each: Regular (400) and Bold (700), SIL OFL 1.1. */
    private fun atkinson(w: Int) = FontSpec("sans-serif", weight = w,
        asset = if (w >= 600) "fonts/atkinson_bold.ttf" else "fonts/atkinson_regular.ttf", variable = false)

    /** The text and symbol color of Default's light variant. */
    private const val DEFAULT_LIGHT_TEXT = 0xFF1B1B1B.toInt()

    // ------------------------------------------------------------------ the shared derivation

    /** The few values that make a theme; [assemble] derives every other field of [Palette] from them. */
    internal class Keys(
        val id: String,
        val screen: Int, val sheet: Int, val sheetSolid: Int, val surface: Int, val card: Int, val hintCard: Int, val field: Int,
        val text: Int, val text2: Int, val accent: Int,
        val homeText: Int, val homeText2: Int, val strip: Int, val homeShadow: Int, val veil: Int,
        val scrimList: Int, val scrimPanel: Int, val scrimSheet: Int,
        val dotDisc: Int, val dotRing: Int, val dotSymbol: Int,
        val onAccent: Int? = null,
        val switchOff: Int? = null,
        val homePreviewTitle: Int? = null,
        val pickerBackground: Int? = null,
        /** The veil's strength (alpha) over a dark and over a light wallpaper, as in [Look]; -1 with a cover. */
        val veilOnDark: Int = -1, val veilOnLight: Int = -1,
        /** The theme's icon color where the variant is new (task 014); today's come from [Themes.BASICS]. */
        val iconColor: Int? = null,
        /**
         * Task 014 E2: in today's variants the theme's own accent is a fixed color. These are the values it was drawn with before
         * the legibility rule: on surfaces, and over the wallpaper. Null: worked out by the rule.
         */
        val fixed: Fixed? = null,
    )
    internal class Fixed(val accent: Int, val home: Int)

    /** Home behind its content (014 E1): the veil over a white and over a black wallpaper, each at the strength used there; or the cover. */
    internal fun home(k: Keys): List<Int> = if (k.veilOnDark < 0) listOf(k.scrimList) else listOf(
        Contrast.over(Contrast.withAlpha(k.veil, k.veilOnLight), Contrast.OPAQUE_WHITE),
        Contrast.over(Contrast.withAlpha(k.veil, k.veilOnDark), Contrast.OPAQUE_BLACK))

    /** The app list and search: their scrim straight over the wallpaper (Home's veil is not behind it). */
    internal fun list(k: Keys): List<Int> = Legibility.over(k.scrimList, Legibility.WALLPAPERS)

    /** Every surface the accent colors as text (see-through ones over a white and a black wallpaper, the strictest case). */
    private fun grounds(k: Keys) = listOf(k.screen, k.sheet, k.sheetSolid, k.surface, k.card, k.hintCard, k.field)
        .flatMap { Legibility.over(it, Legibility.WALLPAPERS) }.distinct()

    internal fun assemble(k: Keys): Palette {
        val dark = Contrast.luminance(k.screen) < 0.2
        val accent = k.fixed?.accent ?: Legibility.fit("accent on surfaces", k.accent, grounds(k))
        // Over the wallpaper the accent colors row sublines and the strip's highlighted letter.
        val homeAccent = k.fixed?.home ?: Legibility.fit("accent on Home and in lists", k.accent, home(k) + list(k))
        var onAccent = k.onAccent ?: if (Contrast.ratio(k.screen, accent) >= Contrast.ratio(k.text, accent)) Contrast.withAlpha(k.screen, 0xFF) else k.text
        if (k.fixed == null) {
            onAccent = Legibility.fit("text on the accent", onAccent, listOf(accent))
            Legibility.note("dot button mark", k.accent, homeAccent, Legibility.over(k.dotDisc, home(k)).filter { k.dotDisc != 0 }, Legibility.MARK)
        }
        fun a(c: Int, alpha: Int) = Contrast.withAlpha(c, alpha)
        return Palette(
            background = k.screen, sheet = k.sheet, sheetSolid = k.sheetSolid, surface = k.surface, card = k.card,
            hintCard = k.hintCard, field = k.field,
            iconPlaceholder = Contrast.blend(k.surface or OPAQUE, k.text, 0.12f),
            textPrimary = k.text, textSecondary = k.text2, textDisabled = a(k.text, 0x73),
            accent = accent, onAccent = onAccent, link = accent, divider = a(k.text, 0x24),
            homeText = k.homeText, homeTextSecondary = k.homeText2, homeShadow = k.homeShadow, homeVeil = k.veil,
            stripText = k.strip, scrimList = k.scrimList, scrimPanel = k.scrimPanel, scrimSheet = k.scrimSheet,
            ripple = a(k.text, 0x29), rippleSubtle = a(k.text, 0x1A), rippleStrong = a(k.text, 0x3D),
            handle = a(k.text, 0x59),
            switchThumbOn = accent, switchTrackOn = a(accent, 0x80),
            switchThumbOff = k.switchOff ?: Contrast.blend(k.text2, k.screen, 0.15f), switchTrackOff = a(k.text, 0x40),
            homeShadowLabel = k.homeShadow, homeAccent = homeAccent, homeShadowClock = k.homeShadow,
            homePreviewTitle = k.homePreviewTitle ?: k.homeText, homePreview = k.homeText2,
            homePlaceholder = a(k.homeText, 0x33),
            indicatorFill = a(k.sheetSolid, 0xD9), indicatorRing = a(k.homeText, 0xCC), indicatorStroke = k.homeText,
            stripTextActive = k.homeText, bubbleText = onAccent, bubbleShadow = a(Contrast.OPAQUE_BLACK, 0x55),
            scrimAgenda = k.scrimSheet, scrimNotifications = a(k.scrimSheet, 0x55),
            textHint = a(k.text2, 0xCC), textBody = k.text,
            pickerBackground = k.pickerBackground ?: k.screen,
            tile = a(k.text, 0x14), tileSelected = a(accent, 0x55),
            dotHalo = k.accent, buttonFill = Contrast.blend(k.surface or OPAQUE, k.text, if (dark) 0.10f else 0.06f),
            iconColor = k.iconColor ?: Themes.BASICS[k.id]?.iconColor ?: k.homeText,
            dotDisc = k.dotDisc, dotRing = k.dotRing, dotSymbol = k.dotSymbol,
        )
    }

    private const val OPAQUE = 0xFF shl 24

    // ------------------------------------------------------------------ A2 Daylight

    fun daylight(accentChoice: Int?): Theme {
        val text = 0xFF1D2330.toInt(); val text2 = 0xFF4A5161.toInt(); val white = 0xFFFFFFFF.toInt()
        val screen = 0xFFF4F6F9.toInt()
        val accent = accentChoice ?: 0xFF3A6EA5.toInt()
        val k = Keys(Themes.DAYLIGHT_ID,
            screen = screen, sheet = 0xF5FFFFFF.toInt(), sheetSolid = white, surface = white,
            card = 0xF2FFFFFF.toInt(), hintCard = 0xEBFFFFFF.toInt(), field = 0xFFECEFF3.toInt(),
            text = text, text2 = text2, accent = accent,
            homeText = text, homeText2 = text2, strip = 0xFF5F6676.toInt(),
            homeShadow = 0xE6FFFFFF.toInt(), veil = screen,
            scrimList = 0xE6F4F6F9.toInt(), scrimPanel = 0xEBF4F6F9.toInt(), scrimSheet = 0x661D2330,
            dotDisc = 0xF7FFFFFF.toInt(), dotRing = 0x291D2330, dotSymbol = text, onAccent = white,
            pickerBackground = 0xFFEEF1F5.toInt(), veilOnDark = 0xCC, veilOnLight = 0x73,
            fixed = if (accentChoice == null) Fixed(0xFF37699D.toInt(), 0xFF356496.toInt()) else null,
        )
        val p = assemble(k)
        return Theme(Themes.DAYLIGHT_ID, Themes.BASICS.getValue(Themes.DAYLIGHT_ID).dark, p,
            Typography(clock = inter(300), medium = inter(500), body = inter(400), bold = inter(700), light = inter(300),
                clockSp = 76f, dateSp = 19f, weatherSp = 30f, titleSp = 28f, rowSp = 17f, secondarySp = 14f, captionSp = 13f),
            Shapes(sheetDp = 26f, cardDp = 18f, buttonDp = 11f, fieldDp = 14f, smallDp = 3f, artDp = 11f, hintDp = 16f,
                tipDp = 11f, pickerFieldDp = 14f, barDp = 5f, dot = DotShapeKind.CIRCLE),
            Effects(translucent = true, blurDp = 16f, elevationDp = 12f),
            Look(veilOnDark = k.veilOnDark, veilOnLight = k.veilOnLight, edge = 0x241D2330, edgeDp = 0.5f, label = inter(500),
                clockTracking = -0.03f, dotMark = DotMark.ACCENT_DOT, haloDp = 6f, symbols = SymbolTone.SHADED),
            PlateColors.light(PlateKind.DISC, p.iconColor).copy(iconOther = Themes.BASICS.getValue(Themes.NIGHT_ID).iconColor),
        )
    }

    // ------------------------------------------------------------------ A3 Night

    fun night(accentChoice: Int?): Theme {
        val text = 0xFFF1E7DA.toInt(); val text2 = 0xFFC4B7A7.toInt()
        val screen = 0xFF16120E.toInt(); val sheet = 0xFF1F1A15.toInt()
        val accent = accentChoice ?: 0xFFE3A55A.toInt()
        val k = Keys(Themes.NIGHT_ID,
            screen = screen, sheet = 0xF21F1A15.toInt(), sheetSolid = sheet, surface = 0xFF2A231C.toInt(),
            card = 0xEB1F1A15.toInt(), hintCard = 0xE61F1A15.toInt(), field = 0xFF302820.toInt(),
            text = text, text2 = text2, accent = accent,
            homeText = text, homeText2 = text2, strip = 0xFFB3A595.toInt(),
            homeShadow = 0xCC0A0705.toInt(), veil = 0xFF0E0A07.toInt(),
            scrimList = 0xC70E0A07.toInt(), scrimPanel = 0xCC0E0A07.toInt(), scrimSheet = 0x8C0E0A07.toInt(),
            dotDisc = 0xEB1F1A15.toInt(), dotRing = 0x1AFFF4E6, dotSymbol = 0, // the mark is the accent (below)
            pickerBackground = 0xFF120E0B.toInt(), veilOnDark = 0x80, veilOnLight = 0xC8,
            fixed = if (accentChoice == null) Fixed(accent, accent) else null,
        )
        val base = assemble(k)
        val p = base.copy(dotSymbol = if (k.fixed != null) accent else Legibility.fit("dot button symbol", base.homeAccent, Legibility.over(k.dotDisc, home(k)), Legibility.MARK))
        return Theme(Themes.NIGHT_ID, Themes.BASICS.getValue(Themes.NIGHT_ID).dark, p,
            Typography(clock = inter(300), medium = inter(500), body = inter(400), bold = inter(600), light = inter(300),
                clockSp = 76f, dateSp = 19f, weatherSp = 30f, titleSp = 28f, rowSp = 17f, secondarySp = 14f, captionSp = 13f),
            Shapes(sheetDp = 26f, cardDp = 18f, buttonDp = 12f, fieldDp = 14f, smallDp = 3f, artDp = 12f, hintDp = 16f,
                tipDp = 12f, pickerFieldDp = 14f, barDp = 5f, dot = DotShapeKind.CIRCLE),
            Effects(translucent = true, blurDp = 16f, elevationDp = 0f),
            Look(veilOnDark = k.veilOnDark, veilOnLight = k.veilOnLight, edge = 0x1AFFF4E6, edgeDp = 1f, label = inter(400),
                previewTime = p.homeAccent, dotMark = DotMark.GLOW),
            PlateColors.dark(PlateKind.DISC).copy(iconOther = Themes.BASICS.getValue(Themes.DAYLIGHT_ID).iconColor),
        )
    }

    // ------------------------------------------------------------------ A4 Pure black

    fun pureBlack(accentChoice: Int?): Theme {
        val black = 0xFF000000.toInt(); val text = 0xFFDEDEDE.toInt(); val text2 = 0xFF9A9A9A.toInt()
        val edge = 0xFF2C2C2C.toInt()
        val accent = accentChoice ?: 0xFF4FD1A5.toInt()
        val k = Keys(Themes.PURE_BLACK_ID,
            screen = black, sheet = black, sheetSolid = black, surface = black, card = black, hintCard = black,
            field = 0xFF121212.toInt(),
            text = text, text2 = text2, accent = accent,
            homeText = text, homeText2 = text2, strip = 0xFF7A7A7A.toInt(),
            homeShadow = 0x99000000.toInt(), veil = black,
            scrimList = black, scrimPanel = 0xE6000000.toInt(), scrimSheet = 0xB3000000.toInt(),
            // Task 024 F4: the plate of Default's dot button, without its edge.
            dotDisc = Themes.DEFAULT_DOT_DISC, dotRing = 0, dotSymbol = 0xFFFFFFFF.toInt(), onAccent = black,
            switchOff = 0xFF8A8A8A.toInt(), fixed = if (accentChoice == null) Fixed(accent, accent) else null,
        )
        val p = assemble(k).copy(divider = edge)
        return Theme(Themes.PURE_BLACK_ID, Themes.BASICS.getValue(Themes.PURE_BLACK_ID).dark, p,
            Typography(clock = inter(200), medium = inter(500), body = inter(400), bold = inter(600), light = inter(200),
                clockSp = 76f, dateSp = 17f, weatherSp = 30f, titleSp = 28f, rowSp = 17f, secondarySp = 14f, captionSp = 13f),
            Shapes(sheetDp = 20f, cardDp = 14f, buttonDp = 10f, fieldDp = 12f, smallDp = 2f, artDp = 10f, hintDp = 12f,
                tipDp = 10f, pickerFieldDp = 12f, barDp = 4f, dot = DotShapeKind.CIRCLE),
            Effects(translucent = false, blurDp = 0f, elevationDp = 0f),
            Look(cover = black, edge = edge, edgeDp = HAIRLINE, previewTime = p.homeAccent, dateUpper = true, dateTracking = 0.14f,
                colonAccent = true, dotMark = DotMark.SYMBOL),
            PlateColors.dark(PlateKind.OUTLINE).copy(discFill = 0xFF1C1C1C.toInt(), iconOther = black),
        )
    }

    // ------------------------------------------------------------------ A5 Wallpaper tint

    /** Teal fallback (A5): no wallpaper colors, or a gray, white or black main color. */
    const val TEAL = 0xFF1F8C88.toInt()

    /** The hue (degrees) Wallpaper tint takes from the wallpaper's main color; teal when it has too little color. */
    fun tintHue(wp: WallpaperTones?): Float {
        val teal = hue(TEAL)
        val c = wp?.primary ?: return teal
        val (h, s, l) = hslOf(c)
        return if (s < 0.18f || l < 0.07f || l > 0.93f || s * (1 - kotlin.math.abs(2 * l - 1)) < 0.08f) teal else h
    }

    fun wallpaperTint(wp: WallpaperTones?, dark: Boolean = true): Theme {
        val h = tintHue(wp)
        fun t(s: Float, l: Float) = Contrast.hsl(h, s, l)
        val text: Int; val text2: Int; val strip: Int; val accent: Int; val k: Keys
        if (dark) {
            text = Themes.wallpaperTintText(h); text2 = t(0.32f, 0.80f); strip = t(0.28f, 0.76f)
            accent = Contrast.hsl(h + 215f, 0.85f, 0.66f)
            val sheet = t(0.30f, 0.12f); val veil = t(0.35f, 0.07f); val screen = t(0.30f, 0.09f)
            k = tintKeys(text, text2, strip, accent, Keys(Themes.WALLPAPER_TINT_ID,
                screen = screen, sheet = Contrast.withAlpha(sheet, 0xF2), sheetSolid = sheet, surface = t(0.28f, 0.16f),
                card = Contrast.withAlpha(sheet, 0xEB), hintCard = Contrast.withAlpha(sheet, 0xE6), field = t(0.26f, 0.19f),
                text = text, text2 = text2, accent = accent, homeText = text, homeText2 = text2, strip = strip,
                homeShadow = Contrast.withAlpha(t(0.4f, 0.04f), 0xCC), veil = veil,
                scrimList = Contrast.withAlpha(veil, 0xC7), scrimPanel = Contrast.withAlpha(veil, 0xCC), scrimSheet = Contrast.withAlpha(veil, 0x8C),
                dotDisc = 0, dotRing = 0, dotSymbol = text, onAccent = screen,
                pickerBackground = t(0.30f, 0.07f), veilOnDark = 0x59, veilOnLight = 0xBC))
        } else {
            // Task 014 A2: very light tones of the hue, a very dark shade of it as text, the accent at its place on the color wheel.
            text = t(0.45f, 0.11f); text2 = t(0.32f, 0.25f); strip = t(0.26f, 0.32f)
            accent = Contrast.hsl(h + 215f, 0.72f, 0.42f)
            val sheet = t(0.50f, 0.965f); val screen = t(0.45f, 0.95f)
            k = tintKeys(text, text2, strip, accent, Keys(Themes.WALLPAPER_TINT_ID,
                screen = screen, sheet = Contrast.withAlpha(sheet, 0xF5), sheetSolid = sheet, surface = t(0.60f, 0.98f),
                card = Contrast.withAlpha(sheet, 0xF2), hintCard = Contrast.withAlpha(sheet, 0xEB), field = t(0.36f, 0.90f),
                text = text, text2 = text2, accent = accent, homeText = text, homeText2 = text2, strip = strip,
                homeShadow = Contrast.withAlpha(t(0.5f, 0.97f), 0xE6), veil = screen,
                scrimList = Contrast.withAlpha(screen, 0xE6), scrimPanel = Contrast.withAlpha(screen, 0xEB), scrimSheet = Contrast.withAlpha(text, 0x66),
                dotDisc = 0, dotRing = 0, dotSymbol = text, onAccent = sheet,
                pickerBackground = t(0.42f, 0.935f), veilOnDark = 0xCC, veilOnLight = 0x80))
        }
        val base = assemble(k)
        val disc = Contrast.withAlpha(Contrast.blend(k.sheetSolid, base.homeAccent, if (dark) 0.22f else 0.14f), 0xEB)
        val symbol = Legibility.fit("dot button symbol", k.text, Legibility.over(disc, home(k)), Legibility.MARK)
        Legibility.note("dot button ring", base.homeAccent, base.homeAccent, Legibility.over(disc, home(k)), 1.0)
        val p = base.copy(dotDisc = disc, dotRing = base.homeAccent, dotSymbol = symbol, iconColor = k.iconColor!!)
        return Theme(Themes.WALLPAPER_TINT_ID, dark, p,
            Typography(clock = dmSans(500), medium = dmSans(500), body = dmSans(400), bold = dmSans(700), light = dmSans(300),
                clockSp = 84f, dateSp = 19f, weatherSp = 30f, titleSp = 28f, rowSp = 17f, secondarySp = 14f, captionSp = 13f),
            Shapes(sheetDp = 24f, cardDp = 16f, buttonDp = 11f, fieldDp = 14f, smallDp = 3f, artDp = 11f, hintDp = 14f,
                tipDp = 11f, pickerFieldDp = 14f, barDp = 5f, dot = DotShapeKind.CIRCLE),
            Effects(translucent = true, blurDp = 16f, elevationDp = 4f),
            Look(veilOnDark = k.veilOnDark, veilOnLight = k.veilOnLight, edge = Contrast.withAlpha(k.text, 0x1A), edgeDp = 1f, label = dmSans(500),
                previewTime = p.homeAccent, previewTimeBold = true, unreadRing = Contrast.withAlpha(k.veil, 0xFF), colonAccent = true,
                haloDp = if (dark) 0f else 6f, symbols = if (dark) SymbolTone.ARTWORK else SymbolTone.SHADED),
            if (dark) PlateColors.dark(PlateKind.DISC).copy(discFill = t(0.51f, 0.67f), discLine = t(0.52f, 0.12f), iconOther = t(0.45f, 0.11f))
                else PlateColors.light(PlateKind.DISC, p.iconColor).copy(discFill = t(0.45f, 0.32f), discEdge = 0, discLine = t(0.50f, 0.95f), iconOther = Themes.wallpaperTintText(h)),
        )
    }

    /** Task 014 E2: every color of Wallpaper tint is worked out from the hue, so every one is checked: [k] with its texts moved where needed. */
    private fun tintKeys(text: Int, text2: Int, strip: Int, accent: Int, k: Keys): Keys {
        val surfaces = grounds(k); val home = home(k) + list(k)
        val main = Legibility.fit("text on surfaces", text, surfaces); val second = Legibility.fit("secondary text on surfaces", text2, surfaces)
        val homeMain = Legibility.fit("text on Home and in lists", text, home); val homeSecond = Legibility.fit("secondary text on Home and in lists", text2, home)
        val letters = Legibility.fit("strip letters", strip, home)
        val icon = Legibility.fit("icon color", text, home, Legibility.MARK)
        return Keys(k.id, k.screen, k.sheet, k.sheetSolid, k.surface, k.card, k.hintCard, k.field, main, second, accent,
            homeMain, homeSecond, letters, k.homeShadow, k.veil, k.scrimList, k.scrimPanel, k.scrimSheet, k.dotDisc, k.dotRing, main,
            onAccent = k.onAccent, pickerBackground = k.pickerBackground, veilOnDark = k.veilOnDark, veilOnLight = k.veilOnLight, iconColor = icon)
    }

    // ------------------------------------------------------------------ A6 Paper

    /** [dark] (task 014 A2): the inversion, off-white ink on near-black paper. */
    fun paper(dark: Boolean = false): Theme {
        val paper = if (dark) 0xFF141311.toInt() else 0xFFF3F0E7.toInt(); val ink = if (dark) 0xFFF3F0E7.toInt() else 0xFF141414.toInt()
        val ink2 = Contrast.blend(ink, paper, 0.25f)
        val k = Keys(Themes.PAPER_ID,
            screen = paper, sheet = paper, sheetSolid = paper, surface = paper, card = paper, hintCard = paper, field = paper,
            text = ink, text2 = ink2, accent = ink,
            homeText = ink, homeText2 = ink2, strip = ink,
            homeShadow = Contrast.withAlpha(paper, 0x99), veil = paper,
            scrimList = paper, scrimPanel = paper, scrimSheet = if (dark) 0xA6000000.toInt() else Contrast.withAlpha(ink, 0x4D),
            dotDisc = paper, dotRing = ink, dotSymbol = ink, onAccent = paper, switchOff = ink2, iconColor = ink,
            fixed = Fixed(ink, ink),
        )
        val p = assemble(k).copy(divider = ink, textDisabled = Contrast.blend(ink, paper, 0.5f), homeAccent = ink, accent = ink, link = ink,
            switchKnobOn = paper, // one color only: an on switch is filled with ink, an off one is not
            homePlaceholder = Contrast.withAlpha(ink, 0x26), stripTextActive = ink, tileSelected = Contrast.withAlpha(ink, 0x40),
            dotHalo = ink, indicatorFill = paper, indicatorRing = ink, iconPlaceholder = Contrast.blend(paper, ink, 0.15f))
        val bold = atkinson(700)
        return Theme(Themes.PAPER_ID, dark, p,
            Typography(clock = bold, medium = bold, body = atkinson(400), bold = bold, light = atkinson(400),
                clockSp = 76f, dateSp = 19f, weatherSp = 30f, titleSp = 28f, rowSp = 17f, secondarySp = 14f, captionSp = 13f),
            Shapes(sheetDp = 14f, cardDp = 9f, buttonDp = 9f, fieldDp = 9f, smallDp = 2f, artDp = 9f, hintDp = 9f,
                tipDp = 9f, pickerFieldDp = 9f, barDp = 3f, dot = DotShapeKind.CIRCLE),
            Effects(translucent = false, blurDp = 0f, elevationDp = 0f),
            Look(cover = paper, coverDot = Contrast.withAlpha(ink, 0x2E), edge = ink, edgeDp = 2f, label = bold,
                previewTime = ink, dateWeekdayBold = true, dateBar = true, symbols = if (dark) SymbolTone.LIGHT_INK else SymbolTone.INK),
            (if (dark) PlateColors.dark(PlateKind.NOTE).copy(discFill = 0xFF26231D.toInt(), discEdge = 0x4DF3F0E7)
                else PlateColors.light(PlateKind.NOTE, ink).copy(discFill = 0xFFF8F5EC.toInt(), discEdge = 0x4D1A1A1A)).copy(paperNotes = true, iconOther = paper),
        )
    }

    // ------------------------------------------------------------------ task 014 A2: the new variants of Default, Pure black and Glass

    /** Default's light variant: its roles swapped, with its own accent adjusted by the legibility rule. */
    fun defaultLight(type: Typography, shapes: Shapes, effects: Effects): Theme {
        val white = 0xFFFFFFFF.toInt(); val text = DEFAULT_LIGHT_TEXT; val text2 = 0xFF4F5257.toInt()
        val screen = 0xFFF5F6F7.toInt()
        val k = Keys(Themes.DEFAULT_ID,
            screen = screen, sheet = white, sheetSolid = white, surface = white, card = 0xF2FFFFFF.toInt(), hintCard = 0xEBFFFFFF.toInt(),
            field = 0xFFE9EBED.toInt(), text = text, text2 = text2, accent = 0xFF5CD6C0.toInt(),
            homeText = text, homeText2 = text2, strip = 0xFF505358.toInt(),
            homeShadow = 0xE6FFFFFF.toInt(), veil = white,
            scrimList = 0xE6FFFFFF.toInt(), scrimPanel = 0xE6F5F6F7.toInt(), scrimSheet = 0x66000000,
            dotDisc = 0xF2FFFFFF.toInt(), dotRing = 0x33000000, dotSymbol = text, onAccent = white,
            pickerBackground = 0xFFEFF0F2.toInt(), iconColor = text, veilOnDark = 0xCC, veilOnLight = 0x80,
        )
        return Theme(Themes.DEFAULT_ID, false, assemble(k), type, shapes, effects,
            Look(veilOnDark = k.veilOnDark, veilOnLight = k.veilOnLight, haloDp = 6f, symbols = SymbolTone.SHADED))
    }

    /** Pure black's light variant: pure white everywhere, black text, a light gray hairline. */
    fun pureWhite(accentChoice: Int?): Theme {
        val white = 0xFFFFFFFF.toInt(); val text = 0xFF000000.toInt(); val text2 = 0xFF5C5C5C.toInt(); val edge = 0xFFD3D3D3.toInt()
        val k = Keys(Themes.PURE_BLACK_ID,
            screen = white, sheet = white, sheetSolid = white, surface = white, card = white, hintCard = white, field = 0xFFF4F4F4.toInt(),
            text = text, text2 = text2, accent = accentChoice ?: 0xFF4FD1A5.toInt(),
            homeText = text, homeText2 = text2, strip = 0xFF6E6E6E.toInt(),
            homeShadow = 0x99FFFFFF.toInt(), veil = white,
            scrimList = white, scrimPanel = 0xE6FFFFFF.toInt(), scrimSheet = 0x59000000,
            // Task 024 F4: Default's plate would vanish on white; the symbol is Default's light one.
            dotDisc = 0xFFE4E6EA.toInt(), dotRing = 0, dotSymbol = DEFAULT_LIGHT_TEXT, onAccent = white, switchOff = 0xFF767676.toInt(), iconColor = text,
        )
        val p = assemble(k).copy(divider = edge)
        val dark = pureBlack(null)
        return Theme(Themes.PURE_BLACK_ID, false, p, dark.type, dark.shapes, dark.effects,
            dark.look.copy(cover = white, edge = edge, previewTime = p.homeAccent, symbols = SymbolTone.SHADED),
            PlateColors.light(PlateKind.OUTLINE, text).copy(discFill = 0xFFECECEC.toInt(), discEdge = 0, iconOther = 0xFFDEDEDE.toInt()))
    }

    /** Glass's light variant: light see-through plates and sheets, a deep violet-black text with a soft light halo. */
    fun glassLight(accentChoice: Int?): Theme {
        val white = 0xFFFFFFFF.toInt(); val text = 0xFF1A1430.toInt(); val text2 = 0xFF453D5C.toInt()
        val k = Keys(Themes.FROSTED_GLASS_ID,
            screen = 0xFFF4F2F9.toInt(), sheet = 0xF0FFFFFF.toInt(), sheetSolid = 0xFFFBFAFD.toInt(), surface = 0xF2FFFFFF.toInt(),
            card = 0xE0FFFFFF.toInt(), hintCard = 0xE0FFFFFF.toInt(), field = 0xFFEAE7F2.toInt(),
            text = text, text2 = text2, accent = accentChoice ?: 0xFFFF4F9A.toInt(),
            homeText = text, homeText2 = text2, strip = text2,
            homeShadow = 0xE6FFFFFF.toInt(), veil = 0xFFF7F4FC.toInt(),
            scrimList = 0xD9F7F4FC.toInt(), scrimPanel = 0xD9F7F4FC.toInt(), scrimSheet = 0x661A1430,
            dotDisc = PLATE_FILL_LIGHT, dotRing = 0x99FFFFFF.toInt(), dotSymbol = text, onAccent = white, iconColor = text,
            veilOnDark = 0xBC, veilOnLight = 0x40,
        )
        val mark = glassMark(k)
        val p = assemble(k).copy(dotHalo = mark)
        val dark = glass(null)
        return Theme(Themes.FROSTED_GLASS_ID, false, p, dark.type, dark.shapes, dark.effects,
            dark.look.copy(veilOnDark = k.veilOnDark, veilOnLight = k.veilOnLight, edge = 0x99FFFFFF.toInt(), homeMark = mark, haloDp = 6f, symbols = SymbolTone.SHADED,
                plate = Plate(fill = PLATE_FILL_LIGHT, edge = 0x99FFFFFF.toInt(), highlight = 0xCCFFFFFF.toInt(), shadow = 0x331A1430, radiusDp = 18f, gapDp = 3f)),
            PlateColors.light(PlateKind.FROSTED, text).copy(iconOther = white))
    }

    /** The light plate: the secondary text stays at 4.5:1 on it even straight over a black wallpaper. */
    const val PLATE_FILL_LIGHT = 0xB4FFFFFF.toInt()

    // ------------------------------------------------------------------ A7 Glass, named Frosted glass since task 016

    fun glass(accentChoice: Int?): Theme {
        val white = 0xFFFFFFFF.toInt(); val white90 = 0xE6FFFFFF.toInt()
        val glassDark = 0xFF14171D.toInt()
        val accent = accentChoice ?: 0xFFFF4F9A.toInt()
        val k = Keys(Themes.FROSTED_GLASS_ID,
            screen = 0xFF101318.toInt(), sheet = 0xF014171D.toInt(), sheetSolid = glassDark, surface = 0xF222272F.toInt(),
            card = 0xDB14171D.toInt(), hintCard = 0xDB14171D.toInt(), field = 0xFF262B33.toInt(),
            text = white, text2 = white90, accent = accent,
            homeText = white, homeText2 = white90, strip = white90,
            homeShadow = 0xB3000000.toInt(), veil = 0xFF000000.toInt(),
            scrimList = 0xC00C0E12.toInt(), scrimPanel = 0xC00C0E12.toInt(), scrimSheet = 0x800C0E12.toInt(),
            dotDisc = PLATE_FILL, dotRing = 0x47FFFFFF, dotSymbol = white, onAccent = glassDark,
            veilOnDark = 0x40, veilOnLight = GLASS_VEIL_MAX, fixed = if (accentChoice == null) Fixed(0xFFFF6EAC.toInt(), 0xFFFFA1C9.toInt()) else null,
        )
        val base = assemble(k)
        val mark = if (k.fixed != null) 0xFFFF59A0.toInt() else glassMark(k)
        val p = base.copy(dotHalo = mark)
        return Theme(Themes.FROSTED_GLASS_ID, Themes.BASICS.getValue(Themes.FROSTED_GLASS_ID).dark, p,
            Typography(clock = inter(300), medium = inter(500), body = inter(400), bold = inter(600), light = inter(300),
                clockSp = 92f, dateSp = 19f, weatherSp = 30f, titleSp = 28f, rowSp = 17f, secondarySp = 14f, captionSp = 13f),
            Shapes(sheetDp = 28f, cardDp = 20f, buttonDp = 18f, fieldDp = 18f, smallDp = 4f, artDp = 14f, hintDp = 18f,
                tipDp = 16f, pickerFieldDp = 18f, barDp = 6f, dot = DotShapeKind.CIRCLE),
            Effects(translucent = true, blurDp = 24f, elevationDp = 6f),
            Look(veilOnDark = k.veilOnDark, veilOnLight = k.veilOnLight, edge = 0x40FFFFFF, edgeDp = 1f, label = inter(500), homeMark = mark, dotMark = DotMark.ACCENT_DOT,
                plate = Plate(fill = PLATE_FILL, edge = 0x40FFFFFF, highlight = 0x2EFFFFFF, shadow = 0x59000000, radiusDp = 18f, gapDp = 3f)),
            PlateColors.dark(PlateKind.FROSTED).copy(iconOther = 0xFF1A1430.toInt()),
        )
    }

    /**
     * Marks on Home keep the accent (3:1 is enough for a mark): on a plate over the list's scrim or Home's veil, and the Big
     * clock's colon on the veil itself.
     */
    private fun glassMark(k: Keys): Int = Legibility.fit("marks on Home", k.accent,
        Legibility.over(k.dotDisc, list(k) + home(k)) + home(k), Legibility.MARK)

    /** Glass plate: dark and see-through, white text stays at 4.5:1 over a white wallpaper (ThemeContrastTest). */
    const val PLATE_FILL = 0x9E101418.toInt()

    /** Glass's veil over a white wallpaper. */
    private const val GLASS_VEIL_MAX = 0xB4

    /** A 1 px edge on the screen, whatever its density. */
    const val HAIRLINE = 0.01f

    // ------------------------------------------------------------------ color math

    fun hue(c: Int): Float = hslOf(c).first

    /** Hue (degrees), saturation and lightness (0..1) of an opaque color. */
    fun hslOf(c: Int): Triple<Float, Float, Float> {
        val r = ((c shr 16) and 0xFF) / 255f; val g = ((c shr 8) and 0xFF) / 255f; val b = (c and 0xFF) / 255f
        val mx = max(r, max(g, b)); val mn = min(r, min(g, b))
        val l = (mx + mn) / 2f
        if (mx == mn) return Triple(0f, 0f, l)
        val d = mx - mn
        val s = if (l > 0.5f) d / (2f - mx - mn) else d / (mx + mn)
        val h = when (mx) {
            r -> ((g - b) / d + (if (g < b) 6f else 0f))
            g -> ((b - r) / d + 2f)
            else -> ((r - g) / d + 4f)
        } * 60f
        return Triple(h, s, l)
    }
}

/**
 * Task 008 A8: the accent color setting. "The theme's own" (id "") or one of [PALETTE]. A chosen color is moved in tone
 * until it reaches the contrast it needs on the theme's surfaces ([Legibility.fit]); the setting shows the adjusted color.
 * Task 012 B adds the groups [EARTH] and [MONO].
 */
object Accents {
    class Choice(val id: String, val color: Int)

    val PALETTE = listOf(
        Choice("blue", 0xFF3D7BD9.toInt()),
        Choice("teal", 0xFF139C93.toInt()),
        Choice("green", 0xFF4CA64C.toInt()),
        Choice("amber", 0xFFE8A33A.toInt()),
        Choice("orange", 0xFFEF6C33.toInt()),
        Choice("red", 0xFFE5484D.toInt()),
        Choice("pink", 0xFFE8559A.toInt()),
        Choice("purple", 0xFF9B6AE8.toInt()),
    )

    val EARTH = listOf(
        Choice("terracotta", 0xFFC4663F.toInt()),
        Choice("rust", 0xFFA8452A.toInt()),
        Choice("ochre", 0xFFC9962E.toInt()),
        Choice("wheat", 0xFFC8B48A.toInt()),
        Choice("olive", 0xFF7D7D3A.toInt()),
        Choice("moss", 0xFF5F7A45.toInt()),
        Choice("clay", 0xFFA5735A.toInt()),
        Choice("umber", 0xFF6E4B34.toInt()),
    )

    val MONO = listOf(
        Choice("white", 0xFFF2F2F2.toInt()),
        Choice("silver", 0xFFBDBDBD.toInt()),
        Choice("gray", 0xFF8A8A8A.toInt()),
        Choice("graphite", 0xFF4A4A4A.toInt()),
        Choice("black", 0xFF141414.toInt()),
    )

    val ALL = PALETTE + EARTH + MONO

    fun byId(id: String?): Choice? = ALL.firstOrNull { it.id == id }
}
