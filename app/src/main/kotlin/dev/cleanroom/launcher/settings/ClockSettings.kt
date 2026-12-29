package dev.cleanroom.launcher.settings

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.data.ClockLayout
import dev.cleanroom.launcher.notif.NotificationAccess
import dev.cleanroom.launcher.ui.clock.ScreenTime
import dev.cleanroom.launcher.ui.clock.StepSource

/** Task 008 B: the clock's layout, its extras (next alarm, battery) and Glance's tiles that need access (steps, screen time). */
object ClockSettings {
    fun label(l: ClockLayout): Int = when (l) {
        ClockLayout.STANDARD -> R.string.clock_layout_standard
        ClockLayout.BIG -> R.string.clock_layout_big
        ClockLayout.ONE_LINE -> R.string.clock_layout_one_line
        ClockLayout.ANALOG -> R.string.clock_layout_analog
        ClockLayout.GLANCE -> R.string.clock_layout_glance
    }

    fun build(b: SectionBuilder, ctx: SettingsContext) {
        val s = ctx.settings
        b.choice("clock_layout", ctx.str(R.string.setting_clock_layout),
            ctx.str(if (s.topContent.hasClock) R.string.setting_clock_layout_note else R.string.setting_clock_layout_note_off),
            ClockLayout.entries.map { ctx.str(label(it)) }, s.clockLayout.ordinal, keywords = listOf("time", "face")) { i -> ctx.store.update { it.copy(clockLayout = ClockLayout.entries[i]) } }
        ClockLookPanel.build(b, ctx)
        b.toggle("clock_alarm", ctx.str(R.string.setting_show_alarm), ctx.str(R.string.setting_show_alarm_note), s.showAlarm) { on ->
            ctx.store.update { it.copy(showAlarm = on) }; true
        }
        b.toggle("clock_battery", ctx.str(R.string.setting_show_battery), ctx.str(R.string.setting_show_battery_note), s.showBattery,
            keywords = listOf("charge", "power")) { on -> ctx.store.update { it.copy(showBattery = on) }; true }
        val glance = s.clockLayout == ClockLayout.GLANCE
        val steps = StepSource.state(ctx.activity)
        b.toggle("clock_steps", ctx.str(R.string.setting_show_steps), ctx.str(when (steps) {
            StepSource.State.LEFT_OUT -> R.string.setting_left_out
            StepSource.State.NO_SENSOR -> R.string.setting_steps_no_sensor
            StepSource.State.NO_ACCESS -> if (s.showSteps) R.string.setting_access_missing else R.string.setting_show_steps_note
            StepSource.State.OK -> if (glance) R.string.setting_show_steps_note else R.string.setting_glance_only
        }), s.showSteps && steps == StepSource.State.OK, enabled = steps == StepSource.State.OK || steps == StepSource.State.NO_ACCESS,
            keywords = listOf("walk", "health"), panel = { stepsPanel(ctx, it) }) { on -> turnSteps(ctx, on) }
        val screen = ScreenTime.state(ctx.activity)
        b.toggle("clock_screen_time", ctx.str(R.string.setting_show_screen_time), ctx.str(when (screen) {
            ScreenTime.State.LEFT_OUT -> R.string.setting_left_out
            ScreenTime.State.TOO_OLD -> R.string.setting_screen_time_old
            ScreenTime.State.NO_ACCESS -> if (s.showScreenTime) R.string.setting_access_missing else R.string.setting_show_screen_time_note
            ScreenTime.State.OK -> if (glance) R.string.setting_show_screen_time_note else R.string.setting_glance_only
        }), s.showScreenTime && screen == ScreenTime.State.OK, enabled = screen == ScreenTime.State.OK || screen == ScreenTime.State.NO_ACCESS,
            keywords = listOf("usage"), panel = { screenTimePanel(ctx, it) }) { on -> turnScreenTime(ctx, on) }
    }

    private fun turnSteps(ctx: SettingsContext, on: Boolean): Boolean {
        if (!on) { ctx.store.update { it.copy(showSteps = false) }; return true }
        if (StepSource.hasAccess(ctx.activity)) { ctx.store.update { it.copy(showSteps = true) }; return true }
        ctx.expand("clock_steps")
        return false
    }

    /** B3: explain, then the activity permission. The wish is stored first, so a refusal shows as "access is missing" with a way back. */
    private fun stepsPanel(ctx: SettingsContext, p: PanelScope) = explain(ctx, p, R.string.steps_explain_title, R.string.steps_explain, R.string.explain_continue) {
        ctx.store.update { it.copy(showSteps = true) }
        val before = ctx.activity.shouldShowRequestPermissionRationale(StepSource.PERMISSION)
        ctx.requestPermission(StepSource.PERMISSION) { ok ->
            if (ok) return@requestPermission
            // Refused for good earlier: Android shows no dialog any more, so the app's own page is the way to grant it.
            if (!before && !ctx.activity.shouldShowRequestPermissionRationale(StepSource.PERMISSION)) NotificationAccess.openAppDetails(ctx.activity)
            else ctx.message(R.string.steps_denied)
        }
    }

    private fun turnScreenTime(ctx: SettingsContext, on: Boolean): Boolean {
        if (!on) { ctx.store.update { it.copy(showScreenTime = false) }; return true }
        if (ScreenTime.hasAccess(ctx.activity)) { ctx.store.update { it.copy(showScreenTime = true) }; return true }
        ctx.expand("clock_screen_time")
        return false
    }

    /** B3: explain what usage access is, then the system's own screen for it. */
    private fun screenTimePanel(ctx: SettingsContext, p: PanelScope) = explain(ctx, p, R.string.screen_time_explain_title, R.string.screen_time_explain, R.string.explain_open_settings) {
        ctx.store.update { it.copy(showScreenTime = true) }
        val a = ctx.activity
        for (i in listOf(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.fromParts("package", a.packageName, null)), Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)))
            try { a.startActivity(i); break } catch (_: Exception) { }
    }

    private fun explain(ctx: SettingsContext, p: PanelScope, title: Int, text: Int, go: Int, onGo: () -> Unit) = p.views.question(ctx.str(title), ctx.str(text),
        p.views.panelButton(ctx.str(go)) { p.close(); onGo() }, p.views.panelButton(ctx.str(android.R.string.cancel)) { p.close() })
}
