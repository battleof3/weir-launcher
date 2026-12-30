package dev.cleanroom.launcher.agenda

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.os.Build

/** What an app declares about one of its screens, as far as task 030 item 2 asks. */
data class ScreenEntry(
    /** The screen itself: for an alias the screen it stands for. */
    val screen: String,
    /** The task it wants to be in; null: none of its own. */
    val affinity: String?,
    val launchMode: Int = ActivityInfo.LAUNCH_MULTIPLE,
    val documentMode: Int = ActivityInfo.DOCUMENT_LAUNCH_NONE,
    /** Opening the app from the app list clears what is above it (clearTaskOnLaunch). */
    val clears: Boolean = false,
    /** It covers the whole screen: what is beneath isn't drawn, nor started. */
    val opaque: Boolean = true,
)

/**
 * Task 030 item 2: whether the calendar app's start screen can go beneath a day or an event, and how. Only what the app declares counts: the
 * launcher can't see what is open.
 */
object CalendarStack {
    enum class Plan {
        /** The day or the event alone, as in earlier versions. */
        ALONE,
        /** Both in one request: the start screen isn't even created before Back leads to it. */
        TOGETHER,
        /** First the start screen, and the day or the event once it shows: an app that passes it on could otherwise put its start screen on top. */
        IN_TURN,
    }

    fun plan(start: ScreenEntry?, view: ScreenEntry): Plan {
        if (start == null) return Plan.ALONE
        // It can exist only once, or opening it closes others.
        if (start.launchMode != ActivityInfo.LAUNCH_MULTIPLE && start.launchMode != ActivityInfo.LAUNCH_SINGLE_TOP) return Plan.ALONE
        if (start.clears || start.documentMode == ActivityInfo.DOCUMENT_LAUNCH_INTO_EXISTING || start.documentMode == ActivityInfo.DOCUMENT_LAUNCH_ALWAYS) return Plan.ALONE
        // The two would be two calendars in the recent apps.
        if (view.launchMode == ActivityInfo.LAUNCH_SINGLE_INSTANCE || view.launchMode == ActivityInfo.LAUNCH_SINGLE_INSTANCE_PER_TASK || view.affinity == null || view.affinity != start.affinity ||
            view.documentMode == ActivityInfo.DOCUMENT_LAUNCH_INTO_EXISTING || view.documentMode == ActivityInfo.DOCUMENT_LAUNCH_ALWAYS) return Plan.ALONE
        val same = start.screen == view.screen
        if (same && start.launchMode == ActivityInfo.LAUNCH_SINGLE_TOP) return Plan.ALONE
        return if (same || !view.opaque) Plan.IN_TURN else Plan.TOGETHER
    }

    /** The start screen to open beneath [view], and how; null: [view] opens alone. */
    fun of(c: Context, view: Intent): Pair<Intent, Plan>? = try {
        val pm = c.packageManager
        val chosen = pm.resolveActivity(view, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo
        // Where the user is asked which app to use, the answer is the system's question, which isn't one of the apps.
        val offered = pm.queryIntentActivities(view, PackageManager.MATCH_DEFAULT_ONLY).map { it.activityInfo }
        val target = offered.firstOrNull { it.packageName == chosen?.packageName && it.name == chosen.name }
        val start = target?.let { startOf(pm, it.packageName) }
        if (start == null || start.permission != null && c.checkSelfPermission(start.permission) != PackageManager.PERMISSION_GRANTED) null
        else when (val p = plan(entry(pm, start), entry(pm, target))) {
            Plan.ALONE -> null
            else -> startIntent(ComponentName(start.packageName, start.name)) to p
        }
    } catch (e: Exception) { null }

    /** The request of a tap on the app in the app list ([android.content.pm.LauncherApps.startMainActivity] makes the same). */
    private fun startIntent(app: ComponentName) = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(app)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)

    /** Of the app's entries in the app list the one that the system names as the app's own. */
    private fun startOf(pm: PackageManager, pkg: String): ActivityInfo? {
        val all = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(pkg), 0).map { it.activityInfo }.filter { it.exported }
        val own = pm.getLaunchIntentForPackage(pkg)?.component?.className
        return all.firstOrNull { it.name == own } ?: all.firstOrNull()
    }

    private fun entry(pm: PackageManager, i: ActivityInfo) = ScreenEntry(i.targetActivity ?: i.name, i.taskAffinity, i.launchMode, i.documentLaunchMode,
        i.flags and ActivityInfo.FLAG_CLEAR_TASK_ON_LAUNCH != 0, opaque(pm, i))

    /** Whether the screen's theme covers the screen. One whose theme can't be read counts as see-through, which is the careful answer. */
    private fun opaque(pm: PackageManager, i: ActivityInfo): Boolean = try {
        val t = pm.getResourcesForApplication(i.applicationInfo).newTheme().apply { applyStyle(if (i.themeResource != 0) i.themeResource else default(i), true) }
        val a = t.obtainStyledAttributes(intArrayOf(android.R.attr.windowIsTranslucent, android.R.attr.windowIsFloating, android.R.attr.windowNoDisplay))
        val through = (0 until 3).any { a.getBoolean(it, false) }
        a.recycle()
        !through
    } catch (e: Exception) { false }

    private fun default(i: ActivityInfo) = if (i.applicationInfo.targetSdkVersion >= Build.VERSION_CODES.N) android.R.style.Theme_DeviceDefault_Light_DarkActionBar else android.R.style.Theme_DeviceDefault
}
