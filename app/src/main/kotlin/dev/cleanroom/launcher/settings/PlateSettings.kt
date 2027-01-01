package dev.cleanroom.launcher.settings

import android.view.View
import android.widget.LinearLayout
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.theme.PlateKind
import dev.cleanroom.launcher.theme.PlateShape
import dev.cleanroom.launcher.theme.Plates
import dev.cleanroom.launcher.theme.ThemeManager

/** Task 015 B and D2: the card "Background" of Icons: what is drawn behind the icons, its shape and the sticky notes' color. */
object PlateSettings {
    private fun name(k: PlateKind) = when (k) {
        PlateKind.NONE -> R.string.plate_none
        PlateKind.DISC -> R.string.plate_disc
        PlateKind.OUTLINE -> R.string.plate_outline
        PlateKind.FROSTED -> R.string.plate_frosted
        PlateKind.NOTE -> R.string.plate_note
        PlateKind.LENS -> R.string.plate_lens
        PlateKind.ORB -> R.string.plate_orb
        PlateKind.TILE -> R.string.plate_tile
        PlateKind.CELL -> R.string.plate_cell
        PlateKind.EARED -> R.string.plate_eared
    }

    private fun name(s: PlateShape) = when (s) {
        PlateShape.CIRCLE -> R.string.shape_circle
        PlateShape.SQUIRCLE -> R.string.shape_squircle
        PlateShape.HEXAGON -> R.string.shape_hexagon
        else -> R.string.shape_square
    }

    fun rows(b: SectionBuilder, ctx: SettingsContext) {
        val s = ctx.settings
        val theme = ThemeManager.current
        val inUse = Plates.kind(theme, s.iconPlate)
        // Both lists can grow: a new kind or shape appears here by itself.
        val kinds = listOf("") + PlateKind.entries.map { it.id }
        val own = ctx.str(R.string.plate_own_named, ctx.str(name(theme.plates.own)))
        val kind = kinds.indexOf(s.iconPlate).coerceAtLeast(0)
        b.rows(changed = if (kind == 0) 0 else 1) {
            choice("icon_plate", ctx.str(R.string.setting_plate), ctx.str(R.string.setting_plate_note),
                listOf(ctx.str(R.string.plate_own)) + PlateKind.entries.map { ctx.str(name(it)) }, kind,
                keywords = listOf("background", "shape behind", "sticky note"), summary = if (kind == 0) own else null) { i -> ctx.store.update { it.copy(iconPlate = kinds[i]) } }
        }
        val offered = PlateShape.entries.filter { it.offered }
        val shapes = listOf("") + offered.map { it.id }
        val shape = shapes.indexOf(s.plateShape).coerceAtLeast(0)
        b.rows(if (inUse == PlateKind.NONE) ctx.str(R.string.setting_plate_shape_off) else null, changed = if (shape == 0) 0 else 1) {
            choice("plate_shape", ctx.str(R.string.setting_plate_shape), null, listOf(ctx.str(R.string.plate_own)) + offered.map { ctx.str(name(it)) }, shape,
                keywords = listOf("plate", "background")) { i -> ctx.store.update { it.copy(plateShape = shapes[i]) } }
        }
        val colors = listOf("", "yellow", "mixed")
        val color = colors.indexOf(s.noteColor).coerceAtLeast(0)
        val mixed = color == 2
        val needs = if (inUse == PlateKind.NOTE) null else ctx.str(R.string.setting_note_color_off)
        val how = listOf(ctx.str(R.string.note_patterned), ctx.str(R.string.note_random), ctx.str(R.string.note_shuffle))
        b.rows(needs, changed = (if (color == 0) 0 else 1) + if (s.notesRandom) 1 else 0,
            parts = listOf(RowPart("note_mixed", ctx.str(R.string.note_mixed_group), how[if (s.notesRandom) 1 else 0], how, advanced = true,
                needs = needs ?: if (mixed) null else ctx.str(R.string.needs_value, ctx.str(R.string.note_mixed))))) {
            choice("note_color", ctx.str(R.string.setting_note_color), null,
                listOf(ctx.str(R.string.note_paper), ctx.str(R.string.note_yellow), ctx.str(R.string.note_mixed)), color,
                keywords = listOf("sticky note", "plate", "patterned", "random", "shuffle"),
                summary = if (mixed) ctx.str(if (s.notesRandom) R.string.note_mixed_random else R.string.note_mixed_patterned) else null,
                // D2: Mixed leaves the section open (its own choice appears there); Paper and Yellow collapse it.
                stays = { it == 2 }, below = { p -> if (mixed) mixedChoice(ctx, p) else null }, belowKey = listOf(mixed, s.notesRandom),
            ) { i -> ctx.store.update { it.copy(noteColor = colors[i]) } }
        }
    }

    /** Patterned or Random, and with Random the Shuffle action; none of them closes the section. */
    private fun mixedChoice(ctx: SettingsContext, p: PanelScope): View = LinearLayout(p.activity).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(0, 0, 0, dp(p, 8))
        val random = ctx.settings.notesRandom
        addView(p.views.sectionHeader(ctx.str(R.string.note_mixed_group)).apply { setPaddingRelative(p.views.padPx, dp(p, 8), p.views.padPx, 0) })
        fun pick(value: Boolean) { ctx.store.update { it.copy(notesRandom = value) }; ctx.render() }
        addView(p.views.optionRow(ctx.str(R.string.note_patterned), ctx.str(R.string.note_patterned_note), null, !random, part = "note_mixed") { pick(false) })
        addView(p.views.optionRow(ctx.str(R.string.note_random), ctx.str(R.string.note_random_note), null, random, part = "note_mixed") { pick(true) })
        if (random) addView(p.views.panelButton(ctx.str(R.string.note_shuffle)) {
            ctx.store.update { it.copy(noteSeed = kotlin.random.Random.nextInt()) }
        }, LinearLayout.LayoutParams(-2, -2).apply { marginStart = dp(p, 4) })
    }

    private fun dp(p: PanelScope, v: Int) = (v * p.activity.resources.displayMetrics.density).toInt()
}
