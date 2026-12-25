package dev.cleanroom.launcher.ui

import android.content.ContentResolver
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper

/**
 * Task 011 B3: watches one system setting. The system may keep its side of an observer for long after it was taken off (until its own
 * next cleanup), and with it everything the observer refers to: here a whole old Home. So each start has an observer of its own, and a
 * stopped one lets go of [look].
 */
class SettingWatch(private val uri: Uri, private val look: () -> Unit) {
    private class Observer(var look: (() -> Unit)?) : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) { look?.invoke() }
    }
    private var on: Observer? = null

    fun start(resolver: ContentResolver) {
        if (on != null) return
        on = Observer(look).also { resolver.registerContentObserver(uri, false, it) }
    }

    fun stop(resolver: ContentResolver) {
        val o = on ?: return
        on = null; o.look = null
        resolver.unregisterContentObserver(o)
    }
}
