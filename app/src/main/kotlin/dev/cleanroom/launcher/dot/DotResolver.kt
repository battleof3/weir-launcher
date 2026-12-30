package dev.cleanroom.launcher.dot

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.provider.MediaStore
import dev.cleanroom.launcher.LauncherApp
import dev.cleanroom.launcher.R
import dev.cleanroom.launcher.model.AppEntry
import dev.cleanroom.launcher.model.EntryKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * How an action looks: [name] for the menu and picker, [spoken] for the screen reader, [buttonIcon] for the button's gesture previews and
 * [menu] for the options menu. [styled] (task 010 C1): the app's icon in the chosen pack's style, for the button's normal face.
 */
class DotResolved(val name: String, val spoken: String, val buttonIcon: DotIcon, val menu: DotIcon, val styled: DotIcon? = null) {
    val normalIcon: DotIcon get() = styled ?: buttonIcon
}

/** Resolves actions to names and icons off the main thread (spec 05 §8: monochrome layer, else role symbol, else color icon). */
class DotResolver(private val context: Context, private val app: LauncherApp, private val shortcuts: DotShortcuts) {
    private val cache = ConcurrentHashMap<String, DotResolved>()
    val pictures = DotPictures(context, app, shortcuts)

    /** Ids resolved in this process; a face read from disk is used at once but re-resolved once (the app may have changed). */
    private val fresh = ConcurrentHashMap.newKeySet<String>()
    private val faceDir = java.io.File(context.cacheDir, "dot-pictures") // "dot-faces" until 0.9: whole boxes, not to be shown any more (027 B)

    private val oldFaces = java.io.File(context.cacheDir, "dot-faces")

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
        .digest((id + "|" + context.resources.configuration.locales.toLanguageTags() + "|" + context.resources.displayMetrics.densityDpi + "|" + (app.icons.styleKey ?: app.icons.persistedKey ?: "")).toByteArray()).joinToString("") { "%02x".format(it) })

    private fun png(b: Bitmap): ByteArray = java.io.ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()

    private fun write(o: java.io.DataOutputStream, i: DotIcon) { o.writeBoolean(i.mono); o.writeFloat(i.dp); val b = png(i.bitmap); o.writeInt(b.size); o.write(b) }

    private fun writeFace(id: String, r: DotResolved) {
        try {
            faceDir.mkdirs()
            val f = faceFile(id); val tmp = java.io.File(f.path + ".new")
            java.io.DataOutputStream(tmp.outputStream().buffered()).use { o ->
                o.writeUTF(r.name); o.writeUTF(r.spoken)
                write(o, r.buttonIcon); write(o, r.menu)
                o.writeBoolean(r.styled != null); r.styled?.let { write(o, it) }
            }
            tmp.renameTo(f)
        } catch (e: Exception) { /* best effort */ }
    }

    private fun readFace(id: String): DotResolved? = try {
        val f = faceFile(id)
        if (!f.exists()) null else java.io.DataInputStream(f.inputStream().buffered()).use { i ->
            val name = i.readUTF(); val spoken = i.readUTF()
            fun icon(): DotIcon {
                val mono = i.readBoolean(); val dp = i.readFloat(); val n = i.readInt()
                val b = android.graphics.BitmapFactory.decodeByteArray(FaceBytes.read(i, n, f.length()), 0, n)
                if (!(dp > 0f && dp <= DotPictures.BUTTON_DP)) throw java.io.IOException("damaged face")
                return DotIcon(b!!, mono, dp)
            }
            DotResolved(name, spoken, icon(), icon(), if (i.readBoolean()) icon() else null)
        }
    } catch (e: Exception) { null }

    /** Resolves in the background; [done] runs on the main thread. */
    fun load(a: DotAction, entries: Map<EntryKey, AppEntry>, done: (DotResolved) -> Unit) {
        if (a.id in fresh) cache[a.id]?.let { done(it); return }
        app.scope.launch {
            val real = withContext(Dispatchers.IO) { try { resolve(a, entries) } catch (e: Exception) { null } }
            // A placeholder is shown but not cached, so the next refresh (entries loaded after a cold start) tries again.
            if (real != null) { cache[a.id] = real; fresh.add(a.id); withContext(Dispatchers.IO) { writeFace(a.id, real); pictures.save(); if (oldFaces.exists()) oldFaces.deleteRecursively() } }
            done(real ?: cache[a.id] ?: fallback(a))
        }
    }

    private fun symbol(res: Int, name: String, spoken: String = name): DotResolved = look(name, spoken, pictures.symbol(res))

    /** [rows]: for the menu; [styled]: for the button at rest. */
    private fun look(name: String, spoken: String, button: DotPictures.Found, rows: DotPictures.Found = button, styled: DotPictures.Found? = null): DotResolved {
        val none by lazy { pictures.neutral() }
        return DotResolved(name, spoken, pictures.forButton(button) ?: pictures.forButton(none)!!, pictures.forMenu(rows) ?: pictures.forMenu(none)!!, styled?.let { pictures.forButton(it) })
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
            val own = si?.let { pictures.shortcut(it) }
            val hostLook = host?.let { looks(it) }
            val spoken = if (host != null) workLabel(name, host.isWork) else name
            when {
                hostLook != null && hostLook.preview.mono -> look(name, spoken, hostLook.preview, own ?: hostLook.rows)
                own != null -> look(name, spoken, own)
                hostLook != null -> look(name, spoken, hostLook.preview, hostLook.rows)
                else -> null
            }
        }
    }

    private fun workLabel(label: String, isWork: Boolean) = workLabel(context, label, isWork)

    private class Looks(val preview: DotPictures.Found, val rows: DotPictures.Found, val styled: DotPictures.Found?)

    private fun forEntry(e: AppEntry, name: String, spoken: String): DotResolved = looks(e).let { look(name, spoken, it.preview, it.rows, it.styled) }

    private fun looks(e: AppEntry): Looks {
        // Task 010 C1: rows and the button's normal face use the pack's style; the gesture previews keep 05 §8's rule with the
        // app's own icon (C1: previews are not replaced). A picture that is empty gives way to the next one (027 A2).
        val styled = pictures.styled(e) // task 015 A2: the button is a surface of its own, without a plate
        val color = (if (app.iconPacks.activePack != null) null else styled) ?: pictures.plain(e) ?: pictures.neutral()
        val mono = pictures.layer(e) ?: role(e.packageName)?.let { pictures.symbol(it) }
        return Looks(mono ?: color, styled ?: color, if (app.iconPacks.activePack != null) styled else null)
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
