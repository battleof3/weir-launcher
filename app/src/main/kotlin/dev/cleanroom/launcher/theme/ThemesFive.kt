package dev.cleanroom.launcher.theme

/**
 * Task 016 A4 and B: Glass, Aero, Skeuomorphic, Hive and Cat café, each in a dark and a light variant. The owner's values are
 * used as given; what the legibility rule needed is in docs/DECISIONS.md ("Task 016"). Loaded only when one of them is chosen or
 * previewed, like [ThemeLooks].
 *
 * A chosen accent ([a], null: the theme's own) changes marks and controls. Marks that B gives a color of their own keep it until
 * then ([mark]); panels, metal, the orb and the flip cards never follow it.
 */
object FiveLooks {
    private const val WHITE = 0xFFFFFFFF.toInt()
    private const val BLACK = 0xFF000000.toInt()
    private fun rgb(c: Int, percent: Int = 100) = Contrast.withAlpha(c, Math.round(percent * 2.55f))
    private fun inter(w: Int) = ThemeLooks.inter(w)

    /** A4's columns. [veilOnDark], [veilOnLight]: the veil's alpha over the darkest and the lightest wallpaper. */
    private class Values(
        val id: String, val dark: Boolean,
        val text: Int, val text2: Int, val strip: Int, val accent: Int, val screen: Int, val sheet: Int, val raised: Int, val icon: Int,
        val veil: Int, val veilOnDark: Int, val veilOnLight: Int, val list: Int,
        /** Opacity of sheets, cards and the panel. */ val sheetAlpha: Int = 0xFF,
        /** The accent as text, where it isn't [accent] (Cat café, light). */ val accentText: Int = accent,
        /** Marks with a color of their own (A2): the strip's star, the clock's colon. Null: the accent. */
        val star: Int? = null, val colon: Int? = null,
        val shadow: Int,
        /** 015 C2's black under the frosted plate, of 255 (PlatesTest finds it again). */ val frostUnder: Int = 0,
    )

    private fun make(v: Values, a: Int?, type: Typography, shapes: Shapes, look: Look, m: Materials, symbol: Int, own: PlateKind,
                     fringes: Pair<Int, Int>? = null, blurDp: Float = 0f): Theme {
        val accent = a ?: v.accent
        fun scrim(alpha: Int) = Contrast.withAlpha(v.veil, alpha)
        val dim = if (v.dark) Contrast.withAlpha(BLACK, 0x8C) else Contrast.withAlpha(v.text, 0x66)
        val k = ThemeLooks.Keys(v.id,
            screen = v.screen, sheet = Contrast.withAlpha(v.sheet, v.sheetAlpha), sheetSolid = v.sheet, surface = v.raised,
            card = Contrast.withAlpha(v.sheet, v.sheetAlpha), hintCard = Contrast.withAlpha(v.sheet, v.sheetAlpha), field = v.raised,
            text = v.text, text2 = v.text2, accent = a ?: v.accentText,
            homeText = v.text, homeText2 = v.text2, strip = v.strip, homeShadow = v.shadow, veil = v.veil,
            scrimList = scrim(v.list), scrimPanel = scrim(maxOf(v.list, 0xD0)), scrimSheet = dim,
            dotDisc = 0, dotRing = 0, dotSymbol = symbol, iconColor = v.icon,
            veilOnDark = v.veilOnDark, veilOnLight = v.veilOnLight)
        // Home over every wallpaper from black to white, each with the veil it gets: the middle ones can read worst.
        val home = span((0..255 step 15).map { g -> val wall = (0xFF shl 24) or (g * 0x010101)
            Contrast.over(Contrast.withAlpha(v.veil, HomeKit.veilStrength(v.veilOnDark, v.veilOnLight, Contrast.luminance(wall))), wall) })
        val list = ThemeLooks.list(k)
        val rows = m.leather?.grounds() ?: m.row?.let { r -> span(home.flatMap { r.grounds(it) }) }.orEmpty()
        val strip = m.strip?.let { s -> span((home + list).flatMap { s.grounds(it) }) }.orEmpty()
        // Marks lie on Home, on the row's panel, on the strip's and in the list; 3:1 is enough for them (014 E1).
        val mark = Legibility.fit("marks on Home", accent, home + list + rows + strip, Legibility.MARK)
        val sheets = listOf(v.screen, v.sheet, v.raised) + Legibility.over(k.sheet, Legibility.WALLPAPERS)
        val control = Legibility.fit("controls", accent, sheets, Legibility.MARK)
        Legibility.note("strip letters", v.strip, v.strip, home + list + strip, Legibility.TEXT)
        Legibility.note("labels and preview lines", v.text, v.text, home + list + rows, Legibility.TEXT)
        Legibility.note("secondary text on Home", v.text2, v.text2, home + list, Legibility.TEXT)
        val button = home.flatMap { m.button.grounds(it) }
        val sym = Legibility.fit("dot button symbol", symbol, button, Legibility.MARK)
        // Text in the accent: list sublines, section letters and the strip's letter at rest.
        val asText = Legibility.fit("accent as text in lists", a ?: v.accentText, list + strip, Legibility.TEXT)
        val p = ThemeLooks.assemble(k).copy(homeAccent = asText, stripTextActive = mark, switchThumbOn = control, switchTrackOn = Contrast.withAlpha(control, 0x80),
            dotDisc = m.button.grounds(home[0])[0], dotSymbol = sym, dotHalo = mark, panelCard = k.sheet,
            homePreview = if (m.row != null && v.dark) WHITE else v.text2, homePreviewTitle = v.text)
        val fixed = { c: Int? -> if (a != null || c == null) mark else c }
        fixed(v.star).let { Legibility.note("strip star", it, it, home + list + strip, Legibility.MARK) }
        return Theme(v.id, v.dark, p, type, shapes, Effects(translucent = v.sheetAlpha < 0xFF, blurDp = blurDp, elevationDp = 0f),
            look.copy(veilOnDark = v.veilOnDark, veilOnLight = v.veilOnLight, homeMark = mark, star = fixed(v.star), stripAtRest = asText, colon = fixed(v.colon),
                haloDp = if (v.dark) 0f else 6f, symbols = if (v.dark) SymbolTone.ARTWORK else SymbolTone.SHADED, materials = m),
            (if (v.dark) PlateColors.dark(own, frostUnder = v.frostUnder) else PlateColors.light(own, v.icon).copy(discEdge = Contrast.withAlpha(v.icon, 0x24)))
                .copy(accent = accent, sheet = v.sheet, fringes = fringes, iconOther = OTHER_ICON.getValue(v.id).let { if (v.dark) it.second else it.first }))
    }

