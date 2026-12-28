package dev.cleanroom.launcher.settings

import android.content.res.ColorStateList
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.LinearLayout
import android.widget.SeekBar
import dev.cleanroom.launcher.LauncherApp
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.agenda.AgendaState
import dev.cleanroom.launcher.data.TopContent
import dev.cleanroom.launcher.notif.NotificationAccess
import dev.cleanroom.launcher.theme.ThemeKit
import dev.cleanroom.launcher.ui.HeightSnap
import dev.cleanroom.launcher.ui.StripGeometry
import dev.cleanroom.launcher.ui.TickSeekBar
import dev.cleanroom.launcher.ui.TopArea
import dev.cleanroom.launcher.ui.dpi

/** Task 012 C: contents of expanded sections that belong to no feature package of their own. */
object Panels {
    /** 06 §1.3: explain first, then open the system's notification-access screen. */
    fun notificationAccess(ctx: SettingsContext, p: PanelScope, forMedia: Boolean): View = p.views.question(
        ctx.str(if (forMedia) R.string.media_explain_title else R.string.notif_explain_title),
        ctx.str(if (forMedia) R.string.media_explain_message else R.string.notif_explain_message),
        p.views.panelButton(ctx.str(R.string.notif_explain_continue)) { p.close(); ctx.openNotificationAccess(turnOn = !forMedia) },
        p.views.panelButton(ctx.str(R.string.notif_explain_details)) { NotificationAccess.openAppDetails(ctx.activity) },
        p.views.panelButton(ctx.str(android.R.string.cancel)) { p.close() },
    )

    /** The snap point of answer 007 §2: the height the top area's content needs in full; null for "nothing". */
    fun contentHeight(ctx: SettingsContext): Int? {
        val a = ctx.activity
        val app = a.application as LauncherApp
        val ag = app.agenda.state.value
        return TopArea.snapPointDp(a, ctx.settings, app.weather.display.value,
            if (ag.status == AgendaState.Status.READY) ag.events else emptyList(), app.topAreaWidthPx)?.takeIf { it in 1..highest(a) }
    }

    private fun highest(a: android.app.Activity): Int = a.resources.displayMetrics.let { (it.heightPixels / it.density * 0.8f).toInt() }

    /** Task 020 B1's third value: a slider from none to most of the screen (task 004 B4) with the snap to the content's own height. */
    fun topHeight(ctx: SettingsContext, p: PanelScope): View {
        val a = p.activity
        val s0 = ctx.settings
        val point = contentHeight(ctx)
        var value = s0.topHeightDp.coerceIn(0, highest(a))
        var touching = false
        val snapName = ctx.str(when (s0.topContent) {
            TopContent.CLOCK -> R.string.setting_top_height_snap_clock
            TopContent.CLOCK_AGENDA -> R.string.setting_top_height_snap_agenda
            else -> R.string.setting_top_height_snap_widget
        })
        val label = p.views.panelText("", secondary = false)
        fun showLabel() {
            label.text = ctx.str(R.string.setting_top_height_value, value) + if (point != null && value == point) " · $snapName" else ""
        }
        showLabel()
        val bar = slider(p, highest(a), value, point ?: -1).apply {
            contentDescription = ctx.str(R.string.setting_top_height)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                private var busy = false
                override fun onProgressChanged(sb: SeekBar, p: Int, fromUser: Boolean) {
                    if (busy || !fromUser) return
                    val prev = value
                    val v = HeightSnap.step(prev, p, point, touching)
                    if (v != p) { busy = true; sb.progress = v; busy = false }
                    value = v; showLabel()
                    if (point != null && v == point && prev != point) sb.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    ctx.store.update { it.copy(topHeightDp = value) } // live: Home behind follows once it is resumed
                }
                override fun onStartTrackingTouch(sb: SeekBar) { touching = true }
                override fun onStopTrackingTouch(sb: SeekBar) { touching = false }
            })
        }
        return p.views.panelBox().apply { addView(label); addView(bar, LinearLayout.LayoutParams(-1, a.dpi(48f))) }
    }

    private fun slider(p: PanelScope, most: Int, value: Int, tick: Int) = TickSeekBar(p.activity).apply {
        max = most; progress = value; tickAt = tick
        ThemeKit.tintSeek(this, p.theme)
        if (p.theme.colors.switchThumbOn == null) { // Default: the platform's shape, readable on this screen
            thumbTintList = ColorStateList.valueOf(p.theme.colors.accent); progressTintList = thumbTintList
            progressBackgroundTintList = ColorStateList.valueOf(p.theme.colors.textSecondary)
        }
    }

    fun tiltLabel(ctx: SettingsContext, degrees: Int): String =
        if (degrees == 0) ctx.str(R.string.setting_letter_tilt_upright) else ctx.str(R.string.setting_letter_tilt_value, degrees)

    /** Task 020 C7: the largest angle of the strip's letters, with a piece of the strip that shows it. */
    fun letterTilt(ctx: SettingsContext, p: PanelScope): View {
        val a = p.activity
        var value = ctx.settings.letterTilt
        val label = p.views.panelText("", secondary = false)
        val preview = StripPreview(a, ctx.settings, p.theme)
        val bar = slider(p, StripGeometry.LEAN_TOP / STEP, value / STEP, StripGeometry.LEAN_DEFAULT / STEP)
        fun show() {
            label.text = tiltLabel(ctx, value); preview.tilt = value
            val spoken = if (value == 0) ctx.str(R.string.setting_letter_tilt_upright) else ctx.str(R.string.setting_letter_tilt_spoken, value)
            if (android.os.Build.VERSION.SDK_INT >= 30) bar.stateDescription = spoken else bar.contentDescription = "${ctx.str(R.string.setting_letter_tilt)}, $spoken"
        }
        fun take(v: Int) { value = v; show(); ctx.store.update { it.copy(letterTilt = v) } }
        bar.contentDescription = ctx.str(R.string.setting_letter_tilt)
        bar.keyProgressIncrement = 1
        show()
        bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar, at: Int, fromUser: Boolean) {
                if (at * STEP == value) return
                take(at * STEP)
                if (fromUser && value == StripGeometry.LEAN_DEFAULT) sb.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
            override fun onStartTrackingTouch(sb: SeekBar) {}
            override fun onStopTrackingTouch(sb: SeekBar) {}
        })
        return p.views.panelBox().apply {
            addView(preview, LinearLayout.LayoutParams(-1, -2)); addView(label)
            addView(bar, LinearLayout.LayoutParams(-1, a.dpi(48f)))
            addView(p.views.panelButtons(p.views.panelButton(ctx.str(R.string.setting_letter_tilt_default, StripGeometry.LEAN_DEFAULT)) { bar.progress = StripGeometry.LEAN_DEFAULT / STEP }), LinearLayout.LayoutParams(-1, -2))
        }
    }

    /** Degrees from one place of the slider to the next. */
    private const val STEP = 2
}
