package dev.cleanroom.launcher.settings

import android.content.Context
import android.graphics.Canvas
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.SeekBar
import dev.cleanroom.launcher.LauncherApp
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.data.ClockLayout
import dev.cleanroom.launcher.data.Settings
import dev.cleanroom.launcher.data.TopContent
import dev.cleanroom.launcher.theme.ClockAlign
import dev.cleanroom.launcher.theme.ClockLook
import dev.cleanroom.launcher.theme.Contrast
import dev.cleanroom.launcher.theme.FontSpec
import dev.cleanroom.launcher.theme.HomeKit
import dev.cleanroom.launcher.theme.Theme
import dev.cleanroom.launcher.theme.ThemeKit
import dev.cleanroom.launcher.theme.ThemeManager
import dev.cleanroom.launcher.theme.at
import dev.cleanroom.launcher.theme.clockTextFont
import dev.cleanroom.launcher.theme.clockTimeFont
import dev.cleanroom.launcher.theme.offered
import dev.cleanroom.launcher.theme.offeredFor
import dev.cleanroom.launcher.ui.TopArea
import dev.cleanroom.launcher.ui.dpi

/** Tasks 024 C and 025 A4: how the clock is drawn, in four rows: size, alignment and two weights, each with the clock as it will look. */
object ClockLookPanel {
    private val NAMES = mapOf(200 to R.string.weight_thin, 300 to R.string.weight_light, 400 to R.string.weight_regular, 500 to R.string.weight_medium,
        700 to R.string.weight_bold, 900 to R.string.weight_extra_bold)
    private val SIDES = mapOf(ClockAlign.OWN to R.string.clock_align_own, ClockAlign.LEFT to R.string.clock_align_left, ClockAlign.CENTER to R.string.clock_align_center,
        ClockAlign.RIGHT to R.string.clock_align_right)

    /** [off]: why none of them has an effect now (no clock on Home). */
    fun build(b: SectionBuilder, ctx: SettingsContext, off: String?) {
        val s = ctx.settings
        b.rows(off) {
            panel("clock_size", ctx.str(R.string.clock_size), ctx.str(R.string.setting_percent, s.clockLook.size), null, keywords = listOf("large", "small", "font")) { p -> Size(ctx, p) }
        }
        b.rows(off ?: if (s.clockLayout == ClockLayout.GLANCE) ctx.str(R.string.clock_align_glance) else null) {
            choice("clock_align", ctx.str(R.string.clock_align), null, SIDES.values.map { ctx.str(it) }, s.clockLook.align.ordinal, above = { p -> preview(ctx, p) }) { i ->
                set(ctx) { it.copy(align = ClockAlign.entries[i]) }
            }
        }
        val theme = ThemeManager.current
        b.rows(off ?: if (s.clockLayout == ClockLayout.ANALOG) ctx.str(R.string.clock_weight_analog) else null, changed = if (s.clockLook.timeWeight != 0) 1 else 0) {
            weight(ctx, "clock_weight", R.string.clock_weight, clockTimeFont(theme), s.clockLook.timeWeight) { l, w -> l.copy(timeWeight = w) }
        }
        b.rows(off, changed = if (s.clockLook.textWeight != 0) 1 else 0) {
            weight(ctx, "clock_date_weight", R.string.clock_date_weight, clockTextFont(theme), s.clockLook.textWeight) { l, w -> l.copy(textWeight = w) }
        }
    }

    private fun SectionBuilder.weight(ctx: SettingsContext, id: String, title: Int, font: FontSpec, stored: Int, with: (ClockLook, Int) -> ClockLook) {
        val all = listOf(0) + font.offered()
        choice(id, ctx.str(title), null, all.map { ctx.str(NAMES[it] ?: R.string.weight_own) }, all.indexOf(font.offeredFor(stored)).coerceAtLeast(0),
            keywords = listOf("font", "bold", "thin"), above = { p -> preview(ctx, p) },
            faces = all.map { ThemeKit.typeface(ctx.activity, if (it == 0) font else font.at(it)) }) { i -> set(ctx) { with(it, all[i]) } }
    }

    private fun set(ctx: SettingsContext, f: (ClockLook) -> ClockLook) = ctx.store.update { it.copy(clockLook = f(it.clockLook)) }

    /** The clock above the values to choose from; a reader or a finger passes it by. */
    private fun preview(ctx: SettingsContext, p: PanelScope): View = p.views.panelBox().apply { addView(ClockPreview(ctx.activity, ctx.store.current(), p.theme), LinearLayout.LayoutParams(-1, -2)) }

