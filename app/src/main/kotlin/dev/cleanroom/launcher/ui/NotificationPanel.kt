package dev.cleanroom.launcher.ui

import android.annotation.SuppressLint
import android.app.ActivityOptions
import android.app.AlertDialog
import android.os.Bundle
import android.text.InputType
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ProgressBar
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import dev.cleanroom.launcher.notif.ActionInfo
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.content.res.ColorStateList
import android.os.Build
import android.os.Process
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import dev.cleanroom.launcher.theme.Theme
import dev.cleanroom.launcher.theme.ThemeKit
import dev.cleanroom.launcher.theme.ThemeManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.notif.AppId
import dev.cleanroom.launcher.notif.NotificationStore
import dev.cleanroom.launcher.notif.PanelEntry
import dev.cleanroom.launcher.notif.PanelText
import dev.cleanroom.launcher.notif.RelativeTime
import dev.cleanroom.launcher.notif.stableOrder
import kotlin.math.max
import kotlin.math.min

/**
 * The floating notification panel of one app (spec 06 §7): anchored to the row it was opened from, scrollable, never
 * full screen. Tapping outside closes it. Swiping an entry sideways dismisses it; ongoing ones spring back.
 */
@SuppressLint("ViewConstructor")
class NotificationPanel(context: Context, private val store: NotificationStore) : FrameLayout(context) {
    var onClose: () -> Unit = {}
    /** Optional setting: list the last messages of conversations. Read whenever an entry is bound (panel built at open). */
    var showLastMessages: () -> Boolean = { false }
    /** Called after a notification was opened, so that the host can note that the launcher is being left. */
    var onOpened: () -> Unit = {}
    /** Extra space kept free above the bottom inset for the dot button (0 when it is not shown): the panel never covers it. */
    var bottomReserve: () -> Int = { 0 }

    private var app: AppId? = null
    private var anchor = Rect()
    private var insetTop = 0
    private var insetBottom = 0
    private var ime = 0
    /** The entry whose reply field is open, and a counter that makes views forget typed text when the panel reopens. */
    private var replyKey: String? = null
    private var session = 0
    private var chooser: AlertDialog? = null
    private val adapter = PanelAdapter()
    private val title = TextView(context)
    private val card = CappedLinearLayout(context)
    private val list = SpringyRecyclerView(context).apply { defaultFocusHighlightEnabled = false }

    val isOpen get() = app != null

    init {
        visibility = GONE
        isClickable = true; defaultFocusHighlightEnabled = false
        TouchShield.on(this, card)
        isFocusable = false // takes touches, not a stop for the keyboard (nor is the card)
        setOnClickListener { close() }

        card.orientation = LinearLayout.VERTICAL
        card.isClickable = true; card.isFocusable = false; card.defaultFocusHighlightEnabled = false // swallow touches inside the card
        card.clipToOutline = true

        val header = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        title.apply { textAlignment = TEXT_ALIGNMENT_VIEW_START; textSize = 16f * UiScale.factor; maxLines = 1; ellipsize = TextUtils.TruncateAt.END }
        header.addView(title, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dpi(18f) })
        card.addView(header, LinearLayout.LayoutParams(-1, sdpi(52f)))

