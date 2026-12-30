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
        val off = if (s.topContent.hasClock) null else ctx.str(R.string.clock_off)
        // B3: one line for all of them, in both modes; the rows themselves only show in Advanced then.
        if (off != null) b.action("clock_off", off, ctx.str(R.string.clock_off_go), null) { ctx.open(SettingsCategory.HOME, "top_content") }
        b.rows(off) {
            choice("clock_layout", ctx.str(R.string.setting_clock_layout), null, ClockLayout.entries.map { ctx.str(label(it)) }, s.clockLayout.ordinal,
                keywords = listOf("time", "face")) { i -> ctx.store.update { it.copy(clockLayout = ClockLayout.entries[i]) } }
        }
        contents(b, ctx, off)
        ClockLookPanel.build(b, ctx, off)
    }

    /** Tasks 025 A4 and 030: the four extras as check marks in one row, whose summary names what Home shows of them. */
    private fun contents(b: SectionBuilder, ctx: SettingsContext, off: String?) {
        val all = checks(ctx)
        val on = named(all)
        val missing = off == null && all.any { it.attention }
        b.rows(off, attention = missing, parts = all.map { RowPart(it.id, it.title, ctx.str(if (it.on) R.string.setting_on else R.string.setting_off), listOfNotNull(it.note) + it.words, needs = off ?: it.why) }) {
            panel("clock_show", ctx.str(R.string.clock_show), if (on.isEmpty()) ctx.str(R.string.clock_show_none) else on.joinToString(", ") { it.title },
                if (missing) ctx.str(R.string.setting_access_missing) else null, keywords = listOf("also", "show", "extras")) { p -> CheckPanel(p) { checks(ctx).filter { ctx.full("clock_show") || it.why == null || it.attention } } }
        }
    }

    /** The ones that are on and that the layout can show. */
    internal fun named(all: List<Check>) = all.filter { it.on && it.why == null }

    private fun checks(ctx: SettingsContext): List<Check> {
        val s = ctx.store.current()
        val glance = if (s.clockLayout == ClockLayout.GLANCE) null else ctx.str(R.string.setting_glance_only)
        val steps = StepSource.state(ctx.activity)
        val screen = ScreenTime.state(ctx.activity)
        return listOf(
            Check("clock_alarm", ctx.str(R.string.setting_show_alarm), ctx.str(R.string.setting_show_alarm_note), s.showAlarm) { on -> ctx.store.update { it.copy(showAlarm = on) }; true },
            Check("clock_battery", ctx.str(R.string.setting_show_battery), ctx.str(R.string.setting_show_battery_note), s.showBattery, words = listOf("charge", "power")) { on ->
                ctx.store.update { it.copy(showBattery = on) }; true
            },
            Check("clock_steps", ctx.str(R.string.setting_show_steps), ctx.str(R.string.setting_show_steps_note), s.showSteps && (steps == StepSource.State.OK),
                words = listOf("walk", "health"), attention = s.showSteps && steps == StepSource.State.NO_ACCESS && glance == null,
                why = when (steps) {
                    StepSource.State.LEFT_OUT -> ctx.str(R.string.setting_left_out)
                    StepSource.State.NO_SENSOR -> ctx.str(R.string.setting_steps_no_sensor)
                    else -> glance
                }, ask = { p, done -> stepsPanel(ctx, p, done) }) { on -> if (on && !StepSource.hasAccess(ctx.activity)) false else { ctx.store.update { it.copy(showSteps = on) }; true } },
            Check("clock_screen_time", ctx.str(R.string.setting_show_screen_time), ctx.str(R.string.setting_show_screen_time_note), s.showScreenTime && screen == ScreenTime.State.OK,
                words = listOf("usage"), attention = s.showScreenTime && screen == ScreenTime.State.NO_ACCESS && glance == null,
                why = when (screen) {
                    ScreenTime.State.LEFT_OUT -> ctx.str(R.string.setting_left_out)
                    ScreenTime.State.TOO_OLD -> ctx.str(R.string.setting_screen_time_old)
                    else -> glance
                }, ask = { p, done -> screenTimePanel(ctx, p, done) }) { on -> if (on && !ScreenTime.hasAccess(ctx.activity)) false else { ctx.store.update { it.copy(showScreenTime = on) }; true } },
        )
    }

    /** B3: explain, then the activity permission. The wish is stored first, so a refusal shows as "access is missing" with a way back. */
    private fun stepsPanel(ctx: SettingsContext, p: PanelScope, done: () -> Unit) = explain(ctx, p, done, R.string.steps_explain_title, R.string.steps_explain, R.string.explain_continue) {
        ctx.store.update { it.copy(showSteps = true) }
        val before = ctx.activity.shouldShowRequestPermissionRationale(StepSource.PERMISSION)
        ctx.requestPermission(StepSource.PERMISSION) { ok ->
            if (ok) return@requestPermission
            // Refused for good earlier: Android shows no dialog any more, so the app's own page is the way to grant it.
            if (!before && !ctx.activity.shouldShowRequestPermissionRationale(StepSource.PERMISSION)) NotificationAccess.openAppDetails(ctx.activity)
            else ctx.message(R.string.steps_denied)
        }
    }

    /** B3: explain what usage access is, then the system's own screen for it. */
    private fun screenTimePanel(ctx: SettingsContext, p: PanelScope, done: () -> Unit) = explain(ctx, p, done, R.string.screen_time_explain_title, R.string.screen_time_explain, R.string.explain_open_settings) {
        ctx.store.update { it.copy(showScreenTime = true) }
        val a = ctx.activity
        for (i in listOf(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.fromParts("package", a.packageName, null)), Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)))
            try { a.startActivity(i); break } catch (_: Exception) { }
    }

    private fun explain(ctx: SettingsContext, p: PanelScope, done: () -> Unit, title: Int, text: Int, go: Int, onGo: () -> Unit) = p.views.question(ctx.str(title), ctx.str(text),
        p.views.panelButton(ctx.str(go)) { done(); onGo() }, p.views.panelButton(ctx.str(android.R.string.cancel)) { done() })
}
