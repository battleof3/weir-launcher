package dev.cleanroom.launcher.dot

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.ShortcutInfo
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import dev.cleanroom.launcher.LauncherApp
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.theme.Theme
import dev.cleanroom.launcher.theme.ThemeKit
import dev.cleanroom.launcher.theme.ThemeManager
import dev.cleanroom.launcher.model.AppEntry
import dev.cleanroom.launcher.list.SECTION_GAP_DP
import dev.cleanroom.launcher.list.SPOT_RETURN_MS
import dev.cleanroom.launcher.list.StripItem
import dev.cleanroom.launcher.ui.showFace
import dev.cleanroom.launcher.ui.Motion
import dev.cleanroom.launcher.text.LabelDirection
import dev.cleanroom.launcher.ui.ScrubberView
import dev.cleanroom.launcher.ui.UiScale
import dev.cleanroom.launcher.ui.dp
import dev.cleanroom.launcher.ui.dpi
import dev.cleanroom.launcher.ui.CompactRows
import dev.cleanroom.launcher.ui.sdpi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Names and symbols of the built-in actions. */
object DotBuiltins {
    fun name(c: Context, id: String) = c.getString(nameRes(id))

    fun nameRes(id: String): Int =
        when (id) {
            DotAction.Builtin.SEARCH -> R.string.dot_b_search
            DotAction.Builtin.AGENDA -> R.string.dot_b_agenda
            DotAction.Builtin.APP_LIST -> R.string.dot_b_apps
            DotAction.Builtin.SHADE -> R.string.dot_b_shade
            DotAction.Builtin.CAMERA -> R.string.dot_b_camera
            DotAction.Builtin.QUICK_SETTINGS -> R.string.dot_b_quick
            DotAction.Builtin.FLASHLIGHT -> R.string.dot_b_flash
            DotAction.Builtin.FLIP_LIGHT_DARK -> R.string.dot_b_flip
            DotAction.Builtin.LOCK_SCREEN -> R.string.dot_b_lock
            DotAction.Builtin.WORK_PROFILE -> R.string.dot_b_work
            else -> R.string.dot_b_settings
        }

    fun symbol(id: String) = when (id) {
        DotAction.Builtin.SEARCH -> R.drawable.ic_dot_search
        DotAction.Builtin.AGENDA -> R.drawable.ic_dot_agenda
        DotAction.Builtin.APP_LIST -> R.drawable.ic_dot_apps
        DotAction.Builtin.SHADE -> R.drawable.ic_dot_shade
        DotAction.Builtin.CAMERA -> R.drawable.ic_dot_camera
        DotAction.Builtin.QUICK_SETTINGS -> R.drawable.ic_dot_quick
        DotAction.Builtin.FLASHLIGHT -> R.drawable.ic_dot_flashlight
        DotAction.Builtin.FLIP_LIGHT_DARK -> R.drawable.ic_dot_flip
        DotAction.Builtin.LOCK_SCREEN -> R.drawable.ic_dot_lock
        DotAction.Builtin.WORK_PROFILE -> R.drawable.ic_dot_work
        else -> R.drawable.ic_settings
    }

    /** Actions the picker lists on this device: no flashlight without a flash unit, no work action without a work profile. */
    fun available(context: Context, torch: DotTorch): List<String> = DotAction.Builtin.ALL.filter {
        when (it) {
            DotAction.Builtin.FLASHLIGHT -> torch.hasFlash
            DotAction.Builtin.LOCK_SCREEN -> LockService.supported
            DotAction.Builtin.WORK_PROFILE -> DotWork.offered(context)
            else -> true
        }
    }
}

/**
 * The full-screen action picker (spec 05 §9): remove option (when something is assigned), built-in actions, then all
 * apps in the app list's order. An app row with shortcuts expands to them (task 004 A2). A search field filters by name
 * with search's matching. A letter strip (task 004 A1) scrolls the list; releasing it never assigns anything.
 */
@SuppressLint("ViewConstructor")
class DotPicker(context: Context, private val app: LauncherApp, private val shortcuts: DotShortcuts) : FrameLayout(context) {

    /** Called with the choice; the host closes the picker. */
    var onChoose: (DotAction) -> Unit = {}
    var onClear: () -> Unit = {}
    var onBack: () -> Unit = {}
    /** The built-in actions to list on this device. */
    var builtins: () -> List<String> = { DotAction.Builtin.ALL }

    private sealed interface Item {
        val key: String
        data object Clear : Item { override val key = "clear" }
        class Header(val text: Int) : Item { override val key get() = "h$text" }
        class Builtin(val id: String) : Item { override val key get() = "b$id" }
        class App(val entry: AppEntry) : Item { override val key get() = "a" + entry.key.id }
        class Shortcut(val info: ShortcutInfo, val serial: Long, var icon: Bitmap?) : Item { override val key get() = "s$serial/${info.`package`}/${info.id}" }
        class Note(val text: Int, val owner: String) : Item { override val key get() = "n$owner" }
        data object Tip : Item { override val key = "tip" }
    }

