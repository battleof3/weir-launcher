package dev.cleanroom.launcher.icons

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.os.SystemClock
import android.util.Log
import android.util.Xml
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File

/** What the launcher judged about a pack when it read it (B2, B4, C3, C5). */
data class PackProfile(val tone: Tone, val adaptive: Boolean, val hasCalendar: Boolean, val rows: Int, /** by which of the launcher's judgments */ val judged: Int = JUDGMENT) {
    val singleColor get() = tone != Tone.MULTI
    /** Taken as one of several colors by the judgment until 0.6.1, which one blue icon was enough for: worth another look. */
    val doubtful get() = judged < JUDGMENT && tone == Tone.MULTI && !adaptive
    fun encode() = "${tone.name};$adaptive;$hasCalendar;$rows;$judged"
    companion object {
        const val JUDGMENT = 2
        fun decode(s: String?): PackProfile? = try {
            val p = s!!.split(';')
            PackProfile(Tone.valueOf(p[0]), p[1].toBoolean(), p[2].toBoolean(), p[3].toInt(), p.getOrNull(4)?.toInt() ?: 1)
        } catch (e: Exception) { null }
    }
}

/** A pack's version as the platform reports it; the index is read again whenever it changes (E1). */
data class PackVersion(val code: Long, val updated: Long) {
    val stamp get() = "$code.$updated"
}

/**
 * Task 010 E1: the compact result of reading a pack's appfilter once. Every usable row goes into one binary file per pack
 * (component, kind, name), so later starts and later app installs never parse the appfilter again; only the rows of the
 * apps actually installed are kept in memory ([PackIconSource] asks for them in batches with [scan]).
 */
object PackIndex {
    private const val MAGIC = 0x57495058 // theme-ok: file magic number ("WIPX"), not a color
    private const val FORMAT = 1
    private const val MAX_ROWS_PER_APP = 100
    const val TAG = "WeirIcons"

    fun dir(c: Context) = File(c.filesDir, "iconpacks")
    private fun file(c: Context, pkg: String) = File(dir(c), "$pkg.idx")

    fun version(c: Context, pkg: String): PackVersion? = try {
        @Suppress("DEPRECATION") val pi = c.packageManager.getPackageInfo(pkg, 0)
        val code = if (android.os.Build.VERSION.SDK_INT >= 28) pi.longVersionCode else @Suppress("DEPRECATION") pi.versionCode.toLong()
        PackVersion(code, pi.lastUpdateTime)
    } catch (e: Exception) { null }

    /** The stored profile when the index on disk was made from [v]; null when the pack must be read (again). */
    fun storedProfile(c: Context, pkg: String, v: PackVersion): PackProfile? = try {
        DataInputStream(BufferedInputStream(file(c, pkg).inputStream(), 256)).use { i ->
            if (i.readInt() != MAGIC || i.readInt() != FORMAT) return null
            if (i.readUTF() != v.stamp) return null
            PackProfile.decode(i.readUTF())
        }
    } catch (e: Exception) { null }

    /**
     * Resources of the installed version of [pkg] in a configuration whose night flag is [night] (C2: the theme's dark value,
     * not the system's mode). Not through createPackageContext alone: a process that has used the pack before keeps the
     * platform's object for it, which goes on reading the APK from before an update.
     */
    fun resources(c: Context, pkg: String, night: Boolean): Resources {
        val ai = c.packageManager.getApplicationInfo(pkg, 0)
        fun config(from: Configuration) = Configuration(from).apply {
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                (if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO)
        }
        if (android.os.Build.VERSION.SDK_INT >= 31) return c.packageManager.getResourcesForApplication(ai, config(c.resources.configuration))
        val pc = c.createPackageContext(pkg, 0)
        if (pc.packageResourcePath == ai.sourceDir) return pc.createConfigurationContext(config(pc.resources.configuration)).resources
        val fresh = c.packageManager.getResourcesForApplication(ai)
        @Suppress("DEPRECATION") return Resources(fresh.assets, fresh.displayMetrics, config(fresh.configuration))
    }

    /**
     * Reads the appfilter of [pkg] and writes the index (off the main thread). Returns the profile, or null when the pack has
     * no readable appfilter. Logs the time it took (STATUS: "reading the appfilter"). Never throws: the pack may be removed
     * while it is read, its files may be damaged or far too large, the disk may be full.
     */
    @Synchronized
    fun read(c: Context, pkg: String, v: PackVersion): PackProfile? = try {
        readPack(c, pkg, v)
    } catch (e: Throwable) { // also out of memory or a parser that recursed too deep
        Log.w(TAG, "pack $pkg not read: ${e.javaClass.simpleName}")
        File(dir(c), "$pkg.rows.tmp").delete(); File(dir(c), "$pkg.idx.tmp").delete()
        null
    }

