package dev.cleanroom.launcher.theme

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.CheckedTextView
import android.widget.CompoundButton
import android.widget.EditText
import android.widget.ImageView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import androidx.core.view.WindowCompat

/**
 * Task 007 B2: the building blocks surfaces use to draw from the theme. Every color, font and corner radius a surface needs
 * comes from a [Theme] through these helpers or straight from its fields; nothing else in the app spells one out.
 */
object ThemeKit {
    private val faces = HashMap<FontSpec, Typeface>()

    /** The typeface of [f] (cached): a platform family, or a font bundled with the app (loaded through [c]). */
    fun typeface(c: Context?, f: FontSpec): Typeface = synchronized(faces) {
        faces.getOrPut(f) {
            // Task 008 A1: a bundled font; a variable one is drawn at the spec's weight through its weight axis. Loaded only when a theme
            // that uses it is shown (Default never reaches this). Missing characters fall back to the platform font.
            if (f.asset != null && c != null) bundled(c, f)?.let { face -> note("loaded", f.asset, faces.keys.mapNotNull { it.asset } + f.asset); return@getOrPut face }
            val base = if (f.bundledRes != 0 && c != null) (try { c.resources.getFont(f.bundledRes) } catch (_: Exception) { null }) else null
            val fam = base ?: Typeface.create(f.family, Typeface.NORMAL)
            when {
                f.weight == 400 && !f.italic -> fam
                Build.VERSION.SDK_INT >= 28 -> Typeface.create(fam, f.weight, f.italic)
                f.family == "sans-serif" && !f.italic && base == null -> Typeface.create(when { // before Android 9 the weights have names
                    f.weight < 300 -> "sans-serif-thin"; f.weight < 400 -> "sans-serif-light"; f.weight < 500 -> "sans-serif"; f.weight < 600 -> "sans-serif-medium"
                    else -> if (f.weight < 800) "sans-serif" else "sans-serif-black"
                }, if (f.weight in 600..799) Typeface.BOLD else Typeface.NORMAL)
                else -> Typeface.create(fam, when {
                    f.weight >= 600 && f.italic -> Typeface.BOLD_ITALIC
                    f.weight >= 600 -> Typeface.BOLD
                    f.italic -> Typeface.ITALIC
                    else -> Typeface.NORMAL
                })
            }
        }
    }

    /** Task 016 B6: fonts held only while their theme is chosen or its preview is on screen. */
    private val PASSING = listOf("fonts/Quicksand", "fonts/Nunito")

    /** Lets go of [PASSING] fonts unless [t], the theme now shown, is drawn in them. Called when the theme changes or a preview goes. */
    fun dropUnused(t: Theme) = synchronized(faces) {
        fun passing(a: String?) = a != null && PASSING.any { a.startsWith(it) }
        if (!passing(t.type.body.asset) && faces.keys.removeAll { passing(it.asset) }) note("dropped", "Cat café's fonts", faces.keys.mapNotNull { it.asset })
    }

    /** Debug builds' log ("WeirFonts"): which bundled fonts are held now. */
    private fun note(what: String, which: String, held: List<String>) {
        dev.cleanroom.launcher.DebugAids.log("WeirFonts") { "$what $which; bundled fonts held: ${held.distinct().sorted()}" }
    }

    private fun bundled(c: Context, f: FontSpec): Typeface? = try {
        Typeface.Builder(c.applicationContext.assets, f.asset!!)
            .apply { if (f.variable) setFontVariationSettings("'wght' ${f.weight}") }
            .setWeight(f.weight).setItalic(f.italic)
            .build()
    } catch (_: Exception) { null }

    fun dp(c: Context, v: Float) = v * c.resources.displayMetrics.density

    /** A filled rounded rectangle; [radiusPx] on all corners. */
    fun rounded(color: Int, radiusPx: Float): GradientDrawable = GradientDrawable().apply { setColor(color); cornerRadius = radiusPx }

    /** A filled shape with only the top corners rounded (bottom sheets). */
    fun topRounded(color: Int, radiusPx: Float): GradientDrawable = GradientDrawable().apply {
        setColor(color); cornerRadii = floatArrayOf(radiusPx, radiusPx, radiusPx, radiusPx, 0f, 0f, 0f, 0f)
    }

