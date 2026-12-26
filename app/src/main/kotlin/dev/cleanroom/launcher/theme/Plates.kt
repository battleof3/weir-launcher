package dev.cleanroom.launcher.theme

import kotlin.math.sqrt

/**
 * Task 015 A4: the kinds of plate. A list that grows: a new kind needs an entry here, its values in [PlateColors], a branch in
 * [Plates.of] and [PlatePainter], and a name in settings.
 */
enum class PlateKind(val id: String, val shape: PlateShape) {
    NONE("none", PlateShape.CIRCLE),
    DISC("disc", PlateShape.CIRCLE),
    OUTLINE("outline", PlateShape.CIRCLE),
    FROSTED("frosted", PlateShape.ROUNDED),
    // Task 016 C, before the note as in the setting.
    LENS("lens_ring", PlateShape.CIRCLE),
    ORB("gloss_orb", PlateShape.CIRCLE),
    TILE("beveled_tile", PlateShape.BEVELED),
    CELL("hexagon_cell", PlateShape.HEXAGON),
    EARED("eared_tile", PlateShape.EARED),
    NOTE("note", PlateShape.SHARP);
    companion object { fun fromId(s: String?) = entries.firstOrNull { it.id == s } }
}

/** Task 015 B2. [offered]: a value of the shape setting; the other two come with their plates only. */
enum class PlateShape(val id: String, val offered: Boolean = true) {
    CIRCLE("circle"), SQUIRCLE("squircle"), SQUARE("square"), HEXAGON("hexagon"),
    /** Frosted's own: a corner radius of 11 units on 36. */ ROUNDED("rounded", false),
    /** The sticky note's own: a square with sharp corners. */ SHARP("sharp", false),
    /** The beveled tile's own: 9 units on 36. */ BEVELED("beveled", false),
    /** The eared tile's own outline (016 C1); on every other shape it keeps its ears. */ EARED("eared", false);
    companion object { fun fromId(s: String?) = entries.firstOrNull { it.id == s && it.offered } }
}

/** Task 015 D2: the note color setting; [PATTERNED] and [RANDOM] are the two ways of "Mixed". */
enum class NoteMode { PAPER, YELLOW, PATTERNED, RANDOM }

/**
 * Task 015 A5: the values a theme's variant defines for every kind of plate, so that a borrowed plate takes the theme's colors.
 * [discUnder] and [frostUnder] are C2's layer of black under the fill (opacity 0-255), found ahead of time (DECISIONS; checked
 * by PlatesTest).
 */
data class PlateColors(
    /** The theme's own plate. */
    val own: PlateKind,
    val discFill: Int,
    val discEdge: Int,
    val outline: Int,
    val frostA: Int,
    val frostB: Int,
    val frostEdge: Int,
    /** The line color on the disc where it isn't the theme's icon color (Wallpaper tint). */
    val discLine: Int? = null,
    val discUnder: Int = 0,
    val frostUnder: Int = 0,
    /** The "Paper" note is D2's off-white and its lines (Paper itself); elsewhere the theme's surface and icon color. */
    val paperNotes: Boolean = false,
    // Task 016 C3: what the five new plates are made of in this theme.
    /** The accent in use as it was chosen or drawn; null = the theme's accent on surfaces. */
    val accent: Int? = null,
    /** The sheet color, opaque; null = [Palette.sheetSolid]. */
    val sheet: Int? = null,
    /** The two fringes of the lens ring; null = the accent at 60% and 35%. */
    val fringes: Pair<Int, Int>? = null,
    /** The icon color of the theme's other variant (for Daylight and Night, each other's). */
    val iconOther: Int? = null,
) {
    companion object {
        /** A5's values for the dark variants of Default, Night and Glass. */
        fun dark(own: PlateKind, discUnder: Int = 0, frostUnder: Int = 0) = PlateColors(own, discFill = 0x1AFFFFFF, discEdge = 0,
            outline = 0x8CFFFFFF.toInt(), frostA = 0x47FFFFFF, frostB = 0x14FFFFFF, frostEdge = 0x4DFFFFFF, discUnder = discUnder, frostUnder = frostUnder)

        /** A5's values for the light variants of Default, Daylight and Glass. */
        fun light(own: PlateKind, icon: Int) = PlateColors(own, discFill = 0xBFFFFFFF.toInt(), discEdge = 0x242A2A2A,
            outline = Contrast.withAlpha(icon, 0x8C), frostA = 0xCCFFFFFF.toInt(), frostB = 0x8CFFFFFF.toInt(), frostEdge = Contrast.withAlpha(icon, 0x24))

        fun standard(dark: Boolean, icon: Int) = if (dark) dark(PlateKind.NONE, frostUnder = Plates.DEFAULT_FROST_UNDER).copy(iconOther = 0xFF1B1B1B.toInt()) else light(PlateKind.NONE, icon).copy(iconOther = 0xFFFFFFFF.toInt())
    }
}

