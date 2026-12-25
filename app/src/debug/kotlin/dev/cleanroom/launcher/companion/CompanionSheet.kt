package dev.cleanroom.launcher.companion

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import dev.cleanroom.launcher.LauncherApp
import dev.cleanroom.launcher.theme.CompanionColors
import dev.cleanroom.launcher.theme.Contrast
import dev.cleanroom.launcher.theme.Theme
import dev.cleanroom.launcher.theme.Themes
import java.io.File
import java.util.Locale

/** Task 018 I: every companion and every cat picture in a theme and variant, each with the contrast of its main color or edge. */
internal object CompanionSheet {
    /** [which]: "all", "<theme>/<light|dark>" or "own" (each theme's own, both variants). */
    fun write(app: LauncherApp, which: String, say: (String) -> Unit) {
        val dir = File(app.filesDir, "companion").apply { mkdirs() }
        for (spec in Themes.ALL) for (dark in spec.only?.let { listOf(it) } ?: listOf(false, true)) {
            val name = "${spec.id}/${if (dark) "dark" else "light"}"
            if (spec.debugOnly || (which != "all" && which != name)) continue
            val t = app.themes.variant(spec, dark, "")
            File(dir, name.replace('/', '-') + ".png").outputStream().use { sheet(app, t, name, say).compress(Bitmap.CompressFormat.PNG, 100, it) }
            say("sheet $name")
        }
        say("sheets done")
    }

    private fun sheet(app: LauncherApp, t: Theme, name: String, say: (String) -> Unit): Bitmap {
        val d = app.resources.displayMetrics.density
        val grounds = CompanionColors.grounds(t)
        val ends = listOf(grounds.first(), grounds.last()).let { g -> listOf(g.minBy { Contrast.luminance(it) }, g.maxBy { Contrast.luminance(it) }) }
        val cell = 72f * d
        val cols = 10
        val cats = CatPose.entries.flatMap { p -> (0 until p.pictures).map { p to it } }
        val catRows = (cats.size + cols - 1) / cols
        val band = cell * (1 + catRows) + 24f * d
        val b = Bitmap.createBitmap((cell * cols).toInt(), (band * 2).toInt(), Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 9f * d; textAlign = Paint.Align.CENTER }
        var worst = 99.0
        val inks = CompanionKind.entries.associateWith { CompanionColors.of(it, t) }
        for ((half, ground) in ends.withIndex()) {
            val top = band * half
            val fill = Paint().apply { color = ground }
            c.drawRect(0f, top, b.width.toFloat(), top + band, fill)
            text.color = if (Contrast.luminance(ground) > 0.3) Contrast.OPAQUE_BLACK else Contrast.OPAQUE_WHITE
            for ((n, k) in CompanionKind.entries.withIndex()) {
                val ink = inks.getValue(k)
                val pics = Pictures(k, ink, d, k.fullDp * d)
                val x = cell * n + (cell - pics.size) / 2f
                for (part in 0 until Art.parts(k)) c.drawBitmap(pics.get(part, 0), x, top + (cell - pics.size) / 2f, null)
                val r = CompanionColors.ratio(k, ink, grounds)
                if (half == 0) { worst = minOf(worst, r); say(String.format(Locale.US, "%s %s: %.2f%s%s", name, k.id, r, if (ink.edge != 0) " edge" else "",
                    if (ink.copy(edge = 0, shadow = 0) != CompanionColors.own(k, t.dark, t.colors.textPrimary)) " moved" else "")) }
                c.drawText(String.format(Locale.US, "%s %.1f%s", k.id, CompanionColors.ratio(k, ink, listOf(ground)), if (ink.edge != 0) " +e" else ""), cell * (n + 0.5f), top + cell - 2f * d, text)
            }
            val pics = Pictures(CompanionKind.CAT, inks.getValue(CompanionKind.CAT), d, CompanionKind.CAT.fullDp * d)
            for ((n, pose) in cats.withIndex()) {
                val x = cell * (n % cols); val y = top + cell * (1 + n / cols) + 12f * d
                c.drawBitmap(pics.get(0, pose.first.ordinal * 4 + pose.second), x + (cell - pics.size) / 2f, y + (cell - pics.size) / 2f - 4f * d, null)
                c.drawText("${pose.first.name.lowercase(Locale.US)} ${pose.second + 1}", x + cell / 2f, y + cell - 2f * d, text)
            }
        }
        say(String.format(Locale.US, "%s: lowest %.2f", name, worst))
        return b
    }
}
