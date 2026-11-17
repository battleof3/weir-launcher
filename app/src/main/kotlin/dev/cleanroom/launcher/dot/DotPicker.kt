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
import dev.cleanroom.launcher.model.AppEntry
import dev.cleanroom.launcher.ui.dp
import dev.cleanroom.launcher.ui.dpi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Names and symbols of the built-in actions. */
object DotBuiltins {
    fun name(c: Context, id: String) = c.getString(
        when (id) {
            DotAction.Builtin.SEARCH -> R.string.dot_b_search
            DotAction.Builtin.APP_LIST -> R.string.dot_b_apps
            DotAction.Builtin.SHADE -> R.string.dot_b_shade
            DotAction.Builtin.CAMERA -> R.string.dot_b_camera
            DotAction.Builtin.QUICK_SETTINGS -> R.string.dot_b_quick
            DotAction.Builtin.FLASHLIGHT -> R.string.dot_b_flash
            DotAction.Builtin.LOCK_SCREEN -> R.string.dot_b_lock
            DotAction.Builtin.WORK_PROFILE -> R.string.dot_b_work
            else -> R.string.dot_b_settings
        },
    )

    fun symbol(id: String) = when (id) {
        DotAction.Builtin.SEARCH -> R.drawable.ic_dot_search
        DotAction.Builtin.APP_LIST -> R.drawable.ic_dot_apps
        DotAction.Builtin.SHADE -> R.drawable.ic_dot_shade
        DotAction.Builtin.CAMERA -> R.drawable.ic_dot_camera
        DotAction.Builtin.QUICK_SETTINGS -> R.drawable.ic_dot_quick
        DotAction.Builtin.FLASHLIGHT -> R.drawable.ic_dot_flashlight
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
 * apps in the app list's order. An app row expands to its shortcuts. A search field filters by name with search's matching.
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

    private val title = TextView(context)
    private val field = EditText(context)
    private val list = RecyclerView(context).apply { defaultFocusHighlightEnabled = false }
    private val back = ImageView(context)
    private var insetTop = 0
    private var insetBottom = 0
    private var insetL = 0
    private var insetR = 0

    init {
        visibility = View.GONE
        setBackgroundColor(0xFF121519.toInt())
        isClickable = true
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
        title.apply { textSize = 20f; setTextColor(Color.WHITE); maxLines = 1; ellipsize = TextUtils.TruncateAt.END; setPaddingRelative(dpi(8f), 0, 0, 0); textDirection = View.TEXT_DIRECTION_LOCALE }
        bar.addView(title)
        col.addView(bar)
        field.apply {
            hint = context.getString(R.string.dot_picker_search)
            setHintTextColor(context.getColor(R.color.on_surface_dim))
            setTextColor(Color.WHITE); textSize = 16f; isSingleLine = true
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI
            background = GradientDrawable().apply { setColor(0x33FFFFFF); cornerRadius = context.dp(24f) }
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
        list.clipToPadding = false
        col.addView(list, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        addView(col, LayoutParams(-1, -1))
    }

    fun setInsets(l: Int, t: Int, r: Int, b: Int) {
        insetL = l; insetTop = t; insetR = r; insetBottom = b
        (getChildAt(0) as View).setPadding(l, t, r, 0)
        list.setPadding(0, 0, 0, b)
    }

    val isOpen get() = visibility == View.VISIBLE

    /** [tip]: the picker was opened by tapping the unassigned button: it also says how to reach the options menu (003 A05.1). */
    fun open(g: Gesture, cur: DotAction?, ordered: List<AppEntry>, tip: Boolean = false) {
        gesture = g; current = cur; apps = ordered; showTip = tip
        expanded.clear(); shortcutRows.clear()
        // Nothing of an earlier visit may survive: rows are rebound from scratch (QA r5 S1: stale "Current" marks).
        items = emptyList(); sigs = emptyList(); list.adapter?.notifyDataSetChanged()
        field.setText("")
        title.text = context.getString(R.string.dot_picker_title, context.getString(DotButton.gestureLabel(g)).lowercase())
        rebuild()
        list.scrollToPosition(0)
        visibility = View.VISIBLE
        alpha = 0f
        animate().cancel(); animate().alpha(1f).setDuration(120).start()
    }

    fun close() {
        if (!isOpen) return
        animate().cancel()
        visibility = View.GONE
        hideKeyboard()
    }

    fun updateApps(ordered: List<AppEntry>) { if (isOpen) { apps = ordered; rebuild() } }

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
    }

    /** What a row shows besides its key, so that the diff rebinds exactly the rows whose look changed. */
    private fun sig(i: Item): String = when (i) {
        is Item.App -> i.key + (i.entry.key.id in expanded) + isCurrent(i)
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
                val bmp = withContext(Dispatchers.IO) {
                    shortcuts.icon(r.info)?.let { d ->
                        val px = dpi(40f)
                        Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888).also { b -> d.setBounds(0, 0, px, px); d.draw(android.graphics.Canvas(b)) }
                    }
                }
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
                    textSize = 13f; setTextColor(context.getColor(R.color.accent)); isAllCaps = true; textDirection = View.TEXT_DIRECTION_LOCALE
                    setPadding(dpi(24f), dpi(16f), dpi(24f), dpi(4f))
                }
                1 -> TextView(context).apply {
                    textSize = 13f; setTextColor(context.getColor(R.color.on_surface_dim))
                    setPaddingRelative(dpi(88f), dpi(4f), dpi(24f), dpi(8f)); textDirection = View.TEXT_DIRECTION_LOCALE
                }
                3 -> TextView(context).apply {
                    textSize = 14f; setTextColor(Color.WHITE); setText(R.string.dot_picker_tip); textDirection = View.TEXT_DIRECTION_LOCALE
                    setPadding(dpi(24f), dpi(12f), dpi(24f), dpi(12f))
                    background = GradientDrawable().apply { setColor(0x1FFFFFFF); cornerRadius = context.dp(12f) }
                }
                else -> Row(context)
            }
            v.layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            if (viewType == 3) (v.layoutParams as RecyclerView.LayoutParams).setMargins(dpi(16f), dpi(4f), dpi(16f), dpi(8f))
            return object : RecyclerView.ViewHolder(v) {}
        }

        override fun onBindViewHolder(h: RecyclerView.ViewHolder, position: Int) {
            when (val it = items[position]) {
                is Item.Header -> (h.itemView as TextView).setText(it.text)
                is Item.Note -> (h.itemView as TextView).setText(it.text)
                is Item.Tip -> Unit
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
                    val bmp = app.icons.cached(e)
                    if (bmp == null) app.icons.load(e) { val i = items.indexOf(it); if (i >= 0) list.adapter?.notifyItemChanged(i) }
                    val c = current
                    (h.itemView as Row).bind(
                        bmp, 0, e.label, c is DotAction.App && c.component == e.key.component && c.serial == e.key.serial,
                        0, true, e.key.id in expanded, { toggle(e) }, DotResolver.workLabel(context, e.label, e.isWork),
                    ) { onChoose(DotAction.App(e.key.component, e.key.serial)) }
                }
                is Item.Shortcut -> {
                    val c = current
                    val si = it.info
                    (h.itemView as Row).bind(
                        it.icon, if (it.icon == null) R.drawable.ic_dot_unset else 0, si.shortLabel?.toString() ?: si.id,
                        c is DotAction.Shortcut && c.shortcutId == si.id && c.packageName == si.`package` && c.serial == it.serial,
                        dpi(40f), false,
                    ) { onChoose(DotAction.Shortcut(si.`package`, si.id, it.serial)) }
                }
            }
        }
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
            minimumHeight = dpi(56f)
            setBackgroundResource(android.R.drawable.list_selector_background)
            addView(icon, LayoutParams(dpi(36f), dpi(36f)))
            name.apply { textDirection = View.TEXT_DIRECTION_LOCALE; textSize = 16f; setTextColor(Color.WHITE); maxLines = 1; ellipsize = TextUtils.TruncateAt.END }
            subText.apply { textDirection = View.TEXT_DIRECTION_LOCALE; textSize = 12f; setTextColor(context.getColor(R.color.on_surface_dim)); maxLines = 1; ellipsize = TextUtils.TruncateAt.END }
            val names = LinearLayout(context).apply { orientation = VERTICAL; setPaddingRelative(dpi(16f), 0, dpi(8f), 0); addView(name); addView(subText) }
            addView(names, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            mark.apply { textSize = 12f; setTextColor(context.getColor(R.color.accent)); setText(R.string.dot_picker_current) }
            addView(mark)
            chevron.apply {
                setImageResource(R.drawable.ic_dot_chevron)
                setPadding(dpi(12f), dpi(12f), dpi(12f), dpi(12f))
                contentDescription = context.getString(R.string.dot_picker_expand)
            }
            addView(chevron, LayoutParams(dpi(48f), dpi(48f)).apply { marginStart = dpi(4f) })
        }

        fun bind(
            bmp: Bitmap?, symbol: Int, label: String, isCurrent: Boolean, indent: Int, expandable: Boolean,
            isExpanded: Boolean = false, onExpand: (() -> Unit)? = null, spokenLabel: String = label, sub: String? = null, onClick: () -> Unit,
        ) {
            subText.text = sub; subText.visibility = if (sub == null) View.GONE else View.VISIBLE
            setPaddingRelative(dpi(24f) + indent, dpi(4f), dpi(8f), dpi(4f))
            if (bmp != null) { icon.setImageBitmap(bmp); icon.clearColorFilter(); icon.setPadding(0, 0, 0, 0) }
            else if (symbol != 0) { icon.setImageResource(symbol); icon.setColorFilter(Color.WHITE); icon.setPadding(dpi(6f), dpi(6f), dpi(6f), dpi(6f)) }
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
