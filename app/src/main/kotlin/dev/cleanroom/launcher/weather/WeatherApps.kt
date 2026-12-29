package dev.cleanroom.launcher.weather

import android.app.Activity
import android.app.ActivityOptions
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.graphics.Rect
import android.os.Process
import android.os.UserManager
import android.view.View
import dev.cleanroom.launcher.LauncherApp
import dev.cleanroom.launcher.data.WeatherTapMode

/** Task 024 D1: the platform's side of [WeatherTap]. Nothing here counts as a use of an app or asks the network. */
object WeatherApps {
    /** ACTION_MAIN with the weather-app category (a category since Android 13; older versions answer if an app declares it). */
    private fun categoryIntent() = Intent(Intent.ACTION_MAIN).addCategory("android.intent.category.APP_WEATHER")

    fun mySerial(c: Context): Long = c.getSystemService(UserManager::class.java).getSerialNumberForUser(Process.myUserHandle())

    private fun usable(a: ActivityInfo) = a.exported && a.enabled && a.applicationInfo.enabled
    private fun answer(a: ActivityInfo) = WeatherAnswer(a.packageName, a.name)

    @Suppress("DEPRECATION")
    fun answers(c: Context): List<WeatherAnswer> = try {
        c.packageManager.queryIntentActivities(categoryIntent(), 0).map { it.activityInfo }.filter(::usable).map(::answer)
    } catch (e: Exception) { emptyList() }

    @Suppress("DEPRECATION")
    fun automatic(c: Context): AutomaticApp {
        val answers = answers(c)
        val resolved = try {
            c.packageManager.resolveActivity(categoryIntent(), PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.let(::answer)
        } catch (e: Exception) { null }
        return WeatherTap.automatic(answers, resolved)
    }

    /** The app's name as the launcher shows it, else as the package manager has it. */
    fun name(c: Context, packageName: String): String {
        val entry = (c.applicationContext as LauncherApp).repo.entries.value?.firstOrNull { it.packageName == packageName && !it.isWork }
        return entry?.label ?: try {
            c.packageManager.getApplicationLabel(c.packageManager.getApplicationInfo(packageName, 0)).toString()
        } catch (e: Exception) { packageName }
    }

    /** An activity of this profile that is not in the app list but may be started (an app's own weather activity). */
    private fun ownActivity(c: Context, component: String): ComponentName? {
        val cn = ComponentName.unflattenFromString(component) ?: return null
        return try { if (usable(c.packageManager.getActivityInfo(cn, 0))) cn else null } catch (e: Exception) { null }
    }

    /** Whether the activity can be opened now (not removed, not disabled). */
    fun available(c: Context, serial: Long, component: String): Boolean =
        (c.applicationContext as LauncherApp).repo.resolveDirect(component, serial) != null ||
            serial == mySerial(c) && ownActivity(c, component) != null

    /** The app a tap on the weather opens now; null: the card. */
    fun tapTarget(c: Context): WeatherTarget? {
        val s = (c.applicationContext as LauncherApp).settings.current()
        return WeatherTap.target(s.weatherTap, s.weatherApp, { available(c, it.serial, it.component) }, { automatic(c) }, mySerial(c))
    }

    fun cardTarget(c: Context): WeatherTarget? {
        val s = (c.applicationContext as LauncherApp).settings.current()
        return WeatherTap.cardTarget(s.weatherTap, s.weatherApp, { available(c, it.serial, it.component) }, { automatic(c) }, mySerial(c))
    }

    /** The name of what [target] opens. */
    fun name(c: Context, target: WeatherTarget): String {
        val app = c.applicationContext as LauncherApp
        val pkg = target.component.substringBefore('/')
        return app.repo.resolveDirect(target.component, target.serial)?.label ?: name(c, pkg)
    }

    /** Opens [target] with the launch animation coming out of [from]; false if it could not be started. */
    fun open(a: Activity, target: WeatherTarget, from: View): Boolean {
        val app = a.application as LauncherApp
        val bounds = Rect().also { from.getGlobalVisibleRect(it) }
        val options = ActivityOptions.makeScaleUpAnimation(from, 0, 0, from.width.coerceAtLeast(1), from.height.coerceAtLeast(1)).toBundle()
        app.repo.resolveDirect(target.component, target.serial)?.let { return app.repo.launch(it, bounds, options) }
        if (target.serial != mySerial(a)) return false
        val cn = ownActivity(a, target.component) ?: return false
        return try {
            a.startActivity(categoryIntent().setComponent(cn).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED), options)
            true
        } catch (e: Exception) { false }
    }
}
