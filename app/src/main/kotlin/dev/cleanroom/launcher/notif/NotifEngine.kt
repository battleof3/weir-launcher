package dev.cleanroom.launcher.notif

/** One app in one profile (serial = device-wide user serial number, like EntryKey). */
data class AppId(val pkg: String, val serial: Long)

data class Msg(val sender: String?, val text: String)

/**
 * Everything the engine needs to know about one active notification: a plain copy of the platform fields (spec 06).
 * No framework types, so the rules can be unit tested. [toString] never prints content (spec 06 §10).
 */
data class NotifData(
    val key: String,
    val app: AppId,
    /** Effective group key: the override key if the system set one, otherwise the app's own group (§4.1). */
    val groupKey: String? = null,
    val summaryFlag: Boolean = false,
    val autoSummary: Boolean = false,
    // Raw facts about the notification (classified by [NotifEngine.isExcluded] / [NotifEngine.isBackground]).
    val hiddenBySystem: Boolean = false,
    val media: Boolean = false,
    val call: Boolean = false,
    val ongoing: Boolean = false,
    val noClear: Boolean = false,
    val foregroundService: Boolean = false,
    val progress: Boolean = false,
    val navigation: Boolean = false,
    val importance: Int = IMPORTANCE_DEFAULT,
    val canShowBadge: Boolean = true,
    val conversation: Boolean = false,
    // Content.
    val title: String? = null,
    val text: String? = null,
    val longText: String? = null,
    val messages: List<Msg> = emptyList(),
    val whenMs: Long = 0,
    val showWhen: Boolean = false,
    val sortKey: String? = null,
    val postTime: Long = 0,
    val hasContentIntent: Boolean = false,
    val hasFullScreenIntent: Boolean = false,
    val autoCancel: Boolean = false,
    val channelId: String? = null,
) {
    val isSummary get() = groupKey != null && summaryFlag
    val dismissable get() = !ongoing && !noClear
    val hasContent get() = !title.isNullOrBlank() || !text.isNullOrBlank() || messages.isNotEmpty()

    override fun toString() = "NotifData(#${key.hashCode().toString(16)}, ${app.pkg})"

    companion object {
        const val IMPORTANCE_MIN = 1
        const val IMPORTANCE_DEFAULT = 3
    }
}

/** What a row shows. Value equality lets the adapters redraw only rows whose preview really changed. */
data class PreviewInfo(
    val key: String,
    val title: String?,
    val text: String?,
    val whenMs: Long,
    val showWhen: Boolean,
    val conversation: Boolean,
    val dismissable: Boolean,
    /** Number of listed notifications in the panel (0 if none; the expand control opens the panel). */
    val panelCount: Int,
)

/** One line of the panel. [grouped] rows of one group are adjacent. */
data class PanelEntry(val n: NotifData, val grouped: Boolean)

/** What a panel entry shows below its title (spec 06 §7 item 3, answer 004 item 3). */
object PanelText {
    /**
     * Normally the notification's own text. With [showLastMessages] (optional setting, off by default) a conversation
     * lists its last three messages, each with its sender. Ordering of entries is not affected by this.
     */
    fun body(n: NotifData, showLastMessages: Boolean): String? {
        if (showLastMessages && n.conversation && n.messages.size > 1) {
            return n.messages.takeLast(3).joinToString("\n") { m -> if (m.sender.isNullOrBlank()) m.text else "${m.sender}: ${m.text}" }
        }
        return n.longText ?: n.text
    }
}

/** Keys to cancel in the system, and keys to drop from the launcher's own view immediately (§8). */
data class DismissPlan(val cancel: List<String>, val drop: Set<String>)

/**
 * The rules of spec 06 §2-§9 over a set of active notifications. Pure and single-threaded.
 * Decisions are recorded in docs/DECISIONS.md.
 */
class NotifEngine {
    private class Slot(var data: NotifData, var seq: Long)

    private val slots = LinkedHashMap<String, Slot>()
    private var counter = 0L
    private val seen = HashMap<AppId, Long>()

