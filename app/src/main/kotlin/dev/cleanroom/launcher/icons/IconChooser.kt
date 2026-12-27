package dev.cleanroom.launcher.icons

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.util.LruCache
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import dev.cleanroom.launcher.ui.dropCells
import dev.cleanroom.launcher.LauncherApp
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.data.IconFace
import dev.cleanroom.launcher.model.AppEntry
import dev.cleanroom.launcher.ui.showFace
import dev.cleanroom.launcher.settings.WrapRow
import dev.cleanroom.launcher.theme.HomeKit
import dev.cleanroom.launcher.theme.Theme
import dev.cleanroom.launcher.theme.ThemeKit
import dev.cleanroom.launcher.theme.ThemeManager
import dev.cleanroom.launcher.ui.Motion
import dev.cleanroom.launcher.ui.UiScale
import dev.cleanroom.launcher.ui.dp
import dev.cleanroom.launcher.ui.dpi
import dev.cleanroom.launcher.ui.sdpi
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.concurrent.LinkedBlockingDeque
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * Task 013 A2: the screen where an app's icon is chosen, laid over Home, the app list or search (so leaving it returns to
 * exactly where the options sheet was opened). Two pages: the app with its suggestions and the installed packs, and one pack's
 * icons in a grid with a search field. Every icon is drawn by the code that draws it on Home, in the current style.
 */
class IconChooser(context: Context, private val app: LauncherApp) : FrameLayout(context) {
    /** The user is done: a choice was made, cleared, or Back. */
    var onDone: () -> Unit = {}
    /** "Icons" in settings (no pack is installed). */
    var onIconsScreen: () -> Unit = {}

    private val packs get() = app.iconPacks
    private var t: Theme = ThemeManager.current
    private var entry: AppEntry? = null
    private var style: IconStyle = IconStyle.SYSTEM
    private var pack: PackInfo? = null
    private var source: PickSource? = null
    private var catalog: PackCatalog? = null
    private var gen = 0
    private var job: Job? = null
    private var closing = false

    private val main = Handler(Looper.getMainLooper())
    private val iconPx = sdpi(ICON_DP)
    private val bitmaps = object : LruCache<String, Bitmap>(CACHE_BYTES) { override fun sizeOf(k: String, v: Bitmap) = v.allocationByteCount }
    /** Draws the newest request first: that is what is on screen. Its threads end when nothing is asked for. */
    private val drawer: ThreadPoolExecutor = ThreadPoolExecutor(2, 2, 2, TimeUnit.SECONDS, object : LinkedBlockingDeque<Runnable>() {
        override fun offer(e: Runnable) = super.offerFirst(e)
    }) { Thread(it, "icon-previews").apply { priority = Thread.NORM_PRIORITY - 1 } }.apply { allowCoreThreadTimeOut(true) }

    /** QA r25 p3: once the icons on screen are drawn, those of the next part below are too, so a scroll doesn't begin with empty cells. */
    private var ahead = 0
    private val lookAhead = Runnable { if (ahead == 0 && pack != null) { ahead = grid.height * 3 / 4; grid.requestLayout() } }

    // ---- views
    private val column = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private val back = ImageView(context)
    private val title = TextView(context)
    private val subtitle = TextView(context)
    private val field = EditText(context)
    private val pages = FrameLayout(context)
    private val first = dev.cleanroom.launcher.ui.SpringyScrollView(context).apply { defaultFocusHighlightEnabled = false; isFillViewport = true }
    private val grid = dev.cleanroom.launcher.ui.SpringyRecyclerView(context).apply { defaultFocusHighlightEnabled = false }
    private val empty = TextView(context)
    private val wait = ProgressBar(context)

    private val cells = Cells()

