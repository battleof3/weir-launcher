package dev.cleanroom.launcher.settings

import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.os.Build
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.RemoteViews
import dev.cleanroom.launcher.ui.WidgetFrame
import dev.cleanroom.launcher.ui.dpi
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.min

/**
 * Task 024 E1: a widget's preview, at most [room] wide and [HEIGHT_DP] high. The first that works of: the app's generated preview (Android 15 and later), its
 * preview layout (Android 12 and later), its preview picture, and [icon]. The place has its size from the start. Everything is loaded off the main thread
 * once the view is on the screen, takes no touches, and goes when the view does. Whatever another app's preview does wrong only leads to the next one.
 */
class WidgetPreview(context: Context, private val info: AppWidgetProviderInfo, room: Int, private val iconH: Int, private val icon: () -> View) : ViewGroup(context) {
    private val frameW: Int
    private val frameH: Int
    private val scale: Float
    /** Known from the start: the app offers nothing but its icon, which needs less room. */
    private val none = info.previewImage == 0 && (Build.VERSION.SDK_INT < 31 || info.previewLayout == 0) && (Build.VERSION.SDK_INT < 35 || info.generatedPreviewCategories == 0)
    private var picture: Bitmap? = null
    private var on = false
    private var broken = false

    init {
        val w = WidgetFrame.wish(context, info)
        frameW = WidgetFrame.preferredWidth(w, room); frameH = WidgetFrame.height(w, room)
        scale = min(1f, min(room / frameW.toFloat(), dpi(HEIGHT_DP) / frameH.toFloat()))
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        descendantFocusability = FOCUS_BLOCK_DESCENDANTS
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); if (!on) { on = true; next(0) } }
    override fun onDetachedFromWindow() { super.onDetachedFromWindow(); on = false; clear() }
    override fun onInterceptTouchEvent(ev: MotionEvent) = true // the row is what is tapped
    @Suppress("ClickableViewAccessibility") override fun onTouchEvent(event: MotionEvent) = false

    private fun clear() { removeAllViews(); picture?.recycle(); picture = null }

    /** Tries the kinds from [kind] on. */
    private fun next(kind: Int) {
        clear()
        when (kind) {
            0 -> if (Build.VERSION.SDK_INT >= 35 && info.generatedPreviewCategories and AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN != 0) later(kind, {
                AppWidgetManager.getInstance(context).getWidgetPreview(info.provider, info.profile, AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN)
            }) { host(it, kind) } else next(1)
            1 -> if (Build.VERSION.SDK_INT >= 31 && info.previewLayout != 0) host(RemoteViews(info.provider.packageName, info.previewLayout), kind) else next(2)
            2 -> if (info.previewImage != 0) later(kind, ::load) { b ->
                picture = b
                addView(ImageView(context).apply { setImageBitmap(b) })
            } else next(3)
            else -> addView(icon())
        }
    }

    private fun <T : Any> later(kind: Int, work: () -> T?, done: (T) -> Unit) = POOL.execute {
        val r = try { work() } catch (t: Throwable) { null } // also out of memory
        post { if (!on) (r as? Bitmap)?.recycle() else if (r == null) next(kind + 1) else done(r) }
    }

    /** Views that the app describes, built by the platform on [POOL]. */
    private fun host(views: RemoteViews, kind: Int) {
        val h = Host(context) { if (on) post { if (on) next(kind + 1) } }
        try {
            h.setExecutor(Executor { r -> POOL.execute { try { r.run() } catch (t: Throwable) { h.failed() } } })
            h.setAppWidget(AppWidgetManager.INVALID_APPWIDGET_ID, info)
            addView(h)
            h.updateAppWidget(views)
        } catch (t: Throwable) { h.failed() }
    }

    private class Host(c: Context, private val fail: () -> Unit) : AppWidgetHostView(c) {
        private var told = false
        init { alpha = 0f } // until its content is there and fits
        fun failed() { if (!told) { told = true; fail() } }
        override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
            super.onLayout(changed, l, t, r, b)
            if (told || childCount == 0) return
            if (overflows(getChildAt(0), left = 0, top = 0)) failed() else alpha = 1f
        }

        /** Some layouts rely on the app's code to size their texts, and reach far out of the frame without it: no use as a preview. */
        private fun overflows(v: View, left: Int, top: Int): Boolean {
            if (v.visibility != VISIBLE) return false
            val x = left + v.left; val y = top + v.top
            if (v is ViewGroup) return (0 until v.childCount).any { overflows(v.getChildAt(it), x - v.scrollX, y - v.scrollY) }
            return v is android.widget.TextView && (v.width > width * 1.25f || v.height > height * 1.25f || x + v.width > width * 1.5f || y + v.height > height * 1.5f)
        }

        override fun getErrorView(): View { failed(); return View(context) }
    }

    /** The preview picture, decoded no larger than it is shown; whatever its real size is. */
    private fun load(): Bitmap? {
        val res = context.packageManager.getResourcesForApplication(info.provider.packageName)
        val maxW = (frameW * scale).toInt().coerceAtLeast(1); val maxH = (frameH * scale).toInt().coerceAtLeast(1)
        val value = TypedValue()
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        res.openRawResource(info.previewImage, value).use { BitmapFactory.decodeStream(it, null, o) }
        if (o.outWidth > 0 && o.outHeight > 0) {
            val screen = resources.displayMetrics.densityDpi
            val made = when (value.density) { TypedValue.DENSITY_DEFAULT -> 160; TypedValue.DENSITY_NONE -> screen; else -> value.density }
            val (w, h) = fit(o.outWidth * screen / made, o.outHeight * screen / made, maxW, maxH)
            var sample = 1
            while (o.outWidth / (sample * 2) >= w && o.outHeight / (sample * 2) >= h) sample *= 2
            val raw = res.openRawResource(info.previewImage).use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample; inScaled = false }) } ?: return null
            return Bitmap.createScaledBitmap(raw, w, h, true).also { if (it !== raw) raw.recycle() }
        }
        val d = info.loadPreviewImage(context, 0) ?: return null
        val (w, h) = if (d.intrinsicWidth > 0 && d.intrinsicHeight > 0) fit(d.intrinsicWidth, d.intrinsicHeight, maxW, maxH) else maxW to maxH
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { d.setBounds(0, 0, w, h); d.draw(Canvas(it)) }
    }

    override fun onMeasure(w: Int, h: Int) {
        for (n in 0 until childCount) getChildAt(n).let {
            if (it is AppWidgetHostView) it.measure(MeasureSpec.makeMeasureSpec(frameW, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(frameH, MeasureSpec.EXACTLY))
            else it.measure(MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
        }
        setMeasuredDimension(MeasureSpec.getSize(w), if (none) iconH else max((frameH * scale).toInt(), 1))
    }

    /** At the start edge and right above the texts. */
    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val rtl = layoutDirection == LAYOUT_DIRECTION_RTL
        for (n in 0 until childCount) getChildAt(n).let {
            val k = if (it is AppWidgetHostView) scale else min(1f, (b - t) / it.measuredHeight.coerceAtLeast(1).toFloat())
            val x = if (rtl) r - l - it.measuredWidth else 0
            val y = (b - t - it.measuredHeight * k).toInt()
            it.layout(x, y, x + it.measuredWidth, y + it.measuredHeight)
            it.pivotX = if (rtl) it.measuredWidth.toFloat() else 0f; it.pivotY = 0f; it.scaleX = k; it.scaleY = k
        }
    }

    /** A picture inside the app's views can be too large to draw: the platform throws then. */
    override fun dispatchDraw(canvas: Canvas) {
        if (broken) return
        try { super.dispatchDraw(canvas) }
        catch (e: RuntimeException) { broken = true; post { if (on) { next(2); broken = false } } }
    }

    companion object {
        const val HEIGHT_DP = 200f
        /** For what the previews take: the platform's calls, other apps' pictures and views. The threads end when nothing is left to do. */
        val POOL: Executor = java.util.concurrent.ThreadPoolExecutor(2, 2, 5, java.util.concurrent.TimeUnit.SECONDS, java.util.concurrent.LinkedBlockingQueue()) { r ->
            Executors.defaultThreadFactory().newThread(r).apply { name = "widget previews"; priority = Thread.NORM_PRIORITY - 1 }
        }.apply { allowCoreThreadTimeOut(true) }

        /** [w] x [h] made to fit, never larger than it is. */
        fun fit(w: Int, h: Int, maxW: Int, maxH: Int): Pair<Int, Int> {
            val k = min(1f, min(maxW / w.toFloat(), maxH / h.toFloat()))
            return (w * k).toInt().coerceAtLeast(1) to (h * k).toInt().coerceAtLeast(1)
        }
    }
}
