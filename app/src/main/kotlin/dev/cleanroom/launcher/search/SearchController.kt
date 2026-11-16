package dev.cleanroom.launcher.search

import android.Manifest
import android.app.AlertDialog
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
import android.widget.Toast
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
    private val prefs = activity.getSharedPreferences("search_permissions", Context.MODE_PRIVATE)

    private var jobs = HashMap<Section, Job>()
    private var lastApps: List<SearchItem.Result> = emptyList()
    private var lastText = ""
    private var active = false
    private var browserOk = false

    fun attach(adapter: SearchAdapter, panel: SearchPanel) { this.adapter = adapter; this.panel = panel }

    // ------------------------------------------------------------------ lifecycle

    fun onOpen() {
        active = true
        state.reset()
        settingsSearch.refreshDeveloperFlag() // §3.5: checked at every search open
        browserOk = web.available()
        storeOk = storeIntent("x").resolveActivity(ctx.packageManager) != null
        messages.newSearch()
        activity.lifecycleScope.launch(Dispatchers.Default) { settingsSearch.preload() }
    }

    fun onClose() {
        active = false
        jobs.values.forEach { it.cancel() }; jobs.clear()
        state.reset()
    }

    /** Back from the permission details screen or from settings: recompute everything for the current text. */
    fun onResume() { if (active) refresh(lastText) }

    // ------------------------------------------------------------------ results

    private fun computeApps(text: String): List<SearchItem.Result> {
        val now = System.currentTimeMillis()
        val entries = host.entries()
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
        val hits = app.search.search(entries, q, app.usage.counts(now))
        return hits.mapIndexed { i, h -> SearchItem.Result(h.entry, if (i == 0) ctx.getString(R.string.search_enter_hint) else null) }
    }

    fun refresh(text: String) {
        if (!active) return
        val settings = app.settings.current()
        lastText = text
        lastApps = computeApps(text)
        val gen = state.begin(text) { settingsSearch.stillMatches(text.trim(), it) }
        jobs.values.forEach { it.cancel() }; jobs.clear()
        if (!hasPermission(Manifest.permission.READ_CONTACTS)) prefs.edit().remove(Manifest.permission.READ_CONTACTS).apply()
        render()
        panel.results.scrollToPosition(0)
        val q = text.trim()
        val long = q.codePointCount(0, q.length) >= SearchLayout.MIN_CHARS
        if (!long) { state.clearSection(Section.CONTACTS); state.clearSection(Section.SETTINGS); state.clearSection(Section.MESSAGES); render(); return }

        if (settings.searchSettings) {
            jobs[Section.SETTINGS] = activity.lifecycleScope.launch(Dispatchers.Default) {
                val rows = try { settingsSearch.search(q) } catch (e: Exception) { emptyList() }
                withContext(Dispatchers.Main) { if (state.deliverSettings(gen, SectionData(q, rows))) render() }
            }
        } else state.clearSection(Section.SETTINGS)

        if (settings.searchContacts) {
            if (!contacts.hasPermission()) {
                state.deliverContacts(gen, SectionData(q, emptyList(), permissionMissing = true)); render()
            } else {
                jobs[Section.CONTACTS] = activity.lifecycleScope.launch(Dispatchers.IO) {
                    delay(DEBOUNCE_MS)
                    val rows = contacts.search(q)
                    withContext(Dispatchers.Main) { if (state.deliverContacts(gen, SectionData(q, rows))) render() }
                }
            }
        } else state.clearSection(Section.CONTACTS)

        if (BuildConfig.SMS_SEARCH && settings.searchMessages) {
            if (!messages.hasPermission()) {
                state.deliverMessages(gen, SectionData(q, emptyList(), permissionMissing = true)); render()
            } else {
                jobs[Section.MESSAGES] = activity.lifecycleScope.launch(Dispatchers.IO) {
                    delay(DEBOUNCE_MS)
                    messages.newSearch()
                    val rows = messages.search(q)
                    // Resolve sender names here so binding rows never touches the provider on the main thread.
                    rows.forEach { messages.senderName(it.address) }
                    withContext(Dispatchers.Main) { if (state.deliverMessages(gen, SectionData(q, rows))) render() }
                }
            }
        } else state.clearSection(Section.MESSAGES)
    }

    private fun render() {
        val s = app.settings.current()
        adapter.submit(SearchStack.order(SearchLayout.build(LayoutInput(
            text = lastText, apps = lastApps,
            contactsOn = s.searchContacts, settingsOn = s.searchSettings,
            messagesOn = BuildConfig.SMS_SEARCH && s.searchMessages,
            engine = s.webEngine, browserAvailable = browserOk,
            storeAvailable = storeOk,
            contacts = state.contacts, settings = state.settings, messages = state.messages,
            contactsExpanded = state.contactsExpanded, noAppsText = ctx.getString(R.string.search_no_results),
        ))))
    }

    private var storeOk = false
    private fun storeIntent(q: String) = Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=" + Uri.encode(q)))

    // ------------------------------------------------------------------ Enter

    /** Enter: the top app result of the current text, else the web search, else nothing (spec 07 §6.1). */
    fun go() {
        if (!active || panel.field.text.isBlank()) return
        val text = panel.field.text.toString()
        val apps = computeApps(text) // always for the current text, never waits for other sections
        if (apps.isNotEmpty()) {
            val v = panel.results.findViewHolderForAdapterPosition(0)?.itemView ?: panel.rootView
            host.launchApp(apps[0].entry, v)
            return
        }
        val engine = app.settings.current().webEngine
        if (engine != WebEngine.OFF && browserOk) onWeb(text.trim())
    }

    // ------------------------------------------------------------------ SearchActions

    override fun query() = lastText.trim()

    override fun onApp(e: AppEntry, v: View) = host.launchApp(e, v)
    override fun onAppLong(e: AppEntry, v: View) = host.appOptions(e, v)

    override fun onStore(q: String) {
        try { ctx.startActivity(storeIntent(q).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); host.opened(false) } catch (e: Exception) { toast(R.string.action_failed) }
    }

    override fun onWeb(q: String) {
        val url = app.settings.current().webEngine.urlFor(q) ?: return
        openUrl(url)
    }

    override fun onAddress(url: String) = openUrl(url)

    private fun openUrl(url: String) {
        if (web.open(url)) host.opened(false) else toast(R.string.action_failed)
    }

    override fun onSetting(e: SettingsEntry) {
        if (settingsSearch.open(e)) host.opened(false) else toast(R.string.action_failed)
    }

    override fun onSms(h: MessageHit) {
        if (messages.open(h)) host.opened(false) else toast(R.string.action_failed)
    }

    override fun senderName(address: String) = messages.senderName(address)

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
            .setItems(labels.toTypedArray()) { _, i -> acts[i]() }.show()
    }

    override fun onCall(h: ContactHit, v: View) = withNumber(h) { n ->
        startQuiet(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", n, null)))
    }

    override fun onMessage(h: ContactHit, v: View) = withNumber(h) { n ->
        startQuiet(Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", n, null)))
    }

    private fun startQuiet(i: Intent) {
        try { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); host.opened(false) } catch (e: Exception) { toast(R.string.action_failed) }
    }

    private fun withNumber(h: ContactHit, use: (String) -> Unit) {
        activity.lifecycleScope.launch {
            val list = withContext(Dispatchers.IO) { contacts.numbers(h.id, h.isWork) }
            when (val c = PhoneChoice.of(list)) {
                is PhoneChoice.Use -> use(c.number)
                is PhoneChoice.Pick -> AlertDialog.Builder(activity).setTitle(R.string.search_pick_number)
                    .setItems(c.numbers.map { "${it.label}: ${it.number}" }.toTypedArray()) { _, i -> use(c.numbers[i].number) }
                    .setNegativeButton(R.string.search_cancel, null).show()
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

    override fun onPermission(s: Section) {
        val perm = if (s == Section.CONTACTS) Manifest.permission.READ_CONTACTS else Manifest.permission.READ_SMS
        if (prefs.getBoolean(perm, false)) { openDetails(); return } // refused permanently before
        val t0 = SystemClock.uptimeMillis()
        host.requestPermission(perm) { granted ->
            if (granted) {
                prefs.edit().remove(perm).apply()
                refresh(lastText) // the permission row is replaced by matching rows without retyping
            } else if (!activity.shouldShowRequestPermissionRationale(perm)) {
                prefs.edit().putBoolean(perm, true).apply()
                // No dialog was shown (it was answered instantly): go to the details screen right away.
                if (SystemClock.uptimeMillis() - t0 < INSTANT_MS) openDetails()
            }
        }
    }

    private fun openDetails() {
        try {
            ctx.startActivity(Intent(SysSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ctx.packageName, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) { toast(R.string.action_failed) }
    }

    override fun onPermissionLong(s: Section, v: View) {
        val (title, off) = if (s == Section.CONTACTS) R.string.search_turn_off_contacts to true else R.string.search_turn_off_messages to false
        AlertDialog.Builder(activity).setItems(arrayOf(ctx.getString(title))) { _, _ ->
            app.settings.update { if (off) it.copy(searchContacts = false) else it.copy(searchMessages = false) }
            refresh(lastText)
        }.show()
    }

    private fun toast(res: Int) = Toast.makeText(ctx, res, Toast.LENGTH_SHORT).show()

    private companion object {
        const val DEBOUNCE_MS = 150L
        const val INSTANT_MS = 350L
    }
}
