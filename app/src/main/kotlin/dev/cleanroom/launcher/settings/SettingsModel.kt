package dev.cleanroom.launcher.settings

import android.view.View
import dev.cleanroom.launcher.R
import java.text.Normalizer
import java.util.Locale

/**
 * Tasks 007 A and 025: the settings' structure. A page ([SettingsCategory]) is a list of cards ([SettingsSection]) of rows ([SettingItem]). Its
 * content is built from the current settings by its [CategoryPage] every time it is shown or a value changes, always with all rows; [Shown] says
 * which of them the current mode shows. The same description serves the screens, the summaries, the search and the debug list.
 *
 * A new setting gets a line in [SettingsTable] and in the table in docs/DECISIONS.md.
 */
enum class SettingsCategory(val key: String, val titleRes: Int, val iconRes: Int, val group: Group) {
    APPEARANCE("appearance", R.string.cat_appearance, R.drawable.ic_cat_appearance, Group.STYLE),
    ICONS("icons", R.string.sec_icons, R.drawable.ic_cat_icons, Group.STYLE),
    CLOCK("clock", R.string.cat_clock, R.drawable.ic_cat_clock, Group.STYLE),
    HOME("home", R.string.cat_home, R.drawable.ic_cat_home, Group.AROUND),
    APP_LIST("applist", R.string.cat_applist, R.drawable.ic_cat_applist, Group.AROUND),
    DOT("dot", R.string.cat_dot, R.drawable.ic_cat_dot, Group.AROUND),
    SEARCH("search", R.string.cat_search, R.drawable.ic_cat_search, Group.AROUND),
    NOTIFICATIONS("notifications", R.string.cat_notifications, R.drawable.ic_cat_notifications, Group.SYSTEM),
    ABOUT("about", R.string.cat_about, R.drawable.ic_cat_about, Group.SYSTEM);

    /** The first screen's cards (task 025 A1). */
    enum class Group(val titleRes: Int) { STYLE(R.string.group_style), AROUND(R.string.group_around), SYSTEM(R.string.group_system) }

    companion object { fun byKey(k: String?) = entries.firstOrNull { it.key == k } }
}

/** A setting inside a merged row (task 025 A4), or one that a value brings up inside its section: found by the search under its own name. */
class RowPart(val id: String, val title: CharSequence, val value: CharSequence?, val words: List<CharSequence> = emptyList(),
    val advanced: Boolean = false, val needs: CharSequence? = null)

/** What the two modes and the search have to know about a row (task 025 B, C). */
class RowMeta {
    /** Only Advanced shows it. */
    var advanced = false
    /** B3: why it can't do anything right now: Simple leaves it out, Advanced dims it with this reason. */
    var needs: CharSequence? = null
    /** B3: something is wrong with it (its access is gone): it shows in both modes, and is never dimmed. */
    var attention = false
    /** B2: how many settings that only Advanced shows differ from their default here. */
    var changed = 0
    var parts: List<RowPart> = emptyList()
    /** What a search result says of it beside its value (Accent color: that this theme doesn't use it). */
    var remark: CharSequence? = null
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
    val meta = RowMeta()
    /** Whether the row can be used: a row that has no effect now is dimmed, one that needs attention isn't. */
    val usable: Boolean get() = enabled && (meta.needs == null || meta.attention)
    /** The line below the name: the reason where the row has no effect. */
    val line: CharSequence? get() = if (meta.needs != null && !meta.attention) meta.needs else note

    /** On/off: a switch on the row. [onChange] returns whether the new state is taken (false: the switch flips back). */
    class Toggle(
        override val id: String, override val title: CharSequence, override val note: CharSequence?,
        val checked: Boolean, override val enabled: Boolean = true, override val keywords: List<String> = emptyList(),
        /** Task 012 C: an explanation or question shown below the row (opened with [SettingsContext.expand]), never a dialog. */
        val panel: ((PanelScope) -> android.view.View)? = null,
        /** Task 025 A4: more settings inside the row, while the switch is on; the row's text then opens and closes them, the switch stays a switch. */
        val inside: ((PanelScope) -> android.view.View)? = null, val insideKey: Any? = null,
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
        /** Task 025 A4: above the options (the clock's preview), and the font each option is written in. */
        val above: ((PanelScope) -> android.view.View)? = null, val faces: List<android.graphics.Typeface>? = null,
        /** Task 028: the open [body] follows a change of the value itself ([PanelScope.changed]) and is not built again for it. */
        val inPlace: Boolean = false,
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
        /** Task 035 A: a quiet line with a small button that removes it. */
        val remove: (() -> Unit)? = null,
        val onClick: () -> Unit,
    ) : SettingItem()

