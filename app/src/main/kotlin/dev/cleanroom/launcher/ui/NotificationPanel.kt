package dev.cleanroom.launcher.ui

import android.annotation.SuppressLint
import android.app.ActivityOptions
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
import android.widget.Toast
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.notif.AppId
import dev.cleanroom.launcher.notif.NotificationStore
import dev.cleanroom.launcher.notif.PanelEntry
import dev.cleanroom.launcher.notif.PanelText
import dev.cleanroom.launcher.notif.RelativeTime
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

    private var app: AppId? = null
    private var insetTop = 0
    private var insetBottom = 0
    private val adapter = PanelAdapter()
    private val title = TextView(context)
    private val clear = TextView(context)
    private val card = CappedLinearLayout(context)
    private val list = RecyclerView(context).apply { defaultFocusHighlightEnabled = false }

    val isOpen get() = app != null

    init {
        visibility = GONE
        isClickable = true
        setBackgroundColor(0x55000000)
        setOnClickListener { close() }

        card.orientation = LinearLayout.VERTICAL
        card.elevation = dp(12f)
        card.isClickable = true // swallow touches inside the card
        card.background = GradientDrawable().apply { setColor(0xFF262B32.toInt()); cornerRadius = dp(20f) }
        card.clipToOutline = true

        val header = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        title.apply { setTextColor(Color.WHITE); textSize = 16f; typeface = Typeface.DEFAULT_BOLD; maxLines = 1; ellipsize = TextUtils.TruncateAt.END }
        clear.apply {
            setText(R.string.notif_panel_clear)
            setTextColor(context.getColor(R.color.accent)); textSize = 14f; typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER; minHeight = dpi(48f); minWidth = dpi(64f)
            setPadding(dpi(12f), 0, dpi(12f), 0)
            background = RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), null, ColorDrawable(Color.WHITE))
            setOnClickListener { app?.let { store.clearAll(it); refresh() } }
        }
        header.addView(title, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dpi(18f) })
        header.addView(clear, LinearLayout.LayoutParams(-2, dpi(48f)).apply { marginEnd = dpi(6f) })
        card.addView(header, LinearLayout.LayoutParams(-1, dpi(52f)))

        list.layoutManager = LinearLayoutManager(context)
        list.adapter = adapter
        list.overScrollMode = OVER_SCROLL_NEVER
        list.itemAnimator?.apply { removeDuration = 160; moveDuration = 160; addDuration = 120 }
        card.addView(list, LinearLayout.LayoutParams(-1, -2))
        addView(card, LayoutParams(-1, -2))
    }

    fun applyInsets(l: Int, t: Int, r: Int, b: Int) {
        insetTop = t; insetBottom = b
        setPadding(l, 0, r, 0)
    }

    /** Opens the panel for [id], anchored to [anchor] (in this view's coordinates). */
    fun show(id: AppId, label: String, anchor: Rect) {
        app = id
        title.text = label
        store.markSeen(id)
        val entries = store.panel(id)
        if (entries.isEmpty()) { app = null; return }
        adapter.submit(entries, animate = false)
        clear.visibility = if (store.canClearAll(id)) VISIBLE else GONE

        // Never-laid-out (GONE) panel has height 0: use the parent's real height (display metrics exclude the navigation bar).
        val h = height.takeIf { it > 0 } ?: (parent as? View)?.height?.takeIf { it > 0 } ?: resources.displayMetrics.heightPixels
        val gap = dpi(6f)
        val below = h - insetBottom - anchor.bottom - gap
        val above = anchor.top - insetTop - gap
        val wanted = (h * 0.5f).toInt()
        val lp = card.layoutParams as LayoutParams
        lp.marginStart = dpi(12f); lp.marginEnd = dpi(12f)
        if (below >= min(wanted, above) || below >= above) {
            lp.gravity = Gravity.TOP; lp.topMargin = anchor.bottom + gap; lp.bottomMargin = 0
            card.maxHeightPx = max(dpi(120f), min((h * 0.6f).toInt(), below))
        } else {
            lp.gravity = Gravity.BOTTOM; lp.bottomMargin = h - anchor.top + gap; lp.topMargin = 0
            card.maxHeightPx = max(dpi(120f), min((h * 0.6f).toInt(), above))
        }
        card.layoutParams = lp
        visibility = VISIBLE
        alpha = 0f
        card.scaleY = 0.92f
        animate().cancel(); animate().alpha(1f).setDuration(140).start()
        card.animate().cancel(); card.animate().scaleY(1f).setDuration(140).start()
    }

    fun close() {
        if (app == null) return
        app = null
        animate().cancel()
        animate().alpha(0f).setDuration(120).withEndAction { if (app == null) visibility = GONE }.start()
        onClose()
    }

    /** Live update (spec 06 §7, §9): closes by itself when the last notification is gone. */
    fun refresh() {
        val id = app ?: return
        val entries = store.panel(id)
        if (entries.isEmpty()) { close(); return }
        adapter.submit(entries, animate = true)
        clear.visibility = if (store.canClearAll(id)) VISIBLE else GONE
    }

    private fun open(e: PanelEntry, v: View) {
        val opts = ActivityOptions.makeScaleUpAnimation(v, 0, 0, v.width.coerceAtLeast(1), v.height.coerceAtLeast(1))
        if (Build.VERSION.SDK_INT >= 34) opts.setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
        if (store.open(e.n.key, opts.toBundle())) {
            onOpened()
            close()
        } else {
            Toast.makeText(context, R.string.notif_open_failed, Toast.LENGTH_SHORT).show()
        }
    }

    /** Long press: the system's settings for the notification's channel; nothing if that cannot be opened here. */
    private fun channelSettings(e: PanelEntry) {
        val ch = e.n.channelId ?: return
        if (store.userHandle(e.n.app.serial) != Process.myUserHandle()) return
        try {
            context.startActivity(Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, e.n.app.pkg).putExtra(Settings.EXTRA_CHANNEL_ID, ch)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            onOpened(); close()
        } catch (_: Exception) { }
    }

    // ------------------------------------------------------------------ list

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
            v.setOnLongClickListener { channelSettings(e); true }
            v.onDismiss = { store.dismiss(listOf(e.n.key)); refresh() }
        }
    }

    /** One notification: title, time, and more text than the row preview (or the last messages of a conversation). */
    @SuppressLint("ViewConstructor")
    private inner class PanelItemView(context: Context) : LinearLayout(context) {
        private val head = TextView(context)
        private val time = TextView(context)
        private val body = TextView(context)
        private var grouped = false
        private var dismissable = true
        var onDismiss: () -> Unit = {}
        private val bar = Paint().apply { color = context.getColor(R.color.accent) }
        private val swipe: HorizontalSwipe = HorizontalSwipe(
            this, enabled = { true }, dismissable = { dismissable },
            onDismiss = { onDismiss(); postDelayed({ if (alpha == 0f) swipe.reset() }, 600) },
            onStart = { cancelLongPress(); isPressed = false },
        )

        init {
            orientation = VERTICAL
            setWillNotDraw(false)
            setPadding(dpi(18f), dpi(10f), dpi(18f), dpi(10f))
            foreground = RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), null, ColorDrawable(Color.WHITE))
            isClickable = true; isLongClickable = true
            val top = LinearLayout(context).apply { orientation = HORIZONTAL }
            head.apply { setTextColor(Color.WHITE); textSize = 14f; typeface = Typeface.DEFAULT_BOLD; maxLines = 1; ellipsize = TextUtils.TruncateAt.END }
            time.apply { setTextColor(0xB3FFFFFF.toInt()); textSize = 12f; setPadding(dpi(8f), 0, 0, 0) }
            top.addView(head, LayoutParams(0, -2, 1f)); top.addView(time, LayoutParams(-2, -2))
            body.apply { setTextColor(0xD9FFFFFF.toInt()); textSize = 13f; maxLines = 4; ellipsize = TextUtils.TruncateAt.END }
            addView(top, LayoutParams(-1, -2)); addView(body, LayoutParams(-1, -2))
        }

        fun bind(e: PanelEntry) {
            swipe.reset()
            val n = e.n
            grouped = e.grouped
            dismissable = n.dismissable
            setPadding(dpi(if (grouped) 28f else 18f), dpi(10f), dpi(18f), dpi(10f))
            head.text = n.title?.takeIf { it.isNotBlank() } ?: n.text ?: ""
            val text = PanelText.body(n, showLastMessages())
            body.text = text
            body.visibility = if (text.isNullOrBlank() || (n.title.isNullOrBlank() && text == head.text)) GONE else VISIBLE
            time.visibility = if (n.showWhen) VISIBLE else GONE
            if (n.showWhen) time.text = RelativeTime.format(System.currentTimeMillis(), n.whenMs)
            contentDescription = listOfNotNull(n.title, n.text).joinToString(": ")
            invalidate()
        }

        override fun onDraw(c: Canvas) {
            super.onDraw(c)
            if (grouped) c.drawRect(dpi(16f).toFloat(), dpi(8f).toFloat(), dpi(18f).toFloat(), (height - dpi(8f)).toFloat(), bar)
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