    val size get() = slots.size
    fun get(key: String): NotifData? = slots[key]?.data
    fun all(): List<NotifData> = slots.values.map { it.data }

    fun clear() { slots.clear(); seen.clear() }

    /** A notification was posted or updated: it replaces the old one in place and counts as new (§5.2, §9.2). */
    fun post(n: NotifData) {
        val s = slots[n.key]
        if (s == null) slots[n.key] = Slot(n, ++counter) else { s.data = n; s.seq = ++counter }
    }

    fun remove(key: String) { slots.remove(key) }
    fun remove(keys: Collection<String>) { keys.forEach { slots.remove(it) } }

    /**
     * Replaces the whole set (connect, ranking update). A key whose post time did not change keeps its "newness",
     * everything else counts as newly posted.
     */
    fun sync(list: List<NotifData>) {
        val old = HashMap(slots)
        slots.clear()
        for (n in list) {
            val o = old[n.key]
            slots[n.key] = if (o != null && o.data.postTime == n.postTime) { o.data = n; o } else Slot(n, ++counter)
        }
    }

    /** Opening the panel counts as having looked at the app's current notifications (§5.2, §7.3). */
    fun markSeen(app: AppId) { seen[app] = counter }

    fun forgetApps(keep: (AppId) -> Boolean) {
        val gone = slots.values.filter { !keep(it.data.app) }.map { it.data.key }
        remove(gone)
    }

    // ------------------------------------------------------------------ classification (§3)

    /** Never shown anywhere: hidden by the system, the auto-summary, media, calls, nothing to show (§3.1, §4.4). */
    fun isExcluded(n: NotifData) = n.hiddenBySystem || n.autoSummary || n.media || n.call

    /** Reachable in the panel, but never takes the row's preview (§3.2, §3.3). */
    fun isBackground(n: NotifData) =
        n.ongoing || n.foregroundService || n.progress || n.navigation ||
            n.importance <= NotifData.IMPORTANCE_MIN || !n.canShowBadge

    private fun isNew(n: Slot) = n.seq > (seen[n.data.app] ?: 0L)

    /** §5 order: conversations first, louder channel first, newer first, key as the stable tie-break. */
    private val general = Comparator<NotifData> { a, b ->
        val c1 = b.conversation.compareTo(a.conversation)
        if (c1 != 0) return@Comparator c1
        val c2 = b.importance.compareTo(a.importance)
        if (c2 != 0) return@Comparator c2
        val c3 = b.postTime.compareTo(a.postTime)
        if (c3 != 0) return@Comparator c3
        a.key.compareTo(b.key)
    }

    /** Inside a group: the app's sort keys (lexicographic) first, then the general order (§4.5). */
    private val inGroup = Comparator<NotifData> { a, b ->
        val sa = a.sortKey; val sb = b.sortKey
        when {
            sa != null && sb != null -> { val c = sa.compareTo(sb); if (c != 0) c else general.compare(a, b) }
            sa != null -> -1
            sb != null -> 1
            else -> general.compare(a, b)
        }
    }

    // ------------------------------------------------------------------ grouping (§4)

    private fun appSlots(app: AppId) = slots.values.filter { it.data.app == app }

    /** Visible members of [app], grouped: children stay together, summaries hidden while children are present. */
    private fun units(app: AppId): List<List<Slot>> {
        val vis = appSlots(app).filter { !isExcluded(it.data) && it.data.hasContent }
        val childGroups = vis.filter { !it.data.isSummary && it.data.groupKey != null }.groupBy { it.data.groupKey }
        val out = ArrayList<List<Slot>>()
        for (s in vis) {
            val n = s.data
            if (n.groupKey == null) out.add(listOf(s))
            else if (n.isSummary) { if (childGroups[n.groupKey] == null) out.add(listOf(s)) }
        }
        for ((_, members) in childGroups) out.add(members.sortedWith { a, b -> inGroup.compare(a.data, b.data) })
        return out
    }

    // ------------------------------------------------------------------ panel (§7)