    private var gesture = Gesture.TAP
    private var current: DotAction? = null
    private var showTip = false
    private var apps: List<AppEntry> = emptyList()
    private val expanded = HashSet<String>()
    private val shortcutRows = HashMap<String, List<Item>>() // by app key id; Note rows for none / unavailable
    private var items: List<Item> = emptyList()
    /** "serial/package" of the apps known to offer shortcuts; kept between visits so rows never wait for the answer (A2). */
    private val withShortcuts = HashSet<String>()
    private var shortcutsAnswered = false
    private var openGen = 0
    private var closing = false
    /** Letters of the strip after its top marker (apps in the picker, in list order). */
    private var stripLetters: List<String> = emptyList()
    private var scrubbing = false

    private val title = TextView(context)
    private val field = EditText(context)
    private val list = dev.cleanroom.launcher.ui.SpringyRecyclerView(context).apply { defaultFocusHighlightEnabled = false }
    private val scrubber = ScrubberView(context)
    private var stripLeft = false
    private var stripBoth = true
    private val back = ImageView(context)
    private var insetTop = 0
    private var insetBottom = 0
    private var insetL = 0
    private var insetR = 0

    init {
        visibility = View.GONE
        isClickable = true; defaultFocusHighlightEnabled = false
        dev.cleanroom.launcher.ui.TouchShield.on(this)
        val col = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val bar = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPaddingRelative(dpi(4f), dpi(4f), dpi(16f), dpi(4f))
        }
        back.apply {
            setImageResource(R.drawable.ic_arrow_back)
            contentDescription = context.getString(android.R.string.cancel)
            setPadding(dpi(12f), dpi(12f), dpi(12f), dpi(12f))
            setOnClickListener { onBack() }
        }
        bar.addView(back, LinearLayout.LayoutParams(dpi(48f), dpi(48f)))
        title.apply { textSize = 20f; maxLines = 1; ellipsize = TextUtils.TruncateAt.END; setPaddingRelative(dpi(8f), 0, 0, 0); textDirection = View.TEXT_DIRECTION_LOCALE }
        bar.addView(title)
        col.addView(bar)
        field.apply {
            textDirection = View.TEXT_DIRECTION_FIRST_STRONG_LTR; textAlignment = View.TEXT_ALIGNMENT_VIEW_START // typed text reads in its own order (QA r23 usability 1)
            hint = context.getString(R.string.dot_picker_search)
            textSize = 16f; isSingleLine = true
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI
            setPadding(dpi(20f), 0, dpi(20f), 0); gravity = Gravity.CENTER_VERTICAL or Gravity.START; textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
                override fun afterTextChanged(s: Editable?) = rebuild()
            })
        }
        col.addView(field, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dpi(48f)).apply {
            setMargins(dpi(16f), dpi(4f), dpi(16f), dpi(8f))
        })
        list.layoutManager = LinearLayoutManager(context)
        list.adapter = Adapter()
        list.itemAnimator = null
        list.clipToPadding = true // QA r18/r19: rows end at the navigation bar's top, like the app list
        // Answer 006 S1: a visible gap above the first app of every letter section.
        list.addItemDecoration(object : RecyclerView.ItemDecoration() {
            override fun getItemOffsets(out: android.graphics.Rect, view: View, parent: RecyclerView, state: RecyclerView.State) {
                out.top = gapAbove(parent.getChildAdapterPosition(view))
            }
        })
        list.addOnChildAttachStateChangeListener(object : RecyclerView.OnChildAttachStateChangeListener {
            override fun onChildViewAttachedToWindow(view: View) { applySpot(view) }
            override fun onChildViewDetachedFromWindow(view: View) = Unit
        })
        val host = FrameLayout(context)
        host.addView(list, LayoutParams(-1, -1))
        scrubber.visibility = View.GONE
        scrubber.indicatorBesideStrip = true
        scrubber.listener = object : ScrubberView.Listener {
            override fun onScrubStart(index: Int) {
                scrubbing = true; list.stopScroll()
                spotFade?.let { it.removeAllListeners(); it.cancel() }
                spotActive = app.settings.state.value?.scrubOnlySection ?: true
                scrubTo(index)
            }
            override fun onScrubSelect(index: Int) = scrubTo(index)
            override fun onScrubEnd(index: Int) { // only scrolls: never assigns
                scrubbing = false; scrubber.highlightIndex = index
                endSpotlight()
            }
        }
        host.addView(scrubber, LayoutParams(-1, -1))
        list.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(rv: RecyclerView, dx: Int, dy: Int) {
                // QA r19 p2: also called (0, 0) after the layout a scrub's jump causes; rows rebound or kept by that layout
                // get the spotlight for their new positions (a stationary press makes only one scrubTo, before the layout).
                spotRange?.let { setSpot(it, spotAlpha) }
                if (!scrubbing) scrubber.highlightIndex = sectionAtTop()
            }
        })
        col.addView(host, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        addView(col, LayoutParams(-1, -1))
        applyTheme(ThemeManager.current)
    }

    // Task 010 B1: a new icon style reaches the open picker too.
    @android.annotation.SuppressLint("NotifyDataSetChanged")
    private val onIconStyle: () -> Unit = { if (isOpen) list.adapter?.notifyDataSetChanged() }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); app.icons.restyleListeners.add(onIconStyle) }
    override fun onDetachedFromWindow() { app.icons.restyleListeners.remove(onIconStyle); super.onDetachedFromWindow() }

    /** Task 007 B: the screen, its bar, field and strip follow the theme at once; the rows re-read it when re-bound. */
    @android.annotation.SuppressLint("NotifyDataSetChanged")
    fun applyTheme(t: Theme) {
        setBackgroundColor(t.colors.pickerBackground)
        title.setTextColor(t.colors.textPrimary); title.typeface = ThemeKit.typeface(context, t.type.body)
        ThemeKit.tintIcon(back, t.colors.textPrimary)
        field.setHintTextColor(t.colors.textSecondary); field.setTextColor(t.colors.textPrimary)
        field.typeface = ThemeKit.typeface(context, t.type.body)
        field.background = if (t.look.edge == 0) ThemeKit.rounded(t.colors.tileSelected, context.dp(t.shapes.pickerFieldDp))
            else dev.cleanroom.launcher.theme.HomeKit.surface(context, t, t.colors.field, context.dp(t.shapes.pickerFieldDp), trim = false) // task 008: as the other search fields
        scrubber.applyTheme(t)
        list.adapter?.notifyDataSetChanged()
    }

    fun setInsets(l: Int, t: Int, r: Int, b: Int) {
        insetL = l; insetTop = t; insetR = r; insetBottom = b
        (getChildAt(0) as View).setPadding(l, t, r, 0)
        scrubber.insetBottom = b
        padList()
    }

    /** Rows leave room for the strip on its edge (04 B1) and a smaller margin on the other edge when both edges work. */
    private fun padList() {
        val strip = scrubber.visibility == View.VISIBLE
        val own = if (strip) scrubber.touchWidth + dpi(4f) else 0
        // Rows clear the touch area of every edge that works as a strip, so a tap on a row never lands in a strip area.
        // The second edge is narrower here (QA r14 part 2: rows were squeezed into x 290-890 and names broke mid-word).
        val other = if (strip && stripBoth) scrubber.secondTouchWidth + dpi(4f) else 0
        var l = if (stripLeft) own else other
        var r = if (stripLeft) other else own
        // Where the rows begin (left in LTR, right in RTL) the letter indicator would cover the icons: that side gets the room it needs.
        val extra = if (strip) dpi(24f) else 0
        val rtl = resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
        if (!rtl && l > 0) l += extra
        if (rtl && r > 0) r += extra
        list.setPadding(l, 0, r, insetBottom)
    }

    /** Follows the strip-side and both-edges settings: the strip and the row padding change together, also while open. */
    fun applyStripSettings() {
        app.settings.state.value?.let { stripLeft = it.stripLeft; stripBoth = it.stripBothEdges }
        scrubber.leftSide = stripLeft; scrubber.bothEdges = stripBoth
        app.settings.state.value?.let { scrubber.larger = it.stripLarger; scrubber.tilt = it.letterTilt; scrubber.travel = it.letterTravel; scrubber.distance = it.letterDistance }
        padList()
    }

    /** True while the picker is shown and not on its way out: a closing picker no longer takes touches or counts as open. */
    val isOpen get() = visibility == View.VISIBLE && !closing

    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean = if (closing) false else super.dispatchTouchEvent(ev)

    /** [tip]: the picker was opened by tapping the unassigned button: it also says how to reach the options menu (003 A05.1). */
    private var lastDir = -1

    fun open(g: Gesture, cur: DotAction?, ordered: List<AppEntry>, tip: Boolean = false) {
        gesture = g; current = cur; apps = ordered; showTip = tip
        val gen = ++openGen; closing = false
        applyStripSettings()
        expanded.clear(); shortcutRows.clear(); drawing.clear()
        // Nothing of an earlier visit may survive: rows are rebound from scratch (QA r5 S1: stale "Current" marks).
        // After a language change that flips the direction, rows made before it must not be reused with their old resolved
        // paddings (QA r11 visual 1): the adapter is set again so every row is made new.
        val dir = resources.configuration.layoutDirection
        if (dir != lastDir) { lastDir = dir; list.recycledViewPool.clear(); list.adapter = Adapter(); padList() }
        items = emptyList(); sigs = emptyList(); list.adapter?.notifyDataSetChanged()
        field.setText("")
        field.hint = context.getString(R.string.dot_picker_search) // follows a language change made since the picker was built (QA r14 part 2)
        title.text = context.getString(R.string.dot_picker_title, context.getString(DotButton.gestureLabel(g)).lowercase())
        rebuild()
        list.scrollToPosition(0)
        visibility = View.VISIBLE
        // Short slide and fade with a little overshoot; the picker takes touches from the first frame (D2).
        Motion.slideFadeIn(this, dp(40f))
        refreshShortcutFlags(gen)
    }

    /** [animate] false: gone at once (Home button, hand-over to another panel). A touch during the exit passes through. */
    fun close(animate: Boolean = true) {
        if (visibility != View.VISIBLE || closing) { if (!animate && closing) finishClose(++openGen); return }
        hideKeyboard()
        val gen = ++openGen
        if (!animate) { animate().cancel(); finishClose(gen); return }
        closing = true
        Motion.slideFadeOut(this, dp(24f)) { finishClose(gen) }
    }

    private fun finishClose(gen: Int) {
        if (gen != openGen) return // reopened meanwhile
        animate().cancel()
        closing = false
        visibility = View.GONE
        alpha = 1f; translationY = 0f
    }

    /** One background pass per visit; the previous answer is used meanwhile so the expand controls do not flicker in late. */
    private fun refreshShortcutFlags(gen: Int) {
        val pairs = apps.map { it.packageName to it.key.serial }
        app.scope.launch {
            val found = withContext(Dispatchers.IO) { shortcuts.withShortcuts(pairs) }
            if (gen != openGen || found == null) return@launch
            val changed = !shortcutsAnswered || found != withShortcuts
            shortcutsAnswered = true
            if (changed) { withShortcuts.clear(); withShortcuts.addAll(found); if (isOpen) rebuild() }
        }
    }

    private fun hasShortcuts(e: AppEntry) = shortcuts.key(e.packageName, e.key.serial) in withShortcuts

    fun updateApps(ordered: List<AppEntry>) { if (isOpen) { apps = ordered; rebuild() } }

    // ---- letter strip (task 004 A1)

    private fun letterOf(e: AppEntry) = e.norm.indexLetter.toString()

    /** Top marker = the head of the picker (built-in actions); then one item per letter that has an app. Hidden while the search field has text. */
    private fun updateStrip(filtering: Boolean) {
        val letters = if (filtering) emptyList() else apps.map { letterOf(it) }.distinct()
        stripLetters = letters
        val show = letters.isNotEmpty()
        scrubber.items = listOf<StripItem>(StripItem.Actions) + letters.map { StripItem.Letter(it) }
        val vis = if (show) View.VISIBLE else View.GONE
        if (scrubber.visibility != vis) { scrubber.visibility = vis; padList() }
    }

    /** Space above row [i]: the section gap above the first app of a letter (not the first one, which follows its header). */
    private fun gapAbove(i: Int): Int {
        val it = items.getOrNull(i) as? Item.App ?: return 0
        var j = i - 1
        while (j >= 0 && (items[j] is Item.Shortcut || items[j] is Item.Note)) j--
        val prev = items.getOrNull(j) as? Item.App ?: return 0
        return if (letterOf(prev.entry) != letterOf(it.entry)) sdpi(SECTION_GAP_DP) else 0
    }

    // Answer 006: while scrubbing (setting on) only the selected section is drawn; the rest of the same list is hidden, so
    // the release shows the other sections again around the section without moving anything.
    private var spotActive = false
    private var spotRange: IntRange? = null
    private var spotAlpha = 0f
    private var spotFade: android.animation.ValueAnimator? = null

    private fun applySpot(view: View) {
        val r = spotRange
        val pos = list.getChildAdapterPosition(view)
        view.alpha = if (r == null || pos < 0 || pos in r) 1f else spotAlpha
    }
    private fun setSpot(range: IntRange?, alpha: Float) {
        spotRange = range; spotAlpha = alpha
        for (i in 0 until list.childCount) applySpot(list.getChildAt(i))
    }
    private fun endSpotlight() {
        if (!spotActive) return
        spotActive = false
        val r = spotRange ?: return
        val a = android.animation.ValueAnimator.ofFloat(spotAlpha, 1f).setDuration(SPOT_RETURN_MS)
        a.addUpdateListener { setSpot(r, it.animatedValue as Float) }
        a.addListener(object : android.animation.AnimatorListenerAdapter() {
            override fun onAnimationEnd(an: android.animation.Animator) { if (spotRange === r) setSpot(null, 1f) }
        })
        spotFade = a; a.start()
    }

    private fun scrubTo(index: Int) {
        val lm = list.layoutManager as LinearLayoutManager
        val firstApp = items.indexOfFirst { it is Item.App }
        val pos: Int
        val range: IntRange
        if (index <= 0) {
            pos = 0
            // the built-in actions at the head: everything before the apps (the "Apps" header belongs to the apps)
            val end = if (firstApp < 0) items.size else if (items.getOrNull(firstApp - 1) is Item.Header) firstApp - 1 else firstApp
            range = 0 until end
        } else {
            val letter = stripLetters.getOrNull(index - 1) ?: return
            pos = items.indexOfFirst { it is Item.App && letterOf(it.entry) == letter }
            if (pos < 0) return
            val next = stripLetters.getOrNull(index)
            val end = if (next == null) items.size else items.indexOfFirst { it is Item.App && letterOf(it.entry) == next }.let { if (it < 0) items.size else it }
            range = pos until end
        }
        // Answer 009 §2 (L6): the first app of the section sits with its top at the placement line (one third of the list's
        // visible area), like the app list; near the end the list stops at its end, the built-in actions keep it at its top.
        val line = if (index <= 0) 0 else dev.cleanroom.launcher.list.SectionPlacement.line(list.height - list.paddingTop - list.paddingBottom)
        lm.scrollToPositionWithOffset(pos, line - gapAbove(pos))
        if (spotActive) setSpot(range, 0f)
    }
    /** Strip index of the section at the placement line of the list (answer 009 §2), for the resting highlight. */
    private fun sectionAtTop(): Int {
        val lm = list.layoutManager as LinearLayoutManager
        if (lm.findFirstVisibleItemPosition() < 0) return 0
        val lineY = list.paddingTop + dev.cleanroom.launcher.list.SectionPlacement.line(list.height - list.paddingTop - list.paddingBottom) + 1f
        var i = -1
        for (k in 0 until list.childCount) { val c = list.getChildAt(k); if (c.top <= lineY) { val p = list.getChildAdapterPosition(c); if (p > i) i = p } }
        if (i < 0) i = lm.findFirstVisibleItemPosition()
        while (i > 0 && (items.getOrNull(i) is Item.Shortcut || items.getOrNull(i) is Item.Note)) i-- // belongs to the app above
        val a = items.getOrNull(i) as? Item.App ?: return 0
        return stripLetters.indexOf(letterOf(a.entry)) + 1
    }

    fun hideKeyboard() {
        context.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(windowToken, 0)
        field.clearFocus()
    }

    private fun rebuild() {
        val text = field.text.toString().trim()
        val out = ArrayList<Item>()
        val cur = current
        if (showTip && text.isEmpty()) out.add(Item.Tip)
        if (cur != null && text.isEmpty()) out.add(Item.Clear)
        val builtins = builtins().filter { text.isEmpty() || DotBuiltins.name(context, it).contains(text, ignoreCase = true) }
        if (builtins.isNotEmpty()) {
            out.add(Item.Header(R.string.dot_picker_actions))
            builtins.forEach { out.add(Item.Builtin(it)) }
        }
        val shown = if (text.isEmpty()) apps else {
            val q = app.search.query(text)
            if (q.isEmpty) apps else app.search.search(apps, q, emptyMap()).map { it.entry }
        }
        if (shown.isNotEmpty()) {
            out.add(Item.Header(R.string.dot_picker_apps))
            for (e in shown) {
                out.add(Item.App(e))
                if (e.key.id in expanded) shortcutRows[e.key.id]?.let { out.addAll(it) }
            }
        }
        applyItems(out)
        updateStrip(text.isNotEmpty())
    }

    /** What a row shows besides its key, so that the diff rebinds exactly the rows whose look changed. */
    private fun sig(i: Item): String = when (i) {
        is Item.App -> i.key + (i.entry.key.id in expanded) + isCurrent(i) + hasShortcuts(i.entry)
        is Item.Shortcut -> i.key + (i.icon != null) + isCurrent(i)
        is Item.Builtin -> i.key + isCurrent(i)
        else -> i.key
    }

    private fun isCurrent(i: Item.App): Boolean {
        val c = current
        return c is DotAction.App && c.component == i.entry.key.component && c.serial == i.entry.key.serial
    }

    private fun isCurrent(i: Item.Builtin) = (current as? DotAction.Builtin)?.builtinId == i.id

    private fun isCurrent(i: Item.Shortcut): Boolean {
        val c = current
        return c is DotAction.Shortcut && c.shortcutId == i.info.id && c.packageName == i.info.`package` && c.serial == i.serial
    }

    private var sigs: List<String> = emptyList()

    /**
     * Updates the list in place. A full refresh (notifyDataSetChanged) would rebuild the rows, and a screen reader's
     * accessibility focus on a row's control (the shortcuts chevron) would be lost; the diff keeps the same views.
     */
    private fun applyItems(new: List<Item>) {
        val oldItems = items; val oldSigs = sigs
        val newSigs = new.map { sig(it) }
        val diff = androidx.recyclerview.widget.DiffUtil.calculateDiff(object : androidx.recyclerview.widget.DiffUtil.Callback() {
            override fun getOldListSize() = oldItems.size
            override fun getNewListSize() = new.size
            override fun areItemsTheSame(a: Int, b: Int) = oldItems[a].key == new[b].key
            override fun areContentsTheSame(a: Int, b: Int) = oldSigs[a] == newSigs[b]
        }, false)
        items = new; sigs = newSigs
        diff.dispatchUpdatesTo(list.adapter!!)
    }

    private fun toggle(e: AppEntry) {
        val id = e.key.id
        if (!expanded.add(id)) { expanded.remove(id); rebuild(); announceToggle(e, false); return }
        rebuild() // the control shows its new state at once, even while the shortcuts are still being read
        announceToggle(e, true)
        if (id in shortcutRows) { rebuild(); return }
        app.scope.launch {
            val infos = withContext(Dispatchers.IO) { shortcuts.list(e.packageName, e.key.serial) }
            val rows: List<Item> = when {
                infos == null -> listOf(Item.Note(R.string.dot_picker_shortcuts_unavailable, id))
                infos.isEmpty() -> listOf(Item.Note(R.string.dot_picker_shortcuts_none, id))
                else -> infos.map { Item.Shortcut(it, e.key.serial, null) }
            }
            shortcutRows[id] = rows
            rebuild()
            for (r in rows) if (r is Item.Shortcut) {
                val bmp = withContext(Dispatchers.IO) { try { pictures.shortcut(r.info)?.let { pictures.make(it, iconSize, place) } } catch (e: Exception) { null } }
                r.icon = bmp
                val i = items.indexOf(r)
                if (i >= 0) list.adapter?.notifyItemChanged(i)
            }
        }
    }

    /** Keeps accessibility focus on the control and says its new state (the view is the same instance after the diff). */
    private fun announceToggle(e: AppEntry, open: Boolean) {
        val am = context.getSystemService(android.view.accessibility.AccessibilityManager::class.java)
        if (am == null || !am.isEnabled) return
        val i = items.indexOfFirst { it is Item.App && it.entry.key.id == e.key.id }
        val chevron = (list.findViewHolderForAdapterPosition(i)?.itemView as? Row)?.chevronView ?: return
        val msg = context.getString(if (open) R.string.dot_picker_state_open else R.string.dot_picker_state_closed)
        chevron.post {
            if (!chevron.isAccessibilityFocused) chevron.performAccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null) // regain it if anything dropped it
            @Suppress("DEPRECATION") chevron.announceForAccessibility(msg)
        }
    }

    // ---- the icons without plates (task 027 A3)

    private val pictures get() = app.dotResolver.pictures
    /** The size setting scales them as it does the rows. */
    private val iconSize get() = IconSize.PICKER.times(UiScale.factor / UiScale.STEPS[UiScale.DEFAULT_STEP])
    private val place get() = sdpi(CompactRows.ICON_LARGE)
    private val drawing = HashSet<String>()

    /** The row's icon, or null while it is being drawn; the row is bound again then. */
    private fun rowIcon(row: Item.App): DotIcon? {
        val size = iconSize; val px = place
        pictures.rowReady(row.entry, size, px)?.let { return it }
        if (drawing.add(row.key)) app.scope.launch {
            withContext(Dispatchers.IO) { try { pictures.row(row.entry, size, px) } catch (e: Exception) { null } } ?: return@launch // stays in [drawing]: not tried again in this visit
            drawing.remove(row.key)
            val i = items.indexOfFirst { it.key == row.key }
            if (i >= 0 && isOpen) list.adapter?.notifyItemChanged(i)
            if (drawing.isEmpty()) withContext(Dispatchers.IO) { pictures.save() }
        }
        return null
    }

    private inner class Adapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        override fun getItemCount() = items.size
        override fun getItemViewType(position: Int) = when (items[position]) {
            is Item.Header -> 0
            is Item.Note -> 1
            is Item.Tip -> 3
            else -> 2
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val v = when (viewType) {
                0 -> TextView(context).apply {
                    textSize = 13f * UiScale.factor; isAllCaps = true; textDirection = View.TEXT_DIRECTION_LOCALE
                    setPadding(dpi(24f), dpi(16f), dpi(24f), dpi(4f))
                }
                1 -> TextView(context).apply {
                    textSize = 13f * UiScale.factor
                    setPaddingRelative(dpi(88f), dpi(4f), dpi(24f), dpi(8f)); textDirection = View.TEXT_DIRECTION_LOCALE
                }
                3 -> TextView(context).apply {
                    textSize = 14f * UiScale.factor; setText(R.string.dot_picker_tip); textDirection = View.TEXT_DIRECTION_LOCALE
                    setPadding(dpi(24f), dpi(12f), dpi(24f), dpi(12f))
                }
                else -> Row(context)
            }
            v.layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            if (viewType == 3) (v.layoutParams as RecyclerView.LayoutParams).setMargins(dpi(16f), dpi(4f), dpi(16f), dpi(8f))
            return object : RecyclerView.ViewHolder(v) {}
        }

        /** Task 015 D1: an app row's place among the app rows. */
        private fun place(position: Int): Int { var n = 0; for (k in 0 until position) if (items[k] is Item.App) n++; return n }

        override fun onBindViewHolder(h: RecyclerView.ViewHolder, position: Int) {
            val th = ThemeManager.current
            val body = ThemeKit.typeface(context, th.type.body)
            when (val it = items[position]) {
                is Item.Header -> (h.itemView as TextView).apply { setText(it.text); setTextColor(th.colors.accent); typeface = body }
                is Item.Note -> (h.itemView as TextView).apply { setText(it.text); setTextColor(th.colors.textSecondary); typeface = body }
                is Item.Tip -> (h.itemView as TextView).apply {
                    setTextColor(th.colors.textPrimary); typeface = body
                    background = if (th.look.edge == 0) ThemeKit.rounded(th.colors.divider, context.dp(th.shapes.tipDp)) else dev.cleanroom.launcher.theme.HomeKit.surface(context, th, th.colors.field, context.dp(th.shapes.tipDp))
                }
                is Item.Clear -> (h.itemView as Row).bind(
                    null, R.drawable.ic_dot_unset, context.getString(R.string.dot_picker_clear), false, 0, false,
                ) { onClear() }
                is Item.Builtin -> (h.itemView as Row).bind(
                    null, DotBuiltins.symbol(it.id), DotBuiltins.name(context, it.id),
                    (current as? DotAction.Builtin)?.builtinId == it.id, 0, false,
                    sub = if (it.id == DotAction.Builtin.LOCK_SCREEN) context.getString(R.string.dot_picker_needs_access) else null,
                ) { onChoose(DotAction.Builtin(it.id)) }
                is Item.App -> {
                    val e = it.entry
                    val bare = app.icons.plate.kind == dev.cleanroom.launcher.theme.PlateKind.NONE // 027 A3: with plates in use the rows are as Home's
                    val face = if (bare) null else app.icons.cached(e)
                    if (!bare && face == null) app.icons.load(e) { val i = items.indexOf(it); if (i >= 0) list.adapter?.notifyItemChanged(i) }
                    val picture = if (bare) rowIcon(it) else null
                    val c = current
                    (h.itemView as Row).bind(
                        picture?.bitmap, 0, e.label, c is DotAction.App && c.component == e.key.component && c.serial == e.key.serial,
                        0, hasShortcuts(e), e.key.id in expanded, { toggle(e) }, DotResolver.workLabel(context, e.label, e.isWork),
                        face = face, faceId = e.key.id, place = place(position), tinted = picture?.mono == true,
                    ) { onChoose(DotAction.App(e.key.component, e.key.serial)) }
                }
                is Item.Shortcut -> {
                    val c = current
                    val si = it.info
                    (h.itemView as Row).bind(
                        it.icon, if (it.icon == null) R.drawable.ic_dot_unset else 0, si.shortLabel?.let { dev.cleanroom.launcher.text.Clip.of(it, dev.cleanroom.launcher.text.Clip.LABEL) } ?: si.id,
                        c is DotAction.Shortcut && c.shortcutId == si.id && c.packageName == si.`package` && c.serial == it.serial,
                        dpi(40f), false,
                    ) { onChoose(DotAction.Shortcut(si.`package`, si.id, it.serial)) }
                }
            }
        }
    }

    /** True when [tv]'s text layout is cut by its view (wrong width or height at the time of measuring). */
    private fun nameNeedsRemeasure(tv: TextView): Boolean {
        val lay = tv.layout ?: return false
        if (tv.width <= 0) return false
        val availH = tv.height - tv.compoundPaddingTop - tv.compoundPaddingBottom
        return lay.height > availH
    }

    /** One picker row: icon, name, current mark, optional expand chevron. */
    private inner class Row(context: Context) : LinearLayout(context) {
        private val icon = ImageView(context)
        private val name = TextView(context)
        private val mark = TextView(context)
        private val subText = TextView(context)
        private val chevron = ImageView(context)
        val chevronView: View get() = chevron

        init {
            orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            minimumHeight = sdpi(CompactRows.PICKER_ROW)
            clipChildren = false; clipToPadding = false // a plate reaches a little beyond the icon's place
            addView(icon, LayoutParams(sdpi(CompactRows.ICON_LARGE), sdpi(CompactRows.ICON_LARGE)))
            name.apply { textDirection = View.TEXT_DIRECTION_LOCALE; textSize = CompactRows.LABEL * UiScale.factor; maxLines = 2; ellipsize = TextUtils.TruncateAt.END }
            subText.apply { textDirection = View.TEXT_DIRECTION_LOCALE; textSize = 12f * UiScale.factor; maxLines = 1; ellipsize = TextUtils.TruncateAt.END }
            val names = LinearLayout(context).apply { orientation = VERTICAL; setPaddingRelative(dpi(16f), 0, dpi(8f), 0); addView(name); addView(subText) }
            addView(names, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            mark.apply { textSize = 12f * UiScale.factor; setText(R.string.dot_picker_current) }
            addView(mark)
            chevron.apply {
                setImageResource(R.drawable.ic_dot_chevron)
                setPadding(dpi(12f), dpi(12f), dpi(12f), dpi(12f))
                contentDescription = context.getString(R.string.dot_picker_expand)
            }
            addView(chevron, LayoutParams(sdpi(48f), sdpi(48f)).apply { marginStart = dpi(4f) })
        }

        /**
         * QA r9 visual 2: once, after a fresh install, a two-line name was drawn on one line ("Pull down"): the text had been
         * laid out at a different width than the final one and the row kept that height. A name whose text layout is taller than
         * its view is measured again (once per bind).
         */
        private var healed = false // once per bind: no layout loop
        override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
            super.onLayout(changed, l, t, r, b)
            if (!healed && nameNeedsRemeasure(name)) { healed = true; android.util.Log.i("DotPicker", "name layout did not fit its view, measured again"); post { name.forceLayout(); (name.parent as? View)?.forceLayout(); requestLayout() } }
        }

        fun bind(
            bmp: Bitmap?, symbol: Int, label: String, isCurrent: Boolean, indent: Int, expandable: Boolean,
            isExpanded: Boolean = false, onExpand: (() -> Unit)? = null, spokenLabel: String = label, sub: String? = null,
            face: dev.cleanroom.launcher.data.IconFace? = null, faceId: String = "", place: Int = 0, tinted: Boolean = false, onClick: () -> Unit,
        ) {
            healed = false
            val th = ThemeManager.current
            val body = ThemeKit.typeface(context, th.type.body)
            background = ThemeKit.ripple(th.colors.ripple)
            name.setTextColor(th.colors.textPrimary); name.typeface = body
            subText.setTextColor(th.colors.textSecondary); subText.typeface = body
            mark.setTextColor(th.colors.accent); mark.typeface = body
            ThemeKit.tintIcon(chevron, th.colors.textPrimary)
            val dir = LabelDirection.textDirection(layoutDirection == View.LAYOUT_DIRECTION_RTL)
            name.textDirection = dir; subText.textDirection = dir
            name.textAlignment = View.TEXT_ALIGNMENT_VIEW_START; subText.textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            subText.text = sub; subText.visibility = if (sub == null) View.GONE else View.VISIBLE
            setPaddingRelative(dpi(12f) + indent, dpi(4f), dpi(8f), dpi(4f))
            if (face != null) { icon.showFace(face, sdpi(CompactRows.ICON_LARGE), faceId, place, sdpi(CompactRows.PICKER_ROW) - dpi(4f).toFloat()); icon.setPadding(0, 0, 0, 0) }
            else if (bmp != null) { icon.setImageBitmap(bmp); if (tinted) icon.setColorFilter(th.colors.textPrimary) else icon.clearColorFilter(); icon.setPadding(0, 0, 0, 0) }
            else if (symbol != 0) { icon.setImageBitmap(pictures.own(symbol, iconSize, this@DotPicker.place).bitmap); icon.setColorFilter(th.colors.textPrimary); icon.setPadding(0, 0, 0, 0) }
            else { icon.setImageDrawable(null) }
            name.text = label
            mark.visibility = if (isCurrent) View.VISIBLE else View.GONE
            chevron.visibility = if (expandable) View.VISIBLE else View.GONE
            chevron.rotation = if (isExpanded) 180f else 0f
            chevron.setOnClickListener { onExpand?.invoke() }
            // A screen reader must tell open from closed: label, state and the expand/collapse action follow the state.
            chevron.contentDescription = context.getString(if (isExpanded) R.string.dot_picker_collapse else R.string.dot_picker_expand)
            ViewCompat.setStateDescription(chevron, context.getString(if (isExpanded) R.string.dot_picker_state_open else R.string.dot_picker_state_closed))
            ViewCompat.setAccessibilityDelegate(chevron, object : AccessibilityDelegateCompat() {
                override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
                    super.onInitializeAccessibilityNodeInfo(host, info)
                    info.addAction(if (isExpanded) AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_COLLAPSE
                        else AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_EXPAND)
                }
                override fun performAccessibilityAction(host: View, action: Int, args: android.os.Bundle?): Boolean {
                    if (action == AccessibilityNodeInfoCompat.ACTION_EXPAND || action == AccessibilityNodeInfoCompat.ACTION_COLLAPSE) { onExpand?.invoke(); return true }
                    return super.performAccessibilityAction(host, action, args)
                }
            })
            contentDescription = spokenLabel + (if (sub != null) ", $sub" else "") + if (isCurrent) ", " + context.getString(R.string.dot_picker_current) else ""
            setOnClickListener { onClick() }
        }
    }
}