/**
 * The plate now in use, with every color worked out: [Plates.of]. Equal values mean equal looks, so its [key] names the icons
 * drawn with it. [line] is the color of the launcher's own lines on it, [light] whether it wants light lines (C1), [grounds] what
 * lines on it are checked against (C2; empty: they lie over the wallpaper, under the theme's shadow or scrim).
 */
data class IconPlate(
    val kind: PlateKind,
    val shape: PlateShape,
    val line: Int,
    val light: Boolean,
    val grounds: List<Int>,
    val fillA: Int = 0,
    val fillB: Int = 0,
    val edge: Int = 0,
    val edgeUnits: Float = 0f,
    val under: Int = 0,
    val note: NoteLook? = null,
    /** 016 C1: the lens ring's fringes. */
    val fringe1: Int = 0,
    val fringe2: Int = 0,
    /** 016 C2: the fill goes by the app's category: [forCategory] gives the plate to draw. [fillA] and [fillB] are gray's. */
    val byCategory: Boolean = false,
    /**
     * Answer 016: with nothing filled behind the lines and the wallpaper uncovered, what lines with a hue of their own are checked
     * against ([Plates.lineGrounds]); empty: [grounds] says it. White, black and gray lines don't look at it.
     */
    val colored: List<Int> = emptyList(),
    /** Task 017 A: the plate is not baked into the icons' pictures; it is drawn under them, where it can move by itself. */
    val apart: Boolean = false,
) {
    /** Whether [face], an icon drawn for this plate, lies on one of its own drawn apart: not a full-color app icon, which has none (015 A1). */
    fun under(face: android.graphics.Bitmap) = apart && kind != PlateKind.NONE && kind != PlateKind.NOTE && face.height != face.width

    /** The plate of an app that declares [category] to the platform. */
    fun forCategory(category: Int): IconPlate = if (!byCategory) this else {
        val c = PlateTones.of(kind, category)
        copy(fillA = c.light, fillB = c.deep, grounds = PlateTones.extremes(kind, c.light, c.deep), byCategory = false)
    }

    /** What the drawn icons depend on: a note is drawn under them later, so only its lines count. */
    val artKey: String = (if (apart) "ap2." else "") + when (kind) {
        PlateKind.NONE -> "L" + hex(line) + (if (light) "l" else "d") + grounds.joinToString("") { hex(it) } + coloredKey()
        PlateKind.NOTE -> "N" + hex(line) + (if (light) "l" else "d") + (if (shape == PlateShape.HEXAGON) "h" else "") + grounds.joinToString("") { hex(it) }
        else -> kind.id + "." + shape.id + (if (byCategory) ".cat" else "") + (if (fringe1 != 0) "," + hex(fringe1) + "," + hex(fringe2) else "") + listOf(line, fillA, fillB, edge, under).joinToString("") { "," + hex(it) } + grounds.joinToString("") { hex(it) } + coloredKey()
    }
    /** What is added when they are put on screen. "" without a plate. */
    val layerKey: String = when (kind) {
        PlateKind.NONE -> ""
        PlateKind.NOTE -> "|note;" + shape.id + ";" + note!!.key
        else -> "|plate"
    }
    private fun hex(c: Int) = Integer.toHexString(c)
    private fun coloredKey() = if (colored.isEmpty()) "" else colored.joinToString("", ";h") { hex(it) }
}

