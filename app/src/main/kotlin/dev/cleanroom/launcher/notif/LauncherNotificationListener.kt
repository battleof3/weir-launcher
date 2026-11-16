package dev.cleanroom.launcher.notif

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import dev.cleanroom.launcher.LauncherApp

/** Mirrors the system's active notifications into [NotificationStore] (spec 06). Nothing is stored or logged here. */
class LauncherNotificationListener : NotificationListenerService() {
    private val store get() = (application as LauncherApp).notifications

    override fun onListenerConnected() = store.onConnected(this)
    override fun onListenerDisconnected() = store.onDisconnected()

    override fun onNotificationPosted(sbn: StatusBarNotification, rankingMap: RankingMap?) = store.onPosted(this, sbn, rankingMap)
    override fun onNotificationPosted(sbn: StatusBarNotification) = Unit

    override fun onNotificationRemoved(sbn: StatusBarNotification, rankingMap: RankingMap?, reason: Int) = store.onRemoved(sbn.key)
    override fun onNotificationRemoved(sbn: StatusBarNotification) = Unit

    override fun onNotificationRankingUpdate(rankingMap: RankingMap) = store.onRanking(this)
}
