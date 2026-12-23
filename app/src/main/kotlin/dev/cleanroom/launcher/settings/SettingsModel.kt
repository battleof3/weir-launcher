package dev.cleanroom.launcher.settings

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
        val onChange: (Boolean) -> Boolean,
    ) : SettingItem()

    /** Several values: the row shows the current one; a tap opens a choice with every value and the current one marked. */
    class Choice(
        override val id: String, override val title: CharSequence, override val note: CharSequence?,
        val options: List<CharSequence>, val current: Int, override val enabled: Boolean = true,
        override val keywords: List<String> = emptyList(),
        /** Task 008 A8: a short description per option, and a small picture beside each (theme previews, accent swatches). */
        val optionNotes: List<CharSequence> = emptyList(), val optionArt: ((Int) -> android.view.View)? = null,
        /** Called with the chosen index; the screen re-renders afterwards. */
        val onChoose: (Int) -> Unit,
    ) : SettingItem() { val value: CharSequence? get() = options.getOrNull(current) }

    /** A row with its own control or flow (a slider dialog, a place search, a system screen, a link). */
    class Action(
        override val id: String, override val title: CharSequence, val value: CharSequence?, override val note: CharSequence?,
        override val enabled: Boolean = true, override val keywords: List<String> = emptyList(),
        /** Shown as a link (opens something outside the launcher). */
        val link: Boolean = false,
        val onClick: () -> Unit,
    ) : SettingItem()

    /** Plain text (About: version, licence text). */
    class Info(
        override val id: String, override val title: CharSequence, val text: CharSequence?,
        override val keywords: List<String> = emptyList(),
    ) : SettingItem() { override val note: CharSequence? get() = null; override val enabled get() = true }
}

class SettingsSection(val id: String, val title: CharSequence, val items: List<SettingItem>)

class SettingsPage(val category: SettingsCategory, val sections: List<SettingsSection>)

/** Builds a page: `section("top", getString(R.string.sec_top)) { toggle(...); choice(...) }`. */
class PageBuilder(private val category: SettingsCategory) {
    private val sections = ArrayList<SettingsSection>()
    fun section(id: String, title: CharSequence, block: SectionBuilder.() -> Unit) {
        val b = SectionBuilder().apply(block)
        if (b.items.isNotEmpty()) sections += SettingsSection(id, title, b.items)
    }
    fun build() = SettingsPage(category, sections)
}

class SectionBuilder {
    val items = ArrayList<SettingItem>()
    fun add(i: SettingItem) { items += i }
    fun toggle(id: String, title: CharSequence, note: CharSequence?, checked: Boolean, enabled: Boolean = true,
               keywords: List<String> = emptyList(), onChange: (Boolean) -> Boolean) =
        add(SettingItem.Toggle(id, title, note, checked, enabled, keywords, onChange))
    fun choice(id: String, title: CharSequence, note: CharSequence?, options: List<CharSequence>, current: Int, enabled: Boolean = true,
               keywords: List<String> = emptyList(), optionNotes: List<CharSequence> = emptyList(), optionArt: ((Int) -> android.view.View)? = null,
               onChoose: (Int) -> Unit) =
        add(SettingItem.Choice(id, title, note, options, current, enabled, keywords, optionNotes, optionArt, onChoose))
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
    fun requestPermission(permission: String, onResult: (Boolean) -> Unit)
    /** Opens [category] (at [target], an item or section id, when given), e.g. a link row from one category to another. */
    fun open(category: SettingsCategory, target: String? = null)
    /** A short themed message at the bottom of the screen (replaces system toasts). */
    fun message(res: Int)
    /** Flows that live in the activity: dialogs and system screens. */
    fun explainNotificationAccess(forMedia: Boolean = false)
    fun chooseTopContent(c: dev.cleanroom.launcher.data.TopContent)
    fun pickWidget()
    fun chooseTopHeight(currentDp: Int)
}

/** A search hit: the item and where it lives. */
class SettingsHit(val category: SettingsCategory, val sectionId: String, val sectionTitle: CharSequence, val item: SettingItem)

/**
 * A3: matches the words of a setting's name, its values (all options of a choice), its note and its keywords, in the
 * current language. Each word of the query must start a word of that text (accents and case folded), so "strip" finds
 * "Letter strip on Home" and "dens" finds "Result density".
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
        for (p in pages) for (s in p.sections) for (i in s.items) {
            if (matches(query, i)) out += SettingsHit(p.category, s.id, s.title, i)
        }
        // Rows whose own name matches come first.
        return out.sortedBy { if (matches(query, SettingItem.Info("", it.item.title, null))) 0 else 1 }
    }
}
