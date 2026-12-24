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
    NOTE("note", PlateShape.SHARP);
    companion object { fun fromId(s: String?) = entries.firstOrNull { it.id == s } }
}

/** Task 015 B2. [offered]: a value of the shape setting; the other two come with their plates only. */
enum class PlateShape(val id: String, val offered: Boolean = true) {
    CIRCLE("circle"), SQUIRCLE("squircle"), SQUARE("square"), HEXAGON("hexagon"),
    /** Frosted's own: a corner radius of 11 units on 36. */ ROUNDED("rounded", false),
    /** The sticky note's own: a square with sharp corners. */ SHARP("sharp", false);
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
) {
    companion object {
        /** A5's values for the dark variants of Default, Night and Glass. */
        fun dark(own: PlateKind, discUnder: Int = 0, frostUnder: Int = 0) = PlateColors(own, discFill = 0x1AFFFFFF, discEdge = 0,
            outline = 0x8CFFFFFF.toInt(), frostA = 0x47FFFFFF, frostB = 0x14FFFFFF, frostEdge = 0x4DFFFFFF, discUnder = discUnder, frostUnder = frostUnder)

        /** A5's values for the light variants of Default, Daylight and Glass. */
        fun light(own: PlateKind, icon: Int) = PlateColors(own, discFill = 0xBFFFFFFF.toInt(), discEdge = 0x242A2A2A,
            outline = Contrast.withAlpha(icon, 0x8C), frostA = 0xCCFFFFFF.toInt(), frostB = 0x8CFFFFFF.toInt(), frostEdge = Contrast.withAlpha(icon, 0x24))

        fun standard(dark: Boolean, icon: Int) = if (dark) dark(PlateKind.NONE, frostUnder = Plates.DEFAULT_FROST_UNDER) else light(PlateKind.NONE, icon)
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
) {
    /** What the drawn icons depend on: a note is drawn under them later, so only its lines count. */
    val artKey: String = when (kind) {
        PlateKind.NONE -> "L" + hex(line) + (if (light) "l" else "d") + grounds.joinToString("") { hex(it) }
        PlateKind.NOTE -> "N" + hex(line) + (if (light) "l" else "d") + (if (shape == PlateShape.HEXAGON) "h" else "") + grounds.joinToString("") { hex(it) }
        else -> kind.id + "." + shape.id + listOf(line, fillA, fillB, edge, under).joinToString("") { "," + hex(it) } + grounds.joinToString("") { hex(it) }
    }
    /** What is added when they are put on screen. "" without a plate. */
    val layerKey: String = when (kind) {
        PlateKind.NONE -> ""
        PlateKind.NOTE -> "|note;" + shape.id + ";" + note!!.key
        else -> "|plate"
    }
    private fun hex(c: Int) = Integer.toHexString(c)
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
    fun lineShare(shape: PlateShape) = if (shape == PlateShape.HEXAGON) 0.56f else 0.60f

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

    /** The plate with the theme's icon color on nothing: with None, and for the dot button (A2). */
    fun none(t: Theme): IconPlate {
        val grounds = listOfNotNull(t.look.cover)
        return IconPlate(PlateKind.NONE, PlateShape.CIRCLE, line("icon lines, no plate", t.colors.iconColor, grounds), t.dark, grounds)
    }

    private fun line(name: String, c: Int, grounds: List<Int>) = if (grounds.isEmpty()) c else Legibility.fit(name, c, grounds, Legibility.MARK)

    /** The plate for a theme and the settings' values: [plate] and [shape] as stored ("" = the theme's own). */
    fun of(t: Theme, plate: String, shape: String, noteColor: String, random: Boolean, seed: Int): IconPlate {
        val kind = kind(t, plate)
        if (kind == PlateKind.NONE) return none(t)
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
            PlateKind.OUTLINE -> none(t).copy(kind = kind, shape = s, edge = p.outline, edgeUnits = 1.5f)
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
    }

    /** D1: where the fold's line crosses that diagonal, for a note 38 units wide: 5 units in, or 12 along each side of a square. */
    fun foldAt(s: PlateShape): Float = diagonal(s) - (if (s == PlateShape.SHARP) 12f / SQRT2 else 5f) / 38f

    val SQRT2 = sqrt(2f)
}
