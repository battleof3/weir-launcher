package dev.cleanroom.launcher.notif

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat

/** Notification-access helpers for the settings flow (spec 06 §1). */
object NotificationAccess {
    fun component(ctx: Context) = ComponentName(ctx, LauncherNotificationListener::class.java)

    fun isGranted(ctx: Context) = NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)

    /** Opens the listener's detail screen (Android 11+), else the general access list. */
    fun openAccessScreen(a: Activity) {
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                a.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                    .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, component(a).flattenToString()))
                return
            }
        } catch (_: Exception) { }
        try { a.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) } catch (_: Exception) { }
    }

    /** The launcher's own system details page, where "allow restricted settings" lives (Android 13+). */
    fun openAppDetails(a: Activity) {
        try {
            a.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", a.packageName, null)))
        } catch (_: Exception) { }
    }
}
