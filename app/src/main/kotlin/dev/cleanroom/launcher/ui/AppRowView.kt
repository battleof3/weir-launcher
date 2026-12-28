package dev.cleanroom.launcher.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.RippleDrawable
import android.animation.ValueAnimator
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.view.accessibility.AccessibilityNodeInfo
import dev.cleanroom.launcher.notif.RelativeTime
import android.text.TextUtils
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import kotlin.math.abs
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.data.IconLoader
import dev.cleanroom.launcher.model.AppEntry
import dev.cleanroom.launcher.theme.Theme
import dev.cleanroom.launcher.theme.markAccent
import dev.cleanroom.launcher.theme.ThemeKit
import dev.cleanroom.launcher.theme.ThemeManager

/**
 * One list row (icon + one-line label, optional section marker column, optional subtitle), drawn by hand
 * so that long lists stay cheap. Used for favorites, the app list, search results and the reorder screen.
 */
@SuppressLint("ViewConstructor")
class AppRowView(
    context: Context,
    /** The plain row's height in px. */
    private val rowH: Int,
    /** A row of Home or the app list: icons on one center line, room for a section letter before them. */
    private val markerColumn: Boolean = false,
    /** Whether this row can show notification previews (favorites and the app list only, 06 §6.1). */
    private val previews: Boolean = false,
    /** Task 012 H: smaller icon and label (app list and search results). */
    private val compact: Boolean = false,
    /** The row's height with a second line (search); 0: as without. */
    private val twoLineH: Int = 0,
) : View(context) {

    var entry: AppEntry? = null
        private set
    private var markerText: String? = null
    private var label: String = ""
    private var subtitle: String? = null
    private var drawable: Drawable? = null // for non-app rows (settings entry)
    private var dimmed = false
    private var icons: IconLoader? = null
    /** The launcher's own line icon on an app's plate (task 015 A2: the settings entry), 0 = none. */
    private var own: Int? = null
    /** Task 015 D1: the entry's place in the whole list; while the row is dragged ([holdPlace]) it keeps the one it had. */
    var place = 0
        set(v) { if (field != v && !holdPlace) { field = v; invalidate() } }
    var holdPlace = false
    private var shownLabel: CharSequence = ""
    private var shownSubtitle: CharSequence? = null
    private var handle = false
    var onHandleDown: (() -> Unit)? = null

    private var curH = rowH.toFloat()
    private var heightAnim: ValueAnimator? = null
    private var rp: RowPreview? = null
    private var textLayout: StaticLayout? = null
    private var titleText: CharSequence? = null
    private var titleShown: CharSequence? = null
    private var timeText: String? = null
    private var timeW = 0f
    private val expandW = dpi(52f)
    /** Space kept free at the row's end for the letter strip's touch area; the expand control sits left of it. */
    var endInset = 0
        set(v) { if (field != v) { field = v; relayoutText(); invalidate() } }
    private val slop = android.view.ViewConfiguration.get(context).scaledTouchSlop
    private var slideX = 0f
    private var slideY = 0f
    private var slid = false
    private var expandDown = false
    private var expandPressed = false
    var onExpand: (() -> Unit)? = null
    var onSwipeDismiss: ((List<String>) -> Unit)? = null
    /** Favorite-style rows (B06.1) have no expand control: swipe right opens the panel instead. */
    private val expandShown get() = rp != null && rp?.split != true && rp?.masked != true
    private val swipe: HorizontalSwipe = HorizontalSwipe(
        this,
        enabled = { rp != null && rp?.masked != true },
        dismissable = { rp?.info?.dismissable == true },
        onDismiss = { rp?.info?.dismissKeys?.let { k -> dismissed(k) } },
        onStart = { cancelLongPress(); isPressed = false },
        split = { rp?.split == true },
        onOpen = { onExpand?.invoke() },
        onProgress = { dx, committed ->
            swipeDx = dx; setCommitted(committed)
            keepOffStrip(dx)
            if (abs(dx) > sdp(8f)) swipeSide = if (dx > 0) 1f else -1f else if (dx == 0f) swipeSide = 0f
            invalidate()
        },
    )
    /**
     * QA r10 visual 1: after a committed swipe the row used to stay off screen (empty) until the next notification's preview
     * arrived, 0.1-0.15 s. Now, once the row has left, icon and label come back at once (a short fade) and only the dismissed
     * notification's text, time and chevron stay hidden until the preview changes (or 1.5 s have passed).
     */
    private var dismissedKeys: List<String>? = null
    /** The moved row is cut at the strip's column: it never lies over the letters. */
    private fun keepOffStrip(dx: Float) {
        val list = parent as? RowRecyclerView
        clipBounds = stripClip(dx, width, height, list?.stripLeft == true, list?.stripRight == true)
    }
    private fun dismissed(keys: List<String>) {
        dismissedKeys = keys
        onSwipeDismiss?.invoke(keys)
        if (dismissedKeys == null) return // the new preview was already there
        swipe.reset()
        if (Motion.enabled(context)) { alpha = 0f; animate().alpha(1f).setDuration(Motion.FAST).start() } else alpha = 1f
        invalidate()
        postDelayed({ if (dismissedKeys === keys) { dismissedKeys = null; invalidate() } }, 1500)
    }

    /** Task 004 D1: the row's sideways offset, and 0..1 emphasis of the indicator once past the commit point. */
    private var swipeDx = 0f
    /** Side (screen direction) the row was last moved to; the spring back overshoots through zero and must not draw the other side's symbol (QA r10 visual 3). */
    private var swipeSide = 0f
    private var committed = false
    private var emphasis = 0f
    private var emphasisAnim: ValueAnimator? = null
    private val indFill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val indStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val indRing = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val indPath = android.graphics.Path()
    /** Arrival of new preview text after a change (0 -> 1): fades in and rises a little. */
    private var arrive = 1f
    private var arriveAnim: ValueAnimator? = null
    /** QA r20 p1 V3: the text being replaced, faded out while the new text fades in (no frame without either). */
    private var leaving: Triple<String?, CharSequence?, StaticLayout?>? = null

    private fun setCommitted(c: Boolean) {
        if (c == committed) return
        committed = c
        emphasisAnim?.cancel()
        if (!Motion.enabled(context)) { emphasis = if (c) 1f else 0f; invalidate(); return }
        emphasisAnim = ValueAnimator.ofFloat(emphasis, if (c) 1f else 0f).apply {
            duration = Motion.FAST; interpolator = if (c) Motion.spring else Motion.decel
            addUpdateListener { emphasis = it.animatedValue as Float; invalidate() }
            start()
        }
    }
    private val iconSize = if (compact) sdpi(CompactRows.ICON) else if (markerColumn) HomeRows.px(context, HomeRows.icon) else sdpi(30f)
    private val labelSp = if (compact) CompactRows.LABEL else HomeRows.FAVORITE_LABEL
    /** Task 020 A1, A2: the square Home's distances are measured from; the app list's smaller icons stand on its center line. */
    private val box = if (markerColumn) HomeRows.px(context, HomeRows.ICON) else iconSize
    /** From the row's start edge to [box]: set by the adapter for the side the strip and the dot button are on. */
    var startInset = if (markerColumn) HomeRows.startInset(context, false) else dpi(28f)
        set(v) { if (field != v) { field = v; relayoutText(); invalidate() } }
    /** How far the icon starts from the row's start edge (the leather panel behind the favorites reaches out from there). */
    val iconInset: Int get() = startInset + (box - iconSize) / 2
    /** 020 A2: the section letters give way while the strip is drawn over their place. */
    var markerAlpha = 1f
        set(v) { if (field != v) { field = v; if (markerText != null) invalidate() } }
    /** Where the icon starts to be seen, or the plate under it, which is a little wider. */
    val iconStart: Int get() = iconInset - (entry?.let { icons?.cached(it) }?.let { ((iconSide(it) - iconSize) / 2f).coerceAtLeast(0f) } ?: 0f).toInt()
    /** Between the square and the label: in search as much as the app list has between its icons and labels. */
    private val gap = if (markerColumn) HomeRows.px(context, HomeRows.GAP) else if (compact) HomeRows.listGap(context) else dpi(12f)
    private val handleW = dpi(56f)

    private val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = context.ssp(labelSp) }
    private val haloPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = context.ssp(labelSp) }
    private val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = context.ssp(13f) }
    private val markerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = context.ssp(MARKER_SP); textAlign = Paint.Align.CENTER }
    private val placeholder = Paint(Paint.ANTI_ALIAS_FLAG)
    private val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = context.dp(2.5f); strokeCap = Paint.Cap.ROUND }
    private val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = context.ssp(13f) }
    private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = context.ssp(13f) }
    private val timePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = context.ssp(12f) }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val chevron = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = context.dp(2.2f); strokeCap = Paint.Cap.ROUND }
    private val pressPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    /** Task 008 A5: the ring around unread marks (Wallpaper tint), A7: Glass's plate behind a favorite row. */
    private val unreadRing = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = context.dp(2f) }
    private var platePainter: dev.cleanroom.launcher.theme.PanelPainter? = null
    private var plateGap = 0f
    private val plateRect = RectF()
    /** Set by the favorites' adapter: this row is drawn on the theme's plate where it has one (Glass). App-list rows are not. */
    /** 017 A: this row is on Home or in the app list, where its panel and plate move with [Fx]. */
    var moves = false
    var plate = false
        set(v) { if (field != v) { field = v; if (th.look.materials?.text != null) applyTheme(th) else feedback() } }
    /** The theme these paints were last set from (task 007 B: a row re-reads the theme when it is bound after a change). */
    private var th: Theme = ThemeManager.current

    /** Task 007 B: colors, shadows and fonts of every paint from [t]; the row's text is measured again. */
    fun applyTheme(t: Theme) {
        th = t
        val c = t.colors
        val body = ThemeKit.typeface(context, t.type.body)
        val bold = ThemeKit.typeface(context, t.type.bold)
        val label = t.look.label?.let { ThemeKit.typeface(context, it) } ?: body // task 008: the theme's label weight
        val shadow = context.dp(1f)
        labelPaint.color = c.homeText; labelPaint.typeface = label
        labelPaint.setShadowLayer(context.dp(if (t.look.haloDp > 0f) t.look.haloDp else 5f), 0f, shadow, c.homeShadowLabel)
        haloPaint.color = c.homeText; haloPaint.typeface = label
        haloPaint.setShadowLayer(context.dp(10f), 0f, shadow, c.homeShadow)
        subPaint.color = c.homeAccent; subPaint.typeface = body
        subPaint.setShadowLayer(context.dp(3f), 0f, shadow, c.homeShadow)
        markerPaint.color = c.homeAccent; markerPaint.typeface = bold
        placeholder.color = c.homePlaceholder
        handlePaint.color = c.homeText
        titlePaint.color = c.homePreviewTitle; titlePaint.typeface = bold
        titlePaint.setShadowLayer(context.dp(3f), 0f, shadow, c.homeShadow)
        textPaint.color = c.homePreview; textPaint.typeface = body
        textPaint.setShadowLayer(context.dp(3f), 0f, shadow, c.homeShadow)
        timePaint.color = t.look.previewTime ?: c.homeTextSecondary; timePaint.typeface = if (t.look.previewTimeBold) bold else body
        timePaint.setShadowLayer(context.dp(3f), 0f, shadow, c.homeShadow)
        dotPaint.color = t.markAccent
        unreadRing.color = t.look.unreadRing
        platePainter = dev.cleanroom.launcher.theme.HomeKit.rowPanel(context, t)
        plateGap = context.dp(dev.cleanroom.launcher.theme.HomeKit.rowGapDp(t))
        // Task 016 B5: a favorite's preview line may be a little larger.
        titlePaint.textSize = context.ssp(HomeRows.SMALL_SP + t.look.previewExtraSp); textPaint.textSize = titlePaint.textSize
        chevron.color = c.homeText
        chevron.setShadowLayer(context.dp(3f), 0f, shadow, c.homeShadow)
        // Task 016 B1 to B3: text on a row panel or on the leather has the shadow of its material.
        t.look.materials?.text?.takeIf { plate }?.let { s -> for (p in listOf(labelPaint, haloPaint, titlePaint, textPaint, timePaint, chevron)) dev.cleanroom.launcher.theme.HomeKit.shade(p, context, s) }
        if (plate && t.look.materials?.row != null && t.dark) timePaint.color = c.homePreview // A4: plain on a see-through panel
        pressPaint.color = c.ripple
        drawable?.setTint(c.homeText)
        feedback()
        relayoutText()
        invalidate()
    }

    /** Press feedback and the keyboard focus mark: over the whole row, or in the plate's own shape where there is one (QA r21 p1). */
    private fun feedback() {
        val onPlate = plate && platePainter != null
        // Task 016 E: on the leather, the pressed and focused mark stays inside it.
        val onLeather = plate && th.look.materials?.leather != null
        foreground = if (onLeather) ThemeKit.feedback(th.colors.ripple, LeatherMask()) { box, _, _ -> placeLeather(box) }
            else if (!onPlate) ThemeKit.ripple(th.colors.ripple)
            else ThemeKit.feedback(th.colors.ripple, PlateMask()) { box, _, h -> placePlate(h); box.set(plateRect); plateRadius() }
    }

    /** The plate's rectangle at row height [h]. */
    private fun placePlate(h: Float) {
        val inset = startInset - dp(PANEL_BEFORE_ICON)
        val end = endInset + dp(3f) // the preview's time ends at the row's content edge: keep it inside the plate
        if (rtl) plateRect.set(end, plateGap / 2f, width - inset, h - plateGap / 2f)
        else plateRect.set(inset, plateGap / 2f, width - end, h - plateGap / 2f)
    }
    private fun plateRadius() = minOf(platePainter?.radius ?: 0f, plateRect.height() / 2f)

    /** The marked part of a row on the leather, inside its stitches; returns the corners' radius. */
    private fun placeLeather(box: android.graphics.RectF): Float {
        val start = iconInset - dp(6f); val end = width - dp(8f)
        box.set(if (rtl) width - end else start, dp(1f), if (rtl) width - start else end, height - dp(1f))
        return dp(10f)
    }

    private inner class LeatherMask : Drawable() {
        private val box = android.graphics.RectF()
        private val solid = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun draw(c: Canvas) {
            val r = placeLeather(box)
            c.drawRoundRect(box, r, r, solid) // theme-ok: inside the leather's stitches
        }
        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(cf: android.graphics.ColorFilter?) {}
        @Deprecated("Deprecated in Java") override fun getOpacity() = android.graphics.PixelFormat.TRANSLUCENT
    }

    private inner class PlateMask : Drawable() {
        private val solid = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun draw(c: Canvas) { placePlate(height.toFloat()); c.drawRoundRect(plateRect, plateRadius(), plateRadius(), solid) } // theme-ok: the plate's own radius
        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(cf: android.graphics.ColorFilter?) {}
        @Deprecated("Deprecated in Java") override fun getOpacity() = android.graphics.PixelFormat.TRANSLUCENT
    }

    /**
     * QA r28 p4a: a theme change reaches the attached rows and empties the pool, but a row the list keeps aside (cached or
     * fetched ahead) comes back without being bound again. It looks here.
     */
    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (th !== ThemeManager.current) applyTheme(ThemeManager.current)
    }

    init {
        applyTheme(th)
        isClickable = true
        isLongClickable = true
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
    }

    /**
     * Spec 06 §6 "Accessibility": rows with a preview offer "dismiss" and "open the panel". Declared on the view itself, computed
     * from the current preview at every query (round 12): no delegate that the list's own item delegate or a service turned on
     * later could replace, and nothing cached on the row.
     */
    override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info)
        val p = rp ?: return
        if (!previews || p.masked) return
        if (p.info.dismissable) info.addAction(AccessibilityNodeInfo.AccessibilityAction(
            R.id.a11y_dismiss_notification, context.getString(R.string.a11y_dismiss_notification)))
        info.addAction(AccessibilityNodeInfo.AccessibilityAction(
            R.id.a11y_open_notification_panel, context.getString(R.string.a11y_open_panel)))
    }

    override fun performAccessibilityAction(action: Int, args: android.os.Bundle?): Boolean {
        val p = rp
        if (previews && p != null && !p.masked) when (action) {
            R.id.a11y_dismiss_notification -> { if (p.info.dismissable) onSwipeDismiss?.invoke(p.info.dismissKeys); return true }
            R.id.a11y_open_notification_panel -> { onExpand?.invoke(); return true }
        }
        return super.performAccessibilityAction(action, args)
    }

    /** What the screen reader can do with this row depends on the preview: tell it when that changes (it may have the row cached). */
    private fun actionsChanged() {
        if (!isAttachedToWindow || !context.getSystemService(android.view.accessibility.AccessibilityManager::class.java).isEnabled) return
        parent?.notifySubtreeAccessibilityStateChanged(this, this, android.view.accessibility.AccessibilityEvent.CONTENT_CHANGE_TYPE_UNDEFINED)
    }

    private fun actionsSignature(p: RowPreview?) = if (p == null || p.masked) 0 else if (p.info.dismissable) 2 else 1

    fun bind(
        e: AppEntry, marker: String?, sub: String?, loader: IconLoader, showHandle: Boolean = false,
        preview: RowPreview? = null,
    ) {
        if (th !== ThemeManager.current) applyTheme(ThemeManager.current)
        entry = e; markerText = marker; label = e.label; subtitle = sub; drawable = null; own = null
        dimmed = e.dimmed; icons = loader; handle = showHandle
        ensureIcon(e, loader)
        setPreview(if (previews) preview else null, animate = false)
    }

    /** Shows, changes or removes the preview; the row grows or shrinks smoothly when [animate] (06 §6.3). */
    fun setPreview(p: RowPreview?, animate: Boolean) {
        val before = rp
        @Suppress("NAME_SHADOWING") val animate = animate && Motion.enabled(context)
        rp = p
        if (dismissedKeys != null && p?.info?.dismissKeys != dismissedKeys) dismissedKeys = null
        if (actionsSignature(before) != actionsSignature(p)) actionsChanged()
        swipe.reset()
        arriveAnim?.cancel(); arrive = 1f
        leaving = null
        if (animate && isAttachedToWindow && width > 0 && p != null && !p.masked && (p.info.title != before?.info?.title || p.info.text != before?.info?.text)) {
            if (before != null && !before.indicator && !before.masked && textLayout != null) leaving = Triple(timeText, titleShown, textLayout)
            arriveAnim = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = Motion.ROW; interpolator = Motion.decel
                addUpdateListener { arrive = it.animatedValue as Float; invalidate() }
                addListener(object : android.animation.AnimatorListenerAdapter() {
                    override fun onAnimationEnd(a: android.animation.Animator) { leaving = null }
                })
                start()
            }
        }
        expandDown = false; expandPressed = false
        val e = entry
        if (e != null) description(e.label, subtitle, e.isWork)
        prepareTexts()
        val target = heightFor(p).toFloat()
        heightAnim?.cancel()
        if (animate && isAttachedToWindow && width > 0 && target != curH) {
            heightAnim = ValueAnimator.ofFloat(curH, target).apply {
                duration = Motion.ROW; interpolator = Motion.decel
                addUpdateListener { curH = it.animatedValue as Float; requestLayout() }
                start()
            }
        } else if (target != curH) {
            curH = target; requestLayout()
        }
        relayoutText(); invalidate()
    }

    private fun heightFor(p: RowPreview?): Int = when {
        p != null -> RowPreview.heightPx(context, rowH, compact, p)
        subtitle != null && twoLineH > 0 -> maxOf(twoLineH, twoLines() + sdpi(8f))
        twoLineH > 0 -> maxOf(rowH, lineHeight(labelPaint) + sdpi(8f)) // search: a large system font needs more
        else -> rowH
    }

    private fun lineHeight(p: Paint) = p.fontMetricsInt.let { it.descent - it.ascent }
    private fun twoLines() = lineHeight(labelPaint) + lineHeight(subPaint)

    private fun prepareTexts() {
        val p = rp
        titleText = null; timeText = null; timeW = 0f
        if (p == null || p.indicator || p.masked) return
        val i = p.info
        if (!i.title.isNullOrBlank() && i.title != label) titleText = i.title
        if (i.showWhen) { timeText = RelativeTime.format(context, System.currentTimeMillis(), i.whenMs); timeW = timePaint.measureText(timeText) }
    }

    /** The clock moved, the minute changed, or the 12/24-hour setting or the language did: the time text is made again. */
    fun refreshTime() {
        val p = rp ?: return
        if (p.indicator || p.masked || !p.info.showWhen) return
        val old = timeText
        prepareTexts()
        if (timeText != old) { relayoutText(); invalidate() }
    }

    /** When the shown time next changes by itself, or Long.MAX_VALUE when no time is shown (round 12: exact minute boundaries). */
    fun nextTimeChange(now: Long): Long {
        val p = rp ?: return Long.MAX_VALUE
        if (p.indicator || p.masked || !p.info.showWhen) return Long.MAX_VALUE
        return RelativeTime.nextChange(now, p.info.whenMs)
    }

    /** A row that is not an app (the launcher's own settings entry). */
    fun bindCustom(text: String, marker: String?, icon: Drawable, sub: String? = null, fmt: String? = null, arg: String? = null, short: String? = null, ownIcon: Int? = null, loader: IconLoader? = null) {
        if (th !== ThemeManager.current) applyTheme(ThemeManager.current)
        own = ownIcon; icons = loader
        titleFmt = fmt; titleArg = arg; titleShort = short
        entry = null; markerText = marker; label = text; subtitle = sub; drawable = icon.also { it.setTint(th.colors.homeText) }; dimmed = false; handle = false
        description(text, sub, false)
        heightFor(rp).toFloat().let { if (curH != it) { curH = it; requestLayout() } }
        relayoutText(); invalidate()
    }

    /** Title made of a template and a typed query: the query is cut at its reading-order end, inside isolates (RTL fix). */
    private var titleFmt: String? = null
    private var titleArg: String? = null
    private var titleShort: String? = null

    private fun description(text: String, sub: String?, work: Boolean) {
        val p = rp
        val extra = when {
            p == null || p.masked -> null
            // The indicator-only style (app list) speaks no notification text either (QA r14 part 3).
            p.hide || p.indicator -> context.getString(R.string.a11y_has_notifications)
            else -> listOfNotNull(p.info.title, p.info.text).joinToString(": ")
        }
        contentDescription = listOfNotNull(text, if (work) context.getString(R.string.work_suffix) else null, sub, extra)
            .joinToString(", ")
    }

    private fun ensureIcon(e: AppEntry, loader: IconLoader) {
        if (loader.cached(e) == null) {
            loader.load(e) { if (entry?.key == e.key) invalidate() }
        }
    }

    private fun textStart() = startInset + box + gap
    /** Where the label starts, for the hint that stands in for the favorites. */
    val labelStart: Int get() = textStart()

    /** Right-to-left layout: every x below is measured from the row's start edge and mapped to the screen with [mx]. */
    private val rtl get() = layoutDirection == LAYOUT_DIRECTION_RTL
    private fun mx(x: Float) = if (rtl) width - x else x
    private var availW = 0
    private fun applyAlign() {
        val a = if (rtl) Paint.Align.RIGHT else Paint.Align.LEFT
        labelPaint.textAlign = a; haloPaint.textAlign = a; subPaint.textAlign = a
        titlePaint.textAlign = a; textPaint.textAlign = a; timePaint.textAlign = a
    }
    override fun onRtlPropertiesChanged(layoutDirection: Int) { relayoutText(); invalidate() }

    private var builtRtl = false

    private fun relayoutText() {
        if (width == 0) return
        builtRtl = rtl
        val p = rp
        val right = if (handle) handleW else if (p == null) dpi(12f) else if (p.split) dpi(12f) + endInset else expandW + endInset
        val avail = (width - textStart() - right).coerceAtLeast(0).toFloat()
        availW = avail.toInt()
        val labelAvail = if (p != null && !p.indicator && timeW > 0f) avail - timeW - dpi(8f) else avail
        val fmt = titleFmt; val arg = titleArg
        shownLabel = if (fmt != null && arg != null) {
            // On a narrow screen or with large letters the sentence gives way to a short form, and that to the query alone (021 C1).
            val forms = listOfNotNull(fmt, titleShort, "\u201c%1\$s\u201d")
            val rooms = forms.map { labelAvail - labelPaint.measureText(String.format(it, "")) - dpi(2f) }
            val i = QueryTitle.pick(rooms, labelPaint.measureText(arg), labelPaint.textSize)
            val q = TextUtils.ellipsize(arg, labelPaint, rooms[i].coerceAtLeast(0f), TextUtils.TruncateAt.END)
            String.format(forms[i], "\u2068$q\u2069")
        } else TextUtils.ellipsize(label, labelPaint, labelAvail.coerceAtLeast(0f), TextUtils.TruncateAt.END)
        textLayout = null; titleShown = null
        if (p != null && !p.indicator && !p.masked && avail > 0) {
            val txt = p.info.text ?: ""
            val lines = if (titleText != null) 1 else 2
            titleShown = if (titleText != null) TextUtils.ellipsize(titleText, titlePaint, avail, TextUtils.TruncateAt.END) else null
            val flat = txt.replace('\n', ' ')
            // Used for line breaking and ellipsis only; the lines are drawn by hand (see drawPreview) so that they
            // start at the layout's start edge, whatever the direction of the text itself.
            textLayout = if (flat.isEmpty()) null else StaticLayout.Builder.obtain(flat, 0, flat.length, textPaint, avail.toInt())
                .setMaxLines(lines).setEllipsize(TextUtils.TruncateAt.END).setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setTextDirection(android.text.TextDirectionHeuristics.FIRSTSTRONG_LTR).setIncludePad(false).build()
        }
        shownSubtitle = subtitle?.let { TextUtils.ellipsize(it, subPaint, avail, TextUtils.TruncateAt.END) }
    }

    private var spotMuted = false
    /** Answer 006: rows outside the section shown while scrubbing are hidden (alpha 0), without touching other users of the view's alpha. */
    fun setSpotAlpha(a: Float) {
        if (a >= 1f && !spotMuted) return
        spotMuted = a < 1f
        alpha = a
    }

    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(MeasureSpec.getSize(w), curH.toInt())

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { relayoutText() }

    /**
     * 017 A4 "panels and their text": half the height of what this row's panel holds, the icon's art and the text, centered in
     * the row. [artShare] gives how much of its box an icon's picture fills.
     */
    fun contentHalf(artShare: (android.graphics.Bitmap) -> Float): Float {
        val face = entry?.let { icons?.cached(it) }
        // As FacePainter draws it: at the plate's size beside plates, and with the room a plate's picture has around it.
        val art = if (face == null) iconSize.toFloat() else iconSide(face) * artShare(face.bmp) *
            (if (face.bmp.height != face.bmp.width) 1f + 2f * dev.cleanroom.launcher.theme.PlatePainter.margin(face.plate) else 1f)
        val text = if (rp != null) (textLayout?.height ?: 0) + titlePaint.textSize * 1.4f else labelPaint.textSize * 1.25f
        return maxOf(art, text) / 2f
    }

    /** Half the height of the plate or note drawn apart under this row's icon; 0 without one. */
    fun plateHalf(): Float {
        val face = entry?.let { icons?.cached(it) } ?: return 0f
        return if (face.plate.note != null || face.plate.under(face.bmp)) iconSide(face) / 2f else 0f
    }

    /** Task 015 A3: a plate reaches at most 4 dp short of the row's own height and 8 dp from the label. */
    private fun iconMax() = minOf(rowH - dp(4f), iconSize + 2f * (gap - dp(8f)))
    private fun iconSide(f: dev.cleanroom.launcher.data.IconFace) = FacePainter.side(f.plate, iconSize.toFloat(), iconMax())

    /** Half the height of this row's panel; 0 without one. */
    fun panelHalf(): Float = if (plate && platePainter != null) (height - plateGap) / 2f else 0f

    override fun onDraw(c: Canvas) {
        val h = height.toFloat()
        applyAlign()
        platePainter?.takeIf { plate }?.let { pp ->
            // The plate changes the row's look only: it sits inside the row's own height, half the gap above and below.
            placePlate(h)
            if (moves && !Fx.still) {
                pp.fringe(Fx.fringeX, Fx.fringeY)
                plateRect.offset(Fx.panelX, Fx.panelY)
                pp.draw(c, plateRect, plateRadius())
                plateRect.offset(-Fx.panelX, -Fx.panelY)
            } else {
                pp.fringe(0f, 0f)
                pp.draw(c, plateRect, plateRadius())
            }
        }
        if (markerText != null && markerAlpha > 0f) drawMarker(c, markerText!!, h)
        val ix = if (rtl) (width - iconInset - iconSize).toFloat() else iconInset.toFloat()
        val iy = (h - iconSize) / 2f
        val alpha = if (dimmed) 110 else 255
        labelPaint.alpha = alpha
        val e = entry
        val face = if (e != null) icons?.cached(e) else own?.let { o -> icons?.own(o) }
        if (face != null) {
            (parent as? android.view.ViewGroup)?.let { l -> if (l.clipChildren != FacePainter.clips(l, face.plate)) l.post { FacePainter.clip(l, face.plate); l.invalidate() } }
            FacePainter.draw(c, face, ix + iconSize / 2f, h / 2f, iconSize.toFloat(), iconMax(), place, e?.key?.id ?: "own", alpha, moves)
        } else if (e != null) {
            // No icon yet (first bind, cache invalidated, failed attempt): ask again, never stay on the placeholder.
            icons?.let { ensureIcon(e, it) }
            c.drawCircle(ix + iconSize / 2f, iy + iconSize / 2f, iconSize * 0.42f, placeholder)
        } else if (drawable != null) {
            drawable!!.setBounds(ix.toInt() + dpi(6f), iy.toInt() + dpi(6f), (ix + iconSize).toInt() - dpi(6f), (iy + iconSize).toInt() - dpi(6f))
            drawable!!.alpha = alpha
            drawable!!.draw(c)
        } else {
            c.drawCircle(ix + iconSize / 2f, iy + iconSize / 2f, iconSize * 0.42f, placeholder)
        }
        val tx = textStart().toFloat()
        val p = rp
        if (p != null) {
            drawPreview(c, p, tx, h)
        } else if (shownSubtitle != null) {
            val top = (h - twoLines()) / 2f
            drawLabel(c, tx, top - labelPaint.fontMetricsInt.ascent)
            c.drawText(shownSubtitle!!, 0, shownSubtitle!!.length, mx(tx), top + lineHeight(labelPaint) - subPaint.fontMetricsInt.ascent, subPaint)
        } else {
            drawLabel(c, tx, h / 2f + labelPaint.textSize * 0.35f)
        }
        drawSwipeIndicator(c, h)
        if (handle) {
            val hx = if (rtl) handleW / 2f else width - handleW / 2f
            val p = handlePaint
            for (i in -1..1) c.drawLine(hx - dp(10f), h / 2f + i * dp(6f), hx + dp(10f), h / 2f + i * dp(6f), p)
        }
    }

    /** The section letter: in the middle of the space before the icon, smaller where a large system font would bring it nearer than 8 dp. */
    private fun drawMarker(c: Canvas, s: String, h: Float) {
        val space = iconInset.toFloat()
        val size = context.ssp(MARKER_SP)
        markerPaint.textSize = size
        val w = markerPaint.measureText(s); val room = space - 2f * dp(8f)
        if (w > room && room > 0f) markerPaint.textSize = size * room / w
        markerPaint.alpha = (Color.alpha(th.colors.homeAccent) * markerAlpha).toInt()
        c.drawText(s, mx(space / 2f), h / 2f + markerPaint.textSize * 0.35f, markerPaint)
    }

    /** Drawn twice so the dark halo is dense enough to keep white text legible over a light wallpaper. */
    private fun drawLabel(c: Canvas, sx: Float, y: Float) {
        val x = mx(sx)
        if (!dimmed) { // plus one wide, softer halo underneath (r3: contrast over the light wallpaper area)
            haloPaint.textSize = labelPaint.textSize; haloPaint.alpha = labelPaint.alpha
            c.drawText(shownLabel, 0, shownLabel.length, x, y, haloPaint)
        }
        c.drawText(shownLabel, 0, shownLabel.length, x, y, labelPaint)
        if (!dimmed) c.drawText(shownLabel, 0, shownLabel.length, x, y, labelPaint)
    }

    private var downX = 0f
    private var downY = 0f
    private var dragged = false
    private var sawMove = false
    /** The preview can vanish and return while a finger is down (a late listener sync after a start); the gesture stays a swipe's. */
    private var previewAtDown = false

    /**
     * Task 004 D1: in the space beside the moving row, the symbol for what releasing would do: a cross for dismissing,
     * a panel for opening the notification panel (screen right, whatever the layout direction). Past the commit point
     * it gets a filled disc in the accent color and grows; it grows with the revealed width first. Drawn from the row's
     * own offset, so it follows the row back when it springs.
     */
    private fun drawSwipeIndicator(c: Canvas, h: Float) {
        val tx = swipeDx
        val a = abs(tx)
        val p = rp
        if (a < 1f || p == null || p.masked) return
        if (swipeSide != 0f && (tx > 0) != (swipeSide > 0f)) return
        val opens = tx > 0 && p.split
        if (!opens && !p.info.dismissable) return
        val reveal = (a / sdp(56f)).coerceIn(0f, 1f)
        val rect = if (tx > 0) RectF(-tx, 0f, 0f, h) else RectF(width.toFloat(), 0f, width + a, h)
        val half = minOf(a / 2f, sdp(44f))
        val cx = if (tx > 0) -tx + half else width + a - half
        val cy = h / 2f
        // The emphasis animation overshoots (spring interpolator, up to about 1.04): colors and alphas use the clamped value,
        // only the size keeps the overshoot (round 12: an unclamped blend wrapped the alpha byte and the disc and symbol vanished).
        val em = emphasis.coerceIn(0f, 1f)
        val r = sdp(15f) * (0.5f + 0.5f * reveal) * (1f + 0.3f * emphasis.coerceAtLeast(0f))
        c.save()
        c.clipRect(rect)
        val accent = th.colors.homeAccent
        // Reads on light and dark wallpapers (QA r8): a dark translucent disc with a thin light ring and a white symbol
        // before the commit point; the filled accent disc with a dark symbol after it (unchanged).
        indFill.color = blend(th.colors.indicatorFill, accent, em)
        indFill.alpha = (indFill.alpha * reveal).toInt()
        c.drawCircle(cx, cy, r, indFill)
        indRing.color = th.colors.indicatorRing
        indRing.alpha = (indRing.alpha * reveal * (1f - em)).toInt()
        indRing.strokeWidth = dp(1.4f)
        c.drawCircle(cx, cy, r, indRing)
        indStroke.color = blend(th.colors.indicatorStroke, th.colors.onAccent, em)
        indStroke.alpha = (indStroke.alpha * reveal).toInt()
        indStroke.strokeWidth = dp(2.2f) * (1f + 0.25f * em)
        val u = r * 0.42f
        indPath.reset()
        if (opens) { // a small panel: a rounded card with two text lines
            indPath.addRoundRect(cx - u * 1.3f, cy - u * 1.1f, cx + u * 1.3f, cy + u * 1.1f, u * 0.4f, u * 0.4f, android.graphics.Path.Direction.CW)
            indPath.moveTo(cx - u * 0.7f, cy - u * 0.3f); indPath.lineTo(cx + u * 0.7f, cy - u * 0.3f)
            indPath.moveTo(cx - u * 0.7f, cy + u * 0.4f); indPath.lineTo(cx + u * 0.2f, cy + u * 0.4f)
        } else { // a cross
            indPath.moveTo(cx - u, cy - u); indPath.lineTo(cx + u, cy + u)
            indPath.moveTo(cx + u, cy - u); indPath.lineTo(cx - u, cy + u)
        }
        c.drawPath(indPath, indStroke)
        c.restore()
    }

    private fun blend(from: Int, to: Int, t: Float): Int {
        fun ch(sh: Int) = ((from shr sh and 255) + ((to shr sh and 255) - (from shr sh and 255)) * t.coerceIn(0f, 1f)).toInt().coerceIn(0, 255)
        return (ch(24) shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    private fun drawPreview(c: Canvas, p: RowPreview, tx: Float, h: Float) {
        // The label and the preview's lines stand together in the row's middle.
        val block = lineHeight(labelPaint) + if (p.masked) lineHeight(titlePaint) + lineHeight(textPaint) else (if (titleShown != null) lineHeight(titlePaint) else 0) + (textLayout?.height ?: 0)
        val top = ((h - block) / 2f).coerceAtLeast(0f)
        val base = top - labelPaint.fontMetricsInt.ascent
        if (p.masked) { // keyguard: only the label, at the place it will have
            drawLabel(c, tx, if (p.indicator) h / 2f + labelPaint.textSize * 0.35f else base)
            return
        }
        // Expand control: a chevron in its own 48 dp column at the row's end (06 §6.5).
        if (!p.split && dismissedKeys == null) {
            val cx = mx(width - endInset - expandW / 2f)
            if (expandPressed) c.drawCircle(cx, h / 2f, dp(22f), pressPaint)
            c.drawLine(cx - dp(7f), h / 2f - dp(3f), cx, h / 2f + dp(4f), chevron)
            c.drawLine(cx, h / 2f + dp(4f), cx + dp(7f), h / 2f - dp(3f), chevron)
        }
        if (p.indicator) {
            drawLabel(c, tx, h / 2f + labelPaint.textSize * 0.35f)
            val lx = mx(tx + labelPaint.measureText(shownLabel, 0, shownLabel.length) + dp(10f))
            if (unreadRing.color != 0) c.drawCircle(lx, h / 2f - dp(1f), dp(5f), unreadRing)
            c.drawCircle(lx, h / 2f - dp(1f), dp(4f), dotPaint)
            return
        }
        drawLabel(c, tx, base)
        if (dismissedKeys != null) return // the dismissed notification's text is gone; the next preview fades in when it arrives
        val arriving = arrive < 1f
        val old = leaving
        if (arriving && old != null) {
            c.saveLayerAlpha(0f, 0f, width.toFloat(), h, (255 * (1f - arrive)).toInt())
            c.translate(0f, -arrive * sdp(4f))
            drawPreviewBlock(c, p, tx, base, old.first, old.second, old.third)
            c.restore()
        }
        if (arriving) { c.saveLayerAlpha(0f, 0f, width.toFloat(), h, (255 * arrive).toInt()); c.translate(0f, (1f - arrive) * sdp(8f)) }
        drawPreviewBlock(c, p, tx, base, timeText, titleShown, textLayout)
        if (arriving) c.restore()
    }

    private fun drawPreviewBlock(c: Canvas, p: RowPreview, tx: Float, base: Float, time: String?, title: CharSequence?, layout: StaticLayout?) {
        time?.let { c.drawText(it, mx(width - endInset - (if (p.split) dpi(12f) else expandW) - dp(2f) - timePaint.measureText(it)), base, timePaint) }
        var y = base + labelPaint.fontMetricsInt.descent
        title?.let {
            c.drawText(it, 0, it.length, mx(tx), y - titlePaint.fontMetricsInt.ascent, titlePaint)
            y += lineHeight(titlePaint)
        }
        layout?.let { l ->
            val oldAlign = textPaint.textAlign
            textPaint.textAlign = if (rtl) Paint.Align.RIGHT else Paint.Align.LEFT
            val x = mx(tx)
            for (i in 0 until l.lineCount) {
                val st = l.getLineStart(i)
                val line: CharSequence = if (l.getEllipsisCount(i) > 0)
                    l.text.subSequence(st, st + l.getEllipsisStart(i)).toString() + "\u2026" else l.text.subSequence(st, l.getLineEnd(i)).toString().trimEnd()
                c.drawText(line, 0, line.length, x, y + l.getLineBaseline(i), textPaint)
            }
            textPaint.textAlign = oldAlign
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun performLongClick(): Boolean = super.performLongClick().also { if (it) swipe.giveUp() }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        // A touch that travels beyond the slop in any direction is a drag, never a tap or long press (spec 01 §5).
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> { downX = ev.x; downY = ev.y; dragged = false; sawMove = false; previewAtDown = rp != null }
            // A busy main thread can deliver DOWN and then UP far away with no MOVE between: that is a swipe, not a tap (round 8).
            MotionEvent.ACTION_UP -> if (!sawMove && !handle && !(rp != null && swipe.claimsUp(ev)) && (abs(ev.x - downX) > slop || abs(ev.y - downY) > slop)) ev.action = MotionEvent.ACTION_CANCEL
            MotionEvent.ACTION_MOVE -> if (!dragged.also { sawMove = true } && (abs(ev.x - downX) > slop || abs(ev.y - downY) > slop) && !handle && rp == null && !previewAtDown) {
                dragged = true
                val c = MotionEvent.obtain(ev); c.action = MotionEvent.ACTION_CANCEL
                super.onTouchEvent(c); c.recycle()
                return true
            }
        }
        if (dragged) return true
        val sx = if (rtl) width - ev.x else ev.x
        if (handle && ev.actionMasked == MotionEvent.ACTION_DOWN && sx >= width - handleW) {
            onHandleDown?.invoke()
            return true
        }
        if (rp != null && rp?.masked != true) {
            if (expandShown && ev.actionMasked == MotionEvent.ACTION_DOWN && sx >= width - endInset - expandW && (endInset == 0 || sx < width - endInset)) {
                expandDown = true; expandPressed = true; invalidate()
                swipe.handle(ev) // a sideways swipe that starts on the chevron acts like one anywhere else on the row
                return true
            }
            if (expandDown) {
                if (swipe.handle(ev)) {
                    if (expandPressed) { expandPressed = false; invalidate() }
                    if (ev.actionMasked == MotionEvent.ACTION_UP || ev.actionMasked == MotionEvent.ACTION_CANCEL) expandDown = false
                    return true
                }
                when (ev.actionMasked) {
                    MotionEvent.ACTION_UP -> {
                        val inside = sx >= width - endInset - expandW && (endInset == 0 || sx < width - endInset) && ev.y in 0f..height.toFloat()
                        expandDown = false; expandPressed = false; invalidate()
                        if (inside) onExpand?.invoke()
                    }
                    MotionEvent.ACTION_CANCEL -> { expandDown = false; expandPressed = false; invalidate() }
                }
                return true
            }
            if (swipe.handle(ev)) return true
        }
        if (previews) {
            // A sideways slide over a row is not a tap: it must neither launch the app nor react (06 §8.1).
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> { slideX = ev.x; slideY = ev.y; slid = false }
                MotionEvent.ACTION_MOVE -> if (!slid && (kotlin.math.abs(ev.x - slideX) > slop || kotlin.math.abs(ev.y - slideY) > slop)) {
                    slid = true
                    val c = MotionEvent.obtain(ev); c.action = MotionEvent.ACTION_CANCEL
                    super.onTouchEvent(c); c.recycle()
                }
            }
            if (slid) { if (ev.actionMasked == MotionEvent.ACTION_UP || ev.actionMasked == MotionEvent.ACTION_CANCEL) slid = false; return true }
        }
        return super.onTouchEvent(ev)
    }
}

