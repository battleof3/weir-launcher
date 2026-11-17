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
import dev.cleanroom.launcher.data.Settings
import dev.cleanroom.launcher.ui.SettingsRows

/** Task 005 C3 settings rows: agenda range, calendars shown. */
object AgendaSettings {
    private fun granted(rows: SettingsRows) =
        rows.activity.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    private fun repo(rows: SettingsRows) = (rows.activity.application as LauncherApp).agenda

    private fun rangeLabel(rows: SettingsRows, d: Int) =
        if (d == 1) rows.activity.getString(R.string.agenda_range_today) else rows.activity.resources.getQuantityString(R.plurals.agenda_days, d, d)

    fun render(rows: SettingsRows, s: Settings) {
        rows.row(R.string.setting_agenda_range, null, R.string.setting_agenda_range_note, valueText = rangeLabel(rows, s.agendaRangeDays)) {
            val ch = AgendaRange.CHOICES
            rows.chooseText(R.string.setting_agenda_range, ch.map { rangeLabel(rows, it) }, ch.indexOf(s.agendaRangeDays)) { i ->
                rows.store.update { it.copy(agendaRangeDays = ch[i]) }
            }
        }
        val ok = granted(rows)
        rows.row(R.string.setting_calendars, null, if (ok) R.string.setting_calendars_note else R.string.setting_calendars_needs_access) {
            if (granted(rows)) chooseCalendars(rows)
            else if (repo(rows).blockedForever(rows.activity)) {
                try { rows.activity.startActivity(Intent(SysSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", rows.activity.packageName, null))) } catch (e: Exception) { }
            } else rows.requestPermission(Manifest.permission.READ_CALENDAR) { ok2 ->
                repo(rows).permissionChanged()
                if (ok2) chooseCalendars(rows)
            }
        }
    }

    /** The agenda was chosen for the top area: ask for the calendar permission if not granted (C1). */
    fun onAgendaChosen(rows: SettingsRows) {
        if (granted(rows) || repo(rows).blockedForever(rows.activity)) return
        rows.requestPermission(Manifest.permission.READ_CALENDAR) { repo(rows).permissionChanged() }
    }

    /** One checkbox per device calendar (name and account); every change is stored at once and the agenda follows without a restart. */
    private fun chooseCalendars(rows: SettingsRows) {
        val act = rows.activity
        val app = act.application as LauncherApp
        Thread {
            val list = app.agenda.calendars()
            act.runOnUiThread {
                if (act.isFinishing || act.isDestroyed) return@runOnUiThread
                if (list.isEmpty()) { android.widget.Toast.makeText(act, R.string.setting_calendars_none, android.widget.Toast.LENGTH_SHORT).show(); return@runOnUiThread }
                val choices = rows.store.current().calendars
                val checked = BooleanArray(list.size) { choices.shown(list[it].id, list[it].systemVisible) }
                val labels = Array(list.size) { i -> list[i].name + if (list[i].account.isNotEmpty() && list[i].account != list[i].name) "\n" + list[i].account else "" }
                AlertDialog.Builder(act)
                    .setTitle(R.string.setting_calendars)
                    .setMultiChoiceItems(labels, checked) { _, which, on -> rows.store.update { it.copy(calendars = it.calendars.with(list[which].id, on)) } }
                    .setPositiveButton(R.string.setting_calendars_done, null)
                    .show()
            }
        }.start()
    }
}
