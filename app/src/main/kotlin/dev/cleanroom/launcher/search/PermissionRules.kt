package dev.cleanroom.launcher.search

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.content.SharedPreferences
import dev.cleanroom.launcher.data.boolOr
import dev.cleanroom.launcher.data.longOr

/**
 * Decides whether the platform still shows a runtime-permission dialog. The platform tells us only through
 * shouldShowRequestPermissionRationale, which is false both before the first request and after a permanent refusal, so
 * we remember (per permission) that we have asked: asked and no rationale means permanently refused.
 */
object PermissionRules {
    fun permanentlyRefused(asked: Boolean, rationale: Boolean) = asked && !rationale

    private fun key(p: String) = "asked/$p"
    fun asked(prefs: SharedPreferences, p: String) = prefs.boolOr(key(p), false)
    fun markAsked(prefs: SharedPreferences, p: String) { prefs.edit().putBoolean(key(p), true).apply() }
    fun clearAsked(prefs: SharedPreferences, p: String) { if (asked(prefs, p)) prefs.edit().remove(key(p)).apply() }

    /**
     * Permissions reset from outside (revoked in system settings, or by a tool) end our process with the "permission change"
     * reason; the platform's state is then fresh, so the "asked" memory is dropped once for each such event.
     */
    fun forgetAfterPermissionChange(ctx: Context, prefs: SharedPreferences) {
        if (android.os.Build.VERSION.SDK_INT < 30) return
        try {
            val am = ctx.getSystemService(ActivityManager::class.java)
            val last = am.getHistoricalProcessExitReasons(ctx.packageName, 0, 10)
                .filter { it.reason == ApplicationExitInfo.REASON_PERMISSION_CHANGE }.maxOfOrNull { it.timestamp } ?: return
            if (last > prefs.longOr("permission_change_seen", 0L)) {
                val e = prefs.edit().putLong("permission_change_seen", last)
                prefs.all.keys.filter { it.startsWith("asked/") }.forEach { e.remove(it) }
                e.apply()
            }
        } catch (_: Exception) { }
    }
}
