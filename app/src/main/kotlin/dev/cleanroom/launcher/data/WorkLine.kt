package dev.cleanroom.launcher.data

import dev.cleanroom.launcher.model.AppEntry
import dev.cleanroom.launcher.text.Clip
import dev.cleanroom.launcher.text.clipped

/** One line of the remembered work entries (serial, component, label, time, can uninstall, category); null for a damaged line. */
data class WorkLine(val serial: Long, val component: String, val label: String, val canUninstall: Boolean, val category: Int) {
    companion object {
        fun parse(line: String): WorkLine? {
            val p = line.split('\t')
            if (p.size < 5) return null
            val serial = p[0].toLongOrNull() ?: return null
            val slash = p[1].indexOf('/')
            if (slash <= 0 || slash == p[1].length - 1) return null
            val label = p[2].clipped(Clip.LABEL).ifBlank { p[1].substring(0, slash) }
            return WorkLine(serial, p[1], label, p[4] == "1", p.getOrNull(5)?.toIntOrNull() ?: AppEntry.NO_CATEGORY)
        }
    }
}