    init {
        visibility = View.GONE
        isClickable = true; defaultFocusHighlightEnabled = false
        dev.cleanroom.launcher.ui.TouchShield.on(this)
        isFocusableInTouchMode = true // holds the focus while open, so the search field underneath doesn't bring the keyboard back
        // QA r28 p4b: the title stands where the settings screens have theirs (SettingsViews.titleBar): on the line of the back
        // arrow, the same distance from the top and the start edge. The line under it hangs below.
        val bar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPaddingRelative(dpi(8f), dpi(8f), dpi(16f), dpi(4f))
        }
        back.apply {
            setImageResource(R.drawable.ic_arrow_back)
            contentDescription = context.getString(R.string.chooser_back)
            setPadding(dpi(12f), dpi(12f), dpi(12f), dpi(12f))
            setOnClickListener { goBack() }
        }
        bar.addView(back, LinearLayout.LayoutParams(dpi(48f), dpi(48f)))
        val titles = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPaddingRelative(dpi(8f), 0, 0, 0) }
        for (v in listOf(title, subtitle)) v.apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.END; textAlignment = View.TEXT_ALIGNMENT_VIEW_START }
        title.textSize = 20f * UiScale.factor; subtitle.textSize = 13f * UiScale.factor
        ViewCompat.setAccessibilityHeading(title, true)
        title.gravity = Gravity.CENTER_VERTICAL; title.minHeight = dpi(48f)
        titles.addView(title)
        titles.addView(subtitle, LinearLayout.LayoutParams(-2, -2).apply { topMargin = -dpi(8f) })
        bar.addView(titles, LinearLayout.LayoutParams(0, -2, 1f))
        column.addView(bar)
        field.apply {
            textDirection = View.TEXT_DIRECTION_FIRST_STRONG_LTR; textAlignment = View.TEXT_ALIGNMENT_VIEW_START // typed text reads in its own order (QA r23 usability 1)
            textSize = 16f * UiScale.factor; isSingleLine = true
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI
            setPadding(dpi(20f), 0, dpi(20f), 0); gravity = Gravity.CENTER_VERTICAL or Gravity.START; textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
                override fun afterTextChanged(s: Editable?) { showCells() }
            })
        }
        column.addView(field, LinearLayout.LayoutParams(-1, sdpi(48f)).apply { setMargins(dpi(16f), dpi(4f), dpi(16f), dpi(8f)) })
        grid.itemAnimator = null
        grid.setHasFixedSize(true)
        grid.adapter = cells
        grid.layoutManager = object : GridLayoutManager(context, 5) {
            override fun calculateExtraLayoutSpace(state: RecyclerView.State, extra: IntArray) { extra[0] = 0; extra[1] = ahead }
        }.apply {
            spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
                override fun getSpanSize(p: Int) = if (cells.isHeading(p)) spanCount else 1
            }.apply { isSpanIndexCacheEnabled = true }
        }
        grid.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrollStateChanged(rv: RecyclerView, s: Int) { if (s == RecyclerView.SCROLL_STATE_DRAGGING) hideKeyboard() }
            override fun onScrolled(rv: RecyclerView, dx: Int, dy: Int) { if (dy != 0) lookAhead.run() }
        })
        pages.addView(first, LayoutParams(-1, -1)); pages.addView(grid, LayoutParams(-1, -1))
        empty.apply { textSize = 15f * UiScale.factor; gravity = Gravity.CENTER_HORIZONTAL; setPadding(dpi(32f), dpi(32f), dpi(32f), 0); accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE }
        pages.addView(empty, LayoutParams(-1, -2))
        pages.addView(wait, LayoutParams(dpi(32f), dpi(32f), Gravity.CENTER_HORIZONTAL or Gravity.TOP).apply { topMargin = dpi(48f) })
        column.addView(pages, LinearLayout.LayoutParams(-1, 0, 1f))
        addView(column, LayoutParams(-1, -1))
        applyTheme(ThemeManager.current)
    }

    val isOpen get() = visibility == View.VISIBLE && !closing
    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean = if (closing) false else super.dispatchTouchEvent(ev)

    private var bottomInset = 0
    fun applyInsets(l: Int, top: Int, r: Int, b: Int, ime: Int) {
        column.setPadding(l, top, r, 0)
        bottomInset = maxOf(b, ime)
        // On the page, not on the scroll view: that one counts its own padding as visible space and then does not scroll the last row clear (QA r24 p3 visual 1).
        first.getChildAt(0)?.setPadding(0, 0, 0, bottomInset)
        grid.setPadding(dpi(12f), 0, dpi(12f), bottomInset)
    }

    fun applyTheme(theme: Theme) {
        t = theme
        setBackgroundColor(t.colors.pickerBackground)
        val body = ThemeKit.typeface(context, t.type.body)
        title.setTextColor(t.colors.textPrimary); subtitle.setTextColor(t.colors.textSecondary); empty.setTextColor(t.colors.textSecondary)
        for (v in listOf(title, subtitle, field, empty)) v.typeface = body
        ThemeKit.tintIcon(back, t.colors.textPrimary)
        back.background = ThemeKit.ripple(t.colors.ripple, dp(24f))
        field.setTextColor(t.colors.textPrimary); field.setHintTextColor(t.colors.textSecondary)
        field.background = if (t.look.edge == 0) ThemeKit.rounded(t.colors.tileSelected, context.dp(t.shapes.pickerFieldDp))
            else HomeKit.surface(context, t, t.colors.field, context.dp(t.shapes.pickerFieldDp), trim = false)
        wait.indeterminateTintList = android.content.res.ColorStateList.valueOf(t.colors.accent)
        if (isOpen) onStyle()
    }

    // The previews show the look of now: a new style (theme, palette, a pack that changed) draws them again.
    private val onStyle: () -> Unit = {
        if (isOpen) {
            val s = packs.previewStyle()
            if (s != style) { style = s; bitmaps.evictAll(); refreshCells(); if (pack == null) entry?.let { showApp(it) } }
        }
    }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); app.icons.restyleListeners.add(onStyle) }
    override fun onDetachedFromWindow() { app.icons.restyleListeners.remove(onStyle); super.onDetachedFromWindow() }

    @SuppressLint("NotifyDataSetChanged") private fun refreshCells() { cells.notifyDataSetChanged() }

    // ------------------------------------------------------------------ opening and leaving

    fun open(e: AppEntry) {
        closing = false; entry = e
        style = packs.previewStyle(); bitmaps.evictAll()
        ViewCompat.setAccessibilityPaneTitle(this, context.getString(R.string.chooser_title, e.label))
        showApp(e)
        visibility = View.VISIBLE
        Motion.slideFadeIn(this, dp(24f))
        packs.refreshPacks()
        if (isInTouchMode) requestFocus() else back.requestFocus()
        hideKeyboard()
    }

    /** Back: from a pack's icons to the app, from there out. */
    fun goBack() { val e = entry; if (pack != null && e != null) { showApp(e); return }; onDone() }

    fun close(animate: Boolean) {
        if (visibility != View.VISIBLE) return
        hideKeyboard()
        job?.cancel(); gen++
        fun gone() { animate().cancel(); visibility = View.GONE; alpha = 1f; translationY = 0f; closing = false; letGo() }
        if (!animate) { gone(); return }
        if (closing) return
        closing = true
        val g = gen
        Motion.slideFadeOut(this, dp(24f)) { if (g == gen && closing) gone() }
    }

    private fun letGo() { catalog = null; pack = null; source = null; entry = null; bitmaps.evictAll(); first.removeAllViews(); cells.set(emptyList()); grid.dropCells() }

    private fun choose(p: IconPick?) {
        val e = entry ?: return
        packs.choosePick(e.key, p)
        onDone()
    }

    private fun hideKeyboard() {
        if (field.hasFocus() && isInTouchMode) requestFocus()
        context.getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(windowToken, 0)
    }

    private fun load(work: suspend () -> Unit) {
        job?.cancel()
        val g = ++gen
        // Only a wait that lasts is shown.
        main.postDelayed({ if (g == gen && job?.isActive == true && !(pack != null && packRead)) wait.visibility = View.VISIBLE }, 300)
        job = app.scope.launch { work(); if (g == gen) wait.visibility = View.GONE }
    }

    // ------------------------------------------------------------------ page 1: the app

    private class Suggestion(val pick: IconPick, val label: String, val face: IconFace)

    private fun showApp(e: AppEntry) {
        pack = null; source = null; catalog = null
        hideKeyboard()
        title.text = e.label
        subtitle.text = context.getString(R.string.chooser_subtitle); subtitle.visibility = View.VISIBLE
        field.visibility = View.GONE; grid.visibility = View.GONE; empty.visibility = View.GONE; first.visibility = View.VISIBLE
        first.removeAllViews(); first.scrollTo(0, 0)
        val s = style
        load {
            val list = ArrayList<Suggestion>()
            var installed: List<PackInfo> = emptyList()
            var current: IconFace? = null
            var inEffect: IconPick? = null
            packs.work {
                val px = iconPx
                current = app.repo.loadIcon(e, sdpi(CURRENT_DP))?.let { face(it, e, sdpi(CURRENT_DP)) }
                inEffect = packs.pickInEffect(e.key)
                ownIcon(e, px)?.let { list += Suggestion(IconPick.OWN, context.getString(R.string.chooser_own), face(it, e, px)) }
                installed = IconPacks.installed(app)
                val user = badgeUser(e)
                for (p in installed) {
                    val src = packs.sourceOf(p.pkg) ?: continue
                    val rows = PackIndex.scan(app, p.pkg, setOf(e.key.component))?.get(e.key.component) ?: continue
                    for ((kind, name) in rows.sortedByDescending { it.first }) {
                        val pick = IconPick(p.pkg, name, kind == AppFilter.CALENDAR)
                        val b = packs.source.drawPick(src, pick, s.forCategory(e.category), px) ?: continue
                        list += Suggestion(pick, p.label, face(if (user != null) packs.source.badge(b, user, px) else b, e, px))
                        break
                    }
                }
            }
            if (entry === e && pack == null) first.addView(appPage(e, current, inEffect, list, installed))
        }
    }

    private fun text(sp: Float, color: Int, s: CharSequence) = TextView(context).apply {
        textSize = sp * UiScale.factor; setTextColor(color); typeface = ThemeKit.typeface(context, t.type.body); text = s
        textAlignment = View.TEXT_ALIGNMENT_VIEW_START
    }

    private fun heading(res: Int) = text(13f, t.colors.accent, context.getString(res)).apply {
        setPaddingRelative(dpi(24f), dpi(20f), dpi(24f), dpi(8f)); ViewCompat.setAccessibilityHeading(this, true)
    }

    private fun button(res: Int, run: () -> Unit) = Button(context).apply {
        setText(res); isAllCaps = false; ThemeKit.styleButton(this, t); setOnClickListener { run() }
        textSize = 14f * UiScale.factor; minHeight = sdpi(48f); minimumHeight = minHeight // 013 A2: with the size setting, as the rest of the screen
    }

    private fun appPage(e: AppEntry, current: IconFace?, inEffect: IconPick?, list: List<Suggestion>, installed: List<PackInfo>): View {
        val page = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 0, 0, bottomInset) }
        val top = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(dpi(24f), dpi(12f), dpi(24f), dpi(4f)) }
        for (g in listOf(page, top)) { g.clipChildren = false; g.clipToPadding = false } // a plate reaches a little beyond its icon's place
        top.addView(ImageView(context).apply {
            if (current != null) showFace(current, sdpi(CURRENT_DP), e.key.id); contentDescription = context.getString(R.string.chooser_current, e.label)
        }, LinearLayout.LayoutParams(sdpi(CURRENT_DP), sdpi(CURRENT_DP)))
        if (inEffect != null) top.addView(button(R.string.chooser_clear) { choose(null) }, LinearLayout.LayoutParams(-2, -2).apply { topMargin = dpi(12f) })
        page.addView(top)
        page.addView(heading(R.string.chooser_suggestions))
        val row = WrapRow(context, dpi(4f))
        val room = width - column.paddingLeft - column.paddingRight - dpi(32f)
        val tile = room.coerceAtLeast(1).let { r -> r / (r / sdpi(92f)).coerceAtLeast(2) - dpi(4f) }
        for ((i, s) in list.withIndex()) row.addView(suggestion(s, s.pick == inEffect, tile, e.key.id, i))
        page.addView(row, LinearLayout.LayoutParams(-1, -2).apply { setMargins(dpi(16f), 0, dpi(16f), 0) })
        page.addView(heading(R.string.chooser_browse))
        if (installed.isEmpty()) {
            page.addView(text(15f, t.colors.textSecondary, context.getString(R.string.chooser_no_packs)).apply { setPaddingRelative(dpi(24f), 0, dpi(24f), dpi(8f)) })
            page.addView(button(R.string.chooser_open_icons) { onIconsScreen() }, LinearLayout.LayoutParams(-2, -2).apply { marginStart = dpi(24f) })
        }
        for (p in installed) page.addView(packRow(p))
        return page
    }

    private fun suggestion(s: Suggestion, selected: Boolean, tile: Int, id: String, place: Int): View = LinearLayout(context).apply {
        clipChildren = false; clipToPadding = false
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
        setPadding(dpi(6f), dpi(10f), dpi(6f), dpi(8f))
        minimumWidth = tile
        background = ThemeKit.ripple(t.colors.ripple, dp(12f))
        isFocusable = true
        addView(ImageView(context).apply { showFace(s.face, iconPx, id, place) }, LinearLayout.LayoutParams(iconPx, iconPx))
        addView(text(12f, if (selected) t.colors.accent else t.colors.textPrimary, s.label).apply {
            textAlignment = View.TEXT_ALIGNMENT_CENTER; maxLines = 2; ellipsize = TextUtils.TruncateAt.END
        }, LinearLayout.LayoutParams(tile - dpi(12f), -2).apply { topMargin = dpi(6f) })
        contentDescription = if (s.pick.own) s.label else context.getString(R.string.chooser_icon, PackCatalog.readable(s.pick.name), s.label)
        isSelected = selected
        setOnClickListener { choose(s.pick) }
        ViewCompat.setAccessibilityDelegate(this, ButtonRole)
    }

    private fun packRow(p: PackInfo): View = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        setPaddingRelative(dpi(24f), dpi(8f), dpi(20f), dpi(8f)); minimumHeight = sdpi(56f)
        background = ThemeKit.ripple(t.colors.ripple)
        addView(text(16f, t.colors.textPrimary, p.label), LinearLayout.LayoutParams(0, -2, 1f))
        addView(ImageView(context).apply {
            setImageResource(R.drawable.ic_expand_more); rotation = if (layoutDirectionRtl()) 90f else -90f; ThemeKit.tintIcon(this, t.colors.textSecondary)
        }, LinearLayout.LayoutParams(dpi(24f), dpi(24f)))
        contentDescription = context.getString(R.string.chooser_browse_pack, p.label)
        setOnClickListener { showPack(p) }
        ViewCompat.setAccessibilityDelegate(this, ButtonRole)
    }

    private fun layoutDirectionRtl() = this@IconChooser.layoutDirection == View.LAYOUT_DIRECTION_RTL

    private object ButtonRole : AccessibilityDelegateCompat() {
        override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) { super.onInitializeAccessibilityNodeInfo(host, info); info.className = "android.widget.Button" }
    }

    // ------------------------------------------------------------------ page 2: one pack's icons

    private fun showPack(p: PackInfo) {
        pack = p; catalog = null; source = null; packRead = false
        bitmaps.evictAll() // packs share names
        title.text = p.label
        subtitle.text = context.getString(R.string.chooser_title, entry?.label ?: "")
        first.visibility = View.GONE; empty.visibility = View.GONE; grid.visibility = View.VISIBLE; field.visibility = View.VISIBLE
        cells.set(emptyList())
        field.hint = context.getString(R.string.chooser_search, p.label)
        field.setText("")
        load {
            val (src, cat) = packs.work {
                val src = packs.sourceOf(p.pkg)
                src to PackCatalog.read(app, p.pkg) { c -> main.post { if (pack === p && catalog == null) { source = src; catalog = c; packRead = true; wait.visibility = View.GONE; showCells() } } }
            }
            if (pack !== p) return@load
            val shown = catalog
            source = src; catalog = cat; packRead = true
            // Nothing was missing: what is on screen stays, with its scroll position.
            if (shown == null || cat == null || cat.sections.map { it.icons.size } != shown.sections.map { it.icons.size }) showCells(keep = shown != null)
        }
    }

    private fun showCells(keep: Boolean = false) {
        if (pack == null) return
        val c = catalog
        val q = field.text.toString()
        val list = ArrayList<Any>()
        if (c != null) {
            if (q.isBlank()) for (s in c.sections) { s.title?.let { list.add(Heading(it)) }; list.addAll(s.icons) } else list.addAll(c.search(q))
        }
        cells.set(list)
        ahead = 0; grid.removeCallbacks(lookAhead); grid.postDelayed(lookAhead, 500)
        if (!keep) grid.scrollToPosition(0)
        // Nothing is said while the pack is still being read.
        empty.visibility = if (list.isEmpty() && packRead) View.VISIBLE else View.GONE
        if (list.isEmpty()) empty.setText(if (c == null || c.count == 0) R.string.chooser_pack_empty else R.string.chooser_none)
    }

    /** The pack shown has been read, or could not be. */
    private var packRead = false

    private class Heading(val text: String)

    @SuppressLint("NotifyDataSetChanged")
    private inner class Cells : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        /** [Heading] or a drawable's name. */
        private var items: List<Any> = emptyList()
        fun set(l: List<Any>) { items = l; notifyDataSetChanged() }
        fun isHeading(p: Int) = items.getOrNull(p) is Heading
        override fun getItemCount() = items.size
        override fun getItemViewType(p: Int) = if (isHeading(p)) 1 else 0

        override fun onCreateViewHolder(parent: ViewGroup, type: Int): RecyclerView.ViewHolder {
            val v: View = if (type == 1) TextView(context).apply {
                textSize = 14f * UiScale.factor; setPaddingRelative(dpi(12f), dpi(16f), dpi(12f), dpi(6f)); textAlignment = View.TEXT_ALIGNMENT_VIEW_START
                ViewCompat.setAccessibilityHeading(this, true)
            } else ImageView(context).apply {
                scaleType = ImageView.ScaleType.CENTER; isFocusable = true
                ViewCompat.setAccessibilityDelegate(this, ButtonRole)
            }
            v.layoutParams = RecyclerView.LayoutParams(-1, if (type == 1) -2 else iconPx + dpi(20f))
            return object : RecyclerView.ViewHolder(v) {}
        }

        override fun onBindViewHolder(h: RecyclerView.ViewHolder, p: Int) {
            val it = items[p]
            if (it is Heading) { (h.itemView as TextView).apply { text = it.text; setTextColor(t.colors.accent); typeface = ThemeKit.typeface(context, t.type.body) }; return }
            val name = it as String
            val v = h.itemView as ImageView
            val readable = PackCatalog.readable(name)
            v.contentDescription = context.getString(R.string.chooser_icon, readable, pack?.label ?: "")
            v.tooltipText = readable // a long press names the icon
            v.background = ThemeKit.ripple(t.colors.ripple, dp(12f))
            v.setOnClickListener { pack?.let { choose(IconPick(it.pkg, name)) } }
            var place = 0; for (k in p - 1 downTo 0) { if (isHeading(k)) continue; place++ }
            bindIcon(v, name, place)
        }
    }

    /** Task 015: [b] on the plate of the style shown, as Home will show it; for a note, the work badge apart. Any thread. */
    private fun face(b: Bitmap, e: AppEntry, px: Int): IconFace = style.plate.let { IconFace(b, it, if (e.isWork && it.note != null) app.repo.workBadge(e.key.serial, app.icons.sizePx) else null) }
    private fun badgeUser(e: AppEntry) = if (e.isWork && style.plate.note == null) app.repo.userFor(e.key.serial) else null
    /** The app's own icon as choosing it would show it. */
    private fun ownIcon(e: AppEntry, px: Int): Bitmap? {
        if (style.plate.note == null) return app.repo.loadIcon(e, px, styled = false)
        return app.repo.infoFor(e.key)?.getIcon(0)?.let { app.repo.onNote(it, px) } ?: app.repo.loadIcon(e, px, styled = false)
    }

    private fun bindIcon(v: ImageView, name: String, place: Int) {
        v.setTag(R.id.chooser_icon_name, name)
        val id = entry?.key?.id ?: ""
        bitmaps.get(name)?.let { v.showFace(face(it, entry ?: return, iconPx), iconPx, id, place); return }
        v.setImageDrawable(null)
        val src = source ?: return; val cat = catalog ?: return; val s = style; val e = entry ?: return; val from = pack
        val user = badgeUser(e)
        drawer.execute {
            if (v.getTag(R.id.chooser_icon_name) != name) return@execute // scrolled away meanwhile
            val b = packs.source.drawPick(src, IconPick(src.pkg, name), s.forCategory(e.category), iconPx, cat.id(name)) ?: return@execute
            val done = if (user != null) packs.source.badge(b, user, iconPx) else b
            main.post {
                if (style !== s || pack !== from) return@post
                bitmaps.put(name, done)
                if (v.getTag(R.id.chooser_icon_name) == name) v.showFace(face(done, e, iconPx), iconPx, id, place)
            }
        }
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        super.onSizeChanged(w, h, ow, oh)
        val room = w - dpi(24f) - column.paddingLeft - column.paddingRight
        val n = (room / (iconPx + dpi(20f))).coerceAtLeast(3)
        val lm = grid.layoutManager as GridLayoutManager
        if (lm.spanCount != n) post { lm.spanCount = n }
    }

    private companion object {
        const val ICON_DP = 48f
        const val CURRENT_DP = 88f
        const val CACHE_BYTES = 12 * 1024 * 1024
    }
}
