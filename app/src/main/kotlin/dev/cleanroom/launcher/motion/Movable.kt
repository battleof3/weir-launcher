package dev.cleanroom.launcher.motion

import android.content.Context
import dev.cleanroom.launcher.theme.PlateKind
import dev.cleanroom.launcher.theme.Theme
import dev.cleanroom.launcher.theme.Themes

/** Task 017 A5: whether anything could move with [theme] and the plate in use. Asks the platform for the wallpaper's id. */
object Movable {
    fun panels(theme: Theme) = theme.look.plate != null || theme.look.materials?.let { it.row != null || it.strip != null || it.leather != null } == true

    fun dots(theme: Theme) = theme.look.cover != null && theme.look.coverDot != 0

    fun any(c: Context, theme: Theme, plate: PlateKind): Boolean =
        plate != PlateKind.NONE || panels(theme) || theme.id == Themes.GLASS_ID || dots(theme) ||
            (theme.look.cover == null && WallpaperOwn.current(c)?.let { Amounts.moves(it) } == true)
}
