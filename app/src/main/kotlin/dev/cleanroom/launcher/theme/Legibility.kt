package dev.cleanroom.launcher.theme

import com.google.ux.material.libmonet.hct.Hct
import com.google.ux.material.libmonet.utils.ColorUtils
import kotlin.math.max
import kotlin.math.min

/**
 * Task 014 E: the one legibility rule for every color the launcher computes. A color that reaches its target on all its grounds
 * is used unchanged; otherwise its tone moves by the smallest step, lighter or darker, that does; the hue stays and the chroma
 * is kept as far as the new tone allows. Tone and hue are those of the color library (module :color).
 *
 * Results are remembered in [ColorMemo] and stored with the settings, so a start needs neither the search nor the library.
 */
object Legibility {
    const val TEXT = 4.5
    /** Large text, icon lines, marks and controls. */
    const val MARK = 3.0
    /** Paper's body text (008 A6). */
    const val PAPER = 7.0

    /** One checked pair, for the debug list (014 E3). [note]: why a pair is not moved (an icon drawn as its pack draws it). */
    class Pair(val name: String, val from: Int, val color: Int, val ground: Int, val target: Double, val note: String = "") {
        val ratio get() = Contrast.ratio(color, ground)
        val moved get() = from != color
        val ok get() = note.isNotEmpty() || ratio >= target
    }

    /** Collects pairs while the debug list is being made; null otherwise. Only the thread that set it adds to it. */
    private val recorder = ThreadLocal<MutableList<Pair>?>()
    /** Nothing is recorded in normal use: this keeps the check to one field read. */
    @Volatile private var recording = false

    fun <T> record(into: MutableList<Pair>, f: () -> T): T {
        recorder.set(into); recording = true
        try { return f() } finally { recorder.set(null); recording = false }
    }

    fun note(name: String, from: Int, color: Int, grounds: List<Int>, target: Double, why: String = "") {
        if (!recording) return
        val r = recorder.get() ?: return
        // The ground that reads worst stands for the pair.
        val g = grounds.minByOrNull { Contrast.ratio(color, it) } ?: return
        r += Pair(name, from, color, g, target, why)
    }

    fun passes(c: Int, grounds: List<Int>, target: Double) = grounds.all { Contrast.ratio(c, it) >= target }

    /** [color] moved as above; null when no tone reaches [target] on every ground. [grounds] are opaque. */
    fun fitOrNull(color: Int, grounds: List<Int>, target: Double): Int? {
        val c = color or (0xFF shl 24)
        if (passes(c, grounds, target)) return c
        val key = StringBuilder(24 + 7 * grounds.size).append(hex(c)).append('@').append((target * 10).toInt())
        for (g in grounds.map { it or (0xFF shl 24) }.distinct().sorted()) key.append(',').append(hex(g))
        val r = ColorMemo.get(key.toString()) { Tones.search(c, grounds, target) ?: ColorMemo.NONE }
        return if (r == ColorMemo.NONE) null else r
    }

    /** [fitOrNull], or the end (white or black) that reads better when no tone reaches the target. Recorded as [name]. */
    fun fit(name: String, color: Int, grounds: List<Int>, target: Double = TEXT): Int {
        val r = fitOrNull(color, grounds, target)
            ?: listOf(Contrast.OPAQUE_WHITE, Contrast.OPAQUE_BLACK).maxByOrNull { e -> grounds.minOf { Contrast.ratio(e, it) } }!!
        note(name, color or (0xFF shl 24), r, grounds, target)
        return r
    }

    /**
     * Answer 016 §1: [fitOrNull], or the tone of the same hue whose lowest contrast is the highest when none reaches the target.
     * Recorded once for every ground.
     */
    fun fitLines(name: String, color: Int, grounds: List<Int>, target: Double = MARK): Int {
        val c = color or (0xFF shl 24)
        val r = fitOrNull(c, grounds, target)
            ?: ColorMemo.get(grounds.joinToString(",", "best:" + hex(c) + "@") { hex(it) }) { Tones.best(c, grounds) }
        for (g in grounds) note(name, c, r, listOf(g), target)
        return r
    }

    /** [surface] (see-through or opaque) as it looks over each of [below]. */
    fun over(surface: Int, below: List<Int>): List<Int> = below.map { Contrast.over(surface, it) }.distinct()

    val WALLPAPERS = listOf(Contrast.OPAQUE_WHITE, Contrast.OPAQUE_BLACK)

    private fun hex(c: Int) = Integer.toHexString(c and 0xFFFFFF)
}

/** Everything that touches the color library; loaded only when a result is not in [ColorMemo]. */
internal object Tones {
    private const val STEP = 0.1
    /** Below this chroma a color has no hue worth keeping. */
    private const val GRAY = 10.0
    private const val HUE_LIMIT = 4.5

