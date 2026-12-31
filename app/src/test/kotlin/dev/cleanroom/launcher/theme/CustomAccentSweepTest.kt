package dev.cleanroom.launcher.theme

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Task 028: any color can be picked, so every place the accent is used must stay readable for all of them: a dense grid of
 * colors over every theme and variant that uses the accent, resolved by the themes' own functions. Limits as in 014 E:
 * text 4.5:1, large marks and controls 3:1.
 */
class CustomAccentSweepTest {
    private val specs get() = Themes.ALL.filter { !it.debugOnly && it.accentRule == AccentRule.FOLLOWS }
    private fun variants(s: ThemeSpec) = s.only?.let { listOf(it) } ?: listOf(false, true)

    /** Hue every 10 degrees, five saturations, lightness every 5 %; then the grays one by one and the corners of the color cube. */
    private val grid: List<Int> by lazy {
        val out = LinkedHashSet<Int>()
        for (h in 0 until 360 step 10) for (s in listOf(0.25f, 0.5f, 0.75f, 1f)) for (l in 1..19) out += Contrast.hsl(h.toFloat(), s, l / 20f)
        for (g in 0..255) out += (0xFF shl 24) or (g * 0x010101)
        for (r in listOf(0, 255)) for (g in listOf(0, 255)) for (b in listOf(0, 255)) out += (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        out.toList()
    }

    private class Use(val name: String, val color: Int, val grounds: List<Int>, val target: Double)

    /** Every place a resolved theme draws with a color that comes from the accent, with what lies under it. */
    private fun uses(t: Theme): List<Use> {
        val c = t.colors; val out = ArrayList<Use>()
        fun use(name: String, color: Int, grounds: List<Int>, target: Double) { out += Use(name, color, grounds, target) }
        val screen = c.background
        val surfaces = listOf(c.background, c.sheet, c.sheetSolid, c.surface, c.panelCard ?: c.surface, c.card, c.hintCard, c.field)
            .flatMap { Legibility.over(it, Legibility.WALLPAPERS) }.distinct() + HomeKit.cardColor(t)
        // Settings, sheets, cards: values, headings, links, the text buttons.
        use("accent as text on surfaces", c.accent, surfaces, Legibility.TEXT)
        use("link", c.link, listOf(c.background, c.sheetSolid), Legibility.TEXT)
        use("text on the accent", c.onAccent, listOf(c.accent), Legibility.TEXT)
        val control = c.switchThumbOn!!
        use("switches, check boxes, radio buttons", control, listOf(screen, HomeKit.cardColor(t), c.sheetSolid), Legibility.MARK)
        use("check mark in a filled box", screen, listOf(control), Legibility.MARK)
        // Home, the app list and search.
        val home = HomeKit.homeGrounds(t); val list = Legibility.over(c.scrimList, Legibility.WALLPAPERS)
        val m = t.look.materials
        fun span(g: List<Int>) = listOf(g.minBy { Contrast.luminance(it) }, g.maxBy { Contrast.luminance(it) })
        val rows = m?.leather?.grounds() ?: m?.row?.let { r -> span(home.flatMap { r.grounds(it) }) }.orEmpty()
        val strip = m?.strip?.let { s -> span((home + list).flatMap { s.grounds(it) }) }.orEmpty()
        val plate = t.look.plate?.let { Legibility.over(it.fill, list + home) }.orEmpty()
        val marks = home + list + rows + strip + plate
        use("sublines and section letters in the list", c.homeAccent, list, Legibility.TEXT)
        use("marks on Home (unread, strip, clock, dot)", t.markAccent, marks, Legibility.MARK)
        use("strip letter at rest", t.look.stripAtRest ?: t.markAccent, list + strip, Legibility.MARK)
        use("letter in the strip's bubble", c.bubbleText, listOf(t.markAccent), Legibility.MARK)
        use("clock's colon", t.colonColor, home, Legibility.MARK)
        t.look.star?.let { use("strip star", it, home + list + strip, Legibility.MARK) }
        use("selected letter", c.stripTextActive, marks, Legibility.MARK)
        t.look.previewTime?.let { use("preview's time", it, home + list, Legibility.TEXT) }
        use("swipe sign's symbol on its disc", c.onAccent, listOf(c.homeAccent), Legibility.MARK)
        // The dot button's symbol.
        val button = m?.button?.let { b -> home.flatMap { b.grounds(it) } } ?: Legibility.over(c.dotDisc, home)
        use("dot button symbol", c.dotSymbol, button, Legibility.MARK)
        use("text on a chosen tile", c.textPrimary, listOf(Contrast.over(c.tileSelected, c.background), Contrast.over(c.tileSelected, c.sheetSolid)), Legibility.TEXT)
        return out
    }

    /** The pairs of 014 E3 (what the debug list shows), with every kind of icon plate (015, 016 C). */
    private fun listed(spec: ThemeSpec, dark: Boolean, color: Int, checked: Boolean): List<Legibility.Pair> {
        val l = ArrayList<Legibility.Pair>()
        Legibility.record(l) {
            val t = spec.resolve(dark, null, color, checked = checked)
            for (k in PlateKind.entries) for (n in if (k == PlateKind.NOTE) listOf("", "yellow", "mixed") else listOf("")) Plates.of(t, k.id, "", n, false, 0)
        }
        return l
    }

    private fun sweep(colors: List<Int>, plates: Boolean, checked: Boolean = true): String {
        val worst = HashMap<String, Triple<Double, Int, Int>>() // lowest ratio, its color, how many fail
        for (spec in specs) for (dark in variants(spec)) for (color in colors) {
            val t = spec.resolve(dark, null, color, checked = checked)
            fun check(name: String, c: Int, grounds: List<Int>, target: Double) {
                val r = grounds.minOf { Contrast.ratio(c, it) }
                if (r >= target) return
                val key = "${spec.id}/${if (dark) "dark" else "light"} $name (target $target)"
                val old = worst[key]
                worst[key] = if (old == null || r < old.first) Triple(r, color, (old?.third ?: 0) + 1) else Triple(old.first, old.second, old.third + 1)
            }
            for (u in uses(t)) check(u.name, u.color, u.grounds, u.target)
            if (plates) for (p in listed(spec, dark, color, checked)) if (!p.ok) check("014 E3: ${p.name}", p.color, listOf(p.ground), p.target)
        }
        return worst.entries.sortedBy { it.key }.joinToString("\n") { "${it.key}: ${it.value.third} colors, worst ${"%.2f".format(it.value.first)} at ${CustomAccent.format(it.value.second)}" }
    }

    @Test fun nineThemesUseTheAccent() = assertTrue("${specs.map { it.id }}", specs.size == 9)

    @Test fun everyColorReadsWhereverTheAccentIsUsed() {
        ColorMemo.clear()
        val bad = sweep(grid, plates = false)
        println("swept ${grid.size} colors, ${specs.sumOf { variants(it).size }} theme variants")
        assertTrue(bad, bad.isEmpty())
    }

    /** The plates' pairs cost more, so a thinner grid, plus the task's ten colors. */
    @Test fun theListOfPairsHasNoFailure() {
        val ten = listOf("#FF0000", "#00FF00", "#0000FF", "#FFFF00", "#00FFFF", "#FF00FF", "#7A4B2A", "#000000", "#FFFFFF", "#808080").map { CustomAccent.parse(it)!! }
        val thin = grid.filterIndexed { i, _ -> i % 9 == 0 } + ten
        val bad = sweep(thin, plates = true)
        assertTrue(bad, bad.isEmpty())
    }

    /** Answer 024: every fixed color of the accent setting, the Mono ones too, over the same wallpapers. */
    @Test fun everyFixedColorReadsToo() {
        ColorMemo.clear()
        val colors = Accents.ALL.map { it.color }
        val bad = sweep(colors, plates = true)
        assertTrue(bad, bad.isEmpty())
        // Without the checks the same colors fail, in the two places of question 1 only.
        val without = sweep(colors, plates = true, checked = false)
        println(without)
        for (case in listOf("glass/dark marks on Home", "skeuomorphic/dark text on a chosen tile", "cat_cafe/dark text on a chosen tile")) assertTrue("$case in $without", case in without)
    }
}