        list.layoutManager = object : LinearLayoutManager(context) {
            // A focus search that falls off the end (moving focus into or out of the reply field while entries are
            // updating) makes the list view re-attach a view it is still animating, which crashes. Not needed here.
            // No predictive animations: with a wrap_content list inside a capped card the list lays out twice per
            // pass (measure, then layout) and the pre-layout pass of an insert re-attached a holder it still owned
            // ("Called attach on a child which is not detached", QA r8). Entries change without item animations.
            override fun supportsPredictiveItemAnimations() = false
            override fun onFocusSearchFailed(focused: View, focusDirection: Int, recycler: RecyclerView.Recycler, state: RecyclerView.State): View? = null
        }
        list.adapter = adapter
        list.platformOverScroll(OVER_SCROLL_NEVER)
        list.itemAnimator = null // see above: structural changes are applied at once (the card resizes, a swipe already slid the entry out)
        card.addView(list, LinearLayout.LayoutParams(-1, -2))
        addView(card, LayoutParams(-1, -2))
        applyTheme(ThemeManager.current)
    }

    /** Task 007 B: the panel's dim, card, title and every visible entry follow the theme (live). */
    fun applyTheme(t: Theme) {
        setBackgroundColor(t.colors.scrimNotifications)
        card.elevation = dp(t.effects.elevationDp * 1.5f)
        card.background = dev.cleanroom.launcher.theme.HomeKit.surface(context, t, t.colors.panelCard ?: t.colors.surface, dp(t.shapes.cardDp))
        // The last entry keeps the space entries have between them from a stitch line (QA r26 p2).
        card.setPadding(0, 0, 0, if (t.look.materials?.trim is dev.cleanroom.launcher.theme.StitchTrim) dpi(14f) else 0)
        title.setTextColor(t.colors.textPrimary); title.typeface = ThemeKit.typeface(context, t.type.bold)
        for (i in 0 until list.childCount) (list.getChildAt(i) as? PanelItemView)?.applyTheme(t)
        chooser?.let { c -> if (c.isShowing) ThemeKit.style(c, t) }
    }

    /** The host shows the panel's short messages (replaces system toasts; Home's own message pill). */
    var onMessage: (CharSequence) -> Unit = {}
    private fun say(res: Int) = onMessage(context.getString(res))

    fun applyInsets(l: Int, t: Int, r: Int, b: Int) {
        insetTop = t; insetBottom = b
        setPadding(l, 0, r, 0)
    }

    /** Height of the keyboard (0 when hidden): the card then sits above it so a reply stays visible while typing. */
    fun applyIme(bottom: Int) {
        if (bottom == ime) return
        ime = bottom
        if (app != null) layoutCard()
    }

    /** Opens the panel for [id], anchored to [anchor] (in this view's coordinates). */
    fun show(id: AppId, label: String, anchor: Rect) {
        app = id
        title.text = label
        store.markSeen(id)
        val entries = store.panel(id)
        if (entries.isEmpty()) { app = null; return }
        session++; replyKey = null
        adapter.submit(entries, animate = false)
        list.stopScroll(); list.scrollToPosition(0) // a new session always starts at the top (also for another row of the same app)
        this.anchor = Rect(anchor)
        layoutCard()
        visibility = VISIBLE
        alpha = 0f
        card.scaleX = 1f; card.scaleY = 1f
        // Task 004 D1/D2: a quick fade-in and pop-up from the anchor (the row, or where it was); on at once with animations off.
        animate().cancel(); card.animate().cancel()
        if (!Motion.enabled(context)) { alpha = 1f; card.alpha = 1f; card.scaleX = 1f; card.scaleY = 1f; return }
        alpha = 0f; card.alpha = 0f
        animate().alpha(1f).setDuration(Motion.FAST).start()
        post {
            if (app == null) return@post
            val lp = card.layoutParams as LayoutParams
            val px = (anchor.exactCenterX() - card.left).coerceIn(0f, card.width.toFloat())
            val py = if (lp.gravity and Gravity.VERTICAL_GRAVITY_MASK == Gravity.BOTTOM) card.height.toFloat() else 0f
            Motion.popIn(card, px, py)
        }
    }

    private fun layoutCard() {
        // Never-laid-out (GONE) panel has height 0: use the parent's real height (display metrics exclude the navigation bar).
        val h = height.takeIf { it > 0 } ?: (parent as? View)?.height?.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels
        val gap = dpi(6f)
        val lp = card.layoutParams as LayoutParams
        lp.marginStart = dpi(12f); lp.marginEnd = dpi(12f)
        if (ime > 0) { // keyboard up: just above it, whatever the anchor
            lp.gravity = Gravity.BOTTOM; lp.bottomMargin = ime + gap; lp.topMargin = 0
            card.maxHeightPx = max(dpi(120f), min((h * 0.6f).toInt(), h - ime - insetTop - 2 * gap))
        } else {
            val below = h - insetBottom - bottomReserve() - anchor.bottom - gap
            val above = anchor.top - insetTop - gap
            val wanted = (h * 0.5f).toInt()
            if (below >= min(wanted, above) || below >= above) {
                lp.gravity = Gravity.TOP; lp.topMargin = anchor.bottom + gap; lp.bottomMargin = 0
                card.maxHeightPx = max(dpi(120f), min((h * 0.6f).toInt(), below))
            } else {
                lp.gravity = Gravity.BOTTOM; lp.bottomMargin = h - anchor.top + gap; lp.topMargin = 0
                card.maxHeightPx = max(dpi(120f), min((h * 0.6f).toInt(), above))
            }
        }
        card.layoutParams = lp
    }

    private fun hideKeyboard() {
        context.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(windowToken, 0)
        findFocus()?.clearFocus()
    }

    fun close() {
        if (app == null) return
        chooser?.dismiss(); chooser = null
        hideKeyboard()
        replyKey = null
        app = null
        animate().cancel()
        if (!Motion.enabled(context)) { visibility = GONE; onClose(); return }
        animate().alpha(0f).setDuration(Motion.EXIT).withEndAction { if (app == null) visibility = GONE }.start()
        Motion.popOut(card) { }
        onClose()
    }

    /** Live update (spec 06 §7, §9): closes by itself when the last notification is gone. */
    fun refresh() {
        val id = app ?: return
        val entries = store.panel(id)
        if (entries.isEmpty()) { close(); return }
        if (replyKey != null && entries.none { it.n.key == replyKey }) replyKey = null
        // Stable order while open (round 6): entries keep their places when they update; new ones go after their §5 predecessor.
        val atTop = !list.canScrollVertically(-1)
        val ordered = stableOrder(adapter.items.map { it.n.key }, entries) { it.n.key }
        val firstBefore = adapter.items.firstOrNull()?.n?.key
        adapter.submit(ordered, animate = true)
        if (atTop && ordered.firstOrNull()?.n?.key != firstBefore) list.post { if (app != null) list.scrollToPosition(0) }
    }

    /** Clock, 12/24-hour setting, language or minute changed: the times of the entries on screen are made again. */
    fun refreshTimes() {
        for (i in 0 until list.childCount) (list.getChildAt(i) as? PanelItemView)?.refreshTime()
    }

    /** When the earliest time text of the entries on screen next changes by itself (Long.MAX_VALUE: none). */
    fun nextTimeChange(now: Long): Long {
        var m = Long.MAX_VALUE
        for (i in 0 until list.childCount) (list.getChildAt(i) as? PanelItemView)?.let { m = minOf(m, it.nextTimeChange(now)) }
        return m
    }

    // ------------------------------------------------------------------ actions (B06.5)

    private fun actionOptions(): Bundle? {
        if (Build.VERSION.SDK_INT < 34) return null
        return ActivityOptions.makeBasic()
            .setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED).toBundle()
    }

    private fun sendAction(e: PanelEntry, a: ActionInfo) {
        if (a.reply) { openReply(e); return }
        if (store.sendAction(e.n.key, a.index, actionOptions()) != NotificationStore.SendResult.SENT)
            say(R.string.notif_action_gone)
    }

    /**
     * Re-binds the entries that are on screen (reply field shown or hidden). Done by hand rather than with a change
     * notification: a change notification during the list's item animations crashed the list view in a right-to-left layout.
     */
    private fun rebindVisible() {
        for (i in 0 until list.childCount) {
            val child = list.getChildAt(i)
            val pos = list.getChildAdapterPosition(child)
            if (pos in adapter.items.indices && child is PanelItemView) child.bind(adapter.items[pos])
        }
    }

    private fun openReply(e: PanelEntry) {
        replyKey = e.n.key
        rebindVisible()
    }

    private fun sendReply(e: PanelEntry, a: ActionInfo, text: String): Boolean {
        if (text.isBlank()) return false
        return when (store.sendAction(e.n.key, a.index, actionOptions(), text)) {
            NotificationStore.SendResult.SENT -> {
                hideKeyboard()
                replyKey = null
                rebindVisible()
                say(R.string.notif_reply_sent)
                true
            }
            else -> { say(R.string.notif_reply_failed); false } // text stays
        }
    }

    // ------------------------------------------------------------------ long press (B06.8)

    private fun canChannelSettings(e: PanelEntry) =
        e.n.channelId != null && store.userHandle(e.n.app.serial) == Process.myUserHandle()

    private fun canSnooze(e: PanelEntry) = e.n.dismissable && store.canSnooze()

    private fun showChooser(e: PanelEntry) {
        val labels = ArrayList<String>(); val acts = ArrayList<() -> Unit>()
        if (canChannelSettings(e)) { labels.add(context.getString(R.string.notif_chooser_channel)); acts.add { channelSettings(e) } }
        if (canSnooze(e)) { labels.add(context.getString(R.string.notif_chooser_snooze)); acts.add { snoozeChooser(e) } }
        if (labels.isEmpty()) return // an option that cannot be carried out is left out; with none left, nothing happens
        chooser?.dismiss()
        chooser = AlertDialog.Builder(context).setItems(labels.toTypedArray()) { _, i -> acts[i]() }.showOnHome()
    }

    private fun snoozeChooser(e: PanelEntry) {
        val names = intArrayOf(R.string.notif_snooze_1m, R.string.notif_snooze_15m, R.string.notif_snooze_1h, R.string.notif_snooze_4h)
        val ms = longArrayOf(60_000L, 15 * 60_000L, 60 * 60_000L, 4 * 60 * 60_000L)
        chooser?.dismiss()
        chooser = AlertDialog.Builder(context).setTitle(R.string.notif_snooze_title)
            .setItems(Array(names.size) { context.getString(names[it]) }) { _, i -> snooze(e, ms[i], context.getString(names[i])) }.showOnHome()
    }

    private fun snooze(e: PanelEntry, ms: Long, label: String) {
        // QA r14 part 3: a short confirmation, as the entry simply leaves the panel.
        if (store.snooze(e.n.key, ms)) { refresh(); onMessage(context.getString(R.string.notif_snoozed, label)) } else say(R.string.notif_snooze_failed)
    }

    private fun open(e: PanelEntry, v: View) {
        val opts = ActivityOptions.makeScaleUpAnimation(v, 0, 0, v.width.coerceAtLeast(1), v.height.coerceAtLeast(1))
        if (Build.VERSION.SDK_INT >= 34) opts.setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
        if (store.open(e.n.key, opts.toBundle())) {
            onOpened()
            close()
        } else {
            say(R.string.notif_open_failed)
        }
    }

    /** The system's settings for the notification's channel; nothing if that cannot be opened here. */
    private fun channelSettings(e: PanelEntry) {
        val ch = e.n.channelId ?: return
        if (!canChannelSettings(e)) return
        try {
            context.startActivity(Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, e.n.app.pkg).putExtra(Settings.EXTRA_CHANNEL_ID, ch)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            onOpened(); close()
        } catch (_: Exception) { }
    }

    // ------------------------------------------------------------------ list

    private val REPLY_PAYLOAD = "reply"

    private inner class PanelAdapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        var items: List<PanelEntry> = emptyList()
            private set

        fun submit(new: List<PanelEntry>, animate: Boolean) {
            val old = items
            items = new
            if (!animate) { notifyDataSetChanged(); return }
            DiffUtil.calculateDiff(object : DiffUtil.Callback() {
                override fun getOldListSize() = old.size
                override fun getNewListSize() = new.size
                override fun areItemsTheSame(a: Int, b: Int) = old[a].n.key == new[b].n.key
                override fun areContentsTheSame(a: Int, b: Int) = old[a] == new[b]
            }).dispatchUpdatesTo(this)
        }

        override fun getItemCount() = items.size
        override fun onCreateViewHolder(p: ViewGroup, t: Int) = object : RecyclerView.ViewHolder(
            PanelItemView(p.context).apply { layoutParams = RecyclerView.LayoutParams(-1, -2) }) {}

        override fun onBindViewHolder(h: RecyclerView.ViewHolder, i: Int) {
            val e = items[i]
            val v = h.itemView as PanelItemView
            v.bind(e)
            v.setOnClickListener { open(e, v) }
            v.setOnLongClickListener { showChooser(e); true }
            v.onDismiss = { store.dismiss(listOf(e.n.key)); refresh() }
        }
    }

    /**
     * One notification: title, time, more text than the row preview (or the last messages of a conversation), a progress
     * bar, its action buttons and, while it is being answered, the reply field.
     */
    @SuppressLint("ViewConstructor")
    private inner class PanelItemView(context: Context) : LinearLayout(context) {
        private val head = TextView(context)
        private val time = TextView(context)
        private val body = TextView(context)
        private val progress = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal)
        private val actions = LinearLayout(context)
        private val replyRow = LinearLayout(context)
        private val edit = EditText(context)
        private val send = TextView(context)
        private var grouped = false
        private var dismissable = true
        private var entry: PanelEntry? = null
        private var boundKey: String? = null
        private var boundSession = -1
        private var replyAction: ActionInfo? = null
        var onDismiss: () -> Unit = {}
        private val bar = Paint()
        private var th: Theme = ThemeManager.current
        private val swipe: HorizontalSwipe = HorizontalSwipe(
            this, enabled = { true }, dismissable = { dismissable },
            onDismiss = { onDismiss(); postDelayed({ if (alpha == 0f) swipe.reset() }, 600) },
            onStart = { cancelLongPress(); isPressed = false },
        )

        init {
            orientation = VERTICAL
            setWillNotDraw(false)
            setPaddingRelative(dpi(18f), dpi(10f), dpi(18f), dpi(10f))
            isClickable = true; isLongClickable = true
            val top = LinearLayout(context).apply { orientation = HORIZONTAL }
            head.apply { textAlignment = TEXT_ALIGNMENT_VIEW_START; textSize = 14f * UiScale.factor; maxLines = 1; ellipsize = TextUtils.TruncateAt.END }
            time.apply { textSize = 12f * UiScale.factor; setPaddingRelative(dpi(8f), 0, 0, 0) }
            top.addView(head, LayoutParams(0, -2, 1f)); top.addView(time, LayoutParams(-2, -2))
            body.apply { textAlignment = TEXT_ALIGNMENT_VIEW_START; textSize = 13f * UiScale.factor; maxLines = 4; ellipsize = TextUtils.TruncateAt.END }
            progress.apply {
                importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            actions.orientation = HORIZONTAL
            replyRow.apply { orientation = HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            edit.apply {
                textAlignment = TEXT_ALIGNMENT_VIEW_START; textSize = 14f * UiScale.factor
                hint = context.getString(R.string.notif_reply_hint)
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                imeOptions = EditorInfo.IME_ACTION_SEND
                maxLines = 4
                setOnEditorActionListener { _, id, _ -> if (id == EditorInfo.IME_ACTION_SEND) { doSend(); true } else false }
                addTextChangedListener(object : android.text.TextWatcher {
                    override fun afterTextChanged(s: android.text.Editable?) { updateSend() }
                    override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) = Unit
                    override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) = Unit
                })
            }
            send.apply {
                text = context.getString(R.string.notif_reply_send)
                textSize = 14f * UiScale.factor
                gravity = Gravity.CENTER; minHeight = dpi(48f); minWidth = dpi(64f)
                setPaddingRelative(dpi(12f), 0, dpi(12f), 0)
                isClickable = true
                setOnClickListener { doSend() }
                ViewCompat.setAccessibilityDelegate(this, object : AccessibilityDelegateCompat() {
                    override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
                        super.onInitializeAccessibilityNodeInfo(host, info)
                        info.className = "android.widget.Button"
                        if (edit.text.isNullOrBlank()) info.isEnabled = false
                    }
                })
            }
            replyRow.addView(edit, LayoutParams(0, -2, 1f))
            replyRow.addView(send, LayoutParams(-2, dpi(48f)))
            addView(top, LayoutParams(-1, -2)); addView(body, LayoutParams(-1, -2))
            addView(progress, LayoutParams(-1, dpi(6f)).apply { topMargin = dpi(8f) })
            addView(actions, LayoutParams(-1, -2))
            addView(replyRow, LayoutParams(-1, -2))
            applyTheme(th)
        }

        fun applyTheme(t: Theme) {
            th = t
            val c = t.colors
            val body = ThemeKit.typeface(context, t.type.body); val bold = ThemeKit.typeface(context, t.type.bold)
            bar.color = c.accent
            foreground = ThemeKit.ripple(c.ripple)
            head.setTextColor(c.textPrimary); head.typeface = bold
            time.setTextColor(c.textSecondary); time.typeface = body
            this.body.setTextColor(c.textBody); this.body.typeface = body
            progress.progressTintList = ColorStateList.valueOf(c.accent)
            progress.progressBackgroundTintList = ColorStateList.valueOf(c.ripple)
            progress.indeterminateTintList = ColorStateList.valueOf(c.accent)
            edit.setTextColor(c.textPrimary); edit.setHintTextColor(c.textHint); edit.typeface = body
            edit.backgroundTintList = ColorStateList.valueOf(c.accent)
            send.setTextColor(c.accent); send.typeface = bold; send.background = ThemeKit.ripple(c.ripple)
            for (i in 0 until actions.childCount) (actions.getChildAt(i) as? TextView)?.let { styleAction(it, t) }
            invalidate()
        }

        private fun styleAction(v: TextView, t: Theme) {
            v.setTextColor(t.colors.accent); v.typeface = ThemeKit.typeface(context, t.type.bold)
            v.background = ThemeKit.ripple(t.colors.ripple)
        }

        // The entry's screen-reader actions live in the view's own overrides, not in a delegate: the list view installs
        // (or wraps) its own item delegate only for views bound while a screen reader is on, which dropped ours when the
        // service was turned on after the panel had been opened (QA r8). Overrides are used whatever delegate is set.
        override fun onInitializeAccessibilityNodeInfo(info: android.view.accessibility.AccessibilityNodeInfo) {
            super.onInitializeAccessibilityNodeInfo(info)
            val e = entry ?: return
            val c = AccessibilityNodeInfoCompat.wrap(info)
            if (e.n.dismissable) {
                c.addAction(AccessibilityNodeInfoCompat.AccessibilityActionCompat(
                    AccessibilityNodeInfoCompat.ACTION_DISMISS, context.getString(R.string.a11y_notif_dismiss)))
                c.isDismissable = true
            }
            if (canChannelSettings(e)) c.addAction(AccessibilityNodeInfoCompat.AccessibilityActionCompat(
                R.id.a11y_panel_channel, context.getString(R.string.notif_chooser_channel)))
            if (canSnooze(e)) c.addAction(AccessibilityNodeInfoCompat.AccessibilityActionCompat(
                R.id.a11y_panel_snooze, context.getString(R.string.notif_chooser_snooze)))
        }

        override fun performAccessibilityAction(action: Int, args: Bundle?): Boolean {
            val e = entry
            if (e != null) when (action) {
                R.id.a11y_panel_dismiss, AccessibilityNodeInfoCompat.ACTION_DISMISS -> { if (e.n.dismissable) onDismiss(); return true }
                R.id.a11y_panel_channel -> { channelSettings(e); return true }
                R.id.a11y_panel_snooze -> { snoozeChooser(e); return true }
            }
            return super.performAccessibilityAction(action, args)
        }

        private fun updateSend() { send.alpha = if (edit.text.isNullOrBlank()) 0.4f else 1f }

        private fun doSend() {
            val e = entry ?: return
            val a = replyAction ?: return
            val t = edit.text.toString()
            if (sendReply(e, a, t)) edit.setText("") // memory only: gone once sent; kept when sending failed
        }

        fun nextTimeChange(now: Long): Long {
            val n = entry?.n ?: return Long.MAX_VALUE
            return if (n.showWhen) RelativeTime.nextChange(now, n.whenMs) else Long.MAX_VALUE
        }

        fun refreshTime() {
            val n = entry?.n ?: return
            if (n.showWhen) time.text = RelativeTime.format(context, System.currentTimeMillis(), n.whenMs)
        }

        fun bind(e: PanelEntry) {
            if (th !== ThemeManager.current) applyTheme(ThemeManager.current)
            swipe.reset()
            val n = e.n
            entry = e
            grouped = e.grouped
            dismissable = n.dismissable
            setPaddingRelative(dpi(if (grouped) 28f else 18f), dpi(10f), dpi(18f), dpi(10f))
            head.text = n.title?.takeIf { it.isNotBlank() } ?: n.text ?: ""
            val text = PanelText.body(n, showLastMessages())
            body.text = text
            body.visibility = if (text.isNullOrBlank() || (n.title.isNullOrBlank() && text == head.text)) GONE else VISIBLE
            time.visibility = if (n.showWhen) VISIBLE else GONE
            if (n.showWhen) time.text = RelativeTime.format(context, System.currentTimeMillis(), n.whenMs)

            // Progress (B06.6): live, updated in place.
            val hasProgress = n.progressMax > 0 || n.progressIndeterminate
            progress.visibility = if (hasProgress) VISIBLE else GONE
            if (hasProgress) {
                progress.isIndeterminate = n.progressIndeterminate
                if (!n.progressIndeterminate) { progress.max = n.progressMax; progress.progress = n.progressValue }
            }
            val progressSpeech = when {
                !hasProgress -> null
                n.progressIndeterminate -> context.getString(R.string.a11y_notif_progress_unknown)
                else -> context.getString(R.string.a11y_notif_progress, (100L * n.progressValue / n.progressMax).toInt().coerceIn(0, 100))
            }
            contentDescription = PanelText.speech(n.title, n.text, progressSpeech, if (n.progressIndeterminate) null else
                (100L * n.progressValue / n.progressMax.coerceAtLeast(1)).toInt().coerceIn(0, 100))

            // Action buttons and the reply control (B06.5): rebuilt only when the set of actions changes.
            val sig = n.actions
            if (boundKey != n.key || actions.tag != sig) {
                actions.tag = sig
                actions.removeAllViews()
                for (a in sig) actions.addView(actionButton(e, a), LayoutParams(0, dpi(48f), 1f))
            }
            actions.visibility = if (sig.isEmpty()) GONE else VISIBLE
            replyAction = sig.firstOrNull { it.reply }

            if (boundKey != n.key || boundSession != session) { edit.setText(""); boundKey = n.key; boundSession = session }
            val reply = replyKey == n.key && replyAction != null
            if (reply && replyRow.visibility != VISIBLE) {
                replyRow.visibility = VISIBLE
                // Not inside the bind (the list is being laid out: a focus search there can crash the list view).
                edit.post {
                    if (replyRow.visibility == VISIBLE && edit.isAttachedToWindow) {
                        edit.requestFocus()
                        context.getSystemService(InputMethodManager::class.java).showSoftInput(edit, InputMethodManager.SHOW_IMPLICIT)
                    }
                }
            } else if (!reply) replyRow.visibility = GONE
            updateSend()
            invalidate()
        }

        private fun actionButton(e: PanelEntry, a: ActionInfo) = TextView(context).apply {
            text = a.title; contentDescription = a.title
            textSize = 13f * UiScale.factor
            textAlignment = TEXT_ALIGNMENT_VIEW_START; gravity = Gravity.CENTER_VERTICAL or Gravity.START; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
            setPaddingRelative(dpi(2f), 0, dpi(8f), 0)
            styleAction(this, th)
            isClickable = true
            setOnClickListener { sendAction(entry ?: e, a) }
            ViewCompat.setAccessibilityDelegate(this, object : AccessibilityDelegateCompat() {
                override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
                    super.onInitializeAccessibilityNodeInfo(host, info)
                    info.className = "android.widget.Button"
                    if (a.reply) info.contentDescription = PanelText.replySpeech(a.title, entry?.n?.title ?: e.n.title, context.getString(R.string.a11y_notif_reply))
                }
            })
        }

        override fun onDraw(c: Canvas) {
            super.onDraw(c)
            if (grouped) {
                val rtl = layoutDirection == LAYOUT_DIRECTION_RTL
                val x0 = if (rtl) width - dpi(18f).toFloat() else dpi(16f).toFloat()
                c.drawRect(x0, dpi(8f).toFloat(), x0 + dpi(2f), (height - dpi(8f)).toFloat(), bar)
            }
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(ev: MotionEvent): Boolean {
            if (swipe.handle(ev)) return true
            return super.onTouchEvent(ev)
        }
    }

    /** A vertical layout that never grows past [maxHeightPx], so the panel never covers the whole screen. */
    private class CappedLinearLayout(context: Context) : LinearLayout(context) {
        var maxHeightPx = Int.MAX_VALUE
        override fun onMeasure(w: Int, h: Int) {
            val cap = MeasureSpec.makeMeasureSpec(maxHeightPx, MeasureSpec.AT_MOST)
            super.onMeasure(w, cap)
        }
    }
}