    /** Plain text (About: version, license text). */
    class Info(
        override val id: String, override val title: CharSequence, val text: CharSequence?,
        override val keywords: List<String> = emptyList(),
        /** A line of help below a card's controls: small, and no result of the search. */
        val help: Boolean = false,
    ) : SettingItem() { override val note: CharSequence? get() = null; override val enabled get() = true }
}

/** Whether a tap on the row expands a section below it. */
val SettingItem.expands: Boolean get() = usable && (this is SettingItem.Choice || this is SettingItem.Panel || this is SettingItem.Toggle && inside != null && checked)

/** What the content of an expanded section gets (task 012 C). */
class PanelScope(val activity: android.app.Activity, val theme: dev.cleanroom.launcher.theme.Theme, val views: SettingsViews,
    /** Collapses the section. */
    val close: () -> Unit,
    /** False once the section is closing: it is still on the screen then. */
    val isOpen: () -> Boolean = { true },
    /** Keeps a row and the part that opens below it on the screen while that part grows. */
    val follow: (View, View) -> Unit = { _, _ -> },
    /** Shows another value in the section's row, for one that isn't stored yet (029 D1). */
    val value: (CharSequence) -> Unit = {}) {
    /** Asked first when Back is pressed: whether the section closed something of its own. */
    var back: () -> Boolean = { false }
    /** Called after every change of a setting while the section is open, for contents that follow by themselves. */
    var changed: () -> Unit = {}
}

