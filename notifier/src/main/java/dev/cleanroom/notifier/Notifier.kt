package dev.cleanroom.notifier

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Person
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.media.session.MediaSession
import android.os.Build
import android.os.Bundle

/**
 * Posts/cancels notifications from extras; shared by the UI, the broadcast receiver and `am start`.
 *
 * Commands: `adb shell am broadcast -a dev.cleanroom.notifier.CMD -n dev.cleanroom.notifier/.CmdReceiver --es cmd <cmd> [extras]`
 *   post        id (int, default 1), title, text, channel (min|default|high|nobadge), kind (plain|conversation|media|progress|call|actions|reply),
 *               ongoing, autocancel, onlyalert, ts (show time), group, summary (bool), sort, nointent, fullscreen,
 *               sender (conversation); progress: value (int 0-100), indet (bool); actions/reply: n (counter, internal)
 *               kind=actions : two buttons: "Update" (re-posts the notification with a counter in the text, stays posted) and "Open" (opens MainActivity)
 *               kind=reply   : one reply action (free-form RemoteInput); the receiver re-posts the notification with "Received: <text>"
 *               kind=call    : ongoing, category call, actions "Answer" and "Hang up" (hang up cancels)
 *               kind=progress: ongoing determinate bar at `value` (default 40), or indeterminate with indet=true
 *   cancel      id | cancelall | channels
 *   scenario    name = group3 (summary + 3 children at once) | group3slow (summary, then children 2 s apart, 5 s total)
 *                       | auto5 | burst20 | background4 | mixed | ongoing_only | actions | call | progress | progress_indet
 *                       | headsup (answer 007 U2: high-importance, one line of title and of text, no buttons)
 *   policy      effects (int)   Do Not Disturb display effects
 * The "opened notification N" status of MainActivity shows which content/action intent started it.
 */
object Notifier {
    const val ACTION_CMD = "dev.cleanroom.notifier.CMD"
    const val EXTRA_OPENED = "opened"
    private val CHANNELS = listOf("min", "default", "high", "nobadge")
    private var session: MediaSession? = null