    private fun readPack(c: Context, pkg: String, v: PackVersion): PackProfile? {
        val t0 = SystemClock.elapsedRealtime()
        val res = resources(c, pkg, night = false)
        val dir = dir(c); dir.mkdirs()
        val tmp = File(dir, "$pkg.idx.tmp")
        var calendar = false
        val sample = ArrayList<String>()
        var rows = 0
        val bodyFile = File(dir, "$pkg.rows.tmp")
        try {
            DataOutputStream(BufferedOutputStream(bodyFile.outputStream(), 1 shl 16)).use { o ->
                val sink: (String, Byte, String) -> Unit = { comp, kind, name ->
                    o.writeUTF(comp); o.writeByte(kind.toInt()); o.writeUTF(name)
                    if (kind == AppFilter.CALENDAR) calendar = true
                    else if (sample.size < 400 && (rows < 24 || rows % 97 == 0)) sample.add(name)
                    rows++
                }
                val id = res.getIdentifier("appfilter", "xml", pkg)
                if (id != 0) res.getXml(id).use { AppFilter.parse(it, sink) }
                else res.assets.open("appfilter.xml").use { s ->
                    val p = Xml.newPullParser(); p.setInput(s, null); AppFilter.parse(p, sink)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "no readable appfilter in $pkg: ${e.javaClass.simpleName}")
            bodyFile.delete(); return null
        }
        val tRead = SystemClock.elapsedRealtime() - t0
        val known = Families.variant(pkg)
        // A drawable that can't be drawn leaves the pack taken as one of several colors.
        val judged = try { judge(c, pkg, res, sample) } catch (e: Exception) { Tone.MULTI to false }
        val profile = PackProfile(known?.tone ?: judged.first, judged.second, calendar, rows)
        DataOutputStream(BufferedOutputStream(tmp.outputStream(), 1 shl 16)).use { o ->
            o.writeInt(MAGIC); o.writeInt(FORMAT); o.writeUTF(v.stamp); o.writeUTF(profile.encode()); o.writeInt(rows)
            bodyFile.inputStream().use { it.copyTo(o) }
        }
        bodyFile.delete()
        tmp.renameTo(file(c, pkg))
        Log.i(TAG, "read appfilter of $pkg: $rows rows, parse ${tRead} ms, total ${SystemClock.elapsedRealtime() - t0} ms, profile $profile")
        return profile
    }

    /**
     * Rows of the given components (component -> rows in appfilter order), read from the index in one pass; null when it cannot
     * be read. A damaged index (its head may still look right) is thrown away and the pack read again, once.
     */
    fun scan(c: Context, pkg: String, want: Set<String>): Map<String, List<Pair<Byte, String>>>? {
        scanOnce(c, pkg, want)?.let { return it }
        file(c, pkg).delete()
        val v = version(c, pkg) ?: return null
        return if (read(c, pkg, v) == null) null else scanOnce(c, pkg, want)
    }

    private fun scanOnce(c: Context, pkg: String, want: Set<String>): Map<String, List<Pair<Byte, String>>>? {
        val out = HashMap<String, MutableList<Pair<Byte, String>>>()
        if (want.isEmpty()) return out
        val t0 = SystemClock.elapsedRealtime()
        try {
            DataInputStream(BufferedInputStream(file(c, pkg).inputStream(), 1 shl 16)).use { i ->
                if (i.readInt() != MAGIC || i.readInt() != FORMAT) return null
                i.readUTF(); i.readUTF()
                val n = i.readInt()
                repeat(n) {
                    val comp = i.readUTF(); val kind = i.readByte(); val name = i.readUTF()
                    if (comp in want) out.getOrPut(comp) { ArrayList(2) }.let { if (it.size < MAX_ROWS_PER_APP) it.add(kind to name) }
                }
            }
        } catch (e: Exception) { Log.w(TAG, "index scan failed: ${e.javaClass.simpleName}"); return null }
        Log.i(TAG, "scan of $pkg index for ${want.size} components: ${out.size} found, ${SystemClock.elapsedRealtime() - t0} ms")
        return out
    }

    /** Task 013 A2: every drawable the appfilter names, each once (a pack without a catalog; the calendar rows' prefixes are not drawables). */
    fun names(c: Context, pkg: String): Set<String>? {
        val v = version(c, pkg) ?: return null
        if (storedProfile(c, pkg, v) == null && read(c, pkg, v) == null) return null
        return try {
            DataInputStream(BufferedInputStream(file(c, pkg).inputStream(), 1 shl 16)).use { i ->
                if (i.readInt() != MAGIC || i.readInt() != FORMAT) return null
                i.readUTF(); i.readUTF()
                val out = LinkedHashSet<String>()
                repeat(i.readInt()) { i.skipBytes(i.readUnsignedShort()); val kind = i.readByte(); val n = i.readUTF(); if (kind == AppFilter.ITEM) out.add(n) }
                out
            }
        } catch (e: Exception) { null }
    }

    private fun selectionFile(c: Context, pkg: String) = File(dir(c), "$pkg.sel")

    /**
     * The rows of the installed apps as last looked up (an empty list: not in the pack), so a start does not go through the whole
     * index again. Null when there is none for this version of the pack.
     */
    fun readSelection(c: Context, pkg: String, stamp: String): Map<String, List<Pair<Byte, String>>>? = try {
        DataInputStream(BufferedInputStream(selectionFile(c, pkg).inputStream(), 1 shl 14)).use { i ->
            if (i.readInt() != MAGIC || i.readInt() != FORMAT || i.readUTF() != stamp) return null
            val out = HashMap<String, List<Pair<Byte, String>>>()
            repeat(i.readInt()) { val comp = i.readUTF(); out[comp] = List(i.readByte().toInt()) { i.readByte() to i.readUTF() } }
            out
        }
    } catch (e: Exception) { null }

    fun writeSelection(c: Context, pkg: String, stamp: String, rows: Map<String, List<Pair<Byte, String>>>) {
        try {
            val tmp = File(dir(c), "$pkg.sel.tmp")
            DataOutputStream(BufferedOutputStream(tmp.outputStream(), 1 shl 14)).use { o ->
                o.writeInt(MAGIC); o.writeInt(FORMAT); o.writeUTF(stamp); o.writeInt(rows.size)
                for ((comp, r) in rows) { o.writeUTF(comp); o.writeByte(r.size.coerceAtMost(MAX_ROWS_PER_APP)); for ((k, n) in r.take(MAX_ROWS_PER_APP)) { o.writeByte(k.toInt()); o.writeUTF(n) } }
            }
            tmp.renameTo(selectionFile(c, pkg))
        } catch (e: Exception) { Log.w(TAG, "selection not saved: ${e.javaClass.simpleName}") }
    }

    fun delete(c: Context, pkg: String) { file(c, pkg).delete(); selectionFile(c, pkg).delete(); File(dir(c), "$pkg.art").delete() }

    /**
     * B2/B4: judges a pack the family table does not know from a sample of its drawables, drawn small in a light and in a night
     * configuration: adaptive icons mean several colors; otherwise [toneOf] decides, and the pack "follows the night flag" when
     * the two configurations differ.
     */
    private fun judge(c: Context, pkg: String, day: Resources, names: List<String>): Pair<Tone, Boolean> {
        val night = try { resources(c, pkg, night = true) } catch (e: Exception) { day }
        val picked = names.distinct().take(24)
        var adaptive = false
        fun tone(res: Resources): Tone? {
            val px = 24
            val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val icons = ArrayList<IntArray>()
            for (n in picked) {
                val id = res.getIdentifier(n, "drawable", pkg); if (id == 0) continue
                val d = PackPictures.load(res, id) ?: continue
                if (d is AdaptiveIconDrawable) { adaptive = true; return Tone.MULTI }
                bmp.eraseColor(0); d.setBounds(0, 0, px, px); d.draw(canvas)
                icons += IntArray(px * px).also { bmp.getPixels(it, 0, px, 0, 0, px, px) }
            }
            bmp.recycle()
            return toneOf(icons)
        }
        val d = tone(day) ?: return Tone.MULTI to adaptive
        if (d == Tone.MULTI) return Tone.MULTI to adaptive
        val n = tone(night) ?: d
        return (if (n == Tone.MULTI) Tone.MULTI else if (n != d) Tone.FOLLOWS_NIGHT else d) to adaptive
    }

    /**
     * The tone of a pack from the pixels of some of its icons: single-color when every icon has one color and at most one in eight a
     * color other than most have (a line pack may draw a few in a hue of their own, QA r28 p1). Null: nothing is drawn.
     */
    fun toneOf(icons: List<IntArray>): Tone? {
        val drawn = icons.filter { px -> px.any { (it ushr 24) >= LineArt.SOLID } }
        if (drawn.isEmpty()) return null
        if (drawn.count { !LineArt.single(it) } * 33 > drawn.size) return Tone.MULTI
        val colors = drawn.map { LineArt.color(it) }
        fun light(c: Int) = 0.2126 * ((c shr 16) and 255) + 0.7152 * ((c shr 8) and 255) + 0.0722 * (c and 255)
        val main = colors.sortedBy { light(it) }[colors.size / 2]
        if (colors.count { LineArt.distance(it, main) > 48 } * 8 > colors.size) return Tone.MULTI
        return if (light(main) >= 127.5) Tone.LIGHT else Tone.DARK
    }
}
