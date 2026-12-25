package dev.cleanroom.launcher.companion

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import dev.cleanroom.launcher.LauncherApp

/** Task 018 I, debug builds only (tools/companion.sh). */
class CompanionDebugReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val app = c.applicationContext as LauncherApp
        fun say(s: String) { Log.i("WeirCompanion", s) }
        i.getStringExtra("sheet")?.let { CompanionSheet.write(app, it, ::say) }
    }
}
