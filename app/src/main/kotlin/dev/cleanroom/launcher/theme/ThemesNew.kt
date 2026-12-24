package dev.cleanroom.launcher.theme

import kotlin.math.max
import kotlin.math.min

/**
 * Task 008 A: the owner's six looks. Each function returns a full [Theme]; values the task gives are the owner's starting
 * points (changes for contrast are listed in docs/DECISIONS.md), the rest are derived in the theme's spirit by [assemble].
 *
 * None of the six follows the system's dark mode (008 A). Wallpaper tint takes its hue from the wallpaper colours; the
 * other five ignore them. Daylight, Night, Pure black and Glass take a chosen accent ([Accents]); Paper and Wallpaper tint
 * ignore it (A8).
 */
object ThemeLooks {
    // ------------------------------------------------------------------ fonts (task 008 A1, docs/CREDITS.md)

    /** Inter, bundled as one subset variable font (weights 200-700 only) under assets/fonts (SIL OFL 1.1). */
    private const val INTER = "fonts/inter_var.ttf"
    private fun inter(w: Int) = FontSpec("sans-serif", weight = w, asset = INTER)
    /** DM Sans (Wallpaper tint), one subset variable font (weights 300-700 only), SIL OFL 1.1. */
    private fun dmSans(w: Int) = FontSpec("sans-serif", weight = w, asset = "fonts/dm_sans_var.ttf")
    /** Atkinson Hyperlegible (Paper) has two weights, one file each: Regular (400) and Bold (700), SIL OFL 1.1. */
    private fun atkinson(w: Int) = FontSpec("sans-serif", weight = w,
        asset = if (w >= 600) "fonts/atkinson_bold.ttf" else "fonts/atkinson_regular.ttf", variable = false)

    // ------------------------------------------------------------------ the shared derivation

    /** The few values that make a theme; [assemble] derives every other field of [Palette] from them. */
    private class Keys(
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
    )

    /** Every surface the accent colours as text, for the 4.5:1 adjustment (translucent ones over black and over white). */
    private fun grounds(k: Keys) = listOf(k.screen, k.sheet, k.sheetSolid, k.surface, k.card, k.hintCard, k.field)
        .flatMap { listOf(Contrast.over(it, Contrast.OPAQUE_BLACK), Contrast.over(it, Contrast.OPAQUE_WHITE)) }.distinct()

