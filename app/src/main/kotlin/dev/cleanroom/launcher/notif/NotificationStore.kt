package dev.cleanroom.launcher.notif

import android.app.Application
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.content.ComponentName
import android.os.Bundle
import android.os.SystemClock
import android.os.Handler
import android.os.Looper
import android.os.UserManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Holds the active notifications in memory (spec 06 §10: never on disk, never in logs) and publishes what the rows and
 * the panel need. Everything runs on the main thread, where the listener service delivers its callbacks.
 * Changes are coalesced (quiet period [QUIET_MS], ceiling [MAX_HOLD_MS]) so that bursts do not flicker (§9.5).
 */
class NotificationStore(private val app: Application) {
    private val engine = NotifEngine()
    private val handler = Handler(Looper.getMainLooper())
    private val userManager = app.getSystemService(UserManager::class.java)
    private val intents = HashMap<String, Array<PendingIntent?>>()
    /** The platform actions behind [NotifData.actions], by notification key (memory only). */
    private val actionRefs = HashMap<String, List<Pair<Int, android.app.Notification.Action>>>()
    private val coalescer = Coalescer(QUIET_MS, MAX_HOLD_MS)

    private var listener: NotificationListenerService? = null
    private var enabled = false

    /** Previews by app, empty while the feature is off or the listener is disconnected. */
    private val _previews = MutableStateFlow<Map<AppId, PreviewInfo>>(emptyMap())
    val previews: StateFlow<Map<AppId, PreviewInfo>> = _previews

    /** Bumped whenever the notification set changed; an open panel re-reads its list. */
    private val _revision = MutableStateFlow(0)
    val revision: StateFlow<Int> = _revision

    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected

    /** True when access is granted and the feature is on, but recovery of the listener did not work (§1.7). */
    private val _broken = MutableStateFlow(false)
    val broken: StateFlow<Boolean> = _broken

    private var publishScheduled = false
    private val publishTask = Runnable { publishScheduled = false; coalescer.published(); publishNow() }

    /** True once the notification set of this process has been read (listener connected and snapshot published). */
    private val _synced = MutableStateFlow(false)
    val synced: StateFlow<Boolean> = _synced
    private val healthTask = Runnable { healthStep() }
    private var healthStage = 0

    // ------------------------------------------------------------------ settings

    fun setEnabled(on: Boolean) {
        if (on == enabled) return
        enabled = on
        if (on) { listener?.let { resync(it, immediate = true) } } else { handler.removeCallbacks(disconnectClear); clearAll() }
    }

    /** Live settings that change what is shown (B06.4, B06.6): applied at once, no restart. */
    fun setOptions(showCallProgress: Boolean, groupPreview: dev.cleanroom.launcher.data.GroupPreview) {
        if (engine.showCallProgress == showCallProgress && engine.groupPreview == groupPreview) return
        engine.showCallProgress = showCallProgress; engine.groupPreview = groupPreview
        if (enabled) { handler.removeCallbacks(publishTask); publishScheduled = false; coalescer.published(); publishNow() }
    }

    // ------------------------------------------------------------------ listener callbacks

    fun onConnected(l: NotificationListenerService) {
        listener = l
        _connected.value = true
        _broken.value = false
        handler.removeCallbacks(healthTask); healthStage = 0
        handler.removeCallbacks(disconnectClear) // a quick reconnect (see onDisconnected) keeps what is shown
        if (enabled) resync(l, immediate = true) // the first look at the shade must not wait: Home may be waiting for it
    }