    /** What the panel lists, in order. Groups are placed by their best member. */
    fun panel(app: AppId): List<PanelEntry> {
        val us = units(app).sortedWith { a, b ->
            general.compare(a.minWithOrNull { x, y -> general.compare(x.data, y.data) }!!.data, b.minWithOrNull { x, y -> general.compare(x.data, y.data) }!!.data)
        }
        return us.flatMap { u -> u.map { PanelEntry(it.data, u.size > 1 || it.data.groupKey != null) } }
    }

    // ------------------------------------------------------------------ preview (§5)

    /** The notification shown on the row of [app], or null. */
    fun preview(app: AppId): NotifData? {
        class Cand(val show: NotifData, val rep: Slot, val fresh: Boolean)
        val cands = ArrayList<Cand>()
        for (u in units(app)) {
            val childrenOfGroup = u.filter { !it.data.isSummary && it.data.groupKey != null }
            if (childrenOfGroup.isEmpty()) {
                val s = u[0]
                if (!isBackground(s.data)) cands.add(Cand(s.data, s, isNew(s)))
                continue
            }
            val prev = childrenOfGroup.filter { !isBackground(it.data) }
            if (prev.isEmpty()) continue
            val best = prev.minWithOrNull { x, y -> general.compare(x.data, y.data) }!!
            val fresh = prev.filter { isNew(it) }
            // The summary is never the preview while children exist: the best (newest qualifying) child is used.
            val bestFresh = fresh.minWithOrNull { x, y -> general.compare(x.data, y.data) }
            cands.add(Cand((bestFresh ?: best).data, bestFresh ?: best, fresh.isNotEmpty()))
        }
        if (cands.isEmpty()) return null
        val pool = cands.filter { it.fresh }.ifEmpty { cands }
        return pool.minWithOrNull { x, y -> general.compare(x.rep.data, y.rep.data) }!!.show
    }

    fun previewInfo(app: AppId): PreviewInfo? {
        val p = preview(app) ?: return null
        return PreviewInfo(p.key, p.title, p.text ?: p.messages.lastOrNull()?.text, p.whenMs, p.showWhen, p.conversation,
            p.dismissable, panel(app).size)
    }

    /** Previews of every app that has one. */
    fun previews(): Map<AppId, PreviewInfo> {
        val out = LinkedHashMap<AppId, PreviewInfo>()
        for (app in slots.values.map { it.data.app }.distinct()) previewInfo(app)?.let { out[app] = it }
        return out
    }

    // ------------------------------------------------------------------ dismissal (§8)

    /**
     * Plans the dismissal of [keys]: only dismissable ones; never an auto-summary; a child of an app-defined group
     * also takes the summary along when it was the last child; an app-defined summary takes its group along.
     */
    fun planDismiss(keys: Collection<String>): DismissPlan {
        val targets = keys.mapNotNull { slots[it]?.data }.filter { it.dismissable && !it.autoSummary }
        val cancel = LinkedHashSet<String>()
        val drop = LinkedHashSet<String>()
        for (t in targets) { cancel.add(t.key); drop.add(t.key) }
        for (t in targets) if (t.isSummary) {
            all().filter { it.app == t.app && it.groupKey == t.groupKey && !it.isSummary }.forEach { drop.add(it.key) }
        }
        val touched = targets.filter { !it.isSummary && it.groupKey != null }.map { it.app to it.groupKey }.distinct()
        for ((app, g) in touched) {
            val remaining = all().any { it.app == app && it.groupKey == g && !it.isSummary && it.key !in drop }
            if (!remaining) {
                all().filter { it.app == app && it.groupKey == g && it.isSummary && !it.autoSummary && it.key !in cancel }
                    .forEach { cancel.add(it.key); drop.add(it.key) }
            }
        }
        return DismissPlan(cancel.toList(), drop)
    }

    /** Clear all in the panel: every dismissable listed notification of the app (§7.6). */
    fun planClearAll(app: AppId): DismissPlan = planDismiss(panel(app).filter { it.n.dismissable }.map { it.n.key })

    fun canClearAll(app: AppId) = panel(app).any { it.n.dismissable }
}
