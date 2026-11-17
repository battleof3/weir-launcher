package dev.cleanroom.launcher.agenda

import android.content.Context
import dev.cleanroom.launcher.data.Settings
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Task 005 C: the agenda data, kept ready in memory so the sheet and the top area never wait (C1).
 * Reads CalendarContract.Instances on [io]; updates on provider change notifications and at day change; never polls.
 * Groundwork stub (lead); the agenda worker implements it.
 */
class AgendaRepository(private val context: Context, private val scope: CoroutineScope, private val io: CoroutineDispatcher) {
    private val _state = MutableStateFlow(AgendaState.INITIAL)
    val state: StateFlow<AgendaState> = _state

    /** Range or calendars-shown changed (or first settings delivery). */
    fun onSettings(s: Settings) {}

    /** The calendar permission may have changed (granted from a prompt, or revoked in system settings). */
    fun permissionChanged() {}

    /** The device's calendars for the "calendars shown" setting. Call off the main thread. */
    fun calendars(): List<CalendarInfo> = emptyList()
}
