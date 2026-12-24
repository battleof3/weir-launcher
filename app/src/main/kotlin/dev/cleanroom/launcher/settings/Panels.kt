package dev.cleanroom.launcher.settings

import android.content.res.ColorStateList
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.SeekBar
import dev.cleanroom.launcher.LauncherApp
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.agenda.AgendaState
import dev.cleanroom.launcher.data.Settings
import dev.cleanroom.launcher.data.TopContent
import dev.cleanroom.launcher.notif.NotificationAccess
import dev.cleanroom.launcher.theme.ThemeKit
import dev.cleanroom.launcher.ui.HeightSnap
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

    /** Top area height: automatic, or a slider from none to most of the screen (task 004 B4) with the snap of answer 007 §2. */
    fun topHeight(ctx: SettingsContext, p: PanelScope): View {
        val a = p.activity
        val dm = a.resources.displayMetrics
        val maxDp = ((dm.heightPixels / dm.density) * 0.8f).toInt()
        val s0 = ctx.settings
        // The snap point: the height the content needs in full (the clock's; the widget's own default); none for "nothing".
        val app = a.application as LauncherApp
        val ag = app.agenda.state.value
        val point = TopArea.snapPointDp(a, s0, app.weather.display.value,
            if (ag.status == AgendaState.Status.READY) ag.events else emptyList(), app.topAreaWidthPx)?.takeIf { it in 1..maxDp }
        val autoDp = point ?: 0
        var auto = s0.topHeightDp == Settings.TOP_HEIGHT_AUTO
        // While on automatic the control shows the height the content has by itself (DECISIONS r14); unticking keeps that height.
        var value = if (auto) autoDp else s0.topHeightDp.coerceIn(0, maxDp)
        var touching = false
        val snapName = ctx.str(when (s0.topContent) {
            TopContent.CLOCK -> R.string.setting_top_height_snap_clock
            TopContent.CLOCK_AGENDA -> R.string.setting_top_height_snap_agenda
            else -> R.string.setting_top_height_snap_widget
        })
        val label = p.views.panelText("", secondary = false)
        fun showLabel() {
            label.text = ctx.str(R.string.setting_top_height_value, value) + if (point != null && value == point && !auto) " · $snapName" else ""
        }
        showLabel()
        val bar = TickSeekBar(a).apply {
            contentDescription = ctx.str(R.string.setting_top_height)
            max = maxDp; progress = value; isEnabled = !auto; tickAt = point ?: -1
            ThemeKit.tintSeek(this, p.theme)
            if (p.theme.colors.switchThumbOn == null) { // Default: the platform's shape, readable on this screen
                thumbTintList = ColorStateList.valueOf(p.theme.colors.accent); progressTintList = thumbTintList
                progressBackgroundTintList = ColorStateList.valueOf(p.theme.colors.textSecondary)
            }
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
        val cb = CheckBox(a).apply {
            setText(R.string.setting_top_height_dialog_auto); isChecked = auto
            typeface = ThemeKit.typeface(a, p.theme.type.body)
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START // beside its box also when the text runs the other way (QA r23 visual 2)
            ThemeKit.tintCompound(this, p.theme)
            if (p.theme.colors.switchThumbOn == null) buttonTintList = ColorStateList(
                arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(p.theme.colors.accent, p.theme.colors.textSecondary))
            minHeight = a.dpi(48f) // after the button: setting one replaces the minimum by its own height
            if (p.theme.colors.switchThumbOn != null) setPaddingRelative(a.dpi(10f), 0, 0, 0) // the theme's mark brings no space of its own
            setOnCheckedChangeListener { _, on ->
                auto = on; bar.isEnabled = !on
                if (on) { value = autoDp; bar.progress = value }
                showLabel()
                ctx.store.update { it.copy(topHeightDp = if (on) Settings.TOP_HEIGHT_AUTO else value) }
            }
        }
        return p.views.panelBox().apply {
            addView(cb, LinearLayout.LayoutParams(-1, -2)); addView(label); addView(bar, LinearLayout.LayoutParams(-1, a.dpi(48f)))
        }
    }
}