    /**
     * Stale previews must never stay on screen (§9.7), so a lost listener clears them, but not at the very instant: right
     * after a process start the platform connects the listener, drops that binding and connects again within about 0.1-0.5 s
     * (seen on every second or third cold start, round 12). Clearing at once made every row collapse and grow back under a
     * finger that had just touched it (the first swipe after a start was lost). The clear now follows after [DISCONNECT_GRACE_MS]
     * unless a new connection arrives first; the listener itself is gone at once, so nothing acts on a stale notification.
     */
    fun onDisconnected() {
        listener = null
        _connected.value = false
        handler.removeCallbacks(disconnectClear)
        // The wait is for a reconnect only: with access taken away nothing may be held any longer (§10.5).
        if (enabled && NotificationAccess.isGrantedNow(app)) handler.postDelayed(disconnectClear, DISCONNECT_GRACE_MS) else clearAll()
    }

    private val disconnectClear = Runnable { if (listener == null) clearAll() }

    fun onPosted(l: NotificationListenerService, sbn: StatusBarNotification, ranking: NotificationListenerService.RankingMap?) {
        if (!enabled) return // a post says nothing about being cut off: it may have been on its way since before (QA r23 p1)
        val r = NotificationListenerService.Ranking()
        val has = ranking?.getRanking(sbn.key, r) == true
        store(sbn, if (has) r else null)?.let { engine.post(it) }
        schedulePublish()
    }

    fun onRemoved(key: String) {
        if (!enabled) return
        engine.remove(key); intents.remove(key); actionRefs.remove(key)
        schedulePublish()
    }

    // ------------------------------------------------------------------ after a profile was removed

    /** Uptime until which the listener may be cut off (see [onProfileRemoved]); 0 = it is not. */
    private var cutOffUntil = 0L

    /**
     * When a profile is removed, the system (seen on Android 14) empties its list of listeners to serve and does not fill it again:
     * the launcher's listener stays connected, but gets no posts, and its snapshots are empty (QA r22 p2). The list is rebuilt when a
     * package that has a listener changes. Switching one of the launcher's own screens between "enabled by default" and "enabled",
     * which means the same, is such a change and leaves the listener connected. The system acts on it after about a second; then the
     * snapshot is read again for what was missed. Main thread.
     */
    fun onProfileRemoved() {
        if (!NotificationAccess.isGranted(app)) return
        cutOffUntil = SystemClock.uptimeMillis() + RECOVERY_MS.last()
        try {
            val pm = app.packageManager
            val c = ComponentName(app, dev.cleanroom.launcher.SettingsActivity::class.java)
            val on = android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            val next = if (pm.getComponentEnabledSetting(c) == on) android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DEFAULT else on
            pm.setComponentEnabledSetting(c, next, android.content.pm.PackageManager.DONT_KILL_APP)
        } catch (e: Exception) { Log.w(TAG, "listener refresh failed: ${e.javaClass.simpleName}") }
        for (ms in RECOVERY_MS) handler.postDelayed({ listener?.let { if (enabled) resync(it) } }, ms)
    }

    private val emptyGuard = EmptyGuard()
    private val lookAgain = Runnable { listener?.let { if (enabled) resync(it) } }

    private var resyncScheduled = false

    /** Ranking changes (importance, badge, Do Not Disturb, ...) re-apply the rules to everything (§9.3), coalesced. */
    fun onRanking(l: NotificationListenerService) {
        if (!enabled || resyncScheduled) return
        resyncScheduled = true
        handler.postDelayed({ resyncScheduled = false; listener?.let { if (enabled) resync(it) } }, QUIET_MS)
    }

    private fun resync(l: NotificationListenerService, immediate: Boolean = false) {
        try {
            val list = l.activeNotifications ?: emptyArray()
            // Cut off, the system answers with nothing: that is no reason to clear the rows for a second. The launcher may not know
            // of the removed profile yet, so an empty answer is believed only when it stays empty (QA r23 p1).
            if (list.isNotEmpty()) cutOffUntil = 0L
            when (val wait = emptyGuard.check(list.isEmpty() && engine.size > 0, SystemClock.uptimeMillis(), cutOffUntil)) {
                0L -> Unit
                else -> { handler.removeCallbacks(lookAgain); handler.postDelayed(lookAgain, wait); return }
            }
            val ranking = l.currentRanking
            val r = NotificationListenerService.Ranking()
            val data = ArrayList<NotifData>(list.size)
            intents.clear(); actionRefs.clear()
            for (sbn in list) {
                val has = ranking.getRanking(sbn.key, r)
                store(sbn, if (has) r else null)?.let { data.add(it) }
            }
            engine.sync(data)
        } catch (e: Exception) {
            Log.w(TAG, "snapshot failed: ${e.javaClass.simpleName}")
        }
        if (immediate) { handler.removeCallbacks(publishTask); publishScheduled = false; coalescer.published(); publishNow() }
        else schedulePublish()
    }

