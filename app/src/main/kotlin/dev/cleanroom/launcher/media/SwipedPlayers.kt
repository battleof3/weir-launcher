package dev.cleanroom.launcher.media

import android.content.Context
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock

/**
 * Task 026 D3: which media controls were swiped away. Kept in memory for as long as the process lives, over every rebuild of
 * Home, and never written down (spec 09 §3). A player that was told to pause is listened to until it has, for [WAIT_MS] at
 * most, also when Home is left meanwhile.
 */
object SwipedPlayers {
    /** How long a player has to pause. */
    const val WAIT_MS = 5000L

    private val handler = Handler(Looper.getMainLooper())
    private val away = SwipedAway<MediaSession.Token>()
    private val waits = HashMap<MediaSession.Token, Wait>()
    /** Home, while it shows controls: something may have come back. */
    var onReturn: (() -> Unit)? = null

    val keys get() = away.keys
    fun has(token: MediaSession.Token) = away.has(token)
    fun seen(ctl: MediaController, state: Int) = away.seen(ctl.sessionToken, ctl.packageName, sound(state))

    /** Reads the player's state itself: two listeners' calls may arrive in another order than they were sent. */
    fun update(ctl: MediaController, found: Boolean = false) {
        if (!has(ctl.sessionToken)) return
        val s = try { ctl.playbackState?.state } catch (_: Exception) { null } ?: PlaybackState.STATE_NONE
        took(ctl.sessionToken, sound(s), found)
    }

    fun gone(token: MediaSession.Token, found: Boolean = false) = took(token, Sound.STILL, found)

    private fun took(token: MediaSession.Token, sound: Sound, found: Boolean) {
        val back = away.state(token, sound, SystemClock.elapsedRealtime(), found)
        if (!away.isPlaying(token)) waits.remove(token)?.end()
        if (back) onReturn?.invoke()
    }

    /** Swipes [ctl]'s controls away and, when [pause] says so and it plays, tells it to pause, once. */
    fun swipe(context: Context, ctl: MediaController, pause: Boolean, others: List<MediaController>) {
        val token = ctl.sessionToken
        val active = plays(ctl)
        waits.remove(token)?.end()
        away.swipe(token, ctl.packageName, active, active && pause, others.filter { !plays(it) }.associate { it.sessionToken to it.packageName })
        if (!active || !pause) return
        // A controller of its own: the ones Home has end with Home.
        val own = try { MediaController(context.applicationContext, token) } catch (_: Exception) { return }
        waits[token] = Wait(own).also { it.start() }
        try { own.transportControls.pause() } catch (_: Exception) { }
    }

    private class Wait(val ctl: MediaController) : MediaController.Callback() {
        private val late = Runnable { waits.remove(ctl.sessionToken); end(); away.wentOn(ctl.sessionToken) }
        fun start() { ctl.registerCallback(this, handler); handler.postDelayed(late, WAIT_MS) }
        fun end() { handler.removeCallbacks(late); ctl.unregisterCallback(this) }
        override fun onPlaybackStateChanged(state: PlaybackState?) = update(ctl)
        override fun onSessionDestroyed() = gone(ctl.sessionToken)
    }

    /** Media controls on Home were turned off. */
    fun clear() {
        waits.values.forEach { it.end() }; waits.clear()
        away.clear()
    }

    fun plays(ctl: MediaController) = sound(try { ctl.playbackState?.state } catch (_: Exception) { null } ?: PlaybackState.STATE_NONE) != Sound.STILL

    fun sound(state: Int) = when (state) {
        PlaybackState.STATE_PLAYING -> Sound.PLAYING
        PlaybackState.STATE_BUFFERING, PlaybackState.STATE_CONNECTING, PlaybackState.STATE_FAST_FORWARDING, PlaybackState.STATE_REWINDING,
        PlaybackState.STATE_SKIPPING_TO_NEXT, PlaybackState.STATE_SKIPPING_TO_PREVIOUS, PlaybackState.STATE_SKIPPING_TO_QUEUE_ITEM -> Sound.BUSY
        else -> Sound.STILL
    }
}
