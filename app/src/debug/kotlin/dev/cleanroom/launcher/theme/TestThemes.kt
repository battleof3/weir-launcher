package dev.cleanroom.launcher.theme

import dev.cleanroom.launcher.R

/**
 * The test theme, debug builds only (task 011 C4; release builds have the empty list of src/release). It differs from
 * Default in every value and uses both the light/dark variants and the wallpaper colors.
 */
object TestThemes {
    // One object, as every other theme: settings finds the chosen theme's row by it (QA r28 p4b, 007 T3).
    val ALL: List<ThemeSpec> = listOf(ThemeSpec(Themes.TEST_ID, R.string.theme_test, true, LightDark.SYSTEM, true, ::testTheme))

    /** The test theme's line under its name in settings; null for every other theme. */
    fun description(id: String): Int? = if (id == Themes.TEST_ID) R.string.theme_desc_test else null

    // ------------------------------------------------------------------ Test theme (debug builds): different in every value

    private fun testTheme(dark: Boolean, wp: WallpaperTones?): Theme {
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
            dotDisc = 0xE62A1A47.toInt(), // dark: an icon pack's lines in iconColor stand on it (QA r28 p4b)
            dotRing = 0xFFFFB86B.toInt(),
            dotSymbol = 0xFFFFB86B.toInt(),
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
            stripText = 0xFFC86400.toInt(), // a middle tone: read on Home's dark veil and on the picker's cream (QA r28 p4b)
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
            stripTextActive = 0xFFE04800.toInt(),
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
            dotDisc = 0xF03B1F00.toInt(), // as the dark variant's
            dotRing = 0xFFFFC27A.toInt(),
            dotSymbol = 0xFFFFC27A.toInt(),
        )
        // Task 007 B4: wallpaper colors tint the accent and the veil; the accent is moved until it reads on the sheet.
        val grounds = listOf(base.background, base.sheet, base.sheetSolid, base.surface, base.card, base.hintCard, base.field).flatMap { Legibility.over(it, Legibility.WALLPAPERS) }.distinct()
        val p = if (wp == null) base.copy(accent = Legibility.fit("accent on surfaces", base.accent, grounds)) else {
            val accent = Legibility.fit("accent on surfaces", wp.primary, grounds)
            val veil = Contrast.blend(Contrast.withAlpha(wp.secondary ?: wp.primary, 0xFF), base.homeVeil, 0.8f)
            // QA r16: the accent used on Home (strip highlight, row sublines, dot fill) stayed the preset orange; it follows the
            // wallpaper too, lightened and moved until it reads on the veil and on black.
            val home = listOf(veil, Contrast.OPAQUE_BLACK)
            val homeAccent = Legibility.fit("accent on Home and in lists", Contrast.blend(Contrast.withAlpha(wp.primary, 0xFF), Contrast.OPAQUE_WHITE, 0.35f), home)
            val soft = Legibility.fit("strip letters", Contrast.blend(homeAccent, Contrast.OPAQUE_WHITE, 0.45f), home)
            val disc = Contrast.withAlpha(Contrast.blend(Contrast.withAlpha(wp.primary, 0xFF), Contrast.OPAQUE_BLACK, 0.75f), 0xF0) // dark under the icon color, in the wallpaper's hue
            val letters = if (dark) Contrast.withAlpha(soft, 0xCC)
                else Legibility.fit("strip letters and the picker's", wp.primary, listOf(Contrast.OPAQUE_BLACK, base.pickerBackground), 3.8) // about the most one tone has against both
            base.copy(
                accent = accent,
                homeAccent = homeAccent,
                // QA r17: the strip letters, the highlighted letter, the row sublines and the dot button's fill stayed orange too.
                stripText = letters,
                stripTextActive = if (dark) homeAccent else base.stripTextActive,
                homePreview = Contrast.withAlpha(soft, 0xE6),
                homePlaceholder = Contrast.withAlpha(homeAccent, 0x55),
                dotDisc = disc,
                dotSymbol = Legibility.fit("dot button symbol", base.dotSymbol, Legibility.over(disc, Legibility.WALLPAPERS)),
                homeVeil = veil,
                dotRing = accent,
            )
        }
        return Theme(Themes.TEST_ID, dark, p,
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
}
