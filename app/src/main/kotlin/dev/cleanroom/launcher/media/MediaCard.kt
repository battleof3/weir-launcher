package dev.cleanroom.launcher.media

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.text.TextUtils
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.ImageView
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.theme.Theme
import dev.cleanroom.launcher.theme.ThemeKit
import dev.cleanroom.launcher.text.WordBreaks
import dev.cleanroom.launcher.theme.ThemeManager
import dev.cleanroom.launcher.ui.HomeTextView
import dev.cleanroom.launcher.ui.HorizontalSwipe
import dev.cleanroom.launcher.ui.Motion
import dev.cleanroom.launcher.ui.Shade
import dev.cleanroom.launcher.ui.SwipeSign
import dev.cleanroom.launcher.ui.UiScale
import dev.cleanroom.launcher.ui.dp
import dev.cleanroom.launcher.ui.dpi
import dev.cleanroom.launcher.ui.ssp

/** What the controls show. Track data lives in memory only (task 006 B3). [art] has the size it is shown at already. */
class MediaInfo(
    val title: String,
    val artist: String?,
    val art: Bitmap?,
    val playing: Boolean,
    val appLabel: String,
)

/** What the three buttons show, and what each does; null: dimmed. */
class MediaControls(val back: Offer, val forward: Offer, val playing: Boolean, val send: (MediaCard.Control) -> Unit)

/**
 * Task 019: the media controls on Home. They have no background: picture, texts and symbols stand on what is behind Home, with the
 * theme's shadow or halo under them. The view is exactly the controls' area, from the picture's start to the buttons' end; [plan]
 * says where everything stands. Picture, texts and the button row mirror with the layout; inside the row the order stays previous,
 * play, next from left to right.
 */
class MediaCard(context: Context) : ViewGroup(context) {
    var onOpen: (() -> Unit)? = null
    /** Task 026 D1: a swipe has decided to dismiss (or the screen reader's action); [onGone]: the controls have left. */
    var onDismiss: (() -> Unit)? = null
    var onGone: (() -> Unit)? = null
    /** Whether dismissing also pauses, for the action's name. */
    var pausesToo: () -> Boolean = { false }

    /** From the commit until [settle]: the controls are leaving or gone, and take no touch. */
    private var leavingNow = false
    private val sign = SwipeSign(this)
    private val swipe = HorizontalSwipe(this, enabled = { !leavingNow && isShown }, dismissable = { true }, onDismiss = { onGone?.invoke() },
        onStart = { letGo() }, onProgress = { dx, committed -> sign.move(dx, committed); free(dx != 0f) }, onCommit = { leavingNow = true; onDismiss?.invoke() })

    enum class Control { PREV, JUMP_BACK, PLAY, PAUSE, JUMP_FORWARD, NEXT }