    fun search(c: Int, grounds: List<Int>, target: Double): Int? {
        val from = Hct.fromInt(c)
        val lums = grounds.map { Contrast.luminance(it) }
        val lo = lums.min(); val hi = lums.max()
        // The luminance follows from the tone alone, so tones that cannot pass are skipped without solving for a color.
        fun mayPass(tone: Double): Boolean {
            val y = ColorUtils.yFromLstar(tone) / 100.0
            fun r(l: Double) = (max(l, y) + 0.05) / (min(l, y) + 0.05)
            return r(lo) >= target - 0.15 && r(hi) >= target - 0.15 && lums.all { r(it) >= target - 0.15 }
        }
        var first: Int? = null
        var d = STEP
        while (d <= 100.0 + STEP) {
            for (tone in doubleArrayOf(from.tone + d, from.tone - d)) {
                val t = tone.coerceIn(0.0, 100.0)
                if ((tone > 100.0 + STEP) || (tone < -STEP) || !mayPass(t)) continue
                val x = tone(from.hue, from.chroma, t)
                if (!Legibility.passes(x, grounds, target)) continue
                // Near black and white eight bits per channel are coarse: a tone whose rounding turns the hue is passed over.
                if (from.chroma < GRAY || Hct.fromInt(x).let { it.chroma < GRAY || gap(it.hue, from.hue) <= HUE_LIMIT }) return x
                if (first == null) first = x
            }
            d += STEP
        }
        return first
    }

    /** [c] with its tone moved [darker] or lighter by the smallest step (0.1) for which [passes] holds; the end of the scale when none does. */
    fun away(c: Int, darker: Boolean, passes: (Int) -> Boolean): Int {
        val from = Hct.fromInt(c); val sign = if (darker) -1.0 else 1.0
        fun at(d: Double) = tone(from.hue, from.chroma, (from.tone + sign * d).coerceIn(0.0, 100.0))
        // Whole steps first, then back in tenths: the contrast only grows with the distance.
        var d = 1.0
        while (d <= 100.0 && !passes(at(d))) d += 1.0
        var f = d - 0.9
        while (f < d - 0.05 && !passes(at(f))) f += 0.1
        return at(f)
    }

    /** [c] at the tone whose lowest contrast against [grounds] is the highest. */
    fun best(c: Int, grounds: List<Int>): Int {
        val from = Hct.fromInt(c)
        return (0..200).map { tone(from.hue, from.chroma, it / 2.0) }.maxByOrNull { x -> grounds.minOf { Contrast.ratio(x, it) } }!!
    }

    private fun gap(a: Double, b: Double): Double = kotlin.math.abs(a - b).let { if (it > 180) 360 - it else it }

    /** The color of [hue] and [chroma] at [tone]; the library lowers the chroma where the tone does not allow it. */
    fun tone(hue: Double, chroma: Double, tone: Double): Int = Hct.from(hue, chroma, tone).toInt()

    fun hct(c: Int): DoubleArray = Hct.fromInt(c).let { doubleArrayOf(it.hue, it.chroma, it.tone) }
}

/**
 * Results of color calculations, kept in memory and stored as one string with the settings (014 D3: the first frame waits for no
 * calculation). A key names everything its result depends on, so entries never go stale; [VERSION] changes with the rule.
 */
object ColorMemo {
    /** Stands for "no color" (alpha 0 never is a result). */
    const val NONE = 0
    private const val VERSION = "1"
    private const val MAX = 400
    private val map = object : LinkedHashMap<String, Int>(64, 0.75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<String, Int>?) = size > MAX
    }
    @Volatile var dirty = false
        private set
    /** How many results were calculated in this process (debug output, tests). */
    @Volatile var calculated = 0
        private set

    private val unkept = ThreadLocal<Boolean>()
    /** Task 028: what [f] works out on this thread is not kept: the colors a dragging finger passes would push out the ones in use. */
    fun <T> passing(f: () -> T): T {
        val before = unkept.get()
        unkept.set(true)
        try { return f() } finally { unkept.set(before) }
    }

    fun get(key: String, calc: () -> Int): Int {
        synchronized(map) { map[key]?.let { return it } }
        val v = calc()
        if (unkept.get() == true) return v
        synchronized(map) { map[key] = v; dirty = true; calculated++ }
        return v
    }

    fun load(s: String?) {
        if (s == null || !s.startsWith("$VERSION;")) return
        synchronized(map) {
            for (e in s.split(';')) {
                val eq = e.indexOf('=')
                if (eq > 0) map[e.substring(0, eq)] = try { Integer.parseUnsignedInt(e.substring(eq + 1), 16) } catch (_: NumberFormatException) { continue }
            }
        }
    }

    fun save(): String = synchronized(map) {
        dirty = false
        map.entries.joinToString(";", "$VERSION;") { it.key + "=" + Integer.toHexString(it.value) }
    }

    fun clear() = synchronized(map) { map.clear(); calculated = 0 }
}
