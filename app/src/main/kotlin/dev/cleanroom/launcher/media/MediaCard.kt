package dev.cleanroom.launcher.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Outline
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.theme.Theme
import dev.cleanroom.launcher.theme.ThemeKit
import dev.cleanroom.launcher.theme.ThemeManager
import dev.cleanroom.launcher.ui.dp
import dev.cleanroom.launcher.ui.dpi
import dev.cleanroom.launcher.ui.sdp
import dev.cleanroom.launcher.ui.sdpi
import dev.cleanroom.launcher.ui.ssp

/** What the card shows. Track data lives in memory only (task 006 B3). */
class MediaInfo(
    val title: String,
    val artist: String?,
    val art: Bitmap?,
    val playing: Boolean,
    val canPrev: Boolean,
    val canNext: Boolean,
    val appLabel: String,
)

/**
 * Task 006 B1: the slim media element. One card row about 1.6 favorite rows tall (scaled with the size setting): artwork
 * (when there is one), title, artist (when there is one), then previous, play/pause and next as 48 dp targets.
 * The card follows the layout direction; the transport group keeps the usual media order (previous, play, next, left to
 * right, icons not mirrored) in both directions.
 */
class MediaCard(context: Context) : LinearLayout(context) {
    var onControl: ((Control) -> Unit)? = null
    var onOpen: (() -> Unit)? = null

    enum class Control { PREV, PLAY_PAUSE, NEXT }

