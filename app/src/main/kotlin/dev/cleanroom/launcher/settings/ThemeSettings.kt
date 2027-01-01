package dev.cleanroom.launcher.settings

import android.content.Intent
import android.view.View
import dev.cleanroom.launcher.BuildConfig
import dev.cleanroom.launcher.LauncherApp
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.data.DotPosition
import dev.cleanroom.launcher.data.Settings
import dev.cleanroom.launcher.theme.AccentOffer
import dev.cleanroom.launcher.theme.AccentRule
import dev.cleanroom.launcher.theme.Accents
import dev.cleanroom.launcher.theme.CustomAccent
import dev.cleanroom.launcher.theme.ThemeKit
import android.widget.LinearLayout
import dev.cleanroom.launcher.theme.ThemePreview
import dev.cleanroom.launcher.theme.ThemeSpec
import dev.cleanroom.launcher.theme.Themes
import dev.cleanroom.launcher.theme.WallpaperAccent
import dev.cleanroom.launcher.theme.Wallpapers
import dev.cleanroom.launcher.wallpaper.WallpaperActivity
import dev.cleanroom.launcher.wallpaper.WallpaperSetter

/** Task 008 A8: texts, previews and swatches of the Theme and Accent color rows (Appearance). */
object ThemeSettings {
    private fun spec(s: Settings) = Themes.byId(s.themeId, BuildConfig.DEBUG)
    private fun themes(ctx: SettingsContext) = (ctx.activity.application as LauncherApp).themes

    fun description(id: String): Int = when (id) {
        Themes.DAYLIGHT_ID -> R.string.theme_desc_daylight
        Themes.NIGHT_ID -> R.string.theme_desc_night
        Themes.PURE_BLACK_ID -> R.string.theme_desc_pure_black
        Themes.WALLPAPER_TINT_ID -> R.string.theme_desc_wallpaper_tint
        Themes.PAPER_ID -> R.string.theme_desc_paper
        Themes.FROSTED_GLASS_ID -> R.string.theme_desc_frosted_glass
        Themes.GLASS_ID -> R.string.theme_desc_glass
        Themes.AERO_ID -> R.string.theme_desc_aero
        Themes.SKEUOMORPHIC_ID -> R.string.theme_desc_skeuomorphic
        Themes.HIVE_ID -> R.string.theme_desc_hive
        Themes.CAT_CAFE_ID -> R.string.theme_desc_cat_cafe
        else -> dev.cleanroom.launcher.theme.TestThemes.description(id) ?: R.string.theme_desc_default
    }

    /** The Theme row's note: the usual one, or for Wallpaper tint where its colors come from (A5). */
    fun note(s: Settings): Int = if (spec(s).id == Themes.WALLPAPER_TINT_ID) R.string.theme_desc_wallpaper_tint else R.string.setting_theme_note

    /** Task 012 A1: "Matching wallpaper", for themes that have some (not Default). Opens its own screen. */
    fun wallpaperRow(b: SectionBuilder, ctx: SettingsContext) {
        val count = Wallpapers.of(spec(ctx.settings).id).size
        val summary = if (count == 0) null else if (WallpaperSetter.supported(ctx.activity)) ctx.activity.resources.getQuantityString(R.plurals.wallpaper_count, count, count)
            else ctx.str(R.string.wallpaper_count_blocked)
        b.rows(if (count == 0) ctx.str(R.string.wallpaper_off) else null) { action("wallpaper", ctx.str(R.string.wallpaper_title), summary, null, keywords = listOf("background", "picture", "lock screen")) {
            ctx.activity.startActivity(Intent(ctx.activity, WallpaperActivity::class.java))
        } }
    }

    fun preview(ctx: SettingsContext, spec: ThemeSpec): View = ctx.settings.let { s ->
        val dotLeft = s.dotPosition == DotPosition.LEFT || s.dotPosition == DotPosition.STRIP && s.stripLeft
        ThemePreview(ctx.activity, themes(ctx).preview(spec, s.accentId), ctx.str(R.string.theme_preview_label), ctx.str(R.string.theme_preview_line), dotLeft)
    }

