package dev.cleanroom.launcher.motion

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Point
import dev.cleanroom.launcher.data.intOr
import dev.cleanroom.launcher.data.stringOr
import dev.cleanroom.launcher.theme.Wallpaper
import dev.cleanroom.launcher.theme.Wallpapers
import dev.cleanroom.launcher.wallpaper.WallpaperSetter

/**
 * Task 017 A3: which matching wallpaper the launcher last set behind Home, the id the platform gave it and the screen it was
 * drawn for. In a file of its own; the app is left out of backups, so it never travels to another device.
 */
object WallpaperOwn {
    data class Stored(val theme: String, val wallpaper: String, val id: Int, val width: Int, val height: Int, val density: Int)

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("wallpaper_own", Context.MODE_PRIVATE)

    fun save(c: Context, w: Wallpaper, id: Int, size: Point) {
        prefs(c).edit().putString("theme", w.themeId).putString("wallpaper", w.id).putInt("id", id).putInt("width", size.x)
            .putInt("height", size.y).putInt("density", c.resources.configuration.densityDpi).apply()
    }

    /** Task 035 B2: that the user's own photo went behind Home, by the platform's id alone; nothing of the photo is kept. */
    fun savePhoto(c: Context, id: Int) { prefs(c).edit().putInt("photo", id).apply() }
    /** Not on the main thread. */
    fun isPhoto(c: Context) = prefs(c).intOr("photo", -1).let { it > 0 && it == currentId(c) }

    fun stored(c: Context): Stored? {
        val p = prefs(c)
        val theme = p.stringOr("theme", null) ?: return null
        return Stored(theme, p.stringOr("wallpaper", "").orEmpty(), p.intOr("id", -1), p.intOr("width", 0), p.intOr("height", 0), p.intOr("density", 0))
    }

    private val _behind = kotlinx.coroutines.flow.MutableStateFlow<Wallpaper?>(null)
    /** The launcher's own wallpaper behind Home as far as it was looked at last ([look]); null: none or not known. */
    val behind: kotlinx.coroutines.flow.StateFlow<Wallpaper?> = _behind
    /** Not on the main thread. */
    fun look(c: Context) { _behind.value = current(c) }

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
