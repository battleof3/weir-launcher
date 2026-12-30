package dev.cleanroom.notifier

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import java.io.File

/**
 * Task 006 B4 and 022 C: media sessions the shell can control (two at most, "A" and "B"), for the launcher's media controls on Home.
 * Every control the sessions receive is logged (tag `NotifierMedia`, "control <name> session=<id>").
 *
 *   adb shell am start-foreground-service -n dev.cleanroom.notifier/.MediaService --es cmd <cmd> [--es s A|B] [extras]
 *     play     start (or resume) playback; with optional track extras below
 *     pause    pause playback (session stays)
 *     stop     stop playback and release the session (the service ends with the last one)
 *     track    change the track: title, artist, art; `--ez noartist true` removes the artist
 *     next     the next track, as the session's "next" control does (not logged as a "control")
 *     prevnext `--ez on true|false`: adds or removes previous and next together
 *     actions  `--es actions LIST`: the session offers exactly these from now on (see LIST below)
 *     offer    `--es actions LIST`: adds these
 *     take     `--es actions LIST --ei ms N [--es during playing|buffering|skipping|connecting] [--ez endstate false]`: takes
 *              these back for N milliseconds (0 or less, or no `ms`: for good). With `during` the session is in that state
 *              meanwhile (else it keeps its state). Afterward the actions come back, and so does the state it had, unless
 *              `endstate` is false or something else changed the state in between. A `take` during a `take` adds to it and
 *              restarts the time. `actions`, `offer`, `prevnext` and the `actions`/`prevnext` extras end a pending `take`.
 *     deaf     `--ez on true|false`: the session logs a pause it is told to make, but goes on playing (026 T14)
 *     state    `--es during playing|buffering|skipping|connecting|paused`: the session is in that state from now on
 *     status   log every session's state
 *   LIST is a comma-separated combination of prev, next, rew, ffwd, seek (ACTION_SEEK_TO) and custom (one custom action),
 *   or `none`; so `--es actions seek` offers only seeking. Play, pause, play/pause and stop are always offered. A new session
 *   offers prev,next.
 *   Track extras for play/track: --es title T --es artist A --es art ART --ez prevnext true|false --es actions LIST
 *     (`track` with `actions` changes both in one metadata and one state change)
 *     --ez longtitle true   a title of about 90 characters (wins over title)
 *     --ez cycle true|false next and previous also step through the pictures and artists (see [CYCLE_ART], [CYCLE_ARTISTS]);
 *                           off unless asked for, and kept for the session until changed
 *   ART is one of
 *     red|blue|green|none   a plain 256x256 cover with a ring, or no picture
 *     square|16x9|9x16|3x1|1x3   1000x1000, 960x540, 540x960, 900x300, 300x900 (task 019 C): edges red (top), green (right),
 *                           blue (bottom), yellow (left), inside gray with a circle and a diagonal cross. The platform may
 *                           scale a large picture down before the launcher gets it; the proportions stay.
 *     file:<name>           files/<name> in this app's own directory; no picture (and a log line) if it can't be read
 *
 * Each session has a MediaStyle notification (the platform requires one for a foreground media service); the launcher must
 * never show it as a preview (spec 06 §3 item 1). Tapping elsewhere on the launcher's element opens [MainActivity] through the
 * session activity.
 */
class MediaService : Service() {
    private class Track(var title: String?, var artist: String?, var art: String?)
    private inner class Entry(val id: String) {
        val session = MediaSession(this@MediaService, "notifier-$id")
        val track = Track("Test track 1", "Notifier band", if (id == "A") "red" else "blue")
        var state = PlaybackState.STATE_NONE
        var actions: Set<String> = setOf(PREV, NEXT)
        var pending: Take? = null
        var number = 1
        var cycle = false
        var deaf = false
        var step = 0 // place in the cycles; only moves while `cycle` is on
    }

    /** A running `take`: what comes back, and the state before and during it (null = the state is left alone). */
    private class Take(val actions: Set<String>, val before: Int?, val during: Int?, val restore: Runnable)

