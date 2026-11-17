package dev.cleanroom.launcher.agenda

import dev.cleanroom.launcher.data.Settings
import dev.cleanroom.launcher.ui.SettingsRows

/** Task 005 C3 settings rows: agenda range, calendars shown. Stub (lead). */
object AgendaSettings {
    fun render(rows: SettingsRows, s: Settings) {}

    /** The agenda was chosen for the top area: ask for the calendar permission if not granted (C1). */
    fun onAgendaChosen(rows: SettingsRows) {}
}