    private var radius = 0f
    private val art = ImageView(context).apply {
        scaleType = ImageView.ScaleType.FIT_XY
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, o: Outline) = o.setRoundRect(0, 0, v.width, v.height, radius) // theme-ok: the theme's artDp, 8 dp at most
        }
        clipToOutline = true
        visibility = GONE
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    private fun text(sp: Float) = HomeTextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_PX, context.ssp(sp))
        maxLines = 1; ellipsize = TextUtils.TruncateAt.END; textAlignment = TEXT_ALIGNMENT_VIEW_START; includeFontPadding = false
    }
    private val title = text(TITLE_SP).apply { breakStrategy = android.graphics.text.LineBreaker.BREAK_STRATEGY_SIMPLE; hyphenationFrequency = android.text.Layout.HYPHENATION_FREQUENCY_NONE }
    private val artist = text(ARTIST_SP)
    private val k = UiScale.factor / UiScale.forStep(UiScale.DEFAULT_STEP)
    private val prev = SymbolButton(context, context.dp(MediaPlan.SIDE) * k)
    private val play = SymbolButton(context, context.dp(MediaPlan.PLAY) * k)
    private val next = SymbolButton(context, context.dp(MediaPlan.SIDE) * k)
    /** The symbols' colors and the texts by name, for the contrast helper of debug builds. */
    internal val symbols get() = listOf(prev, play, next).map { b -> b.face.symbol.name.lowercase().replace('_', ' ') + (if (b.dim) ", dimmed" else "") to b.ink }
    internal val texts get() = listOf("title" to title.text.toString(), "artist" to artist.text.toString())

    /** Set by [HomeMedia] before the view is laid out, and when the layout around it changes. */
    var plan: MediaPlan? = null
        set(v) { if (field !== v) { field = v; requestLayout() } }

    private var lastArt: Bitmap? = null
    private var lastKey: String? = null

    init {
        clipChildren = false; clipToPadding = false
        isClickable = true; isFocusable = true; defaultFocusHighlightEnabled = false
        setOnClickListener { onOpen?.invoke() }
        for (v in listOf(art, title, artist, prev, play, next)) addView(v)
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        applyTheme(ThemeManager.current)
    }

    /** Height of a line of the title and of the artist in the theme's fonts and the system's text size. */
    fun lines(): Pair<Int, Int> = height(title) to height(artist)
    private fun height(v: HomeTextView) = v.paint.fontMetricsInt.let { it.descent - it.ascent }

    /** 019 A1: the colors and the shadow of text over the wallpaper, live. A theme's row panel doesn't reach here, so its text colors don't either. */
    fun applyTheme(t: Theme) {
        val c = t.colors
        radius = context.dp(minOf(t.shapes.artDp, 8f))
        val halo = context.dp(if (t.look.haloDp > 0f) t.look.haloDp else 5f); val down = context.dp(1f)
        // As a favorite's label has it: a wide halo and a dense one, drawn twice.
        val dense = Shade(halo, down, c.homeShadowLabel)
        val main = listOf(Shade(context.dp(10f), down, c.homeShadow), dense, dense)
        val panels = t.look.plate != null || t.look.materials?.let { it.row != null || it.leather != null } == true
        title.setTextColor(c.homeText); title.typeface = ThemeKit.typeface(context, t.type.bold)
        // The title's letters are smaller than a label's, so the same shadow adds up to less around them: once more, to read at least as well (019 T2).
        // The dark themes with panels have the lightest veil: once more there, and two more rims for the artist.
        val more = t.dark && panels
        title.shade(main + dense + if (more) listOf(dense) else emptyList())
        artist.setTextColor(if (panels) c.homeTextSecondary else c.homePreview); artist.typeface = ThemeKit.typeface(context, t.type.body)
        val soft = listOf(Shade(context.dp(6f), down, c.homeShadow), Shade(context.dp(3f), down, c.homeShadow))
        // Fainter light letters need more than a preview line has, to reach 4.5:1 over a busy wallpaper (019 T2): a dense rim close to
        // the letters on a soft halo. A wide dense shadow reads as a dark label behind the line.
        val rim = Shade(context.dp(2.5f), down / 2, c.homeShadowLabel)
        artist.shade(if (t.dark && t.look.cover == null) listOf(Shade(halo, down, c.homeShadow)) + List(if (more) 9 else 7) { rim } else if (t.look.cover == null) soft + soft.last() else soft)
        // Paper's ink dots would take the artist below its 7:1: plain paper lies under the letters and just around them (019 T2).
        artist.outline = if (t.look.coverDot == 0) 0f else context.dp(2f)
        artist.outlineColor = t.look.cover ?: 0
        for (b in listOf(prev, play, next)) { b.style(c.homeText, main); b.background = ThemeKit.rippleOval(c.rippleStrong) }
        // Pressed or focused, the whole area shows it, a little beside the picture and the buttons (above and below the area has room).
        // The inset gives the mark the wider bounds itself: it draws nothing beyond them.
        val out = context.dpi(6f)
        val round = radius + out
        val solid = android.graphics.drawable.GradientDrawable().apply { cornerRadius = round; setColor(-1) } // theme-ok: follows the picture's corners
        foreground = android.graphics.drawable.InsetDrawable(ThemeKit.feedback(c.ripple, solid) { box, w, h -> box.set(0f, 0f, w, h); round }, -out, 0, -out, 0)
        art.invalidateOutline()
        requestLayout()
    }

    // ------------------------------------------------------------------ swiping away (026 D1)

    /** The gesture is a swipe from here on: a button or the area under the finger is no longer pressed and gets no tap. */
    private fun letGo() {
        val now = android.os.SystemClock.uptimeMillis()
        val cancel = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, 0f, 0f, 0)
        super.dispatchTouchEvent(cancel)
        cancel.recycle()
        jumpDrawablesToCurrentState() // the mark of the press doesn't fade out along the way
    }

    /** While they move, the controls are drawn beyond their slot too, on below the strip and the dot button. */
    private fun free(moving: Boolean) {
        val layer = parent?.parent as? ViewGroup ?: return
        if (layer.clipChildren == moving) layer.clipChildren = !moving
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean =
        leavingNow || swipe.handle(ev) || super.dispatchTouchEvent(ev)

    /** Back in place, for the next track or player. */
    fun settle() { leavingNow = false; swipe.reset() }

    override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info)
        info.isDismissable = true
        info.addAction(AccessibilityNodeInfo.AccessibilityAction(AccessibilityNodeInfo.ACTION_DISMISS,
            context.getString(if (pausesToo()) R.string.media_dismiss_pause else R.string.media_dismiss)))
    }

    override fun performAccessibilityAction(action: Int, arguments: android.os.Bundle?): Boolean {
        if (action != AccessibilityNodeInfo.ACTION_DISMISS) return super.performAccessibilityAction(action, arguments)
        if (leavingNow) return false
        leavingNow = true; onDismiss?.invoke(); onGone?.invoke()
        return true
    }

    // ------------------------------------------------------------------ layout

    private fun exactly(v: Int) = MeasureSpec.makeMeasureSpec(v, MeasureSpec.EXACTLY)
    private fun picture(p: MediaPlan) = lastArt?.let { p.picture(it.width, it.height) } ?: (0 to 0)

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val p = plan
        if (p == null) { setMeasuredDimension(0, 0); return }
        setMeasuredDimension(p.width, p.height)
        val (pw, ph) = picture(p)
        art.measure(exactly(pw), exactly(ph))
        val room = exactly((p.width - if (pw > 0) pw + p.textGap else 0).coerceAtLeast(0))
        val any = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        artist.measure(room, any)
        // A4: a second line for a long title where the height allows it. Letters of another script may need higher lines, so it is measured.
        val left = p.textH - if (artist.visibility == VISIBLE) artist.measuredHeight else 0
        title.maxLines = 2; title.measure(room, any)
        // QA r32 O1: a word too long for the first line isn't broken: it ends with an ellipsis there, and the title with it.
        val cut = title.layout?.let { it.lineCount > 1 && WordBreaks.insideWord(title.text, it.getLineEnd(0)) } == true
        if (title.lineCount > 1 && (cut || title.measuredHeight > left)) { title.maxLines = 1; title.measure(room, any) }
        play.measure(exactly(p.playTarget), exactly(p.playTarget))
        for (b in listOf(prev, next)) b.measure(exactly(p.sideTarget), exactly(p.sideTarget))
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val p = plan ?: return
        val rtl = layoutDirection == LAYOUT_DIRECTION_RTL
        fun put(v: View, start: Int, top: Int) { val x = if (rtl) p.width - start - v.measuredWidth else start; v.layout(x, top, x + v.measuredWidth, top + v.measuredHeight) }
        // The buttons stand at the lower edge whatever plays; the texts right above them.
        val top = p.height - p.playTarget
        val row = if (rtl) 0 else p.width - p.rowW
        val side = top + (p.playTarget - p.sideTarget) / 2
        prev.layout(row, side, row + p.sideTarget, side + p.sideTarget)
        play.layout(row + p.playX, top, row + p.playX + p.playTarget, top + p.playTarget)
        next.layout(row + p.nextX, side, row + p.nextX + p.sideTarget, side + p.sideTarget)
        val x = if (art.measuredWidth > 0) art.measuredWidth + p.textGap else 0
        // Beside a picture that ends above the buttons the texts stand at its middle.
        val texts = title.measuredHeight + if (artist.visibility == VISIBLE) artist.measuredHeight else 0
        val up = if (p.above && art.measuredWidth > 0) maxOf(0, (p.textH - texts) / 2) else 0
        val artistTop = top - up - if (artist.visibility == VISIBLE) artist.measuredHeight else 0
        put(artist, x, artistTop)
        put(title, x, artistTop - title.measuredHeight)
        // Beside the middle of what is seen there: from the title's top to the symbols' lower end.
        val seen = p.height - ((p.playTarget - p.playSymbol) / 2).toInt()
        if (p.above) put(art, 0, ((p.textH - art.measuredHeight) / 2).coerceAtLeast(0))
        else put(art, 0, ((title.top + seen - art.measuredHeight) / 2).coerceIn(0, maxOf(0, p.height - art.measuredHeight)))
    }

    // ------------------------------------------------------------------ track changes

    /** [fade]: a track change cross-fades picture and texts, the old and the new each in its own place (never when animations are off). */
    fun bind(i: MediaInfo, fade: Boolean) {
        val key = i.title + "\u0000" + (i.artist ?: "")
        val sameTrack = lastKey == key
        // Players report a track more than once, each time with a new copy of the same artwork: it is swapped in place. Artwork that
        // appears, goes away or has another shape does fade.
        val sameArt = lastArt?.width == i.art?.width && lastArt?.height == i.art?.height
        val changed = lastKey != null && !(sameTrack && sameArt)
        lastKey = key
        if (sameTrack && fadeAnim != null && fade) { applyTrack(i); describe(i); return } // the running fade goes on (artwork that came late joins it)
        val before = if (changed && fade) snapshot() else null
        endFade()
        applyTrack(i); describe(i)
        if (before != null) startFade(before)
    }

    // QA r20 p1 O4: a picture of the old track fades out over the new one fading in, so nothing is empty in between. It lives only for the fade.
    private var leaving: Bitmap? = null
    private var newAlpha = 1f
    private var fadeAnim: ValueAnimator? = null
    private val leavingPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    /** Room around the picture of the old track for the shadows. */
    private val margin = context.dpi(16f)

    private fun startFade(old: Bitmap) {
        leaving = old
        setNewAlpha(0f)
        fadeAnim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = Motion.FAST
            addUpdateListener { setNewAlpha(it.animatedValue as Float) }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) { if (fadeAnim === animation) endFade() }
            })
            start()
        }
    }

    private fun setNewAlpha(a: Float) {
        newAlpha = a
        art.alpha = a; title.alpha = a; artist.alpha = a
        invalidate()
    }

    private fun endFade() {
        val a = fadeAnim; fadeAnim = null; a?.cancel()
        leaving = null
        if (newAlpha < 1f) setNewAlpha(1f)
    }

    /** The track's texts and artwork as shown now (without the controls); null when it cannot be drawn. */
    private fun snapshot(): Bitmap? {
        if (width <= 0 || height <= 0 || !isShown) return null
        return try {
            Bitmap.createBitmap(width + 2 * margin, height + 2 * margin, Bitmap.Config.ARGB_8888).also { b ->
                val c = Canvas(b)
                for (v in listOf(art, title, artist)) {
                    if (v.visibility != VISIBLE || v.width <= 0) continue
                    c.save(); c.translate((v.left + margin).toFloat(), (v.top + margin).toFloat())
                    if (v === art) c.clipPath(Path().apply { // a software canvas ignores the view's rounded outline
                        addRoundRect(0f, 0f, v.width.toFloat(), v.height.toFloat(), radius, radius, Path.Direction.CW) // theme-ok: radius is the theme's artDp
                    })
                    v.draw(c); c.restore()
                }
            }
        } catch (e: Exception) { null } // for example artwork a software canvas cannot draw: the new track shows at once
    }

    override fun dispatchDraw(canvas: Canvas) {
        leaving?.let { leavingPaint.alpha = ((1f - newAlpha) * 255).toInt(); canvas.drawBitmap(it, -margin.toFloat(), -margin.toFloat(), leavingPaint) }
        super.dispatchDraw(canvas)
        sign.draw(canvas, height.toFloat(), ThemeManager.current.colors, opens = false)
    }

    private fun applyTrack(i: MediaInfo) {
        if (title.text?.toString() != i.title) title.text = i.title
        artist.text = i.artist ?: ""
        artist.visibility = if (i.artist.isNullOrEmpty()) GONE else VISIBLE
        if (lastArt !== i.art) { art.setImageBitmap(i.art); lastArt = i.art }
        art.visibility = if (i.art != null) VISIBLE else GONE // no artwork, no place for it: the texts start at the edge
        requestLayout() // a text view asks for none when the new text is as tall as the old one (QA r21 p4)
    }

    /** The buttons, apart from the track: they follow the session also while a new track's picture is on its way. */
    fun controls(m: MediaControls, animate: Boolean) {
        fun face(symbol: Symbol, name: Int, c: Control?) = SymbolButton.Face(symbol, context.getString(name), c?.let { { m.send(it) } })
        prev.show(when (m.back) {
            Offer.SKIP -> face(Symbol.PREV, R.string.media_prev, Control.PREV)
            Offer.JUMP -> face(Symbol.JUMP_BACK, R.string.media_jump_back, Control.JUMP_BACK)
            Offer.NONE -> face(Symbol.PREV, R.string.media_prev, null)
        }, animate)
        next.show(when (m.forward) {
            Offer.SKIP -> face(Symbol.NEXT, R.string.media_next, Control.NEXT)
            Offer.JUMP -> face(Symbol.JUMP_FORWARD, R.string.media_jump_forward, Control.JUMP_FORWARD)
            Offer.NONE -> face(Symbol.NEXT, R.string.media_next, null)
        }, animate)
        play.show(if (m.playing) face(Symbol.PAUSE, R.string.media_pause, Control.PAUSE) else face(Symbol.PLAY, R.string.media_play, Control.PLAY), animate)
    }

    private fun describe(i: MediaInfo) {
        contentDescription = when {
            i.artist.isNullOrEmpty() -> context.getString(if (i.playing) R.string.media_description_no_artist else R.string.media_description_paused_no_artist, i.title, i.appLabel)
            else -> context.getString(if (i.playing) R.string.media_description else R.string.media_description_paused, i.title, i.artist, i.appLabel)
        }
    }

    /** Drops everything of the track (texts, artwork, description) so nothing stale stays for accessibility services. */
    fun clearContent() {
        endFade(); resetTrackMemory(); title.text = ""; artist.text = ""; contentDescription = null
    }

    fun resetTrackMemory() { lastKey = null; lastArt = null; art.setImageDrawable(null) }

    private companion object { const val TITLE_SP = 14f; const val ARTIST_SP = 13f }
}