    private val handler = Handler(Looper.getMainLooper())
    private val sessions = LinkedHashMap<String, Entry>()
    private var foreground = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureForeground() // a start-foreground-service must call startForeground promptly, whatever the command
        val e = intent?.extras ?: Bundle()
        val id = (e.getString("s") ?: "A").uppercase()
        val cmd = e.getString("cmd") ?: "status"
        Log.i(TAG, "command $cmd session=$id")
        when (cmd) {
            "play" -> entry(id).let { applyTrack(it, e); setState(it, PlaybackState.STATE_PLAYING) }
            "pause" -> sessions[id]?.let { setState(it, PlaybackState.STATE_PAUSED) }
            "stop" -> sessions[id]?.let { stopEntry(it) }
            "track" -> sessions[id]?.let { applyTrack(it, e); publish(it) }
            "next" -> sessions[id]?.let { skip(it, 1) }
            "prevnext" -> sessions[id]?.let { endTake(it); setPrevNext(it, e.getBoolean("on", true)); publish(it) }
            "actions" -> sessions[id]?.let { en -> parse(e)?.let { endTake(en); en.actions = it; publishState(en) } }
            "offer" -> sessions[id]?.let { en -> parse(e)?.let { endTake(en); en.actions = en.actions + it; publishState(en) } }
            "deaf" -> entry(id).deaf = e.getBoolean("on", true)
            "state" -> sessions[id]?.let { en -> (STATES + ("paused" to PlaybackState.STATE_PAUSED))[e.getString("during")]?.let { endTake(en); en.state = it; publishState(en) } }
            "take" -> sessions[id]?.let { take(it, e) }
            "status" -> sessions.values.forEach { Log.i(TAG, "status session=${it.id} state=${it.state} title=${it.track.title} artist=${it.track.artist} art=${it.track.art} prevnext=${prevNext(it)} actions=${listed(it.actions)} cycle=${it.cycle}") }
        }
        if (sessions.isEmpty()) finish()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        sessions.values.forEach { it.session.isActive = false; it.session.release() }
        sessions.clear()
        super.onDestroy()
    }

    private fun entry(id: String): Entry = sessions[id] ?: Entry(id).also { en ->
        sessions[id] = en
        en.session.setSessionActivity(PendingIntent.getActivity(this, if (id == "A") 7001 else 7002,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE))
        en.session.setCallback(object : MediaSession.Callback() {
            override fun onPlay() { log("play", en); setState(en, PlaybackState.STATE_PLAYING) }
            override fun onPause() { log("pause", en); if (!en.deaf) setState(en, PlaybackState.STATE_PAUSED) }
            override fun onStop() { log("stop", en); stopEntry(en); if (sessions.isEmpty()) finish() }
            override fun onSkipToNext() { log("next", en); skip(en, 1) }
            override fun onSkipToPrevious() { log("previous", en); skip(en, -1) }
            override fun onSeekTo(pos: Long) { log("seek $pos", en) }
            override fun onRewind() { log("rewind", en) }
            override fun onFastForward() { log("fastforward", en) }
            override fun onCustomAction(action: String, extras: Bundle?) { log("custom", en) }
        })
    }

    private fun skip(en: Entry, by: Int) {
        en.number = (en.number + by).coerceAtLeast(1)
        en.track.title = "Test track ${en.number}"
        if (en.cycle) {
            en.step += by
            en.track.art = CYCLE_ART[en.step.mod(CYCLE_ART.size)]
            en.track.artist = CYCLE_ARTISTS[en.step.mod(CYCLE_ARTISTS.size)]
        }
        publish(en)
    }

    private fun log(what: String, en: Entry) = Log.i(TAG, "control $what session=${en.id}")

    private fun applyTrack(en: Entry, e: Bundle) {
        e.getString("title")?.let { en.track.title = it.ifEmpty { null } }
        e.getString("artist")?.let { en.track.artist = it.ifEmpty { null } }
        if (e.getBoolean("noartist", false)) en.track.artist = null
        e.getString("art")?.let { en.track.art = if (it == "none") null else it }
        if (e.getBoolean("longtitle", false)) en.track.title = LONG_TITLE
        if (e.containsKey("cycle")) en.cycle = e.getBoolean("cycle", false)
        if (e.containsKey("prevnext")) { endTake(en); setPrevNext(en, e.getBoolean("prevnext", true)) }
        parse(e)?.let { endTake(en); en.actions = it }
    }

    private fun setPrevNext(en: Entry, on: Boolean) { en.actions = if (on) en.actions + PREV + NEXT else en.actions - PREV - NEXT }

    private fun prevNext(en: Entry) = PREV in en.actions && NEXT in en.actions

    private fun listed(actions: Set<String>) = ACTIONS.keys.filter { it in actions }.joinToString(",").ifEmpty { "none" }

    /** The `actions` extra as a set; null without the extra or with a word that isn't known (nothing changes then). */
    private fun parse(e: Bundle): Set<String>? {
        val words = e.getString("actions")?.lowercase()?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() && it != "none" } ?: return null
        val unknown = words.filter { it !in ACTIONS }
        if (unknown.isNotEmpty()) { Log.w(TAG, "unknown actions $unknown"); return null }
        return words.toSet()
    }

    private fun take(en: Entry, e: Bundle) {
        val named = parse(e) ?: return
        val word = e.getString("during")
        val during = word?.let { STATES[it] ?: run { Log.w(TAG, "unknown state $it"); return } }
        val old = en.pending
        old?.let { handler.removeCallbacks(it.restore) }
        en.pending = null
        val back = (old?.actions ?: emptySet()) + named.filter { it in en.actions }
        val before = old?.before ?: if (during != null) en.state else null
        val now = during ?: old?.during
        en.actions = en.actions - named
        if (during != null) {
            en.state = during
            if (during == PlaybackState.STATE_PLAYING) en.session.isActive = true
        }
        val ms = e.getInt("ms", 0)
        if (ms > 0) {
            val endState = e.getBoolean("endstate", true)
            val restore = Runnable {
                en.pending = null
                en.actions = en.actions + back
                if (endState && before != null && en.state == now) en.state = before
                Log.i(TAG, "give back session=${en.id}")
                publishState(en)
            }
            en.pending = Take(back, before, now, restore)
            handler.postDelayed(restore, ms.toLong())
        }
        publishState(en)
    }

    /** Forgets a pending `take`: its actions don't come back by themselves, and the state stays as it is. */
    private fun endTake(en: Entry) {
        en.pending?.let { handler.removeCallbacks(it.restore) }
        en.pending = null
    }

    private fun setState(en: Entry, state: Int) {
        en.state = state
        if (state == PlaybackState.STATE_PLAYING) en.session.isActive = true
        publish(en)
    }

    private fun stopEntry(en: Entry) {
        endTake(en)
        en.state = PlaybackState.STATE_STOPPED
        en.session.setPlaybackState(PlaybackState.Builder().setState(PlaybackState.STATE_STOPPED, 0, 0f).build())
        en.session.isActive = false
        en.session.release()
        sessions.remove(en.id)
        nm().cancel(notifId(en.id))
        Log.i(TAG, "released session=${en.id}")
    }

    private fun publish(en: Entry) {
        val md = MediaMetadata.Builder()
        en.track.title?.let { md.putString(MediaMetadata.METADATA_KEY_TITLE, it) }
        en.track.artist?.let { md.putString(MediaMetadata.METADATA_KEY_ARTIST, it) }
        md.putLong(MediaMetadata.METADATA_KEY_DURATION, 180_000L)
        en.track.art?.let { name -> art(name)?.let { md.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, it) } }
        en.session.setMetadata(md.build())
        publishState(en)
        nm().notify(notifId(en.id), notification(en))
    }

    /** The state and the actions of the moment; alone for changes of the actions, so that the track is not sent again. */
    private fun publishState(en: Entry) {
        var actions = PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_STOP
        en.actions.forEach { actions = actions or ACTIONS.getValue(it) }
        val state = PlaybackState.Builder().setActions(actions)
            .setState(en.state, 0, if (en.state == PlaybackState.STATE_PLAYING) 1f else 0f, SystemClock.elapsedRealtime())
        if (CUSTOM in en.actions) state.addCustomAction(
            PlaybackState.CustomAction.Builder("dev.cleanroom.notifier.CUSTOM", "Test action", android.R.drawable.btn_star_big_on).build())
        en.session.setPlaybackState(state.build())
        Log.i(TAG, "state session=${en.id} state=${en.state} title=${en.track.title} artist=${en.track.artist} art=${en.track.art} prevnext=${prevNext(en)} actions=${listed(en.actions)}")
    }

    private fun notification(en: Entry?): Notification {
        val b = Notification.Builder(this, CHANNEL).setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(en?.track?.title ?: "Test media").setContentText(en?.track?.artist ?: "")
        if (en != null) b.setStyle(Notification.MediaStyle().setMediaSession(en.session.sessionToken))
        return b.build()
    }

    private fun ensureForeground() {
        if (foreground) return
        nm().createNotificationChannel(NotificationChannel(CHANNEL, "Test media", NotificationManager.IMPORTANCE_LOW))
        if (Build.VERSION.SDK_INT >= 29) startForeground(9000, notification(null), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        else startForeground(9000, notification(null))
        foreground = true
    }

    private fun finish() {
        stopForeground(STOP_FOREGROUND_REMOVE); foreground = false
        stopSelf()
    }

    private fun nm() = getSystemService(NotificationManager::class.java)
    private fun notifId(id: String) = if (id == "A") 9001 else 9002

    private fun art(name: String): Bitmap? {
        if (name.startsWith("file:")) return fileArt(name.removePrefix("file:"))
        EDGED_SIZES[name]?.let { (w, h) -> return edgedArt(w, h) }
        val c = when (name) { "blue" -> 0xFF2F6FD6.toInt(); "green" -> 0xFF2FA35A.toInt(); else -> 0xFFD6452F.toInt() }
        val bm = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bm)
        cv.drawColor(c)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; alpha = 200 }
        cv.drawCircle(128f, 128f, 70f, p)
        p.color = c; cv.drawCircle(128f, 128f, 18f, p)
        return bm
    }

    /** A picture from files/<name>; only a plain file name is taken. */
    private fun fileArt(name: String): Bitmap? {
        val bm = if (name == File(name).name) BitmapFactory.decodeFile(File(filesDir, name).path) else null
        if (bm == null) Log.w(TAG, "can't read picture files/$name; no picture")
        // The platform scales large pictures down for a session and fails where a side would become 0 (2000 x 1, QA r31 p2 O6).
        if (bm != null && maxOf(bm.width, bm.height) > 300 * minOf(bm.width, bm.height)) { Log.w(TAG, "picture files/$name is too narrow for a session; no picture"); return null }
        return bm
    }

    /** A colored band along each edge (mitred at the corners), so that cropping shows; a circle and a cross, so that distortion does. */
    private fun edgedArt(width: Int, height: Int): Bitmap {
        val bm = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bm)
        val w = width.toFloat()
        val h = height.toFloat()
        val short = minOf(w, h)
        val b = short * 0.06f
        cv.drawColor(0xFF808080.toInt())
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        fun band(color: Int, vararg xy: Float) {
            val path = Path()
            path.moveTo(xy[0], xy[1])
            for (i in 2 until xy.size step 2) path.lineTo(xy[i], xy[i + 1])
            path.close()
            p.color = color
            cv.drawPath(path, p)
        }
        band(0xFFE02020.toInt(), 0f, 0f, w, 0f, w - b, b, b, b)
        band(0xFF20B040.toInt(), w, 0f, w, h, w - b, h - b, w - b, b)
        band(0xFF2050E0.toInt(), w, h, 0f, h, b, h - b, w - b, h - b)
        band(0xFFF0D020.toInt(), 0f, h, 0f, 0f, b, b, b, h - b)
        p.color = Color.WHITE
        p.style = Paint.Style.STROKE
        p.strokeWidth = short * 0.012f
        cv.drawLine(b, b, w - b, h - b, p)
        cv.drawLine(w - b, b, b, h - b, p)
        cv.drawCircle(w / 2, h / 2, short * 0.35f, p)
        return bm
    }

    companion object {
        const val TAG = "NotifierMedia"
        const val CHANNEL = "media_test"
        private const val PREV = "prev"
        private const val NEXT = "next"
        private const val CUSTOM = "custom"
        /** The words of `--es actions`; the custom action has no flag of its own. */
        private val ACTIONS = linkedMapOf(PREV to PlaybackState.ACTION_SKIP_TO_PREVIOUS, NEXT to PlaybackState.ACTION_SKIP_TO_NEXT,
            "rew" to PlaybackState.ACTION_REWIND, "ffwd" to PlaybackState.ACTION_FAST_FORWARD, "seek" to PlaybackState.ACTION_SEEK_TO,
            CUSTOM to 0L)
        private val STATES = mapOf("playing" to PlaybackState.STATE_PLAYING, "buffering" to PlaybackState.STATE_BUFFERING,
            "skipping" to PlaybackState.STATE_SKIPPING_TO_NEXT, "connecting" to PlaybackState.STATE_CONNECTING)
        private val EDGED_SIZES = mapOf("square" to (1000 to 1000), "16x9" to (960 to 540), "9x16" to (540 to 960),
            "3x1" to (900 to 300), "1x3" to (300 to 900))
        private val CYCLE_ART = listOf("red", "square", "16x9", "9x16", "3x1", "1x3", null)
        private val CYCLE_ARTISTS = listOf("Notifier band", "The Paper Lanterns", null)
        private const val LONG_TITLE = "A long walk home through the quiet streets while the evening lights come on one after another"
        fun start(c: Context, extras: Bundle) {
            val i = Intent(c, MediaService::class.java).putExtras(extras)
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i) else c.startService(i)
        }
    }
}
