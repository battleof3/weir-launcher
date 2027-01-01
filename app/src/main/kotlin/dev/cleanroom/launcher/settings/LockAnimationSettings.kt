package dev.cleanroom.launcher.settings

import android.content.Intent
import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.SeekBar
import dev.cleanroom.launcher.LauncherApp
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.dot.DotAction
import dev.cleanroom.launcher.dot.LockService
import dev.cleanroom.launcher.lock.LockAnimation
import dev.cleanroom.launcher.lock.LockMath
import dev.cleanroom.launcher.lock.LockStyle
import java.text.NumberFormat

/** Task 032 D: the card "Lock animation" on the page Home. */
object LockAnimationSettings {
    val ROWS = setOf("lock_anim", "lock_speed", "lock_length")
    private val LENGTHS = listOf(LockMath.QUICK, LockMath.RELAXED)

    fun name(s: LockStyle): Int = when (s) {
        LockStyle.NONE -> R.string.lock_anim_none
        LockStyle.CRT -> R.string.lock_anim_crt
        LockStyle.CRT_SIDEWAYS -> R.string.lock_anim_crt_sideways
        LockStyle.FADE -> R.string.lock_anim_fade
        LockStyle.SHRINK -> R.string.lock_anim_shrink
        LockStyle.IRIS -> R.string.lock_anim_iris
        LockStyle.SHUTTER -> R.string.lock_anim_shutter
        LockStyle.TILES -> R.string.lock_anim_tiles
        LockStyle.BLINDS -> R.string.lock_anim_blinds
        LockStyle.RANDOM -> R.string.lock_anim_random
    }

    private fun seconds(ctx: SettingsContext, ms: Int): String =
        NumberFormat.getNumberInstance(ctx.activity.resources.configuration.locales[0]).apply { maximumFractionDigits = 2 }.format(ms / 1000.0)

    /** E: a style chosen while the phone's own shows turns the launcher's on; None ends that again. */
    fun chosen(s: dev.cleanroom.launcher.data.Settings, style: LockStyle, own: Boolean) =
        s.copy(lockStyle = style.id, lockAnyway = style != LockStyle.NONE && (own || s.lockAnyway))

    fun build(b: SectionBuilder, ctx: SettingsContext) = with(b) {
        val a = ctx.activity
        val s = ctx.settings
        val style = LockStyle.fromId(s.lockStyle)
        val own = LockAnimation.own.value == true
        val still = LockAnimation.scale(a) <= 0f
        val never = if (LockService.supported) null else ctx.str(R.string.lock_tap_unsupported)
        if (never == null) why(ctx, still)
        if (never == null && own) {
            if (style != LockStyle.NONE && LockAnimation.rests(s)) action("lock_own", ctx.str(R.string.lock_own), ctx.str(R.string.lock_own_go), ctx.str(R.string.lock_own_rests)) { ctx.store.update { it.copy(lockAnyway = true) } }
            else info("lock_own", ctx.str(R.string.lock_own), ctx.str(R.string.lock_own_note))
        }
        rows(never) {
            choice("lock_anim", ctx.str(R.string.lock_anim), ctx.str(R.string.lock_anim_note), LockStyle.entries.map { ctx.str(name(it)) }, style.ordinal,
                keywords = listOf("lock", "screen off", "turn off", "TV", "television")) { i -> ctx.store.update { chosen(it, LockStyle.entries[i], own) } }
        }
        val needs = never ?: if (style == LockStyle.NONE) ctx.str(R.string.lock_needs_style) else null
        val length = ctx.str(R.string.lock_seconds, seconds(ctx, s.lockMs))
        rows(needs) {
            choice("lock_speed", ctx.str(R.string.lock_speed), null, listOf(R.string.lock_speed_quick, R.string.lock_speed_relaxed).map { ctx.str(it) }, LENGTHS.indexOf(s.lockMs),
                keywords = listOf("lock", "duration", "fast", "slow"), optionNotes = LENGTHS.map { ctx.str(R.string.lock_seconds, seconds(ctx, it)) },
                summary = if (s.lockMs in LENGTHS) null else ctx.str(R.string.custom_value, length)) { i -> ctx.store.update { it.copy(lockMs = LENGTHS[i]) } }
        }
        // B2: another length than the two that Speed gives.
        rows(needs, changed = if (s.lockMs in LENGTHS) 0 else 1) {
            panel("lock_length", ctx.str(R.string.lock_length), length, null, keywords = listOf("lock", "duration", "speed", "seconds")) { p -> slider(ctx, p) }
        }
        rows(needs) { // with system animations off it stays in Simple too, dimmed
            action("lock_preview", ctx.str(R.string.lock_preview), null, if (still) ctx.str(R.string.lock_preview_still) else null, enabled = !still, keywords = listOf("lock", "animation", "try")) { ctx.previewLock() }
        }
        if (never == null) info("lock_help", ctx.str(R.string.lock_help), null, help = true)
    }

