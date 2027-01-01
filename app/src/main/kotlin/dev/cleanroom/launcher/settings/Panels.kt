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
import dev.cleanroom.launcher.ui.StripTuning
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

    /** 05 §2a's explanation of the accessibility access, in the page; [later]: "Not now". */
    fun lockAccess(ctx: SettingsContext, p: PanelScope, title: Int = R.string.dot_lock_dialog_title, message: Int = R.string.dot_lock_dialog_message, later: () -> Unit): View = p.views.question(
        ctx.str(title), ctx.str(message),
        p.views.panelButton(ctx.str(R.string.dot_lock_dialog_open)) { system(ctx, android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
        p.views.panelButton(ctx.str(R.string.dot_lock_dialog_info)) { NotificationAccess.openAppDetails(ctx.activity) },
        p.views.panelButton(ctx.str(R.string.dot_lock_dialog_later)) { later() },
    )
    private fun system(ctx: SettingsContext, i: android.content.Intent) { try { ctx.activity.startActivity(i) } catch (e: Exception) { ctx.message(R.string.action_failed) } }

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
                override fun onProgressChanged(sb: SeekBar, at: Int, fromUser: Boolean) {
                    if (busy || !fromUser) return
                    val prev = value
                    val v = HeightSnap.step(prev, at, point, touching)
                    if (v != at) { busy = true; sb.progress = v; busy = false }
                    value = v
                    showLabel()
                    if (point != null && v == point && prev != point) sb.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    p.views.used.by(sb.parent as View, "top_height_value", true) { ctx.store.update { it.copy(topHeightDp = value) } }
                }
                override fun onStartTrackingTouch(sb: SeekBar) { touching = true }
                override fun onStopTrackingTouch(sb: SeekBar) { touching = false }
            })
        }
        return p.views.panelBox().apply { setPaddingRelative(0, paddingTop, 0, paddingBottom); addView(sliderBox(p, label, bar)) }
    }

    /** A slider with its value above it: what stays drawn of the page while it moves (task 025 F1). */
    internal fun sliderBox(p: PanelScope, label: View, bar: View) = LinearLayout(p.activity).apply {
        orientation = LinearLayout.VERTICAL
        setPaddingRelative(p.views.padPx, 0, p.views.padPx, 0)
        addView(label); addView(bar, LinearLayout.LayoutParams(-1, p.activity.dpi(48f)))
        layoutParams = LinearLayout.LayoutParams(-1, -2)
    }

    internal fun slider(p: PanelScope, most: Int, value: Int, tick: Int) = TickSeekBar(p.activity).apply {
        max = most; progress = value; tickAt = tick
        ThemeKit.tintSeek(this, p.theme)
        if (p.theme.colors.switchThumbOn == null) { // Default: the platform's shape, readable on this screen
            thumbTintList = ColorStateList.valueOf(p.theme.colors.accent); progressTintList = thumbTintList
            progressBackgroundTintList = ColorStateList.valueOf(p.theme.colors.textSecondary)
        }
    }

    /** Tasks 020 C7, 023 E and 026 C3: the three sliders of the strip's bulge. [spoken] is a plural-free text with the number in it. */
    enum class Bulge(val id: String, val title: Int, val from: Int, val to: Int, val step: Int, val default: Int, private val shown: Int, private val spoken: Int, val back: Int,
        val get: (dev.cleanroom.launcher.data.Settings) -> Int, val with: (dev.cleanroom.launcher.data.Settings, Int) -> dev.cleanroom.launcher.data.Settings) {
        TRAVEL("letter_travel", R.string.setting_letter_travel, StripTuning.TRAVEL_FROM, StripTuning.TRAVEL_TO, 1, StripTuning.TRAVEL_DEFAULT,
            R.string.setting_percent, R.string.setting_letter_travel_spoken, R.string.setting_percent_default, { it.letterTravel }, { s, v -> s.copy(letterTravel = v) }),
        DISTANCE("letter_distance", R.string.setting_letter_distance, StripTuning.DISTANCE_FROM, StripTuning.DISTANCE_TO, 1, StripTuning.DISTANCE_DEFAULT,
            R.string.setting_dp, R.string.setting_dp, R.string.setting_dp_default, { it.letterDistance }, { s, v -> s.copy(letterDistance = v) }),
        TILT("letter_tilt", R.string.setting_letter_tilt, 0, StripTuning.TILT_TO, StripTuning.TILT_STEP, StripTuning.TILT_DEFAULT,
            R.string.setting_letter_tilt_value, R.string.setting_letter_tilt_spoken, R.string.setting_letter_tilt_default, { it.letterTilt }, { s, v -> s.copy(letterTilt = v) });

        fun label(ctx: SettingsContext, v: Int): String = if (this == TILT && v == 0) ctx.str(R.string.setting_letter_tilt_upright) else ctx.str(shown, v)
        fun say(ctx: SettingsContext, v: Int): String = if (this == TILT && v == 0) label(ctx, v) else ctx.str(spoken, v)
    }

    fun label(ctx: SettingsContext, b: Bulge): String = b.label(ctx, b.get(ctx.settings))

    /** One of the bulge's sliders. It leaves the strip's side of the card free, for the letters behind it (025 F5). */
    fun bulge(ctx: SettingsContext, p: PanelScope, b: Bulge): View {
        val a = p.activity
        var value = b.get(ctx.settings)
        val label = p.views.panelText("", secondary = false)
        val bar = slider(p, (b.to - b.from) / b.step, (value - b.from) / b.step, (b.default - b.from) / b.step)
        fun show() {
            label.text = b.label(ctx, value)
            val spoken = b.say(ctx, value)
            if (android.os.Build.VERSION.SDK_INT >= 30) bar.stateDescription = spoken else bar.contentDescription = "${ctx.str(b.title)}, $spoken"
        }
        fun take(v: Int) { p.views.used.by(bar.parent as View, b.id, true) { value = v; show(); ctx.store.update { b.with(it, v) } } }
        bar.contentDescription = ctx.str(b.title)
        bar.keyProgressIncrement = 1
        show()
        bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar, at: Int, fromUser: Boolean) {
                val v = b.from + at * b.step
                if (v == value) return
                take(v)
                if (fromUser && value == b.default) sb.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
            override fun onStartTrackingTouch(sb: SeekBar) {}
            override fun onStopTrackingTouch(sb: SeekBar) {}
        })
        return p.views.panelBox().apply {
            setPaddingRelative(0, paddingTop, 0, paddingBottom)
            layoutDirection = View.LAYOUT_DIRECTION_LTR // the strip's side is a side of the screen
            val rtl = a.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
            fun turned(v: View) = v.apply { layoutDirection = if (rtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR }
            addView(turned(sliderBox(p, label, bar)), LinearLayout.LayoutParams(a.dpi(NARROW_DP) + 2 * p.views.padPx, -2).apply { gravity = if (ctx.settings.stripLeft) android.view.Gravity.RIGHT else android.view.Gravity.LEFT })
            addView(turned(p.views.panelButtons(p.views.panelButton(ctx.str(b.back, b.default)) { bar.progress = (b.default - b.from) / b.step })), LinearLayout.LayoutParams(-1, -2).apply { marginStart = p.views.padPx; marginEnd = p.views.padPx })
        }
    }

    /** The least a slider is long (025 F5). */
    private const val NARROW_DP = 190f
}
