package dev.cleanroom.launcher.weather

import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import dev.cleanroom.launcher.LauncherApp
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.data.WeatherApp
import dev.cleanroom.launcher.data.WeatherTapMode
import dev.cleanroom.launcher.list.AppListBuilder
import dev.cleanroom.launcher.list.AppRow
import dev.cleanroom.launcher.model.AppEntry
import dev.cleanroom.launcher.model.EntryKey
import dev.cleanroom.launcher.search.Matcher
import dev.cleanroom.launcher.settings.PanelScope
import dev.cleanroom.launcher.settings.SectionBuilder
import dev.cleanroom.launcher.settings.SettingsContext
import dev.cleanroom.launcher.ui.dpi
import dev.cleanroom.launcher.ui.showFace
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Task 024 D1: the row "Tapping the weather", with the list of apps to pick from while "An app" is chosen. */
object WeatherTapSettings {
    fun build(b: SectionBuilder, ctx: SettingsContext, off: String?) {
        val s = ctx.settings
        val a = ctx.activity
        val auto = WeatherApps.automatic(a)
        val autoNote = when (auto) {
            is AutomaticApp.Found -> ctx.str(R.string.weather_tap_auto_found, WeatherApps.name(a, auto.answer.packageName))
            AutomaticApp.None -> ctx.str(R.string.weather_tap_auto_none)
            AutomaticApp.Several -> ctx.str(R.string.weather_tap_auto_several)
        }
        val summary = when (s.weatherTap) {
            WeatherTapMode.AUTO -> when (auto) {
                is AutomaticApp.Found -> ctx.str(R.string.weather_tap_value_auto, WeatherApps.name(a, auto.answer.packageName))
                AutomaticApp.None -> ctx.str(R.string.weather_tap_value_auto_none)
                AutomaticApp.Several -> ctx.str(R.string.weather_tap_value_auto_several)
            }
            WeatherTapMode.APP -> s.weatherApp?.let {
                if (WeatherApps.available(a, it.serial, it.component)) it.label else ctx.str(R.string.weather_tap_value_gone, it.label)
            } ?: ctx.str(R.string.weather_tap_value_unpicked)
            WeatherTapMode.CARD -> ctx.str(R.string.weather_tap_card)
        }
        // The app picked is gone: the row says so in both modes (task 025 B3).
        val gone = off == null && s.weatherTap == WeatherTapMode.APP && s.weatherApp?.let { !WeatherApps.available(a, it.serial, it.component) } == true
        b.rows(off, changed = if (s.weatherTap == WeatherTapMode.AUTO) 0 else 1, attention = gone) { choice("weather_tap", ctx.str(R.string.weather_tap), null,
            listOf(ctx.str(R.string.weather_tap_auto), ctx.str(R.string.weather_tap_app), ctx.str(R.string.weather_tap_card)), s.weatherTap.ordinal,
            keywords = listOf("app", "open", "card"), optionNotes = listOf(autoNote, ctx.str(R.string.weather_tap_app_note), ctx.str(R.string.weather_tap_card_note)),
            summary = summary, stays = { it == WeatherTapMode.APP.ordinal },
            below = { p -> if (ctx.store.current().weatherTap == WeatherTapMode.APP) picker(ctx, p) else null }, belowKey = s.weatherTap == WeatherTapMode.APP) { i ->
            ctx.store.update { it.copy(weatherTap = WeatherTapMode.entries[i]) }
        } }
    }

    private class Item(val serial: Long, val component: String, val label: String, val note: String?, val entry: AppEntry, val answers: Boolean)