/** Task 015 D: how the notes look: [colors] in the pattern's order (one for Paper and Yellow), [plain] for the fold, [seed] for Random. */
data class NoteLook(val mode: NoteMode, val colors: List<Int>, val plain: Int, val line: Int, val dark: Boolean, val seed: Int) {
    val key = mode.name + (if (mode == NoteMode.RANDOM) seed.toString() else "") + (colors + plain + line).joinToString("") { "," + Integer.toHexString(it) }

    /** Which of [colors] an entry has: by its place (D1's rule), or by its own identity. */
    fun color(place: Int, id: String): Int = when (mode) {
        NoteMode.PATTERNED -> place.mod(colors.size)
        NoteMode.RANDOM -> {
            var h = -0x340d631b7bdddcdbL // FNV-1a, 64 bits, over the seed and the entry's id
            fun add(v: Int) { h = (h xor v.toLong()) * 0x100000001b3L }
            add(seed); add(seed ushr 16); for (c in id) add(c.code)
            ((h xor (h ushr 32)) ushr 7).toInt().mod(colors.size)
        }
        else -> 0
    }
}

object Plates {
    /** D1: the tilts row by row, in degrees clockwise. */
    val TILTS = floatArrayOf(-4f, 3f, -2f, 5f, -3f, 2f, -5f)
    fun tilt(place: Int) = TILTS[place.mod(TILTS.size)]

    /** A3: how much wider a plate is than the icon it replaces: 38 dp on Home, where the icon has 34.5 dp at the default size step. */
    const val GROW = 38f / 34.5f
    /** A1: a full-color icon's share of the note's side. */
    const val FULL_ON_NOTE = 0.62f
    /** A3: the line art's share of the plate's width. */
    fun lineShare(p: IconPlate) = when (p.kind) {
        PlateKind.LENS, PlateKind.ORB, PlateKind.TILE -> 20f / 36f
        PlateKind.CELL -> 20f / 38f
        PlateKind.EARED -> 18f / 40f
        else -> if (p.shape == PlateShape.HEXAGON) 0.56f else 0.60f
    }
    /** 016 C1, C4: how far below the plate's middle the line art sits, as a share of its width: the ears need the room above. */
    fun lineDrop(p: IconPlate) = if (p.kind != PlateKind.EARED) 0f else if (p.shape == PlateShape.EARED) 5f / 40f else EARED_BODY_Y - 0.5f
    /** 016 C4: on a chosen shape the eared tile's body is this share of the plate, its middle at [EARED_BODY_Y]. */
    const val EARED_BODY = 0.8f
    const val EARED_BODY_Y = 0.59f

    // C2: opacities found ahead of time (PlatesTest finds them again).
    /** Black under Default's dark frosted plate: its white icon color reaches 3:1 over a white wallpaper. */
    const val DEFAULT_FROST_UNDER = 12

    /** D2's table: paper, yellow, pink, blue, green; then the lines. */
    private val LIGHT_NOTES = intArrayOf(0xFFF8F5EC.toInt(), 0xFFF7E27A.toInt(), 0xFFF6B6C8.toInt(), 0xFFA9D4F2.toInt(), 0xFFB9E3A4.toInt())
    private val DARK_NOTES = intArrayOf(0xFF26231D.toInt(), 0xFF5C4D12.toInt(), 0xFF5E2B3A.toInt(), 0xFF1F4560.toInt(), 0xFF2F4F24.toInt())
    private const val LIGHT_NOTE_LINES = 0xFF1A1A1A.toInt()
    private const val DARK_NOTE_LINES = 0xFFF3F0E7.toInt()