    fun ensureChannels(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java)
        fun ch(id: String, imp: Int, badge: Boolean = true) {
            val chan = NotificationChannel(id, "Channel $id", imp)
            chan.setShowBadge(badge)
            nm.createNotificationChannel(chan)
        }
        ch("min", NotificationManager.IMPORTANCE_MIN)
        ch("default", NotificationManager.IMPORTANCE_DEFAULT)
        ch("high", NotificationManager.IMPORTANCE_HIGH)
        ch("nobadge", NotificationManager.IMPORTANCE_DEFAULT, badge = false)
    }

    fun handle(c: Context, e: Bundle) {
        if (e.getString("cmd")?.startsWith("cal_") == true) { CalFixture.handle(c, e); return } // task 005 C5
        when (e.getString("cmd")) {
            "post" -> post(c, e)
            "kbd" -> TestKeyboard.command(c, e) // task 021 F
            "cancel" -> c.getSystemService(NotificationManager::class.java).cancel(e.getInt("id", 1))
            "cancelall" -> c.getSystemService(NotificationManager::class.java).cancelAll()
            // Task 007 T10: a two-color test wallpaper (--es color RRGGBB --es color2 RRGGBB; no "#", the device shell reads it as a comment) so the theme's wallpaper colors can change.
            "wallpaper_clear" -> android.app.WallpaperManager.getInstance(c).clear() // back to the system's default wallpaper
            "wallpaper" -> {
                // Task 008 C: --es kind white|black|red|blue|busy, the themes' test wallpapers.
                e.getString("kind")?.let { TestWallpapers.set(c, it); return }
                // Task 016: --ez file true, the picture in this app's files/wallpaper.png (a rendered matching wallpaper).
                if (e.getBoolean("file", false)) {
                    java.io.File(c.filesDir, "wallpaper.png").inputStream().use { android.app.WallpaperManager.getInstance(c).setStream(it) }; return
                }
                val top = android.graphics.Color.parseColor("#" + (e.getString("color") ?: "1E5BB8").removePrefix("#"))
                val bottom = android.graphics.Color.parseColor("#" + (e.getString("color2") ?: "0B1A33").removePrefix("#"))
                val bmp = android.graphics.Bitmap.createBitmap(540, 1200, android.graphics.Bitmap.Config.ARGB_8888)
                android.graphics.Canvas(bmp).drawPaint(android.graphics.Paint().apply {
                    shader = android.graphics.LinearGradient(0f, 0f, 0f, 1200f, top, bottom, android.graphics.Shader.TileMode.CLAMP)
                })
                android.app.WallpaperManager.getInstance(c).setBitmap(bmp)
            }
            // Task 008 C: a next alarm for the clock's extras: --ei minutes N (from now; default 60), cleared by alarm_clear.
            "alarm_set" -> AlarmFixture.set(c, e.getInt("minutes", 60))
            "alarm_clear" -> AlarmFixture.clear(c)
            "scenario" -> scenario(c, e.getString("name") ?: "")
            "channels" -> ensureChannels(c)
            // DND display option: effects=256 hides notifications from the shade (needs `cmd notification allow_dnd`).
            "progress" -> post(c, b("id" to e.getInt("id", 5), "title" to "Download", "text" to "Progress ${e.getInt("value", 40)} percent",
                "kind" to "progress", "value" to e.getInt("value", 40), "indet" to e.getBoolean("indet", false)))
            "policy" -> c.getSystemService(NotificationManager::class.java).notificationPolicy =
                NotificationManager.Policy(0, 0, 0, e.getInt("effects", 0))
        }
    }

    private fun b(vararg kv: Pair<String, Any>) = Bundle().apply {
        for ((k, v) in kv) when (v) {
            is Int -> putInt(k, v); is Boolean -> putBoolean(k, v); is String -> putString(k, v)
        }
    }

    private fun scenario(c: Context, name: String) {
        when (name) {
            "group3" -> {
                post(c, b("id" to 100, "title" to "Group summary", "text" to "3 new messages", "group" to "g1", "summary" to true))
                for (i in 1..3) post(c, b("id" to 100 + i, "title" to "Child $i", "text" to "Message $i", "group" to "g1"))
            }
            "auto5" -> for (i in 1..5) post(c, b("id" to 200 + i, "title" to "Auto $i", "text" to "Ungrouped $i"))
            "burst20" -> for (i in 1..20) post(c, b("id" to 300 + i, "title" to "Burst $i", "text" to "Burst message $i"))
            "background4" -> {
                post(c, b("id" to 401, "title" to "Ongoing progress", "kind" to "progress"))
                post(c, b("id" to 402, "title" to "Min channel", "text" to "silent", "channel" to "min"))
                post(c, b("id" to 403, "title" to "No badge", "text" to "no badge channel", "channel" to "nobadge"))
            }
            "group3slow" -> {
                val h = android.os.Handler(android.os.Looper.getMainLooper())
                post(c, b("id" to 100, "title" to "Group summary", "text" to "3 new messages", "group" to "g1", "summary" to true))
                post(c, b("id" to 101, "title" to "Child 1", "text" to "Message 1 (oldest)", "group" to "g1"))
                h.postDelayed({ post(c, b("id" to 102, "title" to "Child 2", "text" to "Message 2", "group" to "g1")) }, 2000)
                h.postDelayed({ post(c, b("id" to 103, "title" to "Child 3", "text" to "Message 3 (newest)", "group" to "g1")) }, 4000)
            }
            "ongoing_only" -> post(c, b("id" to 601, "title" to "Ongoing only", "text" to "background work", "ongoing" to true))
            "actions" -> post(c, b("id" to 701, "title" to "Two actions", "text" to "Tap Update or Open", "kind" to "actions"))
            "reply" -> post(c, b("id" to 702, "title" to "Chat reply", "text" to "Write something", "kind" to "reply"))
            "call" -> post(c, b("id" to 703, "title" to "Call from Alice", "text" to "Ongoing call", "kind" to "call"))
            "progress" -> post(c, b("id" to 704, "title" to "Download", "text" to "Progress 40 percent", "kind" to "progress"))
            "progress_indet" -> post(c, b("id" to 705, "title" to "Preparing", "text" to "Please wait", "kind" to "progress", "indet" to true))
            // Answer 007 U2: a short heads-up: one line of title, one of text, no action buttons, high importance
            // (the "high" channel makes the system show it as a heads-up card at the top of the screen).
            "headsup" -> post(c, b("id" to 801, "title" to "Heads-up", "text" to "One short line of text", "channel" to "high"))
            "mixed" -> {
                post(c, b("id" to 501, "title" to "Default one", "text" to "default importance"))
                post(c, b("id" to 502, "title" to "High one", "text" to "high importance", "channel" to "high"))
                post(c, b("id" to 503, "title" to "Chat", "text" to "Hello there", "kind" to "conversation"))
            }
        }
    }

    private fun post(c: Context, e: Bundle) {
        ensureChannels(c)
        val nm = c.getSystemService(NotificationManager::class.java)
        val id = e.getInt("id", 1)
        val chan = e.getString("channel")?.takeIf { it in CHANNELS } ?: "default"
        val kind = e.getString("kind") ?: "plain"
        val title = e.getString("title") ?: "Title $id"
        val text = e.getString("text") ?: "Text $id"
        val nb = Notification.Builder(c, chan)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title).setContentText(text)
            .setShowWhen(e.getBoolean("ts", true))
            .setOngoing(e.getBoolean("ongoing", false))
            .setAutoCancel(e.getBoolean("autocancel", false))
            .setOnlyAlertOnce(e.getBoolean("onlyalert", false))
        e.getString("group")?.let { nb.setGroup(it) }
        if (e.getBoolean("summary", false)) nb.setGroupSummary(true)
        e.getString("sort")?.let { nb.setSortKey(it) }
        when (kind) {
            "conversation" -> {
                nb.setCategory(Notification.CATEGORY_MESSAGE)
                val sender = e.getString("sender") ?: "Alice"
                val now = System.currentTimeMillis()
                if (Build.VERSION.SDK_INT >= 28) {
                    val me = Person.Builder().setName("Me").build()
                    val p = Person.Builder().setName(sender).build()
                    nb.setStyle(Notification.MessagingStyle(me)
                        .addMessage("Hi, are you there?", now - 120000, p)
                        .addMessage("Let me know when you can talk.", now - 60000, p)
                        .addMessage(text, now, p))
                } else {
                    @Suppress("DEPRECATION")
                    nb.setStyle(Notification.MessagingStyle("Me")
                        .addMessage("Hi, are you there?", now - 120000, sender)
                        .addMessage(text, now, sender))
                }
            }
            "media" -> {
                nb.setCategory(Notification.CATEGORY_TRANSPORT)
                val s = session ?: MediaSession(c, "notifier").also { session = it }
                val play = Notification.Action.Builder(
                    Icon.createWithResource(c, android.R.drawable.ic_media_play), "Play", pending(c, id + 100000, null)).build()
                nb.addAction(play)
                nb.setStyle(Notification.MediaStyle().setMediaSession(s.sessionToken).setShowActionsInCompactView(0))
            }
            "progress" -> {
                val indet = e.getBoolean("indet", false)
                nb.setProgress(100, e.getInt("value", 40), indet).setOngoing(true)
            }
            "call" -> {
                nb.setCategory(Notification.CATEGORY_CALL).setOngoing(true)
                nb.addAction(act(c, "Answer", pending(c, id + 200000, id)))
                nb.addAction(act(c, "Hang up", broadcast(c, id + 300000, "hangup", id)))
            }
            "actions" -> {
                val n = e.getInt("n", 0)
                if (n > 0) nb.setContentText("Updated $n time(s) by the action")
                nb.addAction(act(c, "Update", broadcast(c, id + 400000, "update", id, n + 1)))
                nb.addAction(act(c, "Open", pending(c, id + 500000, id)))
            }
            "reply" -> {
                val ri = android.app.RemoteInput.Builder("reply_text").setLabel("Reply").build()
                val a = Notification.Action.Builder(Icon.createWithResource(c, android.R.drawable.ic_menu_send), "Reply",
                    broadcast(c, id + 600000, "reply", id, mutable = true)).addRemoteInput(ri).build()
                nb.addAction(a)
            }
        }
        val noIntent = e.getBoolean("nointent", false)
        if (!noIntent) nb.setContentIntent(pending(c, id, id))
        else if (e.getBoolean("fullscreen", false)) nb.setFullScreenIntent(pending(c, id, id), true)
        nm.notify(id, nb.build())
    }

    private fun act(c: Context, title: String, pi: PendingIntent) =
        Notification.Action.Builder(Icon.createWithResource(c, android.R.drawable.ic_menu_info_details), title, pi).build()

    /** Broadcast to [ActionReceiver]; mutable only for the reply (the platform fills in the remote input results). */
    private fun broadcast(c: Context, req: Int, what: String, id: Int, n: Int = 0, mutable: Boolean = false): PendingIntent {
        val i = Intent(c, ActionReceiver::class.java).putExtra("what", what).putExtra("id", id).putExtra("n", n)
        i.data = android.net.Uri.parse("notifier://a/$req")
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (mutable) PendingIntent.FLAG_MUTABLE else PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getBroadcast(c, req, i, flags)
    }

    /** Called by [ActionReceiver]. */
    fun onAction(c: Context, i: Intent) {
        val id = i.getIntExtra("id", 1)
        when (i.getStringExtra("what")) {
            "update" -> post(c, b("id" to id, "title" to "Two actions", "text" to "x", "kind" to "actions", "n" to i.getIntExtra("n", 1), "onlyalert" to true))
            "hangup" -> c.getSystemService(NotificationManager::class.java).cancel(id)
            "reply" -> {
                val r = android.app.RemoteInput.getResultsFromIntent(i)?.getCharSequence("reply_text")?.toString()
                post(c, b("id" to id, "title" to "Chat reply", "text" to "Received: ${r ?: "(nothing)"}", "kind" to "reply", "onlyalert" to true))
            }
        }
    }

    private fun pending(c: Context, req: Int, opened: Int?): PendingIntent {
        val i = Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        if (opened != null) i.putExtra(EXTRA_OPENED, opened)
        i.data = android.net.Uri.parse("notifier://n/$req")
        return PendingIntent.getActivity(c, req, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }
}
