package dev.cleanroom.launcher.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings

/**
 * Tasks 017 C4 and 018 D2, H: whether what moves by itself may move now. HomeActivity reports [front] (Home or the app list is the
 * front-most surface: no search, sheet, panel, menu, dialog, shade, lock screen or other app over it); battery saver and the
 * system's animation switch are followed here, only while someone listens and the launcher is on screen. With both tasks'
 * settings off nobody listens, and nothing is registered. Main thread only.
 */
class HomeFront(private val context: Context) {
    interface Listener { fun onFrontChanged() }

    /** Home or the app list is front-most, resumed and has the window's focus. */
    var front = false
        set(v) { if (field != v) { field = v; tell() } }
    /** Between the activity's onStart and onStop. */
    var started = false
        set(v) { if (field != v) { field = v; follow(); tell() } }
    var saver = false
        private set
    var animations = true
        private set

    private val listeners = ArrayList<Listener>()
    fun add(l: Listener) { if (l !in listeners) { listeners += l; follow() } }
    fun remove(l: Listener) { if (listeners.remove(l)) follow() }
    val used get() = listeners.isNotEmpty()

    private var following = false
    private val receiver = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) = look() }
    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) { override fun onChange(selfChange: Boolean) = look() }

    private fun follow() {
        val want = started && listeners.isNotEmpty()
        if (want == following) return
        following = want
        if (want) {
            context.registerReceiver(receiver, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED), Context.RECEIVER_NOT_EXPORTED)
            context.contentResolver.registerContentObserver(Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false, observer)
            look()
        } else {
            context.unregisterReceiver(receiver)
            context.contentResolver.unregisterContentObserver(observer)
        }
    }

    private fun look() {
        val s = context.getSystemService(PowerManager::class.java).isPowerSaveMode
        val a = Motion.enabled(context)
        if (s == saver && a == animations) return
        saver = s; animations = a
        tell()
    }

    private fun tell() { for (l in listeners.toList()) l.onFrontChanged() }
}
