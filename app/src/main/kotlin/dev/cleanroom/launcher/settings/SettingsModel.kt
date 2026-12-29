package dev.cleanroom.launcher.settings

import android.view.View
import dev.cleanroom.launcher.R
import java.text.Normalizer
import java.util.Locale

/**
 * Task 007 A: the settings screen's structure. Settings are grouped into [SettingsCategory] screens; a category screen is a
 * list of [SettingsSection]s with a header each; a section holds [SettingItem]s. A category's content is built from the
 * current settings by its [CategoryPage] every time it is shown or a value changes, so the same description serves the
 * screen, the first screen's summaries and the settings search (A3).
 *
 * Rule for settings added later (DECISIONS): a new setting goes into the category whose table row in task 007 A1 names its
 * feature, in the section about the same surface; when none fits, into Home (things on Home) or Appearance (look).
 */
enum class SettingsCategory(val key: String, val titleRes: Int, val iconRes: Int) {
    APPEARANCE("appearance", R.string.cat_appearance, R.drawable.ic_cat_appearance),
    HOME("home", R.string.cat_home, R.drawable.ic_cat_home),
    CLOCK_WEATHER_AGENDA("clock", R.string.cat_clock, R.drawable.ic_cat_clock),
    APP_LIST("applist", R.string.cat_applist, R.drawable.ic_cat_applist),
    DOT("dot", R.string.cat_dot, R.drawable.ic_cat_dot),
    NOTIFICATIONS("notifications", R.string.cat_notifications, R.drawable.ic_cat_notifications),
    SEARCH("search", R.string.cat_search, R.drawable.ic_cat_search),
    ABOUT("about", R.string.cat_about, R.drawable.ic_cat_about);

    companion object { fun byKey(k: String?) = entries.firstOrNull { it.key == k } }
}

/** One row. [id] is stable (search results and entry points open a category "at" it); texts are already in the UI language. */
sealed class SettingItem {
    abstract val id: String
    abstract val title: CharSequence
    /** Short explanation (one line where possible); for a disabled row, the reason. */
    abstract val note: CharSequence?
    abstract val enabled: Boolean
    /** Extra words the settings search matches (values not shown, synonyms). */
    abstract val keywords: List<String>

    /** On/off: a switch on the row. [onChange] returns whether the new state is taken (false: the switch flips back). */
    class Toggle(
        override val id: String, override val title: CharSequence, override val note: CharSequence?,
        val checked: Boolean, override val enabled: Boolean = true, override val keywords: List<String> = emptyList(),
        /** Task 012 C: an explanation or question shown below the row (opened with [SettingsContext.expand]), never a dialog. */
        val panel: ((PanelScope) -> android.view.View)? = null,
        val onChange: (Boolean) -> Boolean,
    ) : SettingItem()

    /** Several values: the row shows the current one; a tap expands every value below the row, the current one marked (task 012 C). */
    class Choice(
        override val id: String, override val title: CharSequence, override val note: CharSequence?,
        val options: List<CharSequence>, val current: Int, override val enabled: Boolean = true,
        override val keywords: List<String> = emptyList(),
        /** Task 008 A8: a short description per option, and a small picture beside each (theme previews, accent swatches). */
        val optionNotes: List<CharSequence> = emptyList(), val optionArt: ((Int) -> android.view.View)? = null,
        /** Task 012 B: the section's own content instead of the list of values (the accent grid); it calls the second argument with the choice. */
        val body: ((PanelScope, (Int) -> Unit) -> android.view.View)? = null,
        /** Task 014 A4: the row's summary where it says more than the current option ("Follow the system (dark now)"). */
        val summary: CharSequence? = null,
        /** Task 014 A4: options that leave the section open when chosen (their own controls are in [below]). */
        val stays: (Int) -> Boolean = { false },
        /** Task 014 A5: more content below the options (controls, notes); built again whenever [belowKey] changes. */
        val below: ((PanelScope) -> android.view.View?)? = null, val belowKey: Any? = null,
        /** Options that can't be chosen now; the reason belongs into [optionNotes]. */
        val optionOff: Set<Int> = emptySet(),
        /** Called with the chosen index; the screen re-renders afterward. */
        val onChoose: (Int) -> Unit,
    ) : SettingItem() { val value: CharSequence? get() = summary ?: options.getOrNull(current) }

    /**
     * Task 012 C: a free value or a small group (a slider, a place search, the calendars): a tap expands [body] below the row.
     * [ready] is asked first; false means that something has to happen before (a permission question), which then calls
     * [SettingsContext.expand] itself. The body stays as it is while other rows change.
     */
    class Panel(
        override val id: String, override val title: CharSequence, val value: CharSequence?, override val note: CharSequence?,
        override val enabled: Boolean = true, override val keywords: List<String> = emptyList(),
        val ready: () -> Boolean = { true },
        val body: (PanelScope) -> android.view.View,
    ) : SettingItem()