/** A card of a page (task 025 A3). */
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
    fun add(i: SettingItem) { i.meta.advanced = SettingsTable.advanced(i.id); items += i }
    /**
     * Rows with what the modes have to know of them: [needs]: why they have no effect now (B3); [changed]: how many of their settings that only
     * Advanced shows differ from the default (B2); [attention]: their access is gone, say.
     */
    fun rows(needs: CharSequence? = null, changed: Int = 0, attention: Boolean = false, parts: List<RowPart> = emptyList(), block: SectionBuilder.() -> Unit) {
        val from = items.size
        block()
        for (i in items.subList(from, items.size)) i.meta.let {
            if (needs != null) it.needs = needs
            it.changed += changed; it.attention = it.attention || attention; it.parts += parts
        }
    }
    fun toggle(id: String, title: CharSequence, note: CharSequence?, checked: Boolean, enabled: Boolean = true,
               keywords: List<String> = emptyList(), panel: ((PanelScope) -> android.view.View)? = null, inside: ((PanelScope) -> android.view.View)? = null,
               insideKey: Any? = null, onChange: (Boolean) -> Boolean) =
        add(SettingItem.Toggle(id, title, note, checked, enabled, keywords, panel, inside, insideKey, onChange))
    fun choice(id: String, title: CharSequence, note: CharSequence?, options: List<CharSequence>, current: Int, enabled: Boolean = true,
               keywords: List<String> = emptyList(), optionNotes: List<CharSequence> = emptyList(), optionArt: ((Int) -> android.view.View)? = null,
               body: ((PanelScope, (Int) -> Unit) -> android.view.View)? = null, summary: CharSequence? = null, stays: (Int) -> Boolean = { false },
               below: ((PanelScope) -> android.view.View?)? = null, belowKey: Any? = null, optionOff: Set<Int> = emptySet(),
               above: ((PanelScope) -> android.view.View)? = null, faces: List<android.graphics.Typeface>? = null, inPlace: Boolean = false, onChoose: (Int) -> Unit) =
        add(SettingItem.Choice(id, title, note, options, current, enabled, keywords, optionNotes, optionArt, body, summary, stays, below, belowKey, optionOff, above, faces, inPlace, onChoose))
    fun panel(id: String, title: CharSequence, value: CharSequence?, note: CharSequence?, enabled: Boolean = true,
              keywords: List<String> = emptyList(), ready: () -> Boolean = { true }, body: (PanelScope) -> android.view.View) =
        add(SettingItem.Panel(id, title, value, note, enabled, keywords, ready, body))
    fun action(id: String, title: CharSequence, value: CharSequence?, note: CharSequence?, enabled: Boolean = true,
               keywords: List<String> = emptyList(), link: Boolean = false, remove: (() -> Unit)? = null, onClick: () -> Unit) =
        add(SettingItem.Action(id, title, value, note, enabled, keywords, link, remove, onClick))
    fun info(id: String, title: CharSequence, text: CharSequence?, keywords: List<String> = emptyList(), help: Boolean = false) =
        add(SettingItem.Info(id, title, text, keywords, help))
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
    /**
     * Task 025 B4: whether row [id] shows its full form: in Advanced, and in Simple while a search result or a link shows it (C3). The search
     * describes every row in its full form.
     */
    fun full(id: String): Boolean
    /** Answer 020 §1: the accent swatches offered during this visit of the settings. */
    val accentOffer: dev.cleanroom.launcher.theme.AccentOffer.Memory
    /** Task 028: the custom color's picker, kept as long as the page is open. */
    val picker: PickerState
    /**
     * Task 028: while a finger drags in the picker, the page takes the accent of [color] without anything being stored, and
     * [shown] gets the color as the theme shows it, a moment later. null: the drag is over.
     */
    fun previewAccent(color: Int?, shown: (Int) -> Unit)
    /** Task 025 F: the wheel or the slider of [picker] changes the accent: the page turns transparent around it. */
    fun picking(picker: View) {}
    /** Task 025 F5: the open section of row [id] changed its height: the page brings it as low as it goes. False: it stays where it is. */
    fun lower(id: String): Boolean = false
    /** Task 032 D3: plays the lock animation on the full screen, without locking. */
    fun previewLock() {}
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
    /** The widgets to pick from show in the section of "Top of Home" (none was chosen yet, or another one is wanted). */
    val pickingWidget: Boolean get() = false
    fun pickWidget() {}
    /** The installed widgets as the content of an expanded section. */
    fun widgetList(p: PanelScope): android.view.View
    /** Opens the system's notification-access screen; [turnOn]: the notifications switch turns on when access was given (06 §1.3). */
    fun openNotificationAccess(turnOn: Boolean)
}

/** Task 025 B: which rows of a page show. */
object Shown {
    /** [extra]: rows that Simple would leave out but that show until the page is left, because a search result or a link led to them (C3). */
    fun shows(i: SettingItem, advanced: Boolean, extra: Set<String> = emptySet()): Boolean =
        advanced || i.id in extra || i.meta.attention || !i.meta.advanced && i.meta.needs == null

    /** The page as it shows: without the rows left out and without empty cards. */
    fun page(p: SettingsPage, advanced: Boolean, extra: Set<String> = emptySet()) = SettingsPage(p.category,
        p.sections.mapNotNull { s -> s.items.filter { shows(it, advanced, extra) }.takeIf { it.isNotEmpty() }?.let { SettingsSection(s.id, s.title, it) } })

    /** The mark "Advanced" on a row that Simple shows although it belongs to Advanced. */
    fun marked(i: SettingItem, advanced: Boolean) = !advanced && i.meta.advanced

    /** B2: whether the page has rows that only Advanced shows, and how many of their settings were changed; null: it has none. */
    fun more(p: SettingsPage): Int? = p.sections.flatMap { it.items }.filter { it.meta.advanced }.takeIf { it.isNotEmpty() }?.sumOf { it.meta.changed }
}

