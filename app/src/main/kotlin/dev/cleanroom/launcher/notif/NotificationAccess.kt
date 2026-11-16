package dev.cleanroom.launcher.notif

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.result.ActivityResultLauncher
import androidx.core.app.NotificationManagerCompat

/** Notification-access helpers for the settings flow (spec 06 §1). */
object NotificationAccess {
    fun component(ctx: Context) = ComponentName(ctx, LauncherNotificationListener::class.java)

    fun isGranted(ctx: Context) = NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)

    /** Detail screens that finish sooner than this after being opened count as "could not be opened" (06 §1.3). */
    const val DETAIL_MIN_LIFETIME_MS = 2500L

    private fun detailIntent(ctx: Context) = Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
        .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, component(ctx).flattenToString())

    /**
     * Opens the listener's detail screen (Android 11+), else the general access list (06 §1.3). Falls back to the list
     * when the detail screen cannot be started (not found, refused) and, with [launcher], also when it closes at
     * once (the system does that when the listener component is unusable): see [fallbackIfClosedAtOnce].
     * Returns the start time to hand to [fallbackIfClosedAtOnce].
     */
    fun openAccessScreen(a: Activity, launcher: ActivityResultLauncher<Intent>? = null): Long {
        val t = SystemClock.elapsedRealtime()
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                if (launcher != null) launcher.launch(detailIntent(a)) else a.startActivity(detailIntent(a))
                return t
            } catch (_: ActivityNotFoundException) {
            } catch (_: SecurityException) {
            } catch (_: Exception) { }
        }
        openList(a)
        return t
    }

    /** Call from the result callback of the detail screen: if it ended within [DETAIL_MIN_LIFETIME_MS], open the list. */
    fun fallbackIfClosedAtOnce(a: Activity, startedAt: Long) {
        if (SystemClock.elapsedRealtime() - startedAt < DETAIL_MIN_LIFETIME_MS) openList(a)
    }

    private fun openList(a: Activity) {
        try { a.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) } catch (_: Exception) { }
    }

    /** The launcher's own system details page, where "allow restricted settings" lives (Android 13+). */
    fun openAppDetails(a: Activity) {
        try {
            a.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", a.packageName, null)))
        } catch (_: Exception) { }
    }
}
