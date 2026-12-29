package dev.cleanroom.launcher.ui

import android.app.Dialog
import android.content.Context
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import dev.cleanroom.launcher.LauncherApp
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.model.AppEntry
import dev.cleanroom.launcher.theme.Theme
import dev.cleanroom.launcher.theme.ThemeKit
import dev.cleanroom.launcher.theme.ThemeManager

class SheetActions(
    val onDetails: () -> Unit,
    val onUninstall: () -> Unit,
    /** Null: not offered (an entry hidden from the app list is no candidate for the favorites, task 012 E). */
    val onToggleFavorite: (() -> Unit)?,
    val onReorder: (() -> Unit)?,
    /** Task 013 A1. */
    val onIcon: () -> Unit,
)

/** The options sheet (spec 01 §5): header with icon and label, then action rows. Swipe down, Back or tap outside closes it. */
object OptionsSheet {
    fun applyTheme(t: Theme) { SheetWindow.applyTheme(t) }

    fun show(context: Context, entry: AppEntry, isFavorite: Boolean, bottomInset: Int, actions: SheetActions): Dialog {
        val app = context.applicationContext as LauncherApp
        val th = ThemeManager.current
        val sheet = SheetWindow(context, bottomInset)
        val dialog = sheet.dialog
        val root = sheet.root
        val titles = ArrayList<TextView>(); val dims = ArrayList<TextView>(); val rows = ArrayList<View>()

        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dpi(24f), dpi(12f), dpi(24f), dpi(12f))
        }
        // The space before the name is the icon's margin: as the name's own relative padding it was lost in right-to-left
        // under 3-button navigation (QA r23 visual 1).
        val icon = ImageView(context)
        val showIcon: () -> Unit = {
            app.icons.cached(entry)?.let { icon.showFace(it, context.sdpi(44f), entry.key.id) } ?: app.icons.load(entry) {
                app.icons.cached(entry)?.let { b -> icon.showFace(b, context.sdpi(44f), entry.key.id) }
            }
        }
        header.clipChildren = false; header.clipToPadding = false // a plate reaches a little beyond the icon's place
        showIcon()
        // Task 010 B1: a new icon style reaches the open sheet too.
        icon.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) { app.icons.restyleListeners.add(showIcon) }
            override fun onViewDetachedFromWindow(v: View) { app.icons.restyleListeners.remove(showIcon) }
        })
        icon.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        val title = TextView(context).apply {
            text = entry.label; textSize = 20f * UiScale.factor; maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        }
        titles.add(title)
        // Task 024 F1: the icon is the button that opens the icon choice; a pencil on its upper corner at the end side says so.
        val iconSize = context.sdpi(44f)
        val touch = maxOf(context.dpi(48f), iconSize + context.dpi(8f))
        val edge = (touch - iconSize) / 2
        val pencil = PencilBadge(context)
        val change = android.widget.FrameLayout(context).apply {
            clipChildren = false; clipToPadding = false
            isFocusable = true; defaultFocusHighlightEnabled = false
            foreground = dev.cleanroom.launcher.theme.FocusRing(dp(1f)) { box, w, h -> box.set(0f, 0f, w, h); dp(12f) }
            contentDescription = context.getString(R.string.sheet_change_icon)
            ViewCompat.setAccessibilityDelegate(this, object : AccessibilityDelegateCompat() {
                override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
                    super.onInitializeAccessibilityNodeInfo(host, info)
                    info.className = "android.widget.Button"
                }
            })
            setOnClickListener { dialog.dismiss(); actions.onIcon() }
            addView(icon, android.widget.FrameLayout.LayoutParams(iconSize, iconSize, Gravity.CENTER))
            val badge = pencil.size
            addView(pencil, android.widget.FrameLayout.LayoutParams(badge, badge, Gravity.TOP or Gravity.END).apply {
                topMargin = (edge - badge / 4).coerceAtLeast(0); marginEnd = topMargin
            })
        }
        // The button reaches [edge] beyond the icon on each side: the header's spaces are that much smaller, so nothing moves.
        header.setPaddingRelative(context.dpi(24f) - edge, context.dpi(12f) - edge, context.dpi(24f), context.dpi(12f) - edge)
        header.addView(change, LinearLayout.LayoutParams(touch, touch).apply { marginEnd = context.dpi(16f) - edge })
        header.addView(title, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(header)

        fun action(text: Int, sub: Int? = null, enabled: Boolean = true, run: () -> Unit) {
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dpi(24f), dpi(6f), dpi(24f), dpi(6f))
                minimumHeight = HomeRows.rowPx(context, if (sub != null) HomeRows.SEARCH_PITCH_TWO_LINES else HomeRows.SEARCH_PITCH) // 020 A3
                gravity = Gravity.CENTER_VERTICAL
                isEnabled = enabled
                alpha = if (enabled) 1f else 0.45f
                // Subtle pressed state that suits the panel (no platform selector colors).
                background = ThemeKit.ripple(th.colors.rippleSubtle)
            }
            rows.add(row)
            row.addView(TextView(context).apply { setText(text); textSize = 16f * UiScale.factor; textAlignment = View.TEXT_ALIGNMENT_VIEW_START }.also { titles.add(it) }, LinearLayout.LayoutParams(-1, -2))
            if (sub != null) row.addView(TextView(context).apply { setText(sub); textSize = 13f * UiScale.factor; textAlignment = View.TEXT_ALIGNMENT_VIEW_START }.also { dims.add(it) }, LinearLayout.LayoutParams(-1, -2))
            if (enabled) row.setOnClickListener { dialog.dismiss(); run() } else row.isClickable = false
            root.addView(row)
        }
        action(R.string.sheet_app_info) { actions.onDetails() }
        if (entry.canUninstall) action(R.string.sheet_uninstall) { actions.onUninstall() }
        else action(R.string.sheet_uninstall, R.string.sheet_uninstall_system, enabled = false) {}
        actions.onToggleFavorite?.let { f -> action(if (isFavorite) R.string.sheet_remove_favorite else R.string.sheet_add_favorite) { f() } }
        actions.onReorder?.let { r -> action(R.string.sheet_reorder) { r() } }

        sheet.show({ t ->
            for (v in titles) { v.setTextColor(t.colors.textPrimary); v.typeface = ThemeKit.typeface(context, t.type.body) }
            for (v in dims) { v.setTextColor(t.colors.textSecondary); v.typeface = ThemeKit.typeface(context, t.type.body) }
            change.background = ThemeKit.ripple(t.colors.rippleSubtle)
            pencil.invalidate()
            for (v in rows) v.background = ThemeKit.ripple(t.colors.rippleSubtle)
        })
        return dialog
    }
}
