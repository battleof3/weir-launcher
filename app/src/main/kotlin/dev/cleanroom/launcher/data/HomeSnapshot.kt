package dev.cleanroom.launcher.data

import dev.cleanroom.launcher.model.AppEntry
import dev.cleanroom.launcher.model.EntryKey
import dev.cleanroom.launcher.text.NormalizedLabel
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File

/**
 * Task 011 A1: what Home's first frame needs of the favorites, as they were when the launcher last ran: their entries (label, profile,
 * category) and the stamps their saved icons are filed under. It is read in one go at a process start, before the platform has been
 * asked for anything; the live list replaces it a moment later. It decides nothing: which apps are favorites comes from the database.
 */
class HomeSnapshot(private val file: File) {
    /** [known]: every favorite there was, also those that could not be shown then. */
    class Saved(val known: Set<EntryKey>, val entries: List<AppEntry>, val stamps: Map<EntryKey, String>)

    private var written: ByteArray? = null

    fun read(locales: String): Saved? = try {
        require(file.length() in 1..MAX_BYTES)
        val d = file.readBytes()
        decode(d, locales)?.also { written = d }
    } catch (e: Exception) { null }

    /** Writes [s] when it differs from what is there. Always from the same thread. */
    fun write(s: Saved, locales: String) {
        val d = try { encode(s, locales) } catch (e: Exception) { file.delete(); written = null; return }
        if (written?.contentEquals(d) == true) return
        try {
            val t = File(file.path + ".tmp")
            t.writeBytes(d)
            if (t.renameTo(file)) written = d else t.delete()
        } catch (e: Exception) { /* best effort: the next start asks the platform */ }
    }

    companion object {
        private const val FORMAT = 2
        private const val MAX = 500
        private const val MAX_BYTES = 1L shl 20

        fun encode(s: Saved, locales: String): ByteArray {
            val out = ByteArrayOutputStream()
            DataOutputStream(out).use { o ->
                o.writeInt(FORMAT); o.writeUTF(locales)
                o.writeInt(s.known.size); for (k in s.known) key(o, k)
                o.writeInt(s.entries.size)
                for (e in s.entries) {
                    key(o, e.key); o.writeUTF(s.stamps[e.key].orEmpty())
                    o.writeUTF(e.packageName); o.writeUTF(e.label); o.writeBoolean(e.isWork); o.writeLong(e.firstInstallTime); o.writeBoolean(e.dimmed)
                    o.writeBoolean(e.canUninstall); o.writeInt(e.category)
                    val n = e.norm
                    o.writeUTF(n.sortKey); o.writeUTF(n.matchKey); o.writeUTF(n.rawKey); o.writeInt(n.wordStarts.size); n.wordStarts.forEach(o::writeInt); o.writeChar(n.indexLetter.code)
                }
            }
            val d = out.toByteArray()
            return d + sum(d) // a file that was cut off or damaged is not used
        }

        private fun sum(d: ByteArray, size: Int = d.size): ByteArray {
            val v = java.util.zip.CRC32().apply { update(d, 0, size) }.value.toInt()
            return ByteArray(4) { (v shr (24 - 8 * it)).toByte() }
        }

        fun decode(d: ByteArray, locales: String): Saved? = try {
            require(d.size > 4 && sum(d, d.size - 4).contentEquals(d.copyOfRange(d.size - 4, d.size)))
            DataInputStream(ByteArrayInputStream(d)).use { i ->
                if (i.readInt() != FORMAT || i.readUTF() != locales) return null
                fun count(max: Int) = i.readInt().also { require(it in 0..max) }
                val known = (0 until count(MAX)).mapTo(LinkedHashSet()) { key(i) }
                val stamps = HashMap<EntryKey, String>()
                val entries = (0 until count(MAX)).map {
                    val k = key(i); stamps[k] = i.readUTF()
                    val pkg = i.readUTF(); val label = i.readUTF(); val work = i.readBoolean(); val time = i.readLong(); val dimmed = i.readBoolean()
                    val uninstall = i.readBoolean(); val category = i.readInt()
                    val norm = NormalizedLabel(i.readUTF(), i.readUTF(), i.readUTF(), IntArray(count(d.size)) { i.readInt() }, i.readChar())
                    AppEntry(k, pkg, label, work, time, dimmed, uninstall, norm, category)
                }
                Saved(known, entries, stamps)
            }
        } catch (e: Exception) { null }

        private fun key(o: DataOutputStream, k: EntryKey) { o.writeUTF(k.component); o.writeLong(k.serial) }
        private fun key(i: DataInputStream) = EntryKey(i.readUTF(), i.readLong())
    }
}
