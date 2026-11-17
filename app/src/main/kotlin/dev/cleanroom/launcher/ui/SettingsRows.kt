package dev.cleanroom.launcher.ui

import android.app.Activity
import dev.cleanroom.launcher.data.SettingsStore

/**
 * Task 005: what a feature's settings section can use from the settings screen (rows in its look, choice dialogs,
 * runtime permissions). Implemented by SettingsActivity; the weather and agenda sections render through it.
 */
interface SettingsRows {
    val activity: Activity
    val store: SettingsStore
    fun row(title: Int, value: Int?, note: Int? = null, valueText: String? = null, enabled: Boolean = true, onClick: () -> Unit)
    fun switchRow(title: Int, note: Int, checked: Boolean, onChange: (Boolean) -> Unit)
    /** [onChange] returns whether the new state is accepted (otherwise the switch flips back). */
    fun switchRowChecked(title: Int, note: Int, checked: Boolean, onChange: (Boolean) -> Boolean)
    fun choose(title: Int, options: List<Int>, current: Int, apply: (Int) -> Unit)
    fun chooseText(title: Int, options: List<String>, current: Int, apply: (Int) -> Unit)
    /** Runtime permission request; [onResult] gets whether it was granted. */
    fun requestPermission(permission: String, onResult: (Boolean) -> Unit)
    /** Rebuilds the screen from the current settings. */
    fun render()
}