    /** The darkest and the lightest of [grounds]: a contrast depends on nothing else. */
    private fun span(grounds: List<Int>) = listOf(grounds.minBy { Contrast.luminance(it) }, grounds.maxBy { Contrast.luminance(it) }).distinct()

    /** The icon colors of the dark and of the light variant (A4). */
    private val OTHER_ICON = mapOf(
        Themes.GLASS_ID to (WHITE to 0xFF14161B.toInt()), Themes.AERO_ID to (WHITE to 0xFF06264F.toInt()),
        Themes.SKEUOMORPHIC_ID to (0xFFF6ECD9.toInt() to 0xFF2A1B10.toInt()), Themes.HIVE_ID to (0xFFF3ECE6.toInt() to 0xFF33231F.toInt()),
        Themes.CAT_CAFE_ID to (0xFFF3E6D5.toInt() to 0xFF3A2A22.toInt()))

    private fun type(clock: FontSpec, strong: FontSpec, body: FontSpec, bold: FontSpec) = Typography(clock = clock, medium = strong, body = body, bold = bold,
        light = body, clockSp = 76f, dateSp = 19f, weatherSp = 30f, titleSp = 28f, rowSp = 17f, secondarySp = 14f, captionSp = 13f)

    private fun shapes(sheet: Float, card: Float, small: Float) = Shapes(sheetDp = sheet, cardDp = card, buttonDp = small, fieldDp = small, smallDp = 2f, artDp = small,
        hintDp = card, mediaDp = card, tipDp = small, pickerFieldDp = small, barDp = 3f, dot = DotShapeKind.CIRCLE)

    // ------------------------------------------------------------------ B1 Glass

