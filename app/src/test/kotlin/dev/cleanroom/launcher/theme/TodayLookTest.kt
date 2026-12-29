package dev.cleanroom.launcher.theme

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 014 T1: `look-r25.tsv` holds every value of every theme as they were before the themes got their second variant (written by the
 * code of commit 1da0554). Today's variants must still have them, with the theme's own accent. Wallpaper tint is worked out from
 * the wallpaper, so there the legibility rule may move a color; the changes are listed in DECISIONS.
 */
class TodayLookTest {
    private fun flat(o: Any, prefix: String, out: MutableMap<String, String>) {
        for (f in o.javaClass.declaredFields) {
            if (java.lang.reflect.Modifier.isStatic(f.modifiers)) continue
            f.isAccessible = true
            val v = f.get(o)
            if (v != null && v.javaClass.name.startsWith("dev.cleanroom") && !v.javaClass.isEnum) flat(v, prefix + f.name + ".", out)
            else out[prefix + f.name] = if (v is Int && f.name != "weight" && f.name != "bundledRes" && !f.name.startsWith("veilOn")) "#%08x".format(v) else v?.toString() ?: "null"
        }
    }

    private val golden = javaClass.getResource("/look-r25.tsv")!!.readText().lines().filter { it.isNotEmpty() }.map { it.split('\t') }
    private fun values(name: String) = golden.filter { it[0] == name }.associate { it[1] to it[2] }
    private fun differences(name: String, t: Theme): Map<String, Pair<String, String?>> {
        val now = HashMap<String, String>().also { flat(t, "", it) }
        val before = values(name)
        assertTrue(name, before.size > 80)
        return before.filter { now[it.key] != it.value }.mapValues { it.value to now[it.key] }
    }

    @Test fun todaysVariantsAreUnchanged() {
        val today = mapOf(Themes.DEFAULT to true, Themes.DAYLIGHT to false, Themes.NIGHT to true, Themes.PURE_BLACK to true, Themes.PAPER to false, Themes.FROSTED_GLASS to true)
        for ((s, dark) in today) {
            assertTrue(s.id, (s.defaultMode == LightDark.DARK) == dark)
            // Task 024 F4: Pure black's dot button alone has changed.
            val button = if (s == Themes.PURE_BLACK) setOf("colors.dotDisc", "colors.dotRing", "colors.dotSymbol", "look.dotMark") else emptySet()
            val d = differences(s.id, s.resolve(dark, null, null)) - button
            assertTrue("${s.id}: $d", d.isEmpty())
        }
    }

    @Test fun wallpaperTintOnlyMovesTexts() {
        val may = setOf("colors.textSecondary", "colors.homeTextSecondary", "colors.homePreview", "colors.stripText", "colors.accent", "colors.homeAccent", "colors.link", "colors.dotRing",
            "colors.dotDisc", "colors.switchThumbOn", "colors.switchTrackOn", "colors.tileSelected", "colors.textHint", "colors.switchThumbOff", "look.previewTime")
        for ((n, c) in listOf("red" to 0xFFC62828.toInt(), "blue" to 0xFF1E4FC2.toInt(), "white" to -1, "black" to 0xFF000000.toInt())) {
            val d = differences("wallpaper_tint/$n", Themes.WALLPAPER_TINT.resolve(true, WallpaperTones(c, null, null, false)))
            println("$n: $d")
            assertTrue("$n: ${d.keys - may}", (d.keys - may).isEmpty())
        }
    }
}