    /** A row that opens something else (another screen, a system screen, a link). */
    class Action(
        override val id: String, override val title: CharSequence, val value: CharSequence?, override val note: CharSequence?,
        override val enabled: Boolean = true, override val keywords: List<String> = emptyList(),
        /** Shown as a link (opens something outside the launcher). */
        val link: Boolean = false,
        val onClick: () -> Unit,
    ) : SettingItem()

    /** Plain text (About: version, license text). */
    class Info(
        override val id: String, override val title: CharSequence, val text: CharSequence?,
        override val keywords: List<String> = emptyList(),
    ) : SettingItem() { override val note: CharSequence? get() = null; override val enabled get() = true }
}

/** Whether a tap on the row expands a section below it. */
val SettingItem.expands: Boolean get() = enabled && (this is SettingItem.Choice || this is SettingItem.Panel)

/** What the content of an expanded section gets (task 012 C). */
class PanelScope(val activity: android.app.Activity, val theme: dev.cleanroom.launcher.theme.Theme, val views: SettingsViews,
    /** Collapses the section. */
    val close: () -> Unit,
    /** False once the section is closing: it is still on the screen then. */
    val isOpen: () -> Boolean = { true },
    /** Keeps a row and the part that opens below it on the screen while that part grows. */
    val follow: (View, View) -> Unit = { _, _ -> }) {
    /** Asked first when Back is pressed: whether the section closed something of its own. */
    var back: () -> Boolean = { false }
}

/** [searchOnly]: settings that live on a screen of their own (the Icons screen); the settings search finds them here and opens that screen. */
class SettingsSection(val id: String, val title: CharSequence, val items: List<SettingItem>, val searchOnly: List<SettingItem.Action> = emptyList())

class SettingsPage(val category: SettingsCategory, val sections: List<SettingsSection>)

/** Builds a page: `section("top", getString(R.string.sec_top)) { toggle(...); choice(...) }`. */
class PageBuilder(private val category: SettingsCategory) {
    private val sections = ArrayList<SettingsSection>()
    fun section(id: String, title: CharSequence, block: SectionBuilder.() -> Unit) {
        val b = SectionBuilder().apply(block)
        if (b.items.isNotEmpty()) sections += SettingsSection(id, title, b.items, b.searchOnly)
    }
    fun build() = SettingsPage(category, sections)
}

class SectionBuilder {
    val items = ArrayList<SettingItem>()
    val searchOnly = ArrayList<SettingItem.Action>()
    fun add(i: SettingItem) { items += i }
    fun toggle(id: String, title: CharSequence, note: CharSequence?, checked: Boolean, enabled: Boolean = true,
               keywords: List<String> = emptyList(), panel: ((PanelScope) -> android.view.View)? = null, onChange: (Boolean) -> Boolean) =
        add(SettingItem.Toggle(id, title, note, checked, enabled, keywords, panel, onChange))
    fun choice(id: String, title: CharSequence, note: CharSequence?, options: List<CharSequence>, current: Int, enabled: Boolean = true,
               keywords: List<String> = emptyList(), optionNotes: List<CharSequence> = emptyList(), optionArt: ((Int) -> android.view.View)? = null,
               body: ((PanelScope, (Int) -> Unit) -> android.view.View)? = null, summary: CharSequence? = null, stays: (Int) -> Boolean = { false },
               below: ((PanelScope) -> android.view.View?)? = null, belowKey: Any? = null, optionOff: Set<Int> = emptySet(), onChoose: (Int) -> Unit) =
        add(SettingItem.Choice(id, title, note, options, current, enabled, keywords, optionNotes, optionArt, body, summary, stays, below, belowKey, optionOff, onChoose))
    fun panel(id: String, title: CharSequence, value: CharSequence?, note: CharSequence?, enabled: Boolean = true,
              keywords: List<String> = emptyList(), ready: () -> Boolean = { true }, body: (PanelScope) -> android.view.View) =
        add(SettingItem.Panel(id, title, value, note, enabled, keywords, ready, body))
    /** Found by the settings search only; [onClick] opens the screen that holds the setting. */
    fun searchOnly(id: String, title: CharSequence, value: CharSequence?, keywords: List<String> = emptyList(), onClick: () -> Unit) {
        searchOnly += SettingItem.Action(id, title, value, null, true, keywords, false, onClick)
    }
    fun action(id: String, title: CharSequence, value: CharSequence?, note: CharSequence?, enabled: Boolean = true,
               keywords: List<String> = emptyList(), link: Boolean = false, onClick: () -> Unit) =
        add(SettingItem.Action(id, title, value, note, enabled, keywords, link, onClick))
    fun info(id: String, title: CharSequence, text: CharSequence?, keywords: List<String> = emptyList()) =
        add(SettingItem.Info(id, title, text, keywords))
}

