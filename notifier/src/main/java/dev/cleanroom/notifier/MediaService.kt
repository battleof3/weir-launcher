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
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.SystemClock
import android.util.Log

/**
 * Task 006 B4: media sessions the shell can control (two at most, "A" and "B"), for the launcher's media controls on Home.
 * Every control the sessions receive is logged (tag `NotifierMedia`, "control <name> session=<id>").
 *
 *   adb shell am start-foreground-service -n dev.cleanroom.notifier/.MediaService --es cmd <cmd> [--es s A|B] [extras]
 *     play     start (or resume) playback; with optional track extras below
 *     pause    pause playback (session stays)
 *     stop     stop playback and release the session (the service ends with the last one)
 *     track    change the track: title, artist, art (red|blue|green|none); `--ez noartist true` removes the artist
 *     prevnext `--ez on true|false`: whether the session supports previous/next
 *     status   log every session's state
 *   Track extras for play/track: --es title T --es artist A --es art red|blue|green|none --ez prevnext true|false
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
        var prevNext = true
        var number = 1
    }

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
            "prevnext" -> sessions[id]?.let { it.prevNext = e.getBoolean("on", true); publish(it) }
            "status" -> sessions.values.forEach { Log.i(TAG, "status session=${it.id} state=${it.state} title=${it.track.title} artist=${it.track.artist} art=${it.track.art} prevnext=${it.prevNext}") }
        }
        if (sessions.isEmpty()) finish()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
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
            override fun onPause() { log("pause", en); setState(en, PlaybackState.STATE_PAUSED) }
            override fun onStop() { log("stop", en); stopEntry(en); if (sessions.isEmpty()) finish() }
            override fun onSkipToNext() { log("next", en); en.number++; en.track.title = "Test track ${en.number}"; publish(en) }
            override fun onSkipToPrevious() { log("previous", en); if (en.number > 1) en.number--; en.track.title = "Test track ${en.number}"; publish(en) }
            override fun onSeekTo(pos: Long) { log("seek $pos", en) }
        })
    }

    private fun log(what: String, en: Entry) = Log.i(TAG, "control $what session=${en.id}")

    private fun applyTrack(en: Entry, e: Bundle) {
        e.getString("title")?.let { en.track.title = it.ifEmpty { null } }
        e.getString("artist")?.let { en.track.artist = it.ifEmpty { null } }
        if (e.getBoolean("noartist", false)) en.track.artist = null
        e.getString("art")?.let { en.track.art = if (it == "none") null else it }
        if (e.containsKey("prevnext")) en.prevNext = e.getBoolean("prevnext", true)
    }

    private fun setState(en: Entry, state: Int) {
        en.state = state
        if (state == PlaybackState.STATE_PLAYING) en.session.isActive = true
        publish(en)
    }

    private fun stopEntry(en: Entry) {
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
        en.track.art?.let { md.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, art(it)) }
        en.session.setMetadata(md.build())
        var actions = PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_STOP
        if (en.prevNext) actions = actions or PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS
        en.session.setPlaybackState(PlaybackState.Builder().setActions(actions)
            .setState(en.state, 0, if (en.state == PlaybackState.STATE_PLAYING) 1f else 0f, SystemClock.elapsedRealtime()).build())
        Log.i(TAG, "state session=${en.id} state=${en.state} title=${en.track.title} artist=${en.track.artist} art=${en.track.art} prevnext=${en.prevNext}")
        nm().notify(notifId(en.id), notification(en))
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

    private fun art(name: String): Bitmap {
        val c = when (name) { "blue" -> 0xFF2F6FD6.toInt(); "green" -> 0xFF2FA35A.toInt(); else -> 0xFFD6452F.toInt() }
        val bm = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bm)
        cv.drawColor(c)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; alpha = 200 }
        cv.drawCircle(128f, 128f, 70f, p)
        p.color = c; cv.drawCircle(128f, 128f, 18f, p)
        return bm
    }

    companion object {
        const val TAG = "NotifierMedia"
        const val CHANNEL = "media_test"
        fun start(c: Context, extras: Bundle) {
            val i = Intent(c, MediaService::class.java).putExtras(extras)
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i) else c.startService(i)
        }
    }
}