    fun accentName(id: String): Int = when (id) {
        "blue" -> R.string.accent_blue
        "teal" -> R.string.accent_teal
        "green" -> R.string.accent_green
        "amber" -> R.string.accent_amber
        "orange" -> R.string.accent_orange
        "red" -> R.string.accent_red
        "pink" -> R.string.accent_pink
        "terracotta" -> R.string.accent_terracotta
        "rust" -> R.string.accent_rust
        "ochre" -> R.string.accent_ochre
        "wheat" -> R.string.accent_wheat
        "olive" -> R.string.accent_olive
        "moss" -> R.string.accent_moss
        "clay" -> R.string.accent_clay
        "umber" -> R.string.accent_umber
        "white" -> R.string.accent_white
        "silver" -> R.string.accent_silver
        "gray" -> R.string.accent_gray
        "graphite" -> R.string.accent_graphite
        "black" -> R.string.accent_black
        else -> R.string.accent_purple
    }

    /** Whether the theme chosen now uses the user's accent color. */
    fun accentWorks(s: Settings) = spec(s).accentRule == AccentRule.FOLLOWS

    /** The Accent color row's note: what it colors, or that it has no effect with the theme chosen now. */
    fun accentNote(s: Settings): Int {
        val t = spec(s)
        return when {
            t.accentRule == AccentRule.FOLLOWS -> R.string.setting_accent_note
            t.id == Themes.PAPER_ID -> R.string.setting_accent_paper_note
            t.id == Themes.WALLPAPER_TINT_ID -> R.string.setting_accent_tint_note
            else -> R.string.setting_accent_default_note
        }
    }

    /** The color the theme chosen now would really use for [c] (null: its own accent), adjusted where contrast needs it. */
    private fun shown(ctx: SettingsContext, c: Accents.Choice?): Int {
        val now = themes(ctx).shown()
        if (c != null && now.spec.accentRule != AccentRule.FOLLOWS) return c.color
        return themes(ctx).variant(now.spec, now.dark, c?.id ?: "").colors.accent
    }

    /** Task 014 D1: the values of the accent setting in the order of its indexes: the theme's own, the fixed colors, the places of the wallpaper's, the custom color (028). */
    val accentIds: List<String> = listOf("") + Accents.ALL.map { it.id } + (0..2).map { WallpaperAccent.id(it) } + CustomAccent.ID

    /** Task 028 C: the row's summary with a custom color. */
    fun accentSummary(ctx: SettingsContext): CharSequence? =
        CustomAccent.chosen(ctx.settings.accentId, ctx.settings.accentCustom)?.let { ctx.str(R.string.accent_custom_summary, hexText(it)) }

    /** The candidates of the current wallpaper as they would be drawn now. */
    private fun fromWallpaper(ctx: SettingsContext): List<AccentSwatch> {
        val th = themes(ctx); val now = th.shown()
        val raw = WallpaperAccent.candidates(if (th.colorsSupported) th.colors.value else null, now.dark)
        val place = WallpaperAccent.place(ctx.settings.accentId)
        return raw.mapIndexed { i, c ->
            val color = if (now.spec.accentRule == AccentRule.FOLLOWS) th.variant(now.spec, now.dark, WallpaperAccent.id(i)).colors.accent else c
            // A stored place this wallpaper does not have shows the first color (D3), so that one is marked.
            AccentSwatch(accentIds.indexOf(WallpaperAccent.id(i)), ctx.str(R.string.accent_wallpaper_n, i + 1, raw.size), color, i == (if (place in raw.indices) place else if (place >= 0) 0 else -1), fromWallpaper = true)
        }
    }

    /** What the open section shows besides the settings: the wallpaper's colors. */
    fun accentKey(ctx: SettingsContext): Any = listOf(themes(ctx).colors.value, themes(ctx).colorsSupported, themes(ctx).shown())

