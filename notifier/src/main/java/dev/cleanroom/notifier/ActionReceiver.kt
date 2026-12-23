package dev.cleanroom.notifier

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Receives the notification's own action buttons and the inline reply (task 003 B06.5 test app). */
class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == "alarm") return // the test alarm went off: nothing to do (ThemeFixtures)
        Notifier.onAction(context.applicationContext, intent)
    }
}
