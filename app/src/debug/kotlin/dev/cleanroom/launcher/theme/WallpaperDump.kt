package dev.cleanroom.launcher.theme

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import java.io.File

/**
 * Task 012 T2, debug builds only: renders every wallpaper into files/wallpapers/<theme>-<name>.png.
 * `am broadcast -a dev.cleanroom.launcher.DEBUG_WEATHER --es wallpapers 390x844`
 */
object WallpaperDump {
    fun run(c: Context, size: String) {
        val (w, h) = size.split('x').map { it.toInt() }
        Thread({
            val dir = File(c.filesDir, "wallpapers").apply { mkdirs() }
            // Daylight and Night offer the same six: each wallpaper once.
            for (wp in Themes.ALL.flatMap { Wallpapers.of(it.id) }.distinctBy { it.themeId + "-" + it.id }) {
                val start = android.os.SystemClock.uptimeMillis()
                val bitmap = WallpaperRenderer.render(wp, w, h)
                val ms = android.os.SystemClock.uptimeMillis() - start
                File(dir, "${wp.themeId}-${wp.id}.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                bitmap.recycle()
                Log.i("WallpaperDump", "${wp.themeId}-${wp.id} ${w}x$h rendered in $ms ms")
            }
            Log.i("WallpaperDump", "done")
        }, "wallpaper-dump").start()
    }
}