    /** D2: the first reason why nothing plays, with a way to change it. */
    private fun SectionBuilder.why(ctx: SettingsContext, still: Boolean) {
        val a = ctx.activity
        val s = ctx.settings
        val dot = s.dotShown && (a.application as LauncherApp).dot.state.value.orEmpty().values.any { (it.action as? DotAction.Builtin)?.builtinId == DotAction.Builtin.LOCK_SCREEN }
        if (still) action("lock_why", ctx.str(R.string.lock_why_still), ctx.str(R.string.lock_why_still_go), null) {
            try { a.startActivity(Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS)) } catch (e: Exception) { ctx.message(R.string.action_failed) }
        }
        else if (!dot && !s.tapEmpty && !s.tapStrip && !s.tapEdge) panel("lock_why", ctx.str(R.string.lock_why_no_gesture), null, ctx.str(R.string.lock_why_no_gesture_note)) { p ->
            p.views.panelBox().apply {
                addView(p.views.panelButtons(p.views.panelButton(ctx.str(R.string.lock_tap)) { p.close(); ctx.open(SettingsCategory.HOME, "lock_taps") },
                    p.views.panelButton(ctx.str(R.string.cat_dot)) { p.close(); ctx.open(SettingsCategory.DOT, "dot_gestures") }))
            }
        }
        else if (!LockService.enabled(a)) panel("lock_why", ctx.str(R.string.lock_why_access), null, null) { p -> Panels.lockAccess(ctx, p) { p.close() } }
    }

    private fun slider(ctx: SettingsContext, p: PanelScope): View {
        fun at(ms: Int) = (ms - LockMath.FROM) / LockMath.STEP
        var value = ctx.settings.lockMs
        val label = p.views.panelText("", secondary = false)
        val bar = Panels.slider(p, at(LockMath.TO), at(value), at(LockMath.QUICK)).apply { alsoAt = at(LockMath.RELAXED) }
        fun show() {
            label.text = ctx.str(R.string.lock_seconds, seconds(ctx, value))
            val spoken = ctx.str(R.string.lock_seconds_spoken, seconds(ctx, value))
            if (Build.VERSION.SDK_INT >= 30) bar.stateDescription = spoken else bar.contentDescription = "${ctx.str(R.string.lock_length)}, $spoken"
        }
        bar.contentDescription = ctx.str(R.string.lock_length)
        bar.keyProgressIncrement = 1
        show()
        bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar, at: Int, fromUser: Boolean) {
                val v = LockMath.FROM + at * LockMath.STEP
                if (v == value) return
                p.views.used.by(bar.parent as View, "lock_length", true) { value = v; show(); ctx.store.update { it.copy(lockMs = v) } }
                if (fromUser && v in LENGTHS) sb.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
            override fun onStartTrackingTouch(sb: SeekBar) {}
            override fun onStopTrackingTouch(sb: SeekBar) {}
        })
        return p.views.panelBox().apply {
            setPaddingRelative(0, paddingTop, 0, paddingBottom)
            addView(Panels.sliderBox(p, label, bar))
            addView(p.views.panelButtons(p.views.panelButton(ctx.str(R.string.lock_length_default, seconds(ctx, LockMath.QUICK))) { bar.progress = at(LockMath.QUICK) }),
                android.widget.LinearLayout.LayoutParams(-1, -2).apply { marginStart = p.views.padPx; marginEnd = p.views.padPx })
        }
    }
}
