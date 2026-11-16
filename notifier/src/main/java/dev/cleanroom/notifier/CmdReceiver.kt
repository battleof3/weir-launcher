package dev.cleanroom.notifier

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class CmdReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        intent.extras?.let { Notifier.handle(context.applicationContext, it) }
    }
}
