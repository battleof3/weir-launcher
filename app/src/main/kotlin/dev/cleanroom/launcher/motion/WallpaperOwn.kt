package dev.cleanroom.launcher.motion

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Point
import dev.cleanroom.launcher.theme.Wallpaper
import dev.cleanroom.launcher.theme.Wallpapers
import dev.cleanroom.launcher.wallpaper.WallpaperSetter

/**
 * Task 017 A3: which matching wallpaper the launcher last set behind Home, the id the platform gave it and the screen it was
 * drawn for. In a file of its own; the app is left out of backups, so it never travels to another device.
 */
object WallpaperOwn {
    data class Stored(val theme: String, val wallpaper: String, val id: Int, val width: Int, val height: Int, val density: Int)

    private fun prefs(c: Context) = c.getSharedPreferences("wallpaper_own", Context.MODE_PRIVATE)

    fun save(c: Context, w: Wallpaper, id: Int, size: Point) {
        prefs(c).edit().putString("theme", w.themeId).putString("wallpaper", w.id).putInt("id", id).putInt("width", size.x)
            .putInt("height", size.y).putInt("density", c.resources.configuration.densityDpi).apply()
    }

    fun stored(c: Context): Stored? {
        val p = prefs(c)
        val theme = p.getString("theme", null) ?: return null
        return Stored(theme, p.getString("wallpaper", "").orEmpty(), p.getInt("id", -1), p.getInt("width", 0), p.getInt("height", 0), p.getInt("density", 0))
    }

    /** The platform's id of the current Home wallpaper. Not on the main thread. */
    fun currentId(c: Context): Int = try { WallpaperManager.getInstance(c).getWallpaperId(WallpaperManager.FLAG_SYSTEM) } catch (e: Exception) { -1 }

    /** The launcher's own wallpaper behind Home, while it still is and the screen is the one it was drawn for. Not on the main thread. */
    fun current(c: Context): Wallpaper? {
        val s = stored(c) ?: return null
        val size = WallpaperSetter.screenSize(c)
        if (s.width != size.x || s.height != size.y || currentId(c) != s.id) return null
        return Wallpapers.of(s.theme).firstOrNull { it.id == s.wallpaper }
    }
}
