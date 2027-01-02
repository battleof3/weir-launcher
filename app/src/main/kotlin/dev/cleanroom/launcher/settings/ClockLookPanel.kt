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

/** Tasks 024 C and 025 A4: how the clock is drawn, in four rows: size, alignment and two weights, the clock itself shows behind them (025 F). */
object ClockLookPanel {
    private const val NOTE_MS = 150L
    val NAMES = mapOf(200 to R.string.weight_thin, 300 to R.string.weight_light, 400 to R.string.weight_regular, 500 to R.string.weight_medium,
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
            choice("clock_align", ctx.str(R.string.clock_align), null, SIDES.values.map { ctx.str(it) }, s.clockLook.align.ordinal) { i ->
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
            keywords = listOf("font", "bold", "thin"),
            faces = all.map { ThemeKit.typeface(ctx.activity, if (it == 0) font else font.at(it)) }) { i -> set(ctx) { with(it, all[i]) } }
    }

    private fun set(ctx: SettingsContext, f: (ClockLook) -> ClockLook) = ctx.store.update { it.copy(clockLook = f(it.clockLook)) }

    private class Size(val ctx: SettingsContext, val p: PanelScope) : LinearLayout(ctx.activity) {
        private val sizeLabel = p.views.panelText("", secondary = false)
        private val sizeNote = p.views.panelText(ctx.str(R.string.clock_size_limit))

        /** Whether the clock can't get as large as chosen: laid out for Home's width, outside every window. */
        private val probe by lazy { TopArea(ctx.activity) }
        private fun limited(s: dev.cleanroom.launcher.data.Settings): Boolean {
            val app = ctx.activity.applicationContext as LauncherApp
            probe.setContent(s.copy(topContent = TopContent.CLOCK))
            probe.showOnce(app.weather.display.value)
            probe.autoHeight(app.topAreaWidthPx.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels)
            return probe.timeLimited
        }

        init {
            orientation = VERTICAL
            setPaddingRelative(0, 0, 0, dpi(12f))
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
                    p.views.used.by(sb.parent as View, "clock_size", true) { say(v); set(ctx) { it.copy(size = v) }; show() }
                    if (fromUser && v == 100) sb.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                }
                override fun onStartTrackingTouch(sb: SeekBar) {}
                override fun onStopTrackingTouch(sb: SeekBar) {}
            })
            addView(Panels.sliderBox(p, sizeLabel, bar))
            addView(sizeNote, LayoutParams(-1, -2).apply { marginStart = p.views.padPx; marginEnd = p.views.padPx })
            show()
        }

        private val note = Runnable { sizeNote.visibility = if (limited(ctx.store.current())) View.VISIBLE else View.INVISIBLE } // keeps its room: nothing moves under the finger

        private fun show() {
            val s = ctx.store.current()
            sizeLabel.text = ctx.str(R.string.setting_percent, s.clockLook.size)
            removeCallbacks(note); postDelayed(note, NOTE_MS) // measuring a clock takes longer than a frame: not at every step of a drag
        }
    }
}
