package dev.cleanroom.launcher

import android.app.AlertDialog
import android.graphics.Color
import android.os.Bundle
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import dev.cleanroom.launcher.data.SwipeDown
import dev.cleanroom.launcher.ui.dpi

/** The four settings of this round. Changes are applied by the home screen as soon as it sees them. */
class SettingsActivity : ComponentActivity() {
    private lateinit var store: dev.cleanroom.launcher.data.SettingsStore
    private lateinit var content: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = (application as LauncherApp).settings
        WindowCompat.setDecorFitsSystemWindows(window, false)
        content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this).apply { addView(content) }
        setContentView(scroll)
        ViewCompat.setOnApplyWindowInsetsListener(scroll) { v, insets ->
            val b = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.setPadding(b.left, b.top, b.right, b.bottom)
            WindowInsetsCompat.CONSUMED
        }
        render()
    }

    private fun render() {
        content.removeAllViews()
        val s = store.current()
        content.addView(TextView(this).apply {
            setText(R.string.settings_title); textSize = 28f; setTextColor(Color.WHITE)
            setPadding(dpi(24f), dpi(24f), dpi(24f), dpi(16f))
        })
        row(R.string.setting_order, if (s.mostUsedFirst) R.string.setting_order_used else R.string.setting_order_alpha) {
            choose(R.string.setting_order, listOf(R.string.setting_order_alpha, R.string.setting_order_used), if (s.mostUsedFirst) 1 else 0) { i ->
                store.update { it.copy(mostUsedFirst = i == 1) }
            }
        }
        row(R.string.setting_strip, if (s.stripShownOnHome) R.string.setting_strip_shown else R.string.setting_strip_hidden) {
            choose(R.string.setting_strip, listOf(R.string.setting_strip_shown, R.string.setting_strip_hidden), if (s.stripShownOnHome) 0 else 1) { i ->
                store.update { it.copy(stripShownOnHome = i == 0) }
            }
        }
        row(R.string.setting_swipe, if (s.swipeDown == SwipeDown.SHADE) R.string.setting_swipe_shade else R.string.setting_swipe_search,
            if (s.swipeDown == SwipeDown.SHADE) R.string.setting_swipe_shade_note else null) {
            choose(R.string.setting_swipe, listOf(R.string.setting_swipe_search, R.string.setting_swipe_shade), if (s.swipeDown == SwipeDown.SHADE) 1 else 0) { i ->
                store.update { it.copy(swipeDown = if (i == 1) SwipeDown.SHADE else SwipeDown.SEARCH) }
            }
        }
        row(R.string.setting_side, if (s.stripLeft) R.string.setting_side_left else R.string.setting_side_right) {
            choose(R.string.setting_side, listOf(R.string.setting_side_right, R.string.setting_side_left), if (s.stripLeft) 1 else 0) { i ->
                store.update { it.copy(stripLeft = i == 1) }
            }
        }
    }

    private fun row(title: Int, value: Int, note: Int? = null, onClick: () -> Unit) {
        val r = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpi(24f), dpi(14f), dpi(24f), dpi(14f))
            minimumHeight = dpi(64f)
            isClickable = true
            setBackgroundResource(android.R.drawable.list_selector_background)
            setOnClickListener { onClick() }
        }
        r.addView(TextView(this).apply { setText(title); textSize = 17f; setTextColor(Color.WHITE) })
        r.addView(TextView(this).apply { setText(value); textSize = 14f; setTextColor(getColor(R.color.accent)) })
        if (note != null) r.addView(TextView(this).apply { setText(note); textSize = 13f; setTextColor(getColor(R.color.on_surface_dim)) })
        content.addView(r, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    private fun choose(title: Int, options: List<Int>, current: Int, apply: (Int) -> Unit) {
        AlertDialog.Builder(this)
            .setTitle(title)
            .setSingleChoiceItems(options.map { getString(it) }.toTypedArray(), current) { d, which ->
                apply(which); d.dismiss(); render()
            }
            .show()
    }

}