    /** A field to filter; first the apps that answer the weather category, then all apps, work apps included. */
    private fun picker(ctx: SettingsContext, p: PanelScope): View {
        val activity = p.activity as ComponentActivity
        val app = activity.application as LauncherApp
        val box = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        val list = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        var items = emptyList<Item>()
        val views = ArrayList<Pair<Item, View>>()
        val marks = ArrayList<Pair<Item, android.widget.CompoundButton>>()
        val headers = ArrayList<Pair<Boolean, View>>()
        val none = p.views.panelText(ctx.str(R.string.weather_tap_no_match)).apply { setPaddingRelative(p.views.padPx, dpi(8f), p.views.padPx, dpi(8f)); visibility = View.GONE }
        var query = ""

        fun filter() {
            val q = app.search.query(query)
            fun shows(i: Item) = q.isEmpty || Matcher.match(q, i.entry) != null
            for ((i, v) in views) v.visibility = if (shows(i)) View.VISIBLE else View.GONE
            for ((answers, h) in headers) h.visibility = if (items.any { it.answers == answers && shows(it) }) View.VISIBLE else View.GONE
            none.visibility = if (items.none(::shows)) View.VISIBLE else View.GONE
        }

        fun row(i: Item): View {
            val e = i.entry
            val size = activity.dpi(32f)
            val image = ImageView(activity).apply {
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                app.icons.cached(e)?.let { showFace(it, size, e.key.id) } ?: app.icons.load(e) { app.icons.cached(e)?.let { showFace(it, size, e.key.id) } }
            }
            // The row gives its picture the size the picture asks for: the box keeps it at the list's size.
            val icon = android.widget.FrameLayout(activity).apply { addView(image, android.widget.FrameLayout.LayoutParams(size, size)) }
            val picked = ctx.store.current().weatherApp
            return p.views.optionRow(i.label, i.note, icon, picked != null && picked.serial == i.serial && picked.component == i.component) { mark ->
                ctx.store.update { it.copy(weatherApp = WeatherApp(i.serial, i.component, i.label)) }
                for ((other, m) in marks) m.isChecked = other.serial == i.serial && other.component == i.component
                mark.isChecked = true
                ctx.render()
            }.also { v -> ((v as LinearLayout).getChildAt(0) as? android.widget.CompoundButton)?.let { marks.add(i to it) } }
        }

        fun fill() {
            list.removeAllViews(); views.clear(); marks.clear(); headers.clear()
            for (answers in listOf(true, false)) {
                val part = items.filter { it.answers == answers }
                if (part.isEmpty()) continue
                val h = p.views.sectionHeader(ctx.str(if (answers) R.string.weather_tap_answering else R.string.weather_tap_all))
                headers.add(answers to h); list.addView(h)
                for (i in part) { val v = row(i); views.add(i to v); list.addView(v) }
            }
            filter()
        }

        // While the keyboard is up the first matches have to show above it, not only the field.
        lateinit var field: android.widget.EditText
        val bringUp = Runnable { if (field.hasFocus()) field.requestRectangleOnScreen(android.graphics.Rect(0, 0, field.width, field.height + activity.dpi(200f))) }
        fun showMatches() { field.removeCallbacks(bringUp); field.postDelayed(bringUp, 300) }
        field = p.views.searchField("") { query = it; filter(); showMatches() }.apply {
            setHint(R.string.search_hint); contentDescription = ctx.str(R.string.search_hint)
            setOnFocusChangeListener { _, has -> if (has) showMatches() }
            setOnClickListener { showMatches() }
        }
        box.addView(field, p.views.searchFieldParams())
        box.addView(list)
        box.addView(none)
        activity.lifecycleScope.launch {
            val all = app.repo.entries.filterNotNull().first()
            val mine = WeatherApps.mySerial(activity)
            val apps = AppListBuilder.build(all, false, app.usage.counts(System.currentTimeMillis()), System.currentTimeMillis()) { app.iconPacks.hidesEntries(it.packageName) }
                .rows.mapNotNull { (it as? AppRow)?.entry }.distinctBy { it.key }
            fun item(e: AppEntry, answers: Boolean) = Item(e.key.serial, e.key.component, e.label, if (e.isWork) ctx.str(R.string.work_suffix) else null, e, answers)
            // An answering app is listed with the activity that answers, which need not be the one in the app list; the icon is the app's.
            val answering = WeatherApps.answers(activity).distinctBy { it.packageName }.map { answer ->
                val listed = apps.firstOrNull { it.key.serial == mine && it.packageName == answer.packageName }
                val label = listed?.label ?: WeatherApps.name(activity, answer.packageName)
                Item(mine, answer.component, label, null,
                    listed ?: AppEntry(EntryKey(answer.component, mine), answer.packageName, label, false, 0L, false, false, app.normalizer.normalize(label)), true)
            }.sortedBy { it.label.lowercase() }
            items = answering + apps.map { item(it, false) }
            fill()
        }
        return box
    }
}
