package dev.cleanroom.launcher.settings

import android.view.View
import android.widget.LinearLayout
import dev.cleanroom.launcher.LauncherApp
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.companion.CompanionChoice
import dev.cleanroom.launcher.companion.CompanionKind
import dev.cleanroom.launcher.companion.CompanionPicture
import dev.cleanroom.launcher.ui.Motion

/** Tasks 018 A and 025 D: the companion's card in Appearance: its switch, with "Always use the same one" inside in Advanced, and the other two. */
object CompanionSettings {
    private val words = listOf("companion", "character", "pet", "mascot", "strip")

    fun build(section: SectionBuilder, ctx: SettingsContext) = with(section) {
        val s = ctx.settings
        val still = !Motion.enabled(ctx.activity)
        val themes = (ctx.activity.application as LauncherApp).themes
        val theme = themes.shown(s).spec.id
        val on = CompanionChoice.on(s)
        val same = CompanionChoice.same(s)
        val shown = ctx.str((CompanionKind.of(s.companion, theme) ?: CompanionKind.ofTheme(theme)).nameRes)
        val note = if (!on) ctx.str(R.string.setting_companion_note)
            else ctx.str(if (same) R.string.setting_companion_same_now else R.string.setting_companion_own_note, shown) + if (still) " " + ctx.str(R.string.setting_companion_still_note) else ""
        rows(parts = listOf(RowPart("companion_same", ctx.str(R.string.setting_companion_same), if (same) shown else ctx.str(R.string.setting_off),
            CompanionKind.entries.map { ctx.str(it.nameRes) }, advanced = true, needs = if (on) null else ctx.str(R.string.needs_on, ctx.str(R.string.setting_companion))))) {
            toggle("companion", ctx.str(R.string.setting_companion), note, on, keywords = words, inside = if (ctx.full("companion")) { p -> inside(ctx, p) } else null,
                insideKey = s.companion + theme + themes.shown(s).dark) { want ->
                ctx.store.companionOffered = true // 025 I: whoever found the switch needs no offer
                ctx.store.update { CompanionChoice.turn(it, want) }; true
            }
        }
        val need = if (!on) ctx.str(R.string.needs_on, ctx.str(R.string.setting_companion)) else if (still) ctx.str(R.string.setting_companion_anim_off) else null
        rows(need, changed = if (s.companionAnimate) 0 else 1) {
            toggle("companion_animate", ctx.str(R.string.setting_companion_animate), ctx.str(R.string.setting_companion_animate_note), s.companionAnimate, keywords = words) { v ->
                ctx.store.update { it.copy(companionAnimate = v) }; true
            }
        }
        rows(need, changed = if (s.companionFollow) 0 else 1) {
            toggle("companion_follow", ctx.str(R.string.setting_companion_follow),
                ctx.str(R.string.setting_companion_follow_note) + if (s.stripShownOnHome) "" else " " + ctx.str(R.string.setting_companion_hidden_note),
                s.companionFollow, keywords = words) { v -> ctx.store.update { it.copy(companionFollow = v) }; true }
        }
    }

    /** "Always use the same one", and while it is on the ten with their drawings, the one in use marked. */
    private fun inside(ctx: SettingsContext, p: PanelScope): View = LinearLayout(p.activity).apply {
        orientation = LinearLayout.VERTICAL
        val s = ctx.store.current()
        val themes = (ctx.activity.application as LauncherApp).themes
        val shown = themes.shown(s)
        val item = SettingItem.Toggle("companion_same", ctx.str(R.string.setting_companion_same), ctx.str(R.string.setting_companion_same_note), CompanionChoice.same(s)) { want ->
            ctx.store.update { CompanionChoice.always(it, want, CompanionKind.ofTheme(shown.spec.id).id) }; ctx.render(); true
        }
        addView(p.views.itemRow(item, { item }, { false }) {}.apply { tag = "keep:companion_same" }, LinearLayout.LayoutParams(-1, -2))
        if (CompanionChoice.same(s)) for (k in CompanionKind.entries) {
            val art = CompanionPicture(ctx.activity, k, themes.variant(shown.spec, shown.dark, s.accentId))
            addView(p.views.optionRow(ctx.str(k.nameRes), null, art, k.id == s.companion, part = "companion_same") { ctx.store.update { CompanionChoice.pick(it, k.id) }; ctx.render() }, LinearLayout.LayoutParams(-1, -2))
        }
    }
}