private const val MARKER_SP = 17f
/** A theme's panel begins this far before the icon's square, about where it did before the icons moved out (task 020 A1). */
private const val PANEL_BEFORE_ICON = 14f

/**
 * A row [width] wide moved sideways by [dx] px, with the letter strip beside its resting left and/or right edge: the part of
 * the row (its own coordinates) that may be drawn, or null for all of it. Above, below and on the other side there is room for
 * the indicator and the plates' shadows.
 */
internal fun stripClip(dx: Float, width: Int, height: Int, stripLeft: Boolean, stripRight: Boolean): android.graphics.Rect? {
    val cutLeft = stripLeft && dx < 0f
    val cutRight = stripRight && dx > 0f
    if (!cutLeft && !cutRight) return null
    val shift = kotlin.math.round(dx).toInt()
    return android.graphics.Rect(if (cutLeft) -shift else -width, -height, if (cutRight) width - shift else 2 * width, 2 * height)
}

/** Which form of a title around a typed query is shown. */
object QueryTitle {
    /** The first form that leaves [rooms] for the whole query, or for a readable part of it (about four letters and the ellipsis); else the last. */
    fun pick(rooms: List<Float>, query: Float, letter: Float): Int = rooms.indexOfFirst { it >= minOf(query, letter * 3f) }.let { if (it < 0) rooms.lastIndex else it }
}
