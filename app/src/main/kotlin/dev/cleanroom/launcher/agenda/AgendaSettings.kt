package dev.cleanroom.launcher.agenda

import android.Manifest
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings as SysSettings
import dev.cleanroom.launcher.LauncherApp
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.data.AgendaRange
import dev.cleanroom.launcher.settings.SectionBuilder
import dev.cleanroom.launcher.settings.SettingsContext
import dev.cleanroom.launcher.theme.ThemeKit

/** Task 005 C3 settings rows: agenda range, calendars shown. Task 007: described as items of the Clock, weather and agenda category. */
object AgendaSettings {
    private fun granted(ctx: SettingsContext) =
        ctx.activity.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    private fun repo(ctx: SettingsContext) = (ctx.activity.application as LauncherApp).agenda

    fun rangeLabel(ctx: SettingsContext, d: Int) =
        if (d == 1) ctx.str(R.string.agenda_range_today) else ctx.activity.resources.getQuantityString(R.plurals.agenda_days, d, d)

    fun build(b: SectionBuilder, ctx: SettingsContext) {
        val s = ctx.settings
        val ch = AgendaRange.CHOICES
        b.choice("agenda_range", ctx.str(R.string.setting_agenda_range), ctx.str(R.string.setting_agenda_range_note),
            ch.map { rangeLabel(ctx, it) }, ch.indexOf(s.agendaRangeDays)) { i -> ctx.store.update { it.copy(agendaRangeDays = ch[i]) } }
        val ok = granted(ctx)
        b.action("agenda_calendars", ctx.str(R.string.setting_calendars), null,
            ctx.str(if (ok) R.string.setting_calendars_note else R.string.setting_calendars_needs_access), keywords = listOf("calendar")) {
            if (granted(ctx)) chooseCalendars(ctx)
            else if (repo(ctx).blockedForever(ctx.activity)) {
                try { ctx.activity.startActivity(Intent(SysSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ctx.activity.packageName, null))) } catch (e: Exception) { }
            } else ctx.requestPermission(Manifest.permission.READ_CALENDAR) { ok2 ->
                repo(ctx).permissionChanged()
                if (ok2) chooseCalendars(ctx)
            }
        }
    }

    /** The agenda was chosen for the top area: ask for the calendar permission if not granted (C1). */
    fun onAgendaChosen(ctx: SettingsContext) {
        if (granted(ctx) || repo(ctx).blockedForever(ctx.activity)) return
        ctx.requestPermission(Manifest.permission.READ_CALENDAR) { repo(ctx).permissionChanged() }
    }

    /** One checkbox per device calendar (name and account); every change is stored at once and the agenda follows without a restart. */
    private fun chooseCalendars(ctx: SettingsContext) {
        val act = ctx.activity
        val app = act.application as LauncherApp
        Thread {
            val list = app.agenda.calendars()
            act.runOnUiThread {
                if (act.isFinishing || act.isDestroyed) return@runOnUiThread
                if (list.isEmpty()) { ctx.message(R.string.setting_calendars_none); return@runOnUiThread }
                val choices = ctx.store.current().calendars
                val checked = BooleanArray(list.size) { choices.shown(list[it].id, list[it].systemVisible) }
                val labels = Array(list.size) { i -> list[i].name + if (list[i].account.isNotEmpty() && list[i].account != list[i].name) "\n" + list[i].account else "" }
                ThemeKit.show(AlertDialog.Builder(act)
                    .setTitle(R.string.setting_calendars)
                    .setMultiChoiceItems(labels, checked) { _, which, on -> ctx.store.update { it.copy(calendars = it.calendars.with(list[which].id, on)) } }
                    .setPositiveButton(R.string.setting_calendars_done, null))
            }
        }.start()
    }
}