/** A category's content and summary. Implementations live next to the features they configure (one per category). */
interface CategoryPage {
    val category: SettingsCategory
    /** The category's sections for the current settings. */
    fun build(ctx: SettingsContext): SettingsPage
    /** One line of its main current values for the first screen (A1), e.g. "Default · Large". */
    fun summary(ctx: SettingsContext): CharSequence
}

/**
 * What a [CategoryPage] needs from the settings screen: the current values, a way to change them, the activity for dialogs,
 * permissions and system screens, and a re-render after a change that the settings flow does not announce.
 */
interface SettingsContext {
    val activity: android.app.Activity
    val settings: dev.cleanroom.launcher.data.Settings
    val store: dev.cleanroom.launcher.data.SettingsStore
    fun str(res: Int, vararg args: Any): String = activity.getString(res, *args)
    fun render()
    /** Answer 020 §1: the accent swatches offered during this visit of the settings. */
    val accentOffer: dev.cleanroom.launcher.theme.AccentOffer.Memory
    fun requestPermission(permission: String, onResult: (Boolean) -> Unit)
    /** Opens [category] (at [target], an item or section id, when given), e.g. a link row from one category to another. */
    fun open(category: SettingsCategory, target: String? = null)
    /** A short themed message at the bottom of the screen (replaces system toasts). */
    fun message(res: Int)
    /** Task 012 C: opens the section of row [id] (null: closes the open one). */
    fun expand(id: String?)
    /** Whether the section of row [id] is open or still closing; rows that exist only while they are used look at it. */
    fun expanded(id: String): Boolean
    /** Flows that live in the activity. */
    fun chooseTopContent(c: dev.cleanroom.launcher.data.TopContent)
    /** The installed widgets as the content of an expanded section. */
    fun widgetList(p: PanelScope): android.view.View
    /** Opens the system's notification-access screen; [turnOn]: the notifications switch turns on when access was given (06 §1.3). */
    fun openNotificationAccess(turnOn: Boolean)
}

/** A search hit: the item and where it lives. */
class SettingsHit(val category: SettingsCategory, val sectionId: String, val sectionTitle: CharSequence, val item: SettingItem,
    /** The row is on a screen of its own: a tap runs the item instead of opening the category at it. */
    val searchOnly: Boolean = false)

/**
 * A3: matches the words of a setting's name, its values (all options of a choice), its note and its keywords, in the
 * current language. Each word of the query must start a word of that text (accents and case folded), so "strip" finds
 * "Letter strip on Home" and "dens" finds it by the keyword "density".
 */
object SettingsSearchMatcher {
    fun fold(s: CharSequence): String =
        Normalizer.normalize(s.toString().lowercase(Locale.ROOT), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

    private fun words(s: String) = s.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }

    fun texts(i: SettingItem): List<CharSequence> = buildList {
        add(i.title); i.note?.let { add(it) }; addAll(i.keywords)
        when (i) {
            is SettingItem.Choice -> addAll(i.options)
            is SettingItem.Action -> i.value?.let { add(it) }
            is SettingItem.Panel -> i.value?.let { add(it) }
            is SettingItem.Info -> i.text?.let { add(it) }
            is SettingItem.Toggle -> Unit
        }
    }

    fun matches(query: String, i: SettingItem, extra: List<CharSequence> = emptyList()): Boolean {
        val q = words(fold(query))
        if (q.isEmpty()) return false
        val w = (texts(i) + extra).flatMap { words(fold(it)) }
        return q.all { qw -> w.any { it.startsWith(qw) } }
    }

    /** Hits over [pages] in category order. Only the row's own words are matched (task 007 A3), not its section's or category's name. */
    @Suppress("UNUSED_PARAMETER")
    fun search(query: String, pages: List<SettingsPage>, categoryTitle: (SettingsCategory) -> CharSequence = { it.key }): List<SettingsHit> {
        val out = ArrayList<SettingsHit>()
        for (p in pages) for (s in p.sections) for (i in s.items + s.searchOnly) {
            if (matches(query, i)) out += SettingsHit(p.category, s.id, s.title, i, i in s.searchOnly)
        }
        // Rows whose own name matches come first.
        return out.sortedBy { if (matches(query, SettingItem.Info("", it.item.title, null))) 0 else 1 }
    }
}
