package dev.cleanroom.launcher.report

import android.Manifest
import android.app.WallpaperManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Point
import android.os.Build
import android.view.WindowManager
import dev.cleanroom.launcher.BuildConfig
import dev.cleanroom.launcher.Intents
import dev.cleanroom.launcher.LauncherApp
import dev.cleanroom.launcher.dot.LockService
import dev.cleanroom.launcher.motion.WallpaperOwn
import dev.cleanroom.launcher.notif.NotificationAccess
import dev.cleanroom.launcher.ui.clock.ScreenTime
import java.util.Locale

/**
 * Task 035 B1: reads what a report can hold. Never: the phone's own name, serial numbers or other identifiers, the build's fingerprint, accounts,
 * or the list of apps. Not on the main thread (the wallpaper's id, the accesses).
 */
object ReportReader {
    fun version(): List<String> {
        val out = listOfNotNull("text message search".takeIf { !BuildConfig.SMS_SEARCH }, "icon pack downloads".takeIf { !BuildConfig.INSTALLER }, "steps".takeIf { !BuildConfig.STEPS }, "screen time".takeIf { !BuildConfig.SCREEN_TIME })
        return listOf("Weir ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}), ${if (BuildConfig.DEBUG) "debug" else "release"}") + if (out.isEmpty()) emptyList() else listOf("Left out of this build: ${out.joinToString(", ")}")
    }

    /** [c]: the page, whose font scale and density are the ones the user has. */
    fun phone(c: Context): List<String> {
        val m = c.resources.displayMetrics
        val size = if (Build.VERSION.SDK_INT >= 30) c.getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds.let { Point(it.width(), it.height()) }
            else @Suppress("DEPRECATION") Point().also { c.getSystemService(WindowManager::class.java).defaultDisplay.getRealSize(it) }
        fun n(f: Float) = String.format(Locale.US, "%.2f", f).trimEnd('0').trimEnd('.')
        return listOf("Android ${Build.VERSION.RELEASE} (API level ${Build.VERSION.SDK_INT})", "${Build.MANUFACTURER} ${Build.MODEL}",
            "Screen: ${size.x} x ${size.y} pixels, ${Math.round(size.x / m.density)} x ${Math.round(size.y / m.density)} dp",
            "Density: ${m.densityDpi} dpi", "Font scale: ${n(c.resources.configuration.fontScale)}")
    }

    private fun english(c: Context): Context = c.createConfigurationContext(Configuration(c.resources.configuration).apply { setLocale(Locale.US) })

    fun settings(app: LauncherApp): List<String> {
        val en = english(app)
        val s = app.settings.current()
        val shown = app.themes.shown(s)
        val dot = app.dot.state.value.orEmpty().mapValues { it.value.action }
        val now = ReportSettings.Now(s, app.iconPacks.settings.current, dot, app.dot.icon.value, wallpaper(app, en), shown.spec) { en.getString(it) }
        return listOf(ReportSettings.theme(now, shown.dark)) + ReportSettings.changed(now)
    }

    private fun wallpaper(app: LauncherApp, en: Context): String? = try {
        WallpaperOwn.current(app)?.let { en.getString(it.nameRes) } ?: ReportSettings.photo().takeIf { WallpaperOwn.isPhoto(app) && WallpaperManager.getInstance(app).wallpaperInfo == null }
    } catch (e: Exception) { null }

    fun access(c: Context): List<String> {
        fun has(p: String) = c.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
        fun safely(f: () -> Boolean) = try { f() } catch (e: Exception) { false }
        return listOfNotNull(
            if (safely { Intents.isHomeApp(c) }) "Default home app: yes" else "Default home app: no",
            "Notification access".takeIf { safely { NotificationAccess.isGranted(c) } },
            "Accessibility access".takeIf { safely { LockService.enabled(c) } },
            "Usage access".takeIf { Build.VERSION.SDK_INT >= 28 && safely { ScreenTime.hasAccess(c) } },
            "Contacts".takeIf { has(Manifest.permission.READ_CONTACTS) },
            "Phone calls".takeIf { has(Manifest.permission.CALL_PHONE) },
            "Text messages".takeIf { BuildConfig.SMS_SEARCH && has(Manifest.permission.READ_SMS) },
            "Calendar".takeIf { has(Manifest.permission.READ_CALENDAR) },
            "Approximate location".takeIf { has(Manifest.permission.ACCESS_COARSE_LOCATION) },
            "Physical activity".takeIf { Build.VERSION.SDK_INT >= 29 && has(Manifest.permission.ACTIVITY_RECOGNITION) },
            "Installing apps".takeIf { BuildConfig.INSTALLER && safely { c.packageManager.canRequestPackageInstalls() } },
        )
    }
}
