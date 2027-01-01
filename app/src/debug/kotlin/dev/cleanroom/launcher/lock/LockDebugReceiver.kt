package dev.cleanroom.launcher.lock

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import dev.cleanroom.launcher.DebugAids
import dev.cleanroom.launcher.LauncherApp
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch

/**
 * Task 032 G, debug builds only: `--es style crt --ei ms 300 --ez anyway true` (the settings), `--ef stop 0.5` (the next lock stands still there;
 * -1: off), `--ez whole true` (ends it), `--el block 2000` (the main thread after the first frame), `--es fails refused|silent|no`,
 * `--es throws system|secure|global|no`, `--ez look true` (E's checks again).
 */
class LockDebugReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val app = c.applicationContext as LauncherApp
        i.getStringExtra("style")?.let { v -> app.settings.update { it.copy(lockStyle = if (v == "none") "" else v) } }
        if (i.hasExtra("ms")) app.settings.update { it.copy(lockMs = LockMath.length(i.getIntExtra("ms", 300))) }
        if (i.hasExtra("anyway")) app.settings.update { it.copy(lockAnyway = i.getBooleanExtra("anyway", false)) }
        if (i.hasExtra("stop")) DebugAids.lockStop = i.getFloatExtra("stop", -1f)
        if (i.hasExtra("block")) DebugAids.lockBlock = i.getLongExtra("block", 0)
        i.getStringExtra("fails")?.let { DebugAids.lockFails = it.takeIf { v -> v != "no" } }
        i.getStringExtra("throws")?.let { DebugAids.lockTableThrows = it.takeIf { v -> v != "no" } }
        if (i.getBooleanExtra("whole", false)) DebugAids.locking?.whole()
        if (i.getBooleanExtra("look", false)) MainScope().launch { LockAnimation.look(app) }
        Log.i(LockPlayer.TAG, "set ${app.settings.state.value?.let { "${it.lockStyle.ifEmpty { "none" }} ${it.lockMs} ${it.lockAnyway}" }}")
    }
}