    fun glass(dark: Boolean, a: Int?): Theme {
        val pane = if (dark) PaneLook(listOf(Tint(0f, rgb(WHITE, 10)), Tint(0.3f, rgb(WHITE, 2)), Tint(0.7f, rgb(WHITE, 2)), Tint(1f, rgb(WHITE, 8))),
                edge = rgb(WHITE, 80), fringe1 = rgb(0x6EDCFF, 60), fringe2 = rgb(0xFF78C8, 50))
            else PaneLook(listOf(Tint(0f, rgb(WHITE, 60)), Tint(0.3f, rgb(WHITE, 35)), Tint(0.7f, rgb(WHITE, 35)), Tint(1f, rgb(WHITE, 55))),
                edge = rgb(0x14161B, 60), fringe1 = rgb(0x0096C8, 60), fringe2 = rgb(0xE1328C, 50))
        val v = if (dark) Values(Themes.GLASS_ID, true, WHITE, 0xFFD5D8DF.toInt(), WHITE, 0xFF8FE3FF.toInt(), 0xFF0C0D10.toInt(), 0xFF1B1D23.toInt(), 0xFF24272F.toInt(), WHITE,
                veil = BLACK, veilOnDark = 0x40, veilOnLight = 0xA8, list = 0xC0, sheetAlpha = 0xF0, star = WHITE, colon = WHITE, shadow = rgb(BLACK, 85))
            else { val ink = 0xFF14161B.toInt()
                Values(Themes.GLASS_ID, false, ink, 0xFF3F444E.toInt(), ink, 0xFF00627F.toInt(), 0xFFF4F5F8.toInt(), WHITE, 0xFFE9EBF0.toInt(), ink,
                    veil = WHITE, veilOnDark = 0xB8, veilOnLight = 0x40, list = 0xD8, sheetAlpha = 0xF0, star = ink, colon = ink, shadow = rgb(WHITE, 85)) }
        return make(v, a, type(inter(200), inter(500), inter(400), inter(700)), shapes(4f, 4f, 4f),
            Look(edge = pane.edge, edgeDp = 1f, label = inter(500), clockTracking = -0.05f),
            Materials(row = pane, strip = pane, button = DiamondLook(pane), trim = FringeTrim(pane.fringe1, pane.fringe2), text = TextShade(v.shadow, 1f, 1.5f), gapDp = 6f),
            symbol = v.text, own = PlateKind.LENS, fringes = pane.fringe1 to pane.fringe2)
    }

    // ------------------------------------------------------------------ B2 Aero

    fun aero(dark: Boolean, a: Int?): Theme {
        fun gloss(tint: Int, from: Float) = if (dark) GlossLook(tint, rgb(WHITE, 30), rgb(WHITE, 7), hairline = rgb(WHITE, 60), highlight = rgb(WHITE, 65), outer = rgb(0x041E46, 60), shadow = rgb(0x041E46, 38), textFrom = from)
            else GlossLook(tint, rgb(WHITE, 80), rgb(WHITE, 25), hairline = rgb(WHITE, 95), highlight = WHITE, outer = rgb(0x0F56A8, 45), shadow = rgb(0x041E46, 20), textFrom = from)
        // B2: the tints' opacity is what 014 E1 needs without the veil's help: 80% on rows, 90% under the strip's first letters.
        val row = gloss(if (dark) rgb(0x062658, 80) else rgb(WHITE, 80), 0.35f); val strip = gloss(if (dark) rgb(0x062658, 90) else rgb(WHITE, 80), 0f)
        val v = if (dark) Values(Themes.AERO_ID, true, WHITE, 0xFFD6E8FA.toInt(), WHITE, 0xFF7FE08A.toInt(), 0xFF0A2750.toInt(), 0xFF0B2F63.toInt(), 0xFF123F7C.toInt(), WHITE,
                veil = 0xFF041E46.toInt(), veilOnDark = 0x40, veilOnLight = 0xB4, list = 0xC8, sheetAlpha = 0xF0, star = WHITE, shadow = rgb(0x041E46, 80))
            else { val ink = 0xFF06264F.toInt()
                Values(Themes.AERO_ID, false, ink, 0xFF2B4A70.toInt(), ink, 0xFF0F56A8.toInt(), 0xFFEAF5FC.toInt(), WHITE, 0xFFD3EBF8.toInt(), ink,
                    veil = 0xFFEAF5FC.toInt(), veilOnDark = 0xC8, veilOnLight = 0x40, list = 0xDC, sheetAlpha = 0xF0, star = ink, shadow = rgb(WHITE, 80)) }
        return make(v, a, type(inter(400), inter(600), inter(400), inter(700)), shapes(9f, 9f, 9f),
            Look(edge = row.hairline, edgeDp = 1f, label = inter(600)),
            Materials(row = row, strip = strip, trim = GlossTrim(row.glossTop, row.glossMiddle, row.highlight, row.outer), gapDp = 6f,
                button = OrbLook(0xFF9FD8FF.toInt(), 0xFF1565C0.toInt(), hairline = rgb(WHITE, 80), outer = rgb(0x041E46, 60), shadow = rgb(0x041E46, 50), shine = rgb(WHITE, 70)),
                text = if (dark) TextShade(rgb(0x041E46, 90), 1f, 1f) else TextShade(rgb(WHITE, 80), 1f, 1f)),
            symbol = WHITE, own = PlateKind.ORB, blurDp = 10f)
    }

