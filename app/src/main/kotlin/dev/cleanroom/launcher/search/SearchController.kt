package dev.cleanroom.launcher.search

import android.Manifest
import android.app.AlertDialog
import dev.cleanroom.launcher.ui.HomeDialogs
import dev.cleanroom.launcher.ui.showOnHome
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Process
import android.os.SystemClock
import android.provider.ContactsContract
import android.provider.Settings as SysSettings
import android.view.View
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import dev.cleanroom.launcher.BuildConfig
import dev.cleanroom.launcher.LauncherApp
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.model.AppEntry
import dev.cleanroom.launcher.ui.SearchActions
import dev.cleanroom.launcher.ui.SearchAdapter
import dev.cleanroom.launcher.ui.SearchPanel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the search controller needs from the home activity. */
interface SearchHost {
    fun entries(): List<AppEntry>
    fun launchApp(e: AppEntry, v: View)
    fun appOptions(e: AppEntry, v: View)
    /** A non-app result was opened: search closes like after an app launch (spec 07 §1.5). */
    fun opened(closeNow: Boolean)
    fun requestPermission(permission: String, onResult: (Boolean) -> Unit)
    fun openLauncherSettings()
}

/**
 * Orchestrates the search sources (spec 07): app rows are computed synchronously on every keystroke, the other
 * sections are filled in from background lookups tagged with a generation so stale results are dropped.
 */
