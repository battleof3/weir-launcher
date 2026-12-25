package dev.cleanroom.launcher.notif

import android.app.Notification
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import dev.cleanroom.launcher.text.Clip
import dev.cleanroom.launcher.text.clipped

/** Copies the platform fields of a notification into the pure [NotifData] (spec 06 §3, §4). */
object NotifConverter {
    private const val FLAG_AUTOGROUP_SUMMARY = 0x400 // hidden platform constant: the system's own auto-summary
    private const val SUPPRESSED_EFFECT_LIST = 256 // SUPPRESSED_EFFECT_NOTIFICATION_LIST
    private const val EXTRA_CALL_TYPE = "android.callType"

    /**
     * The actions the panel shows (B06.5): the app's own, with a title and an intent; no system-generated contextual
     * ones; an action whose remote input only offers preset choices is left out. Index = position in the platform array.
     */
    fun actionsOf(n: Notification): List<Pair<Int, Notification.Action>> {
        val out = ArrayList<Pair<Int, Notification.Action>>()
        val acts = n.actions ?: return out
        for ((i, a) in acts.withIndex()) {
            if (a == null || a.actionIntent == null) continue
            if (Build.VERSION.SDK_INT >= 29 && a.isContextual) continue
            if (a.title.isNullOrBlank()) continue
            val ri = a.remoteInputs
            if (ri != null && ri.isNotEmpty() && ri.none { it.allowFreeFormInput }) continue
            out.add(i to a)
        }
        return out
    }

    fun convert(sbn: StatusBarNotification, ranking: NotificationListenerService.Ranking?, serial: Long): NotifData {
        val n = sbn.notification
        val ex = n.extras
        val template = ex.getString(Notification.EXTRA_TEMPLATE) ?: ""
        val category = n.category
        val flags = n.flags

        val media = template.endsWith("MediaStyle") || template.endsWith("MediaCustomViewStyle") ||
            ex.containsKey(Notification.EXTRA_MEDIA_SESSION) || category == Notification.CATEGORY_TRANSPORT
        val call = category == Notification.CATEGORY_CALL || template.endsWith("CallStyle") || ex.containsKey(EXTRA_CALL_TYPE)
        val messaging = template.endsWith("MessagingStyle")
        val conversation = messaging || category == Notification.CATEGORY_MESSAGE ||
            (Build.VERSION.SDK_INT >= 31 && ranking?.isConversation == true)

        var hidden = false
        var importance = NotifData.IMPORTANCE_DEFAULT
        var badge = true
        if (ranking != null) {
            // Only what the system itself keeps out of the shade is hidden (06 §3.1). A notification that Do Not Disturb
            // merely silences stays in the shade and therefore stays eligible: matchesInterruptionFilter() is ignored.
            hidden = ranking.suppressedVisualEffects and SUPPRESSED_EFFECT_LIST != 0 ||
                (Build.VERSION.SDK_INT >= 28 && ranking.isSuspended)
            importance = ranking.importance
            badge = ranking.canShowBadge()
        }

        val title = (ex.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE) ?: ex.getCharSequence(Notification.EXTRA_TITLE_BIG)
            ?: ex.getCharSequence(Notification.EXTRA_TITLE))?.clipped(Clip.TITLE)
        var text = ex.getCharSequence(Notification.EXTRA_TEXT)?.clipped(Clip.TEXT)
        val long = ex.getCharSequence(Notification.EXTRA_BIG_TEXT)?.clipped(Clip.LONG_TEXT)

        val msgs = ArrayList<Msg>()
        if (messaging) {
            try {
                val st = androidx.core.app.NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n)
                for (m in (st?.messages ?: emptyList()).takeLast(5)) msgs.add(Msg(m.person?.name?.clipped(Clip.LABEL), m.text?.clipped(Clip.TEXT) ?: ""))
            } catch (_: Exception) { }
            msgs.lastOrNull()?.let { last ->
                // Latest message, with its sender when that adds information (not already the title).
                text = if (!last.sender.isNullOrBlank() && last.sender != title) "${last.sender}: ${last.text}" else last.text
            }
        }

        return NotifData(
            key = sbn.key, app = AppId(sbn.packageName, serial),
            groupKey = sbn.overrideGroupKey ?: n.group,
            summaryFlag = flags and Notification.FLAG_GROUP_SUMMARY != 0,
            autoSummary = flags and FLAG_AUTOGROUP_SUMMARY != 0,
            hiddenBySystem = hidden, media = media, call = call,
            ongoing = sbn.isOngoing, noClear = flags and Notification.FLAG_NO_CLEAR != 0,
            foregroundService = flags and Notification.FLAG_FOREGROUND_SERVICE != 0,
            progress = ex.getInt(Notification.EXTRA_PROGRESS_MAX, 0) > 0 || ex.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE, false),
            navigation = category == "navigation",
            importance = importance, canShowBadge = badge, conversation = conversation,
            title = title, text = text, longText = long ?: text, messages = msgs.takeLast(5),
            whenMs = n.`when`, showWhen = n.`when` > 0 && ex.getBoolean(Notification.EXTRA_SHOW_WHEN, false),
            sortKey = n.sortKey, postTime = sbn.postTime,
            hasContentIntent = n.contentIntent != null, hasFullScreenIntent = n.fullScreenIntent != null,
            autoCancel = flags and Notification.FLAG_AUTO_CANCEL != 0,
            channelId = n.channelId,
            autoGrouped = sbn.overrideGroupKey != null,
            actions = actionsOf(n).map { (i, a) ->
                ActionInfo(i, a.title.clipped(Clip.LABEL), a.remoteInputs?.any { it.allowFreeFormInput } == true)
            },
            progressMax = ex.getInt(Notification.EXTRA_PROGRESS_MAX, 0),
            progressValue = ex.getInt(Notification.EXTRA_PROGRESS, 0),
            progressIndeterminate = ex.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE, false),
        )
    }
}
