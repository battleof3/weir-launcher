package dev.cleanroom.launcher.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicInteger

/**
 * Saved icon pictures. Several threads load icons, and the process can end at any time, so a file is written beside its place
 * and moved there when it is complete. The platform decodes a cut-off PNG into a partly empty picture without an error, so a
 * file without its end mark (written in place by an earlier version) counts as missing and is made again.
 */
object IconFiles {
    private const val MAX_BYTES = 8L * 1024 * 1024
    private val seq = AtomicInteger()
    private val IEND = byteArrayOf(0x49, 0x45, 0x4E, 0x44)

    fun write(f: File, b: Bitmap) {
        val t = File(f.path + "." + seq.incrementAndGet() + ".tmp")
        try {
            f.parentFile?.mkdirs()
            val ok = FileOutputStream(t).use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            if (!ok || !t.renameTo(f)) t.delete()
        } catch (e: Exception) { t.delete() } // best effort
    }

    fun read(f: File): Bitmap? = try {
        // No saved icon comes near this size; a file that does is not one.
        val d = if (f.length() <= MAX_BYTES) f.readBytes() else ByteArray(0)
        val b = if (complete(d)) BitmapFactory.decodeByteArray(d, 0, d.size) else null
        if (b == null && f.exists()) f.delete()
        b
    } catch (e: Exception) { null }

    /** A PNG ends with an empty IEND chunk: its name and four bytes of checksum. */
    fun complete(d: ByteArray): Boolean = d.size > 20 && IEND.indices.all { d[d.size - 8 + it] == IEND[it] }
}
