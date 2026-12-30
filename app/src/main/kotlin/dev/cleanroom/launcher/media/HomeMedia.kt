package dev.cleanroom.launcher.media

import android.app.ActivityOptions
import android.app.KeyguardManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.SystemClock
import dev.cleanroom.launcher.text.clipped
import android.view.View
import android.widget.FrameLayout
import dev.cleanroom.launcher.net.DebugKnobs
import dev.cleanroom.launcher.notif.NotificationAccess
import dev.cleanroom.launcher.ui.Motion

/**
 * Task 006 B1/B3: the media element on Home. Reads the active media sessions through the launcher's notification listener
 * (so it needs notification access, not the notifications switch), only while Home is started, the setting is on and access
 * is granted. Nothing is registered otherwise. What plays is kept in memory only, is never logged, and is hidden while the
 * keyguard is showing.
 *
 * Which session: the playing one that started playing most recently (kept per session token, in memory); with none
 * playing, the paused one that paused most recently, for [GRACE_MS]. A stopped, errored or vanished session disappears at once.
 * One whose controls were swiped away is passed over until it starts anew ([SwipedPlayers]).
 */
class HomeMedia(
    private val context: Context,
    private val slot: FrameLayout,
    private val setReserve: (heightPx: Int, animate: Boolean) -> Unit,
    /** Task 026 D2: whether swiping the controls away also pauses. */
    private val pauses: () -> Boolean,
    private val onOpened: () -> Unit,
) {
    private class Entry(val controller: MediaController, var playingSince: Long = 0, var pausedAt: Long = 0, var lastState: Int = PlaybackState.STATE_NONE) {
        var callback: MediaController.Callback? = null
        /** The artwork at the size it is shown at; null: none. Kept for the shown session only. */
        var art: Bitmap? = null
        /** Counts what makes [art] stale (new metadata, another size); [artFor]: the count [art] was made for. */
        var wanted = 1
        var artFor = 0
        fun dropArt() { art = null; wanted++ }
        /** Task 022 A5: the places beside play/pause; made anew each time the session takes over the controls. */
        var back = SidePlace()
        var forward = SidePlace()
    }

    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private val msm get() = context.getSystemService(MediaSessionManager::class.java)
    private val component get() = NotificationAccess.component(context)
    private val entries = LinkedHashMap<MediaSession.Token, Entry>()
    private var card: MediaCard? = null
    private var shown: Entry? = null
    private var shownVisible = false
    private var registered = false
    private var started = false
    private var enabled = false
    private var screenOff = false
    private var receiverOn = false
    private var seq = 0L
    /** When each paused session was paused, kept while Home is away: for sessions that don't say themselves. */
    private val pausedTimes = HashMap<MediaSession.Token, Long>()
    private var everStarted = false

    private val listener = MediaSessionManager.OnActiveSessionsChangedListener { list -> sync(list ?: emptyList()) }
    private val reevaluate = Runnable { evaluate() }
    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            screenOff = i.action == Intent.ACTION_SCREEN_OFF
            if (screenOff) { hideNow(); return } // QA r18: nothing of the track stays in the view tree while locked
            if (i.action == Intent.ACTION_USER_PRESENT && !registered) { registerNow(); return }
            evaluate()
        }
    }
    private val register = Runnable { registerNow() }
    private val back: () -> Unit = { evaluate() }

    /**
     * QA r20 p1 O3: access revoked and granted again while the launcher runs (and Home stays in front) never registered the
     * sessions again. The list of allowed notification listeners is watched while Home is started, so both directions
     * take effect without a resume.
     */
    private val accessWatch = dev.cleanroom.launcher.ui.SettingWatch(android.provider.Settings.Secure.getUriFor(ENABLED_LISTENERS)) { recheck() }
    private var observing = false
    private fun observeAccess(on: Boolean) {
        if (on == observing) return
        observing = on
        try {
            if (on) accessWatch.start(context.contentResolver)
            else accessWatch.stop(context.contentResolver)
        } catch (_: Exception) { }
    }

    /** Home started/stopped (between onStart and onStop). */
    fun onStart(on: Boolean) {
        started = true; enabled = on
        SwipedPlayers.onReturn = back
        // Not on the start-up path: after the first frames (a later start, e.g. after unlocking, is quick).
        handler.removeCallbacks(register); handler.postDelayed(register, if (everStarted) 30L else 450L)
        everStarted = true
        handler.postDelayed({ if (started) observeAccess(true) }, 500L) // not on the start-up path
    }

    fun onStop() {
        started = false
        if (SwipedPlayers.onReturn === back) SwipedPlayers.onReturn = null // a rebuilt Home may have started already
        observeAccess(false)
        handler.removeCallbacks(register); handler.removeCallbacks(reevaluate)
        unregister()
        hideNow()
    }

    /** The setting changed (or access may have). Takes effect at once. */
    fun onSetting(on: Boolean) {
        enabled = on
        if (!on) SwipedPlayers.clear()
        if (!started) return
        if (!on) { unregister(); evaluate(); return }
        handler.removeCallbacks(register); handler.postDelayed(register, 450) // never on the start-up path
    }

    /** Called from onResume: access may have been granted or revoked meanwhile. */
    fun recheck() {
        if (!started) return
        val allowed = enabled && NotificationAccess.isGranted(context)
        if (registered && !allowed) { unregister(); evaluate() } // access revoked
        else if (!registered && allowed) { handler.removeCallbacks(register); handler.postDelayed(register, 250) } // granted again
    }

    private fun registerNow() {
        if (!started || !enabled || registered) return
        if (!NotificationAccess.isGranted(context)) return
        try {
            if (!receiverOn) {
                receiverOn = true
                context.registerReceiver(screenReceiver, IntentFilter().apply {
                    addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_USER_PRESENT)
                }, Context.RECEIVER_NOT_EXPORTED)
            }
            // While the keyguard is up nothing is read; USER_PRESENT registers the sessions.
            if (keyguardUp()) { handler.removeCallbacks(register); handler.postDelayed(register, 250); return } // USER_PRESENT may have passed already
            msm.addOnActiveSessionsChangedListener(listener, component)
            registered = true
            sync(msm.getActiveSessions(component))
        } catch (_: SecurityException) { registered = false } // access was withdrawn meanwhile
    }

    private fun unregister() {
        if (registered) { try { msm.removeOnActiveSessionsChangedListener(listener) } catch (_: Exception) { }; registered = false }
        if (receiverOn) { receiverOn = false; try { context.unregisterReceiver(screenReceiver) } catch (_: Exception) { } }
        for (e in entries.values) e.callback?.let { e.controller.unregisterCallback(it) }
        entries.clear()
    }

    private fun sync(list: List<MediaController>) {
        val now = SystemClock.elapsedRealtime()
        val keep = HashSet<MediaSession.Token>()
        // The platform lists the most recently active session first: a session seen for the first time while playing is
        // ranked by that order (older ones get earlier times).
        list.forEachIndexed { idx, c ->
            val t = c.sessionToken
            keep.add(t)
            if (entries.containsKey(t)) return@forEachIndexed
            val e = Entry(c)
            val cb = object : MediaController.Callback() {
                override fun onPlaybackStateChanged(state: PlaybackState?) { track(e, state); SwipedPlayers.update(c); evaluate() }
                override fun onMetadataChanged(metadata: MediaMetadata?) { e.wanted++; evaluate() }
                override fun onSessionDestroyed() { handler.post { entries.remove(t); SwipedPlayers.gone(t); evaluate() } }
            }
            e.callback = cb
            c.registerCallback(cb, handler)
            entries[t] = e
            track(e, c.playbackState, now - idx)
            SwipedPlayers.seen(c, e.lastState); SwipedPlayers.update(c, found = true)
        }
        pausedTimes.keys.retainAll(keep)
        for (t in SwipedPlayers.keys) if (t !in keep) SwipedPlayers.gone(t, found = t !in entries)
        val gone = entries.keys.filter { it !in keep }
        for (t in gone) entries.remove(t)?.let { e -> e.callback?.let { e.controller.unregisterCallback(it) } }
        evaluate()
    }

    private fun track(e: Entry, state: PlaybackState?, at: Long = SystemClock.elapsedRealtime() + (++seq)) {
        val s = state?.state ?: PlaybackState.STATE_NONE
        val wasPlaying = isPlaying(e.lastState)
        if (isPlaying(s)) { if (!wasPlaying) e.playingSince = at }
        else if (s == PlaybackState.STATE_PAUSED && e.lastState != PlaybackState.STATE_PAUSED) {
            val token = e.controller.sessionToken
            e.pausedAt = pausedSince(e.lastState == PlaybackState.STATE_NONE, state?.lastPositionUpdateTime ?: 0L, pausedTimes[token], SystemClock.elapsedRealtime())
            pausedTimes[token] = e.pausedAt
        }
        if (s != PlaybackState.STATE_PAUSED && s != PlaybackState.STATE_NONE) pausedTimes.remove(e.controller.sessionToken)
        e.lastState = s
    }

    private fun isPlaying(s: Int) = s == PlaybackState.STATE_PLAYING || s == PlaybackState.STATE_BUFFERING ||
        s == PlaybackState.STATE_FAST_FORWARDING || s == PlaybackState.STATE_REWINDING ||
        s == PlaybackState.STATE_SKIPPING_TO_NEXT || s == PlaybackState.STATE_SKIPPING_TO_PREVIOUS || s == PlaybackState.STATE_SKIPPING_TO_QUEUE_ITEM || s == PlaybackState.STATE_CONNECTING

    private fun grace() = DebugKnobs.mediaGraceOverride().takeIf { it > 0 } ?: GRACE_MS

    private fun pick(): Entry? {
        val now = SystemClock.elapsedRealtime()
        val here = entries.values.filter { !SwipedPlayers.has(it.controller.sessionToken) }
        val playing = here.filter { isPlaying(it.lastState) }.maxByOrNull { it.playingSince }
        if (playing != null) return playing
        val g = grace()
        val paused = here.filter { it.lastState == PlaybackState.STATE_PAUSED && now - it.pausedAt < g }.maxByOrNull { it.pausedAt }
        if (paused != null) { handler.removeCallbacks(reevaluate); handler.postDelayed(reevaluate, g - (now - paused.pausedAt) + 20) }
        return paused
    }

    private fun keyguardUp() = screenOff || context.getSystemService(KeyguardManager::class.java).isKeyguardLocked

    private fun evaluate() {
        handler.removeCallbacks(reevaluate)
        if (leaving) return // [left] looks again
        val want = if (started && enabled && registered && !keyguardUp()) pick() else null
        if (want == null) { hide(); return }
        show(want)
    }

    /** Where Home leaves room for the controls, px in the slot: its width, the icons' start, [MediaPlan.near]'s other start, the earliest one, what stays free at the end. */
    private data class Room(val width: Int, val inset: Int, val wide: Int, val earliest: Int, val endClear: Int, val rtl: Boolean)
    private var room: Room? = null
    fun setRoom(width: Int, inset: Int, wide: Int, earliest: Int, endClear: Int, rtl: Boolean) {
        val r = Room(width, inset, wide, earliest, endClear, rtl)
        if (r == room) return
        room = r
        card?.let { plan(it) }
    }

    /** Places everything anew; artwork made for another box is made again. */
    private fun plan(c: MediaCard) {
        val r = room ?: return
        val m = context.resources
        val (title, artist) = c.lines()
        val was = c.plan
        val p = MediaPlan.near(r.width, r.inset, r.wide, r.earliest, r.endClear, dev.cleanroom.launcher.ui.UiScale.factor, m.configuration.screenWidthDp, m.displayMetrics.density, title, artist)
        c.plan = p
        val lp = c.layoutParams as FrameLayout.LayoutParams
        val end = r.width - p.start - p.width
        lp.leftMargin = if (r.rtl) end else p.start; lp.width = p.width; lp.height = p.height
        c.layoutParams = lp
        if (was != null && (was.boxW != p.boxW || was.boxH != p.boxH)) { shown?.let { it.wanted++; handler.post(reevaluate) } }
        if (shownVisible && was?.height != p.height) setReserve(p.height, false)
    }

    fun applyTheme(t: dev.cleanroom.launcher.theme.Theme) { card?.let { it.applyTheme(t); plan(it) } } // another font may need another height

    /** For the contrast helper of debug builds. */
    internal val shownCard get() = card?.takeIf { shownVisible }

    private fun cardView(): MediaCard = card ?: MediaCard(context).also { c ->
        card = c
        slot.addView(c, FrameLayout.LayoutParams(1, 1, android.view.Gravity.TOP or android.view.Gravity.LEFT))
        plan(c)
        c.onOpen = { open() }
        c.onDismiss = { swiped() }
        c.onGone = { left() }
        c.pausesToo = { pauses() && bound?.let { isPlaying(it.lastState) } == true }
    }

    /** The controls have been swiped away and are on their way out. */
    private var leaving = false
    /** They have left; the card waits aside, unseen, for the next one or for the end. */
    private var aside = false

    private fun swiped() {
        val e = bound ?: return
        leaving = true
        SwipedPlayers.swipe(context, e.controller, pauses(), entries.values.filter { it !== e }.map { it.controller })
    }

    private fun left() {
        if (!leaving) return
        leaving = false; aside = true
        evaluate()
    }

    /** The card is back in its place. */
    private fun settle() { leaving = false; aside = false; card?.settle() }

    /** One picture at a time, away from the main thread; a newer wish makes the older result void. */
    private val painter by lazy { java.util.concurrent.ThreadPoolExecutor(1, 1, 5, java.util.concurrent.TimeUnit.SECONDS, java.util.concurrent.LinkedBlockingQueue()) { Thread(it, "media-art") }.apply { allowCoreThreadTimeOut(true) } }

    /** Reads the session's artwork and scales it to its place; only the scaled picture is kept (019 B). */
    private fun fetchArt(e: Entry, p: MediaPlan) {
        val wish = e.wanted; val ctl = e.controller
        painter.execute {
            val art = try {
                val md = ctl.metadata
                (md?.getBitmap(MediaMetadata.METADATA_KEY_ART) ?: md?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: md?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON))
                    ?.let { val (w, h) = p.picture(it.width, it.height); MediaArt.fit(it, w, h) }
            } catch (_: Exception) { null } catch (_: OutOfMemoryError) { null } // no picture then
            handler.post { if (shown === e && e.wanted == wish) { e.art = art; e.artFor = wish; evaluate() } }
        }
    }

    /** The session whose track and buttons the card shows; [shown] is ahead of it while a picture is on its way. */
    private var bound: Entry? = null

    private fun updatePlaces(e: Entry) {
        val ps = try { e.controller.playbackState } catch (_: Exception) { null }
        val acts = ps?.actions ?: 0L; val busy = SidePlace.busy(ps?.state ?: PlaybackState.STATE_NONE)
        val now = SystemClock.elapsedRealtime()
        val due = listOf(e.back.update(Offer.back(acts), busy, now), e.forward.update(Offer.forward(acts), busy, now)).filter { it != SidePlace.NEVER }.minOrNull()
        handler.removeCallbacks(placesDue)
        if (due != null) handler.postDelayed(placesDue, due - now)
    }
    private val placesDue = Runnable {
        val e = shown ?: return@Runnable
        updatePlaces(e)
        if (bound === e) card?.controls(controlsOf(e), Motion.enabled(context) && shownVisible)
    }

    private fun controlsOf(e: Entry) = MediaControls(e.back.shown ?: Offer.NONE, e.forward.shown ?: Offer.NONE, isPlaying(e.lastState)) { send(e.controller, it) }

    private var fetching: Pair<Entry, Int>? = null

    private fun show(e: Entry) {
        val c = cardView()
        val p = c.plan ?: return // before Home's first layout; it calls again
        if (shown !== e) { shown?.dropArt(); if (shown != null || !shownVisible) c.resetTrackMemory(); shown = e; e.back = SidePlace(); e.forward = SidePlace() }
        updatePlaces(e)
        if (bound === e) c.controls(controlsOf(e), Motion.enabled(context) && shownVisible)
        // A new track shows with its picture, a moment later, not first without it.
        if (e.artFor != e.wanted) {
            if (fetching != e to e.wanted) { fetching = e to e.wanted; fetchArt(e, p) }
            return
        }
        fetching = null
        val ctl = e.controller
        val md = try { ctl.metadata } catch (_: Exception) { null }
        val label = try { context.packageManager.getApplicationLabel(context.packageManager.getApplicationInfo(ctl.packageName, 0)).toString() } catch (_: Exception) { ctl.packageName }
        val title = md?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: md?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
        val artist = md?.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: md?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
            ?: md?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
        val info = MediaInfo(
            title = title?.clipped(dev.cleanroom.launcher.text.Clip.TITLE)?.takeIf { it.isNotBlank() } ?: context.getString(dev.cleanroom.launcher.R.string.media_untitled),
            artist = artist?.clipped(dev.cleanroom.launcher.text.Clip.TITLE)?.takeIf { it.isNotBlank() },
            art = e.art,
            playing = isPlaying(e.lastState),
            appLabel = label.clipped(dev.cleanroom.launcher.text.Clip.LABEL),
        )
        val anim = Motion.enabled(context)
        if (aside) { // the next player's controls take the place, like the next notification of an app
            settle(); c.resetTrackMemory()
            if (anim) { c.alpha = 0f; c.animate().alpha(1f).setDuration(Motion.FAST).start() }
        }
        if (bound !== e) { bound = e; c.controls(controlsOf(e), anim && shownVisible) }
        c.bind(info, anim && shownVisible)
        if (!shownVisible) {
            shownVisible = true
            slot.animate().cancel()
            slot.visibility = View.VISIBLE
            if (anim) { slot.alpha = 0f; slot.animate().alpha(1f).setDuration(Motion.FAST).start() } else slot.alpha = 1f
            setReserve(p.height, anim)
        }
    }

    private fun hide() {
        if (!shownVisible) { shown?.dropArt(); shown = null; return }
        val anim = Motion.enabled(context)
        hideCommon(anim)
    }

    private fun hideNow() { if (shownVisible) hideCommon(false) else { shown?.dropArt(); shown = null } }

    private fun hideCommon(anim: Boolean) {
        shownVisible = false; shown?.dropArt(); shown = null; bound = null; handler.removeCallbacks(placesDue)
        if (!anim) card?.clearContent()
        setReserve(0, anim)
        slot.animate().cancel()
        if (anim && !aside) slot.animate().alpha(0f).setDuration(Motion.EXIT).withEndAction { if (!shownVisible) { slot.visibility = View.GONE; card?.clearContent(); settle() } }.start()
        else { slot.visibility = View.GONE; slot.alpha = 1f; card?.clearContent(); settle() }
    }

    private fun send(to: MediaController, c: MediaCard.Control) {
        val t = to.transportControls
        when (c) {
            MediaCard.Control.PREV -> t.skipToPrevious()
            MediaCard.Control.NEXT -> t.skipToNext()
            MediaCard.Control.JUMP_BACK -> t.rewind()
            MediaCard.Control.JUMP_FORWARD -> t.fastForward()
            MediaCard.Control.PLAY -> t.play()
            MediaCard.Control.PAUSE -> t.pause()
        }
    }

    private fun open() {
        val e = shown ?: return
        val pi: PendingIntent? = e.controller.sessionActivity
        try {
            if (pi != null) {
                val opts = ActivityOptions.makeBasic()
                if (Build.VERSION.SDK_INT >= 34) opts.setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
                pi.send(context, 0, null, null, null, null, opts.toBundle())
                onOpened(); return
            }
        } catch (_: Exception) { }
        val launch = context.packageManager.getLaunchIntentForPackage(e.controller.packageName)
        if (launch != null) try { context.startActivity(launch); onOpened() } catch (_: Exception) { }
    }

    companion object {
        /** How long the element stays, with play shown, after the session pauses (DECISIONS). */
        const val GRACE_MS = 10 * 60 * 1000L
        /**
         * QA r28 p4a: the time counts from the pause, not from when the launcher saw the session again. A pause that happens
         * while the launcher watches is now. A session [found] paused says when by the time of its last position update
         * ([reported], elapsed realtime); one that says nothing usable (0, or a time to come) keeps the time [remembered] for
         * it, or counts from now.
         */
        internal fun pausedSince(found: Boolean, reported: Long, remembered: Long?, now: Long): Long = when {
            !found -> now
            reported in 1..now -> reported
            else -> remembered ?: now
        }

        private const val ENABLED_LISTENERS = "enabled_notification_listeners" // Settings.Secure key (hidden constant)
    }
}
