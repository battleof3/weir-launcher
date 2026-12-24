package dev.cleanroom.launcher.tile

import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import dev.cleanroom.launcher.LauncherApp
import dev.cleanroom.launcher.R

/**
 * Task 014 B3: the quick settings tile that flips light and dark. The system binds it when quick settings opens or the tile
 * is tapped (also with the launcher's process gone and on the locked screen); it keeps nothing and runs nothing in between.
 */
class FlipTileService : TileService() {
    private val app get() = application as LauncherApp

    override fun onStartListening() = show()

    override fun onClick() {
        app.themes.flip()
        app.settings.flush() // on disk before the process may be ended
        show()
    }

    /** Active = dark, chosen or due. */
    private fun show() {
        val tile = qsTile ?: return
        val dark = app.themes.shown().dark
        tile.state = if (dark) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(R.string.tile_label)
        if (Build.VERSION.SDK_INT >= 29) tile.subtitle = getString(if (dark) R.string.tile_dark else R.string.tile_light)
        tile.updateTile()
    }
}