    /** The kind in use for the setting's value [id] ("" or unknown: the theme's own). */
    fun kind(t: Theme, id: String): PlateKind = PlateKind.fromId(id) ?: t.plates.own

    fun noteMode(noteColor: String, random: Boolean): NoteMode = when (noteColor) {
        "yellow" -> NoteMode.YELLOW
        "mixed" -> if (random) NoteMode.RANDOM else NoteMode.PATTERNED
        else -> NoteMode.PAPER
    }

    /**
     * C2: what can lie behind a see-through plate: Home's veil over a white and over a black wallpaper, each at the strength used
     * there (or the cover), and the scrims and surfaces of the other places icons are shown.
     */
    fun below(t: Theme): List<Int> {
        val c = t.colors; val w = Legibility.WALLPAPERS
        val home = t.look.cover?.let { listOf(it) } ?: listOf(
            Contrast.over(Contrast.withAlpha(c.homeVeil, if (t.look.veilOnLight >= 0) t.look.veilOnLight else 0x8C), w[0]),
            Contrast.over(Contrast.withAlpha(c.homeVeil, if (t.look.veilOnDark >= 0) t.look.veilOnDark else 0x40), w[1]))
        return (home + Legibility.over(c.scrimList, w) + Legibility.over(c.scrimPanel, w) + Legibility.over(c.sheet, w) + c.sheetSolid + c.pickerBackground).distinct()
    }

    /** [fill] with [under] of black below it, over each of [below]. */
    fun ground(fill: Int, under: Int, below: List<Int>): List<Int> = below.map { Contrast.over(fill, Contrast.over(Contrast.withAlpha(0, under), it)) }.distinct()

    /**
     * Answer 016 §1: the grounds of lines with a hue of their own where nothing but the page or a row's panel is behind them: the theme's
     * screen, sheet and raised surface, opaque, and in Skeuomorphic its leather. Empty where the theme covers the wallpaper.
     */
    fun lineGrounds(t: Theme): List<Int> = if (t.look.cover != null) emptyList() else
        (listOf(t.colors.background, t.colors.sheetSolid, t.colors.surface).map { it or (0xFF shl 24) } + t.look.materials?.leather?.grounds().orEmpty()).distinct()

    /** The plate with the theme's icon color on nothing: with None, and for the dot button (A2). */
    fun none(t: Theme): IconPlate {
        val grounds = listOfNotNull(t.look.cover)
        return IconPlate(PlateKind.NONE, PlateShape.CIRCLE, line("icon lines, no plate", t.colors.iconColor, grounds), t.dark, grounds)
    }

    private fun line(name: String, c: Int, grounds: List<Int>) = if (grounds.isEmpty()) c else Legibility.fit(name, c, grounds, Legibility.MARK)