    private fun store(sbn: StatusBarNotification, r: NotificationListenerService.Ranking?): NotifData? = try {
        val serial = userManager.getSerialNumberForUser(sbn.user)
        intents[sbn.key] = arrayOf(sbn.notification.contentIntent, sbn.notification.fullScreenIntent)
        NotifConverter.actionsOf(sbn.notification).let { if (it.isEmpty()) actionRefs.remove(sbn.key) else actionRefs[sbn.key] = it }
        NotifConverter.convert(sbn, r, serial)
    } catch (e: Exception) { null }

    private fun clearAll() {
        engine.clear(); intents.clear(); actionRefs.clear()
        handler.removeCallbacks(publishTask); publishScheduled = false; coalescer.published()
        publishNow()
    }

    // ------------------------------------------------------------------ publishing

    private fun schedulePublish() {
        handler.removeCallbacks(publishTask) // every change restarts the quiet period (bounded by the coalescer's ceiling)
        publishScheduled = true
        handler.postDelayed(publishTask, coalescer.onChange(SystemClock.uptimeMillis()))
    }

    private fun publishNow() {
        _synced.value = enabled && listener != null
        _previews.value = if (enabled) engine.previews() else emptyMap()
        Log.d(TAG, "published ${_previews.value.size} previews") // counts only, never content (§10)
        _revision.value = _revision.value + 1
    }

    // ------------------------------------------------------------------ queries and actions for the UI

    fun panel(app: AppId): List<PanelEntry> = if (enabled) engine.panel(app) else emptyList()
    fun markSeen(app: AppId) { engine.markSeen(app); publishNow() }

    /** Dismisses [keys] for real in the system and in the launcher's own view, at once (§8). */
    fun dismiss(keys: Collection<String>) = execute(engine.planDismiss(keys))

    private fun execute(plan: DismissPlan) {
        if (plan.cancel.isNotEmpty()) {
            try {
                listener?.cancelNotifications(plan.cancel.toTypedArray())
            } catch (e: Exception) {
                Log.w(TAG, "cancel failed: ${e.javaClass.simpleName}") // no content in logs (§10)
            }
        }
        engine.remove(plan.drop); plan.drop.forEach { intents.remove(it); actionRefs.remove(it) }
        handler.removeCallbacks(publishTask); publishScheduled = false; coalescer.published()
        publishNow()
    }

    /**
     * Sends the content intent, else the full-screen intent. Returns false if there is none or it was cancelled.
     * Auto-cancel notifications are dismissed afterwards (§7).
     */
    fun open(key: String, options: Bundle?): Boolean {
        val d = engine.get(key) ?: return false
        val pis = intents[key] ?: return false
        val pi = pis[0] ?: pis[1] ?: return false
        try {
            pi.send(app, 0, null, null, null, null, options)
        } catch (e: PendingIntent.CanceledException) {
            return false
        } catch (e: Exception) {
            return false
        }
        if (d.autoCancel) dismiss(listOf(key))
        return true
    }

    /** What happened when an action was sent (B06.5). */
    enum class SendResult { SENT, CANCELLED, GONE }