class SearchController(
    private val activity: ComponentActivity,
    private val app: LauncherApp,
    private val host: SearchHost,
) : SearchActions {

    private lateinit var adapter: SearchAdapter
    private lateinit var panel: SearchPanel
    private val ctx: Context get() = activity

    private val state = SearchState()
    private val contacts = ContactsSource(activity)
    private val messages = MessagesSource(activity)
    private val photos = ContactPhotos(activity)
    private val web = WebOpener(activity)
    private val settingsSearch = SettingsSearch(activity, app.normalizer)
    private val prefs = activity.applicationContext.getSharedPreferences("search_permissions", Context.MODE_PRIVATE)

    private var jobs = HashMap<Section, Job>()
    private var lastApps: List<SearchItem.Result> = emptyList()
    private var lastText = ""
    private var active = false
    private var webOk = false
    private var webLabel = ""
    private var requesting = false
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    /** C07.4: the launcher's one request of its own, made once the typing pauses (see refresh). */
    private val askContacts = Runnable {
        if (!active || app.settings.contactsPermissionAsked || requestInFlight() || contacts.hasPermission()) return@Runnable
        if (!app.settings.current().searchContacts) return@Runnable
        val q = lastText.trim()
        if (q.codePointCount(0, q.length) < SearchLayout.MIN_CHARS) return@Runnable
        app.settings.contactsPermissionAsked = true
        askPermission(Manifest.permission.READ_CONTACTS) { granted -> if (granted) refresh(lastText) }
    }
    private var requestStart = 0L
    /** A request the launcher made is still waiting for its answer; one older than [REQUEST_STALE_MS] is taken as lost (nothing can be on top of a tap that arrives). */
    private fun requestInFlight() = requesting && SystemClock.uptimeMillis() - requestStart < REQUEST_STALE_MS

    fun attach(adapter: SearchAdapter, panel: SearchPanel) {
        this.adapter = adapter; this.panel = panel
        panel.results.onRest = { if (late) render() }
    }

    // ---- task 021 B4, from the bottom only: the slower sections come in one step, and late rows never under a finger
    private val answers = Answers()
    /** What the slower sections showed when the query changed, as far as it still fits; they show it until the step. */
    private var kept: Triple<SectionData<ContactHit>?, SectionData<SettingsEntry>?, SectionData<MessageHit>?>? = null
    /** Search has just been opened: its first rows are not a repetition, whatever was typed last time. */
    private var fresh = false
    /** Rows wait for the list to be at rest. */
    private var late = false
    private val timeOver = Runnable { if (answers.over() && active) deliver() }

    /** A slower source has answered. */
    private fun arrived(s: Section) {
        if (!panel.fromBottom) { render(); return }
        val last = answers.answered(s)
        if (last) handler.removeCallbacks(timeOver)
        if (last || !answers.waiting) deliver()
    }

    private fun deliver() { if (panel.results.atRest) render() else late = true }

    private fun slowDown(s: Section): Long = dev.cleanroom.launcher.net.DebugKnobs.sourceDelay(s.ordinal)

    // ------------------------------------------------------------------ lifecycle

    fun onOpen() {
        active = true; fresh = true
        state.reset()
        settingsSearch.refreshDeveloperFlag() // §3.5: checked at every search open
        ready = SystemClock.uptimeMillis() - preparedAt < PREPARED_MS
        preparedAt = -PREPARED_MS
        if (!ready) lookAround()
        PermissionRules.forgetAfterPermissionChange(ctx, prefs)
        messages.newSearch()
        activity.lifecycleScope.launch(Dispatchers.Default) { settingsSearch.preload() }
    }

    /** Which apps answer a web search and an app-store search. */
    private fun lookAround() {
        refreshWeb()
        storeOk = storeIntent("x").resolveActivity(ctx.packageManager) != null
        storeCheckedAt = SystemClock.uptimeMillis()
    }

    /** Task 031 B: the finger is on the way to open search. The rows for an empty query are put in the list, which nobody sees yet; nothing else happens. */
    fun prepare() {
        if (active) return
        lookAround()
        preparedAt = SystemClock.uptimeMillis()
        lastText = ""; lastApps = computeApps("")
        panel.fromBottom = app.settings.current().resultsFromBottom
        val rows = layout(false)
        adapter.submit(if (panel.fromBottom) SearchLayout.fromField(rows) else rows)
        panel.results.scrollToPosition(0)
    }
    private var preparedAt = -PREPARED_MS
    /** The rows of an empty query are those of [prepare], a moment ago. */
    private var ready = false

    // ---- task 025 F3: what stands behind the settings of the search

    private var sample = false
    /** Invented results from every source that is on, for an invented text. Nothing is searched, asked for or remembered; the apps are the user's own. */
    fun showSample() {
        val s = app.settings.current()
        if (!sample) { sample = true; refreshWeb(); storeOk = storeIntent("x").resolveActivity(ctx.packageManager) != null }
        webLabel = web.targetLabel(s.webTarget, ctx.getString(R.string.search_web_target_any))
        val q = dev.cleanroom.launcher.preview.Samples.query(ctx)
        val hint = ctx.getString(R.string.search_enter_hint)
        val found = app.search.search(host.entries(), app.search.query(q), emptyMap()).map { it.entry }.ifEmpty { host.entries() }.take(3)
        panel.fromBottom = s.resultsFromBottom
        panel.showText(q)
        val rows = SearchLayout.build(LayoutInput(q, found.mapIndexed { i, e -> SearchItem.Result(e, if (i == 0) hint else null) },
            contactsOn = s.searchContacts, settingsOn = s.searchSettings, messagesOn = BuildConfig.SMS_SEARCH && s.searchMessages,
            webRowShown = s.webSearchRow && webOk, webTarget = webLabel, storeAvailable = storeOk && s.appStoreRow, density = s.density,
            contacts = SectionData(q, dev.cleanroom.launcher.preview.Samples.contacts(ctx)),
            settings = SectionData(q, CuratedPages.all.filter { e -> "${e.title} ${e.keywords}".lowercase().split(' ').any { it.startsWith(q) } }.take(s.density.settings)),
            messages = SectionData(q, dev.cleanroom.launcher.preview.Samples.messages(ctx).take(s.density.messages)),
            contactsExpanded = false, noAppsText = ctx.getString(R.string.search_no_results)))
        adapter.submit(if (s.resultsFromBottom) SearchLayout.fromField(rows) else rows)
        panel.results.scrollToPosition(0)
    }
    fun endSample() { sample = false; adapter.submit(emptyList()); panel.showText("") }

    fun onClose() {
        active = false
        handler.removeCallbacks(askContacts)
        jobs.values.forEach { it.cancel() }; jobs.clear()
        state.reset()
        handler.removeCallbacks(timeOver); answers.ask(emptyList()); kept = null; late = false
    }

    /** Back from the permission details screen or from settings: recompute everything for the current text. */
    fun onResume() { if (active) { refreshWeb(); refresh(lastText) } }

    /** Does anything handle the web-search action, and what is the target called (C07.2). */
    private fun refreshWeb() {
        webOk = web.available()
        webLabel = web.targetLabel(app.settings.current().webTarget, ctx.getString(R.string.search_web_target_any))
    }

    // ------------------------------------------------------------------ results

    private fun computeApps(text: String): List<SearchItem.Result> {
        val now = System.currentTimeMillis()
        // Task 012 E: hidden entries are found by a query, after all others and marked; never suggested.
        val (hidden, entries) = host.entries().partition { app.iconPacks.hidesEntries(it.packageName) }
        val q = app.search.query(text)
        if (q.isEmpty) {
            return Suggestions.build(app.usage.searchHistory(), entries, now).map {
                SearchItem.Result(it.entry, ctx.getString(when (it.reason) {
                    Reason.RECENT_SEARCH -> R.string.search_reason_recent
                    Reason.FREQUENT_SEARCH -> R.string.search_reason_frequent
                    Reason.NEW_APP -> R.string.search_reason_new
                }))
            }
        }
        val counts = app.usage.counts(now)
        val hits = app.search.search(entries, q, counts)
        val all = if (hidden.isEmpty()) hits else (hits + app.search.search(hidden, q, counts)).take(MAX_RESULTS)
        return all.mapIndexed { i, h ->
            val enter = if (i == 0) ctx.getString(R.string.search_enter_hint) else null
            SearchItem.Result(h.entry, if (i < hits.size) enter else listOfNotNull(ctx.getString(R.string.search_hidden_entry), enter).joinToString(" \u00b7 "))
        }
    }

    fun refresh(text: String) {
        if (!active) return
        val settings = app.settings.current()
        val turned = panel.fromBottom != settings.resultsFromBottom
        panel.fromBottom = settings.resultsFromBottom
        val same = text == lastText && !turned && !fresh
        fresh = false
        lastText = text
        // QA r19 p1: a store installed while search is open (or after it opened) counts from the next keystroke on.
        val now = SystemClock.uptimeMillis()
        if (now - storeCheckedAt > STORE_RECHECK_MS) { storeCheckedAt = now; storeOk = storeIntent("x").resolveActivity(ctx.packageManager) != null }
        if (!(ready && text.isEmpty())) lastApps = computeApps(text)
        ready = false
        val gen = state.begin(text, { contactStillMatches(text.trim(), it) }) { settingsSearch.stillMatches(text.trim(), it) }
        jobs.values.forEach { it.cancel() }; jobs.clear()
        if (hasPermission(Manifest.permission.READ_CONTACTS)) PermissionRules.clearAsked(prefs, Manifest.permission.READ_CONTACTS)
        val q = text.trim()
        val long = q.codePointCount(0, q.length) >= SearchLayout.MIN_CHARS
        if (panel.fromBottom) {
            handler.removeCallbacks(timeOver)
            if (!long) { state.clearSection(Section.CONTACTS); state.clearSection(Section.SETTINGS); state.clearSection(Section.MESSAGES) }
            kept = Triple(state.contacts, state.settings, state.messages)
            answers.ask(if (!long) emptyList() else buildList {
                if (settings.searchSettings) add(Section.SETTINGS)
                if (settings.searchContacts) add(Section.CONTACTS)
                if (BuildConfig.SMS_SEARCH && settings.searchMessages) add(Section.MESSAGES)
            })
            if (answers.waiting) handler.postDelayed(timeOver, Answers.WAIT_MS)
            // The same query again (a permission given, back from settings): what changes are late rows, and the list stays where it is.
            if (same) deliver() else { panel.results.forgetFinger(); render(moved = false); panel.results.scrollToPosition(0) }
            if (!long) { handler.removeCallbacks(askContacts); return }
        } else {
            render()
            panel.results.scrollToPosition(0)
        }
        if (!long) handler.removeCallbacks(askContacts)
        if (!long) { state.clearSection(Section.CONTACTS); state.clearSection(Section.SETTINGS); state.clearSection(Section.MESSAGES); render(); return }

        if (settings.searchSettings) {
            jobs[Section.SETTINGS] = activity.lifecycleScope.launch(Dispatchers.Default) {
                val rows = try { settingsSearch.search(q, settings.density.settings) } catch (e: Exception) { emptyList() }
                delay(slowDown(Section.SETTINGS))
                withContext(Dispatchers.Main) { if (state.deliverSettings(gen, SectionData(q, rows))) arrived(Section.SETTINGS) }
            }
        } else state.clearSection(Section.SETTINGS)

        if (settings.searchContacts) {
            if (!contacts.hasPermission()) {
                state.deliverContacts(gen, SectionData(q, emptyList(), permissionMissing = true)); arrived(Section.CONTACTS)
                // C07.4: the first time a search could show contacts the launcher asks, once, on its own.
                // QA r18/r19: the system dialog takes the keyboard's input, so it waits for a short pause in the typing
                // (ASK_PAUSE_MS); every keystroke restarts the wait, and a query shorter than the threshold cancels it.
                if (!app.settings.contactsPermissionAsked && !requestInFlight()) {
                    handler.removeCallbacks(askContacts); handler.postDelayed(askContacts, ASK_PAUSE_MS)
                }
            } else {
                jobs[Section.CONTACTS] = activity.lifecycleScope.launch(Dispatchers.IO) {
                    delay(DEBOUNCE_MS)
                    val rows = contacts.search(q)
                    delay(slowDown(Section.CONTACTS))
                    withContext(Dispatchers.Main) { if (state.deliverContacts(gen, SectionData(q, rows))) arrived(Section.CONTACTS) }
                }
            }
        } else state.clearSection(Section.CONTACTS)

        if (BuildConfig.SMS_SEARCH && settings.searchMessages) {
            if (!messages.hasPermission()) {
                state.deliverMessages(gen, SectionData(q, emptyList(), permissionMissing = true)); arrived(Section.MESSAGES)
            } else {
                jobs[Section.MESSAGES] = activity.lifecycleScope.launch(Dispatchers.IO) {
                    delay(DEBOUNCE_MS)
                    messages.newSearch()
                    val rows = messages.search(q, settings.density.messages)
                    // Resolve sender names here so binding rows never touches the provider on the main thread.
                    rows.forEach { messages.senderName(it.address) }
                    delay(slowDown(Section.MESSAGES))
                    withContext(Dispatchers.Main) { if (state.deliverMessages(gen, SectionData(q, rows))) arrived(Section.MESSAGES) }
                }
            }
        } else state.clearSection(Section.MESSAGES)
    }

    /** An old contact row stays while the new rows load only if its name still matches the new text (every typed word starts a word of the name). */
    private fun contactStillMatches(q: String, h: ContactHit): Boolean {
        val n = app.normalizer
        val ws = Regex("\\s+")
        val words = h.name.split(ws).filter { it.isNotEmpty() }.map { n.normalizeQuery(it) }
        val typed = q.split(ws).filter { it.isNotEmpty() }.map { n.normalizeQuery(it) }
        return typed.isNotEmpty() && typed.all { t -> t.isNotEmpty() && words.any { it.startsWith(t) } }
    }

    /** [moved]: the list keeps its place by itself; false right before it goes to its start. */
    private fun render(moved: Boolean = true) {
        if (!panel.fromBottom) { adapter.submit(layout(false)); return }
        late = false
        val items = SearchLayout.fromField(layout(answers.waiting))
        if (moved) panel.results.keepingPlace { adapter.submit(items) } else adapter.submit(items)
    }

    /** The rows for the query; [waiting]: with what the slower sources showed before (021 B4). */
    private fun layout(waiting: Boolean): List<SearchItem> {
        val s = app.settings.current()
        val old = if (waiting) kept else null
        val shown = adapter.items
        return SearchLayout.build(LayoutInput(
            text = lastText, apps = lastApps,
            contactsOn = s.searchContacts, settingsOn = s.searchSettings,
            messagesOn = BuildConfig.SMS_SEARCH && s.searchMessages,
            webRowShown = s.webSearchRow && webOk, webTarget = webLabel,
            storeAvailable = storeOk && s.appStoreRow, density = s.density,
            contacts = if (old != null) old.first else state.contacts, settings = if (old != null) old.second else state.settings, messages = if (old != null) old.third else state.messages,
            contactsExpanded = state.contactsExpanded, noAppsText = ctx.getString(R.string.search_no_results),
            waiting = waiting, messageShown = waiting && shown.any { it is SearchItem.Message },
            hinted = if (waiting && shown.none { it is SearchItem.Result }) SearchLayout.enterTarget(shown)?.id else null,
        ))
    }

    private var storeOk = false
    private var storeCheckedAt = 0L
    private fun storeIntent(q: String) = Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=" + Uri.encode(q)))

    // ------------------------------------------------------------------ Enter

    /**
     * Enter (spec 07 §6.1 as amended by C07.1): the top app result; with no app results, the row that carries the Enter hint
     * (first contact, setting, message or web row shown); else nothing. Never waits for slower sections.
     */
    fun go() {
        if (!active || panel.field.text.isBlank()) return
        val text = panel.field.text.toString()
        val apps = computeApps(text) // always for the current text, never waits for other sections
        if (apps.isNotEmpty()) {
            val v = panel.results.findViewHolderForAdapterPosition(0)?.itemView ?: panel.rootView
            host.launchApp(apps[0].entry, v)
            return
        }
        val items = adapter.items
        // From the bottom no row may carry the hint yet: then the first one found so far counts, shown or not (021 B4).
        val target = SearchLayout.enterTarget(items) ?: (if (panel.fromBottom) SearchLayout.enterTarget(layout(false)) else null) ?: return
        val view = panel.results.findViewHolderForAdapterPosition(items.indexOf(target).coerceAtLeast(0))?.itemView ?: panel.rootView
        when (target) {
            is SearchItem.Contact -> onContact(target.hit, view)
            is SearchItem.Setting -> onSetting(target.entry)
            is SearchItem.Sms -> onSms(target.hit)
            is SearchItem.WebRow -> onWeb(target.query)
            else -> Unit
        }
    }

    // ------------------------------------------------------------------ SearchActions

    override fun query() = lastText.trim()

    override fun onApp(e: AppEntry, v: View) = host.launchApp(e, v)
    override fun onAppLong(e: AppEntry, v: View) = host.appOptions(e, v)

    override fun onStore(q: String) {
        try { ctx.startActivity(storeIntent(q).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); host.opened(false) } catch (e: Exception) { toast(R.string.action_failed) }
    }

    override fun onWeb(q: String) {
        if (web.search(q, app.settings.current().webTarget)) host.opened(false) else toast(R.string.action_failed)
    }

    override fun onSetting(e: SettingsEntry) {
        if (settingsSearch.open(e)) host.opened(false) else toast(R.string.action_failed)
    }

    override fun onSms(h: MessageHit) {
        if (messages.open(h)) host.opened(false) else toast(R.string.action_failed)
    }

    override fun senderName(address: String) = if (sample) address else messages.senderName(address)

    override fun onShowMore() { state.expandContacts(); render() }

    // Contacts -----------------------------------------------------------

    override fun onContact(h: ContactHit, v: View) {
        val uri = contacts.lookupUri(h)
        try {
            ContactsContract.QuickContact.showQuickContact(ctx, v, uri, ContactsContract.QuickContact.MODE_LARGE, null)
            host.opened(true)
        } catch (e: Exception) {
            try {
                ctx.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                host.opened(false)
            } catch (e2: Exception) { toast(R.string.action_failed) }
        }
    }

    override fun onContactLong(h: ContactHit, v: View) {
        val labels = ArrayList<String>(); val acts = ArrayList<() -> Unit>()
        labels.add(ctx.getString(R.string.search_open_contact)); acts.add { onContact(h, v) }
        if (h.hasNumber) {
            labels.add(ctx.getString(R.string.search_call)); acts.add { onCall(h, v) }
            labels.add(ctx.getString(R.string.search_message)); acts.add { onMessage(h, v) }
        }
        AlertDialog.Builder(activity).setTitle(h.name.ifBlank { ctx.getString(R.string.search_unnamed_contact) })
            .setItems(labels.toTypedArray()) { _, i -> acts[i]() }.showOnHome()
    }

    /**
     * C07.3: places the call directly. The call permission is asked on the first tap (search stays open); denied: the
     * dialer with the number filled in; refused permanently: the dialer without asking.
     *
     * Round 12 (T52): the request is made in the tap itself. It used to wait for the number lookup (a provider query on a
     * worker thread, 0.2-0.7 s on a loaded device), so the first tap showed nothing for a while and a second tap met a
     * "request in flight" state. Now the lookup runs after the answer. A tap is never dropped for a state that cannot be true:
     * the only tap that is ignored is one that arrives while the system dialog this same button asked for is still coming up.
     */
    override fun onCall(h: ContactHit, v: View) {
        val perm = Manifest.permission.CALL_PHONE
        when {
            hasPermission(perm) -> withNumber(h) { placeCall(it) }
            PermissionRules.permanentlyRefused(PermissionRules.asked(prefs, perm), activity.shouldShowRequestPermissionRationale(perm)) ->
                withNumber(h) { dialNumber(it) }
            requestInFlight() -> Unit
            else -> askPermission(perm) { granted -> withNumber(h) { n -> if (granted) placeCall(n) else dialNumber(n) } }
        }
    }

    private fun dialNumber(n: String) = startQuiet(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", n, null)))

    private fun placeCall(n: String) {
        val tel = Uri.fromParts("tel", n, null)
        try { ctx.startActivity(Intent(Intent.ACTION_CALL, tel).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); host.opened(false) }
        catch (e: SecurityException) { dialNumber(n) } catch (e: Exception) { toast(R.string.action_failed) }
    }

    override fun onMessage(h: ContactHit, v: View) = withNumber(h) { n ->
        startQuiet(Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", n, null)))
    }

    private fun startQuiet(i: Intent) {
        try { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); host.opened(false) } catch (e: Exception) { toast(R.string.action_failed) }
    }

    private fun withNumber(h: ContactHit, use: (String) -> Unit) {
        val epoch = HomeDialogs.epoch
        activity.lifecycleScope.launch {
            val list = try { withContext(Dispatchers.IO) { contacts.numbers(h.id, h.isWork) } } catch (e: Exception) { emptyList() }
            if (epoch != HomeDialogs.epoch) return@launch // Home was pressed during the lookup: nothing may appear over Home
            when (val c = PhoneChoice.of(list)) {
                is PhoneChoice.Use -> use(c.number)
                is PhoneChoice.Pick -> AlertDialog.Builder(activity).setTitle(R.string.search_pick_number)
                    .setItems(c.numbers.map { "${it.label}: ${it.number}" }.toTypedArray()) { _, i -> use(c.numbers[i].number) }
                    .setNegativeButton(R.string.search_cancel, null).showOnHome()
                PhoneChoice.None -> toast(R.string.action_failed)
            }
        }
    }

    override fun photo(uri: String?, done: () -> Unit): Bitmap? {
        if (uri == null) return null
        photos.cached(uri)?.let { return it }
        if (photos.isMissing(uri)) return null
        activity.lifecycleScope.launch(Dispatchers.IO) {
            if (photos.load(uri) != null) withContext(Dispatchers.Main) { done() }
        }
        return null
    }

    /** The platform's work badge on a picture (spec 07 §2.3). */
    override fun workBadged(b: Drawable): Drawable {
        return try {
            val um = ctx.getSystemService(android.os.UserManager::class.java)
            val work = um.userProfiles.firstOrNull { it != Process.myUserHandle() } ?: return b
            ctx.packageManager.getUserBadgedIcon(b, work)
        } catch (e: Exception) { b }
    }

    // Permissions ----------------------------------------------------------

    private fun hasPermission(p: String) = ctx.checkSelfPermission(p) == android.content.pm.PackageManager.PERMISSION_GRANTED

    /** Asks the platform; remembers that we asked so a later "no dialog any more" state can be told from "never asked". */
    private fun askPermission(perm: String, onResult: (Boolean) -> Unit) {
        requesting = true
        val t0 = SystemClock.uptimeMillis()
        requestStart = t0
        host.requestPermission(perm) { granted ->
            requesting = false
            if (granted) PermissionRules.clearAsked(prefs, perm) else PermissionRules.markAsked(prefs, perm)
            // Safety net: a "denied" that came back at once without a dialog and with no rationale is a permanent refusal.
            instantDenied = !granted && SystemClock.uptimeMillis() - t0 < INSTANT_MS && !activity.shouldShowRequestPermissionRationale(perm)
            onResult(granted)
        }
    }
    private var instantDenied = false

    /** Tap on a permission row (§2.2, §4.2): the system dialog, or at once the launcher's App info after a permanent refusal. */
    override fun onPermission(s: Section) {
        val perm = if (s == Section.CONTACTS) Manifest.permission.READ_CONTACTS else Manifest.permission.READ_SMS
        if (requestInFlight()) return
        // Remembered as refused permanently: the platform answers at once without a dialog, and the same tap goes to App info
        // (the answer is recognized by its speed). If the platform state was reset from outside, the dialog simply shows.
        askPermission(perm) { granted ->
            if (granted) refresh(lastText) // the permission row is replaced by matching rows without retyping
            else if (instantDenied) openDetails()
        }
    }

    private fun openDetails() {
        try {
            ctx.startActivity(Intent(SysSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ctx.packageName, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)) // a stale sub-page from an earlier visit must not show
        } catch (e: Exception) { toast(R.string.action_failed) }
    }

    override fun onPermissionLong(s: Section, v: View) {
        val (title, off) = if (s == Section.CONTACTS) R.string.search_turn_off_contacts to true else R.string.search_turn_off_messages to false
        AlertDialog.Builder(activity).setItems(arrayOf(ctx.getString(title))) { _, _ ->
            app.settings.update { if (off) it.copy(searchContacts = false) else it.copy(searchMessages = false) }
            refresh(lastText)
        }.showOnHome()
    }

    /** Where the short messages go: Home shows its own pill (task 007 B: no system toasts on Home). */
    var onMessage: (CharSequence) -> Unit = {}
    private fun toast(res: Int) = onMessage(ctx.getString(res))

    private companion object {
        /** How long what [prepare] found counts. */
        const val PREPARED_MS = 5000L
        const val DEBOUNCE_MS = 150L
        /** Typing pause before the first contacts request (DECISIONS, search). */
        const val ASK_PAUSE_MS = 600L
        const val STORE_RECHECK_MS = 1000L
        const val INSTANT_MS = 700L
        const val REQUEST_STALE_MS = 8000L
    }
}