    /** Answer 020 §1: the fixed colors offered as swatches; [colors]: what each would show on the theme chosen now. */
    private fun offered(ctx: SettingsContext, colors: Map<String, Int>): Set<String> {
        val now = themes(ctx).shown()
        // Paper and Wallpaper tint ignore the accent: the colors as they are, all of them.
        if (now.spec.accentRule == AccentRule.IGNORES) return colors.keys
        val cur = Accents.byId(ctx.settings.accentId)?.id
        return ctx.accentOffer.offered("${now.spec.id}|${now.dark}|${colors.values.joinToString(",")}", cur) {
            listOf(Accents.PALETTE, Accents.EARTH, Accents.MONO).flatMap { group ->
                AccentOffer.kept(group.map { colors.getValue(it.id) }, group.indexOfFirst { it.id == cur }).map { group[it].id }
            }.toSet()
        }
    }

    /** The place of the chosen circle among [accentIds] (0: the theme's own); -1: the custom color's. */
    private fun chosenPlace(ctx: SettingsContext, wallpaper: List<AccentSwatch>): Int {
        val cur = ctx.settings.accentId
        if (CustomAccent.chosen(cur, ctx.settings.accentCustom) != null) return -1
        Accents.byId(cur)?.let { return accentIds.indexOf(it.id) }
        return wallpaper.firstOrNull { it.chosen }?.index ?: 0
    }

    /** Task 028 A: the color the picker starts from. */
    private fun startColor(ctx: SettingsContext): Int {
        CustomAccent.parse(ctx.settings.accentCustom)?.let { return it }
        Accents.byId(ctx.settings.accentId)?.let { return it.color }
        return fromWallpaper(ctx).firstOrNull { it.chosen }?.color ?: shown(ctx, null)
    }

    /** Task 028 B: [color] as the current theme shows it, the chosen color itself where the theme uses no accent. */
    private fun onTheme(ctx: SettingsContext, color: Int): Int {
        val now = themes(ctx).shown()
        return if (now.spec.accentRule != AccentRule.FOLLOWS) color else themes(ctx).picking(now.spec, now.dark, color, themes(ctx).colors.value).colors.accent
    }

