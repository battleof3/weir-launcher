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

/** Posts/cancels notifications from extras; shared by the UI, the broadcast receiver and `am start`. */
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
        when (e.getString("cmd")) {
            "post" -> post(c, e)
            "cancel" -> c.getSystemService(NotificationManager::class.java).cancel(e.getInt("id", 1))
            "cancelall" -> c.getSystemService(NotificationManager::class.java).cancelAll()
            "scenario" -> scenario(c, e.getString("name") ?: "")
            "channels" -> ensureChannels(c)
            // DND display option: effects=256 hides notifications from the shade (needs `cmd notification allow_dnd`).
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
            "progress" -> nb.setProgress(100, 40, false).setOngoing(true)
        }
        val noIntent = e.getBoolean("nointent", false)
        if (!noIntent) nb.setContentIntent(pending(c, id, id))
        else if (e.getBoolean("fullscreen", false)) nb.setFullScreenIntent(pending(c, id, id), true)
        nm.notify(id, nb.build())
    }

    private fun pending(c: Context, req: Int, opened: Int?): PendingIntent {
        val i = Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        if (opened != null) i.putExtra(EXTRA_OPENED, opened)
        i.data = android.net.Uri.parse("notifier://n/$req")
        return PendingIntent.getActivity(c, req, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }
}