    // ------------------------------------------------------------------ B3 Skeuomorphic

    fun skeuomorphic(dark: Boolean, a: Int?): Theme {
        val cream = 0xFFF6ECD9.toInt(); val brown = 0xFF2A1B10.toInt()
        val leather = if (dark) LeatherLook(0xFF62493A.toInt(), 0xFF3E2E25.toInt(), 0xFF140E0B.toInt(), highlight = rgb(WHITE, 22), shadow = rgb(BLACK, 55), stitch = rgb(0xF6E2BC, 60),
                grooveUpper = rgb(BLACK, 45), grooveLower = rgb(WHITE, 10))
            else LeatherLook(0xFFDFBC92.toInt(), 0xFFC79C6D.toInt(), 0xFF7D5A38.toInt(), highlight = rgb(WHITE, 55), shadow = rgb(brown, 35), stitch = rgb(0xFFF6E2, 90),
                grooveUpper = rgb(brown, 30), grooveLower = rgb(WHITE, 40))
        val groove = if (dark) GrooveLook(0xFF141110.toInt(), 0xFF2A2522.toInt(), inner = rgb(BLACK, 85), under = rgb(WHITE, 14))
            else GrooveLook(0xFFB9A98F.toInt(), 0xFFD8CCB8.toInt(), inner = rgb(brown, 45), under = rgb(WHITE, 70))
        val flip = if (dark) FlipLook(0xFF3A3532.toInt(), 0xFF24201E.toInt(), 0xFF151211.toInt(), 0xFF2B2725.toInt(), edge = 0xFF0C0A09.toInt(), highlight = rgb(WHITE, 16), shadow = rgb(BLACK, 60), digit = cream, font = inter(700))
            else FlipLook(0xFFFBF7EE.toInt(), 0xFFECE4D5.toInt(), 0xFFD9CFBD.toInt(), 0xFFE9E1D2.toInt(), edge = 0xFF8B7A62.toInt(), highlight = rgb(WHITE, 90), shadow = rgb(brown, 30), digit = brown, font = inter(700))
        val v = if (dark) Values(Themes.SKEUOMORPHIC_ID, true, cream, 0xFFF0E3CC.toInt(), 0xFFE6DCC8.toInt(), 0xFFE8C659.toInt(), 0xFF1D1917.toInt(), 0xFF3E2E25.toInt(), 0xFF4C4039.toInt(), cream,
                veil = 0xFF140E0B.toInt(), veilOnDark = 0x40, veilOnLight = 0xAC, list = 0xC8, star = 0xFFE6DCC8.toInt(), shadow = rgb(BLACK, 80), frostUnder = 1)
            else Values(Themes.SKEUOMORPHIC_ID, false, brown, 0xFF452F1F.toInt(), 0xFF452F1F.toInt(), 0xFF5C230B.toInt(), 0xFFEFE8DB.toInt(), 0xFFF7F2E8.toInt(), 0xFFD6CAB6.toInt(), brown,
                veil = 0xFFEFE8DB.toInt(), veilOnDark = 0xB4, veilOnLight = 0x40, list = 0xD8, star = 0xFF452F1F.toInt(), shadow = rgb(0xEFE8DB, 85))
        return make(v, a, type(inter(600), inter(600), inter(400), inter(700)), shapes(22f, 22f, 11f),
            Look(label = inter(600)),
            Materials(leather = leather, strip = groove, trim = StitchTrim(leather.highlight, if (dark) leather.stitch else rgb(0x8F6B43, 90)), flip = flip,
                button = MetalLook(0xFFFAFAFA.toInt(), 0xFFA3A3A3.toInt(), 0xFF5A5A5A.toInt(), edge = 0xFF1C1C1C.toInt(), highlight = rgb(WHITE, 90), shadow = rgb(BLACK, 65)),
                text = if (dark) TextShade(rgb(BLACK, 65), -1f, 0f) else TextShade(rgb(WHITE, 45), 1f, 0f)),
            symbol = 0xFF2A2522.toInt(), own = PlateKind.TILE)
    }

    // ------------------------------------------------------------------ B4 Hive

