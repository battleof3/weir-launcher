package dev.cleanroom.launcher.dot

import android.content.Context
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.os.UserManager

/** App shortcuts through the launcher-apps service (available to the default home app). Call off the main thread except [start]. */
class DotShortcuts(context: Context) {
    private val la = context.getSystemService(LauncherApps::class.java)
    private val um = context.getSystemService(UserManager::class.java)

    private val flags = LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
        LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED

    /** The package's launchable shortcuts, or null when the service refuses (the launcher is not the default home app). */
    fun list(pkg: String, serial: Long): List<ShortcutInfo>? = try {
        val user = um.getUserForSerialNumber(serial) ?: return null
        la.getShortcuts(LauncherApps.ShortcutQuery().setPackage(pkg).setQueryFlags(flags), user)
            ?.filter { it.isEnabled }
            ?.sortedBy { it.rank }
    } catch (e: Exception) { null }

    fun find(pkg: String, id: String, serial: Long): ShortcutInfo? = try {
        val user = um.getUserForSerialNumber(serial)
        if (user == null) null else la.getShortcuts(
            LauncherApps.ShortcutQuery().setPackage(pkg).setShortcutIds(listOf(id)).setQueryFlags(flags), user,
        )?.firstOrNull()
    } catch (e: Exception) { null }

    /** True only when the query worked and the shortcut is no longer there (spec 05 §10). */
    fun isGone(pkg: String, id: String, serial: Long): Boolean = try {
        val user = um.getUserForSerialNumber(serial)
        if (user == null) false
        else {
            val r = la.getShortcuts(LauncherApps.ShortcutQuery().setPackage(pkg).setShortcutIds(listOf(id)).setQueryFlags(flags), user)
            r != null && r.none { it.isEnabled }
        }
    } catch (e: Exception) { false }

    fun icon(si: ShortcutInfo): Drawable? = try { la.getShortcutIconDrawable(si, 0) } catch (e: Exception) { null }

    fun start(pkg: String, id: String, serial: Long, bounds: Rect?, options: Bundle?): Boolean = try {
        val user = um.getUserForSerialNumber(serial) ?: throw IllegalStateException("no user")
        la.startShortcut(pkg, id, bounds, options, user)
        true
    } catch (e: Exception) { false }
}
