package dev.cleanroom.launcher.companion

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.view.View
import dev.cleanroom.launcher.theme.CompanionColors
import dev.cleanroom.launcher.theme.Theme

/** Task 018 A: a companion's drawing beside its name in settings, still, in the theme's colors; [kind] null: the space stays empty. */
@SuppressLint("ViewConstructor")
class CompanionPicture(context: Context, private val kind: CompanionKind?, private val theme: Theme) : View(context) {
    private val density = resources.displayMetrics.density
    private val pictures by lazy { kind?.let { Pictures(it, CompanionColors.of(it, theme), density, 40f * density) } }

    init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }

    override fun onMeasure(w: Int, h: Int) { val s = (44f * density).toInt(); setMeasuredDimension(s, s) }

    override fun onDraw(c: Canvas) {
        val p = pictures ?: return
        val x = (width - p.size) / 2f; val y = (height - p.size) / 2f
        for (part in 0 until Art.parts(p.kind)) c.drawBitmap(p.get(part, 0), x, y, null)
    }
}
