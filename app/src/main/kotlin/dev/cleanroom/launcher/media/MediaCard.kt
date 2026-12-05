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
 * Task 006 B1: the slim media element. One card row about 1.6 favourite rows tall (scaled with the size setting): artwork
 * (when there is one), title, artist (when there is one), then previous, play/pause and next as 48 dp targets.
 * The card follows the layout direction; the transport group keeps the usual media order (previous, play, next, left to
 * right, icons not mirrored) in both directions.
 */
class MediaCard(context: Context) : LinearLayout(context) {
    var onControl: ((Control) -> Unit)? = null
    var onOpen: (() -> Unit)? = null

    enum class Control { PREV, PLAY_PAUSE, NEXT }

    private var radiusDp = ThemeManager.current.shapes.artDp
    private val cardH = context.sdpi(70f)
    private val pad = context.sdpi(10f)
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
    }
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
        // QA r18: the artwork stops growing with the size step so the title and artist keep their room.
        val artSize = minOf(cardH - 2 * pad, context.dpi(if (cardH > context.dpi(80f)) 36f else 44f))
        content.orientation = HORIZONTAL
        content.gravity = Gravity.CENTER_VERTICAL
        content.addView(art, LayoutParams(artSize, artSize).apply { marginEnd = minOf(pad, context.dpi(8f)) })
        texts.addView(title, LayoutParams(-1, -2)); texts.addView(artist, LayoutParams(-1, -2))
        content.addView(texts, LayoutParams(0, -2, 1f))
        addView(content, LayoutParams(0, -2, 1f))
        // Transport: fixed left-to-right order, as on every media control.
        val group = LinearLayout(context).apply { orientation = HORIZONTAL; layoutDirection = LAYOUT_DIRECTION_LTR; gravity = Gravity.CENTER_VERTICAL }
        val b = btnSize()
        group.addView(prev, LayoutParams(b, b)); group.addView(play, LayoutParams(b, b)); group.addView(next, LayoutParams(b, b))
        addView(group, LayoutParams(-2, -1))
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        applyTheme(ThemeManager.current)
    }

    /** Task 007 B: the card, its texts, artwork corners and buttons follow the theme (live). */
    fun applyTheme(t: Theme) {
        radiusDp = t.shapes.artDp
        background = ThemeKit.rounded(t.colors.card, context.dp(t.shapes.mediaDp) * (cardH / context.dp(70f)).coerceAtMost(1.3f))
        elevation = t.effects.elevationDp / 2f
        foreground = ThemeKit.ripple(t.colors.ripple, dp(t.shapes.mediaDp))
        title.setTextColor(t.colors.textPrimary); title.typeface = ThemeKit.typeface(context, t.type.bold)
        artist.setTextColor(t.colors.textSecondary); artist.typeface = ThemeKit.typeface(context, t.type.body)
        for (b in listOf(prev, play, next)) { b.background = ThemeKit.rippleOval(t.colors.rippleStrong); ThemeKit.tintIcon(b, t.colors.textPrimary) }
        art.invalidateOutline()
    }

    private var clearL = 0
    private var clearR = 0
    /** QA r15 part 2: the card lines up with the favourite rows; the strip's touch area inside it stays free of the controls. */
    fun setStripClear(left: Int, right: Int) { if (left != clearL || right != clearR) { clearL = left; clearR = right; applyPad() } }
    private fun applyPad() {
        val rtl = layoutDirection == LAYOUT_DIRECTION_RTL
        setPadding((if (rtl) 0 else pad) + clearL, 0, (if (rtl) pad else 0) + clearR, 0)
    }
    override fun onRtlPropertiesChanged(layoutDirection: Int) { super.onRtlPropertiesChanged(layoutDirection); applyPad() }

    private fun btnSize() = dpi(48f) // the touch minimum; larger steps keep the room for the title

    private fun button(icon: Int, desc: Int, click: () -> Unit) = ImageButton(context).apply {
        setImageResource(icon)
        val ip = context.sdpi(10f)
        setPadding(ip, ip, ip, ip)
        scaleType = ImageView.ScaleType.FIT_CENTER
        contentDescription = context.getString(desc)
        setOnClickListener { click() }
    }

    /** [animate]: a track change cross-fades the content (never when animations are off; [fade] is that decision). */
    fun bind(i: MediaInfo, fade: Boolean) {
        val key = i.title + "\u0000" + (i.artist ?: "")
        val changed = lastKey != null && (lastKey != key || lastArt !== i.art)
        lastKey = key
        title.text = i.title
        artist.text = i.artist ?: ""
        artist.visibility = if (i.artist.isNullOrEmpty()) GONE else VISIBLE
        if (lastArt !== i.art || art.drawable == null && i.art != null) art.setImageBitmap(i.art)
        lastArt = i.art
        art.visibility = if (i.art != null) VISIBLE else GONE // no artwork: no image slot, the text starts at the edge
        content.setPaddingRelative(0, 0, 0, 0)
        prev.visibility = if (i.canPrev) VISIBLE else GONE
        next.visibility = if (i.canNext) VISIBLE else GONE
        play.setImageResource(if (i.playing) R.drawable.ic_media_pause else R.drawable.ic_media_play)
        play.contentDescription = context.getString(if (i.playing) R.string.media_pause else R.string.media_play)
        val t = i.title
        contentDescription = when {
            i.artist.isNullOrEmpty() -> context.getString(if (i.playing) R.string.media_description_no_artist else R.string.media_description_paused_no_artist, t, i.appLabel)
            else -> context.getString(if (i.playing) R.string.media_description else R.string.media_description_paused, t, i.artist, i.appLabel)
        }
        if (changed && fade) { content.animate().cancel(); content.alpha = 0f; content.animate().alpha(1f).setDuration(dev.cleanroom.launcher.ui.Motion.FAST).start() }
    }

    /** Drops everything of the track (texts, artwork, description) so nothing stale stays for accessibility services. */
    fun clearContent() {
        resetTrackMemory(); title.text = ""; artist.text = ""; contentDescription = null
        play.contentDescription = null
    }

    fun resetTrackMemory() { lastKey = null; lastArt = null; art.setImageDrawable(null) }
}
