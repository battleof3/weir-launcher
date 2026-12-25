package dev.cleanroom.launcher.data

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import java.io.File

/** Preferences in memory that fail as the platform's do when a value is of another kind. */
class FakePrefs(initial: Map<String, Any> = emptyMap()) : SharedPreferences {
    val map = HashMap<String, Any?>(initial)
    override fun getAll(): MutableMap<String, *> = HashMap(map)
    override fun getString(k: String, d: String?): String? = map[k]?.let { it as String } ?: d
    @Suppress("UNCHECKED_CAST")
    override fun getStringSet(k: String, d: MutableSet<String>?): MutableSet<String>? = map[k]?.let { (it as Set<String>).toMutableSet() } ?: d
    override fun getInt(k: String, d: Int) = map[k]?.let { it as Int } ?: d
    override fun getLong(k: String, d: Long) = map[k]?.let { it as Long } ?: d
    override fun getFloat(k: String, d: Float) = map[k]?.let { it as Float } ?: d
    override fun getBoolean(k: String, d: Boolean) = map[k]?.let { it as Boolean } ?: d
    override fun contains(k: String) = k in map
    override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
    override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
    override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
        private val changes = ArrayList<() -> Unit>()
        private fun put(k: String, v: Any?) = apply { changes.add { if (v == null) map.remove(k) else map[k] = v } }
        override fun putString(k: String, v: String?) = put(k, v)
        override fun putStringSet(k: String, v: MutableSet<String>?) = put(k, v)
        override fun putInt(k: String, v: Int) = put(k, v)
        override fun putLong(k: String, v: Long) = put(k, v)
        override fun putFloat(k: String, v: Float) = put(k, v)
        override fun putBoolean(k: String, v: Boolean) = put(k, v)
        override fun remove(k: String) = put(k, null)
        override fun clear() = apply { changes.add { map.clear() } }
        override fun commit(): Boolean { apply(); return true }
        override fun apply() { changes.forEach { it() }; changes.clear() }
    }
}

/** A context that has only preference files and a files directory. */
class FakeContext(private val prefs: Map<String, FakePrefs> = emptyMap(), private val files: File? = null) : ContextWrapper(null) {
    private val made = HashMap(prefs)
    override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences = made.getOrPut(name!!) { FakePrefs() }
    override fun getFilesDir(): File = files!!
    override fun getApplicationContext(): Context = this
}
