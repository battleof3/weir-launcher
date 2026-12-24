package dev.cleanroom.launcher.notif

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.service.notification.NotificationListenerService
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat

/** Notification-access helpers for the settings flow (spec 06 §1). */
object NotificationAccess {
    fun component(ctx: Context) = ComponentName(ctx, LauncherNotificationListener::class.java)

    fun isGranted(ctx: Context) = NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)

    /**
     * As [isGranted], asked of the notification manager itself (Android 8.1+): when access is taken away the listener is
     * unbound before the setting that [isGranted] reads has changed.
     */
    fun isGrantedNow(ctx: Context) = isGranted(ctx) && (Build.VERSION.SDK_INT < 27 ||
        ctx.getSystemService(android.app.NotificationManager::class.java).isNotificationListenerAccessGranted(component(ctx)))

    private fun detailIntent(ctx: Context) = Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
        .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, component(ctx).flattenToString())

    /**
     * True when the platform can bind our listener service: the component is enabled and resolvable. The system's detail
     * screen closes at once for a listener it cannot use, so then the general list is the better place to send the user.
     */
    fun listenerUsable(ctx: Context): Boolean = try {
        val c = component(ctx)
        val setting = ctx.packageManager.getComponentEnabledSetting(c)
        val disabled = setting == PackageManager.COMPONENT_ENABLED_STATE_DISABLED ||
            setting == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER ||
            setting == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_UNTIL_USED
        !disabled && ctx.packageManager.queryIntentServices(
            Intent(NotificationListenerService.SERVICE_INTERFACE).setComponent(c), 0).isNotEmpty()
    } catch (_: Exception) { true }

    /**
     * Opens the listener's detail screen (Android 11+), else the general access list (06 §1.3). The list is used when
     * the detail screen cannot be started (not found, refused) or, with [checkListener] (the health row), when the
     * listener component is not usable. It is decided beforehand: what the user does on the detail screen (a quick Back
     * to decline, for instance) never leads to a second screen.
     */
    fun openAccessScreen(a: Activity, checkListener: Boolean = false) {
        if (Build.VERSION.SDK_INT >= 30 && !(checkListener && !listenerUsable(a))) {
            try { a.startActivity(detailIntent(a)); return }
            catch (_: Exception) { }
        }
        openList(a)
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
