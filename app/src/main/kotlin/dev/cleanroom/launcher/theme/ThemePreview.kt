package dev.cleanroom.launcher.theme

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.view.View

/**
 * Task 008 A8: a theme's small preview in the theme setting: a miniature of the top area's time, one favourite row with a
 * preview line and the dot button, drawn with the theme's own values over a sample wallpaper (or the theme's cover).
 */
class ThemePreview(context: Context, private val t: Theme, private val label: String, private val line: String,
                   /** The dot button's screen edge, as on Home: it is not mirrored. */ private val dotLeft: Boolean = false) : View(context) {
    private val d = context.resources.displayMetrics.density
    private val r = RectF()
    private val bg = Paint(Paint.ANTI_ALIAS_FLAG)
    private val veil = Paint(Paint.ANTI_ALIAS_FLAG)
    private val clock = Paint(Paint.ANTI_ALIAS_FLAG)
    private val colon = Paint(Paint.ANTI_ALIAS_FLAG)
    private val labelP = Paint(Paint.ANTI_ALIAS_FLAG)
    private val lineP = Paint(Paint.ANTI_ALIAS_FLAG)
    private val icon = Paint(Paint.ANTI_ALIAS_FLAG)
    private val mark = Paint(Paint.ANTI_ALIAS_FLAG)
    private val disc = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val dotMark = Paint(Paint.ANTI_ALIAS_FLAG)
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = d; color = SAMPLE_EDGE }
    private val plate = HomeKit.rowPanel(context, t)
    private val button = t.look.materials?.button?.let { PanelPainters.button(it) }
    private val cover = HomeKit.cover(context, t)
    private val leather = t.look.materials?.leather?.let { WarmPainters.Leather(it, d * 0.5f) }

    init {
        val c = t.colors
        clock.color = c.homeText; clock.typeface = ThemeKit.typeface(context, t.type.clock); clock.textSize = 26f * d
        clock.letterSpacing = t.look.clockTracking
        colon.color = if (t.look.colonAccent) t.colonColor else c.homeText; colon.typeface = clock.typeface; colon.textSize = clock.textSize
        labelP.color = c.homeText; labelP.typeface = ThemeKit.typeface(context, t.look.label ?: t.type.body); labelP.textSize = 13f * d
        lineP.color = c.homePreview; lineP.typeface = ThemeKit.typeface(context, t.type.body); lineP.textSize = 10f * d
        for (p in listOf(clock, colon, labelP, lineP)) p.setShadowLayer(if (t.look.haloDp > 0f) 3f * d else 2f * d, 0f, d / 2f, c.homeShadowLabel)
        icon.color = c.homePlaceholder
        mark.color = t.markAccent
        disc.color = c.dotDisc; ring.color = c.dotRing
        ring.strokeWidth = if (t.look.edge != 0 && t.look.edgeDp >= 1f) t.look.edgeDp * d else d
        dotMark.color = t.markAccent
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun onDetachedFromWindow() { super.onDetachedFromWindow(); ThemeKit.dropUnused(ThemeManager.current) }

    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension((156 * d).toInt(), (100 * d).toInt())

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        // The sample wallpaper: a soft diagonal blend of a sky blue, a warm orange and a deep green.
        bg.shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), intArrayOf(SAMPLE_A, SAMPLE_B, SAMPLE_C), null, Shader.TileMode.CLAMP)
        val strength = HomeKit.veilAlpha(t, false, listOf(SAMPLE_A, SAMPLE_B, SAMPLE_C)) { 0x66 }
        veil.color = Contrast.withAlpha(t.colors.homeVeil, strength)
    }

    /** A dialog gets the right-to-left direction after its first pass (ThemeKit.style): what was drawn until then is drawn again. */
    override fun onRtlPropertiesChanged(layoutDirection: Int) { super.onRtlPropertiesChanged(layoutDirection); invalidate() }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val rad = 10f * d
        r.set(0f, 0f, w, h)
        val save = c.save()
        val path = android.graphics.Path().apply { addRoundRect(r, rad, rad, android.graphics.Path.Direction.CW) }
        c.clipPath(path)
        if (cover != null) { cover.setBounds(0, 0, width, height); cover.draw(c) }
        else { c.drawRect(r, bg); c.drawRect(r, veil) }
        // In a right-to-left layout everything sits mirrored, as on Home; the texts themselves read as they do.
        val rtl = layoutDirection == LAYOUT_DIRECTION_RTL
        fun at(x: Float, size: Float = 0f) = if (rtl) w - x - size else x
        // The time: "12:30", the colon in the accent where the theme draws it so.
        val x0 = 12f * d
        val y0 = 34f * d
        // The time sits away from the dot button's corner.
        val timeWidth = clock.measureText("12") + colon.measureText(":") + clock.measureText("30")
        var x = if (dotLeft) w - x0 - timeWidth else x0
        for ((i, part) in listOf("12", ":", "30").withIndex()) {
            val p = if (i == 1) colon else clock
            c.drawText(part, x, y0, p); x += p.measureText(part)
        }
        // A favourite row with an unread mark and a preview line.
        val rowTop = h - 44f * d
        leather?.let { r.set(6f * d, rowTop - 5f * d, w - 6f * d, rowTop + 35f * d); it.draw(c, r) }
        if (plate != null) { r.set(6f * d, rowTop - 4f * d, w - 6f * d, rowTop + 34f * d); plate.draw(c, r, minOf(12f * d, plate.radius)) }
        c.drawCircle(at(x0 + 10f * d), rowTop + 15f * d, 9f * d, icon)
        val lx = x0 + 26f * d
        c.drawText(label, at(lx, labelP.measureText(label)), rowTop + 13f * d, labelP)
        c.drawCircle(at(lx + labelP.measureText(label) + 7f * d), rowTop + 9f * d, 3f * d, mark)
        c.drawText(line, at(lx, lineP.measureText(line)), rowTop + 27f * d, lineP)
        // The dot button.
        val dr = 13f * d; val dx = if (dotLeft) dr + 8f * d else w - dr - 8f * d; val dy = 22f * d
        if (button != null) { c.save(); button.draw(c, dx, dy, d * 0.5f); c.restore() }
        else if (plate != null) { r.set(dx - dr, dy - dr, dx + dr, dy + dr); plate.draw(c, r, dr) }
        else { c.drawCircle(dx, dy, dr, disc); c.drawCircle(dx, dy, dr - ring.strokeWidth / 2f, ring) }
        if (button != null) { dotMark.style = Paint.Style.FILL; dotMark.color = t.colors.dotSymbol; c.drawCircle(dx, dy, 3.5f * d, dotMark) }
        else when (t.look.dotMark) {
            DotMark.ACCENT_RING -> { dotMark.style = Paint.Style.STROKE; dotMark.strokeWidth = 1.5f * d; c.drawCircle(dx, dy, dr - 5f * d, dotMark) }
            else -> { dotMark.style = Paint.Style.FILL; c.drawCircle(dx, dy, 3.5f * d, dotMark) }
        }
        c.restoreToCount(save)
        r.set(d / 2f, d / 2f, w - d / 2f, h - d / 2f)
        c.drawRoundRect(r, rad, rad, edge)
    }

    private companion object {
        const val SAMPLE_A = 0xFF5B8FD6.toInt()
        const val SAMPLE_B = 0xFFE39A5B.toInt()
        const val SAMPLE_C = 0xFF2F6B4F.toInt()
        const val SAMPLE_EDGE = 0x40808080
    }
}