    /** Task 012 B: the section below the Accent color row. [choose] takes the index of the setting's value list (0: the theme's own). */
    fun accentGrid(ctx: SettingsContext, p: PanelScope, choose: (Int) -> Unit): View {
        val cur = ctx.settings.accentId
        val colors = Accents.ALL.associate { it.id to shown(ctx, it) }
        val offered = offered(ctx, colors)
        // The index stays the place in [accentIds], whatever is left out.
        val groups = listOf(R.string.accent_group_bright to Accents.PALETTE, R.string.accent_group_earth to Accents.EARTH, R.string.accent_group_mono to Accents.MONO)
            .map { (title, list) -> ctx.str(title) to list.filter { it.id in offered }.map {
                AccentSwatch(accentIds.indexOf(it.id), ctx.str(accentName(it.id)), colors.getValue(it.id), it.id == cur) } }
        val note = if (spec(ctx.settings).accentRule == AccentRule.IGNORES) ctx.str(R.string.accent_other_themes) else null
        val wallpaper = fromWallpaper(ctx)
        val stored = WallpaperAccent.place(cur) >= 0
        val none = if (stored && wallpaper.isEmpty()) ctx.str(R.string.accent_wallpaper_none) else null
        val own = chosenPlace(ctx, wallpaper) == 0
        val v = accentGridView(p, note, shown(ctx, null), ctx.str(R.string.accent_own), own, wallpaper, none, groups, choose)
        custom(ctx, p, v)
        // Task 014 D3 case 4: the wallpaper is followed while this section is on the screen.
        return v.box.apply {
            addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) { themes(ctx).accentOpen = true }
                override fun onViewDetachedFromWindow(v: View) { themes(ctx).accentOpen = false }
            })
        }
    }

    /** Task 028 C: the picker leaves the dot button's side of the screen free, as far as the wheel has room beside it. */
    private fun besideDot(ctx: SettingsContext, p: PanelScope, l: LinearLayout.LayoutParams) {
        val s = ctx.settings
        if (!s.dotShown) return
        val m = p.activity.resources.displayMetrics
        val room = m.widthPixels - 2 * p.views.padPx - ((2 * SettingsViews.CARD_DP + CustomPicker.WHEEL_DP) * m.density).toInt()
        val free = (DOT_SIDE_DP * m.density).toInt().coerceIn(0, maxOf(0, room))
        if (s.dotPosition == DotPosition.LEFT || s.dotPosition == DotPosition.STRIP && s.stripLeft) l.leftMargin = free else l.rightMargin = free
    }
    private const val DOT_SIDE_DP = 60f

    /** Task 028: the custom color's circle at the end of the last group, and the picker below the circles. */
    private fun custom(ctx: SettingsContext, p: PanelScope, v: AccentViews) {
        val a = p.activity; val t = p.theme; val state = ctx.picker
        val circle = CustomCircle(a, t.colors.background).apply {
            id = R.id.accent_custom
            tag = "keep:accent_custom"
            isClickable = true; isFocusable = true; defaultFocusHighlightEnabled = false
            background = ThemeKit.rippleOval(t.colors.ripple)
        }
        v.last.addView(circle); v.last.apart = circle
        var picker: CustomPicker? = null
        var dragged: Int? = null
        fun isOpen() = picker?.visibility == View.VISIBLE

        /** The circles as the settings (or a drag under way) have them now. */
        fun sync() {
            val s = ctx.settings
            val kept = CustomAccent.parse(s.accentCustom)
            val chosen = dragged != null || CustomAccent.chosen(s.accentId, s.accentCustom) != null
            val color = dragged ?: kept
            v.mark(if (chosen) -1 else chosenPlace(ctx, fromWallpaper(ctx)))
            circle.chosen = chosen
            circle.middle = color?.let { onTheme(ctx, it) }
            val name = if (color == null) ctx.str(R.string.accent_custom_circle) else ctx.str(R.string.accent_custom_circle_hex, hexText(color))
            circle.contentDescription = if (chosen) ctx.str(R.string.accent_selected, name) else name
            if (chosen) circle.tag = SettingsViews.CURRENT else if (circle.tag == SettingsViews.CURRENT) circle.tag = "keep:accent_custom"
        }

        fun store(color: Int) {
            dragged = null
            ctx.previewAccent(null) { }
            ctx.store.update { it.copy(accentId = CustomAccent.ID, accentCustom = CustomAccent.format(color)) }
        }

        fun build(): CustomPicker = CustomPicker(a, t, p.views, state, change = { color, dragging ->
            dragged = if (dragging) color else null
            if (dragging) {
                sync()
                ctx.previewAccent(color) { adjusted -> circle.middle = adjusted; picker?.onTheme(adjusted) }
            } else picker?.onTheme(onTheme(ctx, color))
        }, commit = { color -> store(color); sync() }, used = { picker?.let { ctx.picking(it) } }).also {
            picker = it
            v.box.addView(it, LinearLayout.LayoutParams(-1, -2).apply { besideDot(ctx, p, this) })
            it.onTheme(onTheme(ctx, state.hsl.color))
        }

        fun open(on: Boolean) {
            state.open = on
            if (on) {
                state.hsl.follow(startColor(ctx))
                val w = picker ?: build()
                w.visibility = View.VISIBLE
                w.follow(state.hsl.color); w.onTheme(onTheme(ctx, state.hsl.color))
            } else picker?.visibility = View.GONE
        }

        p.views.expandable(circle, ::isOpen) { circle.performClick() }
        circle.setOnClickListener {
            if (isOpen()) { open(false); return@setOnClickListener }
            val s = ctx.settings
            // After the first time the last custom color is chosen again by the tap.
            val kept = CustomAccent.parse(s.accentCustom)
            if (kept != null && CustomAccent.chosen(s.accentId, s.accentCustom) == null) store(kept)
            open(true)
            if (!ctx.lower("accent")) picker?.reveal()
        }
        sync()
        if (state.open ?: (CustomAccent.chosen(ctx.settings.accentId, ctx.settings.accentCustom) != null)) open(true)
        p.changed = {
            sync()
            val w = picker
            if (w != null && isOpen()) {
                w.follow(startColor(ctx)); w.onTheme(onTheme(ctx, state.hsl.color))
            }
        }
    }
}
