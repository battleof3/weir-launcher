package dev.cleanroom.launcher.dot

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.annotation.DrawableRes
import dev.cleanroom.launcher.LauncherApp
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.model.AppEntry
import dev.cleanroom.launcher.model.EntryKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * How an action looks: [name] for the menu and picker, [spoken] for the screen reader, [button] for the button face
 * (a white-on-transparent symbol when [mono], drawn in the button's own icon color) and [list] for rows.
 */
class DotResolved(val name: String, val spoken: String, val button: Bitmap, val mono: Boolean, val list: Bitmap, val listMono: Boolean,
                  /** Task 010 C1: the app's icon in the chosen pack's style, for the button's normal face (previews keep [button]). */
                  val styled: Bitmap? = null) {
    val buttonIcon: DotIcon by lazy { DotIcon(button, mono) }
    val normalIcon: DotIcon by lazy { styled?.let { DotIcon(it, false) } ?: buttonIcon }
}

/** Resolves actions to names and icons off the main thread (spec 05 §8: monochrome layer, else role symbol, else color icon). */
class DotResolver(private val context: Context, private val app: LauncherApp, private val shortcuts: DotShortcuts) {
    private val cache = ConcurrentHashMap<String, DotResolved>()
    private val density = context.resources.displayMetrics.density
    /** Edge of the bitmaps in pixels (large enough for the 36 dp button icon and the 44 dp menu icon). */
    private val size = (density * 48).toInt()

    /** Ids resolved in this process; a face read from disk is used at once but re-resolved once (the app may have changed). */
    private val fresh = ConcurrentHashMap.newKeySet<String>()
    private val faceDir = java.io.File(context.cacheDir, "dot-faces")

    /** The resolved look: from memory or, right after a process start, from the copy saved on disk (no waiting for app lists). */
    fun cached(a: DotAction): DotResolved? = cache[a.id] ?: readFace(a.id)?.also { cache.putIfAbsent(a.id, it) }

    /** The system language changed: names and spoken labels are made again in the new one (QA r11 usability 1). */
    fun localeChanged() { cache.clear(); fresh.clear() }

    fun invalidate(pkg: String) {
        // The old look stays on the button until the re-resolve replaces it (never a flash of the not-set-up symbol).
        if (pkg == "*") { fresh.clear(); return }
        for (k in cache.keys) if (k.contains("/$pkg/")) fresh.remove(k) // ids: app:serial/pkg/Class, shortcut:serial/pkg/id. No copy: another thread may empty the map meanwhile
    }

    // Task 010 E3: the saved face belongs to one icon style too (the pack's look of the tap app).
    private fun faceFile(id: String) = java.io.File(faceDir, java.security.MessageDigest.getInstance("SHA-1")
        .digest((id + "|" + context.resources.configuration.locales.toLanguageTags() + (app.icons.styleKey ?: app.icons.persistedKey ?: "")).toByteArray()).joinToString("") { "%02x".format(it) })

    private fun png(b: Bitmap): ByteArray = java.io.ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()

    private fun writeFace(id: String, r: DotResolved) {
        try {
            faceDir.mkdirs()
            java.io.DataOutputStream(faceFile(id).outputStream().buffered()).use { o ->
                o.writeUTF(r.name); o.writeUTF(r.spoken); o.writeBoolean(r.mono); o.writeBoolean(r.listMono)
                val b = png(r.button); o.writeInt(b.size); o.write(b)
                val l = if (r.list === r.button) ByteArray(0) else png(r.list); o.writeInt(l.size); o.write(l)
                val st = r.styled?.let { if (it === r.list) ByteArray(0) else png(it) }
                o.writeInt(if (st == null) -1 else st.size); if (st != null) o.write(st)
            }
        } catch (e: Exception) { /* best effort */ }
    }

    private fun readFace(id: String): DotResolved? = try {
        val f = faceFile(id)
        if (!f.exists()) null else java.io.DataInputStream(f.inputStream().buffered()).use { i ->
            val name = i.readUTF(); val spoken = i.readUTF(); val mono = i.readBoolean(); val listMono = i.readBoolean()
            fun bytes(n: Int): Bitmap? { val d = FaceBytes.read(i, n, f.length()); return android.graphics.BitmapFactory.decodeByteArray(d, 0, n) }
            fun bmp(): Bitmap? { val n = i.readInt(); return if (n == 0) null else bytes(n) }
            val b = bmp()
            val l = bmp()
            val sn = i.readInt() // a face saved before task 010 ends here: read fails, the face is resolved again
            val st = if (sn < 0) null else if (sn == 0) (l ?: b) else bytes(sn)
            if (b == null) null else DotResolved(name, spoken, b, mono, l ?: b, listMono, st)
        }
    } catch (e: Exception) { null }

    /** Resolves in the background; [done] runs on the main thread. */
    fun load(a: DotAction, entries: Map<EntryKey, AppEntry>, done: (DotResolved) -> Unit) {
        if (a.id in fresh) cache[a.id]?.let { done(it); return }
        app.scope.launch {
            val real = withContext(Dispatchers.IO) { try { resolve(a, entries) } catch (e: Exception) { null } }
            // A placeholder is shown but not cached, so the next refresh (entries loaded after a cold start) tries again.
            if (real != null) { cache[a.id] = real; fresh.add(a.id); withContext(Dispatchers.IO) { writeFace(a.id, real) } }
            done(real ?: cache[a.id] ?: fallback(a))
        }
    }

    private fun vector(@DrawableRes res: Int, px: Int = size): Bitmap {
        val d = context.getDrawable(res)!!.mutate()
        val b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        d.setBounds(0, 0, px, px); d.draw(Canvas(b))
        return b
    }

    private fun symbol(res: Int, name: String, spoken: String = name): DotResolved {
        val b = vector(res)
        return DotResolved(name, spoken, b, true, b, true)
    }

    private fun fallback(a: DotAction): DotResolved = when (a) {
        is DotAction.Builtin -> builtin(a)
        is DotAction.App -> symbol(R.drawable.ic_dot_unset, a.packageName)
        is DotAction.Shortcut -> symbol(R.drawable.ic_dot_unset, a.shortcutId)
    }

    private fun builtin(a: DotAction.Builtin): DotResolved = when (a.builtinId) {
        DotAction.Builtin.SEARCH -> symbol(R.drawable.ic_dot_search, context.getString(R.string.dot_b_search))
        DotAction.Builtin.AGENDA -> symbol(R.drawable.ic_dot_agenda, context.getString(R.string.dot_b_agenda))
        DotAction.Builtin.APP_LIST -> symbol(R.drawable.ic_dot_apps, context.getString(R.string.dot_b_apps))
        DotAction.Builtin.SHADE -> symbol(R.drawable.ic_dot_shade, context.getString(R.string.dot_b_shade))
        DotAction.Builtin.CAMERA -> symbol(R.drawable.ic_dot_camera, context.getString(R.string.dot_b_camera))
        DotAction.Builtin.QUICK_SETTINGS -> symbol(R.drawable.ic_dot_quick, context.getString(R.string.dot_b_quick))
        DotAction.Builtin.SETTINGS -> symbol(R.drawable.ic_settings, context.getString(R.string.dot_b_settings))
        DotAction.Builtin.FLASHLIGHT -> symbol(R.drawable.ic_dot_flashlight, context.getString(R.string.dot_b_flash))
        DotAction.Builtin.FLIP_LIGHT_DARK -> symbol(R.drawable.ic_dot_flip, context.getString(R.string.dot_b_flip))
        DotAction.Builtin.LOCK_SCREEN -> symbol(R.drawable.ic_dot_lock, context.getString(R.string.dot_b_lock))
        DotAction.Builtin.WORK_PROFILE -> symbol(R.drawable.ic_dot_work, context.getString(R.string.dot_b_work))
        else -> symbol(R.drawable.ic_dot_unset, a.builtinId)
    }

    private fun resolve(a: DotAction, entries: Map<EntryKey, AppEntry>): DotResolved? = when (a) {
        is DotAction.Builtin -> builtin(a)
        is DotAction.App -> {
            val e = entries[EntryKey(a.component, a.serial)] ?: app.repo.resolveDirect(a.component, a.serial)
            if (e == null) null else forEntry(e, e.label, context.getString(R.string.dot_open_app, workLabel(e.label, e.isWork)))
        }
        is DotAction.Shortcut -> {
            val si = shortcuts.find(a.packageName, a.shortcutId, a.serial)
            val name = si?.shortLabel?.let { dev.cleanroom.launcher.text.Clip.of(it, dev.cleanroom.launcher.text.Clip.LABEL) } ?: a.shortcutId
            val host = entries.values.firstOrNull { it.packageName == a.packageName && it.key.serial == a.serial }
                ?: app.repo.resolveHostDirect(a.packageName, a.serial)
            val own = si?.let { shortcuts.icon(it) }?.let { toBitmap(it, size) }
            val hostRes = host?.let { forEntry(it, name, name) }
            val spoken = if (host != null) workLabel(name, host.isWork) else name
            when {
                hostRes != null && hostRes.mono -> DotResolved(name, spoken, hostRes.button, true, own ?: hostRes.list, false)
                own != null -> DotResolved(name, spoken, own, false, own, false)
                hostRes != null -> DotResolved(name, spoken, hostRes.button, hostRes.mono, hostRes.list, hostRes.listMono)
                else -> null
            }
        }
    }

    private fun workLabel(label: String, isWork: Boolean) = workLabel(context, label, isWork)

    private fun forEntry(e: AppEntry, name: String, spoken: String): DotResolved {
        // Task 010 C1: rows and the button's normal face use the pack's style; the gesture previews keep 05 §8's rule with the
        // app's own icon (C1: previews are not replaced).
        val styledPack = app.iconPacks.activePack != null
        val list = app.repo.loadIcon(e, size, bare = true) // task 015 A2: the button is a surface of its own, without a plate
        val color = (if (styledPack) app.repo.loadIcon(e, size, styled = false) else list) ?: vector(R.drawable.ic_dot_unset)
        val styled = if (styledPack && list != null && !list.sameAs(color)) list else null
        val info = app.repo.infoFor(e.key)
        var mono: Bitmap? = null
        if (Build.VERSION.SDK_INT >= 33 && info != null) {
            val d = info.getIcon(0)
            if (d is AdaptiveIconDrawable) d.monochrome?.let { m -> mono = monoBitmap(m) }
        }
        if (mono == null) role(e.packageName)?.let { mono = vector(it) }
        val m = mono
        val rows = styled ?: color
        return if (m != null) DotResolved(name, spoken, m, true, rows, false, styled) else DotResolved(name, spoken, color, false, rows, false, styled)
    }

    /** The adaptive icon's visible window is the middle 72/108 of the layer: draw the layer 1.5 times the box, centered. */
    private fun monoBitmap(m: Drawable): Bitmap {
        val d = m.constantState?.newDrawable()?.mutate() ?: m.mutate()
        val b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val big = (size * 1.5f).toInt()
        val off = (size - big) / 2
        d.setBounds(off, off, off + big, off + big)
        d.draw(Canvas(b))
        // Keep only the alpha so that the button can tint it with its own icon color.
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val p = android.graphics.Paint().apply { colorFilter = android.graphics.PorterDuffColorFilter(0xFFFFFFFF.toInt(), android.graphics.PorterDuff.Mode.SRC_IN) } // theme-ok: alpha mask only, the button tints it with the theme symbol color
        Canvas(out).drawBitmap(b, 0f, 0f, p)
        return out
    }

    private fun toBitmap(d: Drawable, px: Int): Bitmap {
        val b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        d.setBounds(0, 0, px, px); d.draw(Canvas(b))
        return b
    }

    /** A generic symbol for the app's role, from the standard intents it handles and its category (spec 05 §8). */
    private fun role(pkg: String): Int? {
        val pm = context.packageManager
        fun handles(i: Intent) = try {
            pm.queryIntentActivities(i, PackageManager.MATCH_DEFAULT_ONLY).any { it.activityInfo.packageName == pkg }
        } catch (e: Exception) { false }
        return when {
            handles(Intent(MediaStore.ACTION_IMAGE_CAPTURE)) -> R.drawable.ic_dot_camera
            handles(Intent(Intent.ACTION_DIAL)) -> R.drawable.ic_role_phone
            handles(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:"))) -> R.drawable.ic_role_message
            handles(Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com"))) -> R.drawable.ic_role_browser
            handles(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0"))) -> R.drawable.ic_role_map
            handles(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"))) -> R.drawable.ic_role_mail
            else -> {
                val cat = try { pm.getApplicationInfo(pkg, 0).category } catch (e: Exception) { ApplicationInfo.CATEGORY_UNDEFINED }
                when (cat) {
                    ApplicationInfo.CATEGORY_MAPS -> R.drawable.ic_role_map
                    ApplicationInfo.CATEGORY_AUDIO -> R.drawable.ic_role_music
                    ApplicationInfo.CATEGORY_IMAGE -> R.drawable.ic_role_photo
                    ApplicationInfo.CATEGORY_SOCIAL -> R.drawable.ic_role_message
                    else -> null
                }
            }
        }
    }

    companion object {
        /** A label that tells the work-profile copy of an app from the personal one (screen readers). */
        fun workLabel(context: Context, label: String, isWork: Boolean) =
            if (isWork) context.getString(R.string.dot_work_label, label) else label
    }
}