    /**
     * Sends the pending intent of action [index] of [key]. Never dismisses: the platform applies no auto-cancel to action
     * taps, and the app updates the notification itself (§9). With [reply] text, the free-form remote input is filled in
     * (platform helper, source marked as free-form input). The text is never logged or stored.
     */
    fun sendAction(key: String, index: Int, options: Bundle?, reply: String? = null): SendResult {
        val a = actionRefs[key]?.firstOrNull { it.first == index }?.second ?: return SendResult.GONE
        val pi = a.actionIntent ?: return SendResult.GONE
        var fill: Intent? = null
        if (reply != null) {
            val inputs = a.remoteInputs ?: return SendResult.GONE
            val free = inputs.firstOrNull { it.allowFreeFormInput } ?: return SendResult.GONE
            fill = Intent()
            val results = Bundle().apply { putCharSequence(free.resultKey, reply) }
            android.app.RemoteInput.addResultsToIntent(inputs, fill, results)
            if (Build.VERSION.SDK_INT >= 28) android.app.RemoteInput.setResultsSource(fill, android.app.RemoteInput.SOURCE_FREE_FORM_INPUT)
        }
        return try {
            pi.send(app, 0, fill, null, null, null, options)
            SendResult.SENT
        } catch (e: PendingIntent.CanceledException) {
            SendResult.CANCELLED
        } catch (e: Exception) {
            Log.w(TAG, "action failed: ${e.javaClass.simpleName}")
            SendResult.CANCELLED
        }
    }

    /** Snoozes [key] for [ms] through the listener (B06.8); it leaves the launcher's view at once. False if not possible. */
    fun snooze(key: String, ms: Long): Boolean {
        val l = listener ?: return false
        val d = engine.get(key) ?: return false
        if (!d.dismissable) return false
        try { l.snoozeNotification(key, ms) } catch (e: Exception) { Log.w(TAG, "snooze failed: ${e.javaClass.simpleName}"); return false }
        engine.remove(key); intents.remove(key); actionRefs.remove(key)
        handler.removeCallbacks(publishTask); publishScheduled = false; coalescer.published()
        publishNow()
        return true
    }

    fun canSnooze() = listener != null
    fun get(key: String) = engine.get(key)
    fun channelId(key: String): String? = engine.get(key)?.channelId
    fun userHandle(serial: Long) = userManager.getUserForSerialNumber(serial)

    // ------------------------------------------------------------------ listener health (§1.7)

    /**
     * Called when the home screen comes to the front with the feature on and access granted. If the listener is not
     * connected after [WAIT_BIND_MS], asks the platform to rebind it; if it is still not connected after
     * [WAIT_REBIND_MS], flags the problem so that settings can tell the user.
     */
    fun checkHealth(granted: Boolean) {
        handler.removeCallbacks(healthTask)
        if (!enabled || !granted || _connected.value) { healthStage = 0; if (_connected.value) _broken.value = false; return }
        healthStage = 0
        handler.postDelayed(healthTask, WAIT_BIND_MS)
    }

    private fun healthStep() {
        if (!enabled || _connected.value) { _broken.value = false; return }
        if (healthStage == 0) {
            healthStage = 1
            try { NotificationListenerService.requestRebind(ComponentName(app, LauncherNotificationListener::class.java)) } catch (_: Exception) { }
            handler.postDelayed(healthTask, WAIT_REBIND_MS)
        } else {
            _broken.value = true
        }
    }

    companion object {
        private const val TAG = "LauncherNotifs"
        /** A burst is published once, this long after its last change; never later than [MAX_HOLD_MS] after its first. */
        const val DISCONNECT_GRACE_MS = 1200L
        /** When the snapshot is read again after a profile was removed: the system waits 1 s before it acts, longer when busy. */
        private val RECOVERY_MS = longArrayOf(1100, 1400, 2000, 3500, 6000)
        const val QUIET_MS = 250L
        const val MAX_HOLD_MS = 700L
        const val WAIT_BIND_MS = 4000L
        const val WAIT_REBIND_MS = 6000L
    }
}
