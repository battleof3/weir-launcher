package dev.cleanroom.launcher.wallpaper

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Point
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.os.SystemClock
import android.util.Log
import android.view.Display
import android.view.Surface
import dev.cleanroom.launcher.LauncherApp
import dev.cleanroom.launcher.theme.Wallpaper
import dev.cleanroom.launcher.theme.WallpaperRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Where a wallpaper goes (task 012 A1). */
enum class WallpaperTarget(val flags: Int) {
    HOME(WallpaperManager.FLAG_SYSTEM), LOCK(WallpaperManager.FLAG_LOCK), BOTH(WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK)
}

/**
 * Task 012 A2, A4: renders a wallpaper at the screen's size and hands it to the platform. Only ever on the user's confirmation.
 * Which one went behind Home is stored (017 A3). Runs in the app's scope, so leaving or rebuilding the screen does not stop it.
 */
object WallpaperSetter {
    enum class Status { IDLE, WORKING, DONE, FAILED }

    private val _status = MutableStateFlow(Status.IDLE)
    val status: StateFlow<Status> = _status

    /**
     * When the last result came (uptime). The result stays until its message has had its time: a new wallpaper changes the
     * system's colors, and the platform then rebuilds the screen, which has to show the message again.
     */
    var finishedAt = 0L
        private set

    fun acknowledge() { if (_status.value != Status.WORKING) _status.value = Status.IDLE }

    /** Whether the platform has wallpapers and lets this app change them (a device policy can forbid it, silently). */
    fun supported(c: Context): Boolean = try {
        WallpaperManager.getInstance(c).let { it.isWallpaperSupported && it.isSetWallpaperAllowed }
    } catch (e: Exception) { false }

    /** The lock screen has no wallpaper of its own, so the platform may show Home's there. */
    fun lockFollowsHome(c: Context): Boolean = try { WallpaperManager.getInstance(c).getWallpaperId(WallpaperManager.FLAG_LOCK) < 0 } catch (e: Exception) { false }

    /** The screen's real size in its natural orientation (portrait on phones). */
    fun screenSize(c: Context): Point {
        val display = c.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
        val p = Point()
        @Suppress("DEPRECATION") display.getRealSize(p)
        val turned = display.rotation == Surface.ROTATION_90 || display.rotation == Surface.ROTATION_270
        return if (turned) Point(p.y, p.x) else p
    }

    fun set(app: LauncherApp, wallpaper: Wallpaper, target: WallpaperTarget) = set(app, target, wallpaper) { WallpaperRenderer.render(wallpaper, it.x, it.y) }

    /** [own]: which of the launcher's wallpapers it is (null: a photo, of which only the platform's id is kept); [draw] makes it at the screen's size, off the main thread. */
    fun set(app: LauncherApp, target: WallpaperTarget, own: Wallpaper?, draw: (Point) -> Bitmap) {
        if (_status.value == Status.WORKING) return
        _status.value = Status.WORKING
        app.scope.launch {
            val ok = withContext(Dispatchers.Default) { apply(app, target, own, draw) }
            finishedAt = SystemClock.uptimeMillis()
            _status.value = if (ok) Status.DONE else Status.FAILED
        }
    }

    private fun apply(c: Context, target: WallpaperTarget, own: Wallpaper?, draw: (Point) -> Bitmap): Boolean = try {
        val size = screenSize(c)
        val bitmap = draw(size)
        try {
            // The crop hint covers the whole image; no size is ever suggested to the platform (A2).
            val id = WallpaperManager.getInstance(c).setBitmap(bitmap, Rect(0, 0, size.x, size.y), true, target.flags)
            if (id != 0 && target.flags and WallpaperManager.FLAG_SYSTEM != 0) {
                // 017 A3: what now lies behind Home, so it can be drawn by the launcher while parallax is on. A photo isn't known by its id.
                if (own != null) dev.cleanroom.launcher.motion.WallpaperOwn.save(c, own, id, size) else dev.cleanroom.launcher.motion.WallpaperOwn.savePhoto(c, id)
                dev.cleanroom.launcher.motion.WallpaperOwn.look(c)
                // The platform's "wallpaper changed" can arrive before the id is stored: look again now that it is.
                android.os.Handler(c.mainLooper).post { dev.cleanroom.launcher.motion.Parallax.live?.get()?.checkArt() }
            }
            id != 0
        } finally { bitmap.recycle() }
    } catch (e: Throwable) { // also running out of memory: a message, not a crash
        Log.w("Wallpaper", "not set: ${e.javaClass.simpleName}")
        false
    }
}
