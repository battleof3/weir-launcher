package dev.cleanroom.launcher.agenda

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings as SysSettings
import android.view.View
import android.widget.LinearLayout
import dev.cleanroom.launcher.LauncherApp
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.data.AgendaRange
import dev.cleanroom.launcher.settings.PanelScope
import dev.cleanroom.launcher.settings.SectionBuilder
import dev.cleanroom.launcher.settings.SettingsContext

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
        val off = if (repo(ctx).isUsed(s)) null else ctx.str(R.string.agenda_off)
        val ok = granted(ctx)
        b.rows(off, attention = off == null && !ok) {
        panel("agenda_calendars", ctx.str(R.string.setting_calendars), null,
            ctx.str(if (ok) R.string.setting_calendars_note else R.string.setting_calendars_needs_access), keywords = listOf("calendar"), ready = {
            if (granted(ctx)) true
            else if (repo(ctx).blockedForever(ctx.activity)) {
                try { ctx.activity.startActivity(Intent(SysSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ctx.activity.packageName, null))) } catch (e: Exception) { }
                false
            } else {
                ctx.requestPermission(Manifest.permission.READ_CALENDAR) { ok2 ->
                    repo(ctx).permissionChanged()
                    if (ok2) ctx.expand("agenda_calendars")
                }
                false
            }
        }) { calendars(ctx, it) }
        }
        b.rows(off, changed = if (s.agendaRangeDays == AgendaRange.DEFAULT) 0 else 1) {
            choice("agenda_range", ctx.str(R.string.setting_agenda_range), ctx.str(R.string.setting_agenda_range_note),
                ch.map { rangeLabel(ctx, it) }, ch.indexOf(s.agendaRangeDays)) { i -> ctx.store.update { it.copy(agendaRangeDays = ch[i]) } }
        }
    }

    /** The agenda was chosen for the top area: ask for the calendar permission if not granted (C1). */
    fun onAgendaChosen(ctx: SettingsContext) {
        if (granted(ctx) || repo(ctx).blockedForever(ctx.activity)) return
        ctx.requestPermission(Manifest.permission.READ_CALENDAR) { repo(ctx).permissionChanged() }
    }

    /** One check box per device calendar (name and account); every change is stored at once and the agenda follows without a restart. */
    private fun calendars(ctx: SettingsContext, p: PanelScope): View {
        val act = ctx.activity
        val app = act.application as LauncherApp
        val box = LinearLayout(act).apply { orientation = LinearLayout.VERTICAL }
        fun text(res: Int) = box.addView(p.views.panelBox().apply { addView(p.views.panelText(ctx.str(res))) }, LinearLayout.LayoutParams(-1, -2))
        if (!granted(ctx)) { text(R.string.setting_calendars_needs_access); return box }
        Thread {
            val list = app.agenda.calendars()
            act.runOnUiThread {
                if (act.isFinishing || act.isDestroyed) return@runOnUiThread
                if (list.isEmpty()) { text(R.string.setting_calendars_none); return@runOnUiThread }
                val choices = ctx.store.current().calendars
                for (c in list) box.addView(p.views.optionRow(c.name, c.account.takeIf { it.isNotEmpty() && it != c.name }, null, choices.shown(c.id, c.systemVisible), multi = true, part = "agenda_calendars") { mark ->
                    mark.isChecked = !mark.isChecked
                    ctx.store.update { it.copy(calendars = it.calendars.with(c.id, mark.isChecked)) }
                }, LinearLayout.LayoutParams(-1, -2))
            }
        }.start()
        return box
    }
}