/** A search hit: the row, the page and card it is on, and the setting inside it that was meant, if one was. */
class SettingsHit(val category: SettingsCategory, val sectionTitle: CharSequence, val item: SettingItem, val part: RowPart? = null) {
    val title: CharSequence get() = part?.title ?: item.title
    val advanced: Boolean get() = part?.advanced == true || item.meta.advanced
    val needs: CharSequence? get() = if (item.meta.attention) null else part?.needs ?: item.meta.needs ?: item.meta.remark
}

/**
 * Task 025 C: finds settings by the words of their name, their values, their note, their card and page, and by the names and words they had in
 * earlier builds ([OldWords]) and by everyday words for it ([EverydayWords]). Each word of the query must start a word of that text (accents and case folded). Built once from pages in their full
 * form, for as long as no setting changes: a letter typed only looks things up.
 */
class SettingsIndex(pages: List<SettingsPage>, pageTitle: (SettingsCategory) -> CharSequence) {
    private class Entry(val hit: SettingsHit, val name: List<String>, val values: List<String>, val all: List<String>)

    private val entries: List<Entry> = pages.flatMap { p ->
        val page = SettingsSearchMatcher.words(pageTitle(p.category))
        p.sections.flatMap { s ->
            val place = page + SettingsSearchMatcher.words(s.title)
            s.items.filter { (it as? SettingItem.Info)?.help != true }.flatMap { i ->
                fun entry(part: RowPart?): Entry {
                    val name = SettingsSearchMatcher.words(part?.title ?: i.title)
                    val values = (if (part != null) part.words + listOfNotNull(part.value) else SettingsSearchMatcher.values(i)).flatMap(SettingsSearchMatcher::words)
                    val rest = if (part != null) emptyList() else (listOfNotNull(i.note, i.meta.needs) + i.keywords).flatMap(SettingsSearchMatcher::words)
                    fun List<String>.spelled() = flatMap(SearchWords::spellings)
                    return Entry(SettingsHit(p.category, s.title, i, part), name.spelled(), values.spelled(),
                        (name + values + rest + place + OldWords.of(part?.id ?: i.id) + EverydayWords.of(part?.id ?: i.id)).spelled())
                }
                listOf(entry(null)) + i.meta.parts.map(::entry)
            }
        }
    }

    /**
     * C2: matches in the name first, then in the values, then all others; within each, the order of the pages. The setting that a plain name means
     * comes before them all (QA r41 part C, [SearchWords.MAIN]).
     */
    fun search(query: String): List<SettingsHit> {
        val q = SettingsSearchMatcher.words(query)
        if (q.isEmpty()) return emptyList()
        val main = SearchWords.main(q)
        fun find(q: List<String>): List<SettingsHit> {
            fun List<String>.has() = q.all { w -> any { it.startsWith(w) } }
            return entries.mapNotNull { e -> (if (main != null && (e.hit.part?.id ?: e.hit.item.id) == main) -1 else if (e.name.has()) 0 else if (e.values.has()) 1 else if (e.all.has()) 2 else return@mapNotNull null) to e.hit }
                .sortedBy { it.first }.map { it.second }
        }
        // A plural that no row has, as "colors" may be: its singular.
        return find(q).takeIf { it.size > (if (main == null) 0 else 1) } ?: run { find(q.map { SearchWords.singular(it) ?: it }) }
    }
}

object SettingsSearchMatcher {
    private val MARKS = Regex("\\p{Mn}+")
    private val BETWEEN = Regex("[^\\p{L}\\p{N}]+")
    fun fold(s: CharSequence): String = Normalizer.normalize(s.toString().lowercase(Locale.ROOT), Normalizer.Form.NFD).replace(MARKS, "")
    fun words(s: CharSequence): List<String> = fold(s).split(BETWEEN).filter { it.isNotEmpty() }

    /** Every value a row offers, and the one it shows. */
    fun values(i: SettingItem): List<CharSequence> = when (i) {
        is SettingItem.Choice -> i.options + i.optionNotes + listOfNotNull(i.summary)
        is SettingItem.Action -> listOfNotNull(i.value)
        is SettingItem.Panel -> listOfNotNull(i.value)
        is SettingItem.Info -> listOfNotNull(i.text)
        is SettingItem.Toggle -> emptyList()
    }
}
