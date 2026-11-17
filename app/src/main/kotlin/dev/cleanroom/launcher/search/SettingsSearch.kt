package dev.cleanroom.launcher.search

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import dev.cleanroom.launcher.text.LabelNormalizer
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

/**
 * Device settings search (spec 07 §3): the curated pages plus the shipped index generated from the AOSP Settings
 * sources (assets/settings_index/settings_index.json, see tools/settings-index).
 */
class SettingsSearch(private val context: Context, normalizer: LabelNormalizer) {

    private val matcher = SettingsMatcher(normalizer)
    private val canOpenCache = ConcurrentHashMap<String, Boolean>()
    @Volatile private var all: List<SettingsEntry>? = null
    /** Developer options flag, re-read each time search opens (§3.5). */
    @Volatile var devEnabled = false

    fun refreshDeveloperFlag() {
        devEnabled = try {
            Settings.Global.getInt(context.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) != 0
        } catch (e: Exception) { false }
    }

    private fun entries(): List<SettingsEntry> {
        all?.let { return it }
        synchronized(this) {
            all?.let { return it }
            val list = ArrayList<SettingsEntry>(CuratedPages.all)
            try { list.addAll(loadIndex()) } catch (e: Exception) { /* curated pages still work */ }
            list.forEach { matcher.prepare(it) }
            all = list
            return list
        }
    }

    /** Warm up the index off the main thread. */
    fun preload() { entries() }

    private fun loadIndex(): List<SettingsEntry> {
        val text = context.assets.open("settings_index/settings_index.json").bufferedReader().use { it.readText() }
        val root = JSONObject(text)
        val screens = root.getJSONArray("screens")
        val specs = ArrayList<OpenSpec>(screens.length())
        val titles = ArrayList<String>(screens.length())
        val devScreens = BooleanArray(screens.length())
        for (i in 0 until screens.length()) {
            val s = screens.getJSONObject(i)
            specs.add(OpenSpec(s.optString("action").ifEmpty { null }, s.optString("component").ifEmpty { null }))
            titles.add(fixHyphens(s.getString("title")))
            devScreens[i] = s.optBoolean("dev")
        }
        val items = root.getJSONArray("items")
        val out = ArrayList<SettingsEntry>(items.length())
        val missing = missingFeatureKeys()
        for (i in 0 until items.length()) {
            val it = items.getJSONObject(i)
            val sc = it.getInt("sc")
            if (it.getString("k") in missing) continue // the settings app hides these items on this device (QA r10 part 4 obs. 2)
            out.add(SettingsEntry(
                title = fixHyphens(it.getString("t")),
                keywords = it.optString("w").ifEmpty { null },
                summary = it.optString("s").ifEmpty { null }?.let(::fixHyphens),
                screenTitle = fixHyphens(it.optString("st").ifEmpty { titles[sc] }),
                key = it.getString("k"),
                curated = false,
                open = specs[sc],
                dev = it.optInt("d") == 1 || devScreens[sc],
            ))
        }
        return out
    }

    /**
     * Index items that the settings app shows only where the device has the feature. Adaptive brightness depends on the
     * framework's config_automatic_brightness_available (the stock emulator image has none): without it, the Display
     * screen has no such item and search must not offer it.
     */
    private fun missingFeatureKeys(): Set<String> {
        val out = HashSet<String>()
        if (!frameworkBool("config_automatic_brightness_available", true)) { out.add("auto_brightness_entry"); out.add("auto_brightness") }
        return out
    }

    private fun frameworkBool(name: String, default: Boolean): Boolean = try {
        val r = context.resources // includes runtime overlays on the framework (QA enables the feature with one)
        val id = r.getIdentifier(name, "bool", "android")
        if (id == 0) default else r.getBoolean(id)
    } catch (e: Exception) { default }

    private fun fixHyphens(s: String) = s.replace('‑', '-').replace('‐', '-')

    /** Ranked rows for [query]; blocking, call off the main thread. */
    fun search(query: String, limit: Int = SearchLayout.SETTINGS_MAX): List<SettingsEntry> =
        matcher.search(entries(), query, limit, ::canOpen)

    fun stillMatches(query: String, e: SettingsEntry) = matcher.stillMatches(query, e)

    private fun intentFor(e: SettingsEntry): Intent? {
        val o = e.open
        val i = when {
            o.action != null -> Intent(o.action).addCategory(Intent.CATEGORY_DEFAULT)
            o.component != null -> {
                val cn = ComponentName.unflattenFromString(o.component) ?: return null
                Intent().setComponent(cn)
            }
            else -> return null
        }
        
        // A fresh task each time, so an already open screen cannot keep its old state and the new extras arrive (§3.3).
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        val key = highlightKey(e)
        if (key != null) { // §3.3: highlight key in the two forms the settings app reads
            i.putExtra(ARG_KEY, key)
            i.putExtra(ARG_BUNDLE, Bundle().apply { putString(ARG_KEY, key) })
        }
        return i
    }

    /**
     * The Display screen has two auto-rotate items: "auto_rotate" (a switch) and, on devices with per-device-state
     * rotation (foldables, and the stock emulator image), "device_state_auto_rotate" (a link) in its place. Only the
     * one that is shown can be highlighted.
     */
    private fun highlightKey(e: SettingsEntry): String? {
        if (e.key == "auto_rotate" && deviceStateRotation) return "device_state_auto_rotate"
        return e.key
    }

    private val deviceStateRotation: Boolean by lazy {
        try {
            val r = context.resources
            val id = r.getIdentifier("config_perDeviceStateRotationLockDefaults", "array", "android")
            id != 0 && r.getStringArray(id).isNotEmpty()
        } catch (ex: Exception) { false }
    }

    private fun hardwarePresent(e: SettingsEntry): Boolean {
        val f = FeatureGate.requiredFeature(e) ?: return true
        return try { context.packageManager.hasSystemFeature(f) } catch (ex: Exception) { true }
    }

    /** §3.4: the entry's intent resolves to a default activity; cached per screen except for developer options. */
    private fun canOpen(e: SettingsEntry): Boolean {
        if (e.dev && !devEnabled) return false
        if (!hardwarePresent(e)) return false
        val key = e.open.cacheKey
        val cached = canOpenCache[key]
        if (cached != null) return cached
        val i = intentFor(e)
        var ok = false
        if (i != null) {
            ok = try {
                context.packageManager.resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY) != null
            } catch (ex: Exception) { false }
        }
        if (!ok && e.open.action != null && e.open.component != null) {
            // The action does not resolve here; the explicit activity may still exist.
            ok = try {
                val cn = ComponentName.unflattenFromString(e.open.component)
                cn != null && context.packageManager.getActivityInfo(cn, 0).exported
            } catch (ex: Exception) { false }
        }
        canOpenCache[key] = ok
        return ok
    }

    /** Opens the entry as a new task. Returns false when it could not be opened (the caller shows a message). */
    fun open(e: SettingsEntry): Boolean {
        val i = intentFor(e) ?: return false
        return try { context.startActivity(i); true } catch (ex: Exception) {
            val cn = e.open.component?.let { ComponentName.unflattenFromString(it) }
            if (e.open.action != null && cn != null) {
                try { context.startActivity(Intent(i).setAction(null).setComponent(cn)); true } catch (ex2: Exception) { false }
            } else false
        }
    }

    private companion object {
        const val ARG_KEY = ":settings:fragment_args_key"
        const val ARG_BUNDLE = ":settings:show_fragment_args"
    }
}
