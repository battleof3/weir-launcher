package dev.cleanroom.launcher.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View

/**
 * Tasks 012 A1 and 025 G1: a theme's Home drawn small over [wallpaper] (null: a plain ground; a theme that covers the wallpaper shows its
 * cover): time, date, four favorite rows, the strip and the dot button. The wallpaper is never mirrored; the small Home follows
 * the layout direction as Home does (the strip's and the dot button's sides are screen edges and do not).
 */
class HomePicture(
    context: Context, private val t: Theme, wallpaper: Wallpaper?, private val label: String, private val line: String,
    private val date: String, private val dotLeft: Boolean?, private val stripLeft: Boolean,
) : View(context) {
    var image: Bitmap? = null
        set(value) { field = value; invalidate() }
    private val plain = wallpaper == null
    private val tone = wallpaper?.tone?.let { (0xFF shl 24) or (it.r.toInt() shl 16) or (it.g.toInt() shl 8) or it.b.toInt() } ?: OPAQUE
    private val d = context.resources.displayMetrics.density
    private val r = RectF()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val picture = Paint(Paint.FILTER_BITMAP_FLAG)
    /** As Home lays it over this wallpaper (the six themes: over the whole screen). */
    private var leather: WarmPainters.Leather? = null
    private var leatherScale = 0f
    private val veil = if (t.look.cover != null) 0 else Contrast.withAlpha(t.colors.homeVeil, HomeKit.veilAlpha(t, false, listOf(tone)) { 0x40 })
    private val plate = HomeKit.rowPanel(context, t)
    private val button = t.look.materials?.button?.let { PanelPainters.button(it) }

    private val cover = HomeKit.cover(context, t)

    init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO }

    override fun onDetachedFromWindow() { super.onDetachedFromWindow(); ThemeKit.dropUnused(ThemeManager.current) }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        r.set(0f, 0f, w, h)
        val img = image
        when {
            cover != null -> { cover.setBounds(0, 0, width, height); cover.draw(c) }
            plain -> c.drawColor(t.colors.background)
            img == null -> { c.drawColor(t.colors.iconPlaceholder); return }
            else -> { c.drawBitmap(img, null, r, picture); if (veil != 0) c.drawColor(veil) }
        }
        home(c, w, h)
    }

    /** Laid out in the wallpaper frame's units, so it looks the same at every preview size. */
    private fun home(c: Canvas, w: Float, h: Float) {
        val u = w / FRAME_W
        val tall = h / u
        val rtl = layoutDirection == LAYOUT_DIRECTION_RTL
        fun at(x: Float, size: Float = 0f) = (if (rtl) FRAME_W - x - size else x) * u
        fun text(s: String, x: Float, y: Float, size: Float, color: Int, font: FontSpec, shadow: Int) {
            paint.color = color; paint.textSize = size * u; paint.typeface = ThemeKit.typeface(context, font)
            paint.setShadowLayer(4f * u, 0f, u, shadow)
            c.drawText(s, at(x, paint.measureText(s) / u), y * u, paint)
            paint.clearShadowLayer()
        }
        val col = t.colors
        // Time and date, centered; the colon in the accent where the theme draws it so.
        paint.typeface = ThemeKit.typeface(context, t.type.clock); paint.textSize = 72f * u; paint.letterSpacing = t.look.clockTracking
        val parts = listOf("12", ":", "30")
        var x = (w - parts.sumOf { paint.measureText(it).toDouble() }.toFloat()) / 2f
        for ((i, s) in parts.withIndex()) {
            paint.color = if (i == 1 && t.look.colonAccent) t.colonColor else col.homeText
            paint.setShadowLayer(4f * u, 0f, u, col.homeShadowClock)
            c.drawText(s, x, 118f * u, paint)
            x += paint.measureText(s)
        }
        paint.letterSpacing = t.look.dateTracking
        paint.typeface = ThemeKit.typeface(context, clockTextFont(t)); paint.textSize = 18f * u; paint.color = col.homeText
        val day = if (t.look.dateUpper) date.uppercase() else date
        c.drawText(day, (w - paint.measureText(day)) / 2f, 150f * u, paint)
        paint.letterSpacing = 0f
        paint.clearShadowLayer()
        // Favorites: an icon disc and a label; the first row unread, with its preview line.
        var y = tall - 390f
        t.look.materials?.leather?.let { l ->
            if (leather == null || leatherScale != u) { leather = WarmPainters.Leather(l, u); leatherScale = u }
            r.set(at(16f, 318f), (y - 10f) * u, at(16f, 318f) + 318f * u, (y + 248f) * u)
            leather!!.draw(c, r)
            for (n in 1 until 4) leather!!.groove(c, r.left + 16f * u, r.right - 16f * u, (y + n * 62f - 5f) * u)
        }
        for (n in 0 until 4) {
            if (plate != null) { r.set(at(16f, 318f), y * u, at(16f, 318f) + 318f * u, (y + 52f) * u); plate.draw(c, r, minOf(18f * u, plate.radius)) }
            paint.color = col.homePlaceholder
            c.drawCircle(at(46f), (y + 26f) * u, 17f * u, paint)
            if (n == 0) {
                text(label, 76f, y + 23f, 19f, col.homeText, t.look.label ?: t.type.body, col.homeShadowLabel)
                text(line, 76f, y + 43f, 14f, col.homePreview, t.type.body, col.homeShadowLabel)
                paint.textSize = 19f * u
                paint.color = t.markAccent
                c.drawCircle(at(88f + paint.measureText(label) / u), (y + 16f) * u, 4f * u, paint)
            } else {
                paint.color = Contrast.withAlpha(col.homeText, 0xD0)
                val len = floatArrayOf(0f, 118f, 86f, 140f)[n]
                r.set(at(76f, len), (y + 20f) * u, at(76f, len) + len * u, (y + 32f) * u)
                c.drawRoundRect(r, 6f * u, 6f * u, paint)
            }
            y += 62f
        }
        // The strip on its side of the screen.
        val side = if (stripLeft) 16f else FRAME_W - 16f // screen edges, as on Home
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = ThemeKit.typeface(context, t.type.medium); paint.textSize = 12f * u
        paint.color = col.stripText; paint.setShadowLayer(3f * u, 0f, u, col.homeShadowLabel)
        for ((n, letter) in ('A'..'Z').withIndex()) if (n % 2 == 0) c.drawText(letter.toString(), side * u, (tall - 520f + n * 17f) * u, paint)
        paint.clearShadowLayer(); paint.textAlign = Paint.Align.LEFT
        // The dot button in its bottom corner (null: it follows the strip).
        val left = dotLeft ?: stripLeft
        val dx = (if (left) 56f else FRAME_W - 56f) * u
        val dy = (tall - 74f) * u
        val dr = 28f * u
        if (button != null) button.draw(c, dx, dy, u)
        else if (plate != null) { r.set(dx - dr, dy - dr, dx + dr, dy + dr); plate.draw(c, r, dr) }
        else {
            paint.color = col.dotDisc; c.drawCircle(dx, dy, dr, paint)
            paint.style = Paint.Style.STROKE; paint.strokeWidth = 1.5f * u; paint.color = col.dotRing; c.drawCircle(dx, dy, dr, paint)
            paint.style = Paint.Style.FILL
        }
        paint.color = if (button != null || t.look.dotMark == DotMark.SYMBOL) t.colors.dotSymbol else t.markAccent
        c.drawCircle(dx, dy, 7f * u, paint)
    }

    private companion object { const val OPAQUE = -0x1000000 }
}