    fun hive(dark: Boolean, a: Int?): Theme {
        val ink = 0xFF1F1712.toInt(); val cream = 0xFFFFFAF0.toInt()
        val v = if (dark) Values(Themes.HIVE_ID, true, 0xFFF3ECE6.toInt(), 0xFFDFD3CF.toInt(), 0xFFDFD3CF.toInt(), 0xFFD9A84E.toInt(), 0xFF2A1B10.toInt(), 0xFF33231F.toInt(), 0xFF4A3329.toInt(), 0xFFF3ECE6.toInt(),
                veil = ink, veilOnDark = 0x4C, veilOnLight = 0xBA, list = 0xD2, shadow = rgb(0x0E0A07, 80))
            else Values(Themes.HIVE_ID, false, 0xFF33231F.toInt(), 0xFF5A4338.toInt(), 0xFF5A4338.toInt(), 0xFF6E4A0C.toInt(), 0xFFFBF1DC.toInt(), cream, 0xFFF0DAB0.toInt(), 0xFF33231F.toInt(),
                veil = 0xFFFBF1DC.toInt(), veilOnDark = 0xC8, veilOnLight = 0x48, list = 0xDC, shadow = rgb(0xFBF1DC, 90))
        val hexagon = if (a == null) HexagonLook(0xFFE3BD6A.toInt(), 0xFFA97A2A.toInt()) else HexagonLook(Contrast.blend(a, WHITE, 0.2f), Contrast.blend(a, BLACK, 0.2f))
        return make(v, a, type(inter(600), inter(600), inter(400), inter(700)), shapes(12f, 12f, 12f),
            Look(edge = if (dark) rgb(WHITE, 10) else rgb(0x5A3A12, 18), edgeDp = 1f, label = inter(600), iconGapDp = 14f),
            Materials(button = hexagon), symbol = if (a == null) ink else better(ink, cream, hexagon.grounds(0)), own = PlateKind.CELL)
    }

    /** Whichever of two colors reads better where it reads worst. */
    private fun better(x: Int, y: Int, grounds: List<Int>) = listOf(x, y).maxByOrNull { c -> grounds.minOf { Contrast.ratio(c, it) } }!!

    // ------------------------------------------------------------------ B5 Cat café

    private fun quicksand(w: Int) = FontSpec("sans-serif", weight = w, asset = "fonts/Quicksand[wght].ttf")
    private fun nunito(w: Int) = FontSpec("sans-serif", weight = w, asset = "fonts/Nunito[wght].ttf")

    fun catCafe(dark: Boolean, a: Int?): Theme {
        val light = 0xFFFBF5EA.toInt(); val deep = 0xFF2A1C16.toInt()
        val v = if (dark) Values(Themes.CAT_CAFE_ID, true, 0xFFF3E6D5.toInt(), 0xFFD2BFAB.toInt(), 0xFFD2BFAB.toInt(), 0xFFE39A7D.toInt(), 0xFF211713.toInt(), 0xFF33251E.toInt(), 0xFF3D2D25.toInt(), 0xFFF3E6D5.toInt(),
                veil = 0xFF211713.toInt(), veilOnDark = 0x74, veilOnLight = 0xCA, list = 0xD6, shadow = rgb(0x120B08, 80))
            else Values(Themes.CAT_CAFE_ID, false, 0xFF3A2A22.toInt(), 0xFF5A4234.toInt(), 0xFF5A4234.toInt(), 0xFFA8553D.toInt(), 0xFFEFE1CF.toInt(), light, 0xFFE2CDB6.toInt(), 0xFF3A2A22.toInt(),
                veil = light, veilOnDark = 0xD2, veilOnLight = 0x48, list = 0xE0, accentText = 0xFF8F432D.toInt(), shadow = rgb(0xFBF5EA, 90))
        val fill = a ?: v.accent
        // The digits (and the colon) are Nunito, in every layout; all other text is Quicksand.
        return make(v, a, type(nunito(600), quicksand(700), quicksand(600), quicksand(700)).copy(digits = nunito(600)), shapes(20f, 20f, 14f),
            Look(edge = if (dark) rgb(0xF3E6D5, 12) else 0, edgeDp = 1f, label = quicksand(700), iconGapDp = 14f, previewExtraSp = 1f),
            Materials(button = DiscLook(fill, if (dark) rgb(BLACK, 40) else rgb(0x3A2A22, 30)), trim = if (dark) null else ShadowTrim(rgb(0x3A2A22, 25))),
            symbol = if (a != null) better(light, deep, listOf(fill)) else if (dark) deep else light, own = PlateKind.EARED)
    }
}