    private fun assemble(k: Keys): Palette {
        val dark = Contrast.luminance(k.screen) < 0.2
        val g = grounds(k)
        val accent = Accents.adjust(k.accent, g, Contrast.BODY)
        // Over the wallpaper the accent colours row sublines and the strip's highlighted letter: readable on the veil and the
        // list's scrim at their weakest (worst wallpaper: white under a dark veil, black under a light one).
        val worst = if (dark) Contrast.OPAQUE_WHITE else Contrast.OPAQUE_BLACK
        val homeGrounds = listOf(Contrast.over(k.scrimList, worst), Contrast.over(Contrast.withAlpha(k.veil, 0xFF), worst))
        val homeAccent = Accents.adjust(k.accent, homeGrounds, Contrast.BODY)
        val onAccent = k.onAccent ?: if (Contrast.ratio(k.screen, accent) >= Contrast.ratio(k.text, accent)) Contrast.withAlpha(k.screen, 0xFF) else k.text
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
            iconColor = Themes.BASICS[k.id]?.iconColor ?: k.homeText,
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
            pickerBackground = 0xFFEEF1F5.toInt(),
        )
        val p = assemble(k)
        return Theme(Themes.DAYLIGHT_ID, Themes.BASICS.getValue(Themes.DAYLIGHT_ID).dark, p,
            Typography(clock = inter(300), medium = inter(500), body = inter(400), bold = inter(700), light = inter(300),
                clockSp = 76f, dateSp = 19f, weatherSp = 30f, titleSp = 28f, rowSp = 17f, secondarySp = 14f, captionSp = 13f),
            Shapes(sheetDp = 26f, cardDp = 18f, buttonDp = 11f, fieldDp = 14f, smallDp = 3f, artDp = 11f, hintDp = 16f,
                mediaDp = 18f, tipDp = 11f, pickerFieldDp = 14f, barDp = 5f, dot = DotShapeKind.CIRCLE),
            Effects(translucent = true, blurDp = 16f, elevationDp = 12f),
            Look(veilOnDark = 0xCC, veilOnLight = 0x73, edge = 0x241D2330, edgeDp = 0.5f, label = inter(500),
                clockTracking = -0.03f, dotMark = DotMark.ACCENT_DOT, haloDp = 6f, symbols = SymbolTone.SHADED),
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
            pickerBackground = 0xFF120E0B.toInt(),
        )
        val base = assemble(k)
        val p = base.copy(dotSymbol = Contrast.ensure(base.homeAccent, Contrast.over(k.dotDisc, Contrast.OPAQUE_WHITE)))
        return Theme(Themes.NIGHT_ID, Themes.BASICS.getValue(Themes.NIGHT_ID).dark, p,
            Typography(clock = inter(300), medium = inter(500), body = inter(400), bold = inter(600), light = inter(300),
                clockSp = 76f, dateSp = 19f, weatherSp = 30f, titleSp = 28f, rowSp = 17f, secondarySp = 14f, captionSp = 13f),
            Shapes(sheetDp = 26f, cardDp = 18f, buttonDp = 12f, fieldDp = 14f, smallDp = 3f, artDp = 12f, hintDp = 16f,
                mediaDp = 18f, tipDp = 12f, pickerFieldDp = 14f, barDp = 5f, dot = DotShapeKind.CIRCLE),
            Effects(translucent = true, blurDp = 16f, elevationDp = 0f),
            Look(veilOnDark = 0x80, veilOnLight = 0xC8, edge = 0x1AFFF4E6, edgeDp = 1f, label = inter(400),
                previewTime = p.homeAccent, dotMark = DotMark.GLOW),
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
            dotDisc = black, dotRing = 0xFF5C5C5C.toInt(), dotSymbol = text, onAccent = black,
            switchOff = 0xFF8A8A8A.toInt(),
        )
        val p = assemble(k).copy(divider = edge)
        return Theme(Themes.PURE_BLACK_ID, Themes.BASICS.getValue(Themes.PURE_BLACK_ID).dark, p,
            Typography(clock = inter(200), medium = inter(500), body = inter(400), bold = inter(600), light = inter(200),
                clockSp = 76f, dateSp = 17f, weatherSp = 30f, titleSp = 28f, rowSp = 17f, secondarySp = 14f, captionSp = 13f),
            Shapes(sheetDp = 20f, cardDp = 14f, buttonDp = 10f, fieldDp = 12f, smallDp = 2f, artDp = 10f, hintDp = 12f,
                mediaDp = 14f, tipDp = 10f, pickerFieldDp = 12f, barDp = 4f, dot = DotShapeKind.CIRCLE),
            Effects(translucent = false, blurDp = 0f, elevationDp = 0f),
            Look(cover = black, edge = edge, edgeDp = HAIRLINE, previewTime = p.homeAccent, dateUpper = true, dateTracking = 0.14f,
                colonAccent = true, dotMark = DotMark.ACCENT_RING),
        )
    }

    // ------------------------------------------------------------------ A5 Wallpaper tint

    /** Teal fallback (A5): no wallpaper colours, or a gray, white or black main colour. */
    const val TEAL = 0xFF1F8C88.toInt()

    /** The hue (degrees) Wallpaper tint takes from the wallpaper's main colour; teal when it has too little colour. */
    fun tintHue(wp: WallpaperTones?): Float {
        val teal = hue(TEAL)
        val c = wp?.primary ?: return teal
        val (h, s, l) = hslOf(c)
        return if (s < 0.18f || l < 0.07f || l > 0.93f || s * (1 - kotlin.math.abs(2 * l - 1)) < 0.08f) teal else h
    }

    fun wallpaperTint(wp: WallpaperTones?): Theme {
        val h = tintHue(wp)
        fun t(s: Float, l: Float) = Contrast.hsl(h, s, l)
        val text = Themes.wallpaperTintText(h); val text2 = t(0.32f, 0.80f)
        val sheet = t(0.30f, 0.12f); val veil = t(0.35f, 0.07f)
        val screen = t(0.30f, 0.09f)
        val accentRaw = Contrast.hsl(h + 215f, 0.85f, 0.66f)
        val k = Keys(Themes.WALLPAPER_TINT_ID,
            screen = screen, sheet = Contrast.withAlpha(sheet, 0xF2), sheetSolid = sheet, surface = t(0.28f, 0.16f),
            card = Contrast.withAlpha(sheet, 0xEB), hintCard = Contrast.withAlpha(sheet, 0xE6), field = t(0.26f, 0.19f),
            text = text, text2 = text2, accent = accentRaw,
            homeText = text, homeText2 = text2, strip = t(0.28f, 0.76f),
            homeShadow = Contrast.withAlpha(t(0.4f, 0.04f), 0xCC), veil = veil,
            scrimList = Contrast.withAlpha(veil, 0xC7), scrimPanel = Contrast.withAlpha(veil, 0xCC), scrimSheet = Contrast.withAlpha(veil, 0x8C),
            dotDisc = 0, dotRing = 0, dotSymbol = text, onAccent = screen,
            pickerBackground = t(0.30f, 0.07f),
        )
        val base = assemble(k)
        val disc = Contrast.withAlpha(Contrast.blend(sheet, base.homeAccent, 0.22f), 0xEB)
        val p = base.copy(dotDisc = disc, dotRing = base.homeAccent, iconColor = text)
        return Theme(Themes.WALLPAPER_TINT_ID, Themes.BASICS.getValue(Themes.WALLPAPER_TINT_ID).dark, p,
            Typography(clock = dmSans(500), medium = dmSans(500), body = dmSans(400), bold = dmSans(700), light = dmSans(300),
                clockSp = 84f, dateSp = 19f, weatherSp = 30f, titleSp = 28f, rowSp = 17f, secondarySp = 14f, captionSp = 13f),
            Shapes(sheetDp = 24f, cardDp = 16f, buttonDp = 11f, fieldDp = 14f, smallDp = 3f, artDp = 11f, hintDp = 14f,
                mediaDp = 16f, tipDp = 11f, pickerFieldDp = 14f, barDp = 5f, dot = DotShapeKind.CIRCLE),
            Effects(translucent = true, blurDp = 16f, elevationDp = 4f),
            Look(veilOnDark = 0x59, veilOnLight = 0xBC, edge = Contrast.withAlpha(text, 0x1A), edgeDp = 1f, label = dmSans(500),
                previewTime = p.homeAccent, previewTimeBold = true, unreadRing = Contrast.withAlpha(veil, 0xFF), colonAccent = true),
        )
    }

    // ------------------------------------------------------------------ A6 Paper

    fun paper(): Theme {
        val paper = 0xFFF3F0E7.toInt(); val ink = 0xFF141414.toInt()
        val ink2 = Contrast.blend(ink, paper, 0.25f)
        val k = Keys(Themes.PAPER_ID,
            screen = paper, sheet = paper, sheetSolid = paper, surface = paper, card = paper, hintCard = paper, field = paper,
            text = ink, text2 = ink2, accent = ink,
            homeText = ink, homeText2 = ink2, strip = ink,
            homeShadow = Contrast.withAlpha(paper, 0x99), veil = paper,
            scrimList = paper, scrimPanel = paper, scrimSheet = Contrast.withAlpha(ink, 0x4D),
            dotDisc = paper, dotRing = ink, dotSymbol = ink, onAccent = paper, switchOff = ink2,
        )
        val p = assemble(k).copy(divider = ink, textDisabled = Contrast.blend(ink, paper, 0.5f), homeAccent = ink, accent = ink, link = ink,
            switchKnobOn = paper, // one color only: an on switch is filled with ink, an off one is not
            homePlaceholder = Contrast.withAlpha(ink, 0x26), stripTextActive = ink, tileSelected = Contrast.withAlpha(ink, 0x40),
            dotHalo = ink, indicatorFill = paper, indicatorRing = ink, iconPlaceholder = Contrast.blend(paper, ink, 0.15f))
        val bold = atkinson(700)
        return Theme(Themes.PAPER_ID, Themes.BASICS.getValue(Themes.PAPER_ID).dark, p,
            Typography(clock = bold, medium = bold, body = atkinson(400), bold = bold, light = atkinson(400),
                clockSp = 76f, dateSp = 19f, weatherSp = 30f, titleSp = 28f, rowSp = 17f, secondarySp = 14f, captionSp = 13f),
            Shapes(sheetDp = 14f, cardDp = 9f, buttonDp = 9f, fieldDp = 9f, smallDp = 2f, artDp = 9f, hintDp = 9f,
                mediaDp = 9f, tipDp = 9f, pickerFieldDp = 9f, barDp = 3f, dot = DotShapeKind.CIRCLE),
            Effects(translucent = false, blurDp = 0f, elevationDp = 0f),
            Look(cover = paper, coverDot = Contrast.withAlpha(ink, 0x2E), edge = ink, edgeDp = 2f, label = bold,
                previewTime = ink, dateWeekdayBold = true, dateBar = true, symbols = SymbolTone.INK),
        )
    }

    // ------------------------------------------------------------------ A7 Glass

    fun glass(accentChoice: Int?): Theme {
        val white = 0xFFFFFFFF.toInt(); val white90 = 0xE6FFFFFF.toInt()
        val glassDark = 0xFF14171D.toInt()
        val accent = accentChoice ?: 0xFFFF4F9A.toInt()
        val k = Keys(Themes.GLASS_ID,
            screen = 0xFF101318.toInt(), sheet = 0xF014171D.toInt(), sheetSolid = glassDark, surface = 0xF222272F.toInt(),
            card = 0xDB14171D.toInt(), hintCard = 0xDB14171D.toInt(), field = 0xFF262B33.toInt(),
            text = white, text2 = white90, accent = accent,
            homeText = white, homeText2 = white90, strip = white90,
            homeShadow = 0xB3000000.toInt(), veil = 0xFF000000.toInt(),
            scrimList = 0xC00C0E12.toInt(), scrimPanel = 0xC00C0E12.toInt(), scrimSheet = 0x800C0E12.toInt(),
            dotDisc = PLATE_FILL, dotRing = 0x47FFFFFF, dotSymbol = white, onAccent = glassDark,
        )
        val base = assemble(k)
        // Marks on Home keep the pink (3:1 is enough for a mark): on a plate over the list's scrim, and the Big clock's colon on the
        // veil at its strongest (over white).
        val mark = Accents.adjust(accent, listOf(Contrast.over(PLATE_FILL, Contrast.over(k.scrimList, Contrast.OPAQUE_WHITE)),
            Contrast.over(Contrast.withAlpha(k.veil, GLASS_VEIL_MAX), Contrast.OPAQUE_WHITE)), 3.0)
        val p = base.copy(homeAccent = Accents.adjust(accent, listOf(Contrast.over(k.scrimList, Contrast.OPAQUE_WHITE)), Contrast.BODY),
            dotHalo = mark)
        return Theme(Themes.GLASS_ID, Themes.BASICS.getValue(Themes.GLASS_ID).dark, p,
            Typography(clock = inter(300), medium = inter(500), body = inter(400), bold = inter(600), light = inter(300),
                clockSp = 92f, dateSp = 19f, weatherSp = 30f, titleSp = 28f, rowSp = 17f, secondarySp = 14f, captionSp = 13f),
            Shapes(sheetDp = 28f, cardDp = 20f, buttonDp = 18f, fieldDp = 18f, smallDp = 4f, artDp = 14f, hintDp = 18f,
                mediaDp = 20f, tipDp = 16f, pickerFieldDp = 18f, barDp = 6f, dot = DotShapeKind.CIRCLE),
            Effects(translucent = true, blurDp = 24f, elevationDp = 6f),
            Look(veilOnDark = 0x40, veilOnLight = GLASS_VEIL_MAX, edge = 0x40FFFFFF, edgeDp = 1f, label = inter(500), homeMark = mark, dotMark = DotMark.ACCENT_DOT,
                plate = Plate(fill = PLATE_FILL, edge = 0x40FFFFFF, highlight = 0x2EFFFFFF, shadow = 0x59000000, radiusDp = 18f, gapDp = 3f)),
        )
    }

    /** Glass plate: dark and see-through, white text stays at 4.5:1 over a white wallpaper (ThemeContrastTest). */
    const val PLATE_FILL = 0x9E101418.toInt()

    /** Glass's veil over a white wallpaper. */
    private const val GLASS_VEIL_MAX = 0xB4

    /** A 1 px edge on the screen, whatever its density. */
    const val HAIRLINE = 0.01f

    // ------------------------------------------------------------------ colour maths

    fun hue(c: Int): Float = hslOf(c).first

    /** Hue (degrees), saturation and lightness (0..1) of an opaque colour. */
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
 * Task 008 A8: the accent colour setting. "The theme's own" (id "") or one of [PALETTE]. A chosen colour is moved in lightness
 * until it reaches the contrast it needs on the theme's surfaces ([adjust]); the setting shows the adjusted colour.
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

    /**
     * [c] with its HSL lightness moved, in small steps, toward whichever end (lighter or darker) reaches [target] on every
     * colour of [grounds] first; hue and saturation are kept. Unchanged when it already reads.
     */
    fun adjust(c: Int, grounds: List<Int>, target: Double): Int {
        fun ok(x: Int) = grounds.all { Contrast.ratio(x, it) >= target }
        if (ok(c)) return c
        val (h, s, l) = ThemeLooks.hslOf(c or (0xFF shl 24))
        var best: Int? = null
        for (i in 1..50) {
            val d = i * 0.02f
            val up = Contrast.hsl(h, s, (l + d).coerceAtMost(1f))
            if (ok(up)) { best = up; break }
            val down = Contrast.hsl(h, s, (l - d).coerceAtLeast(0f))
            if (ok(down)) { best = down; break }
        }
        return best ?: grounds.fold(c) { acc, g -> Contrast.ensure(acc, g, target) }
    }
}