    /** The plate for a theme and the settings' values: [plate] and [shape] as stored ("" = the theme's own). */
    fun of(t: Theme, plate: String, shape: String, noteColor: String, random: Boolean, seed: Int): IconPlate {
        val kind = kind(t, plate)
        if (kind == PlateKind.NONE) return none(t).copy(colored = lineGrounds(t))
        val chosen = PlateShape.fromId(shape)
        // A sticky note keeps its sharp corners as a square (B2).
        val s = if (chosen == null || (kind == PlateKind.NOTE && chosen == PlateShape.SQUARE)) kind.shape else chosen
        val p = t.plates; val icon = t.colors.iconColor
        fun lighter(line: Int, grounds: List<Int>) = Contrast.luminance(line) > grounds.maxOf { Contrast.luminance(it) }
        return when (kind) {
            PlateKind.DISC -> {
                val g = ground(p.discFill, p.discUnder, below(t))
                val l = line("icon lines on the disc", p.discLine ?: icon, g)
                IconPlate(kind, s, l, lighter(l, g), g, p.discFill, p.discFill, p.discEdge, 1f, p.discUnder)
            }
            PlateKind.OUTLINE -> none(t).copy(kind = kind, shape = s, edge = p.outline, edgeUnits = 1.5f, colored = lineGrounds(t))
            PlateKind.FROSTED -> {
                val b = below(t)
                val g = (ground(p.frostA, p.frostUnder, b) + ground(p.frostB, p.frostUnder, b)).distinct()
                val l = line("icon lines on the frosted plate", icon, g)
                IconPlate(kind, s, l, lighter(l, g), g, p.frostA, p.frostB, p.frostEdge, 1f, p.frostUnder)
            }
            PlateKind.NOTE -> {
                val table = if (t.dark) DARK_NOTES else LIGHT_NOTES
                val lines = if (t.dark) DARK_NOTE_LINES else LIGHT_NOTE_LINES
                val mode = noteMode(noteColor, random)
                val plain = if (p.paperNotes) table[0] else t.colors.surface or (0xFF shl 24)
                val colors = when (mode) { NoteMode.PAPER -> listOf(plain); NoteMode.YELLOW -> listOf(table[1]); else -> table.drop(1) }
                val l = line("icon lines on the notes", if (mode == NoteMode.PAPER && !p.paperNotes) icon else lines, colors)
                IconPlate(kind, s, l, lighter(l, colors), colors, note = NoteLook(mode, colors, plain, l, t.dark, if (mode == NoteMode.RANDOM) seed else 0))
            }
            PlateKind.NONE -> none(t)
            else -> five(t, kind, s)
        }
    }

    // ------------------------------------------------------------------ task 016 C

    private const val WHITE = 0xFFFFFFFF.toInt()
    private fun alpha(c: Int, percent: Int) = Contrast.withAlpha(c, Math.round(percent * 2.55f))

