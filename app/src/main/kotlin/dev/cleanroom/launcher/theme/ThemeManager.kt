package dev.cleanroom.launcher.theme

import android.app.WallpaperManager
import android.content.ComponentCallbacks
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.Handler
import android.os.Looper
import dev.cleanroom.launcher.BuildConfig
import dev.cleanroom.launcher.data.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

/**
 * Task 007 B: holds the current [Theme] and re-resolves it when the theme setting, the system's light/dark mode (B4) or,
 * for a theme that uses them, the wallpaper colours change. Surfaces read [current] when they draw or build and collect
 * [theme] to re-apply live (no restart, no recreation of Home).
 *
 * B6: nothing is read from disk here; the theme id comes with the settings file. Wallpaper colours are asked from the
 * platform only while a theme that uses them is chosen (the Default theme never asks).
 */
class ThemeManager(private val app: Context, scope: CoroutineScope, settings: StateFlow<Settings?>) {
    private val _theme = MutableStateFlow(Themes.defaultResolved)
    val theme: StateFlow<Theme> = _theme

    private var spec: ThemeSpec = Themes.DEFAULT
    private var dark = isDark(app.resources.configuration)
    private var wallpaper: WallpaperTones? = null
    private var wpListening = false
    private val main = Handler(Looper.getMainLooper())

    init {
        scope.launch { settings.filterNotNull().collect { s -> setSpec(Themes.byId(s.themeId, BuildConfig.DEBUG), if (s.accentId.isEmpty()) null else Accents.byId(s.accentId)?.color) } }
        app.registerComponentCallbacks(object : ComponentCallbacks {
            override fun onConfigurationChanged(c: Configuration) {
                val d = isDark(c)
                if (d != dark) { dark = d; if (spec.followsDarkMode) resolve() }
            }
            @Deprecated("Deprecated in Java") override fun onLowMemory() {}
        })
    }

    private var accent: Int? = null

    private fun setSpec(s: ThemeSpec, a: Int?) {
        if (s === spec && a == accent && _theme.value.id == s.id) return
        spec = s; accent = a
        updateWallpaperListening()
        resolve()
    }

    private fun resolve() {
        val t = spec.resolve(dark, if (spec.usesWallpaper) wallpaper else null, accent)
        current = t
        _theme.value = t
    }

    /** Task 008 A8: [s] as it would look now with accent [a] (previews in settings); asks for the wallpaper's colours only if [s] uses them. */
    fun preview(s: ThemeSpec, a: Int?): Theme {
        val wp = if (!s.usesWallpaper) null else if (wpListening) wallpaper else if (Build.VERSION.SDK_INT < 27) null
            else try { tones(WallpaperManager.getInstance(app).getWallpaperColors(WallpaperManager.FLAG_SYSTEM)) } catch (_: Exception) { null }
        return s.resolve(dark, wp, a)
    }

    private val wpListener = WallpaperManager.OnColorsChangedListener { colors, which ->
        if (which and WallpaperManager.FLAG_SYSTEM != 0) { wallpaper = tones(colors); if (spec.usesWallpaper) resolve() }
    }

    private fun updateWallpaperListening() {
        if (Build.VERSION.SDK_INT < 27) return
        val wm = WallpaperManager.getInstance(app)
        if (spec.usesWallpaper && !wpListening) {
            wpListening = true
            try {
                wallpaper = tones(wm.getWallpaperColors(WallpaperManager.FLAG_SYSTEM))
                wm.addOnColorsChangedListener(wpListener, main)
            } catch (_: Exception) { }
        } else if (!spec.usesWallpaper && wpListening) {
            wpListening = false
            try { wm.removeOnColorsChangedListener(wpListener) } catch (_: Exception) { }
        }
    }

    private fun tones(c: android.app.WallpaperColors?): WallpaperTones? {
        if (c == null || Build.VERSION.SDK_INT < 27) return null
        val darkHints = Build.VERSION.SDK_INT >= 31 && (c.colorHints and android.app.WallpaperColors.HINT_SUPPORTS_DARK_TEXT) == 0
        return WallpaperTones(c.primaryColor.toArgb(), c.secondaryColor?.toArgb(), c.tertiaryColor?.toArgb(), darkHints)
    }

    companion object {
        /** The current theme for code that draws or builds views. Default until the settings have been read. */
        @Volatile var current: Theme = Themes.defaultResolved
            private set

        fun isDark(c: Configuration) = (c.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    }
}