    private var radiusDp = ThemeManager.current.shapes.artDp
    private val pad = context.sdpi(10f)
    /**
     * QA r19 p3: at the two largest size steps one row leaves the title about a fifth of the card's width, so the card has
     * two rows there: artwork and texts across the full width, the controls below at the end side. About 1.9 favorite rows
     * tall at those steps (09 §1: at most about two).
     *
     * QA r28 p1: a narrow screen (a large display size) leaves them as little room in one row, at every size step, so the card
     * takes two rows there too. The artist then stays under the title at every step, and the controls have the lower row to
     * themselves.
     * Display size changes recreate Home, so the card is built again.
     */
    private val narrow = context.resources.configuration.screenWidthDp < ONE_ROW_WIDTH_DP
    /** At the large steps on a wider screen the artist sits beside the controls, so the title can have two lines. */
    private val artistWithControls = !narrow && dev.cleanroom.launcher.ui.UiScale.factor >= TWO_ROW_FROM
    private val twoRow = stacked(context.resources.configuration.screenWidthDp, dev.cleanroom.launcher.ui.UiScale.factor)
    /** On a narrow screen the artwork stops growing at 48 dp, which holds both lines of text at the largest step. */
    private val artSize = when { narrow -> minOf(context.sdpi(40f), context.dpi(48f)); twoRow -> context.sdpi(40f); else -> context.sdpi(70f) - 2 * pad }
    private val cardH = if (twoRow) pad + artSize + context.dpi(48f) + pad / 2 else context.sdpi(70f)
    private val art = ImageView(context).apply {
        scaleType = ImageView.ScaleType.CENTER_CROP
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, o: Outline) = o.setRoundRect(0, 0, v.width, v.height, context.sdp(radiusDp)) // theme-ok: radius is the theme's artDp
        }
        clipToOutline = true
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }
    private val title = TextView(context).apply {
        setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, context.ssp(14f))
        maxLines = 1; ellipsize = TextUtils.TruncateAt.END; textAlignment = TEXT_ALIGNMENT_VIEW_START
        includeFontPadding = false
    }
    private val titlePx = title.textSize
    private val artist = TextView(context).apply {
        setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, context.ssp(13f))
        maxLines = 1; ellipsize = TextUtils.TruncateAt.END; textAlignment = TEXT_ALIGNMENT_VIEW_START
    }
    private val texts = LinearLayout(context).apply { orientation = VERTICAL; gravity = Gravity.CENTER_VERTICAL }
    private val prev = button(R.drawable.ic_media_prev, R.string.media_prev) { onControl?.invoke(Control.PREV) }
    private val play = button(R.drawable.ic_media_play, R.string.media_play) { onControl?.invoke(Control.PLAY_PAUSE) }
    private val next = button(R.drawable.ic_media_next, R.string.media_next) { onControl?.invoke(Control.NEXT) }
    private val content = LinearLayout(context) // art + texts, cross-faded on a track change

    val cardHeight get() = cardH
    private var lastArt: Bitmap? = null
    private var lastKey: String? = null

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        isClickable = true
        isFocusable = true
        applyPad()
        setOnClickListener { onOpen?.invoke() }
        content.orientation = HORIZONTAL
        content.gravity = Gravity.CENTER_VERTICAL
        content.addView(art, LayoutParams(artSize, artSize).apply { marginEnd = if (narrow) context.dpi(8f) else pad })
        texts.addView(title, LayoutParams(-1, -2))
        // QA r20 p1 O1: in the two-row card the artist sits on the controls row, so the title has two lines beside the artwork.
        if (!artistWithControls) texts.addView(artist, LayoutParams(-1, -2))
        content.addView(texts, LayoutParams(0, -2, 1f))
        // Transport: fixed left-to-right order, as on every media control.
        val group = LinearLayout(context).apply { orientation = HORIZONTAL; layoutDirection = LAYOUT_DIRECTION_LTR; gravity = Gravity.CENTER_VERTICAL }
        val b = btnSize()
        group.addView(prev, LayoutParams(b, b)); group.addView(play, LayoutParams(b, b)); group.addView(next, LayoutParams(b, b))
        if (twoRow) {
            orientation = VERTICAL
            gravity = Gravity.NO_GRAVITY
            addView(content, LayoutParams(-1, artSize))
            val lower = LinearLayout(context).apply { orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            lower.addView(if (artistWithControls) artist else View(context), LayoutParams(0, -2, 1f))
            lower.addView(group, LayoutParams(-2, b))
            addView(lower, LayoutParams(-1, b))
        } else {
            addView(content, LayoutParams(0, -2, 1f))
            addView(group, LayoutParams(-2, -1))
        }
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        applyTheme(ThemeManager.current)
    }

    /** Task 007 B: the card, its texts, artwork corners and buttons follow the theme (live). */
    fun applyTheme(t: Theme) {
        radiusDp = t.shapes.artDp
        background = dev.cleanroom.launcher.theme.HomeKit.surface(context, t, t.colors.card, context.dp(t.shapes.mediaDp) * (cardH / context.dp(70f)).coerceAtMost(1.3f))
        elevation = t.effects.elevationDp / 2f
        foreground = ThemeKit.ripple(t.colors.ripple, dp(t.shapes.mediaDp))
        title.setTextColor(t.colors.textPrimary); title.typeface = ThemeKit.typeface(context, t.type.bold)
        artist.setTextColor(t.colors.textSecondary); artist.typeface = ThemeKit.typeface(context, t.type.body)
        for (b in listOf(prev, play, next)) { b.background = ThemeKit.rippleOval(t.colors.rippleStrong); ThemeKit.tintIcon(b, t.colors.textPrimary) }
        art.invalidateOutline()
    }

    private var clearL = 0
    private var clearR = 0
    /** QA r15 part 2: the card lines up with the favorite rows; the strip's touch area inside it stays free of the controls. */
    fun setStripClear(left: Int, right: Int) { if (left != clearL || right != clearR) { clearL = left; clearR = right; applyPad() } }
    private fun applyPad() {
        val rtl = layoutDirection == LAYOUT_DIRECTION_RTL
        val top = if (twoRow) pad else 0
        val bottom = if (twoRow) pad / 2 else 0
        setPadding((if (rtl) 0 else pad) + clearL, top, (if (rtl) pad else 0) + clearR, bottom)
    }
    override fun onRtlPropertiesChanged(layoutDirection: Int) { super.onRtlPropertiesChanged(layoutDirection); applyPad() }

    /**
     * QA r19 p3: a title too long for one line takes a second line when the two lines and the artist fit the card's height
     * (the card itself keeps its height). The choice depends only on the text, the width and the size, so it is stable.
     */
    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        if (title.textSize != titlePx) title.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, titlePx)
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        val w = title.measuredWidth - title.compoundPaddingLeft - title.compoundPaddingRight
        val text = title.text ?: ""
        if (w <= 0 || text.isEmpty()) { if (title.maxLines != 1) { title.maxLines = 1; super.onMeasure(widthMeasureSpec, heightMeasureSpec) }; return }
        val one = title.paint.measureText(text, 0, text.length) <= w
        // QA r20 p1 O2: from the font, not from the measured height. After a two-line title the artist had been measured in the
        // little room left, so the same track got one or two lines depending on the track before it.
        val fm = artist.paint.fontMetricsInt
        val artistH = if (artist.visibility == VISIBLE && !artistWithControls) fm.descent - fm.ascent else 0
        val fits2 = 2 * title.lineHeight + artistH <= (if (twoRow) artSize else cardH - context.sdpi(8f))
        val want = if (!one && fits2) 2 else 1
        // Under a two-line title the artist gives up its font padding, so both fit; the one-line look is unchanged.
        val padded = want == 1 || artistWithControls
        if (title.maxLines != want || artist.includeFontPadding != padded) {
            title.maxLines = want; artist.includeFontPadding = padded
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
        }
        // QA r22 p2: a title that two lines cut only because of the size step is drawn smaller, down to the smallest step's size;
        // longer ones are cut at the full size. So is the one line of a narrow card (QA r28 p1).
        if ((want == 2 || narrow) && cut()) {
            var px = titlePx
            val min = titlePx * dev.cleanroom.launcher.ui.UiScale.STEPS[0] / dev.cleanroom.launcher.ui.UiScale.factor
            while (cut() && px > min) {
                px = maxOf(min, px * 0.95f)
                title.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, px); super.onMeasure(widthMeasureSpec, heightMeasureSpec)
            }
            if (cut()) { title.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, titlePx); super.onMeasure(widthMeasureSpec, heightMeasureSpec) }
        }
    }

    private fun cut() = title.layout?.let { l -> l.lineCount > 0 && l.getEllipsisCount(l.lineCount - 1) > 0 } ?: false

    private fun btnSize() = dpi(48f) // the touch minimum; larger steps keep the room for the title

    private fun button(icon: Int, desc: Int, click: () -> Unit) = ImageButton(context).apply {
        setImageResource(icon)
        val ip = minOf(context.sdpi(10f), context.dpi(12f)) // the 48 dp target keeps a readable symbol at the large steps
        setPadding(ip, ip, ip, ip)
        scaleType = ImageView.ScaleType.FIT_CENTER
        contentDescription = context.getString(desc)
        setOnClickListener { click() }
    }

    /** [animate]: a track change cross-fades the content (never when animations are off; [fade] is that decision). */
    fun bind(i: MediaInfo, fade: Boolean) {
        val key = i.title + "\u0000" + (i.artist ?: "")
        val sameTrack = lastKey == key
        // Players report a track more than once, each time with a new copy of the same artwork: it is swapped in place. Artwork that appears or goes away does fade.
        val changed = lastKey != null && !(sameTrack && (lastArt == null) == (i.art == null))
        lastKey = key
        if (sameTrack && fadeAnim != null && fade) { applyTrack(i); applyControls(i); return } // the running fade goes on (artwork that came late joins it)
        val before = if (changed && fade) snapshot() else null
        endFade()
        applyTrack(i); applyControls(i)
        if (before != null) startFade(before)
    }

    // QA r20 p1 O4: a track change is a true cross-fade. A picture of the old track fades out over the new one fading in, so
    // the card is never empty in between. The picture lives only for the fade.
    private var leaving: Bitmap? = null
    private var newAlpha = 1f
    private var fadeAnim: android.animation.ValueAnimator? = null
    private val leavingPaint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)

    private fun startFade(old: Bitmap) {
        leaving = old
        setNewAlpha(0f)
        fadeAnim = android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
            duration = dev.cleanroom.launcher.ui.Motion.FAST
            addUpdateListener { setNewAlpha(it.animatedValue as Float) }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) { if (fadeAnim === animation) endFade() }
            })
            start()
        }
    }

    private fun setNewAlpha(a: Float) {
        newAlpha = a; content.alpha = a
        if (artistWithControls) artist.alpha = a // otherwise the artist is part of [content]
        invalidate()
    }

    private fun endFade() {
        val a = fadeAnim; fadeAnim = null; a?.cancel()
        leaving = null
        if (newAlpha < 1f) setNewAlpha(1f)
    }

    /** The track's texts and artwork as shown now (without the card and its controls); null when it cannot be drawn. */
    private fun snapshot(): Bitmap? {
        if (width <= 0 || height <= 0 || !isShown) return null
        return try {
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { b ->
                val c = android.graphics.Canvas(b)
                for (v in listOf(art, title, artist)) {
                    if (v.visibility != VISIBLE || v.width <= 0) continue
                    val r = android.graphics.Rect(0, 0, v.width, v.height)
                    offsetDescendantRectToMyCoords(v, r)
                    c.save(); c.translate(r.left.toFloat(), r.top.toFloat())
                    if (v === art) c.clipPath(android.graphics.Path().apply { // a software canvas ignores the view's rounded outline
                        val rad = context.sdp(radiusDp)
                        addRoundRect(0f, 0f, v.width.toFloat(), v.height.toFloat(), rad, rad, android.graphics.Path.Direction.CW) // theme-ok: radius is the theme's artDp
                    })
                    v.draw(c); c.restore()
                }
            }
        } catch (e: Exception) { null } // for example artwork a software canvas cannot draw: the new track shows at once
    }

    override fun dispatchDraw(canvas: android.graphics.Canvas) {
        super.dispatchDraw(canvas)
        leaving?.let { leavingPaint.alpha = ((1f - newAlpha) * 255).toInt(); canvas.drawBitmap(it, 0f, 0f, leavingPaint) }
    }

    private fun applyTrack(i: MediaInfo) {
        if (title.text?.toString() != i.title) {
            title.text = i.title
            // QA r21 p4: a TextView whose new text is as tall as the old one asks for no layout, so after a one-line title a long one
            // stayed on one line: the choice in [onMeasure] was not made again. The new title is always measured.
            title.requestLayout()
        }
        artist.text = i.artist ?: ""
        artist.visibility = if (i.artist.isNullOrEmpty()) GONE else VISIBLE
        if (lastArt !== i.art || art.drawable == null && i.art != null) art.setImageBitmap(i.art)
        lastArt = i.art
        art.visibility = if (i.art != null) VISIBLE else GONE // no artwork: no image slot, the text starts at the edge
        // The card has no padding of its own at the end side (the buttons bring theirs): on a narrow screen the texts run up to there.
        content.setPaddingRelative(0, 0, if (narrow) pad else 0, 0)
    }

    private fun applyControls(i: MediaInfo) {
        prev.visibility = if (i.canPrev) VISIBLE else GONE
        next.visibility = if (i.canNext) VISIBLE else GONE
        play.setImageResource(if (i.playing) R.drawable.ic_media_pause else R.drawable.ic_media_play)
        play.contentDescription = context.getString(if (i.playing) R.string.media_pause else R.string.media_play)
        val t = i.title
        contentDescription = when {
            i.artist.isNullOrEmpty() -> context.getString(if (i.playing) R.string.media_description_no_artist else R.string.media_description_paused_no_artist, t, i.appLabel)
            else -> context.getString(if (i.playing) R.string.media_description else R.string.media_description_paused, t, i.artist, i.appLabel)
        }
    }

    /** Drops everything of the track (texts, artwork, description) so nothing stale stays for accessibility services. */
    fun clearContent() {
        endFade(); resetTrackMemory(); title.text = ""; artist.text = ""; contentDescription = null
        play.contentDescription = null
    }

    companion object {
        /** From this size factor (step 3, 1.30) the card uses two rows. */
        private const val TWO_ROW_FROM = 1.3f
        /**
         * Below this screen width it does at every step: beside artwork and three 48 dp controls, one row has about the width
         * less 315 dp for the texts, which is under 85 dp there.
         */
        private const val ONE_ROW_WIDTH_DP = 400

        internal fun stacked(screenWidthDp: Int, factor: Float) = factor >= TWO_ROW_FROM || screenWidthDp < ONE_ROW_WIDTH_DP
    }

    fun resetTrackMemory() { lastKey = null; lastArt = null; art.setImageDrawable(null) }
}