    private class Size(val ctx: SettingsContext, val p: PanelScope) : LinearLayout(ctx.activity) {
        private val preview = ClockPreview(ctx.activity, ctx.store.current(), p.theme)
        private val sizeLabel = p.views.panelText("", secondary = false)
        private val sizeNote = p.views.panelText(ctx.str(R.string.clock_size_limit))

        init {
            orientation = VERTICAL
            setPaddingRelative(p.views.padPx, 0, p.views.padPx, dpi(12f))
            addView(preview, LayoutParams(-1, -2).apply { bottomMargin = dpi(8f) })
            addView(sizeLabel)
            val now = ctx.store.current().clockLook.size
            val from = ClockLook.SIZE_FROM; val step = ClockLook.SIZE_STEP
            val bar = Panels.slider(p, (ClockLook.SIZE_TO - from) / step, (now - from) / step, (100 - from) / step)
            fun say(v: Int) {
                val spoken = ctx.str(R.string.setting_percent_spoken, v)
                if (android.os.Build.VERSION.SDK_INT >= 30) bar.stateDescription = spoken else bar.contentDescription = "${ctx.str(R.string.clock_size)}, $spoken"
            }
            bar.contentDescription = ctx.str(R.string.clock_size); bar.keyProgressIncrement = 1; say(now)
            bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar, at: Int, fromUser: Boolean) {
                    val v = from + at * step
                    say(v); set(ctx) { it.copy(size = v) }; show()
                    if (fromUser && v == 100) sb.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                }
                override fun onStartTrackingTouch(sb: SeekBar) {}
                override fun onStopTrackingTouch(sb: SeekBar) {}
            })
            addView(bar, LayoutParams(-1, dpi(48f)))
            addView(sizeNote)
            show()
        }

        private fun show() {
            val s = ctx.store.current()
            preview.show(s)
            sizeLabel.text = ctx.str(R.string.setting_percent, s.clockLook.size)
            sizeNote.visibility = if (preview.limited) View.VISIBLE else View.INVISIBLE // keeps its room: nothing moves under the finger
        }
    }
}

/** Home's clock itself, laid out for Home's width and drawn smaller, over a middle gray as behind Home. Not for screen readers, and it takes no touch. */
private class ClockPreview(context: Context, s: Settings, t: Theme) : FrameLayout(context) {
    private val app = context.applicationContext as LauncherApp
    private val area = TopArea(context)
    private val homeW = app.topAreaWidthPx.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
    private val ink = IntArray(2)
    /** The largest clock's height, so that the page stays still while the size changes. */
    private val most: Int

    init {
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        val below = HomeKit.homeGrounds(t).let { it[it.size / 2] }
        background = HomeKit.surface(context, t, Contrast.withAlpha(below, 0xFF), ThemeKit.dp(context, t.shapes.cardDp), trim = false)
        clipToOutline = true
        addView(area, LayoutParams(homeW, -2))
        most = ClockAlign.entries.maxOf { a -> show(s.copy(clockLook = s.clockLook.copy(size = ClockLook.SIZE_TO, align = a))); ink[1] - ink[0] }
        show(s)
    }

    val limited get() = area.timeLimited

    fun show(s: Settings) {
        area.setContent(s.copy(topContent = TopContent.CLOCK))
        area.showOnce(app.weather.display.value)
        area.autoHeight(homeW)
        area.ink(ink)
        requestLayout(); invalidate()
    }

    private fun scale(w: Int) = w.toFloat() / homeW

    override fun onMeasure(w: Int, h: Int) {
        val width = MeasureSpec.getSize(w)
        val tall = area.autoHeight(homeW)
        area.measure(MeasureSpec.makeMeasureSpec(homeW, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(tall, MeasureSpec.EXACTLY))
        setMeasuredDimension(width, (most * scale(width)).toInt() + 2 * dpi(16f))
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) { area.layout(0, 0, area.measuredWidth, area.measuredHeight); area.ink(ink) }

    override fun dispatchDraw(c: Canvas) {
        val k = scale(width)
        c.save()
        c.translate(0f, (height - k * (ink[1] - ink[0])) / 2f - k * ink[0])
        c.scale(k, k)
        super.dispatchDraw(c)
        c.restore()
    }

    override fun onInterceptTouchEvent(ev: MotionEvent) = true
}
