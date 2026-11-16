package dev.cleanroom.launcher.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.RippleDrawable
import android.text.TextPaint
import android.text.TextUtils
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import kotlin.math.abs
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.data.IconLoader
import dev.cleanroom.launcher.model.AppEntry

/**
 * One list row (icon + one-line label, optional section marker column, optional subtitle), drawn by hand
 * so that long lists stay cheap. Used for favourites, the app list, search results and the reorder screen.
 */
@SuppressLint("ViewConstructor")
class AppRowView(
    context: Context,
    rowHeightDp: Float = 44f,
    private val markerColumn: Boolean = false,
) : View(context) {

    var entry: AppEntry? = null
        private set
    private var markerText: String? = null
    private var label: String = ""
    private var subtitle: String? = null
    private var drawable: Drawable? = null // for non-app rows (settings entry)
    private var dimmed = false
    private var icons: IconLoader? = null
    private var shownLabel: CharSequence = ""
    private var shownSubtitle: CharSequence? = null
    private var handle = false
    var onHandleDown: (() -> Unit)? = null

    private val rowH = dpi(rowHeightDp)
    private val iconSize = dpi(30f)
    private val markerW = if (markerColumn) dpi(34f) else 0
    private val padStart = dpi(if (markerColumn) 16f else 28f)
    private val gap = dpi(12f)
    private val handleW = dpi(56f)

    private val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; textSize = context.dp(16f)
        setShadowLayer(context.dp(5f), 0f, context.dp(1f), 0xFF000000.toInt())
    }
    private val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getColor(R.color.accent); textSize = context.dp(13f)
        setShadowLayer(context.dp(3f), 0f, context.dp(1f), 0xCC000000.toInt())
    }
    private val markerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getColor(R.color.accent); textSize = context.dp(17f)
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); textAlign = Paint.Align.CENTER
    }
    private val placeholder = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x33FFFFFF }
    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; strokeWidth = context.dp(2.5f); strokeCap = Paint.Cap.ROUND }
    private val iconRect = RectF()

    init {
        foreground = RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), null, ColorDrawable(Color.WHITE))
        isClickable = true
        isLongClickable = true
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
    }

    fun bind(
        e: AppEntry, marker: String?, sub: String?, loader: IconLoader, showHandle: Boolean = false,
    ) {
        entry = e; markerText = marker; label = e.label; subtitle = sub; drawable = null
        dimmed = e.dimmed; icons = loader; handle = showHandle
        description(e.label, sub, e.isWork)
        ensureIcon(e, loader)
        relayoutText(); invalidate()
    }

    /** A row that is not an app (the launcher's own settings entry). */
    fun bindCustom(text: String, marker: String?, icon: Drawable) {
        entry = null; markerText = marker; label = text; subtitle = null; drawable = icon; dimmed = false; handle = false
        description(text, null, false)
        relayoutText(); invalidate()
    }

    private fun description(text: String, sub: String?, work: Boolean) {
        contentDescription = listOfNotNull(text, if (work) context.getString(R.string.work_suffix) else null, sub)
            .joinToString(", ")
    }

    private fun ensureIcon(e: AppEntry, loader: IconLoader) {
        if (loader.cached(e) == null) {
            loader.load(e) { if (entry?.key == e.key) invalidate() }
        }
    }

    private fun textStart() = padStart + markerW + iconSize + gap

    private fun relayoutText() {
        if (width == 0) return
        val avail = (width - textStart() - (if (handle) handleW else dpi(12f))).coerceAtLeast(0).toFloat()
        shownLabel = TextUtils.ellipsize(label, labelPaint, avail, TextUtils.TruncateAt.END)
        shownSubtitle = subtitle?.let { TextUtils.ellipsize(it, subPaint, avail, TextUtils.TruncateAt.END) }
    }

    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(MeasureSpec.getSize(w), rowH)

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { relayoutText() }

    override fun onDraw(c: Canvas) {
        val h = height.toFloat()
        if (markerText != null) c.drawText(markerText!!, padStart + markerW / 2f, h / 2f + markerPaint.textSize * 0.35f, markerPaint)
        val ix = (padStart + markerW).toFloat()
        val iy = (h - iconSize) / 2f
        val alpha = if (dimmed) 110 else 255
        bitmapPaint.alpha = alpha
        labelPaint.alpha = alpha
        val e = entry
        val bmp = if (e != null) icons?.cached(e) else null
        if (bmp != null) {
            iconRect.set(ix, iy, ix + iconSize, iy + iconSize)
            c.drawBitmap(bmp, null, iconRect, bitmapPaint)
        } else if (e != null) {
            // No icon yet (first bind, cache invalidated, failed attempt): ask again, never stay on the placeholder.
            icons?.let { ensureIcon(e, it) }
            c.drawCircle(ix + iconSize / 2f, iy + iconSize / 2f, iconSize * 0.42f, placeholder)
        } else if (drawable != null) {
            drawable!!.setBounds(ix.toInt() + dpi(6f), iy.toInt() + dpi(6f), (ix + iconSize).toInt() - dpi(6f), (iy + iconSize).toInt() - dpi(6f))
            drawable!!.alpha = alpha
            drawable!!.draw(c)
        } else {
            c.drawCircle(ix + iconSize / 2f, iy + iconSize / 2f, iconSize * 0.42f, placeholder)
        }
        val tx = textStart().toFloat()
        if (shownSubtitle != null) {
            drawLabel(c, tx, h / 2f - dp(2f))
            c.drawText(shownSubtitle!!, 0, shownSubtitle!!.length, tx, h / 2f + dp(16f), subPaint)
        } else {
            drawLabel(c, tx, h / 2f + labelPaint.textSize * 0.35f)
        }
        if (handle) {
            val hx = width - handleW / 2f
            val p = handlePaint
            for (i in -1..1) c.drawLine(hx - dp(10f), h / 2f + i * dp(6f), hx + dp(10f), h / 2f + i * dp(6f), p)
        }
    }

    /** Drawn twice so the dark halo is dense enough to keep white text legible over a light wallpaper. */
    private fun drawLabel(c: Canvas, x: Float, y: Float) {
        c.drawText(shownLabel, 0, shownLabel.length, x, y, labelPaint)
        if (!dimmed) c.drawText(shownLabel, 0, shownLabel.length, x, y, labelPaint)
    }

    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f
    private var dragged = false

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(ev: MotionEvent): Boolean {
        // A touch that travels beyond the slop in any direction is a drag, never a tap or long press (spec 01 §5).
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> { downX = ev.x; downY = ev.y; dragged = false }
            MotionEvent.ACTION_MOVE -> if (!dragged && (abs(ev.x - downX) > slop || abs(ev.y - downY) > slop) && !handle) {
                dragged = true
                val c = MotionEvent.obtain(ev); c.action = MotionEvent.ACTION_CANCEL
                super.onTouchEvent(c); c.recycle()
                return true
            }
        }
        if (dragged) return true
        if (handle && ev.actionMasked == MotionEvent.ACTION_DOWN && ev.x >= width - handleW) {
            onHandleDown?.invoke()
            return true
        }
        return super.onTouchEvent(ev)
    }
}