    /** The five plates of task 016: in their own theme as C1 draws them, elsewhere in the borrowing theme's colors (C3). */
    private fun five(t: Theme, kind: PlateKind, s: PlateShape): IconPlate {
        val p = t.plates; val own = p.own == kind; val icon = t.colors.iconColor
        val sheet = (p.sheet ?: t.colors.sheetSolid) or (0xFF shl 24)
        val accent = (p.accent ?: t.colors.accent) or (0xFF shl 24)
        fun plate(line: Int, light: Boolean, grounds: List<Int>, a: Int, b: Int, edge: Int = 0, units: Float = 0f) =
            IconPlate(kind, s, line, light, grounds, a, b, edge, units)
        return when (kind) {
            PlateKind.LENS -> {
                val fill = alpha(WHITE, if (t.dark) 4 else 40); val below = below(t)
                // 015 C2: black under the fill where the lines would not read, found once and remembered.
                val under = if (!t.dark || ground(fill, 0, below).all { Contrast.ratio(icon, it) >= Legibility.MARK }) 0
                    else ColorMemo.get("lens:" + Integer.toHexString(icon) + below.joinToString("") { "," + Integer.toHexString(it) }) {
                        (1..255).firstOrNull { u -> ground(fill, u, below).all { Contrast.ratio(icon, it) >= Legibility.MARK } } ?: 0 }
                val g = ground(fill, under, below); val l = line("icon lines on the lens ring", icon, g)
                val f = p.fringes ?: (alpha(accent, 60) to alpha(accent, 35))
                plate(l, t.dark, g, fill, fill, alpha(icon, 90), 1.5f).copy(under = under, fringe1 = f.first, fringe2 = f.second)
            }
            PlateKind.EARED -> if (own) {
                val fill = if (t.dark) 0xFF4A382E.toInt() else 0xFFFBF5EA.toInt()
                val l = line("icon lines on the eared tile", if (t.dark) 0xFFF3E6D5.toInt() else 0xFF3A2A22.toInt(), listOf(fill))
                plate(l, t.dark, listOf(fill), fill, fill, if (t.dark) 0xFFD2BFAB.toInt() else 0xFF3A2A22.toInt(), 1.6f)
            } else plate(line("icon lines on the eared tile", icon, listOf(sheet)), Contrast.luminance(icon) > Contrast.luminance(sheet), listOf(sheet), sheet, sheet, icon, 1.6f)
            else -> {
                if (own && kind == PlateKind.CELL) {
                    val a = 0xFFC9A59F.toInt(); val b = 0xFF8A6058.toInt(); val g = PlateTones.extremes(kind, a, b)
                    return plate(line("icon lines on the hexagon cell", 0xFF1F1712.toInt(), g), false, g, a, b)
                }
                if (own) { // colored by category: the union of all of them stands for the grounds
                    val all = PlateTones.all(kind); val gray = all.last()
                    val g = all.flatMap { PlateTones.extremes(kind, it.light, it.deep) }.let { l -> listOf(l.minBy { Contrast.luminance(it) }, l.maxBy { Contrast.luminance(it) }) }
                    Legibility.note("icon lines by category", WHITE, WHITE, g, Legibility.MARK)
                    return plate(WHITE, true, g, gray.light, gray.deep).copy(byCategory = true)
                }
                fun tones(a: Int): Pair<Int, Int> = if (kind == PlateKind.CELL) Contrast.blend(a, sheet, if (t.dark) 0.30f else 0.15f) to a else Contrast.blend(a, WHITE, 0.45f) to a
                fun worst(l: Int, a: Int) = tones(a).let { (x, y) -> PlateTones.extremes(kind, x, y) }.minOf { Contrast.ratio(l, it) }
                val l = listOf(icon, p.iconOther ?: icon).maxByOrNull { worst(it, accent) }!! or (0xFF shl 24)
                val a = if (worst(l, accent) >= Legibility.MARK) accent else ColorMemo.get("plate:${kind.id}:" + listOf(l, accent, sheet).joinToString(",") { Integer.toHexString(it) }) {
                    // C3: the plate's accent moves away from the line, by the smallest step that passes, keeping its hue.
                    Tones.away(accent, darker = Contrast.luminance(l) > 0.18) { worst(l, it) >= Legibility.MARK }
                }
                val (x, y) = tones(a); val g = PlateTones.extremes(kind, x, y)
                Legibility.note("icon lines on the ${kind.id}", l, l, g, Legibility.MARK)
                plate(l, Contrast.luminance(l) > g.maxOf { Contrast.luminance(it) }, g, x, y)
            }
        }
    }

    // ------------------------------------------------------------------ geometry, on a plate one unit wide, centered at 0

    /** How far [s] reaches from its center along the 45° diagonal, as a share of its width. */
    fun diagonal(s: PlateShape): Float = when (s) {
        PlateShape.CIRCLE -> 0.5f
        PlateShape.SQUIRCLE -> 0.5f * 0.840896f * SQRT2
        PlateShape.HEXAGON -> 0.326389f * SQRT2 // the lower right side, from (75%, 97%) to (100%, 50%)
        PlateShape.SQUARE -> 0.5f * SQRT2 - (SQRT2 - 1) * 3f / 36f
        PlateShape.ROUNDED -> 0.5f * SQRT2 - (SQRT2 - 1) * 11f / 36f
        PlateShape.SHARP -> 0.5f * SQRT2
        PlateShape.BEVELED -> 0.5f * SQRT2 - (SQRT2 - 1) * 9f / 36f
        PlateShape.EARED -> 0.5f // never a note's
    }

    /** D1: where the fold's line crosses that diagonal, for a note 38 units wide: 5 units in, or 12 along each side of a square. */
    fun foldAt(s: PlateShape): Float = diagonal(s) - (if (s == PlateShape.SHARP) 12f / SQRT2 else 5f) / 38f

    val SQRT2 = sqrt(2f)
}
