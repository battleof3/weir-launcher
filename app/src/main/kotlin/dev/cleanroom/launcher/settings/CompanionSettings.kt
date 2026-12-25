package dev.cleanroom.launcher.settings

import dev.cleanroom.launcher.LauncherApp
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.companion.CompanionKind
import dev.cleanroom.launcher.companion.CompanionPicture
import dev.cleanroom.launcher.data.Settings
import dev.cleanroom.launcher.ui.Motion

/** Task 018 A: the three rows of the strip companion, in "App list and letter strip". */
object CompanionSettings {
    private val words = listOf("companion", "character", "pet", "mascot", "strip")

    fun build(section: SectionBuilder, ctx: SettingsContext) = with(section) {
        val s = ctx.settings
        val still = !Motion.enabled(ctx.activity)
        val themes = (ctx.activity.application as LauncherApp).themes
        val values = listOf("", Settings.COMPANION_OWN) + CompanionKind.entries.map { it.id }
        val own = CompanionKind.ofTheme(themes.shown(s).spec.id)
        val names = listOf(ctx.str(R.string.setting_companion_off), ctx.str(R.string.setting_companion_own)) + CompanionKind.entries.map { ctx.str(it.nameRes) }
        choice("companion", ctx.str(R.string.setting_companion), ctx.str(if (still) R.string.setting_companion_still_note else R.string.setting_companion_note),
            names, values.indexOf(s.companion).coerceAtLeast(0), keywords = words,
            optionNotes = listOf("", ctx.str(R.string.setting_companion_own_note, ctx.str(own.nameRes))),
            optionArt = { i ->
                val shown = themes.shown(ctx.store.current())
                val kind = CompanionKind.of(values[i], shown.spec.id)
                CompanionPicture(ctx.activity, kind, themes.variant(shown.spec, shown.dark, ctx.store.current().accentId))
            },
            summary = if (s.companion == Settings.COMPANION_OWN) ctx.str(R.string.setting_companion_own) + " (" + ctx.str(own.nameRes) + ")" else null,
        ) { i -> ctx.store.update { it.copy(companion = values[i]) } }
        val off = s.companion.isEmpty()
        val reason = if (off) ctx.str(R.string.setting_companion_need) else if (still) ctx.str(R.string.setting_companion_anim_off) else null
        toggle("companion_animate", ctx.str(R.string.setting_companion_animate), reason ?: ctx.str(R.string.setting_companion_animate_note),
            s.companionAnimate, enabled = reason == null, keywords = words) { on -> ctx.store.update { it.copy(companionAnimate = on) }; true }
        val follow = ctx.str(R.string.setting_companion_follow_note) + if (s.stripShownOnHome) "" else " " + ctx.str(R.string.setting_companion_hidden_note)
        toggle("companion_follow", ctx.str(R.string.setting_companion_follow), reason ?: follow,
            s.companionFollow, enabled = reason == null, keywords = words) { on -> ctx.store.update { it.copy(companionFollow = on) }; true }
    }
}
