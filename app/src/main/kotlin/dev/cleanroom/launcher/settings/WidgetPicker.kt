package dev.cleanroom.launcher.settings

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.graphics.drawable.Drawable
import android.os.Build
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import dev.cleanroom.launcher.LauncherApp
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.data.TopContent
import dev.cleanroom.launcher.model.AppEntry
import dev.cleanroom.launcher.text.Clip
import dev.cleanroom.launcher.ui.TopWidgets
import dev.cleanroom.launcher.ui.WidgetFrame
import dev.cleanroom.launcher.ui.dpi
import dev.cleanroom.launcher.ui.showFace
import java.text.Collator

/** Task 024 E1: the widgets to choose from, by app. An app opens in place, one at a time; its previews exist only while it is open ([WidgetPreview]). */
class WidgetPicker(private val ctx: SettingsContext, private val p: PanelScope, private val choose: (AppWidgetProviderInfo) -> Unit) {
    private class App(val packageName: String, val name: String, val entry: AppEntry?, val widgets: List<AppWidgetProviderInfo>)
    private inner class Slot(val app: App, val row: View, val box: ExpandBox)

    private val a = p.activity
    private val launcher = a.application as LauncherApp
    private val slots = ArrayList<Slot>()
    private var open: Slot? = null
    private val used = if (ctx.settings.topContent == TopContent.WIDGET) TopWidgets.info(a, ctx.settings.topWidgetId)?.provider else null

    fun view(): View {
        val box = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 0, 0, a.dpi(8f)) }
        val apps = apps()
        if (apps.isEmpty()) box.addView(p.views.panelBox().apply { addView(p.views.panelText(ctx.str(R.string.widget_none_available))) })
        for (app in apps) {
            val n = app.widgets.size
            val here = used?.packageName == app.packageName
            val count = a.resources.getQuantityString(R.plurals.widget_count, n, n)
            lateinit var slot: Slot
            val row = p.views.appRow(app.name, if (here) ctx.str(R.string.widget_count_used, count) else count, here, icon(app, a.dpi(APP_ICON_DP)), { open === slot }) { tapped(slot) }
            slot = Slot(app, row, ExpandBox(a))
            slots += slot
            box.addView(row, LinearLayout.LayoutParams(-1, -2))
            box.addView(slot.box, LinearLayout.LayoutParams(-1, -2))
        }
        p.back = { open?.let { tapped(it); it.row.requestFocus(); true } ?: false }
        return box
    }

    /** The widgets of the personal profile. */
    private fun apps(): List<App> {
        val all = try { AppWidgetManager.getInstance(a).installedProviders } catch (e: Exception) { emptyList() }
        val mine = dev.cleanroom.launcher.weather.WeatherApps.mySerial(a)
        val listed = launcher.repo.entries.value.orEmpty().filter { it.key.serial == mine }.groupBy { it.packageName }
        val pm = a.packageManager
        val order = Collator.getInstance()
        return all.groupBy { it.provider.packageName }.map { (pkg, widgets) ->
            val entry = listed[pkg]?.firstOrNull()
            val name = entry?.label ?: try { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() } catch (e: Exception) { pkg }
            App(pkg, Clip.of(name, Clip.LABEL).trim(), entry, widgets)
        }.sortedWith { x, y -> order.compare(x.name, y.name) }
    }

    private fun tapped(slot: Slot) {
        val old = open
        open = if (slot === old) null else slot
        if (old != null) { p.views.turnArrow(old.row, false); old.box.close(true) }
        if (slot === old) return
        slot.box.setBody(widgets(slot.app))
        p.views.turnArrow(slot.row, true)
        p.follow(slot.row, slot.box)
        slot.box.open(true)
    }

    private fun widgets(app: App): View {
        val box = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        val pm = a.packageManager
        val room = (p.activity.window.decorView.width.takeIf { it > 0 } ?: a.resources.displayMetrics.widthPixels) - 2 * a.dpi(24f)
        for ((i, name) in app.widgets.map { it to Clip.of(it.loadLabel(pm), Clip.LABEL).trim() }.sortedWith { x, y -> Collator.getInstance().compare(x.second, y.second) }) {
            val cells = WidgetFrame.wish(a, i).cells
            val about = if (Build.VERSION.SDK_INT < 31) null else try { i.loadDescription(a)?.let { Clip.of(it, ABOUT_MAX).trim() } } catch (e: Exception) { null }
            val here = i.provider == used
            val size = "\u2066${ctx.str(R.string.widget_cells, cells.across, cells.down)}\u2069" // the width first, from right to left too
            val spoken = listOfNotNull(name, ctx.str(R.string.widget_cells_spoken, cells.across, cells.down), about, if (here) ctx.str(R.string.widget_used) else null).joinToString(", ")
            box.addView(p.views.widgetRow(WidgetPreview(a, i, room, a.dpi(ALONE_ICON_DP)) { icon(app, a.dpi(ALONE_ICON_DP)) }, name, if (here) ctx.str(R.string.widget_count_used, size) else size, here, about, spoken) { choose(i) },
                LinearLayout.LayoutParams(-1, -2))
        }
        return box
    }

    /** The app's icon as in the app list; of an app that isn't in it, the system's. */
    private fun icon(app: App, size: Int): View {
        val image = ImageView(a).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
        val e = app.entry
        if (e != null) {
            val icons = launcher.icons
            icons.cached(e)?.let { image.showFace(it, size, e.key.id) } ?: icons.load(e) { icons.cached(e)?.let { image.showFace(it, size, e.key.id) } }
        } else WidgetPreview.POOL.execute {
            val d: Drawable? = try { a.packageManager.getApplicationIcon(app.packageName) } catch (t: Throwable) { null }
            image.post { image.setImageDrawable(d) }
        }
        return FrameLayout(a).apply { addView(image, FrameLayout.LayoutParams(size, size)) }
    }

    private companion object {
        const val APP_ICON_DP = 40f
        const val ALONE_ICON_DP = 64f
        const val ABOUT_MAX = 500
    }
}