    fun oval(color: Int): GradientDrawable = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(color) }

    /** Press feedback in the theme's ripple color, bounded by the view (or by [maskRadiusPx] rounded corners). */
    fun ripple(color: Int, maskRadiusPx: Float = 0f): RippleDrawable =
        feedback(color, if (maskRadiusPx > 0f) rounded(OPAQUE_MASK, maskRadiusPx) else ColorDrawable(OPAQUE_MASK)) { box, w, h ->
            box.set(0f, 0f, w, h); minOf(if (maskRadiusPx > 0f) maskRadiusPx else 6f * density, minOf(w, h) / 2f) // theme-ok: the focus mark's corners on a square row
        }

    /** Round press feedback (icon buttons). */
    fun rippleOval(color: Int): RippleDrawable = feedback(color, oval(OPAQUE_MASK)) { box, w, h -> box.set(0f, 0f, w, h); minOf(w, h) / 2f }

    private val density get() = android.content.res.Resources.getSystem().displayMetrics.density

    /**
     * Press feedback within [mask], and the keyboard focus mark ([FocusRing]) around the outline [place] gives. The platform's own
     * fill of a focused ripple is left out: it is far too faint to be a mark (QA r26).
     */
    fun feedback(color: Int, mask: Drawable, place: (android.graphics.RectF, Float, Float) -> Float): RippleDrawable {
        val states = arrayOf(intArrayOf(android.R.attr.state_pressed), intArrayOf(android.R.attr.state_focused), intArrayOf())
        return RippleDrawable(ColorStateList(states, intArrayOf(color, color and 0xFFFFFF, color)), FocusRing(density, place), mask)
    }

    /** Sheet color honoring [Effects.translucent] (the solid fallback otherwise). */
    fun sheetColor(t: Theme): Int = if (t.effects.translucent) t.colors.sheet else t.colors.sheetSolid

    /**
     * The sheet color of a panel drawn in the launcher's own window, where nothing blurs what is behind it. A sheet that is
     * a little see-through for the sake of a blur is solid there (QA r28 p4b); the glass themes stay as they are.
     */
    fun sheetColorUnblurred(t: Theme): Int =
        if (t.id == Themes.FROSTED_GLASS_ID || t.id == Themes.GLASS_ID || t.id == Themes.AERO_ID) sheetColor(t) else t.colors.sheetSolid

    fun tintIcon(v: ImageView, color: Int) { v.imageTintList = ColorStateList.valueOf(color) }

    /** Switch colors from the theme; a theme without them (Default) keeps the platform's own. */
    fun tintSwitch(sw: Switch, t: Theme) {
        val p = t.colors
        if (p.switchKnobOn != null && p.switchThumbOff != null) { inkSwitch(sw, t, p.switchKnobOn); return }
        // A switch that can't be used is fainter than one that is off (the platform's own knob stayed bright, QA r21 p2).
        if (!sw.isEnabled) {
            sw.thumbTintList = ColorStateList.valueOf(Contrast.blend(p.background, p.textSecondary, 0.5f))
            sw.trackTintList = ColorStateList.valueOf(Contrast.withAlpha(p.textSecondary, 0x40)); return
        }
        if (p.switchThumbOn == null || p.switchTrackOn == null || p.switchThumbOff == null || p.switchTrackOff == null) {
            sw.thumbTintList = null; sw.trackTintList = null; return
        }
        val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        sw.thumbTintList = ColorStateList(states, intArrayOf(p.switchThumbOn, p.switchThumbOff))
        sw.trackTintList = ColorStateList(states, intArrayOf(p.switchTrackOn, p.switchTrackOff))
    }

    /**
     * Paper has one color, so on and off can't differ by it, and the platform's track is drawn see-through: this switch is drawn here.
     * On: a filled track with a paper knob; off: an outline with an ink knob; fainter when it can't be used.
     */
    private fun inkSwitch(sw: Switch, t: Theme, knobOn: Int) {
        val c = sw.context
        val ink = if (sw.isEnabled) t.colors.accent else t.colors.textDisabled
        val h = dp(c, 24f).toInt(); val w = dp(c, 44f).toInt(); val line = dp(c, 2f).toInt(); val gap = dp(c, 5f).toInt()
        fun track(fill: Int) = rounded(fill, h / 2f).apply { setSize(w, h); setStroke(line, ink) }
        fun knob(color: Int) = oval(color).apply { setSize(h, h); setStroke(2 * gap, 0) } // a clear edge, not an InsetDrawable: the switch would shrink its track by the insets
        fun states(on: Drawable, off: Drawable) = android.graphics.drawable.StateListDrawable().apply { addState(intArrayOf(android.R.attr.state_checked), on); addState(intArrayOf(), off) }
        sw.thumbTintList = null; sw.trackTintList = null
        sw.switchMinWidth = w
        sw.splitTrack = false // the platform cuts the track away around the knob otherwise
        sw.trackDrawable = states(track(ink), track(0)); sw.thumbDrawable = states(knob(knobOn), knob(ink))
    }

    /** Check boxes and radio buttons: the accent when the theme gives control colors. */
    fun tintCompound(b: CompoundButton, t: Theme) {
        b.setTextColor(t.colors.textPrimary)
        // Without control colors (Default) the platform's mark stays as it is: even a null tint list would strip its own color.
        checkMark(b.context, t, multi = b !is android.widget.RadioButton)?.let { b.buttonDrawable = it }
    }

    /** The tick in a filled check box, [size] px wide and high. */
    private class Tick(color: Int, private val size: Int) : Drawable() {
        private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color; style = android.graphics.Paint.Style.STROKE; strokeWidth = size * 0.11f
        }
        private val path = android.graphics.Path()
        override fun draw(canvas: android.graphics.Canvas) {
            val b = bounds
            fun x(k: Float) = b.left + b.width() * k
            fun y(k: Float) = b.top + b.height() * k
            path.rewind(); path.moveTo(x(0.23f), y(0.52f)); path.lineTo(x(0.42f), y(0.71f)); path.lineTo(x(0.78f), y(0.32f))
            canvas.drawPath(path, paint)
        }
        override fun getIntrinsicWidth() = size
        override fun getIntrinsicHeight() = size
        override fun setAlpha(alpha: Int) { paint.alpha = alpha }
        override fun setColorFilter(filter: android.graphics.ColorFilter?) { paint.colorFilter = filter }
        @Deprecated("Deprecated in Java") override fun getOpacity() = android.graphics.PixelFormat.TRANSLUCENT
    }

    /**
     * Radio and check box marks drawn from the theme's control colors. The platform's own marks take their color from theme
     * attributes that a runtime color cannot replace, so a theme with control colors draws its own; null (Default) keeps the platform's.
     */
    fun checkMark(c: Context, t: Theme, multi: Boolean): Drawable? {
        val on = t.colors.switchThumbOn ?: return null
        val off = t.colors.switchThumbOff ?: on
        val size = dp(c, 20f).toInt()
        val stroke = dp(c, 2f).toInt()
        fun box(fill: Int, line: Int) = GradientDrawable().apply {
            if (multi) { shape = GradientDrawable.RECTANGLE; cornerRadius = dp(c, t.shapes.smallDp / 2f) } else shape = GradientDrawable.OVAL
            setSize(size, size); setColor(fill); setStroke(stroke, line)
        }
        val checked: Drawable = if (multi) android.graphics.drawable.LayerDrawable(arrayOf(box(on, on), Tick(t.colors.background, size))) else android.graphics.drawable.LayerDrawable(arrayOf(box(0, on), oval(on).apply { setSize(size, size) }))
            .also { it.setLayerSize(1, size / 2, size / 2); it.setLayerGravity(1, android.view.Gravity.CENTER) } // the ring keeps its size
        return android.graphics.drawable.StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_checked), checked)
            addState(intArrayOf(), box(0, off))
        }
    }

    fun tintSeek(s: SeekBar, t: Theme) {
        val on = t.colors.switchThumbOn
        s.thumbTintList = on?.let { ColorStateList.valueOf(it) }
        s.progressTintList = on?.let { ColorStateList.valueOf(it) }
        s.progressBackgroundTintList = t.colors.switchTrackOff?.let { ColorStateList.valueOf(it) }
    }

    fun styleField(e: EditText, t: Theme) {
        e.setTextColor(t.colors.textPrimary)
        e.setHintTextColor(t.colors.textSecondary)
        e.typeface = typeface(e.context, t.type.body)
        // Only the platform's underline takes the control color; a field with its own filled shape (the settings search) keeps
        // its fill (the tint turned the test theme's search field orange under brown text).
        e.backgroundTintList = if (e.background is GradientDrawable) null else t.colors.switchThumbOn?.let { ColorStateList.valueOf(it) }
    }

    /** A plain filled button (platform look unless the theme gives [Palette.buttonFill]). */
    fun styleButton(b: Button, t: Theme) {
        // A theme without a button fill (Default) keeps the platform's whole button look, text included (T7: the reorder
        // screen's "Done" had changed color and font).
        if (b.getTag(TAG_PLATFORM_TEXT) == null) b.setTag(TAG_PLATFORM_TEXT, Pair(b.textColors, b.typeface))
        if (t.colors.buttonFill == null) {
            @Suppress("UNCHECKED_CAST") val keep = b.getTag(TAG_PLATFORM_TEXT) as Pair<android.content.res.ColorStateList, Typeface?>
            b.setTextColor(keep.first); b.typeface = keep.second
        } else { b.setTextColor(t.colors.textPrimary); b.typeface = typeface(b.context, t.type.medium) }
        // The platform's own background is remembered the first time; a fill tints a copy of it (the view-level tint would
        // also wipe the drawable's own colors), no fill brings the platform look back.
        if (b.getTag(TAG_PLATFORM_BG) == null) b.setTag(TAG_PLATFORM_BG, b.background?.constantState ?: return)
        val d = (b.getTag(TAG_PLATFORM_BG) as android.graphics.drawable.Drawable.ConstantState).newDrawable(b.resources).mutate()
        t.colors.buttonFill?.let { d.setTint(it) }
        b.background = d
    }

    /** Applies the theme's body font to a text view (keeps its own size and style choices otherwise). */
    fun body(v: TextView, t: Theme) { v.typeface = typeface(v.context, t.type.body) }

    /**
     * The launcher's own dialogs (settings dialogs, Home's dialogs) are platform AlertDialogs styled after [AlertDialog.show]:
     * the window gets the theme's sheet with its corner radius (and blur where the theme asks and the device can), titles,
     * messages and list rows the theme's text colors and font, buttons the accent. Call it right after show().
     */
    fun style(d: AlertDialog, t: Theme = ThemeManager.current) {
        val w = d.window ?: return
        val c = d.context
        // Dialog windows came up left-to-right under the platform's "Force RTL" option while the screen behind them mirrored:
        // give the window the direction the app's configuration has.
        // (the activity's own window is synced from the locale, see syncLayoutDirection)
        var base = c
        while (base is android.content.ContextWrapper && base !is Activity) base = base.baseContext
        val dir = (base as? Activity)?.window?.decorView?.layoutDirection
        // The window's root sets the configuration's direction on its first pass, after show(): apply ours right after that.
        if (dir != null) w.decorView.post { w.decorView.layoutDirection = dir }
        val blur = t.effects.blurDp > 0f && Build.VERSION.SDK_INT >= 31 &&
            (c.getSystemService(WindowManager::class.java)?.isCrossWindowBlurEnabled == true)
        val bg = if (t.effects.translucent && blur) t.colors.sheet else t.colors.sheetSolid
        w.setBackgroundDrawable(android.graphics.drawable.InsetDrawable(HomeKit.surface(c, t, bg, dp(c, t.shapes.sheetDp)), dp(c, 16f).toInt()))
        val host = base as? Activity
        val own = !t.dark && host != null // a panel of its own dims and blurs, see DialogScrim
        if (blur && !own && Build.VERSION.SDK_INT >= 31) {
            w.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
            w.attributes = w.attributes.apply { blurBehindRadius = dp(c, t.effects.blurDp).toInt() }
        } else if (w.attributes.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND != 0) w.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND) // the theme changed while it was open
        // Themes without shadows (Night, Pure black, Paper) take the platform dialog's own shadow away too.
        if (t.effects.elevationDp == 0f) w.setElevation(0f)
        SurfaceKit.bars(w, t)
        if (own) DialogScrim.show(d, host!!, ((t.colors.scrimSheet ushr 24) and 0xFF) / 255f, if (blur) dp(c, t.effects.blurDp).toInt() else 0, t.colors.sheetSolid)
        else { DialogScrim.drop(d); w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND); w.setDimAmount(((t.colors.scrimSheet ushr 24) and 0xFF) / 255f) }
        recolor(w.decorView, t)
        for (which in intArrayOf(AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE, AlertDialog.BUTTON_NEUTRAL)) {
            d.getButton(which)?.let { b -> b.setTextColor(t.colors.accent); b.typeface = typeface(c, t.type.medium); b.background = ripple(t.colors.ripple, dp(c, t.shapes.buttonDp)) }
        }
        // List rows of setItems/setSingleChoiceItems are created as the list lays out: recolor them as they appear.
        d.listView?.let { lv ->
            lv.setOnHierarchyChangeListener(object : ViewGroup.OnHierarchyChangeListener {
                override fun onChildViewAdded(parent: View, child: View) = recolor(child, t)
                override fun onChildViewRemoved(parent: View, child: View) {}
            })
            lv.selector = ripple(t.colors.ripple)
        }
    }

    /** Text colors and fonts of a view tree (dialog contents built by the platform). Buttons are left to [style]. */
    fun recolor(v: View, t: Theme) {
        when (v) {
            is Button -> Unit
            is CheckedTextView -> {
                v.setTextColor(t.colors.textPrimary); v.typeface = typeface(v.context, t.type.body)
                // The platform's list rows keep their mark as a compound drawable at the start (or as the check mark): replace it.
                checkMark(v.context, t, multi = (v.parent as? android.widget.ListView)?.choiceMode == android.widget.ListView.CHOICE_MODE_MULTIPLE)?.let { m ->
                    val rel = v.compoundDrawablesRelative
                    if (rel[0] != null || rel[2] != null) v.setCompoundDrawablesRelativeWithIntrinsicBounds(if (rel[0] != null) m else null, null, if (rel[2] != null) m else null, null)
                    else v.checkMarkDrawable = m
                }
            }
            is CompoundButton -> tintCompound(v, t)
            is EditText -> styleField(v, t)
            is TextView -> { if (v.id == android.R.id.message) v.textAlignment = View.TEXT_ALIGNMENT_VIEW_START // under its title, also in right-to-left (QA r23 visual 2)
                v.setTextColor(if (v.tag == LINK_TAG) t.colors.link else if (v.id == android.R.id.message) t.colors.textSecondary else t.colors.textPrimary); v.typeface = typeface(v.context, t.type.body) }
            is SeekBar -> tintSeek(v, t)
            is ViewGroup -> for (i in 0 until v.childCount) recolor(v.getChildAt(i), t)
        }
    }

    /** Shows [b]'s dialog styled with the current theme. */
    fun show(b: AlertDialog.Builder): AlertDialog = b.show().also { style(it) }

    /** Opaque screens (settings, picker): window background and bar icon colors for the theme's light or dark variant. */
    fun applyWindow(a: Activity, t: Theme) {
        a.window.setBackgroundDrawable(ColorDrawable(t.colors.background))
        if (Build.VERSION.SDK_INT >= 29) a.window.isNavigationBarContrastEnforced = false // the page's own color goes on under the bar (QA r25 p3)
        val ctl = WindowCompat.getInsetsController(a.window, a.window.decorView)
        ctl.isAppearanceLightStatusBars = !t.dark
        ctl.isAppearanceLightNavigationBars = !t.dark
    }

    private val TAG_PLATFORM_BG = dev.cleanroom.launcher.R.id.theme_platform_tint
    private val TAG_PLATFORM_TEXT = dev.cleanroom.launcher.R.id.theme_platform_text
    /** Views tagged with this are links: [recolor] gives them the theme's link color instead of the text color. */
    const val LINK_TAG = "theme-link"

    /** A mask color for ripples: only its alpha matters (the ripple's own color is the theme's). */
    private const val OPAQUE_MASK = -1
}

/** Shorthand for drawable code: the current theme. */
val theme: Theme get() = ThemeManager.current

/** Convenience for views: background drawable from the theme, typed as [Drawable]. */
fun Theme.sheetBackground(c: Context, topOnly: Boolean = true, unblurred: Boolean = false): Drawable {
    val r = ThemeKit.dp(c, shapes.sheetDp)
    val col = if (unblurred) ThemeKit.sheetColorUnblurred(this) else ThemeKit.sheetColor(this)
    return HomeKit.surface(c, this, col, r, topOnly) // task 008: with the theme's edge (none in Default)
}

/** Task 012 F, 014 A2: the agenda sheet's background: black in Default's dark variant (no gray veil), white in its light one, the theme's own sheet otherwise. */
fun Theme.agendaBackground(c: Context): Drawable =
    if (id == Themes.DEFAULT_ID) ThemeKit.topRounded(if (dark) android.graphics.Color.BLACK else android.graphics.Color.WHITE, ThemeKit.dp(c, shapes.sheetDp)) else sheetBackground(c)
