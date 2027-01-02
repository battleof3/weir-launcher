package dev.cleanroom.launcher.report

import android.os.Bundle

/**
 * What the user wrote and switched on the report page (task 035 B3). In memory as long as the settings task lives, and in the saved state of its
 * screens; in no file of the launcher's own.
 */
class ReportDraft {
    var kind = ReportKind.PROBLEM
    var words = ""
    /** The switches the user has changed; the others go by the kind. */
    val set = HashMap<ReportPart, Boolean>()

    fun on(p: ReportPart) = set[p] ?: (kind == ReportKind.PROBLEM)
    private var used = false
    private val empty get() = !used && words.isEmpty() && set.isEmpty()

    fun clear() { kind = ReportKind.PROBLEM; words = ""; set.clear(); used = false }

    fun save(out: Bundle) {
        if (words.isEmpty() && set.isEmpty() && kind == ReportKind.PROBLEM) return
        out.putBundle(KEY, Bundle().apply {
            putString("kind", kind.name); putString("words", words)
            for ((p, v) in set) putBoolean("part_${p.name}", v)
        })
    }

    /** Only into a process that has none yet. */
    fun restore(from: Bundle?) {
        val b = from?.getBundle(KEY) ?: return
        if (!empty) return
        used = true
        kind = ReportKind.entries.firstOrNull { it.name == b.getString("kind") } ?: ReportKind.PROBLEM
        words = b.getString("words").orEmpty()
        for (p in ReportPart.entries) if (b.containsKey("part_${p.name}")) set[p] = b.getBoolean("part_${p.name}")
    }

    private companion object { const val KEY = "report" }
}
