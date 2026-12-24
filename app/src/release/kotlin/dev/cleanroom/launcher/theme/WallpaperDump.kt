package dev.cleanroom.launcher.theme

import android.content.Context

/** Release builds have no wallpaper dump (the debug source set has the real one). */
object WallpaperDump {
    @Suppress("UNUSED_PARAMETER")
    fun run(c: Context, size: String) {}
}
